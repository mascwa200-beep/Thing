# 24 Dec 2026: the saves at onStop outlive the screen

The owner asked: "when do we get an app update? Or are we still not ready?"

## What the phone had

Build 1.0.2262-debug (#2262), built from `claude/world-state` at `33ae633` on 13 Dec, and it is the newest
there is. None of the 156 commits since touch `app/`, `core/` or the build files. They are the World State
engine and its records, and what they change reaches the phone as data, with no app update.

## What the phone was reporting

The eight newest reports on `debug-reports` are all of one kind: nonfatal, `flush.<store>`, "Job was
cancelled", with the note "The <store> store could not be written to disk. Anything recorded since the last
successful write is lost."

| When the fault happened | Stores reported |
|---|---|
| 21 Dec, one moment | securityAuditStore, oracleLearningStore, sensoriumStore, plateStore, mailNoticeStore |
| 21 Dec, twelve minutes later | memoryStream, diaryStore |
| 23 Dec | usageRepository |

Each batch carries one timestamp, and its stores stand in the order `MainActivity.onStop` writes them.

## Cause

`onStop` launched its twenty writes from `lifecycleScope`. That scope is cancelled when the Activity is
destroyed, and closing the app from the recents list destroys it within milliseconds of `onStop`. The write
in flight was cancelled, every write after it threw at its first suspension, and each was reported as a
failed write. The reporter keeps one report per store per process, which is why a later batch names only the
stores an earlier one had not.

The stores also write on a timer of their own, so what was owed was usually written a little later. It was
lost only when the process died first. What they hold cannot be fetched again: the diary, the assistant's
memory, the health record, the Oracle's learning.

## Fix

`onStop` launches the same block on the application's scope (`app.appScope`), which lives as long as the
process, and on the main dispatcher as before, because `pendingInstall` belongs to that thread. Nothing else
in the block changed: the twenty writes in their order, the unread badge, and the pending install last.
Four other screens already used `app.appScope` for work that must outlive them.

## Checks

- `OnStopWritesOutliveTheScreenTest` reads `onStop` from the source, because nothing on the JVM can destroy
  an Activity. Run against the app as build 2262 has it, it failed with "the writes are not launched on the
  application's scope" and "onStop uses lifecycleScope". After the fix it passes. Its reader is a pure
  function, and a second test proves it on fixtures: the wrong scope, a store missing, the install not last,
  a write outside the block.
- `tools/check_changed.sh`: import, parse, missing return, duplicates and the cross-module gate are clean.
  The resolve gate reported "unresolved reference 'appScope'". A reference to
  `PulseApplication.newImageLoader()`, which certainly exists, was planted beside it and reported the same
  way: the gate cannot see that class's members, and the file was restored byte for byte.
- There is no Android SDK in the container, so CI is the compile gate.

## Also found

The Gaia TAP service, down since 29 Nov, reports itself available again (checked 24 Dec), and the app built
on 12 and 13 Dec. CLAUDE.md said every build fails at the star catalogue; that line is corrected.

## Owner-verify, on the Pixel

1. Settings shows a build number above 2262 once the update has installed itself.
2. Open LCARS, write a diary line, close the app from the recents list, open it again: the line is there.
3. No new "flush" report appears on `debug-reports` after that.
