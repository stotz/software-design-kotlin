plugins {
    id("kotlin-common-conventions")
    `java-library`
    alias(libs.plugins.kover)
    alias(libs.plugins.pitest)
}

java {
    withSourcesJar()
}

dependencies {
    // api(...)            exposed to consumers of this library
    // implementation(...) internal to this module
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

// ============================================================================
// Mutation tests (PIT): changes the bytecode and checks that a test fails.
// Runs only on request, never as part of `build`:
//   ./gradlew :domain:pitest
// Report: build/reports/pitest/index.html
// No threshold on purpose: read the survivors, do not chase a number.
// Background: docs/11-testing-and-tdd.md, section 11.8.
// ============================================================================
pitest {
    pitestVersion = libs.versions.pitest.asProvider()
    junit5PluginVersion = libs.versions.pitest.junit5
    // The launcher comes from java-common-conventions and matches the JUnit version
    addJUnitPlatformLauncher = false

    targetClasses = setOf("ch.typedef.design.domain.*")
    // Money calculates with BigDecimal, which the default mutators ignore
    mutators = setOf("DEFAULTS", "EXPERIMENTAL_BIG_DECIMAL")
    // No avoidCallsTo for kotlin.jvm.internal: it drops every mutation on a line that contains such a call, and the
    // compiler adds one to nearly every calculation with a Java type. `+` and `-` of Money would not be checked.

    outputFormats = setOf("HTML", "XML")
    timestampedReports = false
}
