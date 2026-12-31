# World State — build plan

This is the plan for building the World State specification
(`World_State_Feature_Spec.pdf`, text in `spec.txt`) inside this app.

The decisions it rests on, and every change made to a specification decision, are in `DECISIONS.md`.
Where this plan and the raw audit notes in `audit/` disagree, this plan wins.

**The owner's instruction (U-01):** *"Make this a reality in my app but designed with the same visuals as
the LCARS system purely for the aesthetic and not the functionality."*

That means:
- The specification's functionality is built as written.
- Every screen uses the app's own LCARS kit.
- No Star Trek behaviour, vocabulary or franchise material is added.

---

## 1. Decisions this plan rests on

| Decision | Answer | Consequence |
|---|---|---|
| O-01 backend | GitHub Actions | An hourly job in this repository runs the engine. Stories are published as release assets (DEV-03). |
| O-11 budget | "Free" (U-02) | Free models only: OpenRouter's `:free` ones (U-05, DEV-05). The alert and the stop are both US$0, and any recorded cost stops spending. |
| O-02 audience | Personal use only | Free, non-commercial data tiers are allowed. Community figures stay hidden (PAR-20). |
| The repository | Public, and staying so (U-03, U-04) | World State stores and publishes only headlines, links, short excerpts and its own summaries (F-02). |
| Where the work goes | Branch `claude/world-state`, stacked on Wave 4 | Its own draft PR. The base is `claude/loving-edison-bd65oa` until PR #482 merges, then `main`. |

All other open decisions (O-03 to O-10, O-12, O-13) keep their specification defaults until their
blocking phase.

---

## 2. Architecture

```
 GDELT · Guardian  (Phase 8 adds FRED · Congress.gov · Open States · EDGAR · Hiring Lab · Wikimedia ·
        │           market and forecaster odds · Bluesky Jetstream, sampled)
        │
        ▼   hourly GitHub Actions run: the worldstate-engine jar on the runner's JDK 21
 ┌──────────────────────────────┐   download / upload   ┌─────────────────────────────────────────┐
 │ SQLite state (one file)      │ ◄──────────────────► │ release `world-state-data` (public):    │
 │ jobs: ingest → cluster →     │                      │ worldstate.db.gz + daily snapshots (14d) │
 │ gate → fetch_text → write →  │                      └─────────────────────────────────────────┘
 │ verify → publish → link →    │
 │ engine_apply → simulate …    │
 └──────────────┬───────────────┘
                │ v1.*.json payloads
                ▼
 release `world-state` (staging: `world-state-staging`)
                │ public assets, read with no key; the last good copy is kept for offline use
                ▼
 LCARS app ▸ NEWS (U-06): the World State tab, a band atop Breaking, marks on article cards
                │ ticker · story · board · futures · hindsight · scorecard; the owner console opens from the tab
                │ owner actions as small JSON files ▸ branch `world-state-inbox` (GitHubRepo.putFile)
                └ calls, notes, hopes and the "for you" profile never leave the phone (G-10, ARC-10)
```

**What is stored and published (F-02).** The repository is public, so everything the engine writes is
too: the state file, its snapshots, the payloads and the inbox branch.
- Stored and published: headlines, links, short excerpts and World State's own summaries.
- Full article text may be read inside a run, to write and check a summary. It is never written to the
  state file or to a payload.
- Before a source is switched on, its terms are checked for what may be republished publicly.

**Engine.**
- `:worldstate-engine` is a Kotlin/JVM application (§12.3: use the language the existing code uses).
- It runs as a fat `installDist` build under `.github/workflows/world-state.yml`.
- From Phase 1 the scheduled run downloads a prebuilt jar instead of building, so an hourly run bills
  about one Actions minute.
- Every job is idempotent (ARC-05), and every run records its counts, timings, failures and cost
  (ARC-13).

**State.**
- One SQLite file (`sqlite-jdbc`). Similarity search is brute-force cosine over a few thousand vectors,
  replacing pgvector (DEV-03).
- The workflow's `concurrency` group never cancels, so only one run touches state at a time.
- Each run uploads a new generation before deleting the old one, so a failed upload cannot lose state.
- Daily snapshots are kept for 14 days, and a restore is tested once per phase (ARC-20).
- **Where (S6).** The file lives on its own release: the payload release's tag plus `-data`, so
  `world-state-data` in production and `world-state-staging-data` in staging (`EffectiveConfig.stateTag`).
  It is stored gzipped as `worldstate.db.gz`, and the day's first save also uploads
  `worldstate-YYYY-MM-DD.db.gz`.
