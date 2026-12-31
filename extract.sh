#!/usr/bin/env bash
#
# extract.sh - validate and extract AI delivery archives (<pkg>_vNNNN.tar.bz2)
#
# Usage:
#   ./extract.sh [--dry-run] [--force] [--allow-missing] [--partial] [<pkg>[=<sha256>] ...]
#   ./extract.sh <sha256>              (project mode: the sha of this project's archive)
#   ./extract.sh --create-cfg
#
# Where the script lives decides what it extracts:
#   project mode    the script sits in the root of a git repository (the
#                   project root). Package = that directory's name (or
#                   archive_basename from dump_src.cfg); target = the parent
#                   directory. This is the copy every gradleInit project ships.
#   workspace mode  the script sits in a directory that is not a git root
#                   (e.g. /c/devl). Packages come from the arguments, from
#                   EXTRACT_PKGS, or are discovered from the archives in
#                   DOWNLOAD_DIR whose project directory exists in the target.
#
# Optional .extract.cfg next to the script (bash syntax, created with
# --create-cfg): pkgs=(...), download_dir=..., target_dir=...,
# EXTRACT_KEEP_ARCHIVES=0|1. Precedence, highest
# first: arguments, EXTRACT_* variables, .extract.cfg, DOWNLOADS / DEVL_ROOT,
# built-in defaults. Windows paths such as C:\devl are accepted everywhere.
#   DOWNLOAD_DIR  EXTRACT_DOWNLOAD_DIR, .extract.cfg download_dir, DOWNLOADS,
#                 /c/data/Downloads
#   TARGET_DIR    EXTRACT_TARGET_DIR, .extract.cfg target_dir, (project mode)
#                 the project's parent, DEVL_ROOT, the script's directory
#   packages      arguments, EXTRACT_PKGS, .extract.cfg pkgs, (project mode)
#                 this project, (workspace mode) discovered from DOWNLOAD_DIR
#
# For every package the newest <pkg>_v[0-9]{4}.tar.bz2 in DOWNLOAD_DIR is
# validated against the git working tree, and only then moved to TARGET_DIR and
# extracted there. Every violation stops the script with "ERROR:" and exit
# code 1 BEFORE anything is written. A package without an archive is skipped.
#
# Checks per archive (in this order):
#   1. archive name matches <pkg>_vNNNN.tar.bz2. Browser duplicates of a
#      re-download (<pkg>_vNNNN (1).tar.bz2, <pkg>_vNNNN(2).tar.bz2) count as
#      the same version: identical content is a duplicate (removed), differing
#      content is an error. When several versions lie in DOWNLOAD_DIR the
#      newest is taken; older ones that are not newer than the applied state
#      are leftovers (removed), the rest is listed as WARN with rm lines.
#   1b. the version is newer than the applied state of the package, recorded
#      in TARGET_DIR/.extract.applied (one line per applied archive: package,
#      version, sha256, time). The same archive again (same sha256) is a
#      no-op: SKIP, download removed. An older or different archive of an
#      applied version is refused; --force re-applies it with a WARN and
#      records that too.
#   2. sha256 matches the value given as <pkg>=<sha256> (if given)
#   3. every entry starts with "<pkg>/" -- no "./", no absolute path, no "..",
#      no second top-level directory (archives are created from the parent
#      directory: tar cjpf <pkg>_vNNNN.tar.bz2 <pkg>)
#   4. docs/AI_Instruktion.md and docs/AI_TODO.md are present when the project
#      sends them (tracked, or a dump_src.cfg extra); a copy that exists only
#      locally is reported as INFO
#   5. no generated artefacts (build/, .gradle/, .idea/, .kotlin/, .git/,
#      __pycache__/, .pytest_cache/, node_modules/, *.log, *.tar.bz2)
#   6. completeness: every git-tracked file of the working tree is present
#      in the archive (a deletion must arrive as a git rm command, not by
#      omission)                             [--allow-missing or --partial skips]
#      --partial is for a delivery announced as partial (only the changed
#      files): absent tracked files are neither an error nor listed as git rm,
#      and docs/AI_Instruktion.md is not required (docs/AI_TODO.md still is).
#      Untracked extras from dump_src.cfg are local files; when the archive
#      lacks one it is reported as INFO, never as an error. Git-ignored files
#      in the archive (docs/AI_TODO.md) are listed as INFO, never as git add.
#   7. the working tree is clean: no modified or staged tracked files, no
#      untracked files the archive would overwrite (git status is asked for
#      every untracked file, not for collapsed directories). Untracked files the
#      archive does not contain cannot be harmed and are only reported.
#                                                        [--force skips]
#
# --dry-run runs all checks and stops before extracting anything; downloads it
# would remove (duplicates, leftovers, already applied) are only announced.
#
# After a successful extraction the archive is recorded in
# TARGET_DIR/.extract.applied (the only file this script keeps) and the
# download is deleted, so the browser never has to invent "(1)" names and
# nothing piles up anywhere. Archives that earlier versions of this script
# left directly in TARGET_DIR are deleted as well once a newer delivery of the
# package is applied. EXTRACT_KEEP_ARCHIVES=1 (environment or .extract.cfg)
# turns all deleting off: downloads, duplicates and leftovers stay where they
# are and are only reported. Default is 0.
#
# After extraction the script reports what the archive changed in git terms:
#   - files that are new (in the archive, neither tracked nor a dump_src.cfg
#     extra) as ready-made "git add" lines
#   - tracked files that are NOT in the archive (only reachable with
#     --allow-missing) as ready-made "git rm" lines
#   - the number of changed tracked files and git status --short

