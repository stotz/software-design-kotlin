plugins {
    id("kotlin-common-conventions")
    `java-library`
    alias(libs.plugins.kover)
}

java {
    withSourcesJar()
}

dependencies {
    // api(...)            exposed to consumers of this library
    // implementation(...) internal to this module
    api(project(":domain"))
    testImplementation(libs.mockk)
}

// ============================================================================
// Coverage gate (Kover). The verification rule is a ratchet: the 50 percent
// bound is a deliberately conservative starting floor, not the ambition -
// raise it toward the measured value after each coverage run, so the gate can
// only ever tighten. The filter excludes are the project-specific part:
// exclude code whose execution coverage lives outside unit tests (generated
// stubs, integration-only code), because measuring it in a unit-only run
// would only produce noise.
// koverVerify runs after every `test` invocation; koverHtmlReport writes
// build/reports/kover/html.
// ============================================================================
kover {
    reports {
        verify {
            rule("line coverage of unit-testable logic") {
                minBound(50)
            }
        }
    }
}

tasks.test {
    finalizedBy(tasks.named("koverVerify"))
}
