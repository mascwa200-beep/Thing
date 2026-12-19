# World State, 17 December 2026: U-13, and a story is re-written when the act arrives

The detail behind `CLAUDE.md`'s line for this arc. The record of each decision is in
`docs/world-state/DECISIONS.md` (U-13, DEV-19). The day before is `2026-12-16-world-state-u11.md`.

## What production's first runs on gate v3 showed

Production moved to gate v3 at 21:09 UTC on 16 December. Its first three runs were read from its state file
with `tools/worldstate/gate_verdicts.py`.

- 330 clusters read. The news went ahead of the first gate's old passes in every run.
- 30 passed: 11 of 263 news clusters (4.2%), and 19 of the 67 old passes that were read again. 52 were marked
  "not yet".
- Of the 30 passes, 17 were taken up by the story job, and one became a story:
  - 6 were attached to stories written before the act;
  - 6 were held as a single Tier 3 source, most of them one-article fragments of widely reported events;
  - 4 were held because the writer's draft failed a check twice, three of those for form alone.

The India–EU trade deal was signed that day. 14 clusters reporting it passed, and they were attached to two
stories headlined "India and EU scheduled to sign free trade agreement Wednesday" and "EU authorises India trade
pact signature ahead of Brussels signing". No story said it was signed.

So the gate did what the owner asked, and the acts it passed were lost one stage later.

## The owner's four answers (U-13)

Asked in plan mode with those numbers:

1. A passed report whose matching story was written before the act: "Rewrite the old story".
2. When production starts merging: "Guard first". Lead-up articles are recorded one by one, one reviewer reads
   it, then production merges under the first merge prompt.
3. The gate's golden labels: "Also flip 074". Rows 056, 069 and 074 are "not yet"; 114 stays a pass.
4. An outcome that went the other way: "Same event".

The plan built on them was approved the same hour.

## Step 0: the labels are the owner's

`gate-v1.json` is marked reviewed, and 22 of its 200 clusters pass. No input changed, so the answers already
kept were re-scored without a request. Gate v3 on Nemotron 3.5 Super VL has 12 right passes, 3 wrong and 10
missed: precision 0.80, recall 0.55. It had read 0.93 and 0.56 while the three open rows counted as passes, two
of which it passes.

That push started the staging run that answers the 96 fresh clusters under gate v3 and the candidate v4.

## Step 1: a story is re-written when the act arrives

The specification already says it: §9.3 step 4 and PIP-07, "re-write on material change". The engine had built
the attach and never the re-write.

**The trigger** had to be found. A story of the first gate may be a lead-up or may already be about the act,
and nothing in the state says which. What the state does say is when the story was written, and which of its
clusters a gate that requires the act has passed since. So a story is due when such a gate has passed one of its
clusters and its own text rests on no such pass. The re-write is made from what joined those clusters after the
story was written. That is what the story has not read.

**Measured before it was built,** on production's state: four stories were due. Both India–EU stories, the
Vietnam trade deal story ("Trump to sign ..."), and the United Kingdom cyberattack story, whose cluster had
taken in 55 reports since it was written, the sanctions among them.

**What it does not do** is in DEV-19: reports that join a story's own first cluster are not seen, because that
cluster is not read again; a first-gate story that was already about the act is re-written too; and two
first-gate stories on one event stay two.

**A fault of form** was the other half. The writer's drafts had passed the checks 6 times in 20 since the
afternoon before. A crawl of 91 characters against 90 held "the story" until its cluster grew, and a small
cluster does not grow. Now a faulty quote or cover line is dropped on the retry, and a draft refused for a
length or a count alone is tried again at the next three runs. Facts are as strict as they were. It is a
deviation from §14.13, which the owner approved with the plan.

**A restart in the middle.** The session's worker restarted while the 35 rule breaks were running, at case
29. The run died with one file still broken: a draft with a fault of fact would have counted as a fault of
form. Nothing of it was committed, and the snapshot on the side branch held the right file, so it was restored
and checked against the hash taken before the run. The session also came back in plan mode, so the plan went to
the owner a second time, unchanged. The runner now keeps the original beside the file it breaks and restores it
when it starts.

## Step 0 finished: gate v4 on the fresh set

Staging answered the 96 fresh clusters under both gates on Nemotron 3.5 Super VL. 28 of the 96 pass by their
labels, which two labelers fixed blind before gate v4 existed.

| | passes | precision | recall |
|---|---|---|---|
| gate v3 | 16 of 96 | 0.81 | 0.46 |
| gate v4 | 16 of 96 | 0.88 | 0.50 |

Two verdicts differ. v4 rejects "India-US Interim Trade Deal Opens New Growth Avenues", which v3 wrongly passed,
and passes "Cyberattacks hit more states, disrupting key services", which v3 missed: the row v4's passage about
several states' systems was written for. On the random half of the set the two gates agree on every row. Both
miss the same kind of row: a figure backed by data (measles cases, wholesale inflation, healthy life
expectancy) that the labelers passed as a measured trend and the gate calls a routine statistic. v4's score on
the 200 is still being answered (70 of 200). Nothing gates by v4.

## The re-write in staging and in production

The push went out at 01:33 UTC, a minute after a production run had started on the old code, so staging ran it
first. Staging's story job found one story due ("India and US conclude bilateral trade agreement negotiations",
151 reports), asked the writer, and the checks refused both drafts: the script used "will", which §17.3 forbids.
The story stayed as it was and the try was counted.

Production took the code at 02:45 UTC. Five stories were due and it tried two:

- **"India and EU scheduled to sign free trade agreement Wednesday"** became **"India and EU sign landmark free
  trade agreement covering 99.5% of trade"**. Three Tier 3 outlets report the signing, so it reads Unconfirmed.
  It is dated from the first of those reports (16 Dec, 18:15 UTC) and not from the lead-up. Its role moved from
  INCITING_INCIDENT to ESCALATION through a tag event, and version 8 is kept in `story_revision`. The published
  ticker carries the new headline.
- "Maryland declares emergency over cyberattacks on unemployment systems" was refused: the draft had a number
  that is in none of its sources. It stays as it was.

