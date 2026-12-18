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

## The first runs of 18 Dec, read at 01:40 UTC

**Staging's first run under the third merge prompt** (`d019ab3`, 00:19 to 01:36 UTC, 77 minutes, 60 requests).
- **Merges under `prompt.merge.v3`:** 13, with 43 pairs kept apart, in 12 requests. All 150 pairs the second prompt
  called different are due again, and 54 pairs of held acts went first. Read by headline, outlet and address, 12
  are one event and 1 is wrong by its outlet: a Romanian outlet's "Banking sector demonstrates good resilience…"
  joined to Spain's central bank on Spanish banks. The headline names no country, which is the known kind.
- **The round-up ruling at work (U-20):** three one-state reports (Maine's system, Connecticut's relaunch, the
  National Guard called out) joined the cluster of the wave of cyberattacks on state unemployment systems.
- **Lead-up sides:** two named. One is right: reports of 15 and 16 Dec that the Federal Reserve signals more rate
  rises, merged with the rise; the gate had already marked both as reports of the lead-up. One is wrong, and the
  guard refused it: "Albanese confirms Australia-EU trade deal will be signed by March" named as the lead-up to
  "Australia signs trade deal with EU". The pair stays apart, so that event stays in two clusters.
- **The largest merge:** 52 articles on the reply to Rahul Gandhi's questions on the India–US deal, into the
  cluster of the questions (111 articles together).
- **Golden, so far:** 90 of `merge-v3`'s 149 pairs are answered, with no wrong merge and 7 missed (precision 1.00,
  recall 0.92). A lead-up side was named in 4 pairs, is labelled in 1, and was right in none. The owner's row
  p144 is not answered yet, and `merge-live-v3` has not started. Both finish in two more runs.
- **Gate v4:** 120 clusters read, 11 passed, 25 "not yet". Five of the passes are five clusters of one Census
  release. One is a state's act, "Mayer's religious bill signed into law by Hochul", passed at high confidence:
  the kind gate v5 is for.
- **The trial writer (the fast model):** 11 askings in the job's 25 minutes: 3 passed, 2 were refused by the
  checks, and 6 were cut off at the 16,000-token cap (a draft took 10,406 to 16,000 tokens). With production's
  afternoon of 17 Dec that is 23 askings, 9 passed and 11 cut off. The main model has not been cut off once in
  production. The trial runs for the day's other runs; so far it says to keep production's writer.

**Production's run of 00:50 UTC** (head `5109587`, 42 requests).
- **Merges (first prompt):** 26 in 8 requests, all 26 one event by headline and outlet. In all: 335 merges, 316
  one event, 8 wrong, 11 doubtful; 2,949 pairs wait.
- **Gate v4:** 120 read, 5 passed, 21 "not yet".
- **Stories:** 2 new: "US life expectancy reaches record 79.3 years in 2025, CDC reports" (the 138-article cluster
  that had been held with a refused draft) and "Ireland completes main National Broadband Plan rollout in County
  Mayo". 3 clusters joined a story, 6 were held, and one re-write was refused. 92 stories.
- **The writer:** 18 askings, 2 passed, 16 refused, none cut off. Under story prompt v3 production's writers have
  now been asked 88 times: 22 drafts passed, 57 were refused, 3 came back empty at the cap and 6 got no answer.
- **GitHub's cron** queued a run at 01:34 UTC behind that one, and it started at 01:38 without the chain's wait.

## Two reading faults in the story checks, fixed (`1bf3fe0`)

The 76 drafts refused under story prompt v3 so far (both environments, cut-off answers aside), by kind of fault:

| Fault | Drafts | Alone |
|---|---|---|
| A forecast or judgment word | 29 | 12 |
| A name not in SOURCES | 18 | 8 |
| A number not in SOURCES | 17 | 7 |
| The summary's length | 16 | 6 |
| The crawl's length | 11 | 2 |
| The script's length | 9 | 3 |

Two of these were the check misreading a correct draft, as "838MW" was on 17 Dec.

- **A number in words was read word by word.** "Four hundred seventy" was 4, 100 and 70. A script that wrote a
  source's 470 for the ear was refused for numbers the sources did not hold ("These numbers are not in SOURCES:
  Four, hundred, seventy, ninety, eight, hundred", 01:24 UTC), and a source's "ninety-eight" grounded a draft's 90
  and its 8. Now a number in words is read whole, in a draft and in the sources. Unchanged: counting starts at
  two ("one" alone and "one million" are not read), one scale is read with the number and without it, and words
  that only stand side by side are separate numbers. Not read: a decimal in words ("point nine").
- **A name joined to another word by a hyphen was one unknown name.** Drafts were refused for "indonesia-eu"
  (alone, 01:25 UTC) and "reagan-era" (alone, 17 Dec). Now a hyphen between words is read as a space: the
  compound is grounded when the sources write it whole, or when every part of it that is a name is in the
  sources. Written with a space the same words already passed, so nothing passes that a space did not let
  through. Initials are the same name with their full stops or without them: a source's "U.S." grounds "US".
- **Measured on real text:** over production's 16,475 headline and lead lines and the 716 text fields of its 92
  stories, no number in words reads differently from before, because none of them holds a compound in words.
  The change shows only where a draft or a page spells one out.
- **Not changed, and still refused:** an abbreviation the sources only spell out ("EU" from "European Union";
  nine abbreviations were refused, among them EU, US, UN, NYU, MIT and LNG, and the page text is not kept, so
  how many the sources spelled out cannot be told); another form of a name ("Europe" for "European", "Korean"
  for "Korea"); and the country of a story told by its own outlets ("India", four times).
- 411 tests, 11 rule breaks, and the suite on an export.

## Numbers

- Engine tests: 411. Rule breaks seen to fail on 18 Dec: 8 (the third merge prompt and the writer trial), 4
  (gate v5), 8 (its corrected passage) and 11 (the two reading faults). Since U-13: 226.
