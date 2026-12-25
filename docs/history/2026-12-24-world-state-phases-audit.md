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
