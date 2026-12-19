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

## Gate v5's first scores, read at 03:00 UTC

Staging's run `40181f1` (01:36 to 02:59 UTC) was the first to ask anything under `prompt.gate.v5`: its first call
is at 02:19 UTC, after the corrected passage went out at 00:46. The golden job's 20 minutes gave it 15 requests,
so it answered the 96 fresh clusters and the first 30 of the owner's 200.

| | Gate v4 | Gate v5 |
|---|---|---|
| The 96 fresh clusters (28 pass in the reference) | 16 passed, 14 rightly: precision 0.88, recall 0.50 | 13 passed, all rightly: precision 1.00, recall 0.46 |
| The same without rows 60 and 86 | 0.88, 0.54 | 1.00, 0.50 |
| The first 30 of the owner's 200 | 4 passed, all rightly | the same 4 |

- **Where the two differ on the fresh set (five rows).** Gate v5 drops two of v4's wrong passes (a business
  commentary on the US–India deal; the EU dropping a tourist ban from a sanctions package) and gains one right
  pass (India on the purchases under its US deal). It loses two right passes: "Australia news live updates:
  Donald Trump and Narendra Modi finalise $775 billion US India trade deal" (read as not yet concluded), and
  "Oracle announces completion of gigawatt-scale AI data center campus in Abilene".
- **The second loss is the passage's doing.** Its reason: "A single completed data center campus in one city is
  a local project with no stated effect beyond that place." A company's plant in one city is not an act of a
  city, and gate v4's own sentence says a plant that is now running passes even when it is one local plant.
  The passage is read more widely than it is written.
- **Rows 60 and 86** (the Finger Lakes measles count, which the owner kept passing, and Maine's portal) are
  turned down by both prompts, v5 with the words "routine disease reporting … beyond that area".
- **Rows 083 and 114 of the owner's 200 are not reached yet.** The run in progress answers about 150 more rows
  and the one after it the last 20.
- **What the golden sets cannot show.** They hold almost no case of the rule itself. In this same run staging's
  gate v4 passed, and its writer wrote, "Oregon unemployment rate falls to 4.7% in November", and the run
  before it passed "Mayer's religious bill signed into law by Hochul". What v5 does with such clusters is seen
  only when a profile gates by it, which waits for the owner's word (DEV-18).
- **So far:** not ready to recommend. If the rest of the 200 shows the same over-reach, the passage needs a
  sentence that keeps it to acts of a government, and that is a new version.

## The second runs of 18 Dec

**Staging's second run under the third merge prompt** (`40181f1`, 71 requests; 131 of the day's 400 used).
- **Merges:** 34 in 11 requests. 29 are one event, 4 are doubtful (two company announcements whose titles name
  no company, the weekly jobless claims joined to the cyberattack wave, two opinion pieces making one point) and
  1 is wrong: Ghana's "Producer Price Inflation drops to 4.9% in November" joined to the United States' producer
  prices, the same wrong merge production made under the first prompt. Under `prompt.merge.v3` so far: 47
  merges, 41 one event, 2 wrong, 4 doubtful. Both wrong ones are one kind of figure in two countries under a
  headline that does not name its country.
- **Golden, `merge-v3` finished:** 149 pairs, 103 called one event, 102 rightly, and 8 missed: precision 0.99,
  recall 0.93 (the second prompt on its own set: 0.99 and 0.94). The owner's row p144, a round-up and a story in
  it, is answered right. The lead-up side was named in 5 pairs, is labelled in 1, and was right in none.
  `merge-live-v3` stands at 60 of 176: no wrong merge, 5 missed.
- **The trial writer:** 5 askings, 2 passed, 2 cut off, 1 refused. Over both runs: 16 askings, 5 passed, 8 cut
  off at the cap, 3 refused.

**Production's run of 01:38 UTC** (started by GitHub's cron; 36 requests, 78 of the day's 600 used).
- **One chain is left.** The 00:50 run's `next` job ended at 02:33 without starting a run; the cron run's own
  `next` dispatches the next one at about 03:17 UTC, the first with the reading fixes.
- **Merges (first prompt):** 30, of which 28 are one event and 2 are doubtful. In all: 365 merges, 344 one event,
  8 wrong, 13 doubtful.
- **Gate v4:** 100 read, 8 passed, 17 "not yet".
- **The writer:** 14 askings, 1 passed, 13 refused, none cut off. The script's sentence count was at fault in
  5 and alone in 2; the summary's length in 4; the crawl's length in 4. The main model passed 3 of 32 drafts
  in the day's first two runs, against 11 of 33 the evening before. Under story prompt v3 production stands at
  23 passed of 93 answered drafts.
- **The one new story is a duplicate.** "Nigeria national grid collapses, generation drops to zero" reports the
  collapse of 16 Dec that "Nigeria nationwide blackout after national grid collapses" has covered since 17 Dec.
  93 stories.