- **Reading.** A run takes the newest whole copy: the file; else the `.next` that a run left between
  its delete and its rename; else the newest snapshot; else a new file. A copy that fails its gzip check
  or SQLite's `integrity_check` stops the run, and the next run reads it again. A damaged file is never
  saved.
- **Order.** A run saves the state before it publishes any payload, so a payload never describes work
  that was not kept. When the save fails, nothing is published.
- **The restore test.** `StateTest.aSavedStateFileIsRestoredWhole` saves a state file and reads it back
  into a new place, on every staging build. Once per phase, the staging release's live file is also
  restored by hand, and the result is logged in DECISIONS.md.
- **Clean-up.** `retention_cleanup` runs once a day (12.4), with three retries. It deletes articles 14
  days after they were fetched (`pipeline.retention_days`), unless a story uses them. It deletes job runs
  after 90 days (12.7), then runs `VACUUM`, because every run carries the file.

**Payloads.**
- Versioned JSON release assets, prefixed `v1.`, because release asset names cannot contain `/`.
- `v1.manifest.json` reports health, budget and probes. From Phase 1 it also reports each job's newest
  run and the state file the run saved.
- `v1.clusters.json` (Phase 1) lists the clusters active in the last 24 hours, the largest first. Each
  is shown under the headline most of its articles carry, with every article's headline and link.
- `v1.flags.json` gates every phase (G-09), so a phase can be switched off without an app release.
- `vars.WORLD_STATE_ENABLED = false` on the repository skips every job, which bills nothing.

**Configuration (G-05)**, in `worldstate-engine/src/main/resources/worldstate/config/`:

| File | Contents |
|---|---|
| `default.json` | Appendix B.3, verbatim |
| `owner.json` | The owner's decisions |
| `staging.json`, `production.json` | The environment profiles |

- Merge order is default, then owner, then profile.
- Objects merge key by key; anything else replaces.
- Keys beginning with `_` are notes and are dropped.

**Models (DEV-04, DEV-05).**
- **OpenRouter's `:free` models,** under the owner's key in the repository secret `OPENROUTER_API_KEY`
  (DEV-05). The owner chose them on 2026-11-30, after the first staging run found DEV-04's choice, GitHub
  Models, retired (`DECISIONS.md` F-01). Phase 1 makes no model calls.
- While the daily stop is US$0, the configuration refuses any model ID without `:free`.
- The four IDs in `owner.json` are provisional. Phase 2 measures them before anything relies on them.
- The provider sits behind an interface. Fallback providers need the owner's approval first.
- Embeddings run on the runner (ONNX MiniLM).

**The schedule needs `main`.**
- GitHub runs `schedule:` and `workflow_dispatch` only from the default branch.
- Phase 1's 48-hour run therefore needs a one-file scheduler PR to `main`. That file checks out this
  branch's code.
- Until then, staging runs on each push.

**Modules over time.**

| Path | When | What |
|---|---|---|
| `worldstate-engine/` | Phase 0+ | The backend: CLI, jobs, configuration, HTTP, publisher, probes. It holds the engine maths and its Chapter 21.1 tests. Packages `dev.mascwa.worldstate.engine` and `dev.mascwa.worldstate.payload`. |
| `core/worldstate/` | Phase 3+ | Pure Kotlin/JVM, shared by the engine, `:app` and `:desktop`. The `payload` package moves here with `git mv`, so there is one definition at all times. |
| `app/.../feature/worldstate/`, `app/.../data/worldstate/` | Phase 1 (the News tab and band, owner console), Phase 3+ (reader) | The phone's screens and data layer. |
| `.github/workflows/world-state.yml` | Phase 0+ | Staging, run on push. |
| A scheduler workflow on `main` | Phase 1 | The hourly production run. |

`android-build.yml` ignores `docs/**`, `worldstate-engine/**`, `tools/worldstate/**` and `world-state.yml`.
Nothing declares `project(":worldstate-engine")`, and it is an application, so engine-only commits never
rebuild or republish the APK. `core/worldstate/` is deliberately not ignored, because `:app` will depend on it.

---

## 3. In the app (Phase 1+)

**Placement (U-06).** World State is part of News, not a screen behind a menu.
- News has a **World State** tab right after Breaking. Breaking opens with a band of World State's
  developing stories: up to three, and nothing is drawn when there are none. Both arrived in Phase 1 (S7b).