The same run wrote one new story and left 31 passed clusters waiting. The story job takes five clusters a run.

GitHub's own schedule, which rarely fires for this repository, started a second run at 03:21 UTC, seven minutes
after the first had ended. That run carries the chain from there. It tried two re-writes and both were refused:
the Maryland story again (a number and a name that are not in its sources), and the second India–EU story for
a crawl of 95 characters against 90. The Maryland story was first in line both times because its reports are
the newest, which is the order the review faulted; from the next push the due stories take turns. 42 passed
clusters were waiting after it. In six runs under gate v3 the story job took up 25 clusters: 9 were attached, 9
held as single sources, 4 held after the writer's drafts were refused, and 3 became stories. Eighteen of the 25
never reached the writer, and they still used up the five a run.

**The writer is the narrow place.** From 16 Dec, 08:00 UTC, to 02:30 on the 17th, 15 drafts passed the checks
in the two environments and 16 were refused twice. The faults named: a number or a name that is not in the
sources (6), the word "will" (4), a length or a count (3), "historic" (2), a quote (2), and two others. The
checks are the specification's and were not loosened.

## Step 2: the lead-up guard

After a "not yet" a story is built from what joined after it. That was one time per cluster, and a merge broke
it both ways: an absorbed cluster lost its verdicts and so its lead-up, and in a surviving one the act's early
reports counted as lead-up reports. Now the gate records every article a "not yet" cluster holds
(`lead_up_report`, migration V12), and a story is built from the articles without a record. The record goes
with the article through any merge.

On a copy of production's state all 4,964 clusters read the same under the old rule and the new one, which is
what should happen where nothing has merged. On staging's, 3,043 of 3,045 do; the other two took in articles by
a merge that the gate had not read when it said "not yet".

## The review

One reviewer, in one workflow, as the owner's answer named (47 tool calls, about 0.45M tokens). It built the
pushed commit and the guard, ran both on copies of production's and staging's state behind a fake network, and
wrote 13 tests. Its verdict on the re-write as pushed was "no revert". Eight findings:

1. A hole in the guard, closed before any push. A re-write took recorded lead-up reports as "the reports of the
   act" when a merge had left its cluster with no other article the story had not read.
2. A refused re-write of a story that keeps growing was asked at every run, and two such kept the others out.
   Now: three tries, then one more each time the reports double, and the due stories take turns.
3. A re-write no model answered stopped every new story, run after run. Now it ends the re-writes for that run
   only.
4. A cluster the gate first read when it already held the act carries no record, so the Vietnam story will be
   dated 16 hours early. A limit; the fix offered would have dropped true first reports elsewhere.
5. The form mark and the retry's drop followed the drafts read, not the requests. Fixed.
6. A fault in a shipped step is fixed forward: an older engine refuses a newer file, and a step down makes
   every re-written story due again. Now a standing rule.
7. A re-write kept what it replaced without its players and groups. Fixed; the first India–EU re-write was
   made before the fix.
8. A "not yet" on a merged cluster records even reports the gate had passed. A limit, held by a test.

Two of my own checks were asleep and are recorded in DEV-20: a rule of the guard that had no test, and a test
that could not tell the fair order from the new bound on tries.

## The guard in staging and production

The guard's push went out at 04:14 UTC and not at the slot planned for it, after a production run had started:
the session's stop hook asks for unpushed commits to be pushed. Staging's test-and-build step passed before
production took the code at 04:42, and both full runs were clean. Migration V12 applied to both state files.
Production recorded 79 articles of 20 "not yet" clusters in that run, each with its record. Its due re-writes
were tried in the new order, the two never tried first, and both were refused: "will" in the Vietnam story's
summary, and a crawl of 104 characters with "certain" in the United Kingdom story's.

The same run wrote a second story saying the India–EU deal was signed, "India and EU sign free trade agreement
covering 99.5% of exports", from a two-article fragment. The attach judge did not join it to the re-written
story. One event is now two stories on the ticker, with a third still saying "ahead of Brussels signing".

## Gate v4 on the 200

| | gate v3 | gate v4 |
|---|---|---|
| 96 fresh clusters, labelled before v4 existed | 16 pass, precision 0.81, recall 0.46 | 16 pass, precision 0.88, recall 0.50 |
| the owner's 200 | 15 pass, precision 0.80, recall 0.55 | 20 pass, precision 0.80, recall 0.73 |

On the 200 five verdicts differ: rows 049, 071, 095 and 196, which v4's passages were written for and which are
right now, and row 120, a new wrong pass. On the 200 v4 meets both targets, but it was written with those rows
in view, so the fresh set is the fair test.

## Four more answers (U-14)

The worker restarted at about 05:00 UTC and the session came back in plan mode, with nothing in flight. The
owner was asked four questions and chose: production moves to gate v4, after merging has run once there and
staging has gated by v4 for a run; a next story prompt version that names what the checks refuse, on staging
first; only clusters that reach the writer count toward the story job's five a run; and two blind labelers for
the second merge prompt's new field.

## Production merges

`production.json` now sets `cluster_merge`, six batches of ten pairs a run. On a copy of production's state the
search takes 19 seconds over 4,114 open clusters and finds 2,438 pairs at 0.60 or more. A run asks about 60:
pairs with a cluster the gate has not read first, then the closest. So the first days go to headline twins,
and the 37 pairs among the India–EU fragments (ranks 194 to 1,576) will mostly not be asked before their
stories leave the ticker. By staging's numbers, new news brings about as many pairs a run as a run asks about,
so the queue is not expected to empty. Which pairs go first, and how many a run, are questions for the owner once a day of merges is read.

## The story job's five a run

The owner's third answer. The job took five passed clusters a run whatever became of them, and 26 of the first
34 never reached the writer. Now the five are the clusters given to the writer: one that is attached to a story,
or held as a single source, uses none of them, and the job asks nothing about a sixth. On a copy of production's
state behind a fake network one run settles 34 of the 43 waiting clusters. 28 of them are single small outlets,
which §9.4 holds: that is what fragments look like at the story stage. A real run is slower than the fake one,
because the writer takes two to four minutes a cluster and the job has twelve.