## Why the Nigeria story was written twice

- **The fragment's headlines name nothing.** Its two articles are from Nigerian outlets: "National grid
  collapse: Blackout as generation drops to zero" and "Blackout as national grid suffers another collapse".
  The extractor finds no named word in either.
- **A cluster joins a story only where it shares a named word with it** (DEV-11), so this one had no candidate
  story at all, although it stands at 0.74 from the first story. No question was put to the judge.
- **The same rule keeps such articles out of the first cluster,** since the clusterer asks for a shared name
  too (§9.3 step 3). The merge judge joined the two fragments to each other in this run, the gate passed the
  pair, and the writer wrote it. It did put the story in the first one's storyline.
- **How common:** among production's clusters that passed a gate or have a story, those whose headlines name
  nothing include an explainer at 0.80 from a story, a second report of one paediatric guidance at 0.84, and a
  court hearing at 0.58 from the story of the same case.
- **Not fixed here.** Letting a nameless cluster reach the judge on closeness alone would also bring it the
  wrong kind: Ghana's producer prices beside the United States' are close and nameless. The judge needs the
  outlets to tell them apart, and it sees headlines only. So this belongs with the next merge prompt: both
  judges shown the outlets and addresses.

## Two small fixes to the story checks (`b73b889`)

- **A script refused for its sentences is told how it was read.** The refusal said only "broadcast_script must
  be 2 to 4 sentences". It now gives the count and where each sentence was read to end. A full stop before a
  capital letter or a digit ends a sentence for this count, so "Dec. 11" and "Gov. Tamm" each end one, and story
  prompt v3 tells the writer so. The fault stood in 11 of production's refused drafts and alone in 5, with no
  way to tell a script that ran long from one whose abbreviations were counted. The count is unchanged; the
  next runs' refusals will show which it is. Of the 93 published scripts 61 have three sentences and 31 four.
- **"Dec. 23" is a date.** A day beside a month is exempt from the number check (§9.8), but a month abbreviated
  with its full stop hid from it, and the day was checked as a number. Only an abbreviation takes the stop:
  after "in May." a number starts a sentence and is a number.
- 412 tests, 4 rule breaks, and the suite on an export.

## Gate v5 on the owner's 200, and gate v6 (`b41343b`, DEV-26)

Staging's third run (`1bf3fe0`, 02:59 to 04:15 UTC) took gate v5 to 170 of the owner's 200.

| | Gate v4 | Gate v5 |
|---|---|---|
| The 96 fresh clusters | 16 passed, 14 rightly: 0.88, 0.50 | 13 passed, all rightly: 1.00, 0.46 |
| 170 of the owner's 200 | 18 passed, 14 rightly: 0.78, 0.74 | 14 passed, 13 rightly: 0.93, 0.68 |

- **What v5 drops rightly:** three of v4's four wrong passes on those 170 (a ceasefire that Trump says Putin
  agreed to; an executive order giving federal workers a holiday; a step that clears the path to a census rule).
- **What it loses wrongly:** "Andhra CM Naidu inaugurates ₹550-crore solar power project in Kuppam", as "a
  single state-level solar plant inauguration … with no reported broader shift beyond the locality". That is the
  plant gate v4's sentence on a plant that is now running was written for. With the data-centre campus on the
  fresh set, both of v5's losses to its passage are a plant in one place.
- **The rows the owner kept:** the New York City unemployment rate (083) is turned down by v4 and v5 alike, v5
  as "a routine local statistic". The Texas data centres (114) fail under both as well.
- **How v5 uses the passage elsewhere:** rightly on a school district's referendum, a county's mobile pharmacy,
  a city's optional fee, one state's legal-services scheme. It also calls national figures "a routine release"
  (India's wholesale inflation, the year's wildfire emissions), rows v4 misses too.
- **Gate v6** (`"u21b"`, `prompt.gate.v6`) is gate v4 with the passage rewritten: the rule is about acts of a
  government and about such acts only; a plant, a project or a pilot in one place is left to the kinds that
  judge it; and the sentence on figures repeats v4's example of a rate that a report finds. Its wording had
  rows 071 and 083 of the first set and 60, 72 and 86 of the second in view. A candidate: staging scores it
  over its next two runs, and no profile gates by it.
- 413 tests, 6 rule breaks.

## A staging story re-written as another event, and the guard (`b736087`)

- **What happened (staging only).** One article on a Canada–Singapore partnership, headed "Canada's Mark Carney
  Secures 'Christmas Miracle' Trade Deal", was joined to the story of the Canada–India trade deal: the headline
  does not name the other country. Gate v4 passed it as an act, so the story came due for its re-write (§9.3
  step 4, DEV-19). The re-write is made from what joined after the story was written, and so "Canada and India
  complete trade negotiations, cut tariffs on most trade" became "Canada and Singapore sign economic
  partnership", with that one article as its only source. The story it replaced is kept in `story_revision`.
