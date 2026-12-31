# software-design-kotlin

[![Kotlin](https://img.shields.io/badge/Kotlin-2.5.0-7F52FF.svg?logo=kotlin)](https://kotlinlang.org)
[![Gradle](https://img.shields.io/badge/Gradle-9.9.4-02303A.svg?logo=gradle)](https://gradle.org)
[![JDK](https://img.shields.io/badge/JDK-25-ED8B00.svg?logo=openjdk)](https://openjdk.org)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

> A multi-module Kotlin project generated with [gradleInit](https://github.com/stotz/gradleInit).

---

## 📋 Table of Contents

- [Prerequisites](#-prerequisites)
- [Build](#-build)
- [Test](#-test)
- [Project Structure](#-project-structure)
- [Adding Subprojects](#-adding-subprojects)
- [Convention Plugins](#-convention-plugins)
- [Push to GitHub](#-push-to-github)
- [Resources](#-resources)
- [Version](#-version)

---

## 🔧 Prerequisites

- JDK 25 or higher
- Gradle (wrapper included)

## 🏗️ Build

```shell
./gradlew clean build
```

Build with Git information in JAR manifest:

```shell
./gradlew clean build -PenableGitInfo=true
```

## 🧪 Test

```shell
./gradlew clean test --rerun-tasks
```

Verbose test output:

```shell
./gradlew clean test --rerun-tasks -PverboseTests=true
```

## 📁 Project Structure

```
software-design-kotlin/
  settings.gradle.kts      # Project settings
  build.gradle.kts         # Root build file (intentionally minimal)
  gradle.properties        # Shared Gradle properties
  gradle/
    libs.versions.toml     # Centralized version catalog (jdk, kotlin, ...)
  buildSrc/                # Convention plugins
    src/main/kotlin/
      java-common-conventions.gradle.kts
      kotlin-common-conventions.gradle.kts
  domain/                  # Kotlin Library (subproject)
  patterns-gof/            # Kotlin Library (subproject)
  di/                      # Kotlin Library (subproject)
```

## ➕ Adding Subprojects

Use gradleInit to add subprojects:

```shell
gradleInit subproject api --template ktor
gradleInit subproject core --template kotlin-single
gradleInit subproject ui --template kotlin-javaFX
```

Each subproject will:
- Be created in its own directory
- Use shared conventions from buildSrc
- Have dependencies merged into libs.versions.toml
- Be added to settings.gradle.kts

## 🔌 Convention Plugins

All subprojects should apply the common conventions:

```kotlin
plugins {
    id("kotlin-common-conventions")
}
```

---

## 🚀 Push to GitHub

Your project is ready to push to GitHub!

### Option 1: Create new repository on GitHub

1. Go to https://github.com/new
2. Repository name: `software-design-kotlin`
3. **DO NOT** initialize with README, .gitignore, or license
4. Click 'Create repository'
5. Then run:

```shell
cd software-design-kotlin

# Using HTTPS (easier, requires username/password or token)
git remote add origin https://github.com/YOUR_USERNAME/software-design-kotlin.git
git branch -M main
git push -u origin main

# OR using SSH (recommended, requires SSH key setup)
git remote add origin git@github.com:YOUR_USERNAME/software-design-kotlin.git
git branch -M main
git push -u origin main
```

### Option 2: Using GitHub CLI (recommended)

```shell
cd software-design-kotlin
gh repo create software-design-kotlin --public --source=. --push
```

### Option 3: Push to existing repository

```shell
cd software-design-kotlin

# HTTPS:
git remote add origin https://github.com/YOUR_USERNAME/YOUR_REPO.git

# OR SSH:
git remote add origin git@github.com:YOUR_USERNAME/YOUR_REPO.git

git branch -M main
git push -u origin main
```

> **💡 Tip:** SSH Setup: https://docs.github.com/en/authentication/connecting-to-github-with-ssh

Verify committed files:

```shell
git status        # Should be clean
git log --oneline # Should show initial commit
git ls-files      # Show all tracked files
```

---

## 📚 Resources

- [Kotlin Documentation](https://kotlinlang.org/docs/)
- [Gradle Documentation](https://docs.gradle.org/)
- [Gradle Multi-Project Builds](https://docs.gradle.org/current/userguide/multi_project_builds.html)
- [Convention Plugins](https://docs.gradle.org/current/userguide/sharing_build_logic_between_subprojects.html)
- [Version Catalogs](https://docs.gradle.org/current/userguide/platforms.html)

---

## 📄 Version

ch.typedef.design:software-design-kotlin:0.1.0

## Legacy toolchain (Java 8 / 11)

The project toolchain is `jdk` in `gradle/libs.versions.toml`; the JDK that runs Gradle
is independent (`gradle/gradle-daemon-jvm.properties`, default 25). For a legacy module:

```toml
jdk = "8"
# JUnit 6 requires Java 17: pin the last Java-8 line (platform is versioned 1.x there)
junit = "5.13.4"
```
```toml
junit-platform-launcher = { module = "org.junit.platform:junit-platform-launcher", version = "1.13.4" }
```

Make the JDK discoverable in `gradle.properties`
(`org.gradle.java.installations.fromEnv=JAVA_HOME_8_X64`) and set that variable on each
machine; CI platforms set `JAVA_HOME_<major>_X64` automatically. Verify with
`./gradlew -q javaToolchains`. The pin falls away when the toolchain moves to 17+.