- Every later reader surface goes into News too: the Live Ticker (TCK-01), story pages, the board,
  futures, hindsight and the scorecard. Where a News headline belongs to a World State story, its card
  carries that story's mark and opens it. Their routes are NEWS sub-screens in
  `app/.../navigation/Directory.kt` (`SUB_SCREENS`).
- The owner console is a separate screen, kept out of the reader UI (ARC-08). It opens from the World
  State tab's CONSOLE button, and settings search finds it (`FeatureCatalog`). Its Phase 1 skeleton (S7)
  shows the health word, daily cost, the state file, each job's last run and each source probe, with
  STAGING and PRODUCTION chips.
- The app reads the public release assets `v1.manifest.json` and `v1.clusters.json` with no key, and
  sends nothing about the phone (G-01, G-10). It reads production, and falls back to staging until
  production has published.
- It keeps the last copy that read and says when it is showing that copy. That copy is needed:
  publishing deletes the old manifest before renaming the new one in, so a fetch can 404. The cluster
  list is downloaded again only when the manifest names a newer run.

**Look.** The existing kit throughout (U-01, DSN-02): `LcarsScreenFrame`, `LcarsFrame`, `LcarsChip`,
`LcarsButton`, `LcarsTabRow` and the app's fonts. The design rules are honoured within the kit:

| Rule | How it is met |
|---|---|
| DSN-11 | The subtree provides `LocalSounds = false` and `LocalHaptics = false`. The single Lock-in haptic still respects the app-wide setting. |
| DSN-05 | A fixed World State palette that red alert cannot recolour, and no valence encoded as colour. |
| DSN-13 | 48 dp touch targets; the WCAG 2.2 AA contrast check reuses `LcarsContrast`. |
| DSN-14 | List views for the flowchart and the evidence board. |
| CPY-10 | Microcopy in `res/values/strings_world_state.xml`, keyed by the §17.5 keys. |

**Notifications (Phase 11)** ride the app's single notification. The cap of three a day, the 22:00–07:00
quiet hours and the digest option all stay.

**Desktop tandem.** World State is a reading surface, so the Windows companion gets a viewer over the same
payloads through `:core:worldstate`, phase by phase from Phase 3, behind the same flags.

---

## 4. Phases

Each phase ends with a short demo to the owner and ships behind its flag in `v1.flags.json`. The "Done
when" text is copied verbatim from Chapter 20.2.

### Phase 0 · Audit and plan — delivered 2026-11-29
Read the repository; write docs/world-state/PLAN.md and DECISIONS.md; recommend a backend option; ask the
owner about O-01, O-02 and O-11; set up staging. **Done when:** the owner approves the plan and those three
decisions are answered or their defaults confirmed.

Delivered:
- This file and `DECISIONS.md`.
- The specification, and its text, in the repository.
- The audit notes in `audit/`.
- The `:worldstate-engine` skeleton, with `health`, `publish` and `print-config` commands.
- Configuration: B.3 defaults, owner decisions and two profiles.
- A model-provider probe. On its first run it found GitHub Models retired (F-01).
- The staging workflow, publishing `v1.manifest.json` and `v1.flags.json` to the `world-state-staging`
  prerelease.

### Phase 1 · Backend foundation and ingestion
Database and migrations (Chapter 13); configuration loader with Appendix B.3 defaults; job runner and
queue; GDELT and Guardian ingestion; URL canonicalization; SimHash; embeddings; clustering; tier list;
owner console skeleton with health and cost; budget meter. **Done when:** 48 hours of continuous ingestion
run without repeated job failures; a spot-check of 100 clusters finds at least 90 grouped correctly;
re-running any job creates no duplicates.

**The split check (added by U-11, 2026-12-16).** The spot-check asks whether each cluster holds one event. It
cannot show one event spread over several clusters, which the owner found in the golden set. So the clustering
test also has a split check, in two parts (DEV-15):
- **In the test suite:** `ClusterTest.theEventsTheOwnerNamedEndAsOneClusterEach` replays real headlines with
  their real vectors. With a judge that answers from the fixture's own labels, the clusters the owner named
  must end as one cluster each; with no answer, nothing may merge. It tests the search and the merge job, not
  the judge. The judge has its own golden set (`golden/merge-v1.json`), which staging runs.
- **By reading:** `tools/worldstate/split_check.py` prints 100 seeded-random clusters with their nearest
  neighbours, and a reader counts the fragments. On staging it was 41 of 100 before merging. The number to
  hold it to is set with the owner once staging has merged.

