# 24 Dec 2026: finishing Phases 0 to 2 (U-25 to U-28)

The owner stopped Phase 3 until Phases 0 to 2 are finished (U-25), approved the two blind labelers on the
condition that they run last and that everything else is done first, step by step (U-26), and answered eight
questions in two sittings (U-27, U-28). This is what was done, in the order it was done. `docs/world-state/DECISIONS.md`
holds each decision in full, and `docs/world-state/AUDIT-phases-0-2.md` holds where every requirement stands.

## The audit, and its order

- Phase 0's digests give each of the 415 requirements a phase: 35 to Phase 1 and 72 to Phase 2; with G-01 to G-10
  that is 117 rows. The rows live in the tests' index (`requirements-phases-0-2.json`), `RequirementsTest` holds
  it, and `tools/worldstate/render_audit.py` writes the audit file from it.
- U-26's order: Phase 1's leftovers (the owner's); Phase 2's engineering; Phase 2's questions for the owner; the
  story test sets, with the two labelers last; Phase 2's done-when and its demo.
- An item is open while its state begins with the word "Open", so a state can say how far it has come.

## What was built

| Item | What | Where it stands |
|---|---|---|
| A1, A2, A6, A7 | the index and its test; an end-to-end test; job limits from configuration; ISO country codes | done (`ccb56d0`) |
| A8, A9 | the restore drill; the sources' terms read (F-05) | done |
| A4 | the urgent path inside an hourly run (DEV-33) | done (`c93ad6b`) |
| A5 | a story that rests on media of uncertain origin is held (DEV-34, `prompt.story.v4`) | on staging (`5b10036`); production on the owner's word (B9) |
| A3 | the pass rate by day, the three-day alert, the console's chart | engine `46d8568`, app `8c80471`, built in #2265 |
| A10 | a held story's sources in the console; no draft (U-28) | the same pushes |
| A11 | sources in other languages (U-28: "Build it now") | measured; the scope of outlets is with the owner |

## The owner's answers

- **U-27** (Phase 1's leftovers): the Guardian's API stays off; the tier list is approved as it stands; a story is
  re-written only when the act arrives; staging keeps the shared key.
- **U-28**: no refused draft is kept or shown; the pass band is 3 to 15%; other languages are built now; the
  account's privacy setting stays.

## Numbers that were measured, and one that was wrong

- **The urgent path:** of production's 401 passed clusters, 23 met §9.11's test, and one had waited 477 minutes.
- **Media of uncertain origin:** none of production's 170 stories rests on such evidence.
- **The pass rate by day, by the shipped function:** 8.2, 6.4, 8.3, 5.4, 4.3, 5.8 and 4.3% on 17 to 23 Dec. I had
  noted other figures that morning (14.0, 6.8, 8.3, 4.8, 4.1, 5.6, 4.0, 5.5%), counted by hand another way. The
  function's are the ones the owner decided by.
- **The translated feed:** about 208,000 rows a day against the English file's 68,000, every headline in its own
  language. Everything GDELT's English metadata flags would take about 700 translation requests a day, more than
  production's ceiling.

## Lessons

- **A push while a staging run waits cancels the waiting run.** The concurrency group keeps one pending run, so
  runs #86, #88 and #89 never ran. The later commit holds the earlier one's changes, so nothing is lost, but a run
  that was meant to be read does not happen. The Particle-1 trial's first run was #87, not #86.
- **A rule break that fails nothing may have removed a condition another one repeats.** Taking the day's outer
  end out of the pass-rate query failed no test, because the inner query has the same end. Broken there, the test
  fails. The rule lives where its removal changes the answer.
- **The resolve gate reports every new Compose name in a file that had none** (Canvas, Offset, Size, Stroke). The
  way to settle them is a typed probe: the same code with stand-in types, compiled against the real Compose
  libraries with `tools/android_compile_check.sh -l …`, and seen to fail on a planted typo.
- **App work can be saved unbuilt:** a commit whose message carries `[skip ci]` starts no workflow, and the build
  is started by the next commit that touches an app path. That kept the console's half safe through the wait for
  the owner's answer without a second 706 MB download.
- **From this container GDELT's zip files answer 404 at `data.gdeltproject.org`,** though its file lists answer.
  The same files are served at `https://storage.googleapis.com/data.gdeltproject.org/gdeltv2/`.
- **A hold that the writer could talk its way out of is not put to the writer.** The media hold is decided by the
  engine from the tier of the SOURCE named and its own words; the prompt names no tier and no consequence, and
  what a first draft said the retry cannot take back.

## The first translations (13:00 UTC)

Staging's first run with the translated feed stored 2 articles from 48 translated headlines: the English headline
has to match a keyword group, as every English headline has to, and one in twenty-four does. Both stored
translations are faithful. The 46 that were not kept had been stored nowhere, so nothing could be said of them;
every translation goes to the run's log now. Forty headlines filled a request to the brim, so a request holds
twenty. Flint, the last model of staging's chain, held the job for ten minutes and answered nothing, and is out.

GDELT's English names are a machine's reading of a machine's translation. For an Arabic article they gave "Jane
Shaheen" and "Thomas Massey". **They can tell the writer who is in a story, and they cannot ground how a name is
spelled.**

Particle-1, the writer on trial, gave its first draft at its fourth request, and it passed every check at the
first try in a quarter of the tokens the fast model uses. It is rate-limited most of the time.

## The merge judge moves in production (U-29)

The fourth merge prompt finished both of its sets on staging on 24 Dec: `merge-live-v4` 176 of 176 at precision 1.00
and recall 0.90, `merge-v4` 149 of 149 at 1.00 and 0.95, with 105 live merges read (99 one event, 6 doubtful, none
wrong). The owner's word, at about 12:00 UTC: "Move merge judge". Production's profile names the fourth prompt
with six pairs a request, the batch all of that evidence was gathered at.

Two things the question had not said were measured before the switch and told with it. The fourth prompt settles
about 26 to 36 pairs a run where the first settled about 40: its requests are longer, and a quarter come back
empty at the token limit. And a later prompt asks an earlier one's "different" once more: 2,453 pairs in
production, 867 of them at a closeness of 0.7 or more, where the queue before held 44 such pairs. A pair with a
cluster the gate has not read still goes first, so new events are not kept waiting.

**The lesson:** a question to the owner about moving a prompt says what the move does to the queue and the pace,
measured, and not only how the prompt scores.

## The models' outage, and a statement of mine that was out of date

Both of the owner's models are NVIDIA's. The writer's has answered 404 since 23:05 UTC on 23 Dec. The fast one gave
no answer from about 08:39 UTC on 24 Dec, so production's run of 08:43 gated and wrote nothing. It was silent for
under an hour: by 09:00 it answered staging again, and production's next run (09:44 to 10:22 UTC) gated 90 clusters
and wrote two stories with it.

At 10:46 UTC I told the owner that production was still not gating or writing. That was what the 09:00 listing
and the 08:43 run had shown; I had not read production's state since, and its state of 10:22 said otherwise. The
check-in a minute later found it. **A statement about what production is doing now is read from production's
newest state, at the time it is made.**

Staging tries Particle-1 as writer with Flint behind it; its first run with them was #87. Production's models are
the owner's to move.

Flint was taken out of staging at 13:22 UTC, after it held a job for ten minutes and answered nothing.

## Production's first run under the new merge prompt (13:03 UTC)

Read from production's state of 13:30 UTC. The merge job asked 2,445 earlier "different" pairs once more and put
36 pairs of held acts first. Its first batch was cut off at the token limit twice, at 8,000 tokens and again at
16,000, which took six of its twelve minutes; two requests were answered. 12 pairs were settled, 2 of them merges,
and both merges are one event. One gave a lone report its second source, and the story was written in the same run.

**The cost was as told to the owner, and more on this run:** 12 pairs settled where the first prompt settled 40.
Whether the same hard batch is cut off in every run is the next thing to read.

## The writer reads other languages (slice 2, DEV-36)

The plan of the morning was that GDELT's English names would ground the names of a story written from a report in
another language. **It was measured before it was built, and the measurement overturned it:** GDELT's names of
people come out of a machine's translation ("Antonio Coast" for António Costa, "Moses Erkan" for Musa Erkan), and
an article headed with Zelensky's name had no person at all. Its places are another matter: names from a gazetteer.

So the checks read the outlet's own words, as for an English report. A number is read in its own digits and marks,
a place may go by the English name GDELT read, a person is named only where the page writes the name as English
does, and the headline as a model put it into English grounds nothing. The engine's own readers were run on twelve
real pages in six languages before the push.

- **A model's words ground nothing a model writes.** That is why the translated headline is shown and not read.
- **A plan made before the data is a guess.** This one was written into a task and a check-in before a single row
  of GDELT's names had been read beside its article.

## A work-in-progress push that built the apps (13:53 UTC)

While the rule breaks of slice 2 ran, the slice was saved on `claude/world-state-wip`, so that a reclaimed
container could not lose it. The commit changed only the engine. But GitHub measures a push against the branch's
last tip, and that tip was a day old: the push carried a day of changes with it, the two apps' among them, and
both app workflows started.

- Nutrition #183 was published at 13:56 UTC. Its code is build #182's.
- LCARS #2266 was cancelled at 14:05 UTC in its build step, before it published. `latest` still holds build 2265.

**A push to the work-in-progress branch carries the skip mark.** "No workflow runs there" was never a property of
the branch. It only looked so while the branch moved in step with `claude/world-state`.

## The batch that stood first in every run (15:05 UTC, DEV-37)

Production's second run under the new merge prompt began as its first had: the same six pairs in the first
request, the judge out of room at 8,000 tokens and again at 16,000, eight of the job's twelve minutes gone. The
two runs' requests carried the same number of tokens to the digit, which is how the batch was known for the same.

The six are the pairs of held acts that stand closest, and all of them are hard: the US and measles, the
cyberattacks on US states, the war in Ukraine. A request that got no answer left its pairs where they were, so
they stood first again. Now such a pair is asked alone, and one the judge cannot answer alone is not asked again.

- **One run is not a pattern, and neither is its absence.** After the first run I looked at staging, saw the
  first request cut off in one run of eleven, and called production's a one-off. Staging's queue is not
  production's: production had just had 2,445 old questions put back at the head of its queue.
- **What decides is the thing itself.** The token counts of the two requests were in the state file all along.

## The first story tried from another language (14:57 UTC)

A Hungarian report passed the gate alone: four tankers hitting mines in the Strait of Hormuz. The writer was given
its page and wrote plain English, and the checks refused the draft for "four", "three", "two", "eleven", "Basra",
"Hormuz" and "American". All seven were true. The page says "négy tanker", "Bászra" and "Hormuzi-szoros".

**A check that reads letters cannot check a translation.** Twelve real pages had shown that digits and places
come through; they could not show what a draft would be refused for, because no draft had been written from
them. The slice was verified on what it reads, and not on what a writer does with it.

## A conclusion from one run, corrected by the next (16:27 UTC)

An hour after the first story from a foreign report was refused, the next run wrote it. The retry is told which
words were refused, and it wrote without them: "a strait", "several oil tankers". True, checked and vague; and
the fold job then joined it to the English story of the same event.

I had told the owner that such a story "will seldom get through". **That was one run read as a rule, twice in
one afternoon:** the merge job's cut-off batch was called a one-off from staging's runs, and this was called a
pattern from one refusal. What a second run would show was an hour away both times.

Production's stuck batch, for its part, was answered at its third asking. The fix for it is in, and has not had
to act.

## The owner's answer: wait for English (U-30, 22:34 UTC)

Asked three times in the afternoon, with what each run had shown. The owner's answer: "Wait for English". No story
is written from reports in another language alone. They are found, translated, clustered, gated, shown as sources
and counted as corroboration, and a cluster of them is held until an English report joins.

Staging's writer went back to the fourth prompt the same evening. The fifth prompt and its reading stay in the
engine, held by their tests and used by no profile.

- **What was built for the writer in the morning was set aside by the evening.** It was built before a single
  draft had been written from a foreign page. One staging run with a writer that was simply handed such a page,
  before any of the machinery, would have shown the question for the owner a day's work earlier.

## Production reads other languages (U-31, 25 Dec)

Asked whether production should read the translated feed, the owner answered: "As long as anything that needs
to be done beforehand is done, yes." So the morning went to finding what that was. Four things, in four pushes,
came before the switch:

- **One outlet, one source.** An article was known by its exact address, so Euronews in Spanish and Euronews in
  English were two sources. Under U-30 a translated report corroborates, and an outlet must not corroborate
  itself. A sub-site of a Tier 1 or Tier 2 outlet is now stored as the outlet (DEV-38).
- **The BBC's two addresses.** The first push made them one outlet where a cluster grows. Listing every place
  that compares two addresses then found two more, in SQL: a cluster joining a story, and a fold.
- **Number marks.** A Greek "41.000 homes" had been kept as written. A number that the translation copied
  letter for letter is now written as English writes it.
- **An act reported only in translation.** After a "not yet" a story rests on the act's reports alone. With
  those all translated and the lead-up in English, the writer would have been asked with nothing to read.

**What found them.** The first and the third came from data: staging's state, and a run's log. The other two
came from reading the code against the owner's rule before anything had gone wrong, and no state held a case of
either. The question that worked was a list and not a judgment: every place an address is compared, and every
path by which a cluster reaches the writer.

- **A test that passes with its rule taken out proves nothing, once more.** The test for the BBC's addresses
  joined two clusters to one story in turn. By the second join the story held both addresses, so the rule could
  be taken out of that path and the test still passed. Each case has a store of its own now.
- **One direction holds one side.** A comparison of two addresses has two sides. A test with the story at
  `bbc.co.uk` and the newcomer at `bbc.com` holds one of them; it takes both orders to hold both.

**The first run (12:26 UTC).** One request, and under two minutes. Seventeen headlines were put into English,
all faithfully, and four were kept. One joined the English cluster of its event, stored under its outlet's own
address; three stood alone and the gate turned them down. No story came from them. On staging in the same hour
Euronews in Turkish joined a cluster that held Euronews in English and counted as no new source: the morning's
rule, met by a real case within two hours of being written.

## Production writes with the fourth story prompt (U-32, 25 Dec)

The one question left in step 3 of the order. The owner: "Move to story v4". Staging had written with it for a
day: 39 requests, 17 stories, none refused or held over the question on media.

- **What the numbers could and could not say.** No real case had come up on staging, so the hold had only been
  seen in tests. The owner was told that, and offered "wait for a real case" beside the move.
- **A "yes" that leaves no mark.** A draft that says its story rests on such media and names a strong source
  that verified it passes like any other, and nothing records that it said so. So "the writer has never said
  yes" could not be claimed, only that no story was held and no draft refused. If the hold's rate is ever to be
  measured, the answer has to be kept.

## The two story sets that need no labels: voice and grounding (25 Dec)

§21.2 lists five sets of a hundred stories. Three need labels (plot role, world system, magnitude: DEV-39). Two
need none, and Phase 2's done-when asks for the second in words of its own: "a spot-check of 100 published
stories finds no ungrounded numbers".

| Set | §21.2's metric | Target | Measured on the hundred |
|---|---|---|---|
| Voice | Length and forbidden-word passes after retries | 100% | 100 of 100 |
| Grounding | Ungrounded numbers or entities after retries | 0 | none found; 11 stories could not be checked in full from here |

- **What was read.** The hundred stories of `golden/story-v1.json` as they stood in production's state of
  15:23 UTC on 25 Dec. 98 were written from the text of pages and 2 from headlines alone; 67 are marked
  Unconfirmed.
- **Every draft already meets these checks** before it is published, against what its writer was shown. A draft
  that fails is tried once more and then held. So by the engine's own count nothing ungrounded and nothing out of
  voice is ever published, by construction. A measurement on the stories that stand adds two things: today's
  limits and rules on stories written under earlier ones, and a reading that is not the engine's.

### Voice
`StorySetVoice` (in the engine's test sources, so every build compiles it against the engine's own functions)
reads each story's headline, deck, summary, cover line, script, crawl and world line by today's limits (a headline
of 90 characters, a deck of 30 words, a summary of 120 to 220, a cover line of 6, a script of 2 to 4 sentences
and 70 words, a crawl of 90 characters that begins with its role) and by `Voice.words`.
- **100 of 100 pass both.**
- Seen to fail: with "This will certainly be a crisis!" planted in one summary and an over-long crawl without its
  role in another, it named all five faults.

### Grounding, by a reading apart from the engine's
`tools/worldstate/story_spot_check.py`, now with `--set` to read the set's stories out of a whole state file.
- **The pages.** 278 pages behind the hundred have a fetch on record that robots.txt did not close; 245 of them
  gave the writer text. Each was fetched once, as a reader would. 252 answered. 26 did not: 403 from eleven, 406
  from four, 503 from two, 502 from two, 410, 404, and five connections that failed. The nine that had failed
  without refusing were tried once more, and the five failed connections once over HTTP/1.1; none answered. A
  page that refuses is left alone. Of the 245 pages the writer read, 224 could be read here.
- **The numbers.** 916 in the hundred stories. 878 are in a page or a headline. 3 are only in a page's own
  data. 35, in ten stories, could not be checked because a page of that story did not answer. **None is missing
  where every page could be read.**
- **The three in a page's own data.** Two are figures a script spells out ("thirty-five percent", "seven hundred
  ninety-nine dollars"), and the engine's reading finds them in the article as 35 and 799. The third ("one in
  ten") is in a story whose Guardian page refused.
- **Found on the way, and mended in the tool.** One story was written from two headlines alone, because both
  pages are closed to robots, and its summary says when each report ran. The writer is shown each source's date
  of publication beside its headline, and the tool did not look there: it called those two days and the year not
  found. It now looks for a date or a year, and for nothing else, in the sources' own dates. A day of the month
  and a figure of the same value are counted apart, so the one cannot stand in for the other.
- Seen to fail: a planted "987,654 pounds" was reported, and so were a planted "March 3, 2019" and "21 towns"
  in the story whose sources ran on the 21st.
- Also mended: a page fetched again for a re-write was counted as two pages in the summary line.

### Grounding, by the engine's reading
`StorySetGrounding` (test sources): every number in every field and every name in the summary, by
`Voice.ungroundedNumbers` and `Voice.ungroundedEntities`, against the pages as they stand today. First against
what the engine takes for the article, then against the whole visible page, which tells a change in the page's
layout from a number that no page holds. It reads the key figures too and counts every mention: 1,364 numbers.
- 89 stories have nothing missed in today's article text, and 90 nothing missed in the whole pages (in one, the
  newspaper a report cites is named outside the article's own block).
- **No story has a miss where every page could be read.** Ten have one where a page could not be read here.
- Seen to fail: the planted "987,654 pounds, said Zebulon Quixley" came back as a number and a name that no page
  holds.

### What could not be checked from here: eleven stories
The ten of each reading are not quite the same ten: the tool counts a date that the engine does not, and the
engine reads names that the tool does not. Together they are eleven. In each, a page the writer read refuses an
automated reader or gave no answer from this machine, so what the story takes from that page could not be
looked up. Nothing suggests a fault in any of them; they are simply unread. Anyone with a browser can open the
page and look.

| Case | Story | Not checked | The page |
|---|---|---|---|
| s062 | Australian cyberattacks hit 60+ organizations, expose millions' data (12-17) | 14 million, 335000, 70000, five million; names: australian, english, woolworths, bunnings, monash, ivf, wesfarmers, medicare, queensland, tafe, nsw, anthony, albanese | [en.shafaqna.com](https://en.shafaqna.com/500446/australia-cyberattacks-data-breaches/) gave no answer |
| s006 | British Sign Language adds 100 AI terms including 'deepfake' and 'AI slop' (12-17) | 7000, 2007 | [theguardian.com](https://www.theguardian.com/society/2026/dec/16/deepfake-ai-slop-new-terms-british-sign-language) refused (403); [en.shafaqna.com](https://en.shafaqna.com/500450/british-sign-language-ai-terms/) gave no answer |
| s083 | Pakistan, ADB sign $750 million agreements for pensions and partnerships (12-18) | 3.7 per cent, 2027, 3.2 per cent, 7.1 per cent, 0.7, 8.3 per cent, 9.0 per cent | [arynews.tv](https://arynews.tv/adb-extends-750-million-support-to-pakistan-for-two-major-reform-programmes) refused (403) |
| s080 | Cyberattack on Belgian tax authority steals data of 600,000 people (12-21) | 27000; names: belgium, belga, spf, apd, myminfin, france | [euronews.com](https://www.euronews.com/2026/12/21/belgian-tax-authority-hit-by-cyberattack-affecting-600000-people) refused (406) |
| s045 | EU and UK suspend EV tariffs for two years (12-21) | 31, 1.8 billion; names: jonathan, reynolds, mike, hawes, chinese | [just-auto.com](https://www.just-auto.com/news/eu-and-uk-strike-deal-on-ev-tariffs-and-rules-of-origin/) refused (403); [theguardian.com](https://www.theguardian.com/business/2026/dec/21/eu-uk-suspend-tariffs-ev-exports-car-industry-brexit) refused (403) |
| s025 | CDC releases plan to regain US measles elimination status lost in November (12-22) | 9210, ten | [theguardian.com](https://www.theguardian.com/us-news/2026/dec/22/measles-plan-outbreak-vaccine) refused (403) |
| s047 | Trump signs new five-year farm bill into law (12-24) | 11 | [ocj.com](https://ocj.com/2026/12/new-farm-bill-and-year-round-e15-signed-into-law/) gave no answer |
| s030 | Study finds more than 100,000 hallucinated citations in 2025 scientific papers (12-24) | 100000, 2025, 5.5 million, four; names: ssrn, pubmed, zhenyue, zhao, yihe, wang, paul, ginsparg, yian, cornell, california, los, angeles, berkeley | [nature.com](https://www.nature.com/articles/s41586-026-11457-9) answered 503, twice |
| s044 | Study finds climate change shifts tropical cloud formation to night (12-24) | 15, 2000, 2024; names: jakob, deutloff, hamburg, germany | [nature.com](https://www.nature.com/articles/d41586-026-04180-y) answered 503, twice |
| s031 | China's generative AI users reach 711 million, adoption at 50.6 percent (12-24) | 2025, 1245, 955, 200 million, 60000, 13000, 757, 49, 20000, 1000, 2028, 700 million; names: smes | [bignewsnetwork.com](http://www.bignewsnetwork.com/news/279522361/ai-adoption-tops-80-in-china-key-industries-generative-ai-reaches-over-50-of-population) refused (403) |
| s027 | Guinea-Bissau transitional president pardons officers convicted of 2022 coup (12-24) | 11; names: afp, n'tam | [africanews.com](https://www.africanews.com/2026/12/24/guinea-bissaus-interim-leader-pardons-9-jailed-over-failed-2022-coup/) refused (406) |

### Cost
Production's own record of its model requests (`model_call`, 13 to 25 Dec): 4,025 requests, every one to a model
whose id ends `:free`, and a cost of US$0 on every row. The busiest day had 497 requests (17 Dec), under the
ceiling of that day and of this one.

### To repeat it
1. Download production's state and work on a copy.
2. `python3 -I tools/worldstate/story_spot_check.py list <state.db> --set <story-v1.json>` prints the pages; fetch
   each once into a directory outside the repository, and delete them afterwards.
3. `python3 -I tools/worldstate/story_spot_check.py check <state.db> <pages> --set <story-v1.json>`.
4. Compile the engine with its tests (CLAUDE.md, "Pure Kotlin locally") and run
   `dev.mascwa.worldstate.engine.StorySetVoice <state.db>` and `…StorySetGrounding <state.db> <pages>`.

## Production's first story under the fourth story prompt (16:35 UTC, 25 Dec)

Three runs after the move had asked the writer nothing: the gate passed no cluster on a quiet Christmas afternoon.
The run of 16:19 UTC did. Its gate passed a cluster it had turned down at 13:51 as "an announced future response
rather than an act" (NATO saying it would strengthen its defences), once the reports of the act itself had joined:
**"Finland shoots down Russian cruise missile in its airspace"**.

- **How it was written.** By the urgent path (DEV-33): a HIGH pass that looked TECTONIC with a Tier 1 report of the
  act, so it went before everything else. The withdrawn model answered 404, the second model wrote it in one draft
  of three minutes, and every check passed at once. Seven sources, six of them independent, among them Politico
  (Tier 1) and the New York Post (Tier 2); three pages read. It is not marked Unconfirmed. The writer classed it
  ESCALATION, CONFLICT_SECURITY, levels 2, 2, 2, which is a WAVE.
- **The question on media.** The story rests on no image, audio or video, and nothing was held. A "no" leaves no
  mark, as noted above, so all that can be said is that the request went out under `prompt.story.v4` and the draft
  passed.
- **Read by hand** against the two pages that answer (Politico refuses an automated reader):
  - The quote, "Finland is not facing a military threat.", stands word for word in President Stubb's statement.
  - The F-18s, the forest near Lake Pyhäjärvi, the summoned ambassador, Russia's "could have come from anywhere",
    the 830-mile border and the missile's range of 4,000 kilometres are all there.
  - Three things rest on Politico's page and could not be looked up: the border's 1,340 kilometres, the
    investigation by the Border Guard and the Central Criminal Police, and the sentence that this is the first
    known Russian cruise missile to cross into the Nordic or Baltic countries.
- **One thing the story says more firmly than its source.** President Stubb's words are that the object "was
  highly likely a Russian Kh-101 cruise missile", with the investigation still under way; both pages that answer
  keep the hedge in their own words too ("most likely", "may have been"). The story's deck says
  "Finland says it shot down a Russian Kh-101 cruise missile", its summary that officials "identified the object
  as" one, and its headline states it flatly. Politico's own headline states it flatly too. Nothing in the story
  is false to its sources, and Russia's answer is reported. But the hedge is gone, and the specification's first
  rule for a doubtful case is "Honesty about uncertainty".
  - No check of the engine looks for this, and none easily could. Chapter 14's house rules, which every prompt
    carries, tell the writer to attribute figures and to give each version where sources disagree; they do not
    say to keep a source's own hedge. §17.1's third rule ("Attribute every figure and every claim that is not an
    observable fact") is wider than they are.
  - What would mend it is a passage in the next story prompt, tried on staging first. That is a new prompt
    version, so it is put to the owner.
- **With this the audit's row ETH-09 is done**, and nothing of Phases 0 to 2 is open but the labels of the three
  story sets. The two labelers, approved by U-26 to run last, run now.

## The two blind labelers (25 Dec, 16:48 UTC)

With ETH-09 done nothing of Phases 0 to 2 was open but the labels, so the workflow the owner approved as U-26
ran: two labelers, four batches of 25 stories each, eight agent runs, five and a half minutes, about 1.36 million
tokens. That is more than the earlier labelers' runs cost; most of it is each run reading a batch of 140 KB in
several parts.

- **What a labeler was given.** The committed brief and one batch, by path, with the instruction to open nothing
  else. The folder held those five files only, and the batches were the committed tool's, byte for byte.
- **That they kept to it** is read from each run's own record, not from its word: every run made only reads, of
  the brief and its own batch, and the line numbers it was served cover both files to the last line.
- **How far the two agree:** role 92 of 100, system 97, class of magnitude 91 (never more than one class apart),
  all three 84. Sixteen stories carry a split: eight on the role, three on the system, nine on the class.
- **The sentence that decided half the roles.** The brief adds to §10.1's test a sentence of the engineer's: an
  existing storyline is judged against the app's list of that moment "and against nothing else". The labelers
  followed it and said where it went against the story: "In substance an ESCALATION of a war running since
  February, but none of the storylines listed for it is the Iran-US confrontation and the brief says to judge
  against those alone." 22 stories that both called an inciting incident carry such a note from at least one of
  them. The app has read the news since 13 Dec; the outbreak, the blockade and the war are older than that.
  - The lesson for a brief: a sentence that narrows one of the owner's tests is a ruling, and a ruling is the
    owner's. It should have been put to the owner before the labelers ran, not found in their notes after.
- **What is not done yet.** The owner's reading of that test; the owner's settling of the splits; then the labels
  go into the set, and only then is anything scored or asked.

## The third labeler, and a plan with one voice (25 Dec, 20:42 UTC)

The owner ruled on the test (U-33: "Judge by the world") and chose a third blind labeler to settle what was open
(U-34). The second brief carries the ruling in the owner's words and drops the engineer's sentence.

- **Two things told to the owner with the question were wrong, and both were the engineer's.**
  - "This touches about 22 of the 100 labels." The count came from a pattern run over the labelers' notes. Read
    one by one, the notes show the sentence decided most roles. A number given to the owner to decide by is
    computed from the data; a pattern over prose is an estimate, and it should have been called one and checked
    by reading before it was given.
  - "Where two of three agree, that stands." For the system and the class that works. For the role it cannot:
    the ruling changes the test, so the two who read under the old sentence are no voices under the new one, and
    the third labeler stands alone wherever their notes do not happen to name its role.
- **What the third labeler found.** 71 of the 100 stories are an ESCALATION under the ruling, and 10 an inciting
  incident. It follows from the ruling and from §10.1's own example: most of what passes the gate is a further
  step of something already going on. While the app is young the role says "escalation" of most stories, where
  under the engineer's sentence it said "inciting incident" of most. Neither tells a reader much; the roles tell
  more once the app holds the storylines its stories belong to, and keeping those is Phase 4's work.
- **Where it stands.** System and class: settled by two of three on every story. Role: 63 backed by the first two
  (they agree, two of three agree, or their own note names the role), 37 resting on the third labeler alone.
  Those 37 are put to the owner.

## The fourth labeler (25 Dec, 20:55 UTC), and where the labels stand

The owner chose a fourth blind labeler for the 37 roles that rested on one labeler (U-35). It read those stories
under the second brief, in two batches made by `story_label_batches.py` from a list of case ids.

- **It gave the third labeler's role on 34 of 37.** Two labelers who read the owner's ruling, apart, agree on
  those. On the three where they differ, the fourth sides with the first two: it kept WORLD_DETAIL for two
  figures of a "new normal", and INCITING_INCIDENT for a cyberattack whose own text names no earlier one.
- **How each label is made** (`story_labels.py settle`):
  - the system and the class of magnitude by two of the first three, on every story;
  - the role by all three (37), by two of three (5), by the third labeler where a note of the first two names
    its role (21), by the third and fourth together (34); three are marked and are the owner's.
- **What it cost.** Four runs, fourteen agent calls, about 2.3 million tokens: 1.36 for the first two labelers,
  0.66 for the third, 0.30 for the fourth. The first pass would not have needed a second and a third if the
  sentence about the app's list had been put to the owner before any labeler read it.
- **The record.** `docs/world-state/drafts/story-labels/` holds each labeler's answers with its reasons, the
  settled draft, and `TABLE.md`, which the owner checks. `story-v1.json` is untouched until then.

## The owner's check, and the labels in the set (25 Dec, 21:05 UTC)

The owner was sent the table and asked four things in one go: the role of each of the three stories the two
labelers under the ruling had split on, and whether the other 97 stand. The answers: INCITING INCIDENT for the
cyberattack on Libya's sites, WORLD DETAIL for the two figures, and "They stand" (U-36).

- **In all three the owner chose what three of the four labelers had said**, against the one who had read the
  ruling most widely. A cyberattack whose own text names no earlier one starts something, even in a year full
  of them; a count of who uses a thing is a "new normal" and not an escalation.
- **The labels went into the set before anything that scores them.** One commit holds the labels, the tests that
  pin them and no answer of any model. What the writer classed the stories as is bundled after it, and the job
  that asks each case again starts with the next staging run.
- **As labelled:** 68 escalations, 11 inciting incidents, 9 world details, 8 foreshadowings, 2 fallouts, 2
  turning points; 58 waves, 38 ripples, 4 tectonic.
- **How a label can change now:** on the owner's word only. `GoldenStoryTest` holds a digest of all hundred, so
  a changed role or level fails the build.

## The first score (25 Dec, 21:20 UTC)

What production's writer classed the hundred stories as, when it wrote them, against the owner's labels.

| | Target | All 100 | Super VL (52) | Ultra (48) | A rule with one answer |
|---|---|---|---|---|---|
| Plot role | 0.75 | **0.45** | 0.33 | 0.58 | 0.68 (always ESCALATION) |
| World system | 0.85 | **0.78** | 0.73 | 0.83 | 0.30 (always CONFLICT_SECURITY) |
| Class of magnitude, exact | 0.70 | **0.59** | 0.58 | 0.60 | 0.58 (always WAVE) |
| Class, within one | 0.95 | 0.99 | 0.98 | 1.00 | |

- **Three of four targets are missed.** Phase 2's done-when is not met by what was written.
- **The role** is mostly the ruling: 40 of the 55 misses are a story the owner's reading calls an ESCALATION and
  the writer called an inciting incident or a world detail. The writer reads "no existing storyline" as the
  app's own list, which is what its prompt's words say and what the engineer's sentence told the first two
  labelers. It has never been told the ruling.
- **The class** is no better than calling everything a WAVE. The writer sits a class above the labels on 38 of
  the 41 misses. Its levels run high on depth most of all.
- **The system** is the one real skill of the three, and still five points short. A third of its misses are
  sanctions filed under government where the labels file them under the conflict they belong to.
- **The model that writes now does worse than the one withdrawn**, on the role by 25 points. They did not
  write the same stories, so part of that is the stories.
- **What it does not show yet:** the fourth story prompt, which production writes with. Staging asks each case
  again under it, five a run.

## The sixth story prompt (U-37, 25 Dec, 21:40 UTC)

The owner was shown the first score and four passages a new story prompt could carry, each in the words it would
stand in, and chose all four. `prompt.story.v6` is the fourth prompt with those four sentences and one line that
says where they stand.

- **Every sentence was the owner's before it was the prompt's.** The first labelers' pass went wrong on one
  sentence of the engineer's; this time each sentence was put to the owner in its final words first.
- **It is built on the fourth.** The fifth, which lets the writer read other languages, stays unused (U-30).
- **What will show whether it works:** the story set, asked again under it on staging, five cases a run. Nothing
  else measures the role, the system or the magnitude.
- **What nothing measures:** whether a story keeps its source's hedge. That is read by hand in staging's stories.
- **Production** writes with the fourth until staging's score is in and the owner says so.

## Three faults found while the sixth prompt was being scored (26 Dec, 00:18 to 03:00 UTC)

Reading each staging run as it ended turned up three faults. None was in the sixth prompt's own sentences.

### A role spelled as a reader sees it (DEV-41)

Three of the sixth prompt's first 26 drafts were refused because their role was "not a plot role". No earlier
prompt had a draft refused for that in 1,031 requests. The owner's ruling writes the role as a reader sees it,
"INCITING INCIDENT", and the stored value has an underscore. The reader now takes a role or a system however a
draft spells it, and a refusal says what was written. What those three drafts wrote is not known: answers are
not kept.

### The room a request may have (DEV-42)

The owner's writer has answered 404 since 23 Dec, so the fast model writes on both profiles. It thinks through
8,000 to 22,000 tokens a draft, and the engine let no request have more than 16,000.

| Of the 194 drafts asked of it | |
|---|---|
| First request cut off at 16,000 | 61 |
| The retry in the same room, asked to think less: cut off again | 30 of 60 |
| The retry after a refused draft: cut off | 21 of 32 |
| Lost to the limit, nothing wrong in the draft | 51 (26%) |

- The limit was the engine's own. OpenRouter gives that model 131,072 tokens an answer.
- The earlier trial of that model as writer (18 Dec) counted 19 cut off in 37 and took the 16,000 as given.
  Then the owner's writer answered, and it never ran out. The question came back when that model was withdrawn.
- A first draft now gets 24,000 and a retry 32,000. Staging's first run with the room cut off none of 13 drafts;
  three took 16,034 to 21,974 tokens, and the rest as many as before. Production got the same room that day.

### What the writer had never been shown (DEV-43)

After 30 stories the sixth prompt stood at plot role 17 right, world system 20 and class of magnitude 18,
against 12, 23 and 15 for the writer's own classes on the same 30. Better on the role, worse on the system,
short of three targets.

Setting the labelers' brief beside the prompt showed why. The labelers had Chapter 10's tables in full: for
each role a definition, a test and an example. The prompt had the definitions alone, shortened, since its first
version, though §14.4 says the TAXONOMY holds the chapter's tables.

- The role's commonest miss, an ESCALATION called an INCITING INCIDENT, is the line the chapter's examples
  draw: the first state to pass a law against the third.
- Six of ten wrong systems were filed under government because a government acted. The chapter's list for each
  system is longer than the prompt's was: "elections as institutions", "public administration", "policing as
  institution" and "surveillance" were among the words dropped. Whether the full lists change those answers is
  not known. "Courts" and "utilities" were in the prompt already.
- Depth was the level set highest above the labels. The chapter says depth is "how much their lives change";
  the prompt said only "depth".

`prompt.story.v7` is the sixth with the three passages as the chapter wrote them. The owner's four rulings stand
in it unchanged.

**What this says about method.** The labelers' brief was held to a rule: the owner's words, and no sentence of
the prompt's. Nothing held the other way round. A prompt that is scored against labels has to give the model
what the labelers were given, and that is now a standing rule.

**The sanctions sentence** (U-37's third, the engineer's wording) did not do what it was for: of four sanctions
stories it brought one right, left one wrong and came with two that turned wrong. The labels file a sanction by
what it is over (a war, terrorism) and not by who it falls on; a court's ruling on sanctions and a lifted
listing went under government. New wording is the owner's to choose.

## The seventh prompt's first fifteen, and the question the labelers asked (26 Dec, 04:10 UTC)

The seventh prompt gave the writer Chapter 10 in full. On its first 15 stories the world system and the class of
magnitude were a little better than under the sixth (9 and 11 right against 7 and 10) and the plot role was no
better (8 against 10). Six of its seven wrong roles were the old miss: a story about something already going on,
called an inciting incident.

- **The chapter's test pulls the wrong way.** "No existing storyline captures it" is §10.1's test for an inciting
  incident. Against the app's list it is the reading the owner overruled. Giving the writer the test in full
  gave that reading more weight, with the ruling still a sentence further down.
- **The labelers had more than the sentence.** Their brief said how the ruling meets the app's list, and their
  notes show each of them asking one thing of every story: does its own text show that this was already going
  on? "The text says an April 2026 list of 48 preceded it." "The text calls it the commission's regular review."
- **So the writer is asked the same thing** (`prompt.story.v8`, DEV-44), as a field it fills in before the role,
  and a "yes" beside "inciting incident" is refused. The engine already works this way where a rule has to hold:
  the gate's kind fixes the role for a first and for a new normal, and the question about media is a field with
  a check behind it.

**What this says about method.** A ruling given to a model as a sentence is weighed against everything else in
the prompt. A ruling given as a question with a check behind it is applied. The first is enough for a labeler
who reads a brief once; the measurements say it is not enough for this writer.

**The sanctions sentence** may not need new wording after all: with the chapter's full lists, all three sanctions
stories among the fifteen were filed under CONFLICT_SECURITY. Four more are still to be asked.

## The eighth prompt's first fifteen (26 Dec, 05:35 UTC)

The question moved the role: 11 of 15 right, where the seventh prompt had 8 and the sixth 10 on the same stories.
The world system came to 11 and the class of magnitude to 12.

The run's log shows the answer beside the role for every story. Read together they say where a wrong role came
from:

| Said | Chose | Stories | Right by the labels |
|---|---|---|---|
| already going on | ESCALATION | 10 | 8 |
| already going on | WORLD DETAIL | 1 | 1 |
| not going on | INCITING INCIDENT | 4 | 2 |

- **Two wrong answers.** A rate rise "citing persistent inflation" and a wage rise at a commission's "regular
  review" were answered "not going on": the question was read of the event, which was new. The ninth prompt
  asks whether the event was a further step in something already going on (DEV-45).
- **Two wrong uses of a right answer.** A resolution of congratulation and a refinery taken off a sanctions list
  were "going on" and were called escalations; the labels call them world details. The ninth says to choose
  among the other roles by their tests, and no more than that.

**The world system is now the furthest from its target**, and one pattern carries it. The writer's own classes
file 21 of the hundred under POWER_GOVERNANCE; the labels file 10. In 13 stories the writer said government and
the labels another system: seven about sanctions, two rules on energy, an AI law, a banking order, a decision
on refugees, the closing of a public archive. Each labeler wrote the same reason, unprompted: "I chose by what the
law changes, and not by its being a law." §10.2 lists "Governments, legislatures, courts, elections as
institutions": read with "as institutions" over all four, a story belongs there when it is about the
institution itself. That reading is the owner's to give, and it is asked before a prompt says it.

## The eighth prompt on the hundred, and the levers that ran out (26 to 27 Dec)

Staging carried `prompt.story.v8` through the whole set in a day: from 04:47 UTC on 26 Dec to 00:40 on 27 Dec,
120 requests. The ninth prompt (DEV-45), the eighth with its question reworded, was dropped after 36 cases: on
the 24 both had answered it was no better (role 16 against 18), and it answered POSSIBLE TURNING POINT three
times.

| | The writer's own classes | The eighth prompt | Target |
|---|---|---|---|
| Plot role | 0.45 | 0.68 | 0.75 |
| World system | 0.78 | 0.78 | 0.85 |
| Class of magnitude, exact | 0.59 | 0.76 | 0.70 |
| Within one class | 0.99 | 1.00 | 0.95 |

- **It holds where nothing was tuned.** On the 70 stories no wording has seen (s031 on): 0.69, 0.77 and 0.77,
  where the writer's own classes have 0.47, 0.79 and 0.63.
- **The role's score is not the whole of it.** Since U-33, 68 of the hundred labels are ESCALATION, so that
  answer every time would have 68 as well. What the eighth changes is where the errors lie: it answers
  INCITING INCIDENT 24 times (10 rightly) where the writer's own classes say it 41 times. It finds an inciting
  incident 10 times in 11, an escalation 50 in 68, a world detail 4 in 9 and a foreshadowing 3 in 8.
- **The world system is one pattern.** 14 of the 22 misses are a story filed under POWER_GOVERNANCE that the
  labels file by what the act is about, and none goes the other way: 0.92 with those right. Whether a prompt
  may say so was put to the owner on 26 Dec. All 13 stories about sanctions are filed as the labels file them.
- **What was tried for the role, and what each showed.**
  - *Wording.* The tables in full (v7) did not move it (8 of the first 15, where v6 had 10); the ruling as a
    question with a check (v8) did (11 of 15); the question reworded (v9) was no better. Two similar prompts
    give the same role on 28 stories of 36, so a difference of two or three in thirty is not a finding.
  - *Asking again.* The answer two of three prompts gave was right on 19 roles of 30, where the eighth alone
    had 20.
  - *Another model.* Every free model tried that is not NVIDIA's is limited by its own provider most of the
    time: GLM-5.3 answered none of ten requests, Particle-1 8 of 38, INTELLECT-4 one of five (that one a story
    draft that passed every check in 8,997 tokens). The story-set job leaves a case after two refusals, so the
    set could not be put to it.
- **The pace of the eighth prompt.** A draft took a median of 12,998 tokens and 170 seconds on staging (116
  drafts, 101 of which passed every check), where the fourth took 11,391 tokens. Production has written at
  most three stories in one run since 21 Dec.

Left for the owner on 27 Dec: the world-system reading, production's story prompt, and the role's target,
which no lever tried so far reaches with the one free model that answers.
