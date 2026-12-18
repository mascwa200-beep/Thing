# CLAUDE.md — LCARS: standing rules and handoff

Claude Code loads this file into every session and every subagent, so it holds only what every session
needs. It must stay under **40 KB**. The old 1.3 MB version exhausted the owner's usage limit.

**The full project log** up to 30 November 2026 is `docs/history/CLAUDE-archive-2026-11-30.md`. It is
1.3 MB and frozen. Its index, `docs/history/INDEX.md`, gives every heading with its line number. Read a
range with `sed -n 'A,Bp'`, or grep the archive by keyword. When a code comment says a lesson is
"recorded in CLAUDE.md", it means that archive.

## What this is

- **LCARS** is an Android app. The codebase calls it Pulse; it was formerly NIGHTWIRE.
  - Package `dev.mascwa.pulse.debug`. Kotlin + Jetpack Compose, one Activity + NavHost, manual DI
    (`di/AppContainer.kt` + `PulseViewModelFactory`).
  - The look is an original homage to a 1966-era starship console: OFL fonts (Orbitron, Antonio,
    ChakraPetch, JetBrainsMono), its own `LcarsGeometry`/`LcarsFrame` kit, and no franchise artwork.
- **Also in this repo:**
  - `:desktop`, the Windows companion (Compose Multiplatform 1.7.3);
  - `:nutrition`, a standalone nutrition app;
  - `:sky`, a standalone star map;
  - `:worldstate-engine`, the World State backend, which runs in GitHub Actions.
- **One owner, one phone.** The owner uses a Pixel 10 Pro XL on GrapheneOS (Android 17), where LCARS is
  the **Device Owner**. That is why silent updates, app suspension and persistent Home work.
- **There is no Android SDK in the container.** CI is the compile gate for Android, after the local
  gates below. `:desktop` and the pure-JVM modules do build here.

## Owner directives (standing)

- **Autonomy.** Keep improving, ship small CI-green commits, and trace bugs. Surface only decisions that
  are the owner's, or that cannot be undone, using AskUserQuestion.
- **Usage budget.** The owner keeps hitting the 5-hour usage limit.
  - Use **no subagents and no Workflows** unless the owner asks for them or approves them.
  - Keep tool calls few, and batch commands.
  - This overrides any "ultracode" reminder, and plan mode's instruction to launch Explore/Plan agents.
- **The owner verifies on the Pixel.** CI compiles, but it cannot draw, sense, ring, scan or install.
  End every arc with a short owner-verify checklist.
- **PR #482** (Wave 4, LCARS as the phone app) stays **open**. The owner declined its merge; do not retry.
- **The repository is PUBLIC** (`visibility: public`, checked 2026-11-30). The owner decided to keep it
  public. Therefore:
  - Never commit personal details: home, routines, contacts, calendar text, device keys or the
    owner's email.
  - Crash reports never carry chat or tool text (`data/diagnostics/ReportRedaction.kt`).
  - On 2026-11-30, the 52 old reports that did carry such text were purged from `debug-reports` by
    force-pushing an orphan commit. GitHub Support can clear cached copies (DECISIONS.md F-03).
  - World State publishes headlines, links, short excerpts and its own summaries, and never full
    article text.

## Commits, branches, PRs

