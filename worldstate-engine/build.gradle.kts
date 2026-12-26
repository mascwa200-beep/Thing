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
    // HTTP uses the JDK's own java.net.http client: a second HTTP stack would be one more thing to keep
    // current.
    implementation(libs.kotlinx.serialization.json)
    // The state file (DEV-03): one SQLite database, carried between runs as a release asset.
    //
    // ⚠️ Written as a plain coordinate rather than a version-catalog entry on purpose.
    // `gradle/libs.versions.toml` is never in `android-build.yml`'s paths-ignore, so an entry there would
    // rebuild and republish LCARS, and the phone downloads every published build in full (about 660 MB)
    // for a change that cannot reach it. Nothing else in the repository uses this library.
    implementation("org.xerial:sqlite-jdbc:3.55.0.0")
    // Sentence embeddings on the runner (§9.3 step 3): all-MiniLM-L6-v2 through ONNX Runtime, CPU only.
    // A plain coordinate for the same reason as above. The model itself is not in the repository: the
    // workflow downloads it at a pinned revision and checks its hash.
    implementation("com.microsoft.onnxruntime:onnxruntime:1.32.0")
    // Main-text extraction for fetch and ground (§9.6). Already in the version catalog for :core:telemetry,
    // so the catalog itself is unchanged and no app build is set off.
    implementation(libs.jsoup)
    testImplementation(libs.junit)
}

tasks.test {
    // A skipped test is printed, so the run's log shows whether the model tests really ran: they skip
    // without WORLDSTATE_MODEL_DIR, and a green run proves nothing until that line is absent.
    testLogging {
        events("skipped", "failed")
    }
}
