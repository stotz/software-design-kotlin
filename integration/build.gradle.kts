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
    testImplementation(libs.h2) // production code knows only javax.sql.DataSource
}

// ============================================================================
// Coverage gate (Kover): at least 90 percent line coverage. Exclude only code
// that unit tests cannot reach, with a reason next to the exclude.
// koverVerify runs after every `test` invocation; koverHtmlReport writes
// build/reports/kover/html.
// ============================================================================
kover {
    reports {
        verify {
            rule("line coverage of unit-testable logic") {
                minBound(90)
            }
        }
    }
}

tasks.test {
    finalizedBy(tasks.named("koverVerify"))
}