## Staging gates by gate v4

The first half of the owner's first answer. `staging.json` names `"u12"`; production follows after staging's
run is read and merging has run once in production. Staging's gate cannot show the second reading of what v3
had passed: it has 1,955 clusters it has never read ahead of them, because a staging run takes in three hours
of news and the gate reads 120 clusters. What staging shows is gate v4's verdicts on live news and the stories
written from its passes. The tests were made independent of which gate a profile deploys.

## Story prompt v3

The owner's second answer. Under the story prompt in use, production's writer passed its checks with 5 drafts
in 27. The prompt gave the lengths, but of the forbidden words only six examples, and the writer learned the
rest from its one retry. `prompt.story.v3` is v2 with one passage before OUTPUT that says what the checks
refuse, written from the checks themselves: both word lists in full with what to write instead of "will", that
every number and every name has to stand in SOURCES, the lengths, the lists and the quote. Staging writes with
it; production moves only on the owner's word. What is measured is the share of drafts that pass every check.

## The second merge prompt's pairs, labelled blind

The owner's fourth answer. Two labelers each read the 329 pairs of both merge sets and said, for each, whether
the two clusters are one event and which side, if either, only reports the thing as still to come. They worked
from the headlines and the owner's three statements, apart from each other, and used 0.34M tokens.

They agreed on "one event" for 328 of the 329 and on the lead-up side for all of them. Three pairs have a
lead-up side, one of them the owner's own example. Seven rows were not taken as labelled: one where the two
disagree, two where both differ from the first set's label, one that is a round-up to one labeler and a lead-up
to the other, and three round-ups that keep the label "different" by the judge's rule.

One of those rows is my doing. The brief carried a sentence close to the prompt's own wording, "a later
development that is not the outcome the other cluster was waiting for", and both labelers' reasons for one pair
repeat it. That pair is left out, and a brief now carries the owner's words and no sentence of a prompt's.

## The first runs after the morning's pushes

**Production merged for the first time** at 06:10 UTC: 26 merges from 60 pairs asked, 31 kept apart. Read by
their headlines all 26 are one event, and nine of them join fragments of the India–EU deal. I had written that
those fragments would mostly not be asked in time; they were asked first, because pairs with a cluster the gate
has not read go ahead of the rest.

**A second story was re-written**, on its third try: the Maryland emergency story became "AI cyberattacks
disrupt state services across more than two dozen states".

**The story job's new count did less than its dry run showed.** A fake network answers at once, so the dry run
settled 34 of 43 waiting clusters. In production the two re-writes and one cluster used the twelve minutes, and
51 clusters still wait. The count rule is right as far as it goes; what holds the cheap clusters back is that
the job reaches them only after the slow ones ahead of them.

**Staging gated by v4**: 6 of 120 live clusters passed and 21 were marked "not yet". **Staging wrote with story
prompt v3**: six drafts, one passed, and "will" is in three of the five refusals although the new passage
forbids it by name. Six drafts are too few to judge by.

**Production gates by v4** from its next run. All 77 clusters that gate v3 passed and nobody wrote up stand
within the first 110 the gate reads, so v4 reads them again in a run or two.

## The story job settles what needs no model

The count of the morning was right but not enough. In production's 06:31 job two re-writes and one cluster used
the twelve minutes, and 51 clusters still waited: the job met the cheap ones only in their turn, behind requests
that take minutes each. The dry run before that push had settled 34 of 43, because its fake network answered at
once. That is now a rule in `CLAUDE.md`: a dry run's fake network takes the time the real one takes.

The fix (`a9edf0b`, 07:09 UTC) puts two passes that ask nothing on either side of the slow work.
- **Before it**, every waiting cluster that is the same event as a story at the clusterer's own similarity
  (0.82) joins that story. The re-writes are counted after these joins, so reports of the act that join a
  story have it re-written in the same run.
- **After it**, whatever the time limit says, each cluster that still waits is looked at once more. It joins a
  story at similarity, or, with no story near it and a single Tier 3 source, it is held.
- A cluster the fast model has to be asked about is neither joined nor held. It waits for its turn.

The first draft held the single sources before the slow work as well. That would have changed a decision: a
lone report held before its event's story exists never joins that story, because a held cluster is taken up
again only when it grows. So the holds moved to the end, and a test holds the difference.

On a copy of production's state after its 06:43 run, with a writer that takes five minutes an answer and a judge
that takes eleven seconds, the old job leaves 47 of 50 clusters waiting after one run and 34 after two. The new
one leaves 22 and 13. The two passes take about two seconds. Two clusters end differently: five reports that
Vietnam agreed to drop its tariffs stood at 0.85 to the Vietnam story and join it before its re-write, where
the old order re-wrote first, left the cluster at 0.77 and had to ask the judge; and a drought cluster of two
Tier 3 outlets is reached a run sooner.

## Staging's second run on gate v4 and story prompt v3

06:49 to 07:24 UTC. Gate v4 read 100 clusters, passed 8 and marked 12 "not yet". Six of the passes are acts
(the India–EU deal as signed, twice; the EU's 22nd sanctions package; an FDA approval; a measured fall in
Australia's net migration; a regulator's 4 to 1 vote for seven gas plants). Two read weak from their headlines.

All 49 merges of the run read as one event at the time. That reading was wrong for one of them, as the
correction below says. One joined "Louisiana Public Service Commission to vote today" to
"Louisiana PSC approves": a lead-up and its outcome, under a prompt whose own rule keeps them apart and which
records nothing about which articles are the lead-up's.

Story prompt v3 gave three drafts and one passed. With its first run that is **2 of 9**, against v2's 5 of 27:
first drafts 1 of 5, retries 1 of 4. "will" is in 5 of the 7 refusals. In this run the retry's only fault was
"will" in the broadcast script, after the first refusal had named that word.

## A refused word comes back with its sentence

