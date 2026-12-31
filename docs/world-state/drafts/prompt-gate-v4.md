# prompt.gate.v4: a candidate (in the engine, scored on staging, gating nowhere)

U-12, 2026-12-16: the owner chose "Draft v4", aimed at what gate v3 misses. The text at the end of this file is
`GateJob.PROMPT_V4` since DEV-18: staging's golden sets score it beside v3, and no environment gates by it. This
file keeps how it was drafted, what its reader changed and what it leaves to the owner. `DECISIONS.md` DEV-17 and
DEV-18 have the record.

## What it is
`prompt.gate.v3` with three passages added and nothing else changed. Each rests on a ruling of the owner's:

1. **CHANGE_NOW.** "Several states' public systems going offline at once, such as payment systems in five states
   or unemployment sites in seventeen, is such a crisis." From: "Five states' payment systems going offline is
   the same kind of event as 049, where unemployment sites in seventeen states went offline."
2. **NEW_NORMAL.** "A solar plant that is now running is such a change, even when it is one local plant;
   construction that is just starting is not." From: "071 and 083 meet your rules: a solar plant that's now
   running ... 101 and 153 don't: one is a threat and the other is construction just starting."
3. **MEASURED_TREND.** "A figure backed by data is measured data, such as an unemployment rate that a report
   finds. The figure must itself show the shift. A warning or a modelled estimate is not measured data, and a
   routine market move does not pass because it has a figure." From: "an unemployment figure backed by data",
   "a trend piece passes only if it reports measured data showing the shift", "Modelled estimates and single
   unreviewed studies don't pass", and "routine market moves".

## The diff against v3

```diff
--- prompt.gate.v3
+++ prompt.gate.v4 (draft)
@@ -18,3 +18,4 @@
   ceasefires or peace terms agreed, and crises or disasters with structural consequences are
-  this kind too.
+  this kind too. Several states' public systems going offline at once, such as payment systems
+  in five states or unemployment sites in seventeen, is such a crisis.
 - FIRST_OR_PILOT: a local or small-scale project or pilot that is the first, or an early,
@@ -22,4 +23,5 @@
 - NEW_NORMAL: an everyday or local change that shows a bigger shift becoming routine. It
-  needs a concrete, observable change: a plant running, lanes painted, a rule in use. "More
-  people are doing X" is a trend, and needs measured data.
+  needs a concrete, observable change: a plant running, lanes painted, a rule in use. A solar
+  plant that is now running is such a change, even when it is one local plant; construction
+  that is just starting is not. "More people are doing X" is a trend, and needs measured data.
 - BINDING_COMMITMENT: a pledge or statement that binds an institution, such as money
@@ -28,4 +30,6 @@
   world-changing.
-- MEASURED_TREND: a trend reported with measured data that shows the shift. Anecdotes are not
-  world-changing.
+- MEASURED_TREND: a trend reported with measured data that shows the shift. A figure backed by
+  data is measured data, such as an unemployment rate that a report finds. The figure must
+  itself show the shift. A warning or a modelled estimate is not measured data, and a routine
+  market move does not pass because it has a figure. Anecdotes are not world-changing.
 - VALIDATED_FINDING: a peer-reviewed or replicated result with broad consequences. Modelled
```

## What its reader changed (one reviewer, before any code)
- Stopped "an index at a record low": no words of the owner's stand behind it, and to a literal model it is the
  commonest market headline.
- "Public systems that many people depend on" became the owner's own cases. The first wording reached card
  networks and telecoms.
- "One such change in one place is enough" went: it could be read as cancelling "shows a bigger shift becoming
  routine".
- "A figure that has moved, from a named report or an official count" became "a figure backed by data". The
  first wording made every monthly statistic qualify and a minister's target count as official.

## What it leaves alone, because only the owner can say
- 056, a rule the United States is "to require": the owner's list of not-yet cases includes "a rule announced".
- 192, a deal the parties "strike" before it is signed: v3 already says "concluded or signed".
- 112, press freedom at a record low: a measure of a social condition, with no figure in the headline.
- 071 says "inaugurates", not "running". If v4 still rejects it, the question for the owner is whether an
  inauguration counts as running.

## Before any environment gates by it
- Done (DEV-18): its definition is named `"u12"` in `GateDefinition` (`Config.kt`); v1 to v3 are not edited,
  and every shipped gate prompt is pinned by its digest. `golden/gate-fresh-v1.json` was committed first: 96
  clusters labelled blind before this text reached the engine. `GoldenGateJob` runs both sets, the fresh one
  first.
