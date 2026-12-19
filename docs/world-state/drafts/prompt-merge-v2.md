# Draft: prompt.merge.v2 (shipped to staging on 2026-12-17)

> **Shipped.** `prompt.merge.v2` is in the engine since 2026-12-17 and staging deploys it (`DECISIONS.md` DEV-22).
> The text that runs is `ClusterMerge.PROMPT_V2`, pinned by its digest. What follows is the draft as it stood
> before that, kept because the log refers to it. Where the two differ, the engine and DEV-22 are right.

U-12, 2026-12-16: asked whether a report that something is coming should sit in the same cluster as the report
that it happened, the owner chose "One cluster". This file holds what was written and why it has not shipped,
so that it outlives the session that wrote it. Nothing here runs. `DECISIONS.md` DEV-17 has the record.

## Why it is held
The question was put with a guarantee: "Under gate v3 the story still counts only the reports of the act
itself, so lead-up reports never corroborate it." The review of the slice showed the code keeps that in one
order of events only: the lead-up cluster survives the merge, it carries a "not yet" mark from gate v3, and
every report of the act joined after that mark. In every other order the lead-up's reports corroborate the act,
are the articles fetched for the story, and date it:
- the first gate read the lead-up cluster (it gives no mark, and its rejections are not read again);
- the two clusters merge before the gate has read either;
- the outcome's cluster was seen first, so it survives, and the absorbed cluster's marks go with its verdicts;
- the gate re-reads the lead-up after the outcome's cluster has formed, so nothing "joined after";
- the gate calls the merged cluster "not yet": then the act's first reports are left out of its story.

One time for a whole cluster (`StoryJob.actSince`) cannot say which articles report the act.

## The guard it needs first
1. **Record the lead-up's articles one by one** (a new table, so a new migration). Two sources:
   - when the gate marks a cluster "not yet", every article it holds then is a lead-up report;
   - when the judge calls a pair one event as a lead-up and its outcome, it names the lead-up side, and that
     side's articles are lead-up reports.
   The mark belongs to the article and goes wherever a merge takes it.
2. **Build the story from the others**: `StoryJob.members`, `Fetcher.choose`, `StoryJob.save` and
   `StoryAttach.attach` leave marked articles out, in place of the time `actSince` gives today.
3. **The judge's answer gains a field** naming the lead-up side ("a", "b" or null). The golden sets need that
   label for the few pairs that have one, from blind labelers.
4. On staging, pairs the first prompt called "different" are asked once more under the second.
5. One request of each run goes to the oldest waiting pairs, so that pairs of two clusters the gate has read,
   which stand lowest and are where the owner's shutdown-bill clusters stand, are asked before they age out.
6. Before production merges: the requests a run for the merge and for the gate, inside the ceiling of 700.

## The wording, after its reader
The first draft said "So are the lead-up to a thing and the thing itself". Its reader found that wider than the
owner's "a report that something is coming", and found that with the first version's sentence gone nothing said
a thing coming is not a different thing that happened. The text to ship:

```
They are the same event when their headlines report one happening: the same act, decision,
incident or announcement by the same actors. That event's own steps, the direct reactions to it
and the explanations of it are part of it. A bill's passage, its signing and an analysis of it are
one event. So are a report that one particular thing is coming and the report that this same thing
has happened: a deal that is nearing and that deal once it is agreed, a vote that is expected and
that vote once it is taken. Two reports that the same thing is still to come are one event.
They are different events when they share only a topic, a person, a place or a pattern: two
different deals, two different attacks, one person doing two things, or a later development that
is not the outcome the other cluster was waiting for. A deal between two countries is not the same
event as a deal one of them makes with another. A report that one thing is coming is not the same
event as a different thing that happened later: a proposal and another deal, a plan in one place
and a decision in another, a forecast and a different storm. Two happenings of one kind at
different times, such as two nights' attacks on one city, are different events. A roundup or
digest of several stories is not the same event as any one of them.
```

The rest of the task text is the first version's.

## One point that is the owner's
An outcome that went the other way: "Mexico, US push for an interim trade deal ahead of G20 summit" against
"Mexico leaves G20 without US trade deal". Both blind labelers call that pair one event. The owner's answer
spoke of "the report that it happened". The prompt has to say which it is before it ships, because a shipped
version never changes.

## The golden sets, when it ships
- `merge-v1.json`: p033 (a deal moving closer, against the deal reached) returns as one event, as its labelers
  had it. p141 leaves the set, as p007 did: its lead-up side is a headline about two things, and the round-up
  rule still calls that pair different.
- `merge-live-v1.json` is committed and not bundled: 176 pairs the first prompt had answered on staging,
  labelled blind afterwards. Its note says what it cannot show.