- **Production is clean.** Its six re-writes each name every named word of the headline they replaced: India
  and the EU; Maryland; Trump, Vietnam, Miami and the G20; the US, India and Vietnam; the EU and Russia; and
  one headline that named nothing.
- **The guard.** A re-write is refused when its headline and summary no longer hold a named word of the headline
  it would replace. The story stays exactly as it was. No further draft from the same reports mends a wrong
  join, so its tries are used up at once and it is tried again only when its reports have doubled. The run
  counts it (`rewrites_strayed`).
- **Tried on real data:** on a copy of production's state with one story made due and a canned draft about
  something else, the re-write is refused ("it does not name eu, russia"), the story, its ten sources and its
  revisions are untouched, and the file passes its integrity and foreign-key checks.
- **Not changed:** the join itself. It was the judge's, from a headline that does not name the other party.
- 413 tests, 4 rule breaks.

## The third runs of 18 Dec

**Staging** (`1bf3fe0`, 50 requests; 181 of the day's 400 used).
- **Merges under the third prompt:** 22: 19 one event, 1 doubtful, 2 wrong. Australia's "Unemployment rate
  drops" was joined to India's, and Hawaii County's "County Council passes ban on data centers" to Snohomish
  County's. Under `prompt.merge.v3` so far: 69 merges, 60 one event, 5 doubtful, 4 wrong, and all four are one
  kind of thing in two places under a headline that names no place. Production's first prompt made no wrong
  merge in its four runs of the day (108 merges). Staging asks again the pairs an earlier prompt kept apart,
  which is where such pairs sit, so the two are not like for like; but it is a reason not to move production
  to the third prompt before the judge is shown the outlets.
- **Golden:** `merge-live-v3` stands at 114 of 176: no wrong merge, 9 missed (1.00, 0.92). A lead-up side has
  been named in 9 pairs of the two sets and was right in none.
- **The trial writer:** 3 askings, 3 passed. Over three runs: 19 askings, 8 passed, 8 cut off, 3 refused.

**Production's run of 03:17 UTC** (the first with the reading fixes; 31 requests, 109 of the day's 600 used).
- **Merges:** 26: 25 one event, 1 doubtful. In all: 391 merges, 369 one event, 8 wrong, 14 doubtful.
- **Gate v4:** 120 read, 4 passed, 27 "not yet".
- **The writer:** 11 askings, 3 passed. Under story prompt v3 production stands at 26 passed of 104 answered.
- **What the new refusal shows.** Three drafts were refused for the script's sentences. Two had five sentences.
  The third had four, read as five: "The U.S. | Supreme Court ruled unanimously…". Two of the three passed on
  the retry, which now sees how the script was read. So the count does misread an abbreviation, about one time
  in three here, and the retry mends it; the count is left as it is for now, since story prompt v3 tells the
  writer how it counts.
- **A name with accents:** a draft was refused for "ávila, niño". Fixed (`7cb5f65`): a name is compared
  without its accents, whichever side dropped them.
- **Stories:** 3 new, 96 in all. One is a round-up, "India finalizes three major trade deals with Canada, US,
  EU", of three deals that each have a story.

## Gate v5 and the third merge prompt, scored in full (read at 05:45 UTC)

Staging's fourth run (`b73b889`, 04:15 to 05:42 UTC; 48 requests, 229 of the day's 400 used) finished both.

| | Gate v3 | Gate v4 | Gate v5 |
|---|---|---|---|
| The 96 fresh clusters (28 pass) | 0.81, 0.46 | 16 passed, 14 rightly: 0.88, 0.50 | 13 passed, all rightly: 1.00, 0.46 |
| The owner's 200 (22 pass) | 0.80, 0.55 | 20 passed, 16 rightly: 0.80, 0.73 | 15 passed, 14 rightly: 0.93, 0.64 |

- **Gate v5 misses the recall target (0.70) on the owner's set, which v4 meets.** It drops three of v4's four wrong
  passes there and loses two right ones: the solar plant in Kuppam (to its passage) and one of two clusters on
  the Social Security Administration cutting state connections ("a limited security action"), which is not
  the passage's doing. Its eight misses are v4's six and those two.
- **The third merge prompt:** `merge-v3` 0.99 and 0.93; `merge-live-v3` 176 pairs, 150 called one event, all
  rightly, 16 missed: 1.00 and 0.90. Of the owner's two rows on round-ups, p144 is answered right and L207
  ("AI-Driven Cyberattack Locks Out Kansas Unemployment System" beside the report of the wave) is kept apart.
  A lead-up side was named in 12 pairs of the two sets, is labelled in 2, and was right once.