Touches:
- **Engine:** the schema and migrations (versioned, reversible, ARC-18); the job runner; GDELT's 15-minute
  GKG files (polite, SRC-01; DEV-07); Guardian (`GUARDIAN_API_KEY`); canonicalization; SimHash; ONNX MiniLM embeddings;
  clustering, where gray-band tie-breaks use the free model or a deterministic rule; the tier list; the
  budget meter at US$0.
- **Sources (F-02):** before each source is switched on, its terms are checked for what may be
  republished publicly. Headlines, links and short excerpts are stored; full text is read and dropped.
- **App (U-06):** World State in News, as a tab after Breaking and a band atop Breaking, read from
  `v1.clusters.json`. The owner console skeleton reads `v1.manifest.json` and opens from the tab.
- **Owner actions:** the `world-state-inbox` branch (excluded from every workflow trigger).
- **Production:** `.github/workflows/world-state-schedule.yml` on `main` (#484, U-07), hourly at minute 23.
  It calls `world-state.yml` on the World State branch with `environment: production`.

### Phase 2 · Gate, write, verify, publish
**Not closed (U-25, 2026-12-24).** What Phases 0 to 2 still owe is listed in `AUDIT-phases-0-2.md`; Phase 3 starts when it is finished.

Prompts and output types (Chapter 14); validation; numeric and entity grounding; hold queue; ticker and
story read APIs; batch processing; prompt caching; cost logging. **Done when:** the golden-set targets in
Chapter 21.2 are met; a spot-check of 100 published stories finds no ungrounded numbers; daily cost stays
under the owner's ceiling.

Touches:
- **Prompts and validation:** the §14.2 house rules, adapted to the free models' input limits;
  structured-output validation; numeric and entity grounding (PIP-30 to PIP-34).
- **Owner review:** the hold queue, in the owner console.
- **Payloads:** `v1.ticker.json` and the story payloads.
- **Cost:** logging at US$0.
- **Free tiers:** the limits are re-measured here. If they cannot carry the golden set, the owner is told
  before anything else changes.
- **DEV-04:** batch processing and prompt caching do not apply.
- **Provider (DEV-05):** an OpenRouter client behind the provider interface, keyed by
  `OPENROUTER_API_KEY`. Its probe replaces `GitHubModelsProbe`, which is deleted, and likewise counts
  only a real completion as an answer.

### Phase 3 · Live Ticker
Card sizes, labels, Feeds line, ordering, diversity, the new-moves pill, update cards, the caught-up end,
filters, states, offline cache. **Done when:** TCK-01 to TCK-20 pass; UI snapshot tests cover every state;
an accessibility audit passes.

Touches:
- **Shared core:** `core/worldstate/` is created.
- **App:** the MENU entry, `feature/worldstate/`, and the offline cache.
- **Snapshot tests:** a test-only library (Paparazzi or Roborazzi) is chosen and proposed to the owner
  first.

### Phase 4 · Story depth
Header, format switcher, Page, Broadcast, Codex (with versions and timeline), cast panel and player pages,
Feeds these futures, Sources, Tag history, Report a problem. **Done when:** STY-01 to STY-36 and STY-43 to
STY-46 pass.

### Phase 5 · Evidence board
Graph payload, layered layout, edge styles and legend, interactions, clustering beyond 40 nodes, List view.
**Done when:** STY-37 to STY-42 pass and boards of 40 nodes pan and zoom smoothly on a mid-range phone.

### Phase 6 · Futures and forecast engine
Futures, nodes and dependencies; quality rules; priors; evidence updates with caps; decay; simulation and
readouts; fog; flowchart, node sheet and futures index; owner review of proposals; development seeds.
**Done when:** the unit tests in Chapter 21.1 pass; FUT-01 to FUT-30 pass; readouts on screen match the
simulation output.

Touches:
- **Engine maths:** log-odds updates with caps, decay, pooling, the 20,000-sample simulation, fog.
- **Weekly proposals:** they work from a chunked storyline digest (DEV-04). A proposal that passes every check
  goes live on its own (U-08: D-10 off), and the console can retire it.
- **Seeds (Appendix D):** test fixtures only. They are never activated in a published environment or shown on
  the phone (U-08, FUT-29).

### Phase 7 · Hindsight and missed branches
Review scheduling and re-tags; resolution checks and propagation; the lock sequence; instead links;
what-ifs; odds shifts; the graveyard; the Record; the 12-month backfill. **Done when:** HND-01 to HND-20 and
MIS-01 to MIS-24 pass; the lock sequence is atomic under fault injection; the Record has content on first
deployment.

Touches: the lock runs as one SQLite transaction, and the 12-month backfill uses GDELT timeline modes.

### Phase 8 · Signals and anchors
Congress.gov, Open States, FRED, SEC EDGAR, Hiring Lab and Wikimedia pulls; anchor matching and pooling;
Jetstream consumer, aggregates and coordination checks; attention score. **Done when:** ENG-10 and ENG-19
to ENG-21 and ENG-31 to ENG-36 pass; each source's terms are recorded in DECISIONS.md.

Touches:
- **Keys:** free ones only (FRED, api.data.gov, Open States). The owner creates them.
- **Jetstream:** sampled windows per run (DEV-03).
- **X and Google Trends:** stay off (O-07).

### Phase 9 · Participation
Anonymous accounts; hopes and fears; calls with blind mode; scoring; your scorecard; the algorithm's
scorecard; the on-device profile and relevance. **Done when:** PAR-01 to PAR-12 and PAR-21 to PAR-30 pass,
and ENG-45 to ENG-52 pass.

Touches: everything runs on the phone for a single reader, and no account is needed (O-02 note in
`DECISIONS.md`). The algorithm's scorecard comes from the engine.

### Phase 10 · Community
Aggregates, eligibility, thresholds, saw-it-coming figures, abuse limits and flags. **Done when:** PAR-13
to PAR-20 and ETH-20 pass.

Touches: while O-02 is personal, only the hidden state required by PAR-20 is built. The machinery is built
if the owner ever chooses a public release, which also needs a real server.

### Phase 11 · Polish and operations
Notifications if enabled; motion and haptics; performance; every alert in Chapter 12.8 exercised; the
ethics checklist; the edge cases in Chapter 19 tested. **Done when:** the owner signs off.

Touches:
- **Alerts:** they reach the owner through the owner console and the app's single notification, with
  GitHub's own failed-run email as a backstop.

---

## 5. Risks added by the build

The specification's own risks (R-01 to R-09) are in `DECISIONS.md`. These are added by the build.

| ID | Risk | Mitigation |
|---|---|---|
| B-01 | The free model limits are too low for a useful feed. | Probed in Phase 0, re-measured in Phase 2; volumes are configuration; fallback providers only with the owner's approval. |
| B-02 | Free models write weaker summaries than the specification's Claude tiers. | Grounding checks and the hold queue hold weak drafts back. The Chapter 21.2 golden set must still pass, and the owner is told if it cannot. |
| B-03 | Actions minutes run out, and every workflow stops, APK builds included. | Unlikely while the repository is public: standard GitHub-hosted minutes are free for public repositories, as far as is known (F-02). Were it private, about one billed minute per hourly run. The cadence is configuration, and `WORLD_STATE_ENABLED` pauses everything. |
| B-04 | GitHub delays or skips scheduled runs at busy times. | Idempotent jobs that catch up on the next run; the manifest shows the last run, and staleness raises an alert. |
| B-05 | The state file is lost or forked by a failed upload. | One run at a time; upload a new generation before deleting the old; daily snapshots with a tested restore. |
| B-06 | The terms of the free tiers change. | Rechecked at the start of each phase (G-07); the provider sits behind an interface. This has already happened once: GitHub Models was retired (F-01). |
| B-07 | Two branches publish the app to `latest`. | Any Wave 4 fix is merged into `claude/world-state` and pushed after, so the newest build always carries both. |

---

## 6. Owner to-dos

- **Before Phase 1:** create a free Guardian Open Platform developer key and add it as the repository
  secret `GUARDIAN_API_KEY` (Settings ▸ Secrets and variables ▸ Actions ▸ New repository secret).
- **At the end of Phase 1:** approve the one-file scheduler PR to `main`, and the branch it lives on.
- **Before Phase 2:** add the OpenRouter key as the repository secret `OPENROUTER_API_KEY` (DEV-05). Only
  `:free` models are called, so nothing is billed.
- **A week after hourly runs start:** glance at Actions usage under Settings ▸ Billing. For a public
  repository the minutes should be free (F-02).
- **Phase 8:** free keys for FRED, api.data.gov and Open States.
- **Any time:** setting the repository variable `WORLD_STATE_ENABLED` to `false` pauses the engine.
