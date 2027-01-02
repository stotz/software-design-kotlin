pluginManagement {
    repositories {
        gradlePluginPortal()
    }
}

rootProject.name = "software-design-kotlin"

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    // Repositories: default Maven Central; set repository_url (--config) for an
    // internal mirror or offline repo (plugins: plugin_repository_url).
    repositories {
        mavenCentral()
    }
}

// Subprojects are added here by 'gradleInit subproject' command
// Example: include("api", "core", "ui")
include("domain")
include("patterns-gof")
include("di")
include("concurrency")
include("integration")