set -euo pipefail

# Everything is wrapped in functions and the file ends with the single call
# line: the archive may replace this very script while it runs, and bash reads
# a script incrementally from its file offset.
main() {
  local script_dir
  script_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)

  DRY_RUN=false
  FORCE=false
  ALLOW_MISSING=false
  PARTIAL=false
  CREATE_CFG=false
  declare -g -A EXPECTED_SHA=()
  local -a arg_pkgs=()

  # the arguments as given, minus --force: shown in the dirty-tree hint
  ORIG_ARGS=""
  local arg bare_sha=""
  for arg in "$@"; do
    [ "$arg" = "--force" ] || ORIG_ARGS="${ORIG_ARGS} ${arg}"
  done
  for arg in "$@"; do
    case "$arg" in
      --create-cfg)    CREATE_CFG=true ;;
      --dry-run)       DRY_RUN=true ;;
      --force)         FORCE=true ;;
      --allow-missing) ALLOW_MISSING=true ;;
      --partial)       PARTIAL=true ;;
      --help|-h)       sed -n '2,/^set -euo/p' "${BASH_SOURCE[0]}" | sed '$d'; exit 0 ;;
      --*)             error "unknown option: $arg" ;;
      *=*)             arg_pkgs+=("${arg%%=*}"); EXPECTED_SHA["${arg%%=*}"]="${arg#*=}" ;;
      *)               if [[ "$arg" =~ ^[0-9a-fA-F]{64}$ ]]; then bare_sha="$arg"; else arg_pkgs+=("$arg"); fi ;;
    esac
  done

  # --- optional .extract.cfg (bash syntax, next to the script) ----------------
  local cfg_file="${script_dir}/.extract.cfg"
  local -a pkgs_cfg=()
  local download_dir="" target_dir=""
  local env_keep="${EXTRACT_KEEP_ARCHIVES:-}"      # environment wins over the cfg
  if [ -f "$cfg_file" ]; then
    local -a pkgs=()
    # shellcheck disable=SC1090
    . <(sed 's/\r$//' "$cfg_file")
    pkgs_cfg=("${pkgs[@]}")
  fi

  # --- mode and defaults ------------------------------------------------------
  local mode default_target
  local -a default_pkgs=()
  # At a repository root 'git rev-parse --show-prefix' is empty. Comparing paths
  # would break on Git for Windows, which prints C:/devl/x for --show-toplevel.
  if git -C "$script_dir" rev-parse --is-inside-work-tree >/dev/null 2>&1 \
     && [ -z "$(git -C "$script_dir" rev-parse --show-prefix 2>/dev/null)" ]; then
    mode=project
    default_target=$(dirname "$script_dir")
    default_pkgs=("$(project_basename "$script_dir")")
  else
    mode=workspace
    default_target=${DEVL_ROOT:-$script_dir}
  fi
  DOWNLOAD_DIR=$(to_posix "${EXTRACT_DOWNLOAD_DIR:-${download_dir:-${DOWNLOADS:-/c/data/Downloads}}}")
  TARGET_DIR=$(to_posix "${EXTRACT_TARGET_DIR:-${target_dir:-$default_target}}")
  KEEP_ARCHIVES="${env_keep:-${EXTRACT_KEEP_ARCHIVES:-0}}"
  [[ "$KEEP_ARCHIVES" =~ ^[01]$ ]] || error "EXTRACT_KEEP_ARCHIVES must be 0 or 1, got: $KEEP_ARCHIVES"
  APPLIED_FILE="${TARGET_DIR}/.extract.applied"

  local -a pkgs=()
  if [ "${#arg_pkgs[@]}" -gt 0 ]; then
    pkgs=("${arg_pkgs[@]}")
  elif [ -n "${EXTRACT_PKGS:-}" ]; then
    # shellcheck disable=SC2206
    pkgs=($EXTRACT_PKGS)
  elif [ "${#pkgs_cfg[@]}" -gt 0 ]; then
    pkgs=("${pkgs_cfg[@]}")
  elif [ "$mode" = project ]; then
    pkgs=("${default_pkgs[@]}")
  else
    pkgs=($(discover_pkgs))
  fi

  # a bare sha256 belongs to the one package of a project-mode run
  if [ -n "$bare_sha" ]; then
    [ "${#pkgs[@]}" -eq 1 ] || error "a bare sha256 needs exactly one package (use <pkg>=<sha256>)"
    EXPECTED_SHA["${pkgs[0]}"]="$bare_sha"
  fi

  if [ "$CREATE_CFG" = true ]; then
    create_cfg "$cfg_file" "$mode" "$DOWNLOAD_DIR" "$TARGET_DIR" "${pkgs[@]:-}"
    exit 0
  fi

  [ -d "$DOWNLOAD_DIR" ] || error "download directory not found: $DOWNLOAD_DIR"
  [ -d "$TARGET_DIR" ]   || error "target directory not found: $TARGET_DIR"
  note INFO "mode:      $mode$( [ -f "$cfg_file" ] && printf ' (settings from .extract.cfg)')"
  note INFO "downloads: $DOWNLOAD_DIR"
  note INFO "target:    $TARGET_DIR"
  [ "$KEEP_ARCHIVES" = 0 ] || note INFO "EXTRACT_KEEP_ARCHIVES=1: archives are never deleted, only reported"
  [ "$DRY_RUN" = false ] || note INFO "dry run: checks only, nothing is moved or extracted"
  if [ "${#pkgs[@]}" -eq 0 ]; then
    note SKIP "no <pkg>_vNNNN.tar.bz2 in $DOWNLOAD_DIR matches a project under $TARGET_DIR (name the package explicitly for a new project)"
    exit 0
  fi

  local pkg rc found_any=false
  for pkg in "${pkgs[@]}"; do
    echo ""
    rc=0
    process_pkg "$pkg" "${EXPECTED_SHA[$pkg]:-}" || rc=$?
    case "$rc" in
      0) found_any=true ;;
      2) ;;                       # no archive for this package
      *) exit "$rc" ;;
    esac
  done
  [ "$found_any" = true ] || note SKIP "no archive found for any of: ${pkgs[*]}"
}

