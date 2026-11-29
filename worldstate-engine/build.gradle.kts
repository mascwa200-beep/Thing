// The World State backend (docs/world-state/PLAN.md): a command-line Kotlin/JVM application that the
// `world-state` workflow runs on a GitHub Actions runner. It ingests, writes, verifies and publishes
// versioned JSON payloads to a release, which the app reads.
//
// ⚠️ Nothing depends on this module and it never will: it is an `application`, not a library, and no
// APK or MSI contains it. That is what lets `android-build.yml` ignore `worldstate-engine/**` safely —
// checked, not assumed: no build file in the repository declares `project(":worldstate-engine")`.
//
// Phase 3 adds a pure `:core:worldstate` holding the payload types, shared with `:app` and `:desktop`.
// Until then the types live in `dev.mascwa.worldstate.payload` here and move with `git mv`, so there is
// one definition at every point.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

kotlin {
    // 21: the runner's JDK and the one this repository builds `:desktop` with. Nothing shares a JVM
    // process with this, so there is no reason to target the Android modules' 17.
    jvmToolchain(21)
}

application {
    mainClass.set("dev.mascwa.worldstate.engine.MainKt")
    applicationName = "worldstate-engine"
}

dependencies {
    // Deliberately the only runtime dependency. HTTP uses the JDK's own java.net.http client: the
    // engine talks to two JSON APIs, and a second HTTP stack would be one more thing to keep current.
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}