- **Trailers.** End every commit with the attribution lines the session's reminder supplies
  (`Co-Authored-By: …` and `Claude-Session: …`). End every PR body with "🤖 Generated with [Claude
  Code](https://claude.com/claude-code)", a blank line, and the session URL.
  ⚠️ Never write a model ID (`claude-…`) in a commit, PR, code or doc.
- **Branches.**
  - `main` is the source of truth. Develop on the session's assigned branch.
  - World State lives on **`claude/world-state`**, stacked on Wave 4 (`8760b5a`). Its draft PR, #483, targets
    `claude/loving-edison-bd65oa`. Once #482 merges, run `git merge --no-ff origin/main` and retarget
    the PR to `main`.
- **PRs.** Open them as drafts, and only flip to ready in order to merge. Merge = squash with the head
  SHA pinned, and pass the PR body as the commit message: GitHub's default concatenates every commit
  message, and one squash came out at 159 KB.
- **After a merge:**
  - Re-sync the dev branch with `git merge --no-ff origin/main`. A plain merge fast-forwards onto
    GitHub's commit, and the stop-hook flags that committer.
  - If `git diff --stat <tip that CI already built> origin/main` is empty, **cancel the `main` runs**.
    They would republish byte-identical apps under new version codes, and the phone downloads every
    one.
- **Force-pushing.** Never, without the owner's explicit OK. If a push is rejected, fetch and merge
  rather than rebase. Push with `git push -u origin <branch>`, retrying network errors 4 times.
- **Push protection.** Build realistic secret-shaped test fixtures from parts. Never click "allow secret".
- **Staging.** Stage paths individually, then read `git status`. A `git add` naming a path that no
  longer exists aborts the WHOLE add; this has bitten four times.
  - To commit part of a file that holds two slices, stage a blob (`git hash-object -w`, then
    `git update-index --cacheinfo`), export the index (`git checkout-index -a --prefix=<dir>/`) and run the
    suite on the export. Production runs the branch head, so what is committed must be what was tested.
- **Commit and push each verified slice at once.** Verified-but-local work has been lost twice, when
  the container was reclaimed during a wait. A wait includes plan mode, a question or an approval
  prompt.
- **GitHub access.** The GitHub MCP is retired; use `gh api` (REST only — GraphQL is refused).
  - Checks: `gh api repos/mascwa200-beep/Thing/commits/<sha>/check-runs`.
  - Runs: `gh api 'repos/mascwa200-beep/Thing/actions/runs?head_sha=<sha>'`.
  - A job's log URL can be fetched with curl once the job has finished. A 215-byte `BlobNotFound`
    means it is not uploaded yet.
- **Waiting.** End the turn, or use Monitor with an until-loop; foreground `sleep` is blocked. `date -u`
  is the only clock. Re-read it after anything that waited on the owner.
- **When the owner says a feature "doesn't work"**, read the newest report on `debug-reports` first.
  Its `build:` line often shows the phone is simply on an older build.

## Build, CI, release

- **Pipeline.** `android-build.yml` runs unit tests, then `assembleRelease`, then the packaging
  checks, then publishes `app-release.apk` to the rolling **`latest`** release.
  - It runs on every push to any branch except `debug-reports`.
  - "Run unit tests" is the `:app` compile gate (about 3 min). The APK step takes about 7–9 min more.
  - `concurrency: cancel-in-progress`: a new push supersedes the run in flight.
- **R8 is ON** (`isMinifyEnabled = true` since PR #328). Keep rules live in `app/proguard-rules.pro`.
  - Python reaches Kotlin through `jclass('…')`. A CI step derives those names from
    `app/src/main/python` and fails the build if R8 renamed one.
  - ⚠️ An `nm` check of a JNI symbol proves the native half only, never the DEX half.
- **Identity.** The release build keeps the debug identity: suffix `.debug`, signed with the
  **committed** `app/debug.keystore`. `versionCode` = `github.run_number`. compileSdk/targetSdk 35,
  AGP 8.7.3, Kotlin 2.0.21. minSdk is 31 for `:app`, 26 for `:nutrition` and 23 for `:sky`; NewApi is
  promoted to fatal in lintVital.
- **Rolling releases, one tag each**, because the release NAME is where each updater reads its build
  number:

  | Tag | What it holds |
  |---|---|
  | `latest` | LCARS, about 705 MB: `food.db` 571 MB + `stars.skycat` 295 MB |
  | `sky-latest` | Star Map, about 291 MB |
  | `nutrition-latest` | Nutrition, about 180 MB; its food database is a separate downloadable pack |
  | `desktop-latest` | Windows MSI, installed per user |
  | `world-state`, `world-state-staging` | World State payloads (production hourly, staging per push); state on `<tag>-data` |

- **Auto-update.** The phone updates itself with no tap: it is the device owner, and
  `PackageInstaller` + `ApkInstaller` do the install. It does so on unmetered networks while the app is
  not in front, via `RefreshWorker`, or on `onStop`. `unconfirmedUpdateCode` breaks install loops.
  ⚠️ **Every published build is a full download for the owner**, so batch pushes.
  ⚠️ **The phone follows the last branch built.** A push build of ANY branch publishes to `latest`, so a
  build of `main` or of Wave 4's branch replaces World State's on the phone. Give a push to `main`, and a
  sync merge into another branch, `[skip ci]`.
- **`paths-ignore` in `android-build.yml`:** `CLAUDE.md`, `docs/**`, `scratchpad/**`, `desktop/**`,
  `sky/**`, `nutrition/**`, `worldstate-engine/**`, `tools/worldstate/**`, plus the other workflows'
  own files.
  - ⚠️ It skips a run only when EVERY changed path matches.
  - `settings.gradle.kts`, the root build files, `gradle/**` and `core/**` are never ignored.
  - The other workflows use allowlists (`paths:`).
- **Caches are branch-scoped.** A branch reads its own caches and `main`'s, and an entry is evicted
  after 7 days unused. Keys are emitted once and shared.
  - The **food database** takes about 8 min to build, and is shared by the android and nutrition
    workflows.
  - The **star catalogue** (Gaia DR3, G<15, 36.9M stars) is built by `.github/actions/star-catalogue`,
    which takes 65–100 min cold.
  - ⚠️ Since 2026-11-29 the Gaia TAP service has been **down for DR4 preparation**. It answers HTML,
    which the builder reads as 0 stars, and the cache has expired. So **every LCARS and Star Map build
    fails at "The star catalogue"**.
  - ⚠️ That step runs **before** "Run unit tests", because `SkyCatalogBundleTest` reads the asset. So
    during the outage CI compiles nothing, and the local gates are the only compile check.
  - When Gaia returns, dispatch `sky-catalogue.yml` on `main`, or re-run a failed build.
  - An open option is a fallback that copies `stars.skycat` out of the published Star Map APK, where it
    is stored uncompressed.
- **Public repo.** Standard GitHub-hosted Actions minutes are free, as far as is known.
- **Native code.** `liblcarsnative.so` holds whisper.cpp `v1.9.2` + llama.cpp `b10276`, a **matched
  ggml pair**: pick pins by diffing the two `ggml/include` directories. It also holds quickjs-ng
  `v0.16.0`; **do not lower it**, because older versions time out on YouTube's player.
  `ndkVersion` must equal the CI `sdkmanager` string.
- **Chaquopy.** The block is top-level `chaquopy {}`, and the setting is the property
  `version = "3.12"`. Pinned: yt-dlp 2026.07.04, plus yt-dlp-ejs matching its `vendor.VERSION`. The
  configuration cache is off.
- **`debug-reports` branch.** The phone (`DebugUploader`), nutrition and desktop apps upload scrubbed
  crash reports there, and app workflows skip it. The branch is **public**.

## Modules (where things live)

**Shared modules**
- **`:core:telemetry`** — plain JVM, the pure cores, CI-tested. Phone and desktop both depend on it,
  and there are no mirrors (since `f07953b`). The only Android import is `DeviceContextProvider`.
  - ⚠️ A JDK API newer than Android's minimum compiles here and crashes on a phone, so check its API
    level. `Math.floorDiv` is fine: R8 backports it.
- **`:core:feeds`** — plain JVM: HTTP, `DiskCache`, 22 repositories, `FeedDate`.
- **`:core:database`** — Room: `JarvisDatabase` (destructive migration) and `TranscriptDatabase`.
- **`:core:health`** — nutrition and body; shared by the HEALTH tab and `:nutrition`.
- **`:core:sky`** — the star-map engine, assets and `SkyChart`.
- **`:core:update`** — self-update, crash reporter, `Breadcrumbs`, `DeviceProbeReader`.
- **`:core:scan`** — barcodes, via ML Kit plus a ZXing fallback.
- **`:core:model-inference`** — cloud via OpenRouter, or on-device.

**The app's subsystems**
- **Assistant:** `jarvis/agent/AgentOrchestrator`, with tools in `AppContainer.agentTools`.
- **Oracle:** `core:telemetry/Oracle.kt` + `data/oracle`.
- **Sensorium and the acting layer:** `AmbientRules` + `AmbientActuator`. `AmbientAction` is a CLOSED
  enum of holds with ceilings.
- **Widget:** `widget/LockWidgetProvider`. Its class name is persisted identity; never rename it.
- **Lock board / home console:** `feature/lockboard`, `feature/lcarsboard`, `feature/launcher`.
- **Keyboard:** `feature/keyboard`. **Phone:** `feature/phone` (Wave 4).
- **Library and study:** 865 guides in `app/src/main/assets/survival`. Content waves are PARKED; that
  is the owner's call.
- **Theater:** Chaquopy + yt-dlp + QuickJS.
- **Interrogator:** whisper + llama, local only and NEVER through `RoutingInferenceEngine`.
- **Self-coding:** `data/selfcode`.

**Tandem rule.** Reading and knowledge surfaces (library, study, search, news, sky, settings search)
go to `:desktop` too. Sensors, GPS, notifications and telephony do not.

## Invariants (never weaken)

- **Self-code human gate.** Only `ApprovalGate.apply` calls `SelfCoder.commit`.
  `GitHubRepo.isProtected` (CI, signing, manifest, gate, self-coder) is never editable by the loop.
- **Secrets.**
  - `AppSettings.allSecretValues()` is the one list of secrets.
  - `SecretScrub` cleans every outbound diagnostic.
  - `SettingsBackup` blanks secrets on export and keeps the device's own on restore.
  - Each new secret goes into all three, which `CredentialCoverageTest` enforces.
- **Diagnostics carry no personal content.**
  - Activity labels in reports go through `ReportRedaction`.
  - The keyboard and phone record nothing: `KeyboardRecordsNothingTest`, `PhoneRecordsNothingTest`.
  - Interrogator transcripts never leave the device.
- **Emergency calls never depend on LCARS.** Telecom hands them to the BUILT-IN dialler, which is never
  paused (`AppSuspension`). SOS dials the built-in dialler by package.
- **Every lock or takeover has a way out:** the emergency dialler, plus a release.
  - Device-policy powers are holds with ceilings, and survive a crash by being reconciled at start.
  - The persistent default Home has a crash-loop guard.
- **World State.**
  - No third-party key ships in the app (G-01).
  - Personal profile data stays on the phone (G-10).
  - While the daily stop is $0, the engine refuses any model ID not ending `:free`.
  - Full article text is never stored or published.

## How to verify (cheapest first)

- **Gate chain.** `tools/check_changed.sh` derives the changed files from git and runs:
  import → duplicate declarations → composition locals → parse → resolve → workflow expressions →
  `:core:health` compile.
- **The other gates in `tools/`:**
  - `kotlin_import_check.py` also catches lowercase `dp`/`sp`, `::class`, and names inside templates.
  - `kotlin_missing_return.py` · `workflow_expr_check.py` · `module_dep_check.py` ·
    `cross_module_internal_check.py` · `check_aar_metadata.py` · `run_notifid_test.sh` ·
    `nutrition_compile_check.sh` · `kotlin_jvm_check.sh` · `compose_scope_check.py` ·
    `check_sky_standalone.py`.
  - A broken `${{ }}` expression makes a run with **zero jobs and no log**.
  - An AAR's `minCompileSdk` and AGP floor are invisible to the compile checks; that is what
    `check_aar_metadata.py` reads.
- **`tools/android_compile_check.sh`** compiles against the **public SDK stub** `android.jar`
  (platform-35), plus `-l group:artifact:version` AARs. A KMP library needs its `-android` or `-jvm`
  variant.
  - For Compose, "frontend clean" is the pass: lowering needs the Compose plugin.
  - It must print a verdict; prove it can fail with a planted typo.
  - ⚠️ To ask "is this API public?", `javap` the SDK stub, never Robolectric's `android-all`.
- **`tools/android_resolve_check.sh`** differences unresolved names against HEAD.
  - Expect cascades from: app-module types, androidx, `:core:sky`/`update`/`health`/`database`
    members, generated `BuildConfig`/`R`, NEW files (which have no baseline), and `app/src/test`.
  - Settle each complaint: plant a known-good sibling from the same module and watch it report
    identically, or compile a typed probe. Never shrug.
  - After changing a `:core:feeds` signature, rebuild its classes first:
    `./gradlew :core:feeds:classes --configure-on-demand --no-configuration-cache`.
- **Pure Kotlin locally.** Use kotlinc from `/opt/gradle-8.14.3/lib` (`kotlin-compiler-embeddable`
  2.0.21).
  - The **compiler's own `-cp`** needs kotlin-stdlib, trove4j, annotations-24.0.1 and
    kotlinx-coroutines. Without coroutines it dies before compiling a line and prints nothing, which
    looks like a pass.
  - `@Serializable` needs kotlinx-serialization (runtime + compiler plugin).
  - `:core:telemetry` needs jsoup.
  - Tests use JUnit 4.13.2 + hamcrest.
  - **Assert that classes were produced.** `tools/run_core_test.sh` wraps this for core tests.
- **Desktop.** `./gradlew :desktop:build --configure-on-demand --no-configuration-cache` genuinely
  runs here. Add `--rerun-tasks` when what changed lives outside the module.
  - Gradle's resolution through the proxy is flaky, so the World State engine is checked with kotlinc.
- **Negative-test every load-bearing rule.**
  - First assert the baseline is green, and that the perturbation matched exactly once. Restore under
    `trap … EXIT`, then byte-compare.
  - A green test proves nothing until it has been seen to fail. It is asleep when:
    1. the perturbation never matched;
    2. it touched the code without removing the property;
    3. the fixture never reached the branch;
    4. the assertion was too weak;
    5. the baseline was already failing;
    6. the harness was killed before it restored;
    7. the expectation listed tests the perturbation cannot reach;
    8. it restored a different wrong thing than the real defect.
- **Compute every expected value from the shipped function on real data** before writing the
  assertion. Guessing has been wrong about 25 times.
- **Measure before deciding,** with a live probe, a run over the real corpus, or `javap` on the
  published artifact. Recalled API details have been wrong repeatedly. A number given to the owner to
  decide by is computed from the data first (one was not, 2026-12-17, and it was wrong).
- **A dry run's fake network takes the time the real one takes.** One that answered at once hid what a time
  limit does (the story job, 2026-12-17).

## Recurring traps

**Kotlin**
- A cross-module smart cast fails: hoist to a local `val`. No local gate sees this.
- `/*` inside a KDoc opens a nested comment.
- `Modifier.padding` cannot mix `horizontal` with `top`/`bottom`.
- `internal` is module-scoped, and so is an `internal companion object`.
- A delegated (`by`) property never smart-casts.
- A sealed type is not narrowed by ruling one branch out.
- Adding an enum constant breaks every exhaustive `when`: grep its consumers.
- `Long.inv()` flips all 64 bits.
- `roundToInt` rounds half-up, but `kotlin.math.round` is banker's rounding.
- Inline value-class parameters mangle JVM names: `javap | grep '[-(]'`.

**Compose**
- A `Row` neither wraps nor shrinks; what does not fit is not drawn.
- A lazy list inside an intrinsic-measured dialog throws.
- `LcarsFrame` puts its content in a `Box`.
- A keyed `pointerInput` restarts, which cancels presses.
- An empty `KeyboardActions` handler swallows Done.
- Two keyed lists in one lazy scope must not share keys (`LazyKeyTest`).
- `onPreviewKeyEvent` at the root steals typing.

**Android**
- A background activity start is DROPPED, not thrown.
- `PendingIntent` identity ignores extras, so give each one its own request code.
- A local day is not 86,400,000 ms; use the day helpers and `floorDiv`.
- A `SimpleDateFormat` held as a field is not thread-safe; use `java.time`.
- A `suspend` function runs on its caller's dispatcher, so decode on IO.
- A refused `CallStyle` notice is no notice at all.

**Tooling**
- `pgrep -f` matches its own shell.
- `nohup … &` inside a foreground call gets reaped; use `run_in_background`.
- A `#` line in a workflow `run:` is still parsed for `${{ }}`.
- A script in `/tmp` can shadow a stdlib module.
- `grep -L` exits 1 when a file matched.
- A job that names a missing environment makes GitHub create it, unprotected, with no wait timer
  (`world-state-hourly`, 2026-12-13).
- A python edit script writes at the END, so one failed assertion means nothing was written.
- A rule-break run that is killed leaves its file broken (a worker restart did it on 2026-12-17). After any
  restart, check the files against the hashes taken before the run. `scratchpad/neg2.py` keeps the original
  beside the file it breaks and restores it when it starts.
- A regex rewrite across code it cannot parse silently mangles it.

## World State (current arc — branch `claude/world-state`)

The owner sent a 135-page specification (v1.0, 415 requirement IDs, Phases 0–11). It is built **as
written**; the LCARS kit supplies only the look. **`docs/world-state/PLAN.md` and `DECISIONS.md` win
over this section**; the spec itself is in `docs/world-state/` (PDF + `spec.txt`).

- **Decisions:**
  - **O-01:** GitHub Actions, hourly.
  - **O-02:** personal use.
  - **O-11:** "Free" = **$0**, with alert = stop = 0.
  - **F-01:** GitHub Models was retired 2026-07-30, so the model provider is **OpenRouter `:free`
    models** (Phase 2, secret `OPENROUTER_API_KEY`). While the daily stop is $0, config
    validation refuses any model ID without `:free` (DEV-05).
  - **F-02:** the repo is public and stays public. World State stores and publishes only headlines,
    links, short excerpts and its own summaries. Its releases and inbox branch are public.
  - **DEV-01–04:** the LCARS kit, dark only, SQLite + static `v1.` JSON + hourly runs, free tiers.
  - **U-06:** World State lives **in the News tab**: its own tab after Breaking, and a band atop
    Breaking. Every later reader surface goes into News, never into a menu. The console opens from the
    tab.
- **Engine (`worldstate-engine/`)** — Kotlin/JVM `application`. Its commands are `run` (what the
  workflow calls), `ingest`, `health`, `publish` and `print-config`.
  - Config layers: `default.json` → `owner.json` → `<env>.json`.
  - ⚠️ `default.json` is generated from Appendix B.3. Never hand-edit it; run
    `tools/worldstate/extract_default_config.py --check`.
- **Rules held by tests:**
  - The tag guard is `world-state(-[a-z0-9]+)*`, so the engine can never touch an app's release.
  - `encodeDefaults = true` is load-bearing.
  - Publishing goes manifest-last: `.next`, delete, rename, with one retry on 422.
  - Unknown flags are refused.
  - The budget rule is `spent + estimate <= stop`; STOPPED only when spent > 0.
  - Probes never throw.
  - A run saves the state file (`<release tag>-data`, gzipped, daily snapshots for 14 days) before it
    publishes anything. A damaged state file stops the run and is never saved.
  - **A 2xx is not an answer.** The retired service answered `200 "OK"` to everything, so a probe
    needs a real completion.
  - **A shipped prompt version never changes** (like a shipped migration): its golden answers are kept
    under its name (LLM-10). A change to a prompt's text is a new version.
  - **Golden labels are fixed before the prompt they score is run.** Whoever writes a prompt never labels
    its set alone: two blind labelers work from the owner's words, and a row the owner reviewed changes only
    on the owner's word. A labelers' brief carries the owner's words and no sentence of the prompt's.
  - **After a "not yet", a story is built from the articles the gate has not recorded as reports of the
    lead-up** (U-11, DEV-14, DEV-20): its date, the articles fetched and §9.4's count. The record is each
    article's own (`lead_up_report`), so a merge cannot lose it. Lead-up reports never corroborate the act.
  - **An empty 2xx is not always silence.** A reasoning model thinks against `max_tokens`. One that used its
    whole budget and returned nothing ran out of room: the model client retries it with twice the room, and
    every request gets its prompt's budget times `models.token_budget_factor` (DEV-16). A prompt version's
    own budget never changes. Where no more room can be given (the writer is at the 16,000 cap) the one retry
    asks for low reasoning effort, and a cluster whose draft could not be finished waits for the next runs.
  - **A withdrawn model is dropped.** OpenRouter answers 404 for a free model it no longer serves. The model
    client does not ask it again in that job, and the health line names it. Try a replacement on staging
    (`staging.json`) before `owner.json` moves production onto it.
  - **Every tier has a second model behind it** that answers today (`everyTierHasASecondModelBehindIt`). A
    model that gives no answer twice running is asked last for the rest of its job.
  - **A pass counts only when the deployed gate gave it** (U-12, DEV-17). When `pipeline.gate_definition`
    moves, no story is written on an earlier prompt's pass: such a cluster is read again, after everything else
    that is due. A story already written stands. Moving back is not the reverse.
  - **A run says what its own model requests came to** (the `model answers` finding). None answered, none
    usable, or the day's ceiling used up (before the run or during it) reads DEGRADED.
  - **A candidate definition is scored, not deployed** (DEV-18). `golden.also_definitions` names it on staging,
    and no profile gates by it until the owner's word. Every shipped gate and story prompt's text is pinned by its digest.
  - **A story is re-written when the act arrives** (§9.3 step 4, PIP-07, DEV-19). It is due when its text rests
    on no pass of a gate that requires the act and such a gate has passed one of its clusters. The re-write is
    made from what joined after the story was written, with the writer and checks of a new story. What it
    replaces is kept (`story_revision`), and each changed tag writes a `tag_event` (DAT-05). Once a story, two a
    run, each due story in its turn. A refused re-write is tried three times, then once each time its reports have doubled. One that no model answers does not stop the new stories. **A re-write must still name what the replaced headline named** (a wrong join re-wrote a staging story as another deal).
  - **A fault of form does not lose a story** (DEV-19, a deviation from §14.13 the owner approved). On the retry
    a faulty quote or cover line is dropped. A draft refused for a length or a count alone is tried again at the
    next three runs. Facts are as strict as ever.
  - **A schema change is a side table, never a column.** SQLite's DROP COLUMN does not give back a table's exact
    text, and every migration's down has to restore the schema exactly (ARC-18).
  - **A fault in a shipped step is fixed forward.** An older engine refuses a newer state file, so the code
    cannot be reverted alone. Stepping production's state below V11 drops the marks of the re-written stories,
    and on the way up every one of them is due again (DEV-20).
  - **Merging clusters (DEV-15; production too since 12-17).** Nothing merges without the fast model's answer, and a
    "different" stands. A cluster with a story never merges. The gate reads a merged cluster again before a
    story is written from it, and every merge logs the articles it moved.
  - **The judge's lead-up side is taken only where the facts allow it (DEV-22, `prompt.merge.v2`).** The cluster
    named has to be the one seen first, and the gate's latest verdict on it must not be a pass by a gate that
    requires the act; otherwise the pair is kept apart. The articles recorded are that side's as the judge read
    it. An earlier version's "different" is asked once more under a later one, never the other way.
  - **The pairs of a held act are asked first (U-15, `pipeline.merge_held_first`).** A held act has no story, an
    open hold as a single source, and a latest verdict that is a pass by a gate that requires the act.
  - **What the attach judge can settle does not wait behind the writer** (U-14, fixed forward 12-17). After the
    slow work up to twelve waiting clusters a run are put to the judge, closest first
    (`pipeline.attach_asks_per_run`). An unusable answer settles nothing. Read each run's joins by headline.
  - **A number and a name are read however they are written.** "838MW" is 838, "$920m" is 920 million and "four
    hundred seventy" is 470, in the sources and in a draft; "G20" is a name. A hyphen between words is read as a
    space ("Indonesia-EU" names both), accents do not matter, "U.S." grounds "US" and "Dec. 23" is a date; "EU" from "European Union" is still refused.
  - **"will", "won't" and "going to" are a fault only in a sentence that names no speaker (U-16, DEV-23).**
    Every other forecast word and every judgment word is refused outside quotes, whoever said it.
- **CI.** `world-state.yml` runs on pushes to `claude/world-state` (engine paths only).
  - **Production runs hourly as a chain** (U-09, #486). `world-state-schedule.yml` on `main` calls
    `world-state.yml@claude/world-state` with `environment: production`, publishes to `world-state` and
    keeps its state on `world-state-data`.
    - Its `next` job waits on the `world-state-hourly2` environment's 55-minute timer, then dispatches the
      workflow again. A manual dispatch starts the chain. Running since 2026-12-13 21:29 UTC.
    - ⚠️ GitHub's `schedule:` fires rarely and late for this repo (twice by 12-17), so the cron is only a
      backstop. A scheduled run that starts while the chain waits takes the chain over, so production can
      start sooner than 55 minutes after its last run, and before staging has finished a push.
    - A change to that file may carry `[skip ci]`; without the skip, android-build builds `main`.
    - This session's proxy refuses the environments API.
  - The repo variable `WORLD_STATE_ENABLED=false` pauses everything.
- **Status.** Phases 0 and 1 are done (Phase 1 on 2026-12-15; production's `ingestion` flag is on; detail in
  `docs/history/2026-12-15-world-state-phase-1.md`). The Guardian stays off until its terms are read.
  - Phase 2 (U-08: the spec's order): P2.1–P2.6 are shipped (model client, gate, fetch, stories, payloads,
    the gate's golden set and its runner). The detail of 12-16 and 12-17 is in `docs/history/`.
  - **The gate judges consequence, and something has to have happened** (U-10, U-11; DEV-13, DEV-14).
    `pipeline.gate_definition`: `"u12"` is `prompt.gate.v4`, on staging and in production since 12-17 (U-14);
    `"u11"` is v3, `"u10"` v2, `"spec-1.0"` the first gate. `"u21"` (`prompt.gate.v5`) and `"u21b"` (v6) are candidates that staging scores (U-21,
    DEV-25, DEV-26): an act of the government of one state, county or city passes only when it matters beyond that
    place; v5 read that as anything local. A figure stays under MEASURED_TREND: the owner kept two such rows. Both profiles write with `prompt.story.v3` (U-17, `pipeline.story_prompt`). One test reads both real profiles
    (`theDefinitionSwitchPicksTheGateAndStoryPrompts`).
    - A rejection that was "not yet" is marked. Those clusters are kept and read again as they grow; routing
      them to forecast nodes is Phase 6 (the owner chose "hold now, route later").
    - Labels (`gate-v1`, **the owner's since U-13**): 22 of 200 pass, and a row changes only on the owner's
      word.
    - **Gate scores on Nemotron 3.5 Super VL** (targets 0.80, 0.70): v3 0.80/0.55 on the owner's 200 and
      0.81/0.46 on the 96 fresh; v4 0.80/0.73 (its wording had those rows in view) and 0.88/0.50; v5 1.00/0.46 and 0.93/0.64 (recall under its target), losing two plants in one place. A golden
      set is answered only by the model it is named for (DEV-14). Tools in `tools/worldstate/`:
      `score_gate_golden.py <state.db>`, `gate_verdicts.py <state.db> <since> [prompt]`.
    - **Models (DEV-16).** `owner.json`: Nemotron 3.5 Super VL (fast tier: gate, merge judge, attach judge) and
      Nemotron Ultra (main tier: stories), each behind the other. Of the account's 1,000 free requests a day
      production's ceiling is 600 and staging's 400 (a test holds the sum). ⚠️ Past its ceiling a run does no
      model work and reads DEGRADED until 00:00 UTC; staging's golden sets use its 400 by midday.
    - **Production** starts about every 105 minutes: a run takes about 48 (merge 6 to 10, gate 11 to 15,
      stories 25) and the chain's 55-minute timer (the owner's) starts when it ends.
    - **Merging (DEV-15):** production under `prompt.merge.v1`, six batches of ten pairs a run, held acts'
      pairs first: 369 of its first 391 merges are one event, 8 wrong, 14 doubtful; about 2,950 pairs wait.
      ⚠️ **Read a merge by its outlets as well as its headlines:** a headline does not name its country or
      state or company (Ghana's producer prices with the United States'): 7 of the 8 wrong merges. No tool
      takes a merge apart yet. 
      **A round-up is the same event as a story in it (U-20).** The first two prompts say the opposite, so
      **staging's judge is `prompt.merge.v3`** (DEV-24, since 12-18): v2 with that ruling and a narrower
      lead-up side, scored by `merge-v3` and `merge-live-v3` (the owner's two rows). Under v3: golden 0.99/0.93 and 1.00/0.90; live, 83 of 92 one event and 4 wrong, each one kind of thing in two places. Production moves on the owner's word, after the judges see the outlets.
      Next: show both judges the outlets (the golden sets hold headlines only). ⚠️ A cluster whose headlines name nothing cannot join a story (a second Nigeria grid story, 12-18).
    - **The writer is the narrowest place.** Count from `model_call`, by prompt, first drafts and retries
      apart: v3 stands at 26 of 104 there and 6 of 25 on staging. A
      draft takes 1.5 to 4 minutes. **The job has 25 (U-18, `pipeline.story_minutes` in `owner.json`; its
      record's `minutes` says what a run gave it) and gives the writer at most eight clusters a run (U-19,
      `stories_per_run`; five until then)**, both read strictly. The main model passed 11 of 33 drafts on the evening of 12-17 and 6 of 43 in the first three runs of 12-18. A script refused for its sentences is told how it was read ("U.S." counts as an end).
      **Staging's writer is the fast model, on trial since 12-18** (`staging.json`
      `models.main`; four runs: 10 of 28 passed, 13 cut off); production's models move only on what that shows. ⚠️ A story from one country's
      outlets may never name the country (India's Supreme Court, 12-17). ⚠️ The writer takes the cluster with the newest article first.
    - **Page text** (fixed 12-17): the first `article` element that holds an article, else the best block with
      the blocks that look like it. ⚠️ A "number not in SOURCES" has three causes: the check cannot read it,
      the writer made it up, or the page text is less than the article. Watch `source_fetch.words`.
    - **§9.4's single-source hold** is the other narrow place. The owner chose "Ask those first" (U-15), and
      held acts now gain sources at every run.
    - **The gate's first day** is `docs/history/2026-12-17-gate-first-day.md`: v4 passed 7.5% of the news, and
      36 of 80 passes are held as single sources. ⚠️ A cluster the gate turns down cannot join a story, even
      where it reports the story's act.
    - **A push goes out as soon as it is verified** (the stop hook asks for it). "Staging first" is done by
      the profile: `staging.json` in one push, `production.json` in a later one. Work that is not ready is
      kept on `claude/world-state-wip`, where no workflow runs.
    - Still the owner's to settle: the pass band (gate v4: 7.5% on its first day); how
      many pairs the merge judge is asked a run; a golden set for the attach judge (120 joins read, none to a
      different event); PIP-07's wider "material change" re-write; whether new stories go before re-writes.
    - After that: the story golden sets and P2.7.

## Open items

- **IMAP retirement (task #20): HELD** until the owner confirms on the Pixel that notification-mail
  works.
- **Owner's call:**
  - the CRT `ScanlineOverlay` and eleven unread settings fields (archive: "THE THROTTLES");
  - a desktop global hotkey;
  - resuming the KB and lore waves;
  - the deep-tier/APK-size trade.
- **Small debts:**
  - `SettingsSection.key` has zero reads;
  - the `settings?sec=` deep link;
  - the deep-sky tap does not identify galaxies;
  - Health Connect's `stepsBetween` is unwired (needs step-dedup semantics from a device);
  - MARKETS has no deep reading.
- **Image wave:** Wikimedia file downloads return 429 here, and fetching through `wsrv.nl` works. Every
  pick needs reading by hand, because keyword collisions pass every gate.
- **Owner-verify backlog, newest first** (details in the archive):
  - Wave 4: the LCARS phone switch, call screen and missed calls;
  - keyboard K1–K5;
  - the Android takeover waves (wallpaper, screensaver, assistant, widgets);
  - lock board and home console;
  - the widget agenda;
  - the Stellarium-accuracy star map;
  - the TROVE recon screen;
  - the Sensorium acting layer (force-stop while something is held, then reopen: it must release).

## Writing history (keep this file small)

- After an arc, write its detail to `docs/history/YYYY-MM-DD-<slug>.md`. `docs/**` never triggers a
  build.
- Add **one line** to "Recent arcs" below, and **promote any new standing rule** into the sections
  above.
- Remove lines here that stop being true. Never append a session log to this file again.
- If a merge brings in the old 1.3 MB CLAUDE.md, or a section appended to it, keep this file: move the
  new section into `docs/history/`, and keep the archive frozen.

## Recent arcs (newest first)

- **2026-12-18** — World State: the third merge prompt on staging (U-20, DEV-24), gates v5 and v6 as candidates
  (U-21, DEV-25, DEV-26), the reading fixes in the story checks and the guard on re-writes. Detail in `docs/history/2026-12-18-world-state-u20.md`.
- **2026-12-17** — World State U-13 to U-20: the re-write when the act arrives (DEV-19), the lead-up guard
  (DEV-20), production merges, gate v4 and story prompt v3 in production, the second merge prompt (DEV-22) and the
  owner's answers U-15 to U-20. Detail in `docs/history/2026-12-17-world-state-u13.md`.
- **2026-12-16** — World State U-11 and U-12: gate v3, the cluster merge, the evidence prefilter and the
  not-yet story rule; a withdrawn model and a silent one; production moved to gate v3 on the owner's word. Detail in
  `docs/history/2026-12-16-world-state-u11.md`.
- **2026-12-15** — World State Phase 1 done: the 48-hour run (50 runs, 0 failed jobs), the cluster
  spot-check (100/100) and no duplicates. Production's hourly run is a chain (U-09), and its `ingestion`
  flag is on. Detail in `docs/history/2026-12-15-world-state-phase-1.md`.
- **2026-11-30** — World State Phase 0 finished: draft PR #483, with the detail in
  `docs/history/2026-11-30-world-state-phase-0.md`.
  - GitHub Models retired, so Phase 2 uses OpenRouter `:free`.
  - The repo is public, so World State keeps headlines only.
  - 52 crash reports carrying tool or chat text were purged, and `ReportRedaction` was added.
  - This file was cut from 1.3 MB.
- **2026-11-29** — World State Phase 0: spec, plan, decisions, engine, staging (`a4925be`).
- **Wave 4, P1–P5** — LCARS as the phone app (PR #482, open).
- **Merged to `main` before that** (all in the archive):
  - keyboard K1–K5 (#481);
  - the Android takeover, waves 1–3 (#479, #480);
  - the console as default Home and lock screen (#477, #478);
  - the widget calendar and its screenshot fixes (#476);
  - the Stellarium-accuracy star map, S1–S7 (#474, #475);
  - and, earlier: Sensorium, TROVE, nutrition, the long watch, the interrogator, Theater, LCARS
    identity, MAPS & SKY, WEATHER, the Oracle and the study arcs.