`7304fb0`, 07:36 UTC. Naming the words in the prompt had not moved the writer, and a retry that was told only
the word kept it. The refusal's text now gives the sentence back and says what to write: what was announced,
scheduled or planned, and by whom, for a forecast word; "some" for "certain" of a kind of thing; the fact
without the judgment for a judgment word. The check refuses what it refused before, and no prompt version
changes: a refusal's text is not part of a prompt. Both profiles have it.

A refusal's record is now kept to 900 characters. At 300, one such fault filled a hold's reason and hid the
others from whoever reads the queue. From here on, first drafts and retries are counted apart: only retries can
gain from this.

## The second merge prompt on staging (DEV-22)

`0de2f95`, 07:53 UTC, after its golden pairs in a commit of their own (`37259f6`).

- **The prompt.** A report that one particular thing is coming and the report of how it came out are one event,
  an outcome that went the other way included. The judge also names the cluster that is the lead-up: every
  headline shown for it reports the thing as still to come, and at least one headline of the other reports
  how it came out.
- **What the side does.** That cluster's articles are recorded one by one, as the gate's "not yet" records
  them, and a story is built from the others.
- **Two guards.** A wrong side would mark the reports of the act and build the story from the lead-up's. So a
  side is taken only from the cluster seen first, and never where the gate's latest verdict on that cluster is
  a pass by gate v3 or v4. A pair refused there is kept apart, which is what the first prompt did with all of
  them.
- **The side is the one the judge read**: the cluster's articles as the question was sent, whatever an earlier
  answer of the same batch merged in between.
- **Asked once more.** Each pair the first prompt called different is asked again under the second, and never
  the other way. On staging one request of each run goes to the pairs that have waited longest.

Production's profile names neither key. Given the same answers on a copy of production's state for two runs
(57 merges, 57 "different"), the engine before the change and the engine after it left the same file, compared
by one digest over nine tables. On a copy of staging's state, 181 of the first prompt's 184 "different" pairs
are asked again; they are close pairs, so they fill most of staging's first two runs.

**On the order.** `CLAUDE.md` had said this would reach staging "after a day of production's merges is read".
That was this session's own note. The owner's choice read "Then staging runs the second merge prompt;
production follows when its scores hold", and nothing in a day's reading was needed for staging. So it went
out the same day. Production's move still waits for staging's scores, for every merge with a named side to be
read, and for the owner's word.

**What it cannot do.** A judge that calls a lead-up and its outcome one event and names no side merges them
with nothing recorded. Only two golden pairs carry a labelled side, so the side is read by hand, not scored.

## Production's first run on gate v4

07:39 to 08:09 UTC, on the engine with the story job's two passes and the new refusal text.

- **The gate.** Of 73 clusters read for the first time, none passed. Of 37 of gate v3's passes read again, v4
  kept 25 and dropped 12: commentary on a deal already signed, an opinion piece, a company's own announcement,
  state orders of narrow reach. The golden sets had said v4 passes about a third more than v3. Here it was the
  stricter gate. One run is too few to say.
- **The story job** found 13 clusters waiting and left none: 7 joined a story and 6 were held as single
  sources, in eight minutes. The fix works. But **no story was written**: nothing that waited had sources
  enough for the writer.
- **Both re-writes were refused twice**, each time with "will" in a sentence the first refusal had given back.
  Both sentences report what someone said is to come. The specification's list forbids the word about future
  events in every text the engine produces, so the check is right by the letter, and the writer does not keep
  to it. The new refusal text did not move these two.
- **Merging:** 29 merges, all one event by their headlines.

**Where acts wait now.** 15 of the 25 passes are held as a single Tier 3 source. Across production, 111 passed
clusters are held that way, and for 79 of them the merge job has already found a nearby cluster and holds the
question for the judge, far down a queue of 2,471 of which a run asks 60. A "same" there gives a held act its
second source. Asking those pairs first is put to the owner: which pairs the judge is asked first is the
owner's to settle.

## Staging's first run under the second merge prompt, and a correction

08:00 to 08:57 UTC. The job ran as built: 231 pairs the first prompt had called different were queued again,
49 were answered (34 different, 14 merged, 1 kept apart by a guard), and one merge recorded a lead-up article.

- **Twelve of the 14 merges are one event.** Nine were pairs the first prompt had kept apart, most of them a
  reaction or a next step that the owner's definition counts in.
- **One is wrong.** Three reports of Ghana's producer-price inflation joined the United States' producer-price
  cluster. The judge noted that the figures disagree and still called them one event.
- **The one side named** is doubtful: rules "to take effect from year-end" as the lead-up to a piece saying the
  rules are "already driving change". The guards allowed it; nothing rests on the record yet.
- **The guard kept one pair apart**: a forecast named as the lead-up, seen three days after the other cluster.
- **The model thinks longer** under this prompt. Eight of 21 requests used their whole budget and returned
  nothing. Staging now asks six pairs a request.
- **Golden:** 80 of 149 pairs answered, no wrong "same", six wrong "different". The one labelled side among
  them is named right.

**The correction.** That wrong merge sent me back to the earlier ones. The first prompt had made the same
error twice today, once on staging and once in production (06:10 UTC: two Ghanaian reports joined a US
producer-price cluster), and I had read both as one event, because I read each merge by one headline from
either side and a statistic's headline does not name its country. The log now says so, and a merge is read by
its outlets as well as its headlines. Production stands at 1 wrong merge of 55 today. The wrong cluster has no
pass and no story. No tool takes a merge apart yet; that is owed.

Story prompt v3's fourth run gave two drafts, both refused for numbers that are not in the sources: 4 of 16
drafts have passed.

## Staging runs out of requests, and the second run under the new merge prompt

At 09:15 UTC staging reached its ceiling of 300 model requests, for the second day running. Production has
never used more than 341 of its 700 in a day. The ceilings are now 600 and 400, still 1,000 together, and a
test holds that sum.

At six pairs a request the merge job answered 42 pairs in ten minutes. Two of nine requests still ran out of
room. Smaller batches waste less, but the model's thinking goes by the pair, so they are not faster.

