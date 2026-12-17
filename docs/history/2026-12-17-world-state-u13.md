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

## Numbers

- Engine tests: 329 at the start of the day, 339 with the re-write.
- Rule breaks seen to fail for the re-write: 35. One had listed a test that could not reach its rule; the test
  was tightened.
- On a copy of production's state, migration V11 runs up and down, and four stories are due for a re-write.