- **Its merges in this run:** 23, all one event, two of them by the round-up ruling in the judge's own words
  (a morning recap with the measles case it carries). Under the third prompt so far: 92 merges, 83 one event,
  5 doubtful, 4 wrong.
- **The trial writer:** 9 askings, 2 passed, 5 cut off, 2 refused. Over four runs: 28 askings, 10 passed, 13
  cut off at the cap, 5 refused.

## Gate v6's first scores (read at 07:00 UTC)

Staging's fifth run (`b41343b`, 05:42 to 07:00 UTC; 39 requests, 268 of the day's 400 used) put gate v6 to the
fresh set. Two of its ten requests came back empty and one unusable, so 70 of the 96 clusters are answered, and
none of the owner's 200.

| On those 70 clusters | Gate v4 | Gate v5 | Gate v6 |
|---|---|---|---|
| Passed, and rightly | 9, 8 | 9, 9 | 7, 6 |
| Precision, recall | 0.89, 0.47 | 1.00, 0.53 | 0.86, 0.35 |

- **Where v6 differs.** It loses "Kyrgyzstan's central bank introduces new Islamic banking rules" as "a national
  regulatory change with no indicated effect beyond Kyrgyzstan": the passage's "beyond that place", read of a
  country. It loses "G20 summit text drops climate change, Ukraine war in historic shift" as "a statement, not
  a binding treaty", passes again the business commentary v5 had dropped, and loses the row v5 had gained.
  The measles count (row 60) fails under all three; rows 72 and 86 are not answered yet.
- **What this says about the instrument.** Between two askings that differ by one passage, three or four rows
  in a hundred change for reasons that have nothing to do with the passage. With 28 right passes among the 96,
  that moves recall by about a tenth. The sets do show what a passage breaks (a plant under v5, a national rule
  under v6). They cannot show whether it does what U-21 asks, because they hold almost no act of a state or a
  county.
- **What gate v4 does meanwhile.** Production published "Ohio Governor Signs Drag Performance Ban Into Law" at
  05:21 UTC, and staging "Oregon unemployment rate falls to 4.7% in November".
- **Put to the owner:** two blind labelers for a set of about 60 live clusters whose main news is an act or a
  figure of one state, province, county or city, labelled from the owner's two answers, so that v4, v5 and v6
  can be scored on the rule itself.

## The fifth runs, the end of the writer trial, and an outlet's name

- **Staging (third merge prompt):** 15 merges, all one event, with two lead-up sides, both right (the Bank of
  Japan "set for" its rise; Texas officials "weigh" what the regulator then did). Under it so far: 107 merges,
  98 one event, 5 doubtful, 4 wrong; of five lead-up sides named in live merges, three were right and two were
  refused by the guard.
- **The writer trial is over (`4340118`).** In its fifth run the fast model was asked 9 times: 1 passed, 6 were
  cut off. Over five runs: 37 askings, 11 passed, 7 refused, 19 cut off at the 16,000-token cap. The owner's main
  model has not been cut off once in production. Staging writes with the main model again.
- **Production's run of 04:55 UTC** (the first with the guard on re-writes; 30 requests, 139 of the day's 600
  used): 25 merges, all one event (416 in all: 394 one event, 8 wrong, 14 doubtful); the gate passed 14 of 90;
  2 new stories from 10 askings (98 stories; 28 passed of 114 answered under story prompt v3). No re-write was
  due.
- **Its refused drafts.** Two drafts of one cluster were refused for "european, kyrgyz, asia": another form of
  a name the sources hold, which is still refused. A rule on the beginnings of words would also ground Niger by
  "Nigerian" and India by "Indiana"; a table of places and their adjectives would be exact, and is not built.
  One draft was refused for "euronews".
- **An outlet's name (`5aa3276`).** An outlet is in SOURCES by its address, which is how the writer is shown
  it, but the check looked in the titles and texts alone. The addresses now ground names, and no number: the
  outlet "24.kg" does not make 24 a number of the sources. That half of the test was asleep at first
  ("france24.com" holds no number the check reads), and was made to fail before it was trusted.
- 414 tests, 3 rule breaks.

## Gate v6 on the fresh set and 90 of the owner's 200 (read at 08:25 UTC)

Staging's sixth run (`5aa3276`, 07:07 to 08:25 UTC; 52 requests, 320 of the day's 400 used).

| | Gate v4 | Gate v5 | Gate v6 |
|---|---|---|---|
| The 96 fresh clusters | 16 passed, 14 rightly: 0.88, 0.50 | 13 passed, 13 rightly: 1.00, 0.46 | 14 passed, 12 rightly: 0.86, 0.43 |
| The same without rows 60, 72 and 86 | 0.87, 0.52 | 1.00, 0.52 | 0.85, 0.44 |
| The first 90 of the owner's 200 | 9 passed, 7 rightly: 0.78, 0.70 | 7 passed, 6 rightly: 0.86, 0.60 | 9 passed, 7 rightly: 0.78, 0.70 |