error() { echo "ERROR: $*" >&2; exit 1; }
note()  { echo "[$1] ${*:2}"; }

# create_cfg <file> <mode> <download_dir> <target_dir> [pkgs...]
# Writes a commented .extract.cfg with the values in effect right now.
create_cfg() {
  local file="$1" mode="$2" download_dir="$3" target_dir="$4"
  shift 4
  local -a pkgs=("$@")
  [ ! -e "$file" ] || error "$file exists already -- edit it, or remove it and run --create-cfg again"
  local pkgs_line="pkgs=()"
  if [ "${#pkgs[@]}" -gt 0 ] && [ -n "${pkgs[0]}" ]; then
    pkgs_line="pkgs=(${pkgs[*]})"
  fi
  {
    echo "# .extract.cfg - settings for the extract.sh in this directory (bash syntax)."
    echo "# Precedence, highest first: command line, EXTRACT_* variables, this file,"
    echo "# DOWNLOADS / DEVL_ROOT, built-in defaults. Windows paths (C:\\devl) are accepted."
    echo "# Created by extract.sh --create-cfg in ${mode} mode with the values then in effect."
    echo ""
    echo "# Packages to extract: <pkg>_vNNNN.tar.bz2 in download_dir, extracted into"
    echo "# target_dir/<pkg>. Empty: project mode takes this project, workspace mode"
    echo "# discovers the archives whose project directory exists under target_dir."
    echo "${pkgs_line}"
    echo ""
    echo "# Where deliveries are downloaded to."
    echo "download_dir=${download_dir}"
    echo ""
    echo "# Parent directory of the project directories."
    echo "target_dir=${target_dir}"
    echo ""
    echo "# 0: delete a download after it was applied (and duplicates, leftovers,"
    echo "#    archives older runs left in target_dir). 1: never delete, only report."
    echo "EXTRACT_KEEP_ARCHIVES=${KEEP_ARCHIVES}"
  } > "$file"
  echo "please edit: $file"
}