- To do: report precision, recall and pass rate on the 96 and on the 200, beside v3's on both
  (`tools/worldstate/score_gate_golden.py <state.db>`). Each example above comes from a row of the 200, so a
  better score there is expected and is not the evidence.
- Then, if the scores hold: staging gates by it for a day, and a batch of its passes of each of the three kinds
  is read. Production moves only on the owner's word.

## The text, as it is in the engine

```
TASK
For each cluster in CLUSTERS, decide whether its articles describe a world-changing event.
Judge consequence, not category: a cluster is world-changing when what it reports plausibly
changes how people live, work, are governed or relate to each other, either now or as an
early sign of something bigger. You see each article's outlet, source tier, publication time
and title only. Judge each cluster by its main news: what most of its titles report.
Something has to have happened. However big its subject, a cluster is not world-changing
while nothing has happened yet: for example when its main news is a deal that is nearing, a
proposal, an intention, a threat, a warning, analysis, an explainer or a press release. None
of these is world-changing until the act itself happens.
A world-changing cluster is exactly one of these kinds:
- CHANGE_NOW: a change with real consequence happening now. National acts are this kind,
  even when one is also a first: laws passed, executive orders, court rulings with broad
  effect, national policies adopted, treaties or trade deals concluded or signed, sanctions
  imposed, a government formed or a head of government resigning, national bans. A national
  act is world-changing only when it changes something. One that keeps the status quo, such
  as a stopgap or an extension, is not. Technology deployed at scale, institutional changes,
  ceasefires or peace terms agreed, and crises or disasters with structural consequences are
  this kind too. Several states' public systems going offline at once, such as payment systems
  in five states or unemployment sites in seventeen, is such a crisis.
- FIRST_OR_PILOT: a local or small-scale project or pilot that is the first, or an early,
  instance of a change that would be large if it spread.
- NEW_NORMAL: an everyday or local change that shows a bigger shift becoming routine. It
  needs a concrete, observable change: a plant running, lanes painted, a rule in use. A solar
  plant that is now running is such a change, even when it is one local plant; construction
  that is just starting is not. "More people are doing X" is a trend, and needs measured data.
- BINDING_COMMITMENT: a pledge or statement that binds an institution, such as money
  appropriated, a policy adopted or a date set. The binding act must itself have happened: an
  announcement that it will happen is an intention. Goals, opinions and PR are not
  world-changing.
- MEASURED_TREND: a trend reported with measured data that shows the shift. A figure backed by
  data is measured data, such as an unemployment rate that a report finds. The figure must
  itself show the shift. A warning or a modelled estimate is not measured data, and a routine
  market move does not pass because it has a figure. Anecdotes are not world-changing.
- VALIDATED_FINDING: a peer-reviewed or replicated result with broad consequences. Modelled
  estimates and single unreviewed studies are not validated findings.
A cluster whose main news is none of these kinds is not world-changing. Never world-changing:
celebrity and entertainment gossip; sports; routine crime; routine market moves; rumors.
Mark opinion pieces is_opinion; they never pass.
OUTPUT
{"verdicts": [{"cluster_id": string, "is_world_changing": boolean,
  "consequence_kind": "CHANGE_NOW" | "FIRST_OR_PILOT" | "NEW_NORMAL" | "BINDING_COMMITMENT"
    | "MEASURED_TREND" | "VALIDATED_FINDING" | null,
  "not_yet": boolean,
  "confidence": "LOW" | "MEDIUM" | "HIGH", "reason": one sentence,
  "suggested_system": "TECH_AI" | "LABOR_ECONOMY" | "POWER_GOVERNANCE" | "RIGHTS_SOCIETY"
    | "CLIMATE_ENVIRONMENT" | "HEALTH_BIOLOGY" | "INFRASTRUCTURE_CITIES"
    | "INFORMATION_MEDIA" | "CONFLICT_SECURITY" | "SCIENCE_FRONTIERS",
  "looks_tectonic": boolean, "is_opinion": boolean}]}
consequence_kind names the kind when is_world_changing is true, and is null when it is false.
not_yet is true when the cluster would be world-changing once the act it reports had happened,
and is not world-changing only because it has not: a deal nearing, a ceasefire proposed, a
rule announced. It is false in every other case, and always false when is_world_changing is
true.
Give exactly one verdict for every cluster id in CLUSTERS, and none for any other id.
```