- **Gate v6 gives back what v5 lost to its passage.** The plant in Kuppam and the campus in Abilene pass again,
  and on the 90 rows of the owner's set it answers exactly as v4 does.
- **It also gives back v4's wrong passes** that v5 had dropped: the tourist ban, the business commentary, the
  ceasefire that Trump says Putin agreed to.
- **Against v4 it loses two right passes** on the fresh set: the Kyrgyz banking rule (the passage, read of a
  country) and the G20 text (nothing to do with it).
- **Row 083,** the city's unemployment rate the owner kept, fails under all three.
- **So on these sets gate v6 is gate v4, a little worse,** and v5 is the more precise and the less complete.
  None of it measures the rule. The last 110 rows of the owner's set are answered by staging's next run,
  whenever a push starts one; no run was started for them.

## The sixth runs

- **Staging (third merge prompt):** 25 merges: 20 one event, 2 doubtful, 3 wrong. An Ohio city's data-centre
  ban was joined to "City approves one-year ban on large data centers" from an Illinois paper; Vietnam's
  interest-rate outlook to South Africa's; a California county's "Temporary county prohibition set on data
  centers" to Snohomish County's. Under the third prompt so far: 132 merges, 118 one event, 7 doubtful, 7
  wrong, and every wrong one is one kind of thing in two places under a headline that names no place.
  Production's first prompt made 131 merges on 18 Dec, none wrong.
- **Staging's writer is the main model again:** 14 askings, 4 passed, none cut off.
- **Production's run of 06:30 UTC** (23 requests, 162 of the day's 600 used): 24 merges, 23 one event and 1
  doubtful (440 in all: 417 one event, 8 wrong, 15 doubtful); 2 new stories from 6 askings. Production has
  100 stories, 10 of them published on 18 Dec, and 30 passed of 120 answered under story prompt v3.
- **The first day of production's merges is read in full** (17 Dec 06:08 to 18 Dec 07:03 UTC, 440 merges).
  From here they are spot-checked, and `split_check.py` is run on production's state after 72 hours.
- **With 100 stories,** the spot-check of 100 published stories that closes Phase 2 can be drawn (P2.7).

## Production's morning (read at 13:00 UTC)

