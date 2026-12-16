# World State: U-11 — gate v3, one event in one cluster, evidence kept (2026-12-16)

The decisions are in `docs/world-state/DECISIONS.md` (U-11, DEV-14, DEV-15, DEV-16). This file is the story of
the day: what was asked, what was built in what order, what went wrong, and what each number rests on.

## What the owner asked

After reviewing gate v2's golden set, the owner asked for six changes "as gate v3", then a re-score:

1. Something has to have happened. Deals nearing, proposals, intentions, threats, warnings, analysis,
   explainers and press releases do not pass until the act itself happens.
2. Don't throw them away. A rejected cluster that bears on an active forecast node goes to the evidence step,
   prefiltered by similarity to node statements, with its daily cost stated.
3. National acts pass only when they change something. Stopgaps and extensions do not.
4. A new normal needs a concrete, observable change. "More people are doing X" is a trend and needs data.
5. A sixth kind, Validated finding.
6. Clustering splits single events (the shutdown bill in four clusters, the India–Canada deal in four, the
   holiday ceasefire proposal in two). Check how often, fix the merge rule, add a split check.

"Then re-score v3 against my corrected labels and show me precision, recall and the pass rate."

The same message gave five label corrections (026, 027, 039 and 160 to Not; 174 to World-changing). For point 2
the owner chose "Hold now, route later": forecast nodes are Phase 6.

## What was built, in order

| Commit | UTC | What |
|---|---|---|
| `4a09cd0` | 08:26 | Gate v3 behind `"u11"`, staging only: the prompt, the "not yet" mark, the sixth kind, the re-read of a not-yet cluster, the labels (25 of 200 pass), migration V9. |
| `8fbcdc6` | 09:19 | A withdrawn model is not asked again in a job. Staging tries GLM-5.3. |
| `7a8ca23` | 10:10 | The cluster merge (DEV-15), the evidence prefilter (DEV-14), golden sets answered only by the model they score, production's fast tier on Nemotron Ultra, staging's second trial, migration V10. |
| `25db9a2` | 10:19 | After a "not yet", a story is built from what joined after it. |
| `9116802` | 10:37 | Tests that do not lean on which models the config names; four tests the review asked for. |
| `8cb8846` | 11:00 | An answer that ran out of room is retried with room; `models.token_budget_factor`; merge batches of ten. |

## The free models (DEV-16)

This took most of the day, and it is why the score is late.

- **07:50 to 08:28 UTC.** OpenRouter withdrew `meta/muse-ember-1.1:free`, the fast model, from its free
  catalogue. It answers 404. Every request still went to it first, then to Gemma (429 since 12-13), then to
  Nemotron Ultra, which answers at about two minutes a request.
- **The golden set stopped twice.** Staging's v3 run stopped at 60 of 200, then at 70 of 200 on the next
  push. Both runs are named for a model that never answered: every answer in them is Nemotron Ultra's. A
  golden set is now answered only by the model its run is named for.
- **GLM-5.3** (first trial) answered 429 on every try of a whole run.
- **Nemotron 3.5 Super VL** (second trial) answers every request, at about a minute each.
- **Both Nemotron models think a great deal.** The budgets had been set on Muse Ember. Where the thinking
  alone reached the budget, the answer was a 200 with nothing in it, and the engine read that as silence. The
  merge judge's first batch failed that way on both models. Now an empty answer that used its whole budget is
  retried with twice the room, and every request gets twice its prompt's budget.
- **Production** runs on Nemotron Ultra. Its gate passed 5 of 48 and then 2 of 64 clusters in two runs, against
  about 20% on Muse Ember. Fewer stories are written each hour, because each request takes two minutes.

The lesson, now a standing rule: free models come and go and differ in kind. Try a replacement on staging
first, read each request's outcome in `model_call` (who answered, how many tokens, valid or not), and never
take a run's headline line for the model that answered.

## The cluster merge (DEV-15)

**How often one event is split:** about 61 of the golden 200 (30%); 41 of a seeded 100 on staging.

**The first version** merged two clusters without asking when two of their article pairs passed §9.3 step 3,
and asked the fast model about the rest. 34 of 34 such pairs had read as one event, and 34 rule breaks were
awake. It looked finished.

**The review** (two reviewers, before any push) found no lost row, and this:

- The "two pairs" count took every copy of a headline as another pair. 11 of the 34 rested on one pair of
  headlines. One syndicated copy arriving would have merged a two-deal analysis into a story's cluster.