Of the run's 14 merges, 12 are one event and 2 are doubtful. The judge named a side once, and rightly:
"LA regulators to weigh Entergy plans for Meta data center" as the lead-up to "Louisiana approves Entergy's
$15B plans for Meta data center". The two "to weigh" articles are recorded, so a story of that cluster rests
on the reports of the approval. That is what the prompt was written for.

The guard kept two more pairs apart. In each the side named was seen after the other cluster and was not a
lead-up in fact. The guard was right to refuse each side, and each time one event stayed in two clusters.

## The owner's answer: ask those first (U-15)

Asked whether the merge judge should be asked first about pairs that could give a held act its second source,
the owner chose "Ask those first". A held act is a cluster with no story, an open hold as a single source and
a latest verdict that is a pass by a gate that requires the act. Where the switch is on, the merge job asks
about its pairs before any other.

On a copy of production's state there are 29 held acts with 13 waiting pairs, and about eight of those read
as the same event: the US–Colombia deal, Australia's deal with the EU, the EU–Indonesia pact, Ghana's bill.
Staging has the switch first. With the switch off the job leaves the same file as before, by digest.

## Production's second run on gate v4: the writer is the narrow place

09:05 to 09:45 UTC. Gate v4 passed 2 of 70 new clusters and kept 22 of 30 earlier passes. Over two runs that is
2 of 143 new clusters: on live news v4 is the stricter gate, not the looser one its golden scores suggested.

Four clusters reached the writer and all eight drafts were refused: "will" and "historic" in sentences that
report what a minister said, numbers from memory, a summary four words too long, "crisis" without a
declaration. Under the story prompt production uses, 6 of 45 drafts have passed since 16 December (counted
from the state file; an earlier "5 of 39" was added up from notes) and none of the twelve since 07:36. The
writer is now what stands between a pass and a story.

The merge job made 33 merges: 31 one event, 2 doubtful (aid for Tonga joined to aid for Fiji; a coming rate
decision joined to an inflation figure).

## The owner's answer: allow it when attributed (U-16)

Asked which remedy to take for a writer that loses stories to "will" in sentences that report what someone
said, the owner chose "Allow it when attributed". The three words "will", "won't" and "going to" are now a
fault only in a sentence that names no speaker (DEV-23). Every other forecast word and every judgment word is
refused outside quotes as before.

**A wrong number went to the owner with that question.** Its table said two of the day's refused drafts would
have been stories. Checked afterwards against the full refusals, one would have. The other also had a quote
that was not in its source, and its retry fell to "historic". The record and the report say so. The rule that
comes of it: a number given to the owner to decide by is computed from the data first.

## The owner's answer: move to story v3 (U-17)

Asked whether production's writer should move to story prompt v3, with 4 of 16 drafts passing on staging
against 6 of 45 under v2 in production, the owner chose "Move to story v3". Production's profile names it.
Stories written under v2 stand. From here the two prompts are counted from the state file, by prompt.

## The number check could not read "838MW"

Reading staging's third run under the second merge prompt, I saw the writer refused for the same numbers that
production had refused an hour earlier under the other story prompt: "240 million, 838, 4,000, 39, 13,625,
4,223", for the reports of Nigeria's grid collapse. Two prompts and two environments failing on the same six
numbers pointed at the check, not at the writer.

- **The fault.** `Voice.NUMBER` ended with a rule that no letter may follow a number. So "838MW", "$920m",
  "£2bn" and "240m people" were not read at all, in the sources or in a draft. A draft that wrote "838
  megawatts" was refused because the sources' "838MW" did not exist for the check.
- **The proof.** I fetched six of the cluster's source pages. All six numbers are there, as "838MW", "4,000MW",
  "39MW", "13,625MW", "4,223MW" and "240m people". The pages were deleted after reading. One stored headline
  shows the shape too: "…Drops to 0.5mw".
- **How common the shape is.** 315 of production's 14,190 stored headlines write a number with letters against
  it ("bn" 156 times, "M" 53, "m" 30, "B" 30).
- **The fix.** A number is read whatever follows it. Scale letters scale it, other letters are a unit. A name
  with a digit in it is still a name. The draft's own attached numbers are checked now, which they were not.
  The rule (§9.8) is unchanged.
- **What it cost** is not known. Number faults stand in 12 of production's 39 refused drafts under story prompt
  v2 (3 for numbers alone) and in 7 of staging's 16 under v3 (4 alone). Only the grid story's are proven.
- **Limits written down:** a currency code against the front of a number ("Sh3bn"; 10 of the 14,190
  headlines), and a number written out in several words, which is read word by word.
- **Checks:** 392 tests, 9 rule breaks seen to fail, the suite on an export of the commit, and the story job
  on a copy of production's state under the old and the new engine: the same stories, the file intact.

What I take from it: when two prompts fail on the same thing, read the check before the prompt. And a check
that reads text is tried on text as outlets write it, not as a test fixture writes it.

## The second merge prompt after three runs

- **Golden.** `merge-v2` is complete: 149 of 149 pairs, precision 0.99 and recall 0.94 (targets 0.95 and 0.70).
  Its one wrong "same" is a round-up (p144). `merge-live-v2`: 48 of 176, no wrong "same", recall 0.87.
- **Live.** 41 merges in three runs: 37 one event, 2 wrong, 2 doubtful. The second wrong one joined a
  cyberattack on Virginia's systems to a 46-article Australian cluster.
- **Sides.** Four recorded (13 articles), two of them right. In the live golden set the judge named a side for
  two pairs that have none. It reads what is expected of a deal already signed as a lead-up to it.
- **So:** the "same event" half holds; the side does not yet. Production stays on the first prompt.

## Production's third run on gate v4: the last under story prompt v2

The run of 10:15 UTC started before U-16, story prompt v3 and the number check's fix were pushed.

- **Gate:** 5 of 89 new clusters passed, 14 of 31 earlier passes kept. Over three runs: 7 of 232 new (3.0%).
- **Merging:** 30 merges, 29 one event, 1 doubtful. A recount from the state file put the earlier total at
  87, not 88. In all: 117 merges, 113 one event, 1 wrong, 3 doubtful.
