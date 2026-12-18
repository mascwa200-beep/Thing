# World State, 18 December 2026: eight clusters a run, and the third merge prompt

The day before is in `2026-12-17-world-state-u13.md` (U-13 to U-20) and `2026-12-17-gate-first-day.md`.

## The first runs with eight clusters and 25 minutes (U-18, U-19)

Production's runs of 21:23 and 23:07 UTC on 17 Dec, engine `779bef9`.

- **Five new stories each.** The main model answered every time: 33 drafts, 11 passed, none cut off. The first
  run reached seven clusters before its 25 minutes ran out, the second its eight in 25 minutes.
- **21 new stories on 17 Dec, 90 in all.** Story prompt v3 stands at 20 of 62 answered drafts in production.
- **The re-write** of the 22nd sanctions package story was refused twice, then written. Six re-writes in all.
- **Not right:** two stories from one Census release (a two-article cluster was neither merged nor joined);
  three small things the gate passed (Oregon's unemployment rate, a county's zoning, new signs in British Sign
  Language); the Federal Reserve story carries a second article's farm debt.
- **Refused drafts** (22 of 33): lengths most of all (a crawl of 93 to 97 characters, a summary of 226 to 260
  words or 111 to 117), "will" with no speaker (7), a name not in the sources (7; two were "EU" and "European"
  where the sources write the other form).
- **Waiting:** six passed clusters whose newest article is of 15 Dec (a NATO order for Patriot interceptors
  among them): the writer takes the newest first. Five held with a refused draft, the record US life
  expectancy among them (155 articles).
- **Joins:** seven, all to the right story. **Merges:** 45: 43 one event, none wrong, 2 less than certain. In
  all 309: 290 one event, 8 wrong, 11 doubtful.
- **Gate v4:** 24 of 236 (10.2%), 51 "not yet"; 81 of 991 since 07:00 UTC on 17 Dec (8.2%).
- **Requests on 17 Dec:** 497 of 600. **A run takes** 48 or 49 minutes, so production still starts about every
  105 minutes.

## The third merge prompt, on staging (U-20, DEV-24)

`d019ab3`, pushed 00:19 UTC.

- `prompt.merge.v3` is the second prompt with three changes: the owner's ruling on round-ups, its other half (a
  round-up is not a story it does not carry), and a narrower lead-up side. A test holds that nothing else differs.
- Its sets are `merge-v3` and `merge-live-v3` (the owner's two rows). Staging deploys it; production's judge is
  the first prompt until the owner's word.
- A pair the first or second prompt called different is asked once more: 150 pairs on staging.
- Showing the judge outlets and addresses is the next version: the golden sets hold headlines and times only.
- 407 tests, 8 rule breaks, a dry run on a copy of staging's state.

## Staging's writer is the fast model, on trial

- `staging.json` `models.main` names the fast model; the owner's main model stands behind it.
- Why: on 17 Dec in production the fast model, standing in, passed 6 of 12 askings (5 cut off at 16,000 tokens,
  41 minutes); the main model passed 13 of 43 once it answered again (none cut off). Not measured alike.
- Production's models are unchanged. They move only on what staging shows, and the owner is told.

## The owner's answer: only with wider reach (U-21), and gate v5

The owner answered at about 00:23 UTC: an act of a state, county or city passes the gate only when it matters
beyond that place.

- **Gate v5** (`"u21"`, DEV-25, `5408614`): gate v4 with one passage. It is a candidate: no profile gates by it.
- **Four golden rows** labelled as passing are figures or events of one place. Row 083 of the first set (New
  York City's unemployment figure, which the owner passed by name) and row 60 of the second (the Finger Lakes
  measles count) looked like plain cases of the rule; row 114 (Texas data centres) and row 86 (Maine's portal)
  reach further. The owner was asked whether the first two should stop passing, with the recommendation to stop
  both.
- 407 tests, 4 rule breaks.

## The owner's second answer: keep both passing, and the passage corrected

The owner answered at 00:32 UTC: **"Keep both passing"**.

- **No label changed.** Rows 083 and 60 are the owner's from here on, and a test pins both.
- **The passage was wrong, so it was corrected (`40181f1`).** As first pushed it put "a figure for one such place" under
  the wider-reach rule, which is the reading the owner turned down. Now: an act of one state, province, county or
  city passes only when it matters beyond that place; a figure for one such place is judged as MEASURED_TREND
  says, and a routine release, such as a state's monthly unemployment rate, does not pass.
- **In place, not as a new version.** Nothing had been asked under `prompt.gate.v5`: no pushed profile had named
  `"u21"`, staging did not score it, and neither state file held a call or a golden run under that name. From its
  first asking its text is fixed.
- **The reading is Claude Code's** (the rule is on acts; a figure is judged as any figure is), and the owner was
  told so.
- **Staging scores it now:** `golden.also_definitions` names `"u21"`, 30 requests over two runs. The passage had
  rows 60 and 86 of the second set in view, so that set's score is reported with and without them.
- 409 tests, 8 rule breaks.

## Numbers

- Engine tests: 409. Rule breaks seen to fail on 18 Dec: 8 (the third merge prompt and the writer trial), 4
  (gate v5) and 8 (its corrected passage). Since U-13: 215.