Five runs since 06:30 UTC (07:58, a run GitHub's cron started at 08:30, 09:44, 10:56 and 12:24), every job
OK. The cron's run started while the 07:58 run's timer waited; that run's `next` then ended without
dispatching, so one chain is left. A run now takes 17 to 33 minutes instead of about 48, because the writer
has little to do.

- **Requests:** 249 of the day's 600 by 12:55 UTC (gate 91, merge 69, story 89).
- **The gate** passed 19 of 340 verdicts in the five runs and called 60 "not yet".
- **Stories: 102, twelve of them published on 18 Dec.** Two were written at 08:22 UTC: "Putin orders military
  buildup near NATO borders citing expansion threat" and "Fiji Parliament passes constitution amendment bill,
  referendum next". Neither repeats an earlier story. The first Nigeria grid story gained a cluster at 11:20.
- **None has been written since.** In the four runs after it the gate's passes were mostly single reports
  (13 held under §9.4 in the five runs) or further reports of a story (6 joined one), so the writer was given
  three clusters, and all six of its drafts were refused:
  - a crawl of 94 characters, a quote over 14 words, "25.1 billion", "3.4 billion", "DKK" and "EUR" not in
    the sources; on the retry "America" not in the sources;
  - South Korea's National Assembly impeaching the chief justice of its Supreme Court: a script of five
    sentences (a true five); on the retry "crisis" with no authority's declaration;
  - the Greater Changhua wind farms entering operation: a crawl of 92 characters and "will" in a sentence
    that names no speaker; on the retry an answer that was not an object.
  Such a cluster is held until it grows, and a fault of form alone is tried again at the next three runs.
  Story prompt v3 stands at 32 of 131 answered drafts in production, 12 of 69 on 18 Dec.
- No re-write was due, so `rewrites_strayed` has still not appeared.
- **Merges:** 126 in the five runs. The 24 of the newest run, read by headline and outlet: 22 one event, one
  doubtful (a case count joined to the first death of the same outbreak) and **one wrong**, of the known
  kind: "Ruling closes Farmington data center lawsuit" (a Dakota County, Minnesota paper) with "County's
  insurance to pay for data center lawsuit" (a Cleveland, Tennessee paper). The gate turned the pair down.
- **The largest clusters are single wire stories, not runaway merges:** Ohio's first measles death in decades
  (325 articles from 229 outlets) and the Bank of England holding its rate (294). The gate turned both down,
  the first three times, as "a local health event". It is the largest cluster in the state and has no story,
  which is the kind of case the test set asked of the owner on U-21 would settle.

## Phase 2's spot-check of the published stories (13:00 to 13:30 UTC)

The plan's done-when for Phase 2 has three parts: the golden-set targets of §21.2, "a spot-check of 100
published stories [that] finds no ungrounded numbers", and a daily cost under the owner's ceiling. Production
reached 100 stories this morning, so the spot-check was made for the first time, on all 102.

- **The tool is `tools/worldstate/story_spot_check.py`** (new). It uses none of the engine's own reading, so
  a fault in `Voice.kt` does not hide in it. `list` prints the pages to fetch; `check` reads them and looks
  for every number of every story (headline, deck, summary, cover line, script, crawl, world line, quote, key
  figures, affected groups) in the visible text of the pages its writer read and in its sources' headlines.
- **Result: 800 numbers in 102 stories. 786 are in a page's visible text or a source's headline. 3 are only in
  a page's own data** (dw.com's live page keeps its text there; read by hand, they are its text: "30.3
  billion", "70 billion", "2030"). **None is missing where every page the writer read could be read here.**
- **11 numbers in four stories could not be checked,** because a page the writer read refused the fetch or
  failed here (17 of the writer's 291 pages; 274 were read):

  | Story | Numbers not checked | The page that was not read here |
  |---|---|---|
  | ICC urges EU to act now against US sanctions | "125 members", "27-nation bloc" (and "nine out of 10", which the tool counted as found on its digits) | standardmedia.co.ke (403) |
  | Iran says oil exports continue despite US naval blockade | "$35 billion", "$25 billion", "February 28" | middle-east-online.com (500) |
  | Australian cyberattacks hit 60+ organizations, expose millions' data | "14 million", "335,000", "70,000", "2027" | en.shafaqna.com (no connection) |
  | British Sign Language adds 100 AI terms including 'deepfake' and 'AI slop' | "about 7,000", "2007" | theguardian.com (403), en.shafaqna.com |

  A second try at those pages, with other headers or from a web archive, was not made: a page that refuses
  is left alone. The owner can open the four on the phone and look for the figures.
- **Read by hand as well:** the five numbers that are in a page but beside none of the words they stand beside
  in the story (`--context`). Three are the page's own sentence with the number in words ("at least five
  states … saw outages to payment services", "at least seven had pulled portals offline", "up from about
  2,300 last year"), one is a time of day, and one is the ICC story's "nine out of 10" above.
- **The check was seen to fail.** On a copy of the state with "433 megawatts" made 434 and "30.3 billion"
  made million, both were reported and the tool ended with 1; on the state as it is it ends with 0.
- **Its limits.** It looks for the number, and only those five were read for what the number is said of. The
  pages are as they are today, not as the writer read them. Its first reading missed four numbers that are
  there ("433.00MW" for 433, the live page's three), which is why it reads a page's own data apart and says so.
- **A fault of mine in making it:** the first list of pages held 15 fetches that the engine's robots.txt
  check had refused. Six of those pages came back; they were deleted unread, and `list` leaves such pages out.
- **Found on the way:** the engine's fetcher has read two pages of theguardian.com (37 Guardian articles have
  come in through GDELT; robots.txt allowed the two). The Guardian's API stays off until its terms are read;
  whether its pages are read like any other outlet's is the owner's to say.

## Gate v6 scored in full, and staging's seventh run (read at 14:07 UTC)

Pushing the spot-check tool started a staging run (`57f9c1a`, 13:14 to 14:06 UTC, every job OK, 35 requests;
staging has used 352 of the day's 400).

- **Gate v6 on all 200 of the owner's set: 18 passed, 15 right (precision 0.83, recall 0.68),** against 20
  and 16 for v4 (0.80, 0.73) and 15 and 14 for v5 (0.93, 0.64). Without rows 071 and 083, which its wording
  had in view: 0.82 and 0.70. On the 96 fresh clusters, as before: 0.86 and 0.43.
- **Where v6 and v4 differ on the 200:** v6 rightly turns down row 120 (an executive order "framed as a
  holiday gift"), and it loses row 138, "Japan commits $260 million to accelerate pandemic vaccine
  development" ("a single program's funding does not by itself constitute a broad structural change"), of
  which its passage says nothing. Rows 071 and 196 pass under v6 as under v4, and row 083 fails under all
  three.
- **So v6 is gate v4 within what two askings differ by:** a little more precise, just under the recall target
  on the owner's set, and lower on the fresh one. Neither candidate is a reason to move a profile, and the
  sets still hold almost no act of a state or a county.
- **The third merge prompt, live:** 14 merges in the run, each read by headline and outlet, all one event
  (among them the Korea University students' resolution with the impeachment it condemns, and Ohio's
  data-centre bill revived and then sent to the governor). Its live tally is 146 merges: 132 one event, 7
  doubtful, 7 wrong. One batch was refused, and the guard refused one lead-up side.
- **The writer on staging:** three askings, one story ("Nearly half of EU residents used generative AI in
  2026, Eurostat says"). The main model stands at 11 of 42 answered drafts under story prompt v3 there.
- Both merge golden sets are answered in full (325 and 176 pairs) and their scores are unchanged.

## Production's afternoon and evening (read at 21:30 UTC)

Seven runs since 12:24 UTC (13:51, 15:40, the cron's 15:51, 17:47, 19:04, 20:26 and the cron's 20:38), every
job OK. Each cron run started while a run's timer waited and took the chain over.

- **Requests:** 411 of the day's 600 by 21:21 UTC (gate 163, merge 115, story 133). 390 were answered, 13 came
  back cut off at the token limit and 8 got no answer.
- **The gate** passed 33 of 605 verdicts in the seven runs.
- **Stories: 112, 22 of them published on 18 Dec.** Ten were written since 13:00 UTC: "Nearly 1.5 million
  Afghans returned home in 11 months, IOM says", "EU Parliament ratifies Indonesia trade deal, removes most
  tariffs", "Ørsted's Hornsea 3 offshore wind farm starts generating power", "UK sanctions four South Sudanese
  officials, freezes assets", "Alberta government confirms cyberattack exposed residents' personal data", "EU
  sanctions Kyrgyz banks and crypto providers over Russia war", "Pakistan, ADB sign $750 million agreements for
  pensions and partnerships", "Power Grid launches ₹440 crore sovereign data centre in Manesar", "US expands
  Iran sanctions on 12 firms, 4 people; delists 9 tankers" and "El Niño flooding submerges Paraguayan village,
  displaces 32,830 families nationwide". None repeats an earlier story.
- **The writer:** 31 askings since 13:00 UTC: 10 stories, 13 drafts refused, 5 with no answer and 3 cut off.
  The main model gave no answer five times between 14:16 and 16:48 UTC, and the fast model behind it wrote
  instead, which is where the three cut-off answers come from. Story prompt v3 stands at 42 of 154 answered
  drafts in production, 22 of 92 on 18 Dec. The 13 refusals: a summary of 227 to 235 words five times (the
  limit is 220), a script of five or six sentences four times, a quote not word for word twice, and once each
  an unknown system with a name not in the sources ("Gurugram"), a number not in the sources ("6.2 million"),
  "will", and an affected group not in the list. **Four of the 13 were one cluster that should never have
  reached the writer** (the next section).
- **The two clusters of the morning.** The Greater Changhua wind farms have no story: the cluster is held until
  it gains reports. Nor has the Korean impeachment, and what I wrote of it at 13:00 was too strong: the cluster
  the gate passed holds eight reports of students' and judges' reactions to the impeachment, none newer than
  10:45 UTC, and production's other clusters on it report the Constitutional Court's hearings, which the gate
  rightly calls "not yet". The draft described the impeachment itself from those reports.
- No re-write was due, so `rewrites_strayed` has still not appeared.
- **Merges:** 155 in the seven runs. The 16 newest, read by headline and outlet: 15 one event, one doubtful (two
  sides of one political quarrel over the India–US deal), none wrong. The run's largest merge moved 153
  articles on Pennsylvania's measles outbreak onto a report of the same outbreak.

## A cluster was not offered its story: "U.S." and "US" (`a3bf796`)

- **What happened.** At 19:13 UTC the gate passed a second cluster on the CDC's life-expectancy report (four
  articles, among them "U.S. life expectancy hit another record high in 2025"). Production already has "US life
  expectancy reaches record 79.3 years in 2025, CDC reports". The cluster stands at 0.93 to that story, well
  over the clusterer's own 0.82, and it was still given to the writer, at 19:29, 19:31, 20:57 and 20:58 UTC.
  All four drafts were refused, for a summary of 227 to 230 words and a script of five sentences. Only that
  kept a second story on the same report from being published.
- **The cause is a reading fault.** A cluster is offered a story only where their headlines share a name
  (DEV-11). The extractor reads "U.S." as the letters U and S, and a single letter is no name. The cluster's
  headlines write "U.S." and "America"; the story's 166 headlines write "US" and "CDC". So they shared nothing,
  the cluster had no candidate, and no question was put to the judge. A hyphen does the same: "India-EU" was
  the one name "india-eu", which a headline that writes "India and EU" does not hold.
- **The fix.** `EntityExtractor.ofHeadline` reads initials with or without their full stops ("U.S.", "U.K.",
  "D.C.") and reads a hyphen between two words as a space as well. Everything the plain reading gives is kept,
  so a headline can only gain names. `StoryAttach` uses it, and nothing else does: the story check reads a
  draft as before (so "U.S." in a draft is still not looked for in the sources, and nothing more is asked of
  the writer), and so does the clusterer.
- **Checked before the push:** 416 tests, two of them new, with their expected values read from the shipped
  function first; three rule breaks on a copy of the engine, each seen to fail, the copy intact afterwards; the
  suite again on an export of the commit.
- **Dry run on a copy of production's state after its run of 21:01 UTC.** Of 423 passed clusters with no story
  one is waiting, and it is this one: it joins its story with no model request, the story gains four sources
  (three of them independent outlets, so it stops being "Unconfirmed"), integrity and foreign keys hold and the
  schema is unchanged. Among the 422 held clusters, which are read again only when they gain reports, six would
  now be put to the judge where they had no candidate at all, and three more would join at similarity, each
  the same event by its headline ("U.S. pediatricians expand early measles vaccine guidance…" with "US
  pediatricians urge early measles shots for babies in outbreak areas"; two reports that the India–Canada talks
  concluded with the story on it).
- **Not done: the clusterer.** It reads headlines the plain way too, which is one way a single event is split
  when it is first clustered. Measured on production's 18,780 articles: 450 headlines write initials with full
  stops, and 2,278 would gain a name from the new reading, nearly all of them from a hyphen; 55 name nothing
  today and would name something, 21 of them alone in a cluster of one. So the full stops are a small part of
  the splitting, and reading hyphens there would change which of an eighth of all articles may join. That
  needs its own measurement on a day of files before it is changed.
- **Staging:** the push started a run with 48 of the day's 400 requests left, so that run reaches the ceiling
  and reads DEGRADED. Nothing in it is under test: the change needs no model.

## A summary refused for its length is told what to write to (`2542e3f`)

- **What the afternoon showed.** Five of the thirteen refused drafts had a summary of 227 to 235 words against
  the limit of 220, and three of the five were retries: the refusal said only "it must be 120 to 220", and the
  writer came back at 227 and 228.
- **The change.** The refusal names a mark inside the limit: "Cut it to 198 words or fewer", or "Write at least
  132 words" for one that is too short. A model counts words roughly, and a mark a tenth inside leaves room for
  that. The limit is where it was: 213 to 220 words pass and 221 is refused. No prompt's text changes; this is
  the fault a retry is shown, as with the script's sentences this morning. The same sentence appears in the
  owner's hold queue as the reason a draft was refused twice.
- **Checked:** 417 tests (one new); three rule breaks on a copy of the engine, each seen to fail, one of them
  moving the limit itself; the suite on an export of the commit.
- **Not known yet:** whether retries now land inside the limit. That is read from the next day's drafts.

## Production's first run on the two fixes (22:18 to 22:37 UTC, read at 22:45)

- Every job OK; the state file passes its integrity and foreign-key checks; 430 of the day's 600 requests.
- **The life-expectancy cluster joined its story** with no model request, as the dry run had it: the story is at
  version 2 with 170 sources and is no longer "Unconfirmed".
- The run's three other joins were the judge's, and each is the same event by its headline: a report that the
  Duterte trial ended with a removal order, onto the story of her conviction; "EU and India sign trade deal to
  remove tariffs on most EU goods", onto the India–EU story; the State Department's sanctions on Iran's oil
  trade, onto the story of the day's Iran sanctions.
- No story was written: one cluster reached the writer and both drafts were refused, the second for the one
  word "certain" in "accounts for certain fuel expenses". No summary was over its limit, so the new refusal
  wording has not been used yet.
- **"certain" as "some".** The house voice lists "certain" among the forecast words, and the check refuses it
  wherever it stands. In production it has been named in nine refusals, and in all nine it means "some":
  "certain federal grants", "certain cases", "certain circumstances", "certain health costs", "certain
  sanctions" (three times) and "certain fuel expenses". The prompt already tells the writer to write "some"
  there. Reading the word by its sense would be a change to a check, and the checks change only on the
  owner's word (U-14, U-16), so this is put to the owner and nothing is changed.
- Staging's two runs of the evening (`a3bf796`, `2542e3f`) both ended without a failed job; the second met
  the day's ceiling of 400 requests and did no model work, as expected.

## Numbers

- Engine tests: 417. Rule breaks seen to fail on 18 Dec: 8 (the third merge prompt and the writer trial), 4
  (gate v5), 8 (its corrected passage), 11 (the two reading faults), 4 (the script refusal and the date), 4 (the
  guard on re-writes), 8 (gate v6 and the accents) and 3 (the trial's end and the outlet's name). Since U-13: 245.
