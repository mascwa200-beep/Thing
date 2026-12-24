# 24 Dec 2026: the saves at onStop outlive the screen

The owner asked: "when do we get an app update? Or are we still not ready?"

## What the phone had

Build 1.0.2262-debug (#2262), built from `claude/world-state` at `33ae633` on 13 Dec, and it was the newest
there was. None of the 156 commits since touched `app/`, `core/` or the build files. They are the World
State engine and its records, and what they change reaches the phone as data, with no app update.

## What the phone was reporting

On 24 Dec the `debug-reports` branch held 782 reports. **756 of them were one fault** (LCARS 746, the
standalone nutrition app 10): nonfatal, `flush.<store>`, "Job was cancelled", with the note "The <store>
store could not be written to disk. Anything recorded since the last successful write is lost."

- They come from 41 builds: 2066 (27 Aug) to 2262 (23 Dec).
- 744 of them carry the app's own breadcrumbs, and in every one the fault follows "backgrounded" by 0.0 to
  0.2 seconds.
- The reporter keeps one report per store per process. So one moment gives a run of reports, one for each
  store that was loaded, in the order `MainActivity.onStop` writes them, and later moments in the same
  process add only stores not yet reported. Build 2262 alone reported seven such moments from 13 to 23 Dec.
- The archive records the change that let a store report a failed write at all ("Three stores lied about
  what they wrote"). The first such report on the branch is build 2066's. From that build on, this fault was
  most of what the phone reported, and it was not traced until today.

## Cause

`onStop` launched its twenty writes from `lifecycleScope`. That scope is cancelled when the Activity is
destroyed, and an Activity that is closed outright, not just hidden, is stopped and destroyed in one pass
of the main thread. The first write was cancelled in flight, and every later one was refused before it
began (`withContext` on a cancelled job).

The reports do not say which gesture closed the screen. They say only that it was destroyed as it stopped.

## What it cost

- Each store also saves by itself two to five seconds after a change (`FLUSH_DELAY_MS`). But `flushNow`
  cancels that timed save first, and its own write was then refused. So what the last seconds before the
  close had changed stayed in memory, and was written at that store's next change or at the next stop that
  was not a close. It was lost when the process died first: an update installing, a restart, a kill. What
  the stores hold cannot be fetched again: the diary, the assistant's memory, the health record, the
  Oracle's learning.
- The pending self-update was committed in the same coroutine, after the writes. So it was never installed
  at such a stop; the background worker installed it later.
- 97 in 100 of the reports on the branch were this one fault.

## Fix

- **LCARS** (`439b1ef`, build 2264, published 06:30 UTC on 24 Dec). `onStop` launches the same block on the
  application's scope (`app.appScope`), which lives as long as the process, and on the main dispatcher as
  before, because `pendingInstall` belongs to that thread. Nothing else in the block changed: the twenty
  writes in their order, the unread badge, and the pending install last. Four other screens already used
  `app.appScope` for work that must outlive them.
- **Nutrition** (`df9a787`, build #182, published 06:35 UTC on 24 Dec). The same: `flushAll` and the install after it run on the application's scope.
  `NutritionApplication.scope`, private until now, is that scope under the name `appScope`.
- **Star Map: left as it is.** Its `onStop` writes nothing; it commits a downloaded update there, in the
  screen's scope. Nothing can be lost, the install is tried again at the next stop, and a Star Map build is
  a 291 MB download. The same change belongs in its next build.
- `SensoriumService.onDestroy` was read too: it cancels its scope only when its last write has completed.

## Checks

- `OnStopWritesOutliveTheScreenTest` reads each `onStop` from the source, because nothing on the JVM can
  destroy an Activity. Against LCARS as build 2262 has it, and against the nutrition app before its change,
  it failed with "the writes are not launched on the application's scope" and "onStop uses lifecycleScope".
  It passes on both now. Its readers are pure functions, proven on fixtures: the wrong scope, a store
  missing, the install not last, a write outside the block, the install before the writes.
- CI: build 2264's unit tests passed, which is the `:app` compile gate, and the APK was built and published.
- `tools/check_changed.sh`: clean. The resolve gate reported "unresolved reference 'appScope'" on the first
  change. A reference to `PulseApplication.newImageLoader()`, which certainly exists, was planted beside it
  and reported the same way: the gate cannot see that class's members. The file was restored byte for byte.
- The nutrition app's whole-app compile check could not run here: Gradle could not fetch
  `kotlin-stdlib-jdk7-1.9.10` through the proxy. Its CI build is its compile gate, and build #182 passed.

## Corrected the same morning

The first record of this (`fcb5100`, and the comments in `439b1ef`) said the reports were of 21 and 23 Dec
and that closing the app from the recents list was the cause. Both came from reading the eight newest
reports only. The whole branch says: since 27 Aug, in 41 builds, and no gesture is named. The comments and
this file were corrected; the code of the fix did not change.

## Also found

The Gaia TAP service, down since 29 Nov, reports itself available again (checked 24 Dec), and the app built
on 12, 13 and 24 Dec. CLAUDE.md said every build fails at the star catalogue; that line is corrected.

## Owner-verify, on the Pixel

1. Settings shows build 2264 or later once the update has installed itself.
2. Open LCARS, write a diary line, and leave at once with the back gesture. Open LCARS again: the line is
   there. Do it once more, this time closing LCARS from the recents list.
3. No new "flush" report reaches `debug-reports` from build 2264 or later.