# Windows path (C:\devl, C:/devl) -> POSIX path when running under MSYS/Cygwin.
to_posix() {
  local p="$1"
  if command -v cygpath >/dev/null 2>&1 && [[ "$p" =~ ^[A-Za-z]:[\\/] ]]; then
    cygpath -u "$p"
  else
    printf '%s' "$p"
  fi
}

# Package name of a project directory: archive_basename (or basename) from
# dump_src.cfg when set, else the directory name. Same rule as dump_src.sh.
project_basename() {
  local dir="$1" archive_basename="" basename=""
  if [ -f "$dir/dump_src.cfg" ]; then
    # shellcheck disable=SC1090
    . <(sed 's/\r$//' "$dir/dump_src.cfg" | grep -E '^(archive_basename|basename)=' || true)
  fi
  printf '%s' "${archive_basename:-${basename:-$(basename "$dir")}}"
}

# tidy_rm <file> <reason>: remove a superfluous archive -- unless archives are
# to be kept (then it is only reported) or this is a dry run.
tidy_rm() {
  if [ "$KEEP_ARCHIVES" = 1 ]; then
    note INFO "kept $(basename "$1") ($2; EXTRACT_KEEP_ARCHIVES=1)"
  elif [ "$DRY_RUN" = true ]; then
    note DRY-RUN "would remove $(basename "$1") ($2)"
  else
    rm -f "$1" && note INFO "removed $(basename "$1") ($2)"
  fi
}

# applied_record <pkg> -> "version sha256" of the last applied archive, or "".
# Reads TARGET_DIR/.extract.applied; without a record it falls back to archives
# an earlier version of this script left in TARGET_DIR or TARGET_DIR/applied/.
applied_record() {
  local pkg="$1" line
  if [ -f "$APPLIED_FILE" ]; then
    line=$(awk -v p="$pkg" '$1 == p { v = $2; s = $3 } END { if (v != "") print v, s }' "$APPLIED_FILE")
    [ -z "$line" ] || { printf '%s' "$line"; return 0; }
  fi
  local legacy
  legacy=$(ls -1 "${TARGET_DIR}/${pkg}"_v[0-9][0-9][0-9][0-9].tar.bz2 2>/dev/null | sort | tail -1 || true)
  [ -n "$legacy" ] || return 0
  printf '%s %s' "$(basename "$legacy" | sed -E "s/^${pkg}_v([0-9]{4})\.tar\.bz2$/\1/")" \
                  "$(sha256sum "$legacy" | cut -d' ' -f1)"
}

# record_applied <pkg> <version> <sha256>
record_applied() {
  [ -f "$APPLIED_FILE" ] || printf '# package version sha256 applied-at (written by extract.sh)\n' > "$APPLIED_FILE"
  printf '%s %s %s %s\n' "$1" "$2" "$3" "$(date -u +%Y-%m-%dT%H:%M:%SZ)" >> "$APPLIED_FILE"
}

# finish_download <pkg> <download>
# The archive is applied and recorded: the download goes (default), or stays
# untouched with EXTRACT_KEEP_ARCHIVES=1. Archives an earlier extract.sh left
# directly in TARGET_DIR are superseded now and go the same way.
finish_download() {
  local pkg="$1" download="$2" f
  tidy_rm "$download" "applied"
  local -a legacy=()
  for f in "${TARGET_DIR}/${pkg}"_v[0-9][0-9][0-9][0-9].tar.bz2; do
    [ -e "$f" ] && legacy+=("$f")
  done
  [ "${#legacy[@]}" -gt 0 ] || return 0
  # one line for the lot: this is the one-time cleanup after older extract.sh versions
  local first last verb="removed"
  first=$(basename "${legacy[0]}" | sed -E 's/.*_v([0-9]{4}).*/v\1/')
  last=$(basename "${legacy[-1]}" | sed -E 's/.*_v([0-9]{4}).*/v\1/')
  if [ "$KEEP_ARCHIVES" = 1 ]; then
    verb="kept"
  elif [ "$DRY_RUN" = true ]; then
    verb="would remove"
  else
    rm -f "${legacy[@]}"
  fi
  note INFO "$verb ${#legacy[@]} archive(s) left in ${TARGET_DIR} by an earlier extract.sh (${first}..${last}, superseded)"
}