- **Stories:** one written (Australia's cyberattacks), one re-written (the US–Vietnam deal, now signed). Of 8
  drafts 2 passed. Story prompt v2 ends at 8 of 53 in production.
- **The queue:** 13 clusters were still waiting when the story job's twelve minutes ended. Two re-writes took
  eight of them. Gate v4 is reading v3's passes again, which fills the queue for about half a day; the newest
  go first. I watch `still_waiting` over the next runs before proposing more time for the writer.

## Held acts first: staging's run, then production (U-15)

- **Staging's run of 10:29 UTC** asked its 54 held-act pairs before any other: 10 merges, 23 "different".
  Eight merges are one event. Two joined one state's report to a round-up of several states, which is the
  question still open with the owner.
- **A held round-up draws its pairs to the front.** The order does not make the judge's answers, but it
  chooses which are asked, and a round-up has a pair with every story inside it.
- **One held report went the whole way:** merged, read again by the gate, passed, written (Nigeria's grid).
- **Production has the switch** since `de93075` (11:34 UTC). On its newest state: 37 held acts, 16 waiting
  pairs, all asked in the first run.
- **The second merge prompt's side:** of 15 sides named so far, 3 are right. It reads what is expected after
  a thing has happened as a lead-up to it. `merge-live-v2`: 114 of 176, precision 1.00, recall 0.91.
- **Staging is out of requests** until 00:00 UTC (391 of 400), for the second time today.
- **Its last run (11:31 UTC) spent the final nine requests on merging:** 9 merges, 5 of them one event. The
  other 4 joined Connecticut's, Colorado's and Kansas's reports to the round-up of attacks on several states.
  That cluster has absorbed 8 others and holds 71 articles from 68 outlets. Once a state's reports are inside
  it, its headlines name the state and the next report reads as the same event.
- **The second prompt live, five runs:** 60 merges, 50 one event, 2 wrong, 2 doubtful, 6 into the round-up.
  Of 18 sides named, 4 are right in substance.

## Production's first run on the day's fixes, and the queue behind the writer

The run of 11:48 UTC had story prompt v3, the attributed "will", the fixed number check and the held acts' pairs
first.

- **Held acts first works in production:** 18 such pairs asked, 23 merges, and 11 of them gave a held act more
  reports. 21 merges are one event; 2 are wrong (an East Texas "PUC" headline joined to Colorado's commission;
  a government's inflation target joined to a research firm's forecast).
- **Gate v4:** 9 of 88 new clusters passed (10.2%); over four runs 16 of 320 (5.0%).
- **No new story.** One re-write was made, one was refused twice, and one new cluster reached the writer and
  was refused twice. 17 clusters were left waiting. Under story prompt v3 a draft took 2.7 minutes, so two
  re-writes with a retry each used eleven of the job's twelve minutes.
- **Nine of the 17 were further reports of the India–US and India–EU deals.** The attach judge settles such a
  cluster in seconds but was asked only when the loop reached it. Fixed forward (`8112dd6`): after the slow work
  up to twelve waiting clusters a run are put to the judge, closest first.
- **The judge's record:** of the 112 clusters that have joined a story in production, 109 are reports of its
  event, 3 are the same affair from another side, none is a different event.
- **What stays narrow:** the writer's time. Production wrote four new stories in the day's first twelve hours.

A mistake caught on the way: my first list of what was waiting counted clusters that had already joined a
story, and I told the owner "most" of the 17 were fragments. By the engine's own rule it is 9 of 17.

## The first run with the attach questions: the queue is now real news, and the writer wrote nothing

Production's run of 13:27 UTC, read at 14:20.

- **The new pass did what it was for:** 12 questions, 7 joins, 3 lone reports held after the judge called them
  new. Six joins are reports of their story's event and one is the same deal from another side. None joined a
  different event. A question took 36 seconds, not the twelve I had written, so the pass took seven minutes.
- **Merges:** 23, 22 one event, 1 doubtful. The Federal Reserve's rate rise, held as a single source, gained
  its second. The Bank of England's hold joined the cluster that had expected a rise.
- **The writer:** no new story for the third run. The India–US re-write failed its third try. The one new
  cluster it reached was the conviction of the Philippine vice-president (77 articles): refused twice for "15".
- **Traced:** the tally "15 votes for conviction" is in a source page, but the engine took 132 words of it. That
  page has no `article` element, and the extractor then takes one block of paragraphs. 55 of production's 227
  page texts are under 300 words.
- **What waits:** about 16 clusters, about 12 of them events with no story. Story prompt v3: 1 of 10 drafts
  in production.

## The page text: 132 words of an article

- **The fault.** The extractor took the first `article` element, or else the one block with the most paragraph
  text of its own. Pages lead with empty cards, keep cards beside the body, or split the body across blocks.
- **Measured** on 54 real source pages: six lose most of their article and two lose all of it.
- **The fix.** The first `article` element that holds an article; otherwise the best block with the blocks
  that look like it and stand within three levels of it.
- **Result on the sample:** 6 more, 44 the same, none less. The page that held the tally: 132 words become 864,
  with "15 votes for conviction" among them.
- **Checks:** 398 tests, 9 rule breaks, the story job on production's state before and after.

What I take from it: a refusal for a "number not in SOURCES" has three possible causes, and I had only
looked for two. The check may not read the number (this morning), the writer may have made it up, or the
sources may be less than the article.

## The main model stops answering, and an answer that cannot be finished

Production's run of 15:14 UTC.

- **The model.** Nemotron Ultra gave no answer within a minute, twice. The model behind it wrote one re-write
  and thought through 16,000 tokens twice on the other, eight minutes for nothing. No new cluster was reached:
  the third run without a new story (11:48, 13:27, 15:14). I had called 13:27 the third; it was the second.
- **The guard** (`37ba3ba`). A cut-off answer with nothing in it is not asked for again where no more room can
  be given, and a cluster whose draft could not be finished waits for the next runs instead of being held.
- **Merges:** 33, all one event. Three central banks' decisions of the day are in the queue.
- **Gate v4:** 13 of 97 new clusters (13.4%); 36 of 500 over six runs.
- **The pattern of three runs:** the re-writes go first and took the whole twelve minutes each time, on
  stories whose headlines already report the act.

## The day's fixes in one run: a new story with its megawatts, and a retry that thinks less

Production's run of 16:43 to 17:27 UTC (engine `3fceb64`), then `b754656` at 17:51 UTC.

- **A new story,** the first since 10:38 UTC: "Nigeria nationwide blackout after national grid collapses",
  on its first draft, confirmed (21 sources, 9 independent). It holds "838MW", "13,625MW", "4,223MW" and
  "over 240m people", the figures its earlier drafts were refused for before `71d61d7`.
- **Page text:** nine pages, 308 to 864 words, none empty. smh.com.au gave 864 words where it had given 132.
- **The models.** The main model timed out twice more. The stand-in wrote the story in 7,740 tokens and ran
  out of room at 16,000 on the two largest clusters: the Philippine conviction (89 articles; asked once, by
  the guard) and the European Central Bank's rate rise (23 articles; a first draft of 8,299 tokens refused
  for a quote, then a retry cut off). Both wait as faults of form. No re-write was due, so the writer reached
  three new clusters; the job took 17 minutes.
- **Joins and holds:** 10 questions after the slow work, 4 joins (all to the right story), 5 lone reports
  held, 19 clusters waiting.
- **Merges:** 25: 21 one event, 2 wrong (a Southern Maryland outlet's report of an unemployment system taken
  offline, with Mississippi's; a Cambridge surgery's data breach, with Victoria's health breaches), 2
  doubtful. In all 221: 210 one event, 5 wrong, 6 doubtful. Four of the five wrong ones are one kind of event
  in two places under headlines that do not name the place.
- **Gate v4:** 7 of 89 new clusters, 2 "not yet", one batch refused for a miscopied id. Over seven runs: 43
  of 589 (7.3%).
- **The retry that thinks less** (`b754656`, DEV-16). Where an answer is cut off with nothing in it and no
  more room can be given, the one retry asks for low reasoning effort. Story prompt v3 asks for medium; every
  other prompt already runs at low and is not asked again. No prompt's text, version or budget changes, and
  the checks on a draft are as they were.
  - Dry runs on a copy of production's state after this run. Cut off at medium and finishing at low: three
    stories in the first run, two in the second. Cut off either way: nothing written, nothing held for good.
  - 400 tests, 7 rule breaks, the suite on an export of the commit. Not yet seen live: the run of about
    18:22 UTC is the first.
  - What it does not reach: a retry after a refused first draft is still sent at medium effort, and can be
    cut off as the Central Bank story's was.

- **Read after the push.**
  - OpenRouter's public listing (18:00 UTC): Nemotron Ultra's endpoint has status −2 and 95.6% uptime over
    the day; the fast model's has 0 and 100%. Ultra lists reasoning effort among its settings; the fast model
    lists reasoning without effort, so the retry may not shorten its thinking. The 18:22 run shows which.
  - On the story prompts Ultra has given 138 answers, none cut off (3,700 to 5,300 tokens on average); the
    stand-in 17, with 7 cut off (11,200 and 13,100). 16,000 tokens take the stand-in four minutes.
  - Thirteen free models are listed; `z-ai/glm-5.3:free` is the one to try on staging after 00:00 UTC.
  - None of production's five wrong merges has reached a story. One (East Texas into a Colorado cluster)
    made two independent outlets of a held single source; the gate then turned the merged cluster down.

## Four stories in one run, and what the retry showed

Production's run of 18:22 to 19:09 UTC (engine `b754656`).

- **Four new stories:** the Philippine vice-president's conviction (confirmed; 56 reports counted, 40 lead-up
  reports left out), the European Central Bank's rate rise, the cyberattack on Orlen and the EU's delisting
  of Georgia's Kulevi refinery (all three Unconfirmed by §9.4's tiers). Nine new stories today; 78 in all.