- A pair the model had called "different" could still be merged by that rule, and the answer was deleted.
- With the real embedding model, two different events told in one template stand as close as two reports of
  one: 0.845 for two ceasefires, 0.92 to 0.96 for two nights' attacks on one city.
- A cluster merged into a passed one inherited the pass unread. A merge into a story's cluster could turn the
  story from unconfirmed to confirmed with no model asked.
- A cluster that kept absorbing never closed: 265 hours in the reviewers' replay.
- The merge log held a count, not the articles, so no merge could be taken apart.
- The judge saw no dates. And one sentence of its prompt ("a deal's last talks and its conclusion are one
  event") was the engine's, not the owner's.
- A cluster's count of "different" answers never restarted, because two columns of one query shared a name.

**What shipped:** nothing merges without the model's answer; a "different" stands; a cluster with a story
never merges; only clusters the clusterer still holds open take part; the gate reads a merged cluster again
before a story is written; every merge logs its articles; the judge sees sizes and dates; and reports that
something is still to come are a different event from the thing once it has happened.

**The lesson:** 34 of 34 on one week's data, and 34 awake rule breaks, did not show any of this. The tests
proved the code did what was written. Only someone trying to break the idea, with the real model's vectors,
showed that what was written was wrong. For anything that changes stored data for good, that kind of review
comes before the first push.

## The evidence prefilter (DEV-14)

`EvidencePrefilter` gives a rejected cluster at most three forecast nodes whose statement stands at 0.55 or
more to one of its headlines. Nothing calls it until Phase 6. On production's 1,223 rejected clusters of
2026-12-15, against twelve trial statements about that week's storylines, 125 (10%) cleared 0.55: about 13
requests a day at ten clusters a request, to be capped at 24. Against Appendix D's thirteen seed statements
none did.

## After a "not yet", the story is the act's

The merge review also found a gap in gate v3's own design. A cluster rejected as "not yet" can pass days later,
when the act's reports join it. Its story was then dated from the first lead-up article, read from the
highest-tier article whatever it reported, and corroborated by outlets that had reported only the lead-up. Now
such a story is built from the articles that joined after the "not yet" verdict.

## Gate v3's score

Complete at 12:06 UTC, on the third model of the day. All 200 cases were answered by Nemotron 3.5 Super VL
under `prompt.gate.v3`.

| | Gate v2 (Muse Ember, stored) | Gate v3 (Nemotron 3.5 Super VL) | Target |
|---|---|---|---|
| Passes | 52 of 200 (26%) | 15 of 200 (7.5%; 95% range 4.6 to 12.0%) | 5 to 20% |
| Precision, labels as committed (25 pass) | 0.42 | 0.93 | 0.80 |
| Recall, labels as committed | 0.88 | 0.56 | 0.70 |
| Precision, the owner's five changes alone (32 pass) | 0.56 | 1.00 | 0.80 |
| Recall, the owner's five changes alone | 0.91 | 0.47 | 0.70 |

- **Wrong pass (1):** 157, the Justice Department clearing a path to exclude migrants from the census. U-11's
  rules flipped that row and the owner has not seen it.
- **Misses (11):** the cyberattacks on state systems (032, 049, 095, 196); measured trends (016, 083, 112,
  114); the solar plant (071); the export-licence rule (056) and the Canada–India deal (192), both marked
  "not yet".
- **The caveat that matters:** the model changed with the prompt. v2 was scored on Muse Ember, which was
  withdrawn that morning. The two Nemotron models agree on 69 of the 70 cases both answered, and production's
  first gate passed about 20% on Muse Ember and about 5% on Nemotron Ultra the same day. So a good part of the
  strictness is the model's.

Before it was complete, the set had been answered in part three times, twice by a fallback model under another
model's name:

| Run named for | Answered by | Cases | Passes | Wrong passes | Misses |
|---|---|---|---|---|---|
| Muse Ember | Nemotron Ultra | 60 | 5 | 0 | 3 |
| GLM-5.3 | Nemotron Ultra | 70 | 6 | 0 | 3 |
| Nemotron 3.5 Super VL | itself | 80, then 200 | 6, then 15 | 0, then 1 | 5, then 11 |

## The first merges

Staging's run of 11:01 UTC asked the judge about 59 pairs, the closest first: 53 "same", 6 "different". All 53
merges were read: 51 are plainly one event, two are arguable (a report of two deals signed together went into
one deal's cluster), none is plainly wrong. The six kept apart include two template pairs about different
cities, which is the case the review had feared. 802 pairs were still waiting, about 80 a run.

## The afternoon's run (12:17 to 13:19 UTC)

**The merge judge's score.** All 153 pairs of its golden set are answered: precision 0.99 on "same" (101 of
102) and recall 0.91 (101 of 111), against targets of 0.95 and 0.70. Its one wrong "same" joins a round-up to
the shutdown bill's cluster. The set still holds only three "different" pairs at 0.75 or more.

**Gate v2 on v3's model, 90 cases so far.** Staging now also runs the gate's set under the earlier prompts on
Super VL. Nine batches fit in the golden job's 20 minutes. On the first 90 cases v2 passes 22 on Muse Ember
and 12 on Super VL, and v3 passes 7 on Super VL. So about two thirds of the fall in passes came with the
model, not the prompt, and most of the lost recall too (10, 8 and 7 of 13 found). What v3 itself removed on
one model is four clusters U-11 asked it to remove and two the labels pass (049, 056).

**The merges.** 44 more clusters joined and 10 pairs were kept apart. All 97 merges so far were read: 91
plainly one event, six arguable, none plainly wrong. The India–United States deal's cluster reached 101
articles through ten merges, and the gate passed it at its third reading.

**What staging cannot show.** The split rate after merging. Each staging run takes in three hours of news and
about 150 new pairs, the judge answers about 55 in its ten minutes, and the queue went from 733 to 802 to 875.
Every answer so far is about a pair at 0.75 or more; the owner's own examples stand at 0.50 to 0.74. Of the 41
split clusters in the sample read before merging, 3 are merged, 15 wait, 13 were too old when merging began,
7 have a story and 3 have no question waiting. An estimate from those: once the judge keeps pace, about 22%
of clusters would still be fragments, most of them clusters that already have a story.

**A fault found by that trace, fixed.** A cluster whose question was dropped, because its partner had gained a
story, never asked about its next-closest partner. Now it is searched again.

**Production lost its only model.** Nemotron Ultra gave no answer in the runs of 12:27 and 13:29 UTC, so
nothing was gated and nothing written after 11:32, and both runs still read OK. The fast tier now names Super
VL, which answered on staging all day, and the main tier names Nemotron Ultra, so each has the other behind
it. A model that gives no answer is asked last for the rest of its job, and the record names the kind of
failure. Gemma, busy since 12-13, is named nowhere.

## The run after that (13:50 to 14:41 UTC): gate v2 on v3's model, complete

| Prompt and model | Passes of 200 | Precision | Recall |
|---|---|---|---|
| v2 on Muse Ember | 52 | 0.42 | 0.88 |
| v2 on Super VL | 28 | 0.61 | 0.68 |
| v3 on Super VL | 15 | 0.93 | 0.56 |

Against the labels as committed. The model took away most of the passes and the prompt most of the wrong
ones. Of the 14 clusters v3 stops passing on one model, ten are wrong passes by the labels (both stopgap-bill
clusters, the sanctions extension, "Trump to sign", the ultimatum and five more) and four are right ones
(049, 056, 114, 192). Seven misses are the model's under either prompt: three measured trends, three reports
of the cyberattacks on state systems, and the solar plant. Against the owner's five changes alone, v2 on Super
VL scores 0.79 and 0.69, but that reading counts stopgaps and "to sign" as right passes.

The same run merged 56 more clusters (153 in all, every one read, none plainly wrong, eight arguable) and the
queue grew to 936 pairs. Gate v1 on Super VL stands at 50 of 200.

## The evening: the judge checked blind, and U-12

My reading of the judge's merges was mine alone, and I wrote its prompt. So two blind labelers labelled the
178 pairs it had answered, rebuilt as they stood when it was asked, with 61 golden pairs mixed in as
controls. Each called all 153 merges one event. Of the 25 pairs the judge kept apart they agree on 11
(among them one kind of story about two places, three times), split on 2, and call 12 one event. Both read a
lead-up and its outcome as one event, as the owner's India–Canada example does, which is the opposite of the
sentence in `prompt.merge.v1`.

The owner then chose (U-12): review the merge code and then merge in production; a lead-up and its outcome
in one cluster; production to gate v3 now; a gate v4 drafted and judged on fresh clusters. The plan is in
`DECISIONS.md` under U-12, and each part is recorded as it ships.

## The night: U-12 built as far as its review allowed

**One slice, read before any push.** Production to gate v3, with the rule that a pass counts only when the
deployed gate gave it; the second merge prompt and its golden sets; a finding for a run in which no model
answers; and one more lost-question case in the merge. Sixteen rule breaks, each seen to fail, and a run of
the new code on a copy of production's state: 695 clusters due, 645 of them the first gate's passes, no story
waiting.

**The reviewer** (one, 416k tokens, with its own probes) found twelve things. The one that mattered most was
in the design, not the code: after a lead-up cluster joins its outcome, the story counts only the act's
reports in a single order of events. In every other order the lead-up's reports corroborate the act. I had
promised the owner the opposite when asking the question. So the second merge prompt and production's merging
came out of the slice and wait for a guard that knows the lead-up's articles one by one.

It also found, and I fixed before the push: earlier passes read in among the news; a hold after a "not yet"
that never held (in production, asleep until v3 arrived); a third way to strand a cluster's question; the
doubled reading counting every prompt's verdicts; one dropped connection demoting the tier's own model; three
gaps in the new finding. It fuzzed 870 merges and found no lost or doubled row.

On the final code the same copy of production's state shows 785 clusters due: the 645, 50 never read, and 90
that the first gate had rejected more than once and that have doubled since. The 120 the gate would take first
are all news, and no story waits.

**Gate v4** was drafted as three passages added to v3. Its own reader stopped one ("an index at a record
low": no words of the owner's, and a market headline in all but name) and narrowed the others. Two blind
labelers labelled 100 fresh clusters from production before any v4 text reached the engine: 96 agreed, 28
pass; 11 of the 50 drawn at random.

**What I got wrong.** I recommended turning merging on in production on my own reading of 153 merges, and
put the "one cluster" question with a guarantee the code did not keep. The blind labelers confirmed the
reading; the reviewer broke the guarantee. Both checks cost less than the mistakes would have.

**Push 1 went out at 20:23 UTC** (`3e2997c`). Staging's Gradle test step passed, and production takes gate v3
from its next run. Staging's own run showed something within minutes: it reached its day's ceiling of 300
requests after six, gated nothing, and read OK. The new finding counted a ceiling used up before a run and
not one reached during it. Fixed with the next push.

**Gate v4 went into the engine as a candidate** (`cf6f6f2`, DEV-18): the definition `"u12"`, which no
environment gates by. Staging's golden job scores it beside v3, on the 96 fresh clusters first and then on the
200. Every shipped gate prompt is pinned by the digest of its text from here on. Staging had no requests left
for the day, so the scores wait for its first runs after 00:00 UTC.

**Production's first run on gate v3** (21:09 to 21:33 UTC). 805 clusters were due, 653 of them the first
gate's passes. The gate read 110 in its 15 minutes, all of them news or old rejections that had doubled, and
no earlier pass ahead of them. Five passed and nine were marked "not yet". Of the five, one became a story
(Nigeria's inflation falling for a sixth month), one joined a four-day-old story that is no longer on the
ticker, two wait for a second source, and one was held because the writer named a country its sources did not.
Health read OK. The attach is worth a decision: a passed cluster may join a story up to seven days old, and
the ticker shows three.

## Numbers

- Engine tests: 263 after gate v3, 329 at the end of the day.
- Rule breaks seen to fail this arc: 151 (32 for gate v3, 4 for the withdrawn-model rule, 38 for the merge
  push, 7 for the not-yet story, 5 for the added tests, 7 for the room rules, 3 for the gate's stop and the
  hold, 4 for the earlier definitions, 3 for the dropped question, 5 for the model rules, 29 for U-12's slice, 14 for the gate v4 candidate).
- On a copy of production's real state, each push before U-12 gave the same gate and story queues as the code
  before it. U-12's changes them on purpose: no story waits on the first gate's passes, and the news is read
  ahead of them.
- Six workflows ran, thirteen agents in all, about 2.89 million tokens: two blind labelers and a reviewer for
  gate v3, two blind labelers for the merge pairs, two reviewers for the merge, two blind labelers for the
  judge's live answers, one reviewer for the U-12 slice, and two blind labelers with a prompt reader for gate
  v4. The first plan had said 1.2 million; the last two runs were the ones U-12's options named.

## Open with the owner

- Seven rows U-11's rules flipped that the owner had not seen (019, 033, 059, 061, 096, 120, 157), and four
  open rows (056, 069, 074, 114).
- Two sentences that are the engine's reading: in gate v3, a binding commitment counts only once the binding
  act has happened; in the merge prompt, "deal nears" and "deal signed" are two events.
- The pass band, the story job's cap and order, and production's move to v3, to merging and to a faster
  model.
- Before production merges: a second week of labelled pairs, with more "different" pairs at high similarity.

## Owner check

Nothing on the Pixel: no app was built. News → World State keeps updating on the first gate. Since about
08:30 UTC on 12-16 it gets fewer new stories, because the free models that still answer are slow and strict,
and between 11:32 and about 14:40 UTC it got none: production's one model did not answer.
