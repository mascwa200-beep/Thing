# World State Phase 1: backend foundation and ingestion (2026-12-12 to 2026-12-15)

Phase 1 of the World State specification (Chapter 20): the database, the job runner, ingestion,
normalisation, embeddings, clustering, the owner console skeleton, and an hourly production run. It was done
on branch `claude/world-state` (draft PR #483). The binding record is `docs/world-state/DECISIONS.md`, and
this file is its narrative.

## What was built
- **S1, the store.** SQLite with versioned, reversible migrations and a job runner. Every run records its
  counts, timings, failures and cost (ARC-13), and a failing job never stops the next one.
- **S2, normalisation.** Canonical URLs, SimHash, entity extraction and the owner's tier list (PIP-20).
- **S3 and S5b, ingestion.** GDELT's search API refused GitHub's runners, so World State reads GDELT's own
  15-minute GKG files and matches headlines against the owner's query sets (DEV-07). The Guardian's key
  works, but the source stays off until its terms are read (F-02).
- **S4, vectors.** all-MiniLM-L6-v2 through ONNX, stored as 16-bit floats.
- **S5 and S5c, clustering**, calibrated on a day of files (DEV-06).
- **S6, the run.** The state file is carried between runs on `<tag>-data`, with daily snapshots kept for
  14 days. The static `v1.` payloads are published manifest-last.
- **S7 and S7b, the app.** The owner console, then World State in the News tab, at the owner's request
  (U-06): a tab after Breaking, and a band atop Breaking.
- **S8, production.** An hourly run (U-07), and the 48-hour test.

## The schedule that never fired
- **#484** put the production workflow on `main` with an hourly `schedule:`. Its merge carried `[skip ci]`,
  so that `main` would not publish an older LCARS to the phone.
- **No scheduled run came.** Disabling and re-enabling the workflow changed nothing. Nor did #485, the same
  file merged without the skip marker, whose `main` build was cancelled six seconds in.
- **What was ruled out:** the repository is not a fork, every workflow reads active, and every merge and
  dispatch is the owner's own account.
- **The likely cause:** this repository's only other schedule, Nutrition's monthly build, starts 6 to 9
  hours late each month. GitHub's scheduler appears to hold this repository's scheduled runs for hours, and
  hourly triggers rarely get through. Over the following days it fired the workflow about once a day.

## The chain (U-09)
- **The owner chose a chain run by GitHub alone** (#486, #487). Each production run ends with a `next` job.
  It waits on the `world-state-hourly2` environment's 55-minute wait timer, which holds no machine while it
  waits, then dispatches the workflow again.
- **Its guards:**
  - it starts nothing while a newer run is active, so there is never a second chain;
  - it starts nothing if its run is under 40 minutes old, so a missing timer stops the chain instead of
    running it back to back.
- **The trap found:** a job that names a missing environment makes GitHub create it, unprotected.
  `world-state-hourly` was made that way, which is why the owner's environment is `world-state-hourly2`.
- **Before it shipped,** the guard script ran against a fake `gh` in five cases, and breaking either guard
  changed its case's outcome.
- **Running since 21:29 UTC on 2026-12-13.**

## Done-when (all met on 2026-12-15)
1. **"48 hours of continuous ingestion run without repeated job failures."**
   - 50 runs, all passed: 48 chained, and 2 late scheduled runs absorbed by the guard.
   - The longest gap was 66 minutes, and the median 59.
   - Inside the runs, `ingest_gdelt`, `embed`, `cluster`, `gate` and `story` were OK on all 50, with 0
     failed job runs.
2. **"A spot-check of 100 clusters finds at least 90 grouped correctly."**
   - **Result:** 100 of 100.
   - **Sample:** seed 20261214, drawn from the 256 multi-article clusters first seen in the first 24 hours.
     Every distinct headline was read, including all 10, 16 and 20 headlines of the three largest
     clusters.
   - **What it leaves open:** one event can still be split across clusters (the holiday ceasefires in
     three, the India–US trade talks in four). Phase 2's story-level attach (DEV-11) joins those.
3. **"Re-running any job creates no duplicates."**
   - After 50 runs the state held no duplicate articles by canonical URL, cluster memberships, articles in
     two clusters, stories per cluster, story sources or repeated gate verdicts.
   - The tests behind it include `IngestTest.aRerunReadsOnlyNewFilesAndStoresNothingTwice` and
     `StoreTest.migratingTwiceDoesNothingTheSecondTime`.

Production's `ingestion` flag went on (G-09). The app does not read the flags yet. It shows production's
payloads, which have carried Phase 2's stories since 2026-12-13.

## Running alongside: Phase 2's first slices
Phase 2's first slices ran in production during the 48 hours: the model client, the gate, fetch, the story
writer, the payloads and the gate's golden set. By the end, production had 48 live stories, and was making
about 350 model requests a day out of its 700, all on free models at US$0.

The gate's pass rate drifted to 21%, above §9.5's band. The owner then redefined "world-changing" by
consequence rather than category (U-10, 2026-12-16), and that is where Phase 2 picks up.