# Workspace mode without arguments: packages whose archive lies in DOWNLOAD_DIR
# and whose project directory exists under TARGET_DIR.
discover_pkgs() {
  local f name
  for f in "$DOWNLOAD_DIR"/*_v[0-9][0-9][0-9][0-9]*.tar.bz2; do
    [ -e "$f" ] || continue
    name=$(basename "$f" | sed -E 's/_v[0-9]{4}( ?\([0-9]+\))?\.tar\.bz2$//')
    [ -d "$TARGET_DIR/$name" ] && printf '%s\n' "$name"
  done | sort -u
}

# dirty_report <project_dir> <archive> <git status --porcelain> <archive files>
# Explains what a dirty working tree means for this extraction and what to do.
dirty_report() {
  local project_dir="$1" tarbz2="$2" dirty="$3" archive_files="$4"
  local dirty_paths overwritten kept untracked
  # porcelain v1: XY<space>path (renames: old -> new, keep the new name)
  dirty_paths=$(printf '%s\n' "$dirty" | sed -E 's/^.{3}//; s/^.* -> //' | sort -u)
  untracked=$(printf '%s\n' "$dirty" | grep '^??' | sed -E 's/^.{3}//' | sort -u || true)
  overwritten=$(comm -12 <(printf '%s\n' "$dirty_paths") <(printf '%s\n' "$archive_files") || true)
  kept=$(comm -23 <(printf '%s\n' "$dirty_paths") <(printf '%s\n' "$archive_files") || true)
  {
    echo ""
    echo "Uncommitted changes in ${project_dir}:"
    printf '%s\n' "$dirty" | sed 's/^/  /'
    if [ -n "$overwritten" ]; then
      echo ""
      echo "  $(echo "$overwritten" | wc -l) of them would be OVERWRITTEN by ${tarbz2} (the archive carries its own version):"
      echo "$overwritten" | sed 's/^/    /'
    fi
    if [ -n "$kept" ]; then
      echo ""
      echo "  $(echo "$kept" | wc -l) of them are NOT in the archive and would survive the extraction unchanged:"
      echo "$kept" | sed 's/^/    /'
    fi
    echo ""
    echo "Pick one, then run ./extract.sh again:"
    echo "  keep the local changes (recommended when they are your own work, e.g. an SSoT update or signing):"
    echo "    git -C ${project_dir} add -A && git -C ${project_dir} commit -m \"local changes before ${tarbz2}\""
    echo "    afterwards 'git -C ${project_dir} diff' shows exactly what the archive changed against your commit"
    echo "  set them aside temporarily:"
    echo "    git -C ${project_dir} stash push -u -m \"before ${tarbz2}\"   (later: git stash pop; expect conflicts in overwritten files)"
    echo "  discard them (only when they are an earlier delivery this archive supersedes):"
    echo "    git -C ${project_dir} restore --staged --worktree .$( [ -n "$untracked" ] && printf ' && git -C %s clean -fd' "$project_dir")"
    echo "  extract anyway without recording them:"
    echo "    ./extract.sh --force${ORIG_ARGS}   (overwritten files lose their local changes, nothing is kept in git)"
    echo ""
  } >&2
}

# process_pkg <pkg> <expected-sha256-or-empty>
# returns 2 when no archive exists, exits 1 on any violation
process_pkg() {
  local pkg="$1" expected_sha="$2"

  # --- locate the newest delivery -------------------------------------------
  # <pkg>_vNNNN.tar.bz2 plus browser duplicates "<pkg>_vNNNN (1).tar.bz2"
  local pattern="${DOWNLOAD_DIR}/${pkg}_v[0-9][0-9][0-9][0-9]*.tar.bz2"
  local -a candidates=()
  local f
  for f in $pattern; do
    [ -e "$f" ] || continue
    [[ "$(basename "$f")" =~ ^${pkg}_v[0-9]{4}(\ ?\([0-9]+\))?\.tar\.bz2$ ]] && candidates+=("$f")
  done
  [ "${#candidates[@]}" -gt 0 ] || { note SKIP "$pkg: no archive matching ${pattern}"; return 2; }

  local version
  version=$(printf '%s\n' "${candidates[@]}" | sed -E 's/.*_v([0-9]{4}).*/\1/' | sort | tail -1)
  local -a same=() older=()
  for f in "${candidates[@]}"; do
    if [[ "$(basename "$f")" == "${pkg}_v${version}"* ]]; then same+=("$f"); else older+=("$f"); fi
  done
  # older deliveries lying around: superseded ones (not newer than the applied
  # state) are leftovers and go; anything else is listed for a decision
  local record applied_version="" applied_sha=""
  record=$(applied_record "$pkg")
  if [ -n "$record" ]; then applied_version=${record%% *}; applied_sha=${record##* }; fi
  if [ "${#older[@]}" -gt 0 ]; then
    local -a undecided=()
    for f in "${older[@]}"; do
      local v; v=$(basename "$f" | sed -E 's/.*_v([0-9]{4}).*/\1/')
      if [ -n "$applied_version" ] && [ "$((10#$v))" -le "$((10#$applied_version))" ]; then
        tidy_rm "$f" "leftover: v${v} is not newer than the applied v${applied_version}"
      else
        undecided+=("$f")
      fi
    done
    if [ "${#undecided[@]}" -gt 0 ]; then
      note WARN "$pkg: older deliveries in ${DOWNLOAD_DIR}, taking v${version}; remove the others, or the next run extracts them:"
      printf '  rm "%s"\n' "${undecided[@]}"
    fi
  fi

  # duplicates of the same version: identical content -> drop the copies,
  # different content -> somebody must look
  local download="" actual_sha="" sha
  for f in "${same[@]}"; do
    sha=$(sha256sum "$f" | cut -d' ' -f1)
    if [ -z "$download" ]; then
      download="$f"; actual_sha="$sha"
    elif [ "$sha" = "$actual_sha" ]; then
      tidy_rm "$f" "duplicate download, same sha256"
    else
      error "two different files for ${pkg} v${version} in ${DOWNLOAD_DIR}: $(basename "$download") and $(basename "$f") -- keep the right one, rm the other"
    fi
  done
  local tarbz2="${pkg}_v${version}.tar.bz2"
  if [ "$(basename "$download")" != "$tarbz2" ]; then
    note CHECK "$(basename "$download") (version $version, a browser copy of $tarbz2)"
  else
    note CHECK "$tarbz2 (version $version)"
  fi

  # --- newer than the applied state (TARGET_DIR/.extract.applied) -------------
  if [ -n "$record" ]; then
    if [ "$actual_sha" = "$applied_sha" ]; then
      note SKIP "$tarbz2 is already applied (same sha256)"
      tidy_rm "$download" "already applied"
      return 0
    fi
    if [ "$((10#$version))" -le "$((10#$applied_version))" ]; then
      if [ "$FORCE" = true ]; then
        note WARN "v${version} is not newer than the applied v${applied_version}; re-applying (--force)"
      else
        error "$tarbz2 is not newer than the applied v${applied_version} and differs from it -- an old download? (rm \"$download\" if so, or --force to re-apply)"
      fi
    else
      note OK "newer than the applied v${applied_version}"
    fi
  fi

  # --- sha256 -----------------------------------------------------------------
  if [ -n "$expected_sha" ]; then
    [ "$actual_sha" = "$(printf '%s' "$expected_sha" | tr 'A-F' 'a-f')" ] \
      || error "sha256 mismatch: expected $expected_sha, got $actual_sha -- not extracting (AI_Instruktion: resynchronize first)"
    note OK "sha256 matches"
  else
    note INFO "sha256 $actual_sha (no expected value given)"
  fi

  # --- archive layout ---------------------------------------------------------
  local listing bad artefacts required
  listing=$(tar tjf "$download") || error "cannot read archive: $tarbz2"
  [ -n "$listing" ] || error "archive is empty: $tarbz2"

  bad=$(printf '%s\n' "$listing" | grep -Ev "^${pkg}/" || true)
  if [ -n "$bad" ]; then
    echo "$bad" | head -5 >&2
    error "entries outside '${pkg}/' -- the archive was not created from the parent directory (expected: tar cjpf ${pkg}_vNNNN.tar.bz2 ${pkg})"
  fi
  if printf '%s\n' "$listing" | grep -Eq '(^|/)\.\.(/|$)'; then
    error "archive contains '..' path components"
  fi
  local project_dir="${TARGET_DIR}/${pkg}"
  artefacts=$(printf '%s\n' "$listing" \
    | grep -E "^${pkg}/(build|\.gradle|\.idea|\.kotlin|\.git|__pycache__|\.pytest_cache|node_modules)/|/(build|__pycache__|\.pytest_cache|node_modules)/|\.log$|\.tar\.bz2$" || true)
  if [ -n "$artefacts" ]; then
    echo "$artefacts" | head -5 >&2
    error "archive contains generated or tool-specific artefacts"
  fi
  note OK "layout: all entries under ${pkg}/, no artefacts"

  # --- completeness against the working tree ----------------------------------
  local tracked extras known archive_files missing="" added="" ignored="" extras_absent dirty
  local has_git=false
  if git -C "$project_dir" rev-parse --git-dir >/dev/null 2>&1; then
    has_git=true
    tracked=$(git -C "$project_dir" ls-files | sed '/^$/d' | sort -u)
    extras=""
    if [ -f "$project_dir/dump_src.cfg" ]; then
      local -a file_list=()
      # shellcheck disable=SC1090
      . <(sed 's/\r$//' "$project_dir/dump_src.cfg")
      local f
      for f in "${file_list[@]:-}"; do
        [ -n "$f" ] && extras=$(printf '%s\n%s' "$extras" "$f")
      done
    fi
    extras=$(printf '%s\n' "$extras" | sed '/^$/d' | sort -u)
    known=$(printf '%s\n%s\n' "$tracked" "$extras" | sed '/^$/d' | sort -u)
    # AI docs are required exactly when the outgoing archive carries them, i.e.
    # when they are tracked or a dump_src.cfg extra. A copy that exists only
    # locally never reaches the AI, so the delivery cannot be expected to have it.
    local required docs_required=""
    for required in docs/AI_Instruktion.md docs/AI_TODO.md; do
      # a partial delivery carries AI_TODO.md (the session memory) but not the unchanged AI_Instruktion.md
      if [ "$PARTIAL" = true ] && [ "$required" = docs/AI_Instruktion.md ]; then continue; fi
      if printf '%s\n' "$known" | grep -qx "$required"; then
        printf '%s\n' "$listing" | grep -qx "${pkg}/${required}" \
          || error "required file missing in archive: ${pkg}/${required} (tracked or dump_src.cfg extra, so every delivery must carry it)"
        docs_required="$docs_required $(basename "$required")"
      elif [ -f "$project_dir/$required" ]; then
        note INFO "$required exists locally but is neither tracked nor a dump_src.cfg extra: the AI never receives it, the archive is not expected to carry it"
      fi
    done
    [ -z "$docs_required" ] || note OK "AI docs present in archive:${docs_required}"
    archive_files=$(printf '%s\n' "$listing" | grep -v '/$' | sed -E "s#^${pkg}/##" | sed '/^$/d' | sort -u)
    missing=$(comm -23 <(printf '%s\n' "$tracked") <(printf '%s\n' "$archive_files") || true)
    added=$(comm -13 <(printf '%s\n' "$known") <(printf '%s\n' "$archive_files") || true)
    extras_absent=$(comm -23 <(printf '%s\n' "$extras") <(printf '%s\n' "$archive_files") || true)
    if [ -n "$added" ]; then
      ignored=$(printf '%s\n' "$added" | git -C "$project_dir" check-ignore --stdin 2>/dev/null || true)
      added=$(comm -23 <(printf '%s\n' "$added") <(printf '%s\n' "$ignored" | sort -u) || true)
    fi
    if [ "$PARTIAL" = true ]; then
      note OK "completeness: not checked, partial delivery ($(echo "$missing" | sed '/^$/d' | wc -l) tracked file(s) stay as they are)"
      missing=""
    elif [ -n "$missing" ]; then
      echo "$missing" | sed 's/^/  git rm /' >&2
      if [ "$ALLOW_MISSING" = true ]; then
        note WARN "$(echo "$missing" | wc -l) tracked file(s) not in archive (--allow-missing): git rm lines above"
      else
        error "archive is incomplete: the tracked files above are not in it (a deletion must come as git rm; re-run with --allow-missing if that is intended)"
      fi
    else
      note OK "completeness: every tracked file is in the archive"
    fi
    [ -z "$added" ]   || note INFO "$(echo "$added" | wc -l) new file(s) in archive (not tracked yet)"
    [ -z "$ignored" ] || note INFO "git-ignored file(s) in archive (local by design): $(echo "$ignored" | tr '\n' ' ')"
    [ -z "$extras_absent" ] || note INFO "local extras not in archive (untouched): $(echo "$extras_absent" | tr '\n' ' ')"

    # Untracked files the archive does not contain are untouched by the
    # extraction (local config such as .extract.cfg, notes, scratch files):
    # they are reported, but never block. Everything else - modified or staged
    # tracked files, and untracked files the archive would overwrite - blocks.
    # --untracked-files=all: with the default an untracked directory is one line
    # "?? newdir/", which never equals a file in the archive, and newdir/f.txt
    # would be overwritten without a word
    dirty=$(git -C "$project_dir" status --porcelain --untracked-files=all)
    local blocking="" harmless=""
    if [ -n "$dirty" ]; then
      local line path
      while IFS= read -r line; do
        [ -n "$line" ] || continue
        path=$(printf '%s' "$line" | sed -E 's/^.{3}//; s/^.* -> //')
        if [[ "$line" == '??'* ]] && ! printf '%s\n' "$archive_files" | grep -qxF -- "$path"; then
          harmless=$(printf '%s\n%s' "$harmless" "$path")
        else
          blocking=$(printf '%s\n%s' "$blocking" "$line")
        fi
      done <<< "$dirty"
      harmless=$(printf '%s\n' "$harmless" | sed '/^$/d')
      blocking=$(printf '%s\n' "$blocking" | sed '/^$/d')
    fi
    [ -z "$harmless" ] || note INFO "untracked, not in archive, untouched: $(echo "$harmless" | tr '\n' ' ')"
    if [ -n "$blocking" ]; then
      if [ "$FORCE" = true ]; then
        echo "$blocking" | head -10 >&2
        note WARN "working tree not clean (--force): files above that are in the archive are overwritten now"
      else
        dirty_report "$project_dir" "$tarbz2" "$blocking" "$archive_files"
        error "working tree of ${project_dir} is not clean -- see the options above"
      fi
    else
      note OK "working tree clean"
    fi
  elif [ -d "$project_dir" ]; then
    note WARN "no git repository at $project_dir -- completeness and cleanliness not checked"
  else
    note INFO "new project: $project_dir does not exist yet"
  fi

  if [ "$DRY_RUN" = true ]; then
    note DRY-RUN "$tarbz2 would be extracted to ${TARGET_DIR}/"
    return 0
  fi

  # --- extract -----------------------------------------------------------------
  # extract from DOWNLOAD_DIR; the archive moves only after tar succeeded
  note EXTRACT "$tarbz2 -> ${TARGET_DIR}/"
  tar xjpf "$download" -C "${TARGET_DIR}" || error "tar failed for $tarbz2 -- nothing recorded, the download stays where it is"
  record_applied "$pkg" "$version" "$actual_sha"
  finish_download "$pkg" "$download"
  echo ""
  echo "archive: $tarbz2"
  echo "sha256:  $actual_sha"

  if [ "$has_git" = true ]; then
    if [ -n "$added" ]; then
      echo ""
      echo "New files (in archive, not tracked):"
      echo "$added" | sed "s#^\(.*\)\$#  git -C ${project_dir} add '\1'#"
    fi
    if [ -n "$missing" ]; then
      echo ""
      echo "Removed files (tracked, not in archive -- still in the working tree):"
      echo "$missing" | sed "s#^\(.*\)\$#  git -C ${project_dir} rm '\1'#"
    fi
    local changed
    changed=$(git -C "$project_dir" status --porcelain | grep -cv '^??' || true)
    echo ""
    echo "Changed tracked files in ${pkg}: $changed"
    git -C "$project_dir" status --short | head -40
  fi
  return 0
}

main "$@"; exit $?
