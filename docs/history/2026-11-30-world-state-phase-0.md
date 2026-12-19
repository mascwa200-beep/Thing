# 2026-11-29/30 — World State, Phase 0

The owner sent the World State specification (v1.0, 28 Nov 2026: 135 pages, 415 requirement IDs,
Phases 0–11) and asked: *"Make this a reality in my app but designed with the same visuals as the LCARS
system purely for the aesthetic and not the functionality."* The behaviour is built as written, and the
LCARS kit supplies only the look. **`docs/world-state/PLAN.md` and `DECISIONS.md` win over this note.**

The work is on branch `claude/world-state`, stacked on Wave 4 at `8760b5a`. Its draft PR is #483, into
`claude/loving-edison-bd65oa`. PR #482 stays open, which is the owner's call.

## Commits

| Commit | What |
|---|---|
| `a4925be` | The plan, the decisions, the engine and the staging workflow |
| `c79a51f` | The 1.3 MB CLAUDE.md moved to `docs/history/CLAUDE-archive-2026-11-30.md`, with `INDEX.md` |
| `a957b94` | The new short CLAUDE.md |
| `8877440` | Crash reports stop carrying chat, tool arguments and spoken words (`ReportRedaction`) |
| `30e7b78` | F-01 to F-03 recorded; OpenRouter `:free` models; the `:free` guard |

## The owner's answers

- **O-01:** GitHub Actions, hourly.
- **O-02:** personal use.
- **O-11:** "Free", meaning US$0, so the alert and the stop are both 0.
- **U-03:** the repository stays public. The 52 crash reports that carried the assistant's text are
  purged.
- **U-04:** World State's data is public, headlines only.
- **U-05:** OpenRouter's `:free` models, under the owner's key as the secret `OPENROUTER_API_KEY`.

## What was found

- **F-01.** GitHub Models, the plan's free provider, was retired on 30 July 2026. The first staging run
  caught it.
  - `models.github.ai` answers `200 "OK"` to everything.
  - So a probe needs a real completion before it counts the provider as reachable.
- **F-02.** The repository is public.
  - Anyone can read the releases, `debug-reports`, the inbox branch and the logs.
  - Standard Actions minutes are free.
- **F-03.** 52 of the 678 reports on `debug-reports`, from 28 June to 4 July 2026, carried tool arguments.
  One also carried a conversation.
  - **Why.** Reports copied the activity log word for word, and the verbose log defaults on. The voice
    service also logged what it heard.
  - **The purge (2026-11-30).** The branch went from `92d706e` (1071 files) to one orphan commit,
    `7b019bc` (1019 files), pushed with `--force-with-lease`.
  - **What may linger.** The old SHAs may stay reachable until GitHub collects garbage. GitHub Support
    can clear them.

## How the purge was done (reusable)

1. In a scratch clone, set a temporary `GIT_INDEX_FILE` and run `git read-tree <tip>`.
2. Run `git update-index --force-remove` once for each path.
3. Run `git write-tree`, then `git commit-tree` with no parent.
4. Before pushing, check three things:
   - the file count;
   - that exactly the listed paths were deleted;
   - that nothing else changed.
5. Push with
   `git push --force-with-lease=refs/heads/debug-reports:<tip> origin <new>:refs/heads/debug-reports`.

## Rules worth not re-deriving

Each rule here is held by a test, and each test was seen to fail when its rule was broken.

- **`ReportRedaction` is an allowlist.**
  - Seven operational categories go out word for word.
  - `tool` keeps the tool's name and outcome, but not its arguments.
  - Everything else, chat included, is withheld and shown only as a length.
- **`ReportRedactionTest` sweeps the whole app for logged words.**
  - It looks for `Log.` lines that interpolate `text`, `cleaned`, `transcript`, `prompt`, `query`,
    `command`, `said`, `utterance`, `heard` or `spoken`, braced or bare.
  - Logging `${x.length}` is allowed.
- **While the daily stop is US$0, config validation refuses any model ID without `:free`.**
  - B.3's own defaults, paid models under a US$10 stop, stay valid.
  - The guard reads the merged configuration. A test fixture that replaces `owner.json` must therefore
    name `:free` models.
- **The other rules** are in CLAUDE.md's World State section: the tag guard, `encodeDefaults` and
  manifest-last publishing.

## CI facts learned

- **"The star catalogue" runs before "Run unit tests",** because `SkyCatalogBundleTest` reads the asset.
  During the Gaia outage CI therefore compiles nothing. This arc's app change was compiled only by the
  local gates.
- **`world-state.yml` staging** passed on `30e7b78`.

## Open

- **For the owner:**
  - add `GUARDIAN_API_KEY`, then say go for Phase 1;
  - add `OPENROUTER_API_KEY` before Phase 2;
  - approve the scheduler PR to `main` at the end of Phase 1.
- **Offered, not done:** a star-catalogue fallback that takes the catalogue from the published Star Map
  APK.
- **To verify on the Pixel, once a build ships:** a crash report's activity section withholds chat text
  and tool arguments.
