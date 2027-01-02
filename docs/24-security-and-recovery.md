# 24. Security and recovery

[Project](../README.md) | [Overview](README.md)

Security that is built into the design: who may do what, who checks it, what runs in production, and how to get back after something went wrong. The main source is BSRS. Its authors work at Google, so each section separates the idea from the size of the solution.

"Tested" means run by us with Kotlin 2.5 and JDK 21. Everything else is stated from reading. This chapter covers design. It does not replace a threat model, the rules of your organization or a security review.

**Contents:** [First questions](#241-four-questions-first) | [Least privilege](#242-least-privilege) | [Four eyes](#243-four-eyes) | [Emergency access](#244-emergency-access) | [Open or closed](#245-open-or-closed-on-failure) | [Audit log](#246-audit-log) | [Supply chain](#247-does-production-run-what-was-reviewed) | [Rollback](#248-rollback-and-its-limit) | [Recovery](#249-recovery) | [By construction](#2410-safe-by-construction) | [Checklist](#2411-checklist)

## 24.1 Four questions first

1. What is the worst mistake one person can make here with one command?
2. What can somebody do who has taken over this service or this account?
3. Would we notice, and how soon?
4. How do we get back, and when did we last try?

**Remember**
- Mistakes and attacks need largely the same protection: small permissions, a second person, a limit on speed, a log, a way back. That is the central idea of BSRS, and a good argument when only one of the two gets a budget.
- Reading can do as much damage as writing. Permissions for reading are often forgotten (BSRS p. 64).

**Read:** BSRS ch. 1, 2, 4

## 24.2 Least privilege

**Gist:** Everybody, human or program, gets only what the task needs, and only for as long as needed.

**Design:** Small operations instead of a general access. "Set the limit of this account" can be permitted, logged and checked. "Run this SQL" can not.

| Instead of | Better |
|---|---|
| SSH access to change a configuration | An operation that accepts exactly this file, checks it and logs its hash |
| One database user for the whole application | One for the schema changes, one for the service, one that only reads. Separate per service |
| `AdminService` with 30 methods | One interface per task |
| Permanent rights for support | Rights for a case, with the case number, ending by themselves |
| A service account used by five jobs | One per job. Whoever takes over one job gets its rights only |

```kotlin
interface LimitReader { fun limitOf(accountId: String): Money? }
interface LimitWriter { fun changeLimit(accountId: String, limit: Money, reason: String) }
```

**Remember**
- Interfaces inside one process keep colleagues from making mistakes. They do not stop an attacker, since all code in the process has the same rights. The real boundary is the database user, the service account or the process.
- "The call comes from our network" is not a permission. Nor is "the call comes from our front end": pass on for which user the front end acts, and let the owner of the data check it. Otherwise whoever takes over the front end can read all customers (BSRS p. 109-110).
- Test permissions like other rules: for each role what it may do, **and what it may not**. The second list is usually missing.
- Two questions must have an answer at any time: what may this person do, and who may see these data?

**Read:** BSRS ch. 5 | SecDesign ch. 1

## 24.3 Four eyes

**Gist:** One requests, somebody else approves. BSRS (p. 81-82) gives the reasons and the human side: approvers need to see what exactly they approve, and must be able to say no to their boss. It shows no implementation. Typical gaps in one:

| Gap | Consequence |
|---|---|
| Approval refers to the number of the request only | Content is changed after the approval |
| Requester and approver are compared by display name or e-mail | The same person with two accounts or spellings |
| Approval has no end | Approved in January, executed in June under different circumstances |
| The same approver counts twice | Four eyes with two eyes |
| Approval is checked when it is given, not when it is executed | The approver has left the team since |
| Approval can be used again | One approval, two payments |

```kotlin
/** [requestedBy] is the stable ID from the login, not a name from the request. */
data class Change(val id: String, val requestedBy: String, val content: String) {
    /** Covers everything that was shown to the approver. */
    fun fingerprint(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        for (part in listOf(id, requestedBy, content)) {
            val bytes = part.toByteArray(Charsets.UTF_8)
            digest.update(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(bytes.size).array()) // "ab"+"c" is not "a"+"bc"
            digest.update(bytes)
        }
        return HexFormat.of().formatHex(digest.digest())
    }
}

data class Approval(val fingerprint: String, val approvedBy: String, val validUntil: Instant)

class ApprovalRule(private val needed: Int) {
    init { require(needed > 0) { "Number of approvals must be positive: $needed" } }

    /** Called immediately before executing. [approvers] are those who hold the role at this moment. */
    fun isApproved(change: Change, approvals: List<Approval>, approvers: Set<String>, now: Instant): Boolean {
        val fingerprint = change.fingerprint()
        return approvals
            .filter { it.fingerprint == fingerprint && now < it.validUntil }
            .map { it.approvedBy }
            .filter { it in approvers && it != change.requestedBy }
            .distinct().size >= needed
    }
}
```

**Tested:** every row of the table above except two. The stable ID must come from the login, and single use needs the database.

**Remember**
- Execute only once: store the ID of the change in the same transaction as the effect, as with messages, see [17.12](17-kotlin-solutions.md#1712-effects-that-must-happen-exactly-once).
- The same idea works with one person and two steps: an application prepares, the user confirms exactly this content, see [25.12](25-secure-and-reliable-apis.md#2512-access-to-exactly-one-thing).
- The approval itself must come from a login of the approver. A list that the requester can write to proves nothing.
- Code review is the same principle for code. It only counts if nobody can push past it, administrators included.
- If approvals are always given within seconds, they are not read. Measure it, and ask for fewer but better ones.

## 24.4 Emergency access

**Gist:** Protection that cannot be bypassed in an emergency will be bypassed in secret. Provide an official way ("break glass") and make it visible.

| Rule | Reason |
|---|---|
| Few people, named | It bypasses the other controls |
| With reason and number of the incident | The evaluation afterwards needs it |
| Ends by itself after a short time | Nobody thinks of giving back rights at three in the morning |
| Alarm at once, to people outside the team as well | An attacker uses this way too |
| Somebody looks at every use in the following days | Otherwise it becomes the normal way |
| Practised regularly | What has never been tried does not work in an emergency |
| Does not depend on what may have failed | The single sign-on is down, and so is the access to repair it |

**Remember**
- BSRS describes it as bypassing authorization completely (p. 67). Prefer a middle way: authorization is relaxed, but login and log remain.
- Frequent use is a finding about the normal way. Build the operation that was missing.
- Keep the normal and the emergency way as similar as possible. Best is the normal way with a higher speed limit (BSRS p. 187-188).

**Read:** BSRS ch. 5 p. 67-74, ch. 9 p. 210-213, ch. 14 p. 329

## 24.5 Open or closed on failure

**Question:** What happens if the check itself is not available? It is a business decision and has to be made beforehand, for each check.

| Check is down | Usually | Reason |
|---|---|---|
| Login, permissions, four eyes | Closed | Otherwise an attacker only needs to disturb the check |
| Sanctions or fraud check before a payment | Closed: hold the payment, do not reject it | Nothing is lost, only later |
| List of revoked keys or blocked cards | Last known list, with a maximum age, then closed | Better than both extremes (BSRS p. 201) |
| Recommendation, statistics, formatting | Open | No damage |
| Audit log | Write locally and deliver later. If that fails too, no critical operation | An operation without a trace must not be a way out |

```kotlin
sealed interface Screening {
    data object Clear : Screening
    data class Hit(val reason: String) : Screening
    data class Unavailable(val cause: Exception) : Screening
}

enum class NextStep { SEND, CLARIFY, CHECK_AGAIN_LATER }

fun nextStep(result: Screening): NextStep = when (result) {
    Screening.Clear -> NextStep.SEND
    is Screening.Hit -> NextStep.CLARIFY
    is Screening.Unavailable -> NextStep.CHECK_AGAIN_LATER
}
```

The third case is part of the type. Nobody can forget it, and a `catch` that returns "clear" is visible in a review. What a hit leads to is decided by the business, here a clarification by a person.

**Remember**
- The dangerous form is written by accident: `catch (e: Exception) { return true }`.
- Overload belongs here too. If the service drops requests, the security-relevant ones go first (BSRS p. 156).

**Read:** BSRS ch. 8 p. 158-159, ch. 9 p. 201

## 24.6 Audit log

**Gist:** Answers later who did what, when, to which object and why. It is not the same as the technical log.

| | Technical log | Audit log |
|---|---|---|
| For | Finding errors | Evidence, investigation |
| May entries be missing? | Yes, under load | No. Written with the change, in the same transaction or through the outbox |
| Who may delete | Operations, automatically | Nobody alone. Fixed retention time |
| Content | Free text | Fixed fields: who, what, which object, result, reason or case number |
| Personal data | Avoid | Only what is needed. Reading it is logged as well |

**Making changes visible:** Each entry contains the hash of the previous one.

```kotlin
data class AuditEntry(val number: Long, val at: Instant, val who: String, val what: String, val reason: String)

data class SealedEntry(val entry: AuditEntry, val seal: String)

object AuditChain {
    const val START = ""

    fun seal(entry: AuditEntry, previousSeal: String): SealedEntry {
        val digest = MessageDigest.getInstance("SHA-256")
        val parts = listOf(previousSeal, "${entry.number}", "${entry.at}", entry.who, entry.what, entry.reason)
        for (part in parts) {
            val bytes = part.toByteArray(Charsets.UTF_8)
            digest.update(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(bytes.size).array())
            digest.update(bytes)
        }
        return SealedEntry(entry, HexFormat.of().formatHex(digest.digest()))
    }

    /** True if nothing was changed, removed or added. [lastSeal] comes from a different place than the entries. */
    fun isIntact(entries: List<SealedEntry>, lastSeal: String): Boolean {
        var previous = START
        for (sealed in entries) {
            if (seal(sealed.entry, previous) != sealed) return false
            previous = sealed.seal
        }
        return previous == lastSeal
    }
}
```

**Tested:** changed, removed, swapped and added entries, and entries cut off at the end, are all noticed.

**What it does not do:** Whoever may write to the whole log can calculate all seals again. The protection lies in the last seal being kept elsewhere, for example sent every few minutes to a system with other administrators. The chain shows changes, it does not prevent them. Sending the entries themselves to a separate system is the more important step (BSRS p. 352).

**Remember**
- Attempts that were rejected belong in it as well. They show an attack. Write the entry before the permission is checked and add the result afterwards (ApiSec p. 82-83).
- The case number should be checkable. A free text field is filled with "necessary" within a week. BSRS checks whether the data that were opened belong to the customer of the case (p. 70).
- A wrong entry is corrected by a second entry that refers to it. Entries are never changed.
- Compromises are often discovered only after months. A retention time of 30 days is then too short. How long is allowed is a question for data protection.

**Read:** BSRS ch. 5 p. 68-70, ch. 15 p. 351-358

## 24.7 Does production run what was reviewed?

**Gist:** Review and tests are worth nothing if something else can be deployed. Check the **artifact**, not only the person who deploys.

| Step | Question | With Gradle and GitHub |
|---|---|---|
| Source | Can a change reach the main branch without review? | Branch protection, also for administrators |
| Dependencies | Is the library the same as last time? | Fixed versions. `gradle/verification-metadata.xml` with SHA-256, created with `./gradlew --write-verification-metadata sha256 help` |
| Build tool | Is it the real Gradle? | `distributionSha256Sum` in `gradle-wrapper.properties`. Compare `gradle-wrapper.jar` with the [official list](https://gradle.org/release-checksums/) too, it is a program in the repository |
| Build | Built on a laptop? | Only the build server builds what is delivered |
| Build scripts | Can a pull request read the signing key? | Keys only in the release job, which does not run unreviewed code |
| Artifact | From which commit does this file come? | Signed record with hash of the artifact, repository and commit |
| Deployment | Who checks the record? | The place every deployment passes, not the pipeline itself |
| Configuration | Is it reviewed like code? | In the same repository or a second one with the same rules |
| Secrets | Are there any in the repository? | Secret store, and a scanner before the commit |

**Remember**
- A signature alone says that somebody with the key signed. It does not say what was built from which source. Hence the record.
- Start at the top of the table. The upper half costs hours, the lower half months. BSRS itself calls the advanced part suited to large or especially sensitive organizations (p. 314).
- A hash in the verification file proves "the same as last time", not "harmless". The first download is trusted.
- Enforcing is done in stages: first only report, then block. Error messages say what is wrong and how to fix it (p. 328).
- The book is from 2020. SLSA and Sigstore came later and give this topic names, levels and tools. Look there for the current state.

**Read:** BSRS ch. 14 | CD ch. 5 for the pipeline

## 24.8 Rollback and its limit

**Problem:** After a bad release the fastest help is the previous version. After a security fix the previous version is exactly the one with the hole. "Always" and "never" are both wrong.

**Solution from BSRS (p. 195-197):** Each release has a security level, independent of its version. It rises with an important fix. Separately from this, each release says which level is the minimum. The minimum is raised **one release later**, when the fix has proven itself.

```kotlin
/** @property minimum lowest level that may still be installed once this release has proven itself */
data class Release(val version: String, val level: Int, val minimum: Int) {
    init { require(minimum <= level) { "Release $version would lock itself out: $minimum > $level" } }
}

class RollbackGate(initialMinimum: Int) {
    private var minimum = initialMinimum // protected by this

    @Synchronized
    fun mayInstall(release: Release): Boolean = release.level >= minimum

    /** The minimum only rises. */
    @Synchronized
    fun confirm(release: Release) {
        check(release.level >= minimum) { "Release ${release.version} is not allowed: ${release.level} < $minimum" }
        minimum = maxOf(minimum, release.minimum)
    }
}
```

| Release | Level | Minimum | Afterwards possible |
|---|---|---|---|
| 1.0 | 1 | 1 | 1.0 |
| 1.1 with the fix | 2 | 1 | Back to 1.0, because the fix may have a bug |
| 1.2 | 2 | 2 | Back to 1.1, no longer to 1.0 |

**Tested:** the table, and that a release cannot lock itself out. This check is ours, in the book the reader has to think of it.

**Remember**
- The stored minimum needs protection. Whoever can set it to the highest number stops every release.
- The database limits rollback much more often than security does. First a version that understands both old and new schema, then the change, then removing the old (CD ch. 12).
- A rollback that needs more steps than a release will not be used in time. Use the same way for both.

**Read:** BSRS ch. 9 p. 192-200

## 24.9 Recovery

| Topic | Remember | BSRS |
|---|---|---|
| Speed | Build the update so that it can be fast, then limit it by a setting. In an emergency only the setting changes | p. 186-188 |
| Revoking keys | Plan it before it is needed. Protect it against revoking everything: a server refuses a list that contains itself | p. 200-203 |
| Clock time | Certificates that expired during the outage block the repair. Know the expiry dates, and do not switch off checking to get going again | p. 190-191 |
| Known state | Without a description of how it should be, nobody can say what was changed. Configuration in a repository, compared regularly with reality | p. 204-206 |
| Backup | Only restoring counts. Practise it, measure the duration, check the integrity while restoring | p. 208-209 |
| Deleted data | A restored backup brings back what had to be deleted. Keep the list of deletions and apply it afterwards | p. 209 |
| Start from zero | Can everything be built again, or does A need B and B need A? | p. 208 |

**Remember**
- After an attack, recovery is different from recovery after a mistake. Secure the evidence first, and do not show that you have noticed before you know how far it goes (BSRS p. 186, more in ch. 17 and 18).
- Messages already sent do not come back with a backup. Compare with the partners after every restore: what did they receive, what do we know of?

**Read:** BSRS ch. 9, ch. 16 for preparation

## 24.10 Safe by construction

**Gist:** A whole class of mistakes disappears if the unsafe form cannot be written. This is stronger than a rule in a guideline.

| Mistake | Construction |
|---|---|
| SQL injection | Only parameters, never text put together. Sort columns come from an `enum`, since they cannot be parameters |
| Swapped arguments, wrong unit | Own types, see [2.7](02-domain-modeling.md#27-making-illegal-states-unrepresentable) and [17.1](17-kotlin-solutions.md#171-money-type) |
| Secret in the log | Type whose `toString` hides the value, below |
| Forgotten permission check | One place through which all calls pass, and which denies by default |
| Own encryption | None. A library with few and safe options |

```kotlin
class Secret(private val value: String) {
    /** The name is easy to find in a review. */
    fun reveal(): String = value

    override fun toString(): String = "***"
}

enum class PaymentOrder(val column: String) { DATE("booked_at"), AMOUNT("amount") }

fun paymentsSql(order: PaymentOrder): String =
    "SELECT id, amount FROM payment WHERE account_id = ? ORDER BY ${order.column}"
```

`Secret` is deliberately not a `data class` and not a `value class`. A `data class` containing it prints `***` for this field (tested). It has no `equals`: comparing secrets needs `MessageDigest.isEqual`, which takes the same time for every wrong value of equal length.

BSRS (p. 252) builds SQL only from text that is fixed at compile time and checks this through a type in Go. Kotlin cannot express "only a literal" in a type. Here a rule for static analysis is the substitute.

**Read:** BSRS ch. 12 | SecDesign ch. 4-5

## 24.11 Checklist

- [ ] What is the worst thing one person can do with one command?
- [ ] Does every job have its own account with its own rights?
- [ ] Is it tested what each role may **not** do?
- [ ] Does the approval cover the content, and is it checked when executing?
- [ ] Is every emergency access noticed, and was it practised this year?
- [ ] Is it decided for every check what happens if it is not available?
- [ ] Is there a `catch` that lets something pass?
- [ ] Does the audit log survive a person with administrator rights on this server?
- [ ] From which commit does the running version come, and who checked that?
- [ ] Can a release be taken back, and down to which version?
- [ ] When was a backup last restored, and how long did it take?
- [ ] Which certificate expires next?

---

[Project](../README.md) | [Overview](README.md)