- **The models.** The main model timed out twice more. The fast model was asked five times: four passes, one
  cut off. The two stories stuck since 16:43 were written at the first asking (8,035 and 10,093 tokens).
- **The retry, seen once.** The cut-off draft (the smallest cluster of the four) was asked for again at low
  effort and came back in 14,108 tokens, and passed. A second asking helped; nothing shows less thinking.
- **By model, under story prompt v3 in production:** the main model 1 of 10 drafts; the fast model 12
  askings, 5 cut off, 6 of the 7 finished drafts passed. Not measured alike (the day's fixes fell between).
  To try on staging: the fast model as the writer on purpose.
- **Join questions:** 3 asked, not 12: the third was cut off at 4,000 and at 8,000 tokens, and one unusable
  answer ends the pass. Of the judge's 86 questions on this model 10 first answers were cut off and the
  retry answered 8. Owed: go on after one unusable answer, end after two running.
- **Merges:** 29: 26 one event, none wrong, 3 doubtful. In all 250: 236 one event, 5 wrong, 9 doubtful.
- **Gate v4:** 8 of 80 new clusters (10.0%), 10 "not yet". Over eight runs: 51 of 669 (7.6%) by the runs'
  sums; 48 of 660 (7.3%) by the verdicts that still stand, which is how `gate_verdicts.py` counts a day
  (a cluster merged into another drops out). The day's report uses the second.
- **Page text:** ten of twelve pages gave text, 87 to 864 words.
- **Form, not fact:** key figures that are names (31 of 78 stories have a key figure with no digit), a quote
  that carries its own quotation marks, a crawl with and without a colon after its role.

## The owner's answer: give it 25 minutes (U-18)

The owner answered at about 19:26 UTC: "Give it 25 minutes".

- **The change** (`8c28007`, 19:43 UTC): the story job's time is `pipeline.story_minutes`, 25 in `owner.json`
  for both profiles; a whole number from 1 to 45, checked when the configuration is read; unset, twelve.
- **The time is for starting work.** A draft in flight is finished, the questions after the slow work keep
  their count, and a run still gives the writer at most five clusters and two re-writes.
- **The record:** the job's counts hold `minutes`, what the run gave it.
- **Dry runs** on a copy of production's state after the 18:22 run, two runs each. At 2.7 minutes a draft:
  nine stories under either limit (the five a run are reached). At four minutes a draft: four stories with
  twelve minutes, nine with 25. The file is intact after each.
- **What it shows:** the five clusters a run are now the limit. Raising them is the owner's (U-14).
- 403 tests, 9 rule breaks, the suite on an export. First live run: about 20:05 UTC.

## The owner's answer: raise the cap (U-19)

The owner answered at about 21:00 UTC: "Raise the cap". The question had put one number, eight.

- **The change** (`779bef9`, 21:08 UTC): `pipeline.stories_per_run` is 8 in `owner.json`, read strictly (a whole
  number from 1 to 20; unset, five). Joins and single-source holds still use none; two re-writes a run still.
- **Dry runs** on a copy of production's state after the 20:05 run (16 waiting, one re-write due), two runs
  each with 25 minutes. At 2.7 minutes a draft: 9 new stories with five a run, 15 with eight and nothing left
  waiting. At four minutes a draft: 9 and 11, and the clock ends the run. The job takes up to about 29 minutes.
- 404 tests, 7 rule breaks, the suite on an export. First live run: about 21:48 UTC.

## The first run with 25 minutes, and the gate's first day

Production's run of 20:04 to 20:53 UTC (engine `8c28007`).

- **The time.** The record says 25 minutes. The writer had its five clusters in about 17 and stopped there.
- **The main model answers again** (silent 15:40 to 18:55 UTC). Ten drafts, two passed: India's Supreme Court on
  human rights commissions, and Windscribe leaving Canada. Three clusters held (Putin's order, US population
  growth, the Russian strikes), two of them for form alone.
- **The two writers after the day's fixes:** the main model 10 askings, 2 passed, none cut off, 17 minutes; the
  fast model 12 askings, 6 passed, 5 cut off, 41 minutes with six minutes of the other's timeouts in them.
- **A story that does not say where:** the Supreme Court story never says India. Its sources do not.
- **Merges:** 14: 11 one event, 3 wrong (a Minnesota measles warning with Philadelphia's; share filings of
  different companies, twice). In all 264: 247 one event, 8 wrong, 9 doubtful.
- **Gate v4 in this run:** 9 of 99 (9.1%), 12 "not yet".
- **The gate's first day** (16 Dec 21:09 to 17 Dec 21:09 UTC) is in `2026-12-17-gate-first-day.md`: v3 passed 23
  of 632 news verdicts (3.6%), v4 57 of 757 (7.5%). Of the 80 passes 15 became stories, 16 joined one, 36 are
  held as single sources, 7 held with a refused draft, 6 waiting. By my reading 61 of 74 clusters are right, 10
  doubtful and 3 wrong.

## The owner's answer: a round-up is the same event (U-20)

The owner answered at about 21:19 UTC, against the recommendation: "Same event".

- Both shipped merge prompts say the opposite, so the ruling takes a third merge prompt (`prompt.merge.v3`):
  staging first, production on the owner's word.
- The golden sets: only the 51 pairs labelled "different" can change (40 of 149, 11 of 176). Two are plainly a
  round-up with a story in it (p144, L207) and five may be (p123, p135, L151, L167, L220). They change on the
  owner's word; the two were put to the owner. Labels are fixed before the prompt runs.
- Merges are read by the ruling from now on: staging's 60 live merges under the second prompt are 56 right.
- To watch: a round-up that survives grows with each story it takes in; a digest of unrelated stories must not
  chain them. `largest_merged` is the count to read.
- The third prompt is also to show the judge each side's outlets and article addresses.
- The owner, shown the two plain pairs: "Relabel the two". `merge-v3` and `merge-live-v3` (`fff0bf8`) are the second
  prompt's sets with p144 and L207 relabelled "one event", fixed before the third prompt is written. 405 tests.

## The writer's faults by kind (counted at 11:40 UTC from `model_call.note`)

| | refused drafts | a length | "will" | another refused word | a number | a name |
|---|---|---|---|---|---|---|
| story prompt v2, production | 45 of 53 | 23 (the crawl in 13) | 17 | 9 | 14 | 9 |
| story prompt v3, staging | 19 of 25 | 5 | 8 | 4 | 8 | 1 |

- Each cell counts drafts, and a draft can hold several faults. The third prompt cut the lengths and the
  names; "will" and numbers remain.
- Both counts were made before the number check was fixed, and mostly before U-16.
- Of the ten "will" sentences that came back with a refusal, five name a speaker (allowed since U-16). The
  other five state a deal's terms or a plan: "Vietnam will drop tariffs on nearly all American goods", "Four
  generating units will be located in Richland Parish".

## Numbers

- Engine tests: 329 at the start of the day, 339 with the re-write, 359 with the guard and the review's tests,
  362 with the story job's count, 366 with story prompt v3, 370 with the story job's two passes, 372 with the
  refusal that gives its sentence back, 383 with the second merge prompt.
- Rule breaks seen to fail after the morning: 10 for the story job's passes, 4 for the refusal, 23 for the
  second merge prompt, 6 for the held acts' pairs, 5 for the attributed "will", 1 for production's story
  prompt, 9 for the number check, 1 for production's held-first switch, 8 for the questions after the slow work, 9 for the page text, 4 for the answer that cannot be finished, 7 for the
  retry that thinks less, 9 for the story job's minutes, 7 for the eight clusters a run, 3 for the third merge
  prompt's sets. Since U-13: 195. Engine tests: 405.
- Rule breaks seen to fail for the re-write: 35. One had listed a test that could not reach its rule; the test
  was tightened.
- On a copy of production's state, migration V11 runs up and down, and four stories are due for a re-write.
- Rule breaks seen to fail for the guard: 18. For the review's fixes: 17. The 56 earlier ones were run again
  on the changed code. Seven no longer applied as written: five were written again for the new code and seen
  to fail, and two had already been replaced by the review's cases.
- Workflows this arc: seven runs, fourteen agents, about 3.3M tokens.
- Workflows since U-14: one run, two labelers, 0.34M tokens (0.45M approved). This arc in all: eight runs,
  sixteen agents, about 3.7M tokens.
