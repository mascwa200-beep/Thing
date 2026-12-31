# World State — decision log

This file is the binding record of every decision about the World State feature:

- the owner's decisions;
- the specification's decisions;
- every change made to a specification decision during the build.

The specification itself is `docs/world-state/World_State_Feature_Spec.pdf`, with its text in
`docs/world-state/spec.txt`. It sets two rules for this log:

- A **[USER]** decision changes only when the owner is asked.
- A **[SPEC]** decision may change for a concrete reason. The change is recorded here, and the owner is
  told in plain words.

Entries are append-only. A decision that is reversed gets a new entry saying so, and the old one stays.

---

## Owner instructions given with the specification

| ID   | Date       | Decision [USER] | Effect |
|------|------------|-----------------|--------|
| U-01 | 2026-11-29 | "Make this a reality in my app but designed with the same visuals as the LCARS system purely for the aesthetic and not the functionality." | World State is built inside the existing LCARS app. Every screen uses the app's own LCARS kit (frames, rails, blocks, palette, type). The specification's functionality is built as written. The LCARS kit replaces Chapter 16's visual direction (see DEV-01). LCARS supplies the look only: no Star Trek behaviour, vocabulary or franchise material is added. |
| U-02 | 2026-11-29 | O-11 answered **"Free"**. | Model calls cost nothing. Only free tiers are used, and any recorded cost stops spending for the day (see DEV-04). |
| U-03 | 2026-11-30 | The public repository: **"Stay public, purge"**. | The repository stays public. The 52 crash reports that carried the assistant's tool or chat text are purged, and reports stop carrying such text (F-03). |
| U-04 | 2026-11-30 | World State's data: **"Public, headlines only"**. | Everything stays in this repository, in public. World State stores and publishes only headlines, links, short excerpts and its own summaries, never full article text (F-02). |
| U-05 | 2026-11-30 | The model provider: **"OpenRouter free models"**. | Model calls go to OpenRouter's `:free` models under the owner's key, held as a repository secret (DEV-05). |
| U-06 | 2026-12-12 | "I don't want this big project to be some small thing I have to go out of my way to get to, I want it to be a part of the news tab that is added kn to everything news wise." | World State lives in the News tab, not behind a menu. News gains a World State tab after Breaking, and Breaking opens with World State's developing stories. Every later reader surface (the ticker, story pages, the board, futures, hindsight and the scorecard) is built into News and onto its article cards. The owner console stays a separate screen (ARC-08), opened from the World State tab. This replaces PLAN.md §3's MENU placement. |
| U-07 | 2026-12-12 | World State's hourly production runs: **"Start hourly runs"**. | A one-file scheduler goes to `main` (PR #484). Production runs from it every hour, calling `world-state.yml` on the World State branch, and Phase 1's 48-hour run starts with it. |
| U-08 | 2026-12-13 | "It doesn't do the whole futures thing yet or the prediction thing yet and just exists as another way of reporting the news. As far as I'm concerned it isn't even done or close to done." Then, asked how to go on: the build order, **"Keep the spec's order"**; approving proposed futures, **"Let the algorithm decide"**; the development seeds, **"Only real futures"**. | The phases are built in the specification's order, each one completely, with Phase 2 next. From Phase 6, a proposed future that passes every check goes live on its own (D-10 set off in `owner.json`), and the console can retire it. The Appendix D seed futures are test fixtures only: never activated in a published environment and never shown on the phone (FUT-29). |
| U-09 | 2026-12-13 | Production's hourly schedule had never fired, so the owner was asked how production should run hourly: **"GitHub-only chain"**. (Earlier the same day, asked how to fix the schedule, the owner had chosen **"Edit the schedule file"**: #485, merged without the skip marker, made no difference.) | Each production run starts the next. `world-state-schedule.yml` on `main` gains a `next` job (#486) that waits on the `world-state-hourly` environment's 55-minute wait timer, which holds no machine, then dispatches the workflow again. It runs whether production passed or failed. It starts nothing while a newer run is active, so there is never a second chain. It starts nothing if its run is under 40 minutes old, so a missing timer stops the chain instead of running it back to back. The `schedule:` stays as a backstop. `WORLD_STATE_ENABLED=false` ends the chain, and a manual dispatch starts it. The owner adds the environment in Settings, because this session's proxy refuses GitHub's environments API. |
| U-10 | 2026-12-16 | Asked how to tune the gate (21% pass rate, above §9.5's band), the owner refused to cut local projects, funding pledges, trend pieces and statements, "some of those are what I want in the feed", because the owner's idea of world-changing is broader than §9.5. "Rewrite the gate to judge consequence instead of category. A cluster passes if it plausibly changes how people live, work, are governed or relate to each other, either now or as an early sign of something bigger." The owner's list: firsts and pilots pass, a local project included, if it is the first or an early instance of a change that would be large if it spread (role FORESHADOWING); new normals pass, an everyday or local change showing a bigger shift becoming routine (role WORLD DETAIL); commitments pass only if they bind an institution (money appropriated, a policy adopted, a date set), and goals, opinions and PR do not; trends pass only on measured data showing the shift, not anecdotes; national acts, which the gate misses today, pass. Gossip, sports, routine crime, routine market moves and rumours stay out. "Don't loosen TURNING_POINT or the corroboration rules. Hindsight re-tagging can promote small stories later." The owner's steps: gate v2; the 200 labels re-drafted under it, and the set re-run in staging; a correction page of the disagreements (at most 30) plus 10 random agreements; the new pass rate and its daily cost before any new band; this record, and §9.5 updated. | `prompt.gate.v2` judges consequence and names each pass's kind (DEV-13). `docs/world-state/spec.txt` §9.5 is amended to this definition; the PDF keeps version 1.0. §9.5 as it stood: "Include events that change, or plausibly begin to change, a structural part of how people live, work, are governed or relate: laws and regulations; court rulings with broad effect; technologies deployed or adopted at scale; institutional changes (new agencies, bans, dominant mergers); labor-market shifts; infrastructure changes; scientific results with credible validation and plausible broad consequences; measurable social shifts in official statistics; changes in alliances, treaties or borders; structural climate and environment changes (policy, insurance markets, migration); public-health system changes. Exclude celebrity and entertainment gossip; sports results; routine crime; weather without structural consequences; routine market moves; product launches without adoption evidence; opinion; lifestyle; single incidents without systemic implications; rumors." The band (5 to 20%) stays until the owner sets a new one. |
| U-11 | 2026-12-16 | After reviewing gate v2's golden set, the owner asked for six changes "as gate v3". "1. Something has to have happened. v2 passes clusters about big subjects where nothing has happened yet: deals nearing, proposals, intentions, threats, warnings, analysis, explainers and press releases. None of these pass until the act itself happens. 2. Don't throw them away. When a rejected cluster bears on an active forecast node (a deal nearing, a ceasefire proposed, a rule announced), send it to the evidence step as evidence for that node without making it a story. Prefilter by similarity to node statements so this stays cheap, and tell me what it costs per day. 3. National acts pass only when they change something. Stopgaps and extensions that keep the status quo don't. My earlier 'national acts should pass' was too blunt. 4. New normal needs a concrete, observable change (a plant running, lanes painted, a rule in use). 'More people are doing X' is a trend and needs measured data. 5. Add a sixth kind, Validated finding: a peer-reviewed or replicated result with broad consequences. Modelled estimates and single unreviewed studies don't pass. 6. Clustering splits single events. The shutdown bill is in four clusters (026, 027, 039, 160), the India-Canada deal in four (046, 048, 055, 184) and the holiday ceasefire proposal in two (110, 167). Check how often one event gets split, fix the merge rule, and add a split check to the Phase 1 clustering test." Then: "re-score v3 against my corrected labels and show me precision, recall and the pass rate." The corrections came in the same message, because the review page had saved no answers. 026, 027, 039 and 160 go to Not: "All four are the stopgap bill that avoided the government shutdown." 174 goes to World-changing, as a change now: "Five states' payment systems going offline is the same kind of event as 049". "I'd leave the rest as labeled, including the close calls. 071 and 083 meet your rules: a solar plant that's now running, and an unemployment figure backed by data. 101 and 153 don't: one is a threat and the other is construction just starting." The review's reading of gate v2: "It passes 52 of 200 clusters, which is 26% and above your 5–20% target. Only 56% of what it passes is correct (the target is 80%). Of its 23 wrong passes, 15 have the same flaw: nothing has actually happened yet." And its yardstick for v3: "After those five changes, the labels pass 32 clusters (16%), so a gate that agreed with them would land inside your target. In this sample, a gate that also rejected those 15 'nothing happened yet' clusters and the signed stopgap would pass 36 clusters (18%) and be right 81% of the time. That meets both targets." Asked the same day how to handle point 2 while forecast nodes do not exist (they are Phase 6, and U-08 keeps the spec's order), the owner chose **"Hold now, route later"**: v3 marks these clusters, the state keeps them for 14 days, the prefilter is built and costed now, and routing switches on when Phase 6 builds forecast nodes. | `prompt.gate.v3`, behind `"u11"`, carries points 1, 3, 4 and 5, and marks each rejection that was "not yet" (DEV-14). Point 2: a rejected cluster stays in the state for 14 days like any other, and one marked "not yet" is read again as it grows. The similarity prefilter and its daily cost follow in the same arc and are recorded under DEV-14. Routing starts when Phase 6 builds forecast nodes. Point 6: clusters that report one event are merged before the gate reads them, each merge on the fast model's answer, on staging first, with a split check in the clustering test (DEV-15). `docs/world-state/spec.txt` §9.5 and §9.10 are amended; the PDF keeps version 1.0. §9.5 as U-10 left it, where U-11 changes it: "A change now: national acts (laws, executive orders, broad rulings, adopted policies, deals concluded, sanctions imposed, governments formed or falling), even when one is also a first; deployments at scale; institutional changes; agreed ceasefires; structural crises; validated science with broad consequences." and "A new normal: an everyday or local change that shows a bigger shift becoming routine. Its story's plot role is WORLD DETAIL." It had no paragraph on something having to have happened, and no sixth kind. Production stays on specification 1.0's gate until the owner moves it. The band (5 to 20%) stays until the owner sets a new one. |
| U-12 | 2026-12-16 | With gate v3's scores, the merge judge's and the blind labelers' check in hand, the owner was asked four questions and chose, as worded: **Merging in production:** "Review, then turn on" (one independent reviewer reads the merge code first; then production merges, its first day of merges is read, and the split rate is measured in about three days). **A report that something is coming, and the report that it happened:** "One cluster" (a new merge prompt version joins a lead-up with its outcome; under gate v3 the story still counts only the reports of the act itself). **Production's gate:** "Move to v3 now" (fewer, cleaner stories from the next run; every pass and every "not yet" of the first day is read and reported). **A gate v4 aimed at what v3 misses:** "Draft v4" (two blind labelers first label 100 fresh clusters and a reviewer reads the prompt, so v4 is not judged only on the 200 clusters it was written after; production moves to it only on the owner's word). | Built after one review (DEV-17). **Shipped first:** production runs `"u11"`, and a pass counts for a story only when the deployed definition's prompt gave it, so the first gate's waiting passes are read again and not written up. **Held for its own change:** `prompt.merge.v2` and production's merging. The review found that the condition attached to the second answer is not yet kept: after a lead-up cluster joins its outcome, the lead-up's reports can still corroborate the act. They wait until the lead-up's articles are known one by one. **Gate v4** is drafted, its 100 fresh clusters are labelled, and it will run on staging only. The second answer settles the sentence DEV-15 had marked as this engine's reading. |
| U-13 | 2026-12-17 | With production's first three runs on gate v3 read, the owner was asked four questions and chose, as worded: **A passed report whose matching story was written before the act:** "Rewrite the old story" (the older story gets a new headline and summary from the act's reports; one story per event, but it needs a new writer step, about a day more work). **When production starts merging:** "Guard first" (lead-up articles are first recorded one by one, a new migration; one reviewer reads it before the push, about 0.4M tokens; then production merges under the first merge prompt). **The gate's golden labels:** "Also flip 074" (the seven rule-driven flips stand; 056, 069 and 074 become "not yet", as both blind labelers read 074; 114 stays a pass). **An outcome that went the other way** (talks that "push for a deal" and then "leave without a deal"): "Same event" (the second report is how the first one ended, so they belong in one cluster). The owner then approved the plan built on those answers, and with it one deviation (DEV-19: a fault of form does not lose a story) and a side branch, `claude/world-state-wip`, for work not yet pushed to the branch production runs. | The order of work: re-label and score gate v4; push A, a story is re-written when the act arrives (§9.3 step 4, PIP-07); push B, the lead-up guard, read by one reviewer; push C, production merges under the first merge prompt; then the second merge prompt. Done with this row: the labels are the owner's (`reviewed` is true, 22 of 200 pass). The rest is recorded as it ships. |
| U-14 | 2026-12-17 | With the re-write and the lead-up guard in production and gate v4 scored on both golden sets, the owner was asked four questions and chose, as worded: **Whether production moves to gate v4** (precision 0.88 and recall 0.50 on the 96 fresh clusters, against 0.81 and 0.46 for gate v3; 0.80 and 0.73 on the owner's 200, against 0.80 and 0.55, with its wording written with those rows in view): "Move to v4" (after merging has run once in production; staging gates by v4 for one run first; the clusters v3 passed that have no story yet are read again by v4, newest first). **The writer** (5 of 27 drafts pass its checks under the story prompt in use): "Draft story v3" (the same prompt plus the words the checks refuse, what to write instead, and the lengths; staging tries it first; production moves to it only on the owner's word; the checks stay as strict as they are). **The story job's five a run** (of the 34 clusters it took up under gate v3, 26 never reached the writer): "Count writer drafts" (attaching and single-source holds no longer use one of the five; the 12-minute limit stays, and re-writes still go first). **The second merge prompt's new field** (which side of a pair is the lead-up): "Approve two labelers" (one workflow, two agents, about 0.45M tokens; they label apart from each other, from the owner's words; what both agree on is taken and the rest comes back to the owner). The owner then approved the plan built on those answers. | The order of work: production merges (U-13's step 3); the story job's count; staging gates by v4; story prompt v3 on staging; production gates by v4; the first day of gate v3 reported; then the second merge prompt with its labelers. A push now goes out as soon as it is verified, so "staging first" is done by the profile: a change reaches `staging.json` in one push and `production.json` in a later one. |
| U-15 | 2026-12-17 | Production's first run on gate v4 wrote no new story: 15 of its 25 passes were held as a single Tier 3 source (§9.4), while questions that could give such clusters a second source stood far down the merge judge's queue of 2,471, of which a run asks 60. The owner was asked **"Ask the merge judge first about pairs that could give a held act its second source?"**, with the change put as "the order in which the merge job asks its judge, so that pairs involving a passed cluster held as a single source go first, on staging and then in production". The owner chose **"Ask those first"**. No rule of corroboration changes. Two questions put at the same time are still open: whether a draft whose only fault is a forbidden word is tried again at the next three runs, and whether a round-up is the same event as a story in it. |
| U-16 | 2026-12-17 | Production's second run on gate v4 gave four clusters to the writer and every draft was refused, two of them for "will" in a sentence that reports what someone said. The owner was asked **"The writer loses stories to "will" in sentences that report what someone said. Which remedy?"**, with two options: "Allow it when attributed" ("will", "won't" and "going to" pass in a sentence that says who said it; looser than the specification's list) and "Retry such drafts" (a draft whose only fault is a forbidden word is tried again at the next three runs; the check unchanged). The owner chose **"Allow it when attributed"**. The question also said that judgment words such as "historic" stay refused outside quotes, as the specification says. **A number in the question was wrong.** Its table said two of the day's refused drafts would have been stories. Checked against the full refusals after the answer, it is one: a re-write whose only fault was "will" in a sentence that reports a warning. The other draft named there also had a quote that was not in its source, and its retry was refused for "historic", which this choice does not touch. The owner is told at once (DEV-23). |
| U-17 | 2026-12-17 | The owner was asked **"Move production's writer to story prompt v3 (4 of 16 drafts pass on staging, 6 of 45 under v2)?"**, with the note that sixteen drafts are few, that v3's added passage covers the faults production met that day (numbers, lengths, lists), and that the move costs nothing to undo. Both counts were read from `model_call`. The owner chose **"Move to story v3"**, against "Wait for more runs". Stories written under v2 stand. |
| U-18 | 2026-12-17 | The owner was asked **"Should the story job get 25 minutes a run instead of 12?"** The question was first put at 12:57 UTC and came again with each report, with these notes: a draft takes two to five minutes, so twelve minutes held three or four; in three runs running two re-writes used them all while about twenty clusters waited; and a run would take about 63 minutes instead of 50. The owner chose **"Give it 25 minutes"**, against "Keep 12 minutes". The number is `pipeline.story_minutes` in the owner's file, which both profiles share. It does not change how many clusters a run gives the writer (five, the owner's choice in U-14), and that is now what ends a run's writing. |
| U-19 | 2026-12-17 | With the 25 minutes of U-18 a run reaches the five clusters it may give the writer, so the five and not the clock end a run's writing. The owner was asked **"Should a run give the writer eight clusters instead of five?"**, with these notes: at the 18:22 run's pace of about 2.9 minutes a draft, 25 minutes hold about eight; a run can take about 65 minutes instead of 50; and by estimate the day comes to about 500 of the 600 requests. The buttons were "Raise to eight" and "Keep five". The owner answered **"Raise the cap"**. Eight was the only number put, so that is what was set: `pipeline.stories_per_run` in the owner's file. The two re-writes a run are unchanged. |
| U-20 | 2026-12-17 | The owner was asked **"Is a round-up of several stories the same event as one of the stories in it?"**, with the buttons "Keep them apart" and "Same event" and the recommendation to keep them apart. The question came from staging, where the second merge prompt had joined six reports of one state's cyberattack to a round-up of the attacks on several states, and from the rule both shipped merge prompts state: "A roundup or digest of several stories is not the same event as any one of them." The owner answered **"Same event"**. So a report of one of the stories and the round-up that carries it belong in one cluster. It takes a third merge prompt, because a shipped prompt's text never changes; until one is deployed production's judge still answers by the first prompt's text. The owner was then shown the two golden pairs that are plainly a round-up with a story in it (p144 and L207), with the five that may be, and asked **"Should I relabel p144 and L207 as the same event?"** The owner answered **"Relabel the two"**. |
| U-21 | 2026-12-18 | With eight clusters a run, production's gate passed and its writer wrote three small things in one evening: Oregon's monthly unemployment rate, an Iowa county's zoning rules for data centres, and new signs in British Sign Language. The owner was asked **"Should a state, county or city act pass the gate only when it matters beyond that place?"**, with the buttons "Only with wider reach" and "Keep passing them", the recommendation for the first, and the note that a state constitutional amendment would still pass and a county's zoning rule or a state's monthly jobless rate would not. The owner chose **"Only with wider reach"**. It is a new gate version (gate v5, `"u21"`), scored on the golden sets before any profile gates by it. The owner was then asked **"Should the NYC unemployment figure and the Finger Lakes measles count stop passing?"** (row 083 of `gate-v1`, the owner's own pass of 16 Dec, and row 60 of `gate-fresh-v1`, the two labelers' close call), with the buttons "Stop both passing" and "Keep both passing" and the recommendation to stop both, each being a figure for one city or region. The owner chose **"Keep both passing"**. No label changes, and both rows are the owner's from here on. Claude Code reads the two answers together as: the rule is on acts, and a figure for one place is judged as any figure is (DEV-25). |
| U-22 | 2026-12-19 | F-04: three daily snapshots on each data release (17, 18 and 19 Dec) still hold the model provider's account id in their request notes. The owner was asked **"Should the six state snapshots that still hold the account id be deleted now or left to expire?"**, with the buttons "Let them expire" and "Delete the six now" and the recommendation to let them expire, since the id is an identifier and not a key and the snapshots are the state's backups. **"Let them expire".** | Nothing is deleted or rewritten. The six snapshots age out 14 days after they were taken, the last on 2 Jan 2027. Both live state files are clean, and every snapshot taken from 20 Dec on is made from a clean state. |
| U-23 | 2026-12-19 | Three times in two days production published one event as two stories (the Nigerian grid collapse, the Cuba sanctions, the cyberattacks on unemployment systems), and nothing brought two stories together. The owner was asked **"Should duplicate stories be folded together automatically when the judge says they are one event?"**, with the buttons "Fold on the judge's word" and "Only by my hand" and the recommendation to let the judge decide: when two stories are that close, ask it, and on "same" fold the later one into the earlier, on staging first. **"Fold on the judge's word".** | DEV-28. Two standing stories whose own headlines stand close are put to the attach judge, and on its "same" one is folded into the other: it is read nowhere from then on, is kept whole, and the fold can be taken apart. One thing differs from what the owner was told: the story with more sources stands, not the earlier one, because a fragment written first would otherwise stand over the full story. Staging runs it first; production's switch moves when staging's first folds have been read. |
| U-24 | 2026-12-24 | A wrong join on 21 Dec had the story of Iran's order to challenge the US naval blockade re-written as a later event (DEV-29). Its fuller telling can only be read from its revision. A smaller telling of the same event, "Iran launches operations to break US naval blockade in Strait of Hormuz", was folded into it on 20 Dec and is hidden; taking that fold apart would let it stand again, with two Tier 3 sources, Unconfirmed, and older than the phone shows. The owner was asked **"Should the smaller 15 Dec Iran story stand again, or stay folded away?"**, with the buttons "Leave it folded" and "Restore that story" and the recommendation to leave it. **"Stay".** | Nothing is taken apart. Neither profile names a fold or a join, and production's data is as it was. |
| U-25 | 2026-12-24 | Build 2264 had just gone out with a fix of the app's own, and nothing of World State was waiting for an app update: the next thing a reader would see is the Live Ticker (Phase 3), and Phase 2 was not closed. The owner was asked **"Should I start building the Live Ticker in the app now, while Phase 2's test sets are still open?"**, with the buttons "Start the ticker" and "Close Phase 2 first" and the recommendation to start it alongside. **"Not yet, we still need ti finish what's unfinished for the phases."** | Phase 3 is not started. `AUDIT-phases-0-2.md` reads every requirement of Phases 0 to 2 (117 rows) against the engine, its tests, the app and this file: what is open is listed there as A1 to A10 (the engineer's) and B1 to B6 (the owner's), and is finished before the ticker. |
| U-26 | 2026-12-24 | Phase 2's done-when cannot be met without the three story test sets (plot role, world system, magnitude), and by the rule that whoever writes a prompt never labels its set alone, two blind labelers have to draft them. The owner was asked **"Do you approve the two blind labelers for the three story test sets?"**, with the buttons "Approve two labelers" and "Not yet". **"Approve two labelers, only if everything is done from the phases, in the process and step by step that needs to be done first before moving on."** | Approved, and last in line. Everything else that Phases 0 to 2 still owe is settled first, one step at a time and in the phases' own order: (1) Phase 1's leftovers, which are the owner's to settle (the Guardian, the tier list, the wider re-write, staging's own key); (2) Phase 2's engineering (the urgent path, media of uncertain origin, the pass rate's chart and alert, a held story's sources and draft); (3) Phase 2's questions for the owner (the pass band, other languages, the account's privacy setting); (4) the story test sets: their design, the hundred stories, the two labelers, the owner's correction, the scores; (5) Phase 2's done-when read again, and its demo. The labelers run only when nothing else of Phases 0 to 2 is open. No other workflow or subagent is approved by this. |
| U-27 | 2026-12-24 | Phase 1's four leftovers, put to the owner as four questions in one sitting (the first step of U-26's order). **The Guardian** ("What should happen with the Guardian's own API?", its terms page refusing automated readers): **"Leave it off (Recommended)"**. **The tier list** ("Is the list right as it stands?", with all 100 entries shown: 17 official sources, 44 Tier 1, 39 Tier 2): **"Approve as it stands (Recommended)"**. **Re-writes** ("When should a published story be written again?"): **"Only when the act arrives (Recommended)"**. **Staging's key** ("Should staging get a key of its own?"): **"Keep sharing (Recommended)"**. | Phase 1 has nothing open. The Guardian's API stays unused; its articles arrive as headlines and links through GDELT (SRC-02, and the Guardian part of SRC-11 and G-07). The tier list is the owner's, reviewed for balance (ETH-08, PIP-20). "Re-write on material change" (PIP-07) means: when the act arrives (DEV-19); the wider trigger is not built. Staging keeps the shared key with its own ceiling (ARC-19, a SHOULD). |
| U-28 | 2026-12-24 | Four questions in one sitting, about 10:35 UTC, when Phase 2's engineering reached them. **Held drafts** ("Should it also show the draft that the checks refused? Everything the console reads is a public file."): **"Reasons and sources only (Recommended)"**. **The pass band** ("Which band should the gate's pass-rate alert use?", with the measured 4.3 to 8.3% of 17 to 23 Dec): **"3 to 15% (Recommended)"**. **Languages** ("Should World State start reading sources in other languages now? Your earlier plan put that in Phase 2; today it reads English only."): **"Build it now"**, against the recommendation to put it off. **Model privacy** ("Should your OpenRouter account keep allowing that?", of providers that may keep and train on headlines and public article text): **"Leave it as it is (Recommended)"**. | No refused draft is kept or shown; PIP-34's "and draft" is left out on the owner's word, because the console reads public files. The band is 3 to 15% in `owner.json` (`pipeline.gate_pass_band`); default.json keeps Appendix B.3's 5 to 20%. **Sources in other languages are built now, in Phase 2 (EC-29, O-04):** GDELT's translated feed is read, headlines are put into English at US$0, and the gate and the merge judge are tested again on them before Phase 2 closes. It is a new item of the audit (A11) and comes before the story test sets. The account's privacy setting stays as it is (F-05, ETH-16). |
| U-29 | 2026-12-24 | Asked at 11:38 and again at 11:59 UTC: "Move production's merge judge to the new prompt that has made no wrong merge on staging?", with the fourth merge prompt's finished sets (precision 1.00; recall 0.90 and 0.95), its 105 live merges on staging (99 one event, 6 doubtful, none wrong) and the first prompt's one wrong merge in 16 that morning. The owner, about 12:00 UTC: **"Move merge judge"**. | Production's judge is `prompt.merge.v4` (DEV-31), six pairs a request as it was tested, six requests a run as before (`production.json`). What the question did not say, measured before the switch and told to the owner with it: a run settles about 26 to 36 pairs under the fourth prompt where the first settled about 40, and 2,453 pairs the first prompt called different are asked once more (U-12's rule for a later prompt). |
| U-30 | 2026-12-24 | Asked at 15:35 UTC and with each report after it: **"How should an event that only non-English outlets report be handled?"** What the owner was told with it. On staging the writer had been given its first report in another language, a Hungarian one of Euronews's on four tankers hitting mines in the Strait of Hormuz. The first draft was refused for seven facts, all of them true, because the checks compare letters and the page writes "négy tanker" and "Bászra". At the next run the retry wrote without them and passed: a story that is true and vague ("a strait", "several oil tankers"), which took two runs and four writer requests and was then folded into the English story of the same event. Three ways were put, in these words: **wait for English** (no story from foreign-only reports; they are still found, translated, shown as sources and counted as corroboration; recommended); **keep reduced stories** (what staging did then); **build a second check** (a second model must quote the page's own words for every number and name; about a day of work, and it changes what "checked" means for those stories). | **"Wait for English"** (22:34 UTC). No story is written from reports in another language alone. Such a report is found, its headline put into English, clustered, gated, shown as a source and counted as corroboration, and a cluster whose reports are all translations is held until a report in English joins it. Staging's writer goes back to the fourth story prompt; the fifth, under which the writer reads such reports, stays in the engine and no profile writes with it (DEV-36). EC-29 asks for an English summary of a story first reported in another language, and this is the owner's deviation from it. Still the owner's: whether production reads the translated feed, and how wide the list of outlets is. |
| U-31 | 2026-12-25 | Asked at 22:45 UTC on 24 Dec and with each report after it: **"Should production start reading the translated feed for the tier-list outlets?"** What the owner was told with it: all of it ran on staging only; production reading the feed costs one to three model requests a run, and one setting turns it off again; under U-30 such a report only corroborates; the wider list of outlets stays parked; and the switch would be made only after staging's run on U-30 had been read, which it then was (the writer was given no translated report, and four stories rested on English reports alone). | **"As long as anything that needs to be done beforehand is done, yes."** (10:26 UTC on 25 Dec). Production reads GDELT's translated feed for the outlets of the tier list, once what has to come first is done. What that was found to be, in order: staging's run on the digit fix read; an outlet's edition in another language made the same source as the outlet's own report (DEV-38), because under U-30 such reports corroborate; a number that a translation copied in the marks of its language written as English writes it; the tests that held production's skip moved, with their rule breaks; the job run under production's profile on a copy of production's state; and only then `production.json`. Each step and what it came to is in the log rows of 25 Dec. |
| U-32 | 2026-12-25 | Asked at 12:49 UTC, as the one open question of step 3 in U-26's order (B9): **"Should production start writing stories with the fourth story prompt, the one that asks about photos, audio and video of unknown origin?"** What the owner was told with it: the prompt asks the writer whether a story's main evidence is such media, and if so the story is held unless a Tier 1 or primary source says in its own words that it was verified; staging had written with it since noon on 24 Dec, 39 requests and 17 stories, with no draft refused over the question and no story held by it yet, because no real case had come up; moving re-reads nothing, and stories already written stand; the prompt is about 9% longer and the answers are no longer. The options: move, wait for a real case on staging, or stay on the third prompt. | **"Move to story v4 (Recommended)"**. Production writes new stories with `prompt.story.v4` (DEV-34, §18.3, ETH-09). A story that rests on unverified media is held and shown in the console with its reason. One setting takes it back. |
| U-33 | 2026-12-25 | Asked at 17:18 UTC, after the two blind labelers had run. What the owner was told: they agree on the role of 92 of the 100 stories; the specification's test for an inciting incident reads "No existing storyline captures it; it opens a new trajectory"; the brief had added a sentence of the engineer's own, that "existing" means the app's own list of storylines at that moment; the app has only read the news since 13 December, so stories about much older things (an Ebola outbreak in its seventh month, a blockade in place since April) came out as INCITING INCIDENT, and the labelers noted that in substance they are escalations; "This touches about 22 of the 100 labels." **"Which reading did you mean?"** The options: judge by the world, or judge by the app's list. | **"Judge by the world (Recommended)"**, whose text was: "A story about something that was already going on in the world is judged by that: an outbreak in its seventh month is an ESCALATION, even where the app has no storyline for it yet. INCITING INCIDENT is kept for the event that starts something." That is now the owner's ruling on §10.1's test, and stands in the second brief in those words. **The count the owner was given was too low.** It came from a pattern run over the labelers' notes. Read one by one, the notes show the sentence decided most roles (the Bank of Japan's "third rise of the year", "the latest in a European series", "the text says it escalates a crackdown"), and it also closed ESCALATION to stories labelled something else. So the role of every story is read again under the ruling, not of 22. |
| U-34 | 2026-12-25 | Asked with U-33: the two labelers gave different answers on 16 of the 100 stories (8 on the role, 3 on the world system, 9 on the class of magnitude). **"How should the stories that are still open be settled: those 16, and any that your first answer changes?"** The options: a third blind labeler, or the owner settles each one as a short question. | **"A third blind labeler (Recommended)"**, whose text was: "One more small run under the same brief, over the open stories only. Where two of three agree, that stands. You then get one table of every settled story to check, and whatever you change is changed." One third labeler is approved, and no other agent or workflow. Because U-33 reaches every story's role, the third labeler reads all hundred, four batches, under the second brief; that is a larger run than the "small run" the owner was shown, and the owner is told so. The system and the class are settled by two of three. The role is the third labeler's, made under the ruling, and is held against what the first two said the story was in substance; where nothing of theirs supports it, the row is marked for the owner. Every story's settled label goes to the owner in one table. |
| U-35 | 2026-12-25 | Asked at 20:50 UTC, after the third labeler had run. What the owner was told: the ruling changes the role test itself, so the first two labelers, who read under the engineer's sentence, are no second voice for it; under the ruling the third labeler called 71 of the 100 stories an ESCALATION and 10 an INCITING INCIDENT, reading every further step of something already going on as an escalation, as the specification's own example does ("A third state passes a disclosure law"); on 63 stories its role is backed by the first two labelers and on 37 it stands alone; the world system and the class of magnitude are settled on all 100. **"How should those 37 roles be backed?"** The options: a fourth blind labeler, or the owner checks the 37. | **"A fourth blind labeler (Recommended)"**, whose text was: "One more labeler reads those 37 stories under the brief that carries your ruling: two runs, about a fifth of the first pass. Where it agrees with the third, the role stands, and only their disagreements reach you marked." One fourth labeler over those 37 stories is approved, and no other agent or workflow. |
| U-36 | 2026-12-25 | Asked at 21:01 UTC, after the fourth labeler had run, with the table of every settled label sent as a file (`docs/world-state/drafts/story-labels/TABLE.md`). Three stories were not settled: the two labelers who read under the ruling gave different roles, and the owner was shown both, with how many labelers stood behind each. **"Which role is it?"** for "Cyberattack Partially Disrupts Libyan Government Websites" (INCITING INCIDENT, three labelers: the story names no earlier attack; or ESCALATION, one labeler: another country in a wave the app's storylines show), for "Nearly half of EU residents used generative AI in 2026, Eurostat says" and for "Idaho leads nation in population growth, census data shows" (each WORLD DETAIL, three labelers; or ESCALATION, one). Then: "Under your ruling 71 of the 100 are an ESCALATION and 10 an INCITING INCIDENT. **Do the 97 stand?**" | **"INCITING INCIDENT"**, **"WORLD DETAIL"**, **"WORLD DETAIL"**, and of the other 97: **"They stand"**. The hundred labels are the owner's from here on, and a label changes only on the owner's word. They are written into `golden/story-v1.json`, which is marked labelled and reviewed, and every one is pinned by a test. |
| U-37 | 2026-12-25 | Asked at 21:21 UTC, with the first score. What the owner was told: against the owner's labels, what the writer itself classed the hundred stories as agrees on the role for 45 (target 75), the world system for 78 (target 85) and the exact class of magnitude for 59 (target 70), and within one class for 99 (target 95); so three of four targets are missed and Phase 2 is not finished; mending it means a new story prompt, tried on staging first, and production moves only on the owner's word. **"Which of these should that prompt carry? Each would stand in it in the words shown."** Four passages, any of which could be chosen: the ruling on the role (U-33's words); "Score the event this story reports, not the larger matter it belongs to."; "A measure one state takes against another in a conflict, such as a sanction or an entry ban, belongs to CONFLICT_SECURITY."; "Where a source says likely, suspected or alleged, the story says so too, in its headline as well." | **All four**: "Your ruling on the role", "Score the event itself", "Sanctions under conflict", "Keep a source's hedge". Each is the owner's ruling in those words, and they stand so in the sixth story prompt (DEV-40). Staging writes with it and scores it; production stays on the fourth until the owner's word. |
| U-38 | 2026-12-27 | Asked at 01:19 UTC, with the eighth story prompt's score on the hundred, as the first of three questions in one dialog. What the owner was told: under the eighth prompt 14 of the 22 wrong world systems are a story filed under "government" where the owner's labels file it by what the act is about (a farm law under labour and economy, a state AI law under tech); with those right the score would be 0.92 instead of 0.78 (target 0.85). **"May a new candidate prompt on staging say that a story's world system is chosen by what the event changes or governs, not by the kind of body that acted?"** | **"Use that reading (Recommended)"**. The ruling stands in those words in the tenth story prompt (DEV-47), a candidate that staging scores on the hundred. Production does not change by it. |
| U-39 | 2026-12-27 | The second question of that dialog. What the owner was told: production still writes with the fourth story prompt; on the 100 test stories the eighth scores plot role 0.68 against 0.45 and magnitude 0.76 against 0.59, with the world system the same at 0.78; a draft takes about 13,000 tokens instead of 11,400, under three minutes, and production has written at most three stories in any run since 21 Dec, so its queue would not slow. **"Shall production move to the eighth prompt?"** The options: move to the eighth now; wait for the next prompt; stay on the fourth. | In the owner's own words: **"Only if there is nothing else that needs to be done first in the processes."** A yes on a condition, as U-31's was: what has to come before production's story prompt moves is found, done in order and said, and only then `production.json`. What that was, and what each step came to, is in the log rows of 27 Dec. |
| U-40 | 2026-12-27 | The third question of that dialog. What the owner was told: Phase 2's done-when asks for plot role 0.75 on the test set; the eighth prompt reaches 0.68, up from 0.45; wording has not moved it further, asking several times gains nothing, and the other free models answer about one request in five because their providers rate-limit them, so only the model in use is reliable. **"How should I treat the plot-role target?"** The options: record a deviation; first give the writer the store's earlier headlines on the same matter; first split classifying from writing (§9.7); first score the rate-limited model patiently. | **"Record a deviation (Recommended)"**. Phase 2 closes with the plot role at 0.68 and the reason on record (DEV-46). The test set stays as the measure, so a new free model can be scored on it in about a day whenever one appears. |
| U-41 | 2026-12-27 | Asked at 10:22 UTC with the tenth story prompt's score on the hundred, as the first of four questions in one dialog. What the owner was told: the world system is right 83 times against the eighth prompt's 78, and the target is 85; the plot role 67 against 68; the class of magnitude 73 against 76 (target 70); the Power & Governance mistakes are cut from 14 to 5, but three stories that belong there are filed elsewhere and 10 of 13 sanctions stories are right where the eighth had all 13; the prompt is 84 characters longer, so a story takes the same time to write and nothing waiting is redone. **"Which prompt should production write with, and what becomes of the two-story miss on the world system?"** The options: the tenth, with the miss recorded; the tenth, with the target left open; stay on the eighth. | **"Tenth, record the miss (Recommended)"**. Production writes with `prompt.story.v10`, and Phase 2 closes with the world system at 0.83 against 0.85, the reason on record (DEV-50). |
| U-42 | 2026-12-27 | The second question of that dialog. What the owner was told: production's story "Maharashtra declared 316 of 358 talukas drought-hit" has one false sentence (a Union minister told parliament that an activist began a hunger strike; the source has the minister speak of drought aid, and the hunger strike in a separate paragraph); the engine cannot change a published story, and the specification's "Corrected" status is planned for Phase 7. **"Shall I build a small version of it now and fix that sentence?"** The options: correct it now, with a small correction switch, engine only (the owner approves each correction, the old wording is kept on record, the app shows the fixed text after production's next run with no download, the dated note for readers waits for a later app update, and one piece of Phase 7 is taken out of the specification's order); leave it for now. | **"Correct it now (Recommended)"**. A part of §7.5 (HND-12) is built ahead of its phase, on the owner's word (DEV-51). |
| U-43 | 2026-12-27 | The third question. What the owner was told: the false sentence passed every check, because the specification's checks confirm numbers and names against the sources and none reads who said what; 25 recent stories were screened with a script and the sentences it put up read by hand, and it was the only false one among 73 sentences that name a speaker. **"Should I look into a check that catches this before a story is published?"** The options: measure a candidate, which refuses nothing and on staging only records which drafts it would have refused, so that after a few days the owner is brought how many false sentences it caught and how many good drafts it would have blocked, and decides whether it goes live; not now. | **"Measure a candidate (Recommended)"**. A check beyond §9.8's is measured and not deployed (DEV-52). Whether it ever refuses a draft is the owner's later word. |
| U-44 | 2026-12-27 | The fourth question. What the owner was told: both stories production published on 27 Dec were written from year-in-review articles, so they present old events as news (one says the India-UK trade deal "entered into force", which happened on 15 July); the gate asks that something has happened, not when; since 25 Dec it turned down 19 of 21 such articles and let these two through. **"Should a review of the year count as news?"** The options: no, turn them down, by a new version of the gate scored on staging first; yes, keep them. | **"Yes, keep them"**. A review of the year stays eligible and the gate is left as it is. Nothing is built, and a story written from one is not a fault. |
| U-45 | 2026-12-27 | Asked five times through the afternoon, the last at 19:52 UTC. What the owner was told: two published stories each have a sentence that gives a speaker what the source states in its own voice. "Bengal sweep, women's quota law and trade deals mark Modi's 2026" says "Modi said the deals with the European Union, the United States and Canada connect Indian businesses to markets worth more than USD 60 trillion", and the source states that itself after his quotation ends. "U.S. Life Expectancy Reaches Record High Of 79.3 Years" says "The CDC said U.S. life expectancy remains higher than global average but lower than that of peer countries", and the source states that itself after the figures it gives to the CDC. The corrections offered: "Modi said the deals ..." becomes "The report said the deals ..."; and "The CDC said" is dropped, leaving the rest of the sentence. **"Shall I correct both sentences, in the 'Bengal sweep' and the life-expectancy stories?"** | **"Correct both"** (21:07 UTC). Both are named in production's profile (`pipeline.story_corrections`), as U-42's is. Each correction still needs the owner's word: nothing else in either story is changed, and the first story's broadcast script, which calls the pacts themselves "worth more than USD 60 trillion", is left as it is and told to the owner. |
| U-46 | 2026-12-28 | Asked five times from 22:26 UTC on 27 Dec. What the owner was told: production published, marked unconfirmed, "Trump signs executive order banning money transfers to Somalia". Of its two sources the Washington Examiner reports that the president said he would soon sign the order, and 24/7 Wall St., on a page built around a post on X that says he "announces" it, writes that he signed it. Four outlets' headlines say the order is planned or coming, the latest at 22:07 UTC, and production's gate twice read three of those reports as "not yet". The story gives each claim to its outlet, but its headline, cover line, crawl and broadcast script state the signing as fact. The correction offered: the headline becomes "Trump says he will sign order banning money transfers to Somalia", the cover line, crawl and broadcast script follow it, and the summary says that the reports differ; 24/7 Wall St.'s claim stays, given to it. **"Shall I correct the Somalia story to say Trump said he will sign the order?"** | **"Correct the story only after anything that needs to be done has been done already in the process"** (about 03:30 UTC). Read as a yes to this correction, made in the order a correction has and with no step left out: the facts read again first (no report says the order was signed, and the story stood as it had been read); the rehearsal on a copy of production's newest state with the story's real pages; the tests, with each new rule broken once; the suite on an export of the commit; then the push. Production's run builds and tests that commit before it makes the correction, and the owner is told when it is live. Nothing else of the story is changed. |
| U-47 | 2026-12-28 | Asked at 07:10 UTC. What the owner was told: production's story of 05:39 UTC, "Trump allowed China AI chip bill to become law without signing", was written from one report, and two of its lines say more than that report does. Its summary has the European Commission say what the bill would require of the Netherlands and Japan, which is the report's own account; the Commission's words in it are that the act "would introduce extraterritorial export control measures". Its world line says "US law now restricts ...", where the report says the president let the bill become law without his signature, which a bill does within ten days. Both corrections were shown word for word, and both had been rehearsed on a copy of production's state. The question joined them to the one open since 21:20 UTC on 27 Dec, about sentences that give a speaker what the source states itself. **"May I correct the AI chip story's two lines, and wrongly named speakers as I find them?"** (the choices offered: "Correct as found", "Only these two lines") | **"Yes"** (about 07:15 UTC; the owner wrote the word and chose neither button). Read as a yes to both halves; the reading is mine. The two lines are corrected now, in a correction's order (U-46). From this answer on, a sentence of a published story that gives a speaker what the source states itself, or gives one speaker another's words, is corrected when it is found, without asking first. Such a correction replaces or drops the speaker and adds no fact. It goes in the same order: the facts read again, a rehearsal on a copy of production's newest state, a test that pins its words, the suite, then the push. The owner is told afterwards, each time, with the words before and after. Any other correction, such as a line that says more than its sources, still waits for the owner's word. |
| U-48 | 2026-12-28 | Asked at 07:40 UTC. What the owner was told: production's story of 26 Dec, "Russia resumes missile strikes on Kyiv as Christmas truce ends", has the mayor say that an infrastructure facility was hit and that thousands of households were left without heating, and its broadcast script says so of the strike; the page it was written from says in its own voice that those households had already been without heating in recent days. That is more than a speaker, so it was put to the owner, with words for both parts. **"May I correct the Kyiv strikes story, which says the strike left thousands without heating?"** (the choices offered: "Correct Kyiv story", "Leave it") | **"Only if it doesn't cover the truth"** (about 08:15 UTC). Read as a yes on one condition, and the reading is mine: the story is corrected only where what it says is not the truth, and with words that hide none of it. So the truth was looked for in the story's other reports and not only in the page the sentence came from. Four of them have the mayor say that the hit left the left bank of the city and part of the right bank without water; none has him speak of heating; one says in its own voice that thousands of households had already been without heating in recent days. The words first shown to the owner would have taken the heating from the strike and said nothing of the water, which hides what the strike did; they were not used. The correction made gives the mayor the water and the reports the heating. The same holds for every correction from here on: the point is read in the story's other reports first. |
| U-49 | 2026-12-28 | Open since 14:55 UTC on 27 Dec, when Phase 2's demo was shown; asked again from 08:50 UTC on 28 Dec with the day's count. What the owner was told: of the ten production stories read against their sources that day, three needed a correction and two more had a milder fault of the same kind, a speaker given what the source does not have them say; no check reads who said what, so each was found by hand after it was published. The recommendation: fix the writer before Phase 2 is closed. **"Close Phase 2 now, or fix the writer's who-said-what faults first?"** (the choices offered: "Fix the writer first", "Close Phase 2") | **"Fix the writer first"** (about 10:16 UTC). Phase 2 stays open. The fix is built on staging first and measured there, and production takes it only on the owner's word: its story prompt and its models do not move without it (U-41), and the judge of who said what refuses no draft without it (U-43). What "fixed" is to mean, and the reading is mine: new stories reach the reader without a named speaker being given what the sources do not have them say, shown on staging's stories read by hand and then on production's. |
| U-50 | 2026-12-28 | Asked at 11:55 UTC and at each reply after. What the owner was told: production's story of 11:30 UTC, "India-US interim trade deal concluded, giving exporters an edge", says in its own voice, in its headline, its summary and its broadcast script, that the agreement gives exporters a competitive edge; the news agency's report has a minister say so in a written reply to parliament. He said negotiations were "substantially concluded", and the story's other report says the 17 per cent rate is not yet in force. This is the reverse of the faults before it, a speaker's claim given to no one, so it was not mine to correct under U-47. **"Want me to correct the India–US trade deal story's headline, summary sentence and broadcast line so they credit the 'competitive edge' claim to the minister and say the talks were 'substantially concluded'?"** (the choices offered: "Correct trade story", "Leave it") | **"Agai, as long as it's the truth."** (about 13:35 UTC). Read as "Again, as long as it's the truth": a yes on the condition of U-48, and the reading is mine. So the report was read once more for exactly what the minister said: that the agreement gives the labour-intensive sector a competitive edge. It does not have him name the United States market, nor exporters; those were the story's words. The correction gives him his own words and no more. The cover line and the crawl say "deal concluded" as the headline did, so they are corrected with it, two parts more than were named in the question, because leaving them would leave the same untruth standing. The story's two other reports give no readable text on the point (one an 89-word stub, one none). **What stays as it was:** a correction that is not of a wrongly named speaker is still asked of the owner first; whether this kind may be corrected when found, as U-47 allows for the other, was asked once after this answer. |
| U-51 | 2026-12-28 | Asked once at 13:50 UTC, after U-50's answer, so as not to ask for each story. What the owner was told: the India–US correction was of a kind U-47 does not cover, a speaker's claim stated as plain fact, and the judge of who said what cannot find that kind. **"Should I correct a speaker's claim stated as plain fact when I find one, and tell you after, as I already do for wrongly named speakers?"** (the choices offered: "Correct when found", "Ask me each time") | **"Correct when found, as long as it's the truth"** (about 14:05 UTC). A standing yes on the standing condition. Read so, and the reading is mine: a sentence or a line of a published story that says in the story's own voice what its sources give to a speaker as that speaker's claim is corrected when it is found, in a correction's order, by giving the claim back to the speaker in the words the sources have them use; the owner is told afterwards, with the words before and after. The condition is that of U-48 and U-50: the point is read in all the story's reports, and the new words hold only what the sources say and hide nothing true. What is neither this nor a wrongly named speaker still waits for the owner's word: a fact that is wrong, a line that says more than the sources where no speaker's claim is in play, a role. |
| U-52 | 2026-12-28 | Asked at 15:45 UTC with the finding. What the owner was told: a new story of production's, "Cyberattacks hit Chinese and South Korean payment systems" (13:42 UTC), says in its headline, crawl and deck that South Korea's payment systems were hit; its reports have payment systems attacked only in China, and in South Korea a university breach and a suspected breach at the customs service; the story's own summary has it right; a wrong fact is not one of the two kinds cleared; and the words proposed, line by line. **"Should I correct published lines that say what none of the story's reports say when I find them, and tell you after, starting with the cyberattacks story's headline, crawl and deck?"** (the choices offered: "Correct when found", "Only this story") | **"Correct when found"** (about 21:45 UTC). A standing yes. Read so, and the reading is mine: a line or a sentence of a published story that states as fact what none of the story's reports say is corrected when it is found, in a correction's order, with words that say only what the reports say; the owner is told afterwards, with the words before and after. The conditions of U-48, U-50 and U-51 stand, though the owner did not say them again: the point is read in all the story's reports that can be read, the new words hide nothing true, and a correction adds no fact. Read narrowly: it is for a statement of fact that no report makes. It is not for a role, for a line that weighs or sums up and that the reports bear out loosely, for what a story leaves out, or for wording that is poor but not untrue: those still wait for the owner's word. The second question asked with it, whether a story's 72 hours in the list count from when it was written, was not answered and stays open. |
| U-53 | 2026-12-29 | Asked first at 15:45 UTC on 28 Dec, with the finding, and again at the end of every reply until it was answered. What the owner was told: the app's list holds a story only while its first report is under 72 hours old; a story written late is listed for what is left of that, and 13 of the 198 stories written since 14 Dec were never listed, the corrected India–US trade story among them; the change is the engine's alone, and it is a deviation from TCK-09 to record. As last asked (about 13:25 UTC on 29 Dec): **"Want me to change the World State engine so each story stays in the app's list for 72 hours from when it was written, instead of from its first report?"** (the choices offered: "From when written", "Leave as is") | **"Yes"** (about 13:28 UTC on 29 Dec). Built as DEV-58. Read so, and the reading is mine: "written" is a story's first writing, or its re-write from the reports of the act, since the text that stands was written then; a correction is not a writing and brings no story back; the first report still counts, so no story leaves the list sooner than it did. Nothing else that counts from a story's first report is changed: the rank of a card, the 72 hours within which a cluster joins a story without a question, and the seven days within which a story is offered to a cluster. |

---

## The ten decisions (Chapter 2.2, verbatim)

| #   | Question (condensed) | Owner's answer (verbatim) | Implemented by |
|-----|----------------------|---------------------------|----------------|
| Q1  | When one story shows up, what should it feel like you're looking at? | "A mix of all of them, with nuance and capability to look into it." (all four formats: magazine page, broadcast, codex entry, evidence board) | STY-01 to STY-29, STY-37 to STY-46 |
| Q2  | Whose voice tells you what happened? | Plain news + plot tags | CPY-01 to CPY-12, TCK-03 |
| Q3  | Who are the main and side characters? | You, the reader · Everyday people · Power players · The world itself | STY-30 to STY-36 |
| Q4  | What should the categories be based on? | Its role in the plot · The future it feeds · The world system it hits · How big the change is | TAX-01 to TAX-30 |
| Q5  | How should tags handle not knowing which stories are turning points? | Re-tag as it plays out | HND-01 to HND-20 |
| Q6  | Where should the futures come from? | "An algorithm that precisely predicts how things will go based on history and how society on the internet is dealing with the changes." | ENG-01 to ENG-60 (see 2.3) |
| Q7  | At a glance, how should distance to each future be shown? | Branching flowchart | FUT-01 to FUT-30 |
| Q8  | What happens to a missed branch? | Lock it, show what happened · Write the 'what if' · Shift the odds · Graveyard of futures | MIS-01 to MIS-24 |
| Q9  | What is the reader's role? | Compare with others · Mark hopes and fears · Predict against the algorithm | PAR-01 to PAR-30 |
| Q10 | What is the first screen? | Live ticker | TCK-01 to TCK-20 |

The specification reads two of these answers in a particular way (Chapter 2.2):

- **Q1:** every format, layered, with depth on demand behind a one-tap switcher.
- **Q9:** participation is first-class, while reading without participating stays fully possible.

### Q6, read honestly (Chapter 2.3)

Nothing can *precisely* predict how things will go. The engine is built as the closest honest version:

| The owner asked for | This specification builds |
|---------------------|---------------------------|
| "predicts how things will go" | Probabilities on every branch, with dates, updated as stories and signals arrive (ENG-10 to ENG-30). |
| "precisely" | Measurably. A public scorecard of the algorithm's accuracy: Brier scores, a calibration chart, its best calls and its worst misses (ENG-45 to ENG-52). |
| "based on history" | Starting odds drawn from base rates of comparable past events, and historical analogues in each codex entry, labeled as analogues (ENG-12, STY-24). |
| "how society on the internet is dealing with the changes" | An online-reaction signal from public social data, weighted lightly, labeled as online reaction rather than public opinion, and checked for coordinated activity (ENG-31 to ENG-36). |
| (implied: the algorithm makes the futures) | The engine proposes the futures themselves from recurring storylines, with caps and balance rules (ENG-53 to ENG-60). |

---

## Decisions derived by the specification (Chapter 2.4)

| ID   | Decision [SPEC] | Why | Where |
|------|-----------------|-----|-------|
| D-01 | The engine outputs probabilities with dates, never verdicts. | Resolves Q6 honestly. | 11.1 |
| D-02 | The algorithm's accuracy is public inside the app. | Makes "predict against the algorithm" a real contest. | 11.8 |
| D-03 | Online reaction is a weak, labeled signal; official records, money and hiring weigh more. | Online data is loud and easy to fake. | 11.3, 11.5 |
| D-04 | Branches too far ahead show fog instead of odds. | Odds beyond a few years are close to meaningless. | 11.6 |
| D-05 | The ticker shows at most three labels per card; size shows magnitude. | Every lens was chosen; layering keeps the surface readable. | 3.3 |
| D-06 | Every tag is provisional and revisable, with visible history. | Q5, and P4. | 7 |
| D-07 | A backend is required. | Secrets, scheduled processing, shared data, community figures. | 12.1 |
| D-08 | Community figures need accounts and a minimum count before display. | Small samples mislead and are easy to manipulate. | 8.3 |
| D-09 | No predictions on deaths, violence against people, or candidate election outcomes. | P7, and election neutrality. | 18.1 |
| D-10 | Algorithm-proposed futures need owner approval in v1 (toggle). | Quality control while the generator is new. | 11.9 |
| D-11 | The active set of futures stays balanced between hopeful, dark and mixed. | News skews negative; the app should not become a doom feed. | 11.9 |
| D-12 | The plain-news voice applies to every format, including Page and Broadcast. | Q2 applies to all generated text. | 17 |
| D-13 | Original summaries and links only; no publisher images without a license. | Copyright and API terms. | 18.6 |
| D-14 | The ticker ends at "caught up." | P8, wellbeing. | 3.5 |
| D-15 | Personal profile data stays on the device. | Privacy. | 8.6 |
| D-16 | Model tiering, batch processing and prompt caching control cost. | Cost scales with volume. | 14.1 |
| D-17 | Working title "World State." | A name with a source: the game-design term. Rename freely. | Cover |
| D-18 | A seventh plot role, World Detail, captures how the changed world now works day to day. | The brief's "tech and social infrastructures" visible in the world. | 10.1 |
| D-19 | Market and forecaster odds are pooled with the engine's where questions match. | Markets and forecasters are strong, independent signals. | 11.4 |
| D-20 | Each future's arrival odds are computed by simulation over its tree. | Shared milestones and branching make closed-form math fragile. | 11.4 |

---

## Open decisions (Chapter 2.5)

Each decision has a default the build uses until the owner answers. The **Status** column is updated
when the owner answers or confirms a default.

| ID   | Question for the owner | Default until answered | Blocks | Status |
|------|------------------------|------------------------|--------|--------|
| O-01 | Which backend option fits the app (Chapter 12.3)? | Claude Code recommends one after the repository audit. | Phase 1 | **ANSWERED 2026-11-29: GitHub Actions.** An hourly scheduled job in this repository runs the engine, and stories are published as release assets (DEV-03). |
| O-02 | Personal use only, or a public release? | Personal use. Free, non-commercial data tiers are allowed only while this holds (Chapter 15.6). | Phase 1 | **ANSWERED 2026-11-29: personal use only.** |
| O-03 | Default geographic scope? | Global, with a "my country" filter. | Phase 3 | default |
| O-04 | Languages? | English interface; sources in any language GDELT translates. | Phase 2 | default |
| O-05 | Maximum number of active futures? | 12. | Phase 6 | default |
| O-06 | Notifications? | Off by default; three opt-in categories (Chapter 3.8). | Phase 11 | default |
| O-07 | Pay for X API reads? Apply for Google Trends alpha access? | No and no. Bluesky and Wikimedia only. | Phase 8 | default |
| O-08 | Show "echoes in fiction" on futures (which stories imagined a similar world)? | No. | Phase 6 | default |
| O-09 | Keep owner approval of new futures after v1? | Yes, until 50 futures have been reviewed. | Phase 6 | default |
| O-10 | Accounts for community features: anonymous or sign-in? | Anonymous device-bound accounts, with optional sign-in later. | Phase 10 | default |
| O-11 | Daily budget ceiling for model calls? | Alert at US$5 per day; hard stop at US$10 per day. | Phase 2 | **ANSWERED 2026-11-29: "Free"** (U-02). Alert and stop are both US$0, and only free model tiers are used (DEV-04). The provider DEV-04 chose has since been found retired (F-01), and the owner chose OpenRouter's free models instead (U-05, DEV-05). |
| O-12 | Read-aloud for the Broadcast format? | Off; on-device text-to-speech if enabled. | Phase 4 | default |
| O-13 | Election-related forecasting? | Off. Elections appear as stories only. | Phase 6 | default |

---

## Known risks, weakest first (Chapter 2.6)

| ID   | Risk | Mitigation |
|------|------|------------|
| R-01 | The forecast engine is the weakest point. Odds with no defensible basis would undercut the whole feature. | Priors from base rates and markets, bounded updates, fog, and the public scorecard (Chapter 11). |
| R-02 | Hindsight depends on follow-through. If re-tagging stalls, provisional tags harden into guesses presented as structure. | Scheduled and event-driven reviews with monitoring and alerts (HND-05, ARC-14). |
| R-03 | Clutter. Every lens and every format was chosen; shown all at once they bury the story. | Strict layering: three labels on the surface, everything else one tap down (TCK-03). |
| R-04 | Futures drift. Generated futures can feel arbitrary, repetitive or dark. | Caps, deduplication, valence balance and owner approval (ENG-53 to ENG-60). |
| R-05 | Hallucinated facts in generated summaries. | Source-only generation, numeric grounding checks, owner review queue (PIP-30 to PIP-34). |
| R-06 | Licensing. Free data tiers are mostly non-commercial. | Personal-use default; licensed sources before any public release (Chapter 15.6). |
| R-07 | Community cold start. Percentages need many users. | Hidden until 20 calls per node (PAR-20). |
| R-08 | Cost creep as volume grows. | Tiered models, batch processing, caching, budget alarms (Chapter 14.1). |
| R-09 | Manipulation of online signals by coordinated accounts. | Low weights, coordination heuristics, labels (ENG-33 to ENG-36). |

Risks added by the build are kept in `PLAN.md`, so this table stays the specification's own list.

---

## Changes to specification decisions (append-only)

Each entry gives: the ID, the date, the [SPEC] item changed, what was decided instead, the concrete
reason, and how the owner was told.

### DEV-01 · 2026-11-29 · DSN-01, DSN-03
- **Decided instead.** World State uses the app's own LCARS kit (frames, rails, blocks, palette, type)
  instead of Chapter 16's visual direction and the §16.2 colour tokens.
- **Rules that still hold.**
  - Plot-role colours appear only alongside the role's name and icon (DSN-04).
  - Valence is never encoded as colour (DSN-05).
  - Contrast and touch targets meet WCAG 2.2 AA (DSN-13).
  - The palette is checked under colour-blindness simulation (DSN-16).
- **Reason.** U-01 is the owner's explicit instruction, and DSN-02 already says the existing app's design
  system takes precedence. The kit is the app's own original homage: it contains no franchise artwork,
  logos, screenshots or recorded sounds, and its fonts are open-licensed (OFL). DSN-01's purpose, no
  borrowed assets, therefore still holds.
- **Owner told.** In the Phase 0 plan, approved on 2026-11-29.

### DEV-02 · 2026-11-29 · DSN-15
- **Decided instead.** Dark theme only.
- **Reason.** The app's design system has no light theme. A light World State inside a dark app would not
  have "the same visuals" (U-01).
- **Owner told.** In the Phase 0 plan.

### DEV-03 · 2026-11-29 · ARC-02, ARC-06, ARC-07, ARC-15, ARC-16, PIP-01, §12.4 schedules
⚠️ **The repository is public, not private (F-02). Anyone can read what this backend publishes, the state
file included, so it holds only what F-02 allows. Everything else here stands.**
- **Decided instead.** The backend runs on GitHub Actions.
  - **Database.** A SQLite file is carried between runs as a release asset. Similarity search is
    brute-force cosine, instead of Postgres with a vector index.
  - **API.** Versioned static JSON release assets (prefixed `v1.`) replace a live HTTPS `/v1` API.
  - **Reading.** Readers use the owner's GitHub token, because the repository is private.
  - **Jetstream.** The Bluesky consumer runs in short sampled windows during each run, instead of always on.
  - **Schedule.** The engine runs hourly and backfills GDELT's 15-minute files, instead of running every
    15 minutes.
  - **Retries.** A retry is a re-run of an idempotent job (ARC-05), not a queue service.
- **Reason.** O-01 was answered "GitHub Actions": no server and no new account. A scheduled job cannot hold
  a WebSocket open between runs, and it cannot serve a live API.
- **Owner told.** In the Phase 0 question and plan.

### DEV-04 · 2026-11-29 · G-08, §14.1 model tiers and modes, D-16
⚠️ **Its provider is void: GitHub Models was retired on 30 July 2026. See F-01; DEV-05 replaces it. Everything else here stands.**
- **Decided instead.** Model calls use free tiers only.
  - **Provider.** The primary provider is GitHub Models, reached through the workflow's own token, with no
    key and no billing.
  - **No batching or caching.** There are no Message Batches and no prompt caching, because the free
    provider offers neither.
  - **Volume.** It is held to what the free daily limits allow: an expected 10–15 stories a day, to be
    re-measured in Phase 2.
  - **Source excerpts.** They are trimmed to fit the free per-request input limit, which is still within
    PIP-16's maximum.
  - **Weekly futures proposals.** They work from a chunked digest of the storylines, instead of a
    300,000-token context.
  - **Embeddings.** They are computed on the runner with ONNX MiniLM.
  - **Budget guard.** It still runs, with both alert and stop at US$0, so any recorded cost stops spending.
  - **Model IDs.** They stay in configuration (G-05), so moving to a paid key later is a configuration
    change.
  - **Fallbacks.** Two others are used only with the owner's approval: OpenRouter `:free` models under the
    owner's existing key, restricted by an allowlist; and Google AI Studio's free tier.
- **Reason.** O-11 was answered "Free" (U-02), and Anthropic's API has no free tier.
- **Owner told.** In the Phase 0 plan.

### Note · 2026-11-29 · O-02 personal use (no [USER] change)
- Community comparisons need other readers, and PAR-20 hides every community figure below 20 eligible
  accounts. The "compare with others" slot is therefore present and shows that hidden state.
- The account and aggregation machinery (Phase 10; PAR-13 to PAR-20, ETH-20) is built only if O-02
  changes to a public release.
- Phase 9 needs no accounts for a single reader: calls, blind mode, scoring and both scorecards run on
  the device.
- The owner was told this when choosing: "built but stays hidden".

### Note · 2026-11-29 · implementation mappings (no change)
- **DSN-11 (no sounds, one haptic).** The World State subtree switches the kit's sounds and haptics off
  (`LocalSounds = false`, `LocalHaptics = false`). The single Lock-in haptic still respects the app-wide
  setting.
- **CPY-10.** Microcopy lives in `res/values/strings_world_state.xml`, keyed by the §17.5 keys.
- **Chapter 3.8 notifications.** These go through the app's single notification. The caps, quiet hours
  and digest option are kept.
- **Observation, outside World State.** The app's News tab can use an optional NewsAPI.org key. SRC-03
  governs World State's own sources, and the News tab is unchanged.

### F-01 · 2026-11-29 · GitHub Models is retired, so DEV-04 needs another provider
✅ **Resolved 2026-11-30: the owner chose OpenRouter's free models (U-05). See DEV-05.**
- **Found by** the first staging run, on its own: health came back DEGRADED.
- **What it showed.** `models.github.ai` answers every request, whatever the method or path and with or
  without a token, with `200 text/plain "OK"`.
  - The catalog probe correctly refused that, as not a list of models.
  - The inference probe wrongly called it reachable. It is fixed: only a genuine chat completion counts.
- **Why.** GitHub retired the service: closed to new customers on 16 June 2026, fully retired on 30 July
  2026. The plan's choice rested on knowledge from before that. Sources:
  - https://github.blog/changelog/2026-06-16-github-models-is-no-longer-available-to-new-customers/
  - https://github.blog/changelog/2026-07-01-github-models-is-being-fully-retired-on-july-30-2026/
  - https://github.blog/changelog/2026-07-30-github-models-is-now-retired/
- **What stands.** O-11's answer, "Free" (US$0). DEV-04's volumes, budget guard, local embeddings and
  configuration-only model IDs. Only the provider is void.
- **What it blocks.** Nothing until Phase 2. Phase 1 (ingestion, clustering and embeddings) makes no model
  calls.
- **Open, for the owner, before Phase 2.** One of:
  - OpenRouter's `:free` models under the owner's existing key, behind an allowlist so that nothing
    billable can be called;
  - Google AI Studio's free tier;
  - another free provider;
  - a change to O-11.
- **Configuration.** `owner.json` keeps `github-models` until the owner chooses. Meanwhile every run
  reports DEGRADED rather than pretending.

### DEV-05 · 2026-11-30 · G-08, §14.1 model tiers, D-16 (replaces DEV-04's provider)
- **Decided instead.** Model calls go to **OpenRouter's free models**, whose IDs end in `:free`.
  - **Key.** The owner's OpenRouter key, as the repository secret `OPENROUTER_API_KEY`. Only the workflow
    reads it, and no key ships in the app (G-01).
  - **Guard.** While the daily stop is US$0, configuration validation refuses any model ID without
    `:free`. A paid twin has the same name without the suffix, so this check is what stands between a
    typo and a bill. Raising the stop is the owner's decision, and lifts the check with it.
  - **Models.** `owner.json` names four provisional picks from OpenRouter's public catalogue, which on
    2026-11-30 listed 10 free models out of 472. Free models come and go, and carry their own rate
    limits. Phase 2 measures the picks against the golden set, and adds a probe that checks they still
    exist, before anything relies on them.
  - **What is sent.** Only public news text: headlines, excerpts and the engine's own drafts. Free
    endpoints may log prompts or train on them, so nothing personal is ever sent (G-10).
  - **Unchanged from DEV-04.** The volumes, the budget guard, local embeddings, and model IDs held in
    configuration.
- **Reason.** F-01: GitHub Models is retired. The owner chose this from the options F-01 listed (U-05).
- **Owner told.** In the question that asked for the choice, on 2026-11-30.

### F-02 · 2026-11-30 · The repository is public
- **Found** in Phase 0: the repository's visibility is `public` (0 forks). The plan had assumed a private
  one (DEV-03, PLAN §2).
- **What it means.** Release assets, the `debug-reports` branch, the inbox branch and the workflow logs
  can all be read by anyone. Standard GitHub-hosted Actions minutes are free for public repositories, as
  far as is known, so risk B-03 shrinks.
- **The owner's decision (U-04): stay public, headlines only.**
  - World State stores and publishes only headlines, links, short excerpts and its own summaries.
  - Full article text may be read inside a run, to write and check a summary. It is never written to the
    state file or to a payload.
  - Before a source is switched on, its terms are checked for what may be republished publicly.
  - The inbox branch is public too, so anything the owner sends through it can be read by anyone. Notes
    and the "for you" profile never leave the phone (G-10).
- **What it changes.** DEV-03's reading through a token, PLAN §2's private data release, risk B-03, and
  the billing to-do.

### F-03 · 2026-11-30 · Public crash reports carried the assistant's text
- **Found** while checking what the public repository exposes. 52 of the 678 reports on `debug-reports`,
  from 28 June to 4 July 2026, carried the assistant's tool-call arguments, web searches among them. One
  also carried a conversation. The rest of the scan found no spoken commands, emails, phone numbers or
  coordinates, and only Android's own masked Wi-Fi and MAC values.
- **Why.** A report copied the activity log word for word, and with the verbose log on (the default) that
  log holds chat text and tool arguments. Separately, the voice service wrote what it heard to logcat,
  which reports also copy.
- **The owner's decision (U-03): stay public, and purge.**
  - The branch was replaced by one new commit holding every other report, pushed with a lease on its old
    tip, so no commit on it still holds the 52.
  - GitHub can keep old commits reachable by their SHA until it collects garbage. GitHub Support can be
    asked to clear them:
    https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/removing-sensitive-data-from-a-repository
  - The app no longer sends that text. `ReportRedaction` lets an activity category through word for word
    only when it describes what the app did, and spoken words are no longer logged. `ReportRedactionTest`
    holds both.
- **Not World State's,** but recorded here because it has F-02's cause and was decided in the same
  question.


### F-04 · 2026-12-19 · The public state file kept the model provider's account id
- **Found** while reading why the writer's model refused its requests on 19 Dec. When OpenRouter refuses a
  request, its error ends with the id of the account the request came from. The engine kept the first 300
  characters of such an error as that request's note, and the state file that holds the notes is an asset of
  a public release.
- **What was exposed.** The account's id, in 16 notes of production's state (nine from the model withdrawn on
  16 Dec, seven from 19 Dec) and 19 of staging's, from 16 Dec on. It is an identifier and not a key: nothing
  can be done with it alone. The published payloads (manifest, stories, clusters, ticker) never held it, and
  no key was ever kept: a key is redacted before any text is stored.
- **Fixed forward (`b9e6343`).** Any text the engine keeps from an answer loses an account's id before it is
  cut to length. A run cleans the notes already stored as its first act and rebuilds the file. On copies of
  both real state files the notes come out clean and neither file's bytes hold the id afterwards.
- **What was left, and the owner's word (U-22).** Three daily snapshots on each data release (17, 18 and 19 Dec)
  hold the notes as they were. The owner chose to let them expire: they age out 14 days after they were taken,
  the last on 2 Jan 2027, and nothing is deleted or rewritten.

### F-05 · 2026-12-24 · The terms of GDELT and OpenRouter as they stand, and the Guardian's still unread (SRC-11, G-07)
- **Why now.** SRC-11 and G-07 ask that each service's terms be checked when it is switched on, and recorded
  here. GDELT has been read since 12 Dec and OpenRouter used since 13 Dec, and this file never said what their
  terms allow. The audit of Phases 0 to 2 found that (`AUDIT-phases-0-2.md`, A9).
- **GDELT** (`gdeltproject.org/about.html`, "Terms of Use", read on 2026-12-24). "All datasets released by the
  GDELT Project are available for unlimited and unrestricted use for any academic, commercial, or governmental
  use of any kind without fee." Redistribution in any form is allowed. The one condition: "any use or
  redistribution of the data must include a citation to the GDELT Project and a link to this website".
  - The credit has been in the clusters payload since Phase 1 (`ClusterPayload.ATTRIBUTION`, held by
    `ClusterPayloadTest.aDayOfClustersIsListedTheLargestFirst`), and the News tab shows it under the stories.
- **OpenRouter** (Terms of Service, "Last Updated: August 31, 2026"; Privacy Policy, "Last Updated: December 2,
  2026"; its documentation page on provider logging; all read on 2026-12-24).
  - Each model's provider has its own data practices: "Some Model Providers may use your Inputs and Outputs
    for model training or improvement." The account's privacy settings say whether requests may go to providers
    that train on prompts, with a separate setting for free models. The engine cannot see or change that
    setting. It is the owner's (B7 in the audit).
  - **What the engine sends.** To the gate and the judges: headlines, outlets and dates. To the writer: the
    cluster's headlines and the text of up to three public articles, 6,000 words each at most. Nothing personal,
    no key, and nothing from the phone (G-10).
  - **What follows.** The engine keeps no article text (ETH-16, PIP-17), but a provider may log what it was
    sent. That comes with F-01's free models, and it is now on record.
- **The Guardian.** Its terms page answered 403 to a plain request again on 2026-12-24, and a page that refuses
  is left alone. Its reader stays switched off. Reading the terms and deciding is the owner's (B2).

### DEV-06 · 2026-12-12 · §9.3, §13.2, PIP-07, ARC-05 (Phase 1: clusters, entities, vectors)
- **Clusters come before stories.** §13.2 has no table for §9.3's groups, because there a story row exists
  from the start, and a story needs the writer's output. Phase 1 has no writer, so the groups live in
  `event_cluster` and `cluster_member`. `event_cluster.story_id` is where Phase 2 links a group to its
  story. Each membership records the rule that made it (seed, copy, same event, gray band), the
  similarity, and whether the article counts as an independent source (§9.3 step 5).
- **The gray band without a model.** §9.3 sends a pair between 0.75 and 0.82 to the fast model. Phase 1
  makes no model calls, so such a pair joins only when the two share at least two distinctive named
  entities. Phase 2 can put the model call back without changing anything else.
- **Named entities without a tagger.** The runner has no entity tagger. An entity is a capitalised word
  that is not a plain English word, an acronym, or a code like "G7", and each run of such words. "Plain
  English" comes from the keyboard's own word list (AOSP, Apache-2.0), cut into two lists by
  `tools/worldstate/build_common_words.py`. An entity counts as distinctive only when at most
  max(10, 3%) of the window's texts carry it, each syndicated text once. Distinctiveness decides the
  gray band only; at 0.82 or more any shared entity will do, as §9.3 says.
- **Calibrated on a day of GDELT files (95 files, 3,596 articles).** Asking for a distinctive entity at
  0.82 or more kept 1,701 cluster pairs apart, and fragmented the day's biggest stories most (the
  holiday ceasefire into about eight clusters, the US shutdown vote into seven): a big story's own names
  ("putin", "senate", "ryanair") are the common ones, and 155 copies of one wire story made them more
  so. Of 54 such pairs read, sampled across 0.82–1.0, all 54 were one event. Pairs sharing no entity at
  all stay apart: at 0.997 they include boilerplate such as "Transaction in Own Shares" from different
  companies. In the gray band, the 6 pairs that counting each text once lets through were all one
  event. Re-clustered under these rules, the day's 1,478 clusters became 1,305 and same-event joins rose
  from 176 to 348. The six largest clusters (348, 303, 116, 105, 94 and 90 articles: the ceasefire, the
  Ryanair breach, an executive order, a bill signing, the shutdown vote, Maryland's emergency) are each
  one event, and 40 of 40 joins sampled from the rest are right.
- **Vectors.** `sentence-transformers/all-MiniLM-L6-v2` (Apache-2.0) through ONNX Runtime on the runner,
  from the title and lead as §9.3 says. The vocabulary is bundled in the engine; the 90 MB model is
  downloaded at a pinned revision and checked against its hash. The tokenizer is checked token for token
  against Hugging Face's own on 44 cases, and the vectors against ONNX Runtime in Python.
- **Storage.** SQLite, as DEV-03 decided: enums become CHECK constraints, UUIDs and times are text, and a
  vector is 384 half-precision floats (768 bytes; a cosine changes by under 0.0001). There is no vector
  index: a week of headlines is compared directly.
- **Retention.** Articles that no story uses are kept 14 days (`pipeline.retention_days`), job runs 90
  days (§12.7). The daily clean-up arrives with the `run` command.
- **Reason.** Phase 1 has no writer and no model calls (DEV-05), and the state file is SQLite (DEV-03).
- **Owner told.** In the Phase 1 summary.


### DEV-07 · 2026-12-12 · SRC-01, §9.2 ingest table and query sets (Phase 1: GDELT's own files)
- **Changed.** Discovery reads GDELT's own 15-minute GKG 2.1 files (English) instead of the DOC 2.0
  search API's ArtList mode. They come from the same crawl the API searches. The keyword groups
  (`pipeline.queries`) are matched against each article's headline, because the files carry no article
  text. The files also give GDELT's tone score, which §9.2 lists and the API never returned, so it is
  now stored. Source country is left empty: the files carry none.
- **Reason, measured.** On GitHub's runners the API refused most requests with 429 ("one every 5
  seconds"), although the engine waits 5.5 s between them: 4 of 6 requests, then 15 of 18 tries, then 3
  of 7. The likely cause is that runners share outgoing addresses. Each run stored one or two articles
  in five to six minutes. One GKG file, by contrast, holds 600–670 English articles from about 150
  outlets, every one with a headline. It is 2.7 MB, arrives in 0.3 s and has its MD5 published.
  Matching headlines keeps 2.6% of articles, about 1,500 a day (8 files, 4,795 articles, 929 outlets).
- **Politeness.** Four static files an hour, still with SRC-01's gap and backoff. The newest file is
  checked against its listed size and MD5, and every file against its zip CRC.
- **First staging run (1d51393).** 11 files, 6,649 rows and 232 articles stored in 67 s, against one or
  two articles in five to six minutes before. GDELT's list named the newest file a minute before it
  was served (404 at once), so a 404 on the newest file is now left for the next run, not counted as
  a failure.
- **Headlines.** An outlet name appended to a headline ("… | Somerset County Gazette") is cut off when
  the segment names the outlet's domain, so syndicated copies differ by their text alone. A final
  segment of at most six words that holds a domain name of six letters or more is cut as well ("… |
  Brent & Kilburn Times" on kilburntimes.co.uk). On 4,784 titled rows this cuts 344 headlines; reading
  the 88 cut by the longer-name rule found 87 outlet names and one subtitle lost with its outlet.
  Requiring the name to end the segment would miss 17 real ones ("– The Sun Nigeria").
- **Owner told.** In the Phase 1 summary.

### DEV-08 · 2026-12-13 · §9.5, §14.1, §14.3 (Phase 2: the gate on free models)
- **Changed.** The gate judges clusters in batches: each request carries up to ten clusters, and the model
  returns one verdict for each, by id. §14.1 sends one cluster per call. The verdict fields and the
  include and exclude lists are §14.3's own.
- **Reason.** The free models' allowance is 1,000 requests a day per account (DEV-05), and production
  keeps 700 of them. One request per cluster would spend most of that on the gate alone: GDELT's files
  give about 80 matched articles an hour.
- **What the gate sees.** Each article's outlet, tier, publication time and title. GDELT's files carry no
  leads (DEV-07), so §9.5's "headlines, leads, outlets and dates" is headlines, outlets and dates.
  GDELT's themes are not used yet; they are the first thing to add if the golden set (Chapter 21.2) finds
  the gate short.
- **When.** A cluster is judged once it is an hour old (`pipeline.gate_settle_minutes`) and while it is
  inside the ticker's 72-hour window, newest first, at most twelve requests a run. A cluster that failed
  is judged once more if it has since doubled in size. One that passed is not judged again, because its
  story carries it from then on.
- **Checked in code (§14.13).** Every verdict must name a cluster of its batch, each exactly once, with
  every field typed and every enum known. A batch refused twice is left for the next run. An opinion
  piece never passes.
- **Reversible.** The batch size, settling time and cap are configuration. One cluster per request is a
  setting of 1.

### DEV-09 · 2026-12-13 · §9.6 fetch and ground (fetched text is never stored)
- **Changed.** §9.6 keeps fetched article text for 72 hours (`pipeline.source_text_ttl_hours`). Here it
  lives only in the memory of the run that fetched it. The state file is a public release asset, and full
  text is never stored or published (F-02).
- **What is kept.** Each fetch's outcome, word count and SHA-256, in `source_fetch`. That table has no
  column that could hold text, so the rule is held by the schema itself.
- **Consequence.** A story is fetched, written and verified in one run (P2.4). Checking it again later
  means fetching again.
- **As §9.6 says:**
  - **robots.txt** is read per RFC 9309, once per host per run. Its own group wins over `*`, and the
    longest match decides, with Allow winning a tie. A robots.txt that answers 4xx allows everything; one
    that cannot be read disallows everything.
  - **Choice.** Up to three articles per story (`max_articles_per_story`): highest tier first, one per
    outlet, originals before wire copies, never opinion.
  - **Cap.** Each article is capped at 6,000 words (`max_words_per_article`).
  - **No text.** A page that gives none (refused, not HTML, or under 80 words of main text) leaves the
    story to be written from titles and flagged `limited_source_text`.
- **Reversible** only if the repository becomes private (F-02).

### DEV-10 · 2026-12-13 · §9.7, §14.4, §14.5 (Phase 2: one call writes a story)
- **Changed.** §9.7 makes two calls per story, classify then write. Here one call returns both in one JSON
  object (`prompt.story.v1`), on the main tier with medium reasoning effort.
- **Reason.** The free allowance (DEV-05): production keeps 700 requests a day, the gate uses about a quarter
  of them, and Phase 6's evidence linking will need its share. Two calls per story, with retries, would leave
  no room.
- **How the two halves stay consistent.** The text follows the classification in the same answer: the crawl
  must begin with the label of the role the model chose, and the code rewrites that label when corroboration
  lowers the role.
- **Checked as §9.8 says:**
  - lengths from B.3's `limits`;
  - the §17.1 and §17.3 word lists outside quotes, with "crisis" allowed only beside a formal declaration;
  - every number grounded in the fetched text or the titles, after normalisation, with dates exempt;
  - every named word of the summary found in the sources;
  - quotes found word for word in the source they cite;
  - sensitive stories carrying no cover line or quote.

  One retry carries the reasons. After that the draft is held for the owner (`review_task`), and no story row
  is written, so nothing unverified can be published.
- **Corroboration comes before the model (§9.4):**
  - a cluster on a single Tier 3 source is held without a request;
  - thin sources publish Unconfirmed;
  - a turning point or a tectonic magnitude without two independent sources, one Tier 1 or primary,
    publishes with the secondary role or ESCALATION, and as WAVE.
- **Words.** The model sees at most 2,000 words of each article (`pipeline.prompt_words_per_article`); the
  checks read all of the fetched text.
- **Sector slugs.** The specification names the work fields (§8.6) but gives them no slugs, so the story
  sectors are the names in kebab case (`Vocabulary.SECTORS`). The twentieth field, "student or not currently
  working", describes a reader rather than a story and is left out.
- **Reversible.** Splitting the prompt in two is a prompt change, and the golden set (Chapter 21.2) decides
  it.

### DEV-11 · 2026-12-13 · §9.3 step 4 (Phase 2: one event, one story)
- **Found.** Staging wrote three stories about one event, the Canada–India trade deal. The clustering had left
  its articles in three clusters (150, 3 and 2 articles), because their headlines were worded differently.
  Their centroids stood at cosines of 0.70, 0.75 and 0.80, under §9.3's 0.82, and one pair was under even
  the 0.75 floor of its gray band. A different deal, US–India, stood at 0.51 to 0.60 from all three.
- **Changed.** Before a passed cluster is written, it is compared with the stories of the attach window
  (`attach_window_days`, 7):
  - **Candidates** stand at `pipeline.story_attach_floor` (0.60) or more and share a named word.
  - **At 0.82 or more,** the cluster joins the story outright, by §9.3's own rule.
  - **Between the floor and 0.82,** the fast model decides "the same real-world event, not merely the same
    topic", as §9.3 sends its gray band to a fast model (`prompt.attach.v1`). The candidates are capped at
    five, and an answer must name one of them or none.
- **When a cluster joins a story:**
  - its articles become the story's sources, each independent only if its outlet is new to the story;
  - the story's version increments, as step 4 says;
  - corroboration is counted again (§9.4), so an Unconfirmed story can become confirmed;
  - no model writes anything.
- **When the model cannot be asked,** the cluster is written as its own story, since a duplicate is a
  smaller harm than a lost event.
- **Not yet.** Rewriting a story when new articles add material facts (step 4's last sentence) comes with
  re-tagging (Phase 7).
- **Reversible.** The floor is configuration; setting it to 0.82 restores §9.3's band exactly.
- **Recalibrated the same day: the floor is now 0.50.**
  - Production's first Phase 2 run wrote two stories on that same deal, from two clusters worded
    differently ("seal trade deal, signing in 2027"; "conclude talks to cut tariffs on 95% of trade").
    Their centroids stood at 0.58, under the floor of 0.60, so the second never became a candidate.
  - The different deal (US–India) had stood at 0.51 to 0.60, so the same event and a different one overlap
    there, and no floor can separate them.
  - At 0.50 such pairs reach the fast model, which is asked exactly that question. The shared-name rule
    keeps the candidates few.

### DEV-12 · 2026-12-13 · §21.2, TST-02, TST-03, LLM-10 (Phase 2: golden sets on free models)
- **The gate set.** `worldstate-engine/src/main/resources/worldstate/golden/gate-v1.json` holds 200
  clusters with the reference verdict on each. They are a seeded random sample (seed 20261213) of the 505
  clusters staging's gate had judged by 13 December.
  - Each cluster carries exactly what the gate reads: outlet, tier, time and title of its newest eight
    articles. These are headlines only (F-02).
  - Claude Code drafted the verdicts without seeing the gate's, and wrote its reasoning on the close calls.
  - The owner corrects them on a private review page. The file says `"reviewed": false` until then, and
    every score names the reference it used.
- **Where and when it runs.** Staging only (`golden.run`). It runs once for each pair of prompt version and
  the tier's configured model, so a new pair runs again (TST-03).
  - A run sends at most `golden.requests_per_run` requests (20), inside staging's daily ceiling, and the
    next run carries on.
  - Each answer is kept (`golden_prediction`, migration V7), and is scored against the current reference
    at every run. A corrected reference is therefore rescored without a request.
  - The request is built by the live gate's own function (`GateJob.inputOf`), so the set measures the
    prompt as deployed.
- **Reported.** The run prints a `golden` line, shown as a workflow annotation, and the manifest's
  `pipeline.golden` carries the counts, precision, recall and §21.2's targets (80% and 70%).
- **First reading, before the owner's review.** These were the verdicts staging had already stored for
  the 200 clusters (`prompt.gate.v1`; 442 of its verdicts that day from Muse Ember, 70 from Nemotron
  Ultra). Against the draft they scored precision 0.71 and recall 0.67, both under target.
  - The gate is stricter than the draft on run-ups to a concluded deal, and on the US state cyberattacks.
  - It passes local energy projects and funding pledges that the draft does not.
- **Not yet.**
  - Production does not wait for a golden score before it uses a new prompt version: it calls the branch's
    workflow, so a prompt change reaches it at its next hourly run. The gate only decides which clusters
    are written, and every story still passes §9.8's checks.
  - The story sets (role, system, magnitude, grounding and voice; 100 stories each) follow once
    production has written 100 stories.

### DEV-13 · 2026-12-16 · §9.5, §14.3, §14.4, LLM-10 (Phase 2: the gate judges consequence, U-10)
- **One switch, staging first.** `pipeline.gate_definition`:
  - `"u10"` (in `staging.json`) runs the owner's definition;
  - `"spec-1.0"`, or absent (production), runs the definition of specification 1.0's §9.5, as it stood
    before U-10 amended it;
  - any other value, of any type, is refused as the configuration is read, so a mistyped value can never
    quietly run the wrong definition. A mistyped key is caught by the test that reads both real profiles.
  - The switch selects both the gate prompt and the story prompt. Production moves only when the owner has
    seen the new pass rate and its daily cost, so a prompt change reaches production only after its golden set
    has run (LLM-10).
- **`prompt.gate.v2`** carries the owner's definition, close to the owner's words.
  - Each world-changing verdict names one of five kinds:
    - `CHANGE_NOW`: national acts are here, even when one is also a first;
    - `FIRST_OR_PILOT`: a local or small-scale project or pilot that is the first or an early instance of a
      change that would be large if it spread;
    - `NEW_NORMAL`;
    - `BINDING_COMMITMENT`;
    - `MEASURED_TREND`.
  - A cluster whose main news is none of the five does not pass. The only categories it names as excluded are
    the owner's five (celebrity and entertainment gossip, sports, routine crime, routine market moves,
    rumours), plus opinion. Everything else is left to the consequence test.
  - The answer is refused if a pass names no kind, if a fail names one, or if the kind is unknown.
  - A shipped prompt version never changes, like a shipped migration: its golden answers are kept under its
    name. A change to its text is a new version.
- **Where the kinds are kept.** Migration V8 adds two side tables: `gate_kind` beside each verdict, and
  `golden_detail` beside each golden answer. `golden_detail` holds the answer's kind, when it named one, and
  its reason, which is what a reviewer reads to see why a prompt erred.
  - Side tables, because SQLite's DROP COLUMN does not give back a table's exact CREATE text, and ARC-18
    tests that every step's down restores it.
  - Retention removes a kind with its verdict.
- **`prompt.story.v2`** is v1 plus the gate's kind. The input carries `GATE {kind}` when the verdict named
  one, and the taxonomy gains one rule:
  - `FIRST_OR_PILOT` must be FORESHADOWING, and `NEW_NORMAL` must be WORLD_DETAIL;
  - a draft that breaks the rule is refused, and its one retry is told why;
  - every other kind, and every verdict of the first prompt, leaves the role to the classifier.
  - The gate's reason is not passed on. It was written from headlines alone, and the writer takes its facts
    from the sources.
- **TURNING_POINT and corroboration are not loosened, as the owner asked, and one gap is closed.** §9.4
  held only a primary TURNING_POINT to its sources. A TURNING_POINT proposed as the secondary role is now
  dropped when the sources cannot carry it. This applies under both definitions.
- **Golden sets follow the definition.** The golden runner asks `GateJob.prompt(config)`. In staging it runs
  v2 as a new identity, and keeps each answer's kind and reason. v1's stored answers stay, and can be scored
  against the new labels at no cost.
- **The pass rate is one definition's.** The run's gate line and the console's rate count only the verdicts
  of the definition now running, so the day after a switch never shows a blend of two gates.
- **How it was checked.**
  - The 200 labels were re-drafted by two labelers per batch, who agreed on 198 verdicts.
  - The labelers' brief was wider than the prompt that ships. It called a first or pilot "the first, or an
    early, instance ... a local project or pilot included". It also listed speculation, lifestyle and advice,
    weather, single incidents and press releases as never passing. The owner's own rules exclude those cases
    too, so the labels stand as a draft for the owner to correct.
  - Two reviewers then read the change, one for fidelity to the owner's words and one for correctness.
    Their findings were all fixed before the first push:
    - the first-or-pilot kind narrowed to the owner's scope, with national acts taking precedence;
    - the exclusion list cut back to the owner's five;
    - the switch made strict;
    - tests added that read the request itself, so a job that asks one prompt and records another fails;
    - an end-to-end test of production's story path.
- **Not yet:** a new pass band, the story job's per-run cap, and production's move to v2. The owner decides
  all three, with the numbers in front of them.

### DEV-14 · 2026-12-16 · §9.5, §9.10, §14.3, LLM-10 (Phase 2: gate v3, U-11 points 1 and 3 to 5, and point 2's hold)
- **A third value of the same switch.** `pipeline.gate_definition`:
  - `"u11"` (in `staging.json`) runs the owner's definition as U-11 tightened it;
  - `"u10"` still runs U-10's, and `"spec-1.0"`, or absent (production), runs specification 1.0's;
  - any other value, of any type, is still refused as the configuration is read.
- **`prompt.gate.v3`** is v2 with four changes, each in the owner's words. v1 and v2 are not edited.
  - Something has to have happened. However big its subject, a cluster is not world-changing while nothing
    has happened yet: for example a deal that is nearing, a proposal, an intention, a threat, a warning,
    analysis, an explainer or a press release. None of these passes until the act itself happens.
  - A national act is world-changing only when it changes something. One that keeps the status quo, such as a
    stopgap or an extension, is not.
  - A new normal needs a concrete, observable change (a plant running, lanes painted, a rule in use). "More
    people are doing X" is a trend, and needs measured data.
  - `VALIDATED_FINDING` is a sixth kind: a peer-reviewed or replicated result with broad consequences.
    Modelled estimates and single unreviewed studies are not validated findings. Validated science leaves
    `CHANGE_NOW`.
- **One sentence is the engine's, not the owner's.** U-10 lets a commitment pass on "a date set", and U-11
  rejects "an intention". A signing announced for next week is both. The prompt says: "The binding act must
  itself have happened: an announcement that it will happen is an intention."
  - U-11 is the later word, and it lists "a rule announced" among the clusters it rejects.
  - Two blind labelers, given both sets of the owner's words, read row 033 ("Trump to sign trade deal with
    Vietnam during G20 summit") the same way.
  - It is the owner's to overrule. A prompt cannot be edited once shipped, so that would be v4.
- **What the answer must hold.** Under `u11` every verdict says `not_yet`: true when the cluster would be
  world-changing once the act it reports had happened, and is rejected only because it has not (a deal
  nearing, a ceasefire proposed, a rule announced).
  - Analysis of an act that has happened, a weather warning and a press release are rejected, but they are
    not "not yet".
  - The answer is refused if `not_yet` is missing, or true on a pass. v2's reader refuses the sixth kind,
    which its prompt never lists.
- **The story prompt stays v2.** Its role rule sets a role for a first or pilot and for a new normal, and
  leaves every other kind to the taxonomy, so the sixth kind needs no new text. The story job now picks its
  prompt, and whether it reads the gate's kind, from the definition. Before, it compared prompt objects,
  and would have fallen back to `prompt.story.v1` under any gate prompt but v2.
- **Looking again.** "None of these pass until the act itself happens", and the act's own reports can join
  the cluster that was waiting for it, days later. Until now a rejected cluster was read once more, and only
  if it doubled.
  - Under `u11`, a cluster whose newest verdict is "not yet" is read again when it has gained two articles
    that are not copies since that verdict, and the verdict is six hours old
    (`pipeline.gate_not_yet_hours`).
  - There is no count to run out. The spacing bounds the cost to four readings a day for a cluster that
    keeps growing, and the ticker's 72-hour window ends it.
  - Copies do not count: one headline carried by more stations says nothing new. In the golden set, 26 of
    the 54 clusters with two or more articles hold only copies of one headline.
  - Any other rejection keeps the old rule, under every definition.
- **Counting under `u11`.** Because a cluster can now be read several times, `u11`'s pass rate and its gate
  line count clusters, each by its newest verdict of the day. §9.5's band is a share of clusters. The earlier
  definitions count verdicts, as they always did, so production's numbers are unchanged.
- **Kept, not thrown away (point 2; the owner chose "Hold now, route later").**
  - The owner's rule is said of "a rejected cluster", so every rejected cluster is a candidate, not only
    those marked "not yet". The signed stopgap bill is rejected under point 3, and it bears on any node about
    a shutdown.
  - Every cluster, rejected or not, stays in the state for `pipeline.retention_days` (14). That is what the
    owner was told when choosing.
  - Migration V9 adds `gate_not_yet` beside each verdict and `golden_not_yet` beside each golden answer. A row
    marks an answer that said "not yet". They are side tables, for V8's reason. Retention removes a mark with
    its verdict.
  - Nothing is routed yet: forecast nodes and the evidence step are Phase 6 (U-08). The spec's `evidence`
    table already allows a row with no story. It has no column that names a cluster, which Phase 6 will add.
  - **The prefilter** (`EvidencePrefilter`) is built and tested, and nothing calls it until Phase 6. For a
    cluster it gives at most three nodes, the nearest first: those whose statement stands at 0.55 or more to
    one of the cluster's headlines. It takes the best headline and not the cluster's centre, because one
    headline that states a node's subject is enough.
  - **Where 0.55 comes from.** Production's gate rejected 1,223 clusters on 2026-12-15. They were compared
    with twelve trial statements about that week's storylines, such as "The United States and India sign a
    trade deal" and "Russia and Ukraine observe a ceasefire". 125 clusters (10%) stood at 0.55 or more, 208 at
    0.50 and 79 at 0.60. At 0.55 and above a match was on the statement's subject or next to it; between 0.50
    and 0.55 about half were; below that, few. Against Appendix D's thirteen seed statements none reached
    0.55, which is right: that day's news was not about them. The seeds and the trial statements are test
    fixtures only (U-08).
  - **What it costs a day.** Nothing now. With twelve nodes as close to the news as the trial statements,
    about 125 clusters a day would go to the evidence step. At ten clusters a request that is about 13
    requests a day. Phase 6 is to cap it at one request a run, which is 24 a day. The count grows with the
    number of active nodes and with how near the news they are, so Phase 6 measures it again on real nodes.
  - **What the prefilter cannot do.** It says a cluster is near a node's subject, not that it bears on the
    node: "a landing zone for a Canada-U.S. trade deal" clears 0.55 for a Canada–India node. Whether a
    cluster is evidence is the evidence step's question.
- **The golden file is read more strictly, and only where it is used.** A case's `kind` must be one of the
  gate's and belongs to a world-changing case only, and `not_yet` is true or false and never true of a
  world-changing case. The set's score is still on the verdict alone (§21.2). The run's summary reads the
  bundled file only where golden sets run, so a fault in it can never stop a production run.
- **The labels the set is scored on** (`golden/gate-v1.json`, now `definition: "U-11"`).
  - The owner's five changes stand as given: 026, 027, 039 and 160 are not world-changing, and 174 is. So
    does every other row the owner saw on the review page (39 rows).
  - U-11's rules contradict some labels the owner had not seen. So every row that could pass was labelled
    again: the 62 clusters that the labels, gate v1 or gate v2 pass, plus 30 seeded-random others. Two blind
    labelers worked from the owner's words alone, with no earlier label and no model answer, and Claude Code
    labelled the same rows before reading theirs. The two labelers agreed on 90 of the 92 verdicts.
  - Where all three disagreed with a label the owner had not seen, the label flipped. Seven did, all to not
    world-changing: 019 (a sanctions extension), 061 and 096 (the same stopgap bill), 120 (an order that
    changes nothing lasting), and 033, 059 and 157 (the act has not happened).
  - Four rows where the three split are kept as labelled and listed for the owner: 056 ("US to require"
    export licences), 069 and 074 (the holiday ceasefire "agreed"), and 114. On the first three, both
    labelers said "not yet" with low confidence and Claude Code said the act had happened.
  - 25 of the 200 pass (12.5%).
  - The set carries no "not yet" labels. The labelers marked "not yet" by the form of the news, and the
    prompt that shipped defines it by the act, so their marks would score the wrong question.
  - The labels were committed with the prompt, before any v3 answer existed. `reviewed` stays false until
    the owner has seen the seven flips and ruled on the open rows.
  - Against these labels the stored answers score: gate v1 precision 0.43 and recall 0.64 (37 passes); gate
    v2 precision 0.42 and recall 0.88 (52 passes). Against the owner's five changes alone, v2 scores 0.56
    and 0.91, which is the review's own figure (29 right of 52).
- **How it was checked.**
  - The engine suite is 263 tests. 32 rule-break cases were each seen to fail: 21 before the review and 11 for
    what changed after it.
  - One reviewer read the uncommitted change against the owner's words and for correctness, before the push,
    because a shipped prompt cannot be edited. It raised 13 points and verified 17 things as right, among
    them that v1 and v2 are byte for byte untouched and that production's behaviour is unchanged. What
    changed because of it:
    - the national-acts sentence could be read as "a law passed is a change", which would have passed the
      stopgap bill again; the condition now has a sentence of its own;
    - "not yet" was defined by the form of the news and is now defined by the act;
    - the sixth kind's exclusion read as a rule for every kind, which would have failed the unemployment
      figure the owner passed (083); it now speaks of validated findings only;
    - the commitment sentence above;
    - "about a big subject" and a closed list of eight forms became "however big its subject" and "for
      example";
    - the re-read rule had three readings to spend, counted copies, and could be used up within hours; it is
      now the rule above;
    - the rate and the line counted verdicts, so each re-reading would have added a rejection;
    - this record said the prefilter was built, and it was not yet.
  - Two things have no test that fails without them, and are noted here instead: the story job reading the
    gate's kind by definition (today both of the owner's definitions use the same story prompt), and the
    guard around reading the bundled file.
- **What the set cannot show.** It holds no cluster of the sixth kind: its science headlines are all
  rejected. So this re-score does not measure point 5. And science that is not a published result (a
  demonstration, a mission) no longer has a named place in `CHANGE_NOW`.
- **After a "not yet", the story is the act's** (`StoryJob.actSince`). The review of DEV-15 found a gap here,
  and it is closed. A cluster rejected as "not yet" may pass days later, when the act's own reports join it.
  Its story is then built from the articles that joined after that verdict, not from the whole cluster.
  - It is dated from the first of them. Dated from the lead-up, it ranked as old news, and could fall outside
    the ticker's 72 hours on the day it was written.
  - The story job fetches and reads them. Before, a lead-up report of a higher tier was read first.
  - §9.4 counts them alone, with independence counted among themselves. So an outlet that reported only the
    lead-up does not corroborate the act, and an outlet that reported both is a source of the act.
  - When such a cluster joins a story that is already written (DEV-11), only they become its sources.
  - Where no verdict carries the mark, nothing changes. That is everywhere outside `u11`, production included.
- **Gate v3's score** (staging, 2026-12-16 12:06 UTC; all 200 cases answered by
  `nvidia/nemotron-3.5-super-vl:free`, the model DEV-16 arrived at). It passes 15 of 200, which is 7.5% (95%
  range 4.6 to 12.0%), inside §9.5's band of 5 to 20%.

  | Reading of the labels | Pass | Precision | Recall |
  |---|---|---|---|
  | As committed: the owner's five changes and the seven rule-driven flips | 25 | 0.93 (14 of 15) | 0.56 (14 of 25) |
  | The owner's five changes alone | 32 | 1.00 (15 of 15) | 0.47 (15 of 32) |
  | Open rows 056, 069 and 074 as the two labelers read them | 22 | 0.80 (12 of 15) | 0.55 (12 of 22) |

  - **It meets the precision target (0.80) and misses the recall target (0.70).** Gate v2 on Muse Ember passed
    52 (26%), with precision 0.42 and recall 0.88 against the committed labels.
  - **Its one wrong pass** is 157 (the Justice Department clears a path to exclude migrants from the census), a
    row U-11's rules flipped and the owner has not seen.
  - **Its eleven misses.** Four reports of the cyberattacks on state systems (032, 049, 095, 196), which it
    calls incidents with no lasting change; four measured trends (016, 083, 112, 114), where it finds no
    measured shift; the solar plant (071), which it calls one local project; the export-licence rule (056, an
    open row) and the Canada–India deal (192), both of which it marks "not yet".
  - It marks 45 of its 185 rejections "not yet".
  - ⚠️ **Two things changed at once.** v2 was scored on Muse Ember, which is gone, and v3 on Nemotron 3.5 Super
    VL. So this does not say how much of the fall from 52 passes to 15 is the prompt and how much the model.
    Nemotron Ultra agrees with Super VL on 69 of the 70 cases both answered, so the strictness is at least
    partly these models'.
  - **v2 on v3's model** (staging, 2026-12-16 14:34 UTC: Super VL has answered all 200 cases under
    `prompt.gate.v2`). Against the labels as committed, which pass 25:

    | Prompt and model | Passes of 200 | Precision | Recall |
    |---|---|---|---|
    | v2 on Muse Ember | 52 (26%) | 0.42 (22 of 52) | 0.88 (22 of 25) |
    | v2 on Super VL | 28 (14%) | 0.61 (17 of 28) | 0.68 (17 of 25) |
    | v3 on Super VL | 15 (7.5%) | 0.93 (14 of 15) | 0.56 (14 of 25) |

    - **The model took away most of the passes, and the prompt most of the wrong ones.** The model alone took
      v2 from 52 passes to 28. On one model, v3 passes 14 clusters fewer than v2 and one more.
    - **Ten of those 14 are wrong passes by the labels,** out of v2's eleven on this model: the two stopgap-bill
      clusters (061, 160), the sanctions extension (019), "Trump to sign" (033), the ultimatum (101), two
      clusters about the India–Canada deal that the labels reject (055, 184), an ambassador's comment on the
      ceasefire (180), an executive order for federal workers (120) and a town's optional fee (162). The one
      wrong pass v3 keeps is 157.
    - **Four are passes by the labels:** the unemployment sites offline in seventeen states (049), the
      export-licence rule (056, an open row), the Texas data centres without customers (114, an open row) and
      the Canada–India deal (192). v3 marks 056 and 192 "not yet". It passes one that v2 rejects (021).
    - **Seven misses are this model's under either prompt:** three measured trends (016, 083, 112), three
      reports of the cyberattacks on state systems (032, 095, 196) and the solar plant (071).
    - Against the owner's five changes alone (32 pass), v2 on Super VL scores 0.79 and 0.69, just under both
      targets, with 14% passing. That reading counts the stopgap bill's other clusters, the sanctions extension
      and "Trump to sign" as right passes, which U-11's rules 1 and 3 say they are not.
    - Gate v1 on Super VL stands at 50 of 200 answered (6 passes so far).
  - A shipped prompt never changes, so v3 stays as it is. Raising recall would be a v4, and its text is the
    owner's to steer.
- **Not yet:** routing (Phase 6); the owner's ruling on the open rows and on the commitment sentence; a pass
  band; production's move.

### DEV-15 · 2026-12-16 · §9.3, PIP-06, PIP-07, LLM-10 (Phase 2: one event, one cluster, U-11 point 6)
- **How often one event is split.**
  - Of the 200 golden clusters, about 61 (30%) are a fragment of an event that has another cluster in the same
    sample.
  - Of 100 seeded-random clusters from staging's state of 2026-12-16 (1,147 clusters), 41 are a fragment: one
    of their three nearest clusters reports the same event, by reading the headlines. About ten of those
    calls were close. 68 of the 100 have a neighbour at 0.55 or more, 20 at 0.75 and 6 at 0.82.
  - One event, the India–US trade deal, was a large part of that week's stream, so the figure is high for an
    ordinary week.
- **Why it happens.** Three things.
  - Every article is a headline only (DEV-07), so two reports of one event often stand at 0.4 to 0.75, under
    §9.3's 0.82 and 0.75. Those numbers were written for a title and a lead.
  - The clusterer joins an article to a cluster and never joins two clusters.
  - §9.3 sends its gray band to a fast model, and Phase 1 had none (DEV-06).
- **`ClusterMergeJob`** runs after the cluster job and before the gate, only where `pipeline.cluster_merge` is
  true. That is staging. Production sets nothing, its job says so and touches nothing, and its clusters are
  exactly what the clusterer left.
  1. **Who takes part.** A cluster with no story, seen inside the 72-hour window, that the clusterer still
     holds open (first seen inside PIP-07's seven days). So a merged cluster never outlives those seven days.
  2. **Search.** Each such cluster that is new or has changed is compared, by its newest 32 headlines, with
     every other. Each text is read once: a copy has its original's vector. A link is another cluster holding
     a headline at 0.60 or more to one of its own, within 72 hours.
  3. **Asked.** The cluster's closest link that has no answer goes to the fast model (`prompt.merge.v1`), 10
     pairs a request and at most 6 batches a run (staging: 10, because it runs only on a push). Pairs with a
     cluster the gate has not read go first, then the closest. This is §9.3's own tie-break, asked below 0.75
     as well. For each cluster the model sees how many articles it holds and up to four headlines, each with
     the time it first appeared.
  4. **Nothing merges without an answer.** Two clusters become one only when the model says they report the
     same event. Similarity alone never merges them, however close they stand.
  5. **A "different" stands.** The pair is never asked again and never merged. When two clusters become one, a
     "different" that either held about a third cluster is the survivor's. Within one request, every
     "different" is recorded before any "same" is applied. The cluster that asked may ask about its
     next-closest link, and stops after two such answers until it changes.
- **What "same event" means to the judge.** The owner's three examples: a bill's passage, its signing and an
  analysis of it; several reports that one deal is near; two reports of one ceasefire proposal. A deal between
  two countries is not the deal one of them makes with a third, and a round-up of several stories is not any
  one of them.
  - ⚠️ **One sentence is this engine's reading, not the owner's words:** reports that something is still to
    come are not the same event as the thing once it has happened. So "deal nears" and "deal signed" stay two
    clusters. Gate v3 treats them differently (U-11 points 1 and 2): the first is held as evidence, and the
    second is the act. Kept apart, the act's story is dated from the act, and counts only the outlets that
    reported the act. The owner can rule otherwise, and that would be `prompt.merge.v2`.
- **What a merge does**, in one transaction.
  - The older cluster survives, so an event keeps the identity it was first seen under.
  - The articles move. Independence (§9.3 step 5) is counted again over the whole merged cluster, in the order
    its articles joined, so one outlet or one wire is never two sources. An article keeps the time it joined.
  - The merge is logged: the answer and its reason, and every article that moved or whose independence
    changed, with what it was. So a merge can be taken apart. No tool does that yet.
  - Open review tasks of the absorbed cluster are resolved, and pairs that named it name the survivor. Its
    verdicts, its search row and its own row are deleted.
- **The gate reads a merged cluster again**, whatever its last verdict was, a pass included (`GateJob.due`).
  The story job writes nothing from it before that reading (`StoryJob.waiting`). No verdict given to a part
  stands for the whole. If the gate no longer passes it, a hold that was waiting on that cluster is resolved.
- **Stories are left alone.** A cluster that has a story never merges. Its later fragments reach the story as
  before: each passes the gate, and DEV-11's attach step joins it and counts its sources. Those fragments can
  still merge with each other first.
- **The numbers, and what they rest on.** 160 real cluster pairs from staging were labelled "same event" or
  "different" by two blind labelers and by Claude Code, to the owner's three examples. The labelers agreed on
  159, and all three on 155.
  - By band of the closest pair's cosine: 0.82 and over with no shared name, 11 same and 0 different; 0.75 to
    0.82, 29 and 1; 0.65 to 0.75, 14 and 15; 0.55 to 0.65, 7 and 24. Under 0.60 it was 3 same in 15, so the
    floor is 0.60. The plan said 0.55.
  - The clusters the owner named stand at 0.65 to 0.81 to their nearest sibling.
  - ⚠️ These rest on one state file from one week, in which one story, the India deals, makes 67 of the 113
    "same" pairs. An ordinary week has fewer fragments of one large story, and more events that recur or
    share a template.
- **What the review changed.** Two reviewers read the first version before any push: one for lost or doubled
  rows, one trying to make it join two different events. They found no lost row, and two faults that would
  have joined different events. What is described above is the version after their findings.
  - **No merge without asking.** The first version merged two clusters outright when two of their article
    pairs passed §9.3 step 3 (0.82 and a shared name). The count took every copy of a headline as another
    pair: of the 34 such pairs that had all read as one event, 11 rested on a single pair of headlines. A pair
    the model had called "different" could still be merged that way, and the merge deleted the answer. And
    with the real embedding model, two different events told in one template stand as close as two reports
    of one: "Israel and Hamas agree to ceasefire deal" against "Israel and Hezbollah agree to ceasefire deal"
    at 0.845, and two nights' attacks on Kyiv at 0.92 to 0.96. So that rule is gone. Those pairs are asked
    like any other, which is about three requests a day more at production's volume.
  - **The gate reads the merged cluster.** A cluster merged into a passed one had inherited the pass unread,
    and an unread cluster could end inside a rejected one that the gate would not read again.
  - **Stories are left alone.** A merge into a story's cluster had added sources without a model being asked,
    and could turn a story from unconfirmed to confirmed.
  - **The seven days.** A cluster that kept absorbing never closed. In the reviewers' replay, twelve nights of
    one recurring headline became one cluster spanning 265 hours.
  - **The log** held a count of articles, not which. Migration V10 had not shipped, so it now holds them.
  - **The judge's input** was headlines with no dates, so two nights' attacks could not be told from one
    night's revised toll.
  - **The lead-up sentence.** The first prompt said "a deal's last talks and its conclusion are one event".
    That was this engine's sentence too, and it is now the opposite (above).
  - **A count that never restarted.** A cluster's count of "different" answers was read from the wrong column,
    so a cluster that changed got one more question, not two.
  - **When no model answers,** the job now stops asking, as the story job does. Before, each further batch
    spent a full walk of the model chain ahead of the gate. The gate and the golden jobs now stop the same way.
- **The split check** (`ClusterTest.theEventsTheOwnerNamedEndAsOneClusterEach`). A fixture of 96 real
  headlines with their real vectors is replayed six hours at a time, as the hourly runs met them.
  - The clusterer alone leaves the owner's named clusters as the owner found them: four, four and two.
  - With no model, or with a model that calls every pair different, nothing merges.
  - With a judge that answers from the fixture's own labels, each named event ends as one cluster.
  - **What it shows:** the search reaches every split the owner named, and the job joins exactly what its
    judge calls one event. **What it cannot show:** whether `prompt.merge.v1` on a real model answers
    rightly. That is the golden set's job.
  - One limit it shows: the Delaware senators' cluster (096) stands at 0.598 to the shutdown bill, just
    under the floor, and stays apart.
- **The judge's golden set** (`golden/merge-v1.json`): 153 pairs, 111 of them one event. Staging runs it like
  the gate's set. Each case holds what the judge reads: each cluster's size, its headlines and their times.
  - It is the 160 pairs less seven. Five are the pairs the three labellers split on. Two are pairs whose
    label the prompt's own rules contradict: p033, a deal's lead-up against its conclusion, which the
    labelers' brief called one event; and p007, a deal against a round-up that mentions it.
  - The targets are this engine's, not the specification's: precision 0.95 on "same", because a wrong merge
    puts two events in one cluster until someone takes it apart; recall 0.70.
  - ⚠️ **What it cannot show.** It holds 42 "different" pairs, only 3 of them at 0.75 or more, and none of
    two events told in one template. A judge can meet 0.95 here and still join such pairs. Before production
    merges, a second week's pairs should be labelled blind, with more "different" pairs at high similarity.
- **Migration V10:** `cluster_pair`, `cluster_search`, `cluster_merge` and `cluster_merge_member`. Retention
  removes pairs whose clusters are gone, and merge-log rows with their articles after 90 days.
- **Cost, in requests a day at production's volume.** Production's state of 2026-12-16 (4,090 clusters) holds
  about 0.52 askable pairs a cluster at the 0.60 floor. At about 1,500 new clusters a day that is about 780
  pairs, so about 80 requests at ten pairs each, and about 100 with the follow-up questions. The cap is 144
  batches (6 a run). A batch was first 20 pairs. Staging's first run asked one such batch, and both models
  that answer spent their whole budget thinking and returned nothing (DEV-16), so a batch is 10.
  Each merge also costs the gate one more reading of the merged cluster, a tenth of a request, and the gate
  reads correspondingly fewer clusters.
- **Limits.**
  - Two reports more than 72 hours apart are never joined here, and a closest pair under 0.60 is not asked
    about.
  - A cluster with a story is not merged. So an event that already has its story still reaches the gate as
    several clusters.
  - The clusterer itself still joins a recurring headline inside its seven days: in the reviewers' replay, the
    nightly attacks went into one cluster at 0.92 to 0.96. That is §9.3 step 3 as written, unchanged here.
  - Nothing takes a merge apart yet. The log holds what a tool would need.
- **The first merges** (staging, 2026-12-16 11:03 to 11:13 UTC, on Nemotron 3.5 Super VL). The judge was
  asked about 59 pairs, the closest first. It said "same" to 53 and "different" to 6.
  - All 53 merges were read. 51 join reports of one event, or an event with its reactions and explanations.
    Two are arguable: a report that the United States signed deals with both India and Vietnam went into the
    India deal's cluster. None joins two plainly different events.
  - The six it kept apart are right, and two of them are the case the review feared: one template about two
    cities ("Chicago minimum wage workers unable to make rent" against the same headline for Milwaukee, at
    0.843; and the Twin Cities against Detroit, at 0.817).
  - The largest merged cluster holds 123 articles: Ohio's first measles death in decades, most of them copies.
- **The judge's score** (staging, 2026-12-16 13:18 UTC; all 153 pairs answered by Nemotron 3.5 Super VL):
  precision 0.99 on "same" (101 of 102) and recall 0.91 (101 of 111). Both targets are met (0.95 and 0.70).
  The 95% ranges are 0.947 to 0.998 and 0.84 to 0.95, so on this many pairs precision could sit just under its
  target.
  - **Its one wrong "same"** is p141: a round-up ("Lawmakers race to avert government shutdown, 2028
    presidential race starts to take shape") joined to the cluster of the shutdown averted. The prompt calls
    that pair different twice over, as a lead-up and as a round-up.
  - **Its ten misses** are pairs it kept apart: four about the airlines' data breaches, where one cluster of
    156 articles holds several airlines, and six single pairs. A miss leaves a split as it was.
  - It agrees with the labels on 86 of the 93 pairs at 0.75 or more, and on 56 of the 60 below that.
  - In the set, the labels call 97% of the pairs at 0.75 or more one event, 48% of those from 0.65 to 0.75
    and 29% of those from 0.60 to 0.65. The set was drawn by level, so these are not rates of all pairs.
  - The limit above stands: 42 "different" pairs, 3 of them at 0.75 or more.
- **The merges so far** (three staging runs, to 14:02 UTC). The judge has answered 178 pairs: "same" to 153
  and "different" to 25.
  - All 153 merges were read. 145 join reports of one event, or an event with its reactions and explanations.
    Eight are arguable: a report of two deals signed together joined to one deal's cluster (twice), a forecast
    joined to the storm damage before it, a day's war digest joined to the story its headline leads with, a
    headline about two things joined to one of them, the second day of the attacks on states' unemployment
    systems joined to the first, and two statements about the India–United States deal joined to other
    people's statements about it. None joins two plainly different events.
  - Of the 25 "different" answers, one looks wrong (two headlines of one Central Florida forecast) and about
    six are arguable. A wrong "different" leaves a split as it was. Three are the case the review feared, one
    headline pattern about two places: Chicago and Milwaukee (0.843), the Twin Cities and Detroit (0.817), and
    Sioux Falls and Sioux City (0.82).
  - The gate's re-read works on real clusters: it passed the India–United States deal's cluster at its third
    reading, after ten merges. That cluster is now the largest, at 127 articles: the deal with its reactions,
    explanations and sector reports. It stops growing only when it has a story.
- **The live check by two blind labelers** (2026-12-16; one workflow, two agents, 286k tokens). The 178 pairs
  the judge had answered were rebuilt as they stood when it was asked, mixed with 61 pairs of the golden set
  as controls, and labelled by two labelers who saw no answer, no similarity and no earlier reading. They
  worked from the owner's words on point 6 and the headlines of the ten clusters the owner named.
  - **Each called all 153 merges one event** (95% range 0.976 to 1.00). That replaces my own reading above,
    which the rule on labels says could not stand alone, because I wrote the prompt.
  - **Of the 25 pairs the judge kept apart,** both call 11 different, they split on 2, and both call 12 one
    event: reactions, round-ups and sub-stories of an event that the judge would not join to it. The judge
    errs on the side that leaves a split as it was.
  - The 11 include three pairs of one kind of story about two places: Chicago and Milwaukee, Sioux Falls and
    Sioux City, Kansas and Mississippi. On a fourth, the Twin Cities and Detroit, one labeler said "same"
    with low confidence. The judge kept all four apart.
  - **Controls.** Against the golden labels the labelers call 38 and 39 of the 42 "different" pairs
    different, and 19 of 19 "same" pairs the same. The two agree with each other on 232 of the 239.
  - **Both read a lead-up and its outcome as one event,** as the owner's India–Canada example does: 046 and
    048 report the deal coming, 055 and 184 the deal. Both also call the golden set's p141 one event, where
    the judge's "same" had been counted as its one wrong answer. U-12 settles it: one cluster.
  - **Limit.** Every live answer is about a pair at 0.77 or more. Below that only the golden set speaks.
  - The 176 pairs on which both labelers agree become a second golden set (U-12).
- ⚠️ **The split rate after merging is not measured, and staging as it runs cannot measure it.**
  - Staging runs only when something is pushed, and each run takes in three hours of news. That brought 146,
    150 and 151 new pairs in the three runs counted. The judge answered 59, 54 and 65 in its ten minutes, at
    about eight seconds a pair. So the queue grows: 733 pairs waiting, then 802, 875 and 936.
  - The judge is asked about the closest pairs first, so every answer so far is about a pair at 0.75 or
    more. 794 of the 936 waiting pairs stand below that, which is where the owner's shutdown-bill clusters
    stand (0.50 to 0.74). The judge has met such pairs only in its golden set.
  - **The 41 split clusters of the sample read before merging,** traced through the merge log: 3 have been
    merged; 15 wait for the judge; 13 were already too old when merging began (last seen more than 72 hours
    before); 7 have a story, which the rule never merges; 3 have no question waiting.
  - Of those last three, one stands under the floor (0.59), one has a partner that is too old, and one showed
    a fault, below.
  - **An estimate, not a measurement.** Of the 55 sampled clusters young enough to take part, 28 were
    fragments. If the judge reached every waiting pair and found nine in ten, about 12 would stay fragments
    (22%): the 7 with a story, 3 with no question and about 2 misses. Four of the 7 already share their
    story with other clusters through DEV-11, so a reader sees one story for them.
  - **The real number needs runs that keep pace with the news,** which is production's chain. Turning the
    merge on there is the owner's decision, with production's move.
- **A fault the trace found, fixed.** A sampled cluster of the India–United States deal had three neighbours
  at 0.77 to 0.81 and no question waiting. Its question about the closest was dropped when that cluster got a
  story, and a cluster is searched again only when it changes or hears "different". So it never asked about
  its next-closest, which can still merge. Now a question dropped unanswered sends the cluster that asked it
  back to the search, and its count of "different" answers stays as it was
  (`ClusterMergeTest.aClusterWhoseQuestionWasDroppedAsksAboutItsNextClosest`). Staging's last run dropped 4
  questions of 58.
  - Two more of the same kind, fixed with it (DEV-17). When two clusters merge and both had a row with one third
    cluster, one row is kept: if the third cluster had asked the question that goes, the row kept becomes its
    question, or, where a "different" is kept, it is searched again. And a question that waits out the 72 hours
    unanswered sends its cluster back to the search, as a dropped one does. The reviewer found that third case.
- **Cost, measured.** About 50 new pairs for each hour of news at today's volume: about 1,200 a day and about
  120 requests, a little over the estimate above. In time, on the free model that answers, that is about eight
  minutes of each production run. A production run would bring 60 to 85 new pairs against a cap of 60, so the
  furthest pairs would wait longest and some would never be asked. Those are the pairs least often one event.
- **Not yet:** the split rate after merging and the 100-cluster spot-check, for the reason above; a second
  week's pairs labelled blind before production merges.

### DEV-16 · 2026-12-16 · G-08, §14.1, LLM-10 (the free models: one withdrawn, two busy, and who answers a golden set)
- **What happened.** On 2026-12-16, between 07:50 and 08:28 UTC, OpenRouter withdrew the fast model,
  `meta/muse-ember-1.1:free`, from its free catalogue. It answers 404: "This model is unavailable for free."
  Every request still went to it first. It then fell through, past Gemma (429 on every try since
  2026-12-13), to Nemotron Ultra, which answers at about two minutes a request.
- **What it cost.** Production's gate spent 13 requests on 5 batches, and its health read DEGRADED. Staging's
  golden run under `prompt.gate.v3` stopped at 60 of 200 answers.
- **The engine now.**
  - A model that answers 404 is not asked again in that job. The next job asks it once more, so a model that
    comes back is used again.
  - A golden set is answered only by the model its run is named for (`ModelClient.askOnly`). Before, when the
    configured model was busy, the fallback's answers were filed under the configured model's name. Staging
    holds two such runs of `prompt.gate.v3`, named for Muse Ember and for GLM-5.3: every answer in them (60
    and 70) is Nemotron Ultra's. They stay in staging's state under those names and score neither model.
- **The models now.**
  - Production (`owner.json`): the fast tier names `nvidia/nemotron-3-ultra-550b-a55b:free`, the one free
    model that answers this account today. It had been answering every request as the fallback anyway. It is
    slow: about five gate batches an hour, and fewer stories written each run.
  - Staging tries a replacement first (`staging.json`). `z-ai/glm-5.3:free` answered 429 ("temporarily
    rate-limited upstream") on every try of a whole run. `nvidia/nemotron-3.5-super-vl:free` is tried next:
    it has JSON output, the same provider serves it as serves the model that answers, and it is smaller.
  - Production moves to a trial model only after staging has measured it on the gate's golden set.
- **Staging's ceiling** moves from 150 to 250 requests a day, inside the account's 1,000 with production's
  700. A run that also merges clusters and runs the merge judge's set needs about 60.
- **The workflow's limit** moves from 45 to 90 minutes. On the slow model each model job runs to its own
  limit and a little past it, and a run killed by the workflow saves no state.
- **Whose decision.** Every model here is free (O-11), and the tiers have been this engine's choice since
  DEV-05. The owner is told, not asked.
- **The second trial answers** (staging's run of 10:10 UTC on `7a8ca23`). `nvidia/nemotron-3.5-super-vl:free`
  answered every one of its 25 requests, in about a minute each against about two for Nemotron Ultra. On
  the 70 golden cases both have answered under `prompt.gate.v3`, the two agree on 69.
- **But these models think a great deal, and the budgets were not theirs.** A gate batch of ten clusters took
  Super VL about 5,300 tokens of its 6,000, and Nemotron Ultra about 3,900. Where the thinking alone reached
  the budget, the answer came back as a 200 with nothing in it. The engine read that as "no answer" and
  moved to the next model, which did the same. The merge judge's first batch (20 pairs in 4,000 tokens)
  failed that way on both models, so nothing merged, and the judge's golden set has no answers yet.
- **So, in the engine:**
  - An empty answer from a model that used its whole budget is a cut-off answer. The same model is asked
    once more with twice the room, as it already was for an answer cut off part-way.
  - Every request gets its prompt's budget times `models.token_budget_factor`, up to 16,000 tokens.
    `owner.json` sets 2. How much a model thinks belongs to the model, so the room is configuration, and no
    prompt version changes. Free requests are counted, not their tokens, so the room costs nothing.
  - The merge asks about 10 pairs a request, as the gate reads 10 clusters (DEV-15).
  - Each golden set may run 20 minutes, not 10, and the workflow's limit is 120 minutes.
- **Gate v3 is scored on Super VL** (DEV-14): precision 0.93, recall 0.56, 15 passes of 200.
- **Earlier prompts are scored again.** Gate v1 and v2 had been scored only on Muse Ember, so with it they lost
  their only score, and production's own gate (v1) runs unmeasured on Nemotron Ultra. `golden.also_definitions`
  on staging names `"u10"` and `"spec-1.0"`: the gate's set is run under v2 and then v1 on Super VL, after the
  deployed prompt, inside the same allowance of batches a run. That gives the three prompts on one model.
- **The gate's time limit is 15 minutes, not 8.** At 65 to 85 seconds a batch, production's gate read 60 of
  93 due clusters in its run of 11:08 UTC. What the gate does not read inside the ticker's window is never
  read.
- **Production's cycle is longer than an hour.** The chain's 55-minute timer starts when a run ends (U-09).
  Runs took about 5 minutes on Muse Ember and take 20 to 25 on Nemotron Ultra, so production now starts about
  every 75 to 80 minutes. The timer is a setting of the `world-state-hourly2` environment, which is the
  owner's to change.
- **Staging's ceiling is 300 requests a day.** Production has never used more than 450 of its 700.
- **Which model production should run is not settled.** Super VL is quicker (about 65 seconds a gate batch on
  staging, against 110 to 150 for Nemotron Ultra under the same prompt). But in one run it thought through
  16,000 tokens and returned nothing on one gate batch and two story drafts. Nemotron Ultra is steadier. The
  two agree on 69 of 70 golden cases. Production stays on Nemotron Ultra until v1 has its score on both.
- **Production lost its only model for two runs** (2026-12-16, 12:27 and 13:29 UTC). Nemotron Ultra gave no
  answer at all: nothing came back, four tries a run, each costing a minute or more. Gemma answered 429 as
  ever. So after the run that ended at 11:32 the gate read nothing and no story was written. Each run still
  read OK, because a batch left for the next run is not a failed job. Staging, on Super VL, answered
  throughout.
- **So the tiers changed** (`owner.json`), ahead of v1's score, which the entry above had made the condition.
  - The fast tier names Super VL. It has answered on staging since 10:10 UTC, it is scored on the gate's
    golden set under v3, and it agrees with Nemotron Ultra on 69 of the 70 cases both answered.
  - The main tier, which writes stories, names Nemotron Ultra. On staging each wrote a valid story from 3 of
    8 drafts, Ultra in fewer than half the tokens.
  - Each stands behind the other, because every chain goes on to the other tiers' models
    (`ConfigTest.everyTierHasASecondModelBehindIt`).
  - Gemma is named nowhere: it has answered 429 on every try since 2026-12-13.
  - Staging names no model of its own now. A new model is still tried there first.
- **A model that gives no answer twice running is asked last for the rest of its job,** as a busy one is. Once
  is a dropped connection, and must not leave the rest of a job to the slower model (DEV-17). The record of such
  a request, and the reason a run prints, now name the kind of failure (a timeout, a broken connection) and
  never the failure's own words, which may quote the request. The two runs above recorded only "did not
  answer", so which it was is not known.
- **A run now says what its own model requests came to** (`ModelAnswers`, DEV-17), so a run in which no model
  answers reads DEGRADED. Production's gate is v3 since U-12, which is scored on Super VL.
- **Gate v2's score on Super VL is complete** (DEV-14): 28 of 200 pass, precision 0.61, recall 0.68. v1 stands
  at 50 of 200.
- **Not yet:** the rest of v1's score on Super VL.


### DEV-17 · 2026-12-16 · U-12, §9.5, §9.3, ARC-13 (production moves to gate v3; the review before merging; gate v4 drafted)
- **What the owner chose** is U-12. This section is what was built, what the one review found, and what waits.
- **Production's gate is `prompt.gate.v3`** (`production.json`: `pipeline.gate_definition` `"u11"`), with
  `prompt.story.v2`.
- **A pass counts only when the deployed gate gave it.** On the day of the move production held 645 clusters
  that the first gate had passed and nobody had written up. Without a rule they would have gone on becoming
  stories for three days.
  - `StoryJob.waiting` takes a cluster only when its newest verdict is a pass from the deployed prompt.
  - `GateJob.due` reads again a cluster with no story whose pass came from another prompt. Those come after
    everything else that is due, so they never take a run's places from news the gate has not read. The run
    counts them apart (`earlier_passes_due`).
  - A cluster that failed is read once more when it has doubled. The deployed gate gives that reading once,
    whatever an earlier prompt had said, so an earlier pass it rejects at one article is not closed for good.
  - The day's pass rate leaves the re-read earlier passes out. They pass far more often than news does, because
    an earlier gate chose them, and §9.5's band is about the clusters the gate meets.
  - A story already written stands and leaves with the 72-hour window. A cluster another prompt rejected is not
    read again on that account.
  - ⚠️ **Moving back is not the reverse.** A cluster the first gate passed and v3 then rejected has a rejection
    as its newest verdict. Back under the first gate it is not read again, and a hold it had is already
    resolved. "Not yet" marks stay in the state and still decide which reports a later story is built from.
- **On a copy of production's state** (18:58 UTC, clock at 20:00), the final code: the gate prompt is v3 and
  the story prompt v2. 785 clusters are due: 645 earlier passes, 50 never read, and 90 that the first gate had
  rejected more than once and that have doubled since it last read them. The 120 the gate would take first hold
  no earlier pass. No story is waiting.
  - The 90 are the one-off cost of the doubled-reading fix below: the deployed gate has given none of them its
    own reading. A run reads up to 120 clusters and about 80 to 115 new ones are due each run, so they are read
    within a few runs, and the earlier passes after them.
- **The review** (one workflow, one reviewer, 416k tokens, with its own probes). What it found, and what became
  of each finding:
  1. **Blocker for merging under "one cluster".** After a lead-up cluster joins its outcome, the story counts
     only the act's reports in one order of events: the lead-up cluster survives, it carries a "not yet" mark,
     and every report of the act joined after that mark. In every other order the lead-up's reports corroborate
     the act, are the articles fetched for the story, and date it: when the first gate read the lead-up (it
     gives no mark), when the two merge before the gate reads either, when the outcome's cluster is the older,
     and when the gate re-reads the lead-up after the outcome's cluster formed. One time for a whole cluster
     cannot say which articles report the act. **So `prompt.merge.v2` and production's merging are held.** The
     guard: record the lead-up's articles one by one, from the gate's "not yet" and from the judge naming the
     lead-up side of a pair, and build the story from the others.
  2. Earlier passes were read in among the news, by when they were last seen. Fixed (above).
  3. After a "not yet", a hold never held: the task recorded the number of the act's reports, and the next run
     compared it with the whole cluster's, so the cluster read as grown and was held again every run. It was in
     production, asleep until v3 gave production its first marks. Fixed: a hold records the whole cluster.
  4. The second golden set of the merge judge cannot show what its note let a reader assume: with 11
     "different" pairs, a judge that joins everything scores 0.94 precision. To be said in the note when the set
     ships with v2, and p141 leaves the first set, as p007 did: its lead-up side is a headline about two things.
  5. A question that ages out stranded its cluster. Fixed (DEV-15).
  6. The doubled reading counted every prompt's verdicts. Fixed (above).
  7. The run's own finding had three gaps. Fixed, below.
  8. Moving back is not the reverse. Recorded (above).
  9. One request without an answer put the tier's own model behind the slower one for the rest of the job.
     Fixed: two running (DEV-16).
  10. What production's merging will and will not show in three days. The queue will not empty: a run brings 60
      to 85 new pairs against a cap of 60, and pairs of two clusters the gate has read wait longest, which is
      where the owner's shutdown-bill clusters stand. The gate has no room to spare for a longer run. To settle
      before production merges: the requests a run for the merge and the gate, inside the ceiling of 700.
  11. Two effects of the first days, neither a fault. The day's rate would have read above the band while
      earlier passes were re-read (fixed, above). And a story the first gate wrote from a proposal stays a story
      a later cluster can join (DEV-11), so an act v3 passes may appear only as new sources on a "deal nears"
      story. Left as it is; said in the first day's report.
  12. A "different" given under the first merge prompt stands under the second. To settle with v2: on staging,
      such pairs are asked once more.
  - **Found sound,** by reading and by its probes: 870 random merges lost or doubled no row and dropped no
    "different"; nothing merges without a "same"; both of today's merge fixes; the seven days; the gate reads
    every merged cluster before a story is written from it; no story from a pass the deployed gate did not give;
    nothing is read again without end; the configuration's layers; the run's finding and its timing.
  - **`prompt.merge.v2`'s text,** read against the owner's words: "the lead-up to a thing" is wider than "a
    report that something is coming", and with the first version's sentence gone nothing said that a thing
    coming is not a different thing that happened. The wording it proposed is adopted for v2. One point is the
    owner's: whether an outcome that went the other way (talks that ended without a deal) is the same event.
- **A run says what its own model requests came to** (`ModelAnswers` in `Probes.kt`, one more finding in the
  manifest). Requests sent and none answered is UNREACHABLE. Answers that all failed their checks, and a day's
  ceiling used up before the run could ask, are REFUSED. Each makes the run DEGRADED. A run with no reason to
  ask says nothing.
- **Gate v4** (staging only; not yet run).
  - **Fresh clusters, labelled first.** 100 clusters of production's last two days (seed 20261216): 50 at random
    and 50 from those a gate had passed. Two blind labelers agree on 96: 28 pass and 68 do not. In the random
    half 11 of 50 pass. The four they split on are three explainers of a concluded deal and one date set under a
    law.
  - **The draft was read against the owner's words** before any code (one reviewer, in the same workflow as the
    labelers, 347k tokens). It stopped one example that had no words of the owner's behind it and read like a
    market move ("an index at a record low"), and narrowed the other three passages to what the owner said.
  - **What v4 adds to v3,** each from a ruling of the owner's: several states' public systems going offline at
    once is a crisis; a solar plant that is now running is a concrete change, and construction just starting is
    not; a figure backed by data is measured data, and the figure must itself show the shift.
  - **What v4 leaves alone,** because only the owner can say: a rule the state is "to require" (056), a deal the
    parties "strike" before signing (192), and a measure of a social condition at a record low (112).
- **Workflows this arc:** 2.89 million tokens in six runs. The two after U-12 are the ones its options named.
- **Tests:** the engine suite is 327. Each rule of this change was broken once and its test seen to fail: 29
  cases, three of them for the two labelled sets added with it (`gate-fresh-v1.json`, `merge-live-v1.json`),
  which no job runs yet.

### DEV-18 · 2026-12-16 · U-12, §9.5, §21.2, LLM-10 (gate v4 as a candidate: in the engine, scored on staging, gating nowhere)
- **What it is.** `prompt.gate.v4` is `prompt.gate.v3` with three passages added and nothing else changed. Each
  is a ruling the owner gave while reviewing the first golden set (U-11):
  - several states' public systems going offline at once is a crisis (174 and 049);
  - a solar plant that is now running is a concrete change, and construction just starting is not (071, 153);
  - a figure backed by data is measured data, and the figure must itself show the shift (083).
  A test takes the three passages out again and gets v3 back word for word. The draft, its reader's changes and
  what it leaves to the owner are in `docs/world-state/drafts/prompt-gate-v4.md`.
- **A candidate, not a deployment.** Its definition is named `"u12"` (`GateDefinition`), and no environment
  gates by it. Staging's live gate stays `"u11"`, the same as production's, and `golden.also_definitions` names
  `"u12"`, so staging's golden job scores v4 beside v3. A test reads both real profiles and fails if either
  gates by the candidate.
  - Why staging's live gate does not move yet: under DEV-17's rule a move sends every waiting v3 pass back
    through the gate, and staging is where the merge's lead-up guard has to be tried against the gate
    production runs. If v4's scores hold, staging gates by it for a day so that its live passes can be read,
    and then the owner is asked.
- **Two sets, the fresh one first.** `GoldenGateJob` now runs `gate-fresh-v1` (96 clusters, labelled blind and
  committed in `16368f8`, before v4's text was in the engine) and then `gate-v1` (200). Each set is finished
  under the deployed definition and then the candidate before the next set begins, inside one allowance of 20
  requests a run. So one staging run answers the fresh set under both prompts, and the next takes v4 through
  the 200.
- **How to read the scores.** Each of v4's examples comes from a row of the first set, so its score there is
  partly its own echo. The fresh set is the evidence: 28 of its 96 clusters pass by the labels, and 11 of the 49
  in its random half. Recall over the whole fresh set is recall among what the first gate liked, because half
  the set was drawn from that gate's passes; the random half is the check. §21.2's targets stay 0.80 and 0.70.
- **`golden.also_definitions` no longer names `"u10"` and `"spec-1.0"`.** Gate v2's score on Nemotron 3.5 Super
  VL is complete and recorded (28 of 200 pass, precision 0.61, recall 0.68). Gate v1 was left at 50 of 200
  answered when production moved off it. Their answers stay in staging's state.
- **Every shipped gate prompt is pinned by the digest of its text** (`GateTest`), as the merge prompt is: v1 to
  v4. A change to any of them now fails a test, which the rule "a shipped prompt version never changes" had
  rested on review alone.
- **Production moves to v4 only on the owner's word** (U-12).
- **The run's finding on its model requests had one more gap, which staging showed within minutes** (DEV-17's
  `ModelAnswers`). Staging's run on the push of 20:23 UTC sent six requests for the merge and reached its day's
  ceiling of 300 with them; the gate then gated nothing, and the run read "5 of this run's 6 model requests gave
  an answer that could be used" and OK. The finding counted a ceiling used up before the run, not one reached
  during it. Now the run that reaches the ceiling reads REFUSED, and so DEGRADED, and says that nothing more is
  asked until 00:00 UTC.
  - So staging answers no golden case until then: its ceiling for 2026-12-16 is used up. Gate v4's scores need
    two staging runs after 00:00 UTC.
- **Tests:** the engine suite is 329. 14 rule breaks were each seen to fail: 12 for the candidate and the two
  sets, 2 for the ceiling.

### DEV-19 · 2026-12-17 · §9.3 step 4, PIP-07, DAT-05, §14.13, §9.8 (a story is re-written when the act arrives; a fault of form does not lose a story)
- **What the owner chose** is U-13's first answer: "Rewrite the old story". The specification already asks for
  it. §9.3 step 4: "If the new article adds material facts, the story is re-written (§9.7) and any tag change
  goes through a tag event." PIP-07: "Developing stories attach within 7 days and re-write on material change."
  The engine had built the attach (DEV-11) and never the re-write.
- **When a story is due** (`StoryRewrite.due`). Its text rests on no pass of a gate that requires the act: it
  was written under an earlier gate, and has no `story_act` row. And such a gate has since passed one of its
  clusters. "Something has to have happened" is that gate's rule (U-11), so its pass is the material fact.
  Under a definition that does not require the act nothing is re-written: there a lead-up is a story in its own
  right.
- **From what** (`StoryRewrite.reports`). The reports the story has not read: the articles that joined those
  clusters after the story was written and, where the gate had called a cluster "not yet", after that verdict.
  They become the story's sources, its date and §9.4's count. What it rested on before stops counting, because
  an outlet that reported only that something was coming does not corroborate that it happened (U-11).
  Independence is counted among those reports alone, across the story's clusters.
- **How.** The same writer and every check of a new story, saved over the same story: its id, storyline and
  first publication stand, and its version goes up. A single Tier 3 report re-writes nothing (§9.4). A story
  whose first report of the act lies outside the ticker's window is left as it is: nobody would see it.
- **Nothing is lost.** `story_revision` keeps the text and sources each re-write replaces. Every tag a re-write
  changes (primary and secondary role, magnitude, system) writes a `tag_event` with the reports as evidence
  (DAT-05). The table is the specification's; Phase 4's tag history will read it.
- **Once, and bounded.** A re-written story rests on the act and is not due again. A run re-writes two stories
  at most, those with the newest reports first, before it takes up waiting clusters. A re-write the checks
  refuse twice leaves the story as it was; it is tried at three runs, and again when further reports arrive.
- **On a copy of production's state** (17 Dec, 00:37 UTC): 69 stories, of which one rests on an act (the first
  story gate v3 produced). Four are due: both India–EU stories (two reports each so far, so they will read
  Unconfirmed until more attach), "Trump to sign Vietnam trade deal at Miami G20 summit" (nine reports) and "UK
  says Russia behind June cyberattack on energy sector" (55 reports since it was written, among them the
  sanctions). The step runs up and down on that file.
- **What it does not cover.**
  - Reports of the act that join the story's own first cluster. That cluster is not read again once it has a
    story, so no gate passes it for the act. 35 of production's 68 older stories had gained two or more articles
    in their own cluster since they were written. They leave the ticker within 72 hours of their first report.
  - A story of the first gate that was already about the act is re-written too when a later cluster attaches:
    the engine cannot tell it from a lead-up. It costs a request and gives the story newer sources.
  - PIP-07's wider "material change": a later development of an act already written up. That needs a model's
    judgement at attach time, so a new attach prompt version with its own labels. Not built.
  - Two stories of the first gate on one event stay two stories. Both India–EU stories will say it was signed.
- **A fault of form does not lose a story.** This part is a deviation from §14.13, which the owner approved
  with the plan (U-13). §14.13: "One retry, with the validation errors appended to the request. A second failure
  routes the item to its fallback: HOLD for stories." The engine took a held cluster up again only when it had
  grown.
  - Why: since production's models were fixed (16 Dec, 14:30 UTC) the writer's drafts passed the checks 5 times
    in 12 under the first story prompt and once in 8 under the second. Of the holds that followed, most were of
    form: a crawl of 91 characters against 90, one of 105, a quote over 14 words. One held cluster was
    "Cyberattacks hit more states, disrupting key services", which is the owner's own example of a crisis.
    Under gate v3 few clusters pass, and a small cluster that has had all its reports never grows.
  - On the retry, a fault in a part §9.7 calls optional, the quote or the cover line, drops that part, and the
    story publishes without it (`StoryJob.read`, `dropOptional`). The first draft is still refused with the
    fault listed, so the retry can mend it.
  - A draft refused twice for form alone, meaning a length or a count from §9.8's "Lengths" row, is held as
    §14.13 says and stays in the console's queue. It is tried again at the next three runs
    (`StoryJob.waiting`, `review_form`). A later refusal for any other fault ends that.
  - Facts are as strict as before. A number or a name that is not in the sources holds the story (§9.8), an id
    that is not among the candidates is a fault (LLM-06), and §9.4 is untouched.
- **Migration V11** adds `story_act`, `story_revision`, `tag_event`, `story_try` and `review_form`. They are
  side tables, as V8's were: SQLite's DROP COLUMN does not give back a table's exact text, and ARC-18 asks every
  step's down to restore the schema exactly. The step marks the stories whose own cluster gate v3 or v4 had
  passed.
- **Tests:** the engine suite is 339. 35 rule breaks were each seen to fail their test. One of them listed a
  test that could not reach the rule; that test was tightened and the case run again.
  - The first run of the 35 was cut off at case 29 when the session's worker restarted, and it left one broken
    line in the working copy. Nothing of it was committed. The file was restored from the snapshot on
    `claude/world-state-wip` and checked against the hash taken before the run. The runner now keeps the
    original beside the file it breaks, restores it when it starts, and writes each result as it finishes.

### DEV-20 · 2026-12-17 · §9.3, §9.4, PIP-06, PIP-07, §14.13, ARC-18 (the reports of a lead-up are recorded article by article; and what the review changed in the re-write)
- **What the owner chose** is U-13's second answer: "Guard first", read by one reviewer before its push.
  Production does not merge clusters until this is in.
- **What was wrong.** After a "not yet", a story is built from what joined its cluster after that verdict
  (DEV-14). The record was one time per cluster, the newest "not yet" verdict's, and a merge broke it both ways
  (DEV-17's review found it):
  - When the outcome's cluster was the older one, the lead-up's cluster was absorbed and its verdicts were
    deleted with it. Nothing then said its articles were reports of a lead-up, so three outlets that had reported
    "to vote" corroborated "approved".
  - When the lead-up's cluster survived, the act's reports kept the time they had joined their own cluster.
    Those that had arrived before the gate read the lead-up counted as reports of the lead-up.
- **The record** (`lead_up_report`, migration V12). When the gate calls a cluster "not yet", every article the
  cluster holds then is recorded as a report of the lead-up, with the time and who said so (`GateJob`). The
  record is the article's, so it goes wherever a merge takes the article. It is not renewed: a second "not yet"
  records what joined in between, and the first articles keep their time.
- **What reads it.** A story is built from the articles of its cluster that have no record (`StoryJob.actOnly`,
  `StoryJob.members`): its sources, §9.4's count with independence counted among them alone, its date and the
  articles fetched (`Fetcher.choose`). The same holds for a cluster attached to a story (`StoryAttach.attach`)
  and for a re-write (`StoryRewrite.reports`, DEV-19). For a cluster that never merged this is what the one time
  gave: the tests of DEV-14 pass unchanged.
- **The step** records the same for the "not yet" verdicts that exist: the articles each cluster held at that
  verdict. An article that a merge brought in after the verdict was not there to be read, and is left out.
- **On copies of real state** (17 Dec):
  - Production (never merged): 52 "not yet" verdicts, 356 articles recorded in 51 clusters. All 4,964 clusters
    read the same under both rules, and the same stories are due for a re-write from the same reports.
  - Staging (252 merges): 115 verdicts, 556 articles in 107 clusters. 3,043 of 3,045 clusters read the same. The
    two that differ had each taken in, by a merge, articles the gate had not read when it said "not yet". The
    one time counted those as lead-up reports because of when they had joined their first cluster.
  - On both, V11 and V12 run up and down and the schema is then exactly what it was. The same from a file that
    the re-write's push had left at schema 11.
- **The review** was one reviewer in one workflow (47 tool calls, about 0.45M tokens), as U-13's answer named.
  It built the pushed re-write (`e1d06fc`) and the guard, ran both on copies of production's and staging's
  state behind a fake network, and wrote 13 tests. Its verdict on the re-write: no revert. It re-wrote the
  expected stories once each, crashed nowhere, and a re-write made to fail half-way left the story exactly as
  it was. Eight findings, and what each led to:
  1. **A re-write could rest on recorded lead-ups (the guard; fixed before it was pushed).**
     `StoryRewrite.reports` let them stand wherever a cluster held nothing else the story had not read. Take a
     story of the first gate; two outlets' lead-up reports in a cluster the gate calls "not yet"; a merge into an
     older cluster of the event, whose one article joined before the story was written; a pass on the merged
     cluster. The story was re-written from the two lead-up reports: confirmed on them, dated from them, and
     marked as resting on the act, so never re-written when the act came. Now a recorded lead-up stands only in
     a cluster whose every article is recorded, as for a new story. Elsewhere such a cluster gives no report.
  2. **A refused re-write of a story that keeps gaining reports was asked at every run** (the re-write as
     pushed; fixed). DEV-19 tried it "again when further reports arrive", which for a story that gains an article
     a run is every run, and two such stories kept every other out. Now, after three tries, it is tried once
     more each time the reports have doubled since its last refusal, as the gate reads a rejected cluster again
     when it has doubled (DEV-17). And the due stories take turns: one never tried first, then the one whose last
     try is longest ago.
  3. **A re-write no model answered stopped the whole story job, uncounted, at every run** (as pushed; fixed).
     Re-writes go first, so one request that draws no answer kept every new story out. Now it ends the re-writes
     for that run and takes its turn after the others, and the waiting clusters are still taken up; if no model
     answers them either, the job ends there as before. A used-up ceiling or a refused key still stops the job.
     "OpenRouter no longer serves any configured model" now waits for the next run too: it used to hold a
     cluster, and would have used up a re-write's tries.
  4. **A cluster the gate first read whole carries no record** (a limit, named below). Production's Vietnam
     story will be re-written from nine reports of which the first two are of the lead-up, because gate v3 first
     read that cluster when it already held the signing. Its date will be 16 hours early. The reviewer's fix,
     to count only what joined after any rejection, would also drop a true first report of an act that a gate
     had rejected for thin evidence, so it was not taken.
  5. **The form mark and the retry's drop followed the drafts that were read, not the requests** (as pushed;
     fixed). A first draft with a fault of form and a second answer that was no draft left a hold marked "of
     form". An unreadable first answer meant the retry's faulty quote was not dropped. Nothing unchecked was
     published either way. The model client now tells the reader which request it is reading.
  6. **A fault in a shipped step is fixed forward** (a rule, now in `CLAUDE.md`). An older engine refuses a
     newer state file, so the code cannot be reverted alone. And stepping the file below V11 drops the marks
     that say which stories were re-written: on the way up all of them are due again.
  7. **What a re-write replaced was kept without its players and affected groups** (as pushed; fixed). They
     are in the revision now, beside the story's columns. The one story production re-wrote before this fix,
     the first India–EU story, has its earlier text and sources kept but not its earlier players and groups.
  8. **A "not yet" on a merged cluster records even the reports the gate had passed** (a limit, named below,
     and held by a test). The story is not lost: it is built from the reports that come after.
- **What it does not cover.**
  - Two clusters that merge before the gate has read either. The first merge prompt keeps a lead-up and its
    outcome apart, so that is rare. `prompt.merge.v2` closes it: the judge names the lead-up side, and that
    side's articles are recorded as the gate's are (`source` 'JUDGE').
  - A cluster the gate first reads when it already holds the act's reports (finding 4). Its earlier articles
    count as reports of the act and can date the story early. That was so before.
  - A report of the lead-up that joins after the "not yet" counts as a report of the act until the gate says
    "not yet" again. That was so before. Production has two such clusters; in both the late article is a copy of
    the recorded headline and is no independent source.
  - When every article of a cluster is recorded and the gate then passes it, the whole cluster stands
    (`aClusterWhoseEveryArticleIsARecordedLeadUpStandsWhole`). The gate has changed its word on the same
    reports, and there are no others to build from. It can happen only when clusters that were each "not yet"
    merge and the gate passes what they make together. Neither state file has a case.
  - A "not yet" on a merged cluster records every article in it, also those the same gate had passed in a
    cluster of their own (finding 8). A record is not taken back, so those reports never count again. Of 11
    staging clusters read "not yet" right after a merge, none had such a pass.
  - On staging, the records of clusters absorbed before this step went with their verdicts. Production has none.
  - An unanswered re-write is asked again in its turn for as long as its first report is on the ticker. No try
    is counted, because nothing was wrong with a draft; the 72-hour window is its bound.
- **Tests:** the engine suite is 359: the 13 the reviewer wrote are kept (`StoryRewriteTest`, `LeadUpGuardTest`),
  with two more for the fixes. Rule breaks seen to fail: 18 for the guard and 17 for the review's fixes. The 56
  earlier ones were run again on the changed code; the seven that no longer applied as written were written
  again or had been replaced by the review's cases.
  - One of the guard's rules had no test (the cluster whose every article is recorded). The test was written,
    and its first version failed for another reason than the rule, so the break was run again once it passed.
  - One of the review's breaks found its test asleep: with the new bound on tries, "a third story is not
    starved" passed whatever the order was. The test now asks for the third story's turn at the second run.

### DEV-21 · 2026-12-17 · §9.7, §9.8, §17.1, §17.3, LLM-10 (story prompt v3: what the checks refuse, said to the writer)
- **What the owner chose** is U-14's second answer: "Draft story v3". The same prompt plus the words the checks
  refuse, what to write instead, and the lengths. Staging tries it first; production moves to it only on the
  owner's word; the checks stay as strict as they are.
- **Why.** Since production's models were fixed (16 Dec, 14:30 UTC), 5 of 27 drafts passed every check under
  `prompt.story.v2`, and 5 of 12 under the first prompt. The 22 refusals under v2 named a number or a name that
  is not in the sources (10), a length or a count (10), "will" (10) and an id or a group that is not offered (4).
  The first two story prompts give the lengths, but of the words they give only six examples, and of "will" only
  the house rule "never state that a future event will happen". The writer learned the rest from its one retry.
- **The prompt** (`StoryJob.PROMPT_V3`). It is v2 with one passage, CHECKS, placed before OUTPUT, and nothing
  else changed. Each of its six lines stands for a check:
  1. the words §17.3 and §17.1 forbid, both lists in full, with what to write instead for a scheduled or
     announced step ("is scheduled to", "is due to", "plans to", or the present tense with its date), that
     "crisis" needs an authority's declaration in the same sentence, and no exclamation marks;
  2. that every number has to be written in SOURCES, with the four kinds the check exempts (a year, a day of a
     month, a clock time, an ordinal);
  3. that the summary writes each name the way SOURCES write it;
  4. the lengths, with a count of words that keeps the headline and the crawl inside their 90 characters, and
     that an abbreviation with full stops in the script is counted as the end of a sentence;
  5. that sectors, groups, the storyline id and the earlier story's id come from the lists given;
  6. the quote, and that a sensitive story has neither a quote nor a cover line.
  The two word lists are `Voice`'s own, so the passage cannot name fewer words than the check refuses.
- **The switch** is `pipeline.story_prompt`: `"v2"` (also what an absent value means) or `"v3"`. Any other value
  is refused when the configuration is read. Under specification 1.0's gate the story prompt is the first one
  whatever the key says. `staging.json` sets `"v3"`; production's profile sets nothing.
- **The measure** is the share of drafts that pass every check, read from `model_call` by prompt, with the faults
  that are named. It needs no labels. It does not say whether a story reads well: that is the story golden
  sets' question (P2.7).
- **Nothing shipped changes.** `prompt.story.v1` and `v2` keep their text, and all three are pinned by the digest
  of their text, as the gate's prompts are (`StoryPromptTest`).
- **Tests:** v3 is v2 with the passage and nothing else; the passage names every word of both lists and every
  limit as the configuration gives it; the profile chooses the prompt and an unknown value is refused. Seven
  rule breaks seen to fail. The engine suite is 366.

---


### DEV-22 · 2026-12-17 · U-12, U-13, U-14, §9.3, PIP-06, LLM-10 (the second merge prompt: a lead-up and its outcome in one cluster, and the judge names the lead-up's side)
- **What the owner chose.** U-12: a report that something is coming sits in the same cluster as the report that
  it happened ("One cluster"). U-13: an outcome that went the other way is the same event too ("Same event"), and
  the guard came first ("Guard first", DEV-20). U-14: two blind labelers for the new field.
- **The prompt** (`ClusterMerge.PROMPT_V2`, `prompt.merge.v2`) is the first version's task with three changes.
  1. The sentence that kept a lead-up and its outcome apart is gone. In its place: "a report that one particular
     thing is coming and the report of how that same thing came out" are one event, with three cases: a deal that
     is nearing and that deal once it is agreed, a vote that is expected and that vote once it is taken, talks
     toward a deal and the report that they ended without it.
  2. A report that one thing is coming is still not the same event as a different thing that happened later.
  3. The judge says which cluster is the lead-up. `lead_up` is "a", "b" or null, and it names a side only when
     every headline shown for that cluster reports the thing as still to come and at least one headline of the
     other cluster reports how it came out. The other cluster may show a headline of the lead-up as well: the
     side named is still wholly the lead-up's.
- **What the side is for.** When a pair merges on such an answer, the lead-up side's articles are recorded one by
  one in `lead_up_report` (source `JUDGE`), as the gate's "not yet" records them (DEV-20). A story of the merged
  cluster is built from the others: its sources, the articles fetched, its date and §9.4's count. So the outlets
  of a lead-up never corroborate the act.
- **Two guards on the side** (`ClusterMerge.leadUpRefusal`). A wrong side would mark the reports of the act and
  build the story from the lead-up's, so a side is taken only where the facts allow it:
  1. the cluster named has to be the one seen first, because a lead-up comes before its outcome;
  2. the gate's latest verdict on that cluster must not be a pass by a gate that requires the act (gate v3 or
     v4). Such a pass means the gate read that cluster as the act itself, and its reports are not marked on the
     judge's word against the gate's.
  A pair refused by either guard is kept apart, with "Kept apart:" and the guard's reason before the judge's.
  That is what the first prompt did with every such pair, so the second adds merges only where the side holds.
- **The side is the one the judge read.** The articles recorded are the lead-up side's as it stood when the
  question was sent. An earlier answer of the same batch may merge that cluster into another before this answer
  is applied, and a merge can turn a pair's a and b around.
- **Pairs the first prompt called different are asked once more** under the second, while both clusters can still
  merge (`ClusterMerge.earlier`). The question waits from that moment, and the cluster that asked has one
  "different" fewer to its count. An answer of the second prompt is final, and the first prompt reads nothing of
  the second's again: moving back is not the reverse.
- **One request of each run goes to the pairs that have waited longest** (`pipeline.merge_oldest_requests`;
  staging has 1, and an absent value means none). The others go to the closest pairs first, as before. Without
  it a pair of two clusters the gate has read, which stands lowest, could wait until its question aged out.
- **The switch** is `pipeline.merge_prompt`: `"v1"` (also what an absent value means) or `"v2"`. Any other value
  is refused when the configuration is read. `staging.json` sets `"v2"`. Production's profile sets nothing and
  stays on the first prompt until the owner says otherwise.
- **The golden sets.** `merge-v2` (149 pairs, 109 one event) and `merge-live-v2` (176 pairs, 165 one event) are
  the first prompt's pairs, labelled again by two blind labelers from the owner's words before this prompt was in
  the engine. The log row of 17 Dec says which rows were not taken as labelled, and why. Staging runs the sets
  of the prompt it deploys. A run keeps the side the judge named beside each answer and counts it against the
  labels. Only two pairs carry a labelled side (p090 and L225), so the side is a count to read and not a score:
  every merge on staging that names a side is read by its headlines before production moves.
- **What it does not do.**
  1. A judge that calls a lead-up and its outcome one event and names no side merges them with nothing recorded,
     and the lead-up's reports then count as sources of the act. The first prompt already does this when it errs
     (staging, 17 Dec: "Louisiana Public Service Commission to vote today" joined to "Louisiana PSC approves").
     The only record then is the gate's own "not yet", which exists where the gate read the lead-up's cluster
     before the merge.
  2. The side's articles are all of that cluster's. Where the lead-up's cluster already held a report of the act,
     that report is recorded with the rest (DEV-20's eighth finding has the same shape).
  3. A pair kept apart by a guard stays two clusters and can become two stories, as before.
- **Dry run** on a copy of staging's state after its run of 07:24 UTC on 17 Dec, behind a judge that calls every
  pair different: 181 of the first prompt's 184 "different" pairs are asked again (three can no longer merge).
  They are close pairs (0.76 to 0.92), so on staging they fill nine of the first run's ten requests and seven of
  the second's; the tenth goes to the oldest pairs each time. Without a model the job takes two seconds, and
  the file passes its integrity checks. In production the gate has read every cluster, so pairs with a cluster
  the gate has not read still go first there.
- **Nothing shipped changes.** `prompt.merge.v1` keeps its text; both versions are pinned by the digest of their
  text (`ClusterMergeTest.theShippedMergePromptKeepsItsText`).
- **Tests:** a lead-up and its outcome become one cluster and the lead-up's articles are recorded, with a story's
  members the others; a side is taken only from the cluster seen first; a cluster the gate passed as an act is
  not marked, a pass of the first gates says nothing, and the gate's latest word is the one that counts; one
  event with no side merges and records nothing; the side is the one the judge read, through a merge that turns
  the pair around; a pair the first prompt called different is asked once more and only once, and never the
  other way; one request goes to the oldest pairs; every answer says the side under the second prompt and none
  is taken under the first; each profile deploys its own judge; the second prompt's sets are the same questions
  as the first's; the golden run keeps and counts the side.
- **Before production moves:** staging's scores on both sets against the judge's targets (precision 0.95, recall
  0.70), every merge with a named side read by its headlines, and the owner's word.


### DEV-23 · 2026-12-17 · U-16, §17.3, §9.8, house rule 7, G-02 (a forecast word is allowed where the sentence says who said it)
- **What the owner chose** is U-16: "Allow it when attributed", against "Retry such drafts".
- **What the specification says.** G-02: "The app never states that a future event will happen." House rule 7, in
  the story prompt: "Never state that a future event will happen. Report scheduled or announced steps as
  announcements, attributed to whoever announced them." §17.3 lists "will, won't, going to (about future events)"
  as forbidden, and §9.8's validation applies "Chapter 17.1 and 17.3 lists" to a story. Applied word by word, as
  the check did, the list refuses the very sentence rule 7 asks for: "The minister said the law will take effect
  in March."
- **The deviation.** "will", "won't" and "going to" (`Voice.ATTRIBUTABLE`) are a fault only in a sentence that
  names no speaker. A sentence names one when it holds a word of saying outside quotes (`Voice.ATTRIBUTIONS`:
  said, says, say, saying, told, tells, announced, announces, declared, declares, warned, warns, pledged,
  pledges, promised, promises, vowed, vows, insisted, insists, argued, argues, confirmed, confirms, wrote,
  writes, according to, in a statement). Such a sentence states that someone said it, which G-02 allows.
- **What does not change.**
  - Every other forecast word of §17.3 is refused outside quotes, whoever is said to have said it: certain,
    guaranteed, inevitable, sure to, bound to, destined, predicts that, no chance, can't fail.
  - Every judgment word of §17.1 is refused outside quotes. The specification says "outside quotes" for
    those, so "Modi calls the deal a historic blueprint" is refused and `Modi called it "a historic
    blueprint"` is not.
  - "crisis" still needs a declaration in its sentence.
  - A sentence with no speaker is refused as before: "Vietnam will drop tariffs on nearly all American goods."
- **The words of saying are kept few.** "states" and "claims" are left out because they are nouns as often as
  verbs ("several states will ban", "jobless claims will rise"), and so is "adds". One attributed sentence does
  not cover the next: each sentence that holds the word has to name its own speaker.
- **A limit.** The rule reads the sentence, not its grammar. "Officials said the bridge is closed, and it will
  reopen on Friday" passes whole: a word of saying anywhere in a sentence is taken as covering it.
- **Both profiles have it.** The check is one piece of code, and the owner chose it for the writer. No prompt
  version changes. `prompt.story.v3`'s passage still tells the writer to avoid the word, which is stricter than
  the check and does no harm.
- **The refusal's text** for these three words now reads: "Say in the same sentence who said it, or write what
  is scheduled or planned in the present tense with its date."
- **What it would have done on 17 Dec.** Of production's twelve drafts whose refusals gave their sentences back,
  one would have passed: the re-write of the story on the UK's cyberattack attribution, whose only fault was
  "will" in a sentence that reports a warning. Three more drafts held an attributed "will" beside another fault.
  The question to the owner had said two would have passed; that was not checked against the full refusals
  first, and it was wrong.
- **Tests** (`VoiceTest`): four of the writer's own refused sentences pass now, with three more of the same
  shape; the same words with no speaker are refused, among them "Several states will ban" and "Jobless claims
  will rise"; one attributed sentence does not cover the next; only those three words; an attributed
  "guaranteed", "inevitable" and "historic" are still refused. Five rule breaks seen to fail.

### DEV-24 · 2026-12-18 · U-20, DEV-15, DEV-22, LLM-10 (the third merge prompt: a round-up is the same event as a story in it)
- **What the owner chose** is U-20: "Same event", against the recommendation to keep them apart; and of the two
  golden pairs that plainly are a round-up with a story in it, "Relabel the two".
- **What the engine did before.** Merging clusters is itself a deviation (DEV-15), and both prompts of its judge
  said: "A roundup or digest of several stories is not the same event as any one of them."
- **The deviation.** `prompt.merge.v3` is the second prompt (DEV-22) with three changes, and nothing else. A test
  holds that, sentence by sentence.
  1. That sentence becomes the owner's: "A roundup or digest of several stories is the same event as a story in
     it: a report of one happening and a roundup that carries that happening are one event."
  2. Its other half is said: "A roundup or digest is not the same event as a story it does not carry." Those are
     not the owner's words. They are what "a story in it" leaves out, and they are there so that a digest of
     unrelated stories, once joined to one of them, does not pull in the rest.
  3. The lead-up side is narrowed: "A lead-up comes before the thing it leads up to: a cluster that reports what
     is expected to follow a thing that has already happened is not the lead-up to that thing", and a round-up
     is never a lead-up. On staging the second prompt named the side rightly in 4 of 18 live cases, and most of
     the wrong ones took a report of what comes next for the lead-up.
- **What does not change.** The guard of DEV-22 (the side is taken only where the facts allow it), the answer's
  shape, the tier and the room. A pair that an earlier version called different is asked once more under the
  third, as the second did with the first's.
- **Its golden sets** are `merge-v3` and `merge-live-v3`: the second prompt's pairs and labels with p144 and L207
  relabelled on the owner's word, fixed before the prompt was written (`fff0bf8`). The second prompt's own sets
  stand.
- **Where it runs.** Staging since 2026-12-18 (`d019ab3`). Production's judge is the first prompt and moves only
  on the owner's word.
- **Not in it:** showing the judge each side's outlets and article addresses. The golden sets hold headlines and
  times only, so a prompt that reads outlets could not be scored on them as they are. That is the next version's
  work, and it needs the sets' articles found again.
- **Checks:** 407 tests; 8 rule breaks each seen to fail; on a copy of staging's state all 150 of the second
  prompt's "different" pairs are asked again and the file is intact.

### DEV-25 · 2026-12-18 · U-21, U-10, U-11, §9.5, LLM-10 (gate v5: an act of one place passes only when it matters beyond it)
- **What the owner chose** is U-21: "Only with wider reach".
- **What the gate did before.** Gate v4 (DEV-17, DEV-18) says a national act passes when it changes something, and
  names local things under two kinds: a first or pilot, and a local change that shows a bigger shift. It says
  nothing of an act or a figure of one state, county or city, and its example of measured data is "an unemployment
  rate that a report finds". So it passed a state's monthly rate as a measured trend and a county's zoning rule as
  a new normal.
- **The deviation.** `prompt.gate.v5` (definition `"u21"`) is gate v4 with one passage, placed after the kinds, and
  nothing else changed. A test holds that. The passage, as corrected (below): "An act of one state, province,
  county or city (a law, a rule, an order, a budget) is world-changing only when it matters beyond that place. A
  state's constitutional amendment does. A county's zoning rule does not. This holds under every kind. A figure
  for one such place is judged as MEASURED_TREND says: it passes when the figure itself shows the shift, and a
  routine release, such as a state's monthly unemployment rate, does not." The rule is the owner's answer; the
  three examples are the ones the owner was given with the question.
- **What it leaves alone.** A local plant that is now running, a first or a pilot, and several states' systems
  going offline at once are not acts of one place, and v4's sentences about them stand.
- **Those rows.** Four golden rows labelled as passing are a figure or an event of one state, city or region:
  row 083 of `gate-v1` ("NYC Black Unemployment Rate Reaches 7.3%, Economic Report Finds"), which the owner passed
  by name in the U-12 review as "an unemployment figure backed by data"; row 114 of `gate-v1` (two-thirds of
  planned Texas data centres have no customers); row 60 of `gate-fresh-v1` ("Finger Lakes measles cases reach
  294"); and row 86 of `gate-fresh-v1` (Maine's unemployment portal still offline after the cyberattacks). A label
  changes only on the owner's word, so rows 083 and 60, the two plain figures for one place, were put to the
  owner with the recommendation to stop both passing. **The owner: "Keep both passing".** No label changed, and
  both rows are the owner's from here on (`theTwoFiguresForOnePlaceTheOwnerKeptStillPass`).
- **The correction, made before the prompt was ever asked anything (2026-12-18).** As first written (`5408614`,
  digest `0a46055e…`) the passage read "An act of one state, province, county or city (a law, a rule, an order, a
  budget), and a figure for one such place, is world-changing only when it matters beyond that place", and named
  "a state's monthly unemployment rate" beside the zoning rule. That put every figure for one place under the
  rule, which is the reading the owner turned down by keeping the two figures. The text was corrected in place
  and not given a new version, for one reason: nothing had been asked under it. No pushed profile had named
  `"u21"`, staging's `golden.also_definitions` did not name it, and neither state file held a `model_call` or a
  `golden_run` under `prompt.gate.v5`. Its digest is now `bd9ef0a6…`. From its first asking LLM-10 holds for it
  as for every other prompt: a change to its text is a new version.
- **The reading is Claude Code's.** The owner's words are "Only with wider reach" and "Keep both passing". Read
  together: the rule is on acts; a figure for one place is judged as any figure is; and of such figures only the
  routine release the owner saw with the first question fails by name. If the owner meant the second answer
  otherwise, the passage changes as a new version.
- **What its scores can show.** The passage was written with four rows in view: 083 and 114 of the first set, 60
  and 86 of the second. The second set has judged every later prompt blind (DEV-18), and gate v5 is not blind on
  rows 60 and 86. Its score on that set is reported with those two rows and without them.
- **It is a candidate (DEV-18).** No profile gates by it. Staging scores it on both gate sets since the push of
  the correction (`golden.also_definitions` names `"u21"`): 296 clusters at ten a request are 30 requests, so
  two runs.
- **Checks:** 409 tests; 4 rule breaks for the first wording and 8 for the correction, each seen to fail; the
  suite on an export of each commit (`5408614`, `40181f1`).

### DEV-26 · 2026-12-18 · U-21, DEV-25, §9.5, LLM-10 (gate v6: the ruling on acts of one place, kept to acts of a government)
- **What the owner chose** is U-21, with both answers: "Only with wider reach" and "Keep both passing".
- **What gate v5 did.** On the 96 fresh clusters it passed 13, all rightly, against 16 with 14 right for gate v4;
  on 170 of the owner's 200 it passed 14 with 13 right against 18 with 14 right. Three of v4's wrong passes are
  gone. But both of the right passes it lost to its passage are a plant in one place: the solar plant in Kuppam
  that gate v4's sentence on a plant that is now running was written for (row 071), and a company's finished
  data-centre campus in Abilene (row 72 of the second set), each "with no effect beyond that place". And row
  083, the city's unemployment rate the owner passed by name and then kept, is turned down by v4 and v5 alike as
  "a routine local statistic".
- **The deviation.** `prompt.gate.v6` (definition `"u21b"`) is gate v4 with the same one passage, rewritten, and
  nothing else changed. A test holds that. The passage: "An act of the government of one state, province, county
  or city (a law, a rule, an order, a budget) is world-changing only when it matters beyond that place. A state's
  constitutional amendment does. A county's zoning rule does not. This holds whatever kind the act would be, and
  it is about such acts only. A plant, a project or a pilot in one place is judged as FIRST_OR_PILOT and
  NEW_NORMAL say: a plant that is now running passes even when it is one local plant. A figure for one such place
  is judged as MEASURED_TREND says: it passes when the figure itself shows the shift, as a rate that a report
  finds to have reached a level does, and a routine release, such as a state's monthly unemployment rate, does
  not."
- **Gate v5 stays as it is.** It has been asked, so its text is fixed (LLM-10); v6 is a new version beside it.
- **What its scores can show.** Its wording had rows 071 and 083 of the first set and rows 60, 72 and 86 of the
  second in view. The second set is not a blind test of it on those three rows, and its score there is reported
  with them and without them.
- **It is a candidate (DEV-18).** Staging scores it beside v4 and v5 (`golden.also_definitions` names `"u21b"`):
  another 30 requests, over two runs. No profile gates by it before the owner's word.
- **Checks:** 413 tests; 6 rule breaks each seen to fail; the suite on an export of the commit (`b41343b`).

### DEV-27 · 2026-12-19 · §9.3 step 4, DEV-11 (at the clusterer's own similarity a story is put to the judge with or without a shared name)

- **The rule it changes.** DEV-11: a passed cluster is compared with a story only where their headlines share a
  named word; at 0.82 with a shared name it joins without a question, and between the floor and 0.82 the fast
  model decides.
- **What happened.** Three times in three days a cluster stood at 0.83 or more to the story of its own event,
  shared no name with it as headlines are read, and was never compared: "U.S." beside "US" (18 Dec, kept from
  publication only by the writer's failures), "Cuba" and "US" beside "Cuban" and "United States" (19 Dec, two
  stories published), and "Cyberattack" beside "Cyberattacks" (19 Dec, a second story published). The first two
  are mended by reading headlines better (`a3bf796`, `47b95cb`). A name can be written in more ways than any
  reading knows, so the third changes the rule.
- **The deviation.** At `pipeline.cluster_similarity` (0.82) or more a story is a candidate whether or not a name
  is shared. With no name in common nothing joins on closeness: the fast model is asked, and its "none" or its
  silence leaves the cluster a story of its own. The closest candidate decides what costs no request, so a
  closer story with no name in common is not passed over for a farther one with a name.
- **Why not wider.** Ten passed clusters stand between 0.70 and 0.82 to a story and share no name with any. By
  their headlines five to seven are the same event (the second Nigeria grid story among them) and three are
  another thing of the same kind ("Another US Offshore Wind Farm Reaches First Power" beside the Hornsea 3
  story). The judge sees headlines only, and a headline does not say where it is from, so that band waits
  until the judges are shown the outlets.
- **Cost.** On production's state after its run of 09:12 UTC no decision changes for any of the 427 passed
  clusters with no story; by the last three days it is about one question a day.
- **Checks:** 423 tests (two new; three assertions that held the old rule now hold the new one); three rule
  breaks each seen to fail; the suite on an export of the commit (`10731d3`).
- **To undo:** the one condition in `StoryAttach.candidates`.

### DEV-28 · 2026-12-19 · U-23, §9.3 step 4, §7.5, ARC-18 (two stories of one event are folded into one on the judge's word)

- **What the specification has.** §9.3 step 4 joins a new article to a story that exists. Nothing in it brings
  two stories together, and §7.5 gives a story three states: LIVE, CORRECTED and RETRACTED.
- **What happened.** A cluster that is not compared with the story of its event, or that the judge calls new, is
  written as a second story. On 19 Dec production showed three events twice (the Nigerian grid collapse, the Cuba
  sanctions, the cyberattacks on unemployment systems). The owner chose "Fold on the judge's word" (U-23).
- **The deviation.** A job after the story job (`fold`; `StoryFold`):
  - *Asked.* Two standing stories of the attach window whose own headlines stand at 0.70 or more to each other,
    by the engine's embedding model. Not a pair of which one names the other as what it follows from, not a pair
    the judge has called two events (until one of the two is re-written), and not a pair of which only one rests
    on the act.
  - *Who decides.* The attach judge, with its own question and prompt (`prompt.attach.v1`). The story that would
    be folded is shown as its headline and its sources' headlines, the other as a story. Without its answer
    nothing is folded. A question that gets no usable answer waits for the next run without holding up the
    others, and a second one ends the pass.
  - *Which stands.* The story with more sources, then the one published first.
  - *The fold.* The survivor takes the other's sources (independent only from an outlet it does not have, as a
    joining cluster's are) and its clusters, and §9.4's count is taken again. A story that followed from the
    folded one follows from the survivor. The survivor's text, role and date do not change.
  - *Kept whole.* The folded story's row, text and own sources are untouched. `story_fold` (migration V13, a
    side table) takes it out of sight, and every reader of stories asks for standing ones (`StoryFold.standing`):
    the payloads, the stories a cluster is offered, the stories a new one may follow from, and the re-writes.
  - *Taken apart.* `pipeline.story_unfold` names folded stories. The next run gives back exactly what the fold
    moved, and that pair is the owner's "two events" from then on, never asked about again.
- **Why the headline and not the sources.** By the articles they rest on, two tellings of one event can stand far
  apart: production's two stories of the India–EU signing at 0.63 (their headlines at 0.94), staging's two headed
  "US population growth slows to record low" at 0.67 (1.00), and one pair at 0.36 (0.80), where the second story
  was written from a live page that carried several items. And close sources do not mean one event: of 64 pairs at
  0.70 or more by their sources, about forty are a trade deal and its follow-ups (a reaction, an analysis), which
  the specification keeps as stories of their own. By their headlines, production's 119 stories of the window
  give 17 pairs at 0.70 or more: eight that plainly tell one event twice (0.79 to 0.97), seven the judge has to
  tell apart (a lead-up beside its outcome, two reports of one wave of attacks, a bill on a company's chips beside
  that company's own decision), and two that are not asked.
- **Why not a status.** A fourth status is a change to the `story` table, which no migration makes (ARC-18: a
  step's down has to restore the schema exactly). And RETRACTED is §7.5's word for an error that stays visible; a
  second telling of one event is not one.
- **Why not when only one rests on the act.** That one may be the outcome and the other its lead-up, or the other
  a full story from before the gate required the act and this one a fragment or a round-up. The first wants the
  one that rests on the act to stand, the second the other, and nothing on record tells them apart. Such a pair
  stays two stories (one today: "EU countries agree 22nd Russia sanctions package" beside "EU adopts…"). From about
  24 Dec every story of the window rests on the act and the case no longer arises.
- **What differs from what the owner was told.** The recommendation said the later story is folded into the
  earlier. The fuller one stands instead: in three of production's fifteen pairs the earlier story is the smaller
  (a report that a deal was in its final stages, 12 sources, beside its signing, 181).
- **Limits.** The judge reads headlines and a summary, not outlets, and has no golden set (140 of its joins have
  been read, none wrong). A wrong "same" hides a story until it is taken apart, so each fold of the first days is
  read by its two headlines. A lead-up and its outcome that are headed differently (under 0.70) stay two
  stories. After a fold is taken apart, an article that reached the survivor in between from an outlet the fold
  had brought stays counted as that outlet's second: the count errs toward "Unconfirmed". Stepping the state
  below V13 drops the record of the folds and leaves what they moved where it is, so folds are taken apart first.
- **Cost.** At most six questions a run (`pipeline.fold_asks_per_run`). Production's state of 21:27 UTC holds 15
  pairs to ask, three runs' worth, and staging's 8; after that it is each new story against the others.
- **Checks:** 445 tests (19 new); 39 rule breaks each seen to fail; the job on copies of both real state files
  behind a made-up judge that answers "same" to everything (13 folds and 6: integrity and foreign keys sound, no
  folded story's source missing from its survivor, no Unconfirmed mark changed, no re-write newly due), and then
  every fold taken apart, after which stories, sources and clusters are row for row as before; the suite on an
  export of the commit (`e28f3db`).
- **To undo:** `"story_fold": false` stops new folds and leaves what is folded; `story_unfold` takes a fold apart.

### DEV-29 · 2026-12-23 · §9.3 step 4, DEV-11, DEV-19 (a join can be taken apart)

- **Found.** On 21 Dec two clusters of reports on the US naval blockade of Iran joined the story "Iran orders
  forces to challenge US naval blockade" of 15 Dec. They are the same standoff and other events (Iran demanding
  the blockade's end; 122 ships let through and 174 redirected). Both joined without a question (DEV-30). Two
  things followed.
  - The first cluster's one Tier 1 article became a source, and §9.4 turned the story from Unconfirmed to
    confirmed.
  - The story was from before the gate required the act, and the gate had just passed the joined cluster, so
    by DEV-19 it was due for a re-write "when the act arrives". Three tries were refused. When the second
    cluster joined, seven hours later, the fourth passed: the story now reads "174 Vessels Redirected, 122
    Allowed in Iran Blockade", on the three reports that joined that day. The re-write's guard asks that the
    new text name what the old headline named, and both events name Iran and the US.
- **What it cost.** The story of Iran's order, with eight sources, no longer stands; its text and sources are
  kept in `story_revision`. The telling folded into it on 20 Dec ("Iran launches operations to break US naval
  blockade in Strait of Hormuz") is hidden as a folded story. Both were older than the 72 hours the phone
  shows. What stands under that id now is a right story of the other event.
- **The addition.** `pipeline.story_unjoin`, a list of cluster ids. Before it settles anything, the story job
  takes each named cluster out of the story it joined (`StoryAttach.unjoin`): its articles stop being the
  story's sources, §9.4's count is taken again, and the cluster has no story, so it is taken up again as any
  passed cluster is. Migration V14's side table `story_join_apart` keeps the pair: the cluster is never
  offered that story again, and a story written from it is not put to the fold judge beside that story.
  Not taken apart: a story's own first cluster, which is no join; a cluster a re-write made the story rest
  on; a cluster that would leave the story with no source; and a cluster a fold brought, which is undone by
  taking the fold apart.
- **Not used on the case that prompted it.** The dry run on a copy of production's state of 23 Dec showed the
  re-write: the first cluster's report is now one of the rightful sources of the story that stands there, and
  taking it out would have made a right story Unconfirmed. So neither profile names a cluster, and nothing in
  production was changed.
- **What could still be given back.** Taking the fold of 20 Dec apart (`pipeline.story_unfold`) lets the smaller
  telling of Iran's order stand again: two Tier 3 sources, Unconfirmed, first reported on 15 Dec. Tried on a
  copy, it leaves both stories and the state sound. It is the owner's to say. The fuller telling can only be
  read from `story_revision`; nothing puts a revision back as a story.
- **Can it happen again.** Not this way. A re-write is due only for a story written before the gate required
  the act, and on 23 Dec none of those can still be joined: none was first reported in the last seven days.
  A cluster first reported days after a story no longer joins it without a question (DEV-30).
- **Limits.** After a join is taken apart, an article that reached the story in between from an outlet the
  cluster had brought stays counted as that outlet's second: the count errs toward "Unconfirmed". Wrong joins
  are found only by reading, and by then a consequence may have followed, as here. No table records a join
  as it is made: a join is read by comparing two copies of the state.
- **Checks:** 452 tests (six new); 14 rule breaks each seen to fail; the un-join on a copy of production's
  state, which is what showed it should not be used there; the suite on an export of the commit (`e23b630`).
- **To undo:** an empty list does nothing. A pair once taken apart stays apart; there is no setting that lets
  it join again.

### DEV-30 · 2026-12-23 · §9.3 steps 3 and 4, DEV-11 (the join without a question needs §9.3's window)

- **Found.** DEV-11 says: "At 0.82 or more, the cluster joins the story outright, by §9.3's own rule." §9.3's
  rule is longer: two reports are one event "when cosine similarity is at least 0.82 within a 72-hour window
  and they share at least one named entity". The story-level step had the 0.82 and the name, and had left the
  window out. The two clusters of 21 Dec stood at 0.823 and 0.833 to the story, shared "iran" and "us" with
  it, and were first reported 102 and 150 hours after it.
- **Changed.** A cluster joins a story without a question only at 0.82, with a shared name, and first reported
  within `pipeline.cluster_window_hours` (72) of the story's first report, earlier or later. Otherwise, inside
  the seven days, the attach judge decides, as it does for the gray band; with no usable answer the cluster is
  written as its own story.
- **Why the first reports.** Measured from a story's newest source, a story that gains a source every few days
  stays open to whatever is close to that source. That is how the second cluster came in: the first wrong
  source had moved the story's place toward it.
- **Measured** on production's state of 23 Dec, each join by the engine's own measure with its cluster taken
  out again. Of 184 joins, 58 would still be made without a question, 116 stood under 0.82 or shared no name
  and were asked anyway, 5 stand under the floor now, and 5 would now be asked. Those five are later coverage
  of one sanctions package and two trade deals; one is the doubtful join recorded on 20 Dec. With the two of
  21 Dec that is seven more questions in nine days.
- **This restores the spec's rule; it is not a new deviation.** DEV-11's sentence above is corrected by it.
- **What it does not do.** It does not judge. The same prompt decides (`prompt.attach.v1`), which has no golden
  set yet, and whether it would have kept the two clusters of 21 Dec apart is not known. A cluster inside the
  72 hours still joins without a question.
- **Checks:** 453 tests (one new); five rule breaks each seen to fail; both joins of 21 Dec on the states
  rebuilt as they were, where each cluster is now put to the judge; the suite on an export of the commit
  (`8f8adfb`).
- **To undo:** revert the commit. It has no schema step.

### DEV-31 · 2026-12-23 · DEV-15, DEV-24 (the fourth merge prompt shows the judge each headline's outlets; staging only)

- **Found.** The merge judge compares headlines, and a headline often does not say which country, state or city
  it is about. Seven of the eight wrong merges of production's first day were that, and so was each of the seven
  read on staging under the third prompt: one kind of thing in two places.
- **The prompt.** `prompt.merge.v4` is the third prompt with the outlets shown; a test holds the difference
  sentence by sentence. The sentence that says what a cluster gives now names the outlets, one paragraph says
  how to read them, and the last line names them too.
  - A local or regional outlet's headline that names no place is most likely about that outlet's own place, and
    so is a governor, a senate, a court or a council it names without one.
  - A national outlet's headline on a domestic matter is most likely about its own country.
  - A wire service, an international outlet, an outlet the judge cannot place, and a headline that outlets of
    many places carried say nothing about where.
  - The outlets are read only where two clusters report one kind of happening and nothing in the headlines
    shows whether it is one happening or two. Two headlines that are then about two different places report
    two happenings. Where the headlines name the same bill, deal, incident, person or place, the outlets do not
    matter: two local stations that each give one national bill a headline of their own are not two events.
  - Outlets never make two clusters one event: one outlet reports many events.
- **The request.** Under the fourth prompt each headline carries `outlets`: the host names of the outlets that
  carried it in its cluster, each once and in alphabetical order, six at most, and `more_outlets` where there
  were more. Under the first three prompts a request is what it always was: for the five sets kept in staging's
  state, the fingerprint of what the judge is sent is the same under the new code as in the runs the engine
  wrote before this change.
- **The sets.** `merge-v4` (149 pairs) and `merge-live-v4` (176): the third's pairs, labels and lead-up sides
  with the outlets under each headline, committed on 2026-12-20 (`a8974b1`), three days before the prompt was
  written. The files are unchanged, so their own notes still say the prompt "is not written yet". The labels
  were made from the headlines alone: a pair that reads differently once its outlets are seen goes to the
  owner and is not relabelled.
- **Where.** Staging only (`staging.json`: `"merge_prompt": "v4"`). Production's judge stays `prompt.merge.v1`
  and moves only on the owner's word.
- **What stands.** The third prompt's "different" stands under the fourth, which reverses none of its rulings:
  what it adds counts toward "different" only. The lead-up side is asked and guarded as under the third.
- **What it costs.** On a copy of staging's state a live request of six pairs was 1,400 to 3,500 characters and
  a golden one 2,900 to 6,800. The two sets are 325 pairs, about 55 requests, so about four staging runs.
- **How it is judged.** By the two sets against the targets (0.95 and 0.70), and by reading its live merges by
  headline and outlet, as the third's were. The sets were drawn before any judge saw an outlet, so they hold
  few pairs of one kind of thing in two places: they show what the prompt loses, and the live merges show what
  it gains.
- **Checks:** 458 tests (five new); 21 rule breaks each seen to fail; the merge job and the golden run on a copy
  of staging's state behind a judge that takes the time a real one takes; the suite on an export of the commit
  (`95b6519`).
- **To undo:** set `merge_prompt` back to `"v3"`. A verdict given under the fourth prompt stands.

### DEV-32 · 2026-12-23 · DEV-16 (a model request has ten minutes for its whole answer)

- **Found.** On 23 Dec the writer's own model slowed. Until about 11:00 UTC a draft took one to three minutes;
  from 12:00 it took 15 to 27. Nothing ended such a request: the transport's 60-second timeout is met when a
  response's headers arrive, and the service sends those at once and the body when the model is done. So the
  story job got one draft and its retry into its 25 minutes, a run took over an hour, and production wrote 4
  stories in the day against 14 the day before.
- **Changed.** Every model request carries a limit for the whole exchange, ten minutes
  (`ModelClient.REQUEST_LIMIT`), and the transport keeps it (`HttpCall.within`). Past it the request counts as
  one without an answer (`SlowAnswer`), the next model of the tier's chain is asked, and the slow model is asked
  last for the rest of that job at once. A new job asks it first again, so a model that recovers is used again
  without a change here.
- **Why ten minutes.** Measured on production's state: of the 378 drafts its two models answered from 17 Dec to
  the slowdown, nine in ten of either model's took under 5.3 minutes (the writer's own: a median of 1.4; the
  second: 3.0), and the two longest took 8.7 and 10.1. Ten minutes ends one of those 378. Eight would have
  ended two, one of them the second model's, which is the one that writes while the first is slow.
- **Why at once,** where a silent model is put last only after two requests running (DEV-16): one request
  without an answer is a dropped connection, and the next may be answered at once. A request that ran past its
  limit shows a model that is slow now, and the next would wait as long.
- **What it changes for the reader.** While the writer's own model is slow, the second model of its chain
  writes, as it did while the first was down from 19 to 22 Dec. Then 19 of the second model's 48 drafts passed
  the checks; of the writer's own since, 17 of 92. The models and their order are the owner's (`owner.json`)
  and are not changed.
- **What it costs.** A request ended at its limit still counts toward the day's ceiling: with the writer's
  model slow, one request a story job.
- **Measured** on a copy of production's state of 23 Dec, behind a writer's model that takes 20 minutes an
  answer and a second that takes two. Without the limit the story job took 40 minutes for two drafts and
  settled one of its two waiting clusters. With it, 18 minutes for five requests, and both.
- **Checks:** 464 tests (six new, three of them against the real transport and a server on the same machine
  that sends its headers and then stalls); six rule breaks each seen to fail; the dry run above; the suite on
  an export of the commit (`29e786a`).
- **To undo:** revert the commit. It has no schema step and no setting.

### DEV-33 · 2026-12-24 · §9.11, PIP-38, EC-10 (the urgent path inside an hourly run)
- **What the specification asks.** "A cluster the gate passes with high confidence, from a Tier 1 or primary
  source, that looks TECTONIC is processed synchronously. Everything else is batched."
- **Why it cannot be built as written.** Runs are hourly (DEV-03): no worker exists that could take a cluster
  up the moment it passes. Nothing is batched in the specification's sense either (DEV-04): a passed cluster is
  written in the run that passed it, when the writer has room. Until this entry no record said that the urgent
  path had been left out; the audit of Phases 0 to 2 found it (A4).
- **What is built: the rule's order.** A cluster waiting for the writer is urgent when its latest verdict is a
  pass of the deployed gate with HIGH confidence and `looks_tectonic`, and it holds a report of the act from a
  Tier 1 outlet or a primary source: not an opinion piece, and not a report the gate read as a lead-up
  (`StoryJob.urgent`). Urgent clusters are given to the writer first, before the re-writes and before every other
  cluster, however old their newest article. They count toward the run's number of clusters and the job's
  minutes like any other, and a model that does not answer one ends the run's writing, as for any cluster.
- **What it changes in an earlier choice.** U-14's plan said "Re-writes still go first, two a run." They still go
  before every cluster that is not urgent.
- **Measured before it was built** (production's state after its run of 08:43 UTC on 24 Dec). Of the 401
  clusters whose latest verdict is a pass of `prompt.gate.v4`, 23 are urgent by this rule; the shipped function
  and a count by hand agree. Eleven became stories of their own: from the gate's pass to the story took 16
  minutes at the median and 477 at the most. Nine joined a story and three have none. The gate marks 147 of its
  471 passes (31%) as looking TECTONIC, so the rule's other two conditions carry the weight.
- **What is not built.** EC-10's notices at quiet hours belong to Phase 11. The gate still reads a cluster only
  once it has settled: the specification's urgent path begins after the gate.
- **Held by** `StoryQueueTest.aLikelyTectonicClusterWithAStrongSourceIsWrittenFirst`,
  `StoryQueueTest.onlyAHighConfidenceTectonicPassWithAStrongReportOfTheActIsUrgent`,
  `StoryRewriteTest.anUrgentClusterIsWrittenBeforeAReWriteIsTried` and
  `StoryRewriteTest.anUrgentClusterNoModelAnswersEndsTheRunsWriting`. Eight rule breaks were seen to fail.
- **Reversible.** Nothing is stored. Without the call the queue has its old order.

### DEV-34 · 2026-12-24 · §18.3, ETH-09 (media of uncertain origin: the writer says, the engine decides)
- **What the specification asks.** "Stories whose central evidence is an image, audio or video of uncertain
  origin are held unless a Tier 1 outlet or primary source has verified it."
- **What stood before.** Nothing held such a story; the audit of Phases 0 to 2 found it (A5). Of production's
  170 stories none rests on such evidence. Eleven name an image, a recording or a video, and in each it
  accompanies the report, was released by a named authority, or is the story's subject and not its evidence.
- **What is built.** A fourth story prompt, `prompt.story.v4`: the third with one passage (`StoryJob.MEDIA`)
  and one field, `classification.media_evidence`. The writer says whether the story rests on an image, an
  audio recording or a video of uncertain origin (`central`) and, where a SOURCE says it was verified, which
  SOURCE and in which words (`verified`). The engine decides (`StoryJob.mediaOf`): the story is held unless the
  SOURCE named is a Tier 1 outlet's or a primary source's, the words stand in its report, and they say that it
  was verified.
- **Three choices that narrow the specification's words.**
  1. *The verification has to be the strong source's own report, among the story's SOURCES.* A Tier 3 outlet's
     word that a Tier 1 outlet verified it is not that outlet's word, and the engine cannot check it. Such a
     story waits until the Tier 1 report is among its sources.
  2. *Words of doubt verify nothing.* "could not independently verify" holds the word "verify". Words with a
     negation (not, n't, cannot, unable, yet to, unverified and the like) or a word of forgery are refused, so
     "verified the location but could not confirm the date" holds the story too.
  3. *The writer is never told the rule.* The passage names no tier and says nothing of what follows from an
     answer, and a hold is not put to the writer as a fault: a writer asked to mend it can answer that the
     story rests on no such evidence after all. For the same reason, what the first draft of a request said of
     it the retry cannot take back.
- **What a hold is.** A review task (HOLD) whose reason begins "The story rests on an image, audio or video of
  uncertain origin", shown in the console's queue. The cluster is written again when it has grown, which is
  when a strong source may have verified it. A re-write that rests on such evidence replaces nothing and counts
  as a refused try.
- **Where it runs.** Staging (`pipeline.story_prompt: "v4"`). Production writes with the third prompt and moves
  on the owner's word (B9 of the audit), as it did for the third (U-17). Until then ETH-09 is not in force in
  production.
- **What is not known.** How well a model answers the question. No real story has met the rule, so every answer
  of `central: true` on staging is to be read by hand, and the rule's recall cannot be measured until such
  stories exist.
- **Held by** `StoryMediaTest` (seven tests), `StoryRewriteTest.aReWriteThatRestsOnUnverifiedMediaReplacesNothing`,
  `StoryPromptTest.storyPromptFourIsThreeWithThePassageOnMediaAndItsField` and the prompt's pinned digest.
  Thirteen rule breaks were seen to fail.
- **Reversible.** `pipeline.story_prompt: "v3"` asks nothing and holds nothing. No schema change.

### DEV-35 · 2026-12-24 · EC-29, O-04, U-28 (sources in other languages: which, and how a headline gets into English)
- **What is asked.** O-04: "English interface; sources in any language GDELT translates." EC-29: a story first
  reported in another language is "processed from GDELT's translation metadata and source text; summary written
  in English, crediting the original outlet." The owner, U-28: "Build it now."
- **What GDELT's translated feed is** (measured 23 and 24 Dec). About 208,000 rows a day, three times the English
  file. Every headline is in its own language. GDELT's themes, names and places are in English, and that is all
  of its translation that it publishes: there is no translated headline.
- **Why "any language GDELT translates" cannot mean every article.** Today's prefilter reads the headline and
  keeps nothing of a file whose headlines are not English. Matched on GDELT's English reading, the keyword groups
  flag about 28,300 rows a day: about 700 requests at forty headlines a request, against a ceiling of 600 for
  everything production asks in a day.
- **What is built (slice 1, staging).** A job, `ingest_gdelt_translated`, reads the translated file of each
  quarter hour with a cursor of its own, and narrows it in three steps, of which only the last asks a model:
  1. the outlet has a tier in the owner's list;
  2. the keyword groups match what GDELT read in the article, in English;
  3. the headline is put into English by the fast model (`prompt.translate.v1`), a run's quarter hours together
     and forty to a request, and the English headline then has to match a keyword group itself, as every English
     headline has to.
  The article is stored with the English headline and its language. A side table, `article_translation` (V15),
  keeps the headline it was made from, the names GDELT read in it, and the model and prompt that made it.
- **Choices.**
  1. *Any language, but not any outlet.* The outlets are those the tier list names: about 1,020 rows a day, 276
     flagged, about 7 requests. A wider list is the owner's to approve, as the tier list is (asked on 24 Dec).
  2. *The model translates the headline and nothing else.* No article text is translated or stored.
  3. *An answer is checked for its form, not its meaning:* every headline once, one line, Latin letters, at most
     300 characters. Whether the English says what the headline said is read by hand on staging.
  4. *A translated headline says that it is one.* Every payload shows it as "… [translated from German]". Inside
     the engine it is stored and compared without the words. The app gets a label of its own before production.
  5. *The writer does not read these reports yet.* The story's checks look for every name and number in SOURCES,
     and a page in another language holds no English name. So a translated report is never fetched for the
     writer. A cluster whose reports are all translations is held, with the reason, and written when an English
     report joins it. A translated report does count as a source of the story.
  6. *Nothing is stored until every headline of the run's quarter hours has an answer.* When no model answers,
     the cursor stays and the files are read again; what is stored is not asked about twice. An answer the model
     gets wrong twice is passed over.
- **What is not built.** The writer and its checks for reports in other languages, with GDELT's English names
  as their ground (EC-29's "translation metadata and source text"); a label in the app; the test of the gate and
  the merge judge on translated headlines; production.
- **Measured with the shipped job** on the quarter hour of 10:30 UTC on 24 Dec: 3,049 rows, 31 from outlets with
  a tier, 18 flagged, one request, 1.9 seconds, 35 MB.
- **Held by** `TranslateTest` (14 tests) and the migration tests. 23 rule breaks were seen to fail.
- **Reversible.** `sources.gdelt.translated: false` reads nothing, and the side table stays empty. Production's
  profile does not switch it on.
- **After staging's first run with it (24 Dec, 12:01 UTC).** Ten quarter hours, 26,542 rows, 122 from outlets
  with a tier, 48 flagged and put into English, and 2 of the 48 matched a keyword group and were stored: one in
  twenty-four, which is the rate the English file's headlines match at. So the step that reads GDELT's metadata
  keeps far more than is stored, and what it leaves out is not known to be nothing. Two things changed at once:
  a request holds twenty headlines, not forty (forty took 7,570 of a request's 8,000 tokens, after a first try
  that used them all), and every translation is written to the run's log beside its headline, kept or not,
  because the 46 that were not kept were stored nowhere and could not be read.

### DEV-36 · 2026-12-24 · EC-29, U-28 (the writer reads reports in other languages, and what its checks read)
- **What is asked.** EC-29: "Processed from GDELT's translation metadata and source text; summary written in
  English, crediting the original outlet." And §9.8's checks, which the owner has kept as strict as they are
  (U-14): every number and every name of a story stands in its sources.
- **What stands in the way** (measured 24 Dec on GDELT's translated feed and on twelve real pages in six
  languages). A report in another language writes "Deutschland", "3,8 Prozent" and "Selenskyj", and an English
  story writes "Germany", "3.8 percent" and "Zelensky". Something has to say that the two are the same, and it
  cannot be the writer.
  - The headline as the fast model put it into English is a model's words. A model's words ground nothing that
    a model writes.
  - GDELT's names of people and organizations come out of a machine's translation of the article: "Antonio
    Coast" for António Costa, "Moses Erkan" for Musa Erkan, "Andrew Carla" for Andrei Karlov, "Jane Shaheen" and
    "Thomas Massey" for two members of the US Congress, and no person at all for an article headed with
    Zelensky's name. They cannot say how a name is spelled.
  - GDELT's places are names from a gazetteer, spelled as English spells them ("Germany", "Moscow, Moskva,
    Russia", "Izmir, Izmir, Turkey"). On the twelve pages they were the article's places.
- **What is built** (`prompt.story.v5`, staging only). Under the fifth story prompt the writer is given the
  reports whose headline is a translation: the page's own text, the outlet's own headline, the language, and the
  translated headline to read. It writes in English. The checks read the outlet's own words, as they do for an
  English report.
  - **A number** is read in its own digits and marks. A digit of any script is the digit it is. In a language
    that writes a decimal comma "3,8" is 3.8 and "1.500" is 1,500. On the real pages this changed the numbers it
    should ("9.900" in Portuguese, "2,5" and "3.000.000" in Turkish) and no other. A number in words, or in a
    unit English lacks, is not read, and a draft that converts it is refused.
  - **A place** may go by its English name where GDELT read the place in the article, in every form the places
    file knows ("German" where GDELT gives "Germany"). For an English report nothing changes: "Estonian" is
    still refused where the source writes only "Estonia".
  - **A person or an organization** is named only where the outlet's own words write the name as the story
    does. Otherwise the writer is told to say who they are ("the country's president").
  - **No quote** is taken from such a report. On the retry it is dropped (DEV-19).
  - **A page in a language written without spaces** (Chinese, Japanese, Thai) is read as an article: every two
    characters count as a word. Until now such a page counted as a few very long words and gave no text.
- **A deviation, to the strict side.** EC-29 names "GDELT's translation metadata" as what a story is processed
  from. Of that metadata only the places ground a name. So a story from reports in another script names places
  and describes people by their office, until an English report joins. Whether GDELT's names of people should
  count as well is the owner's to say, with what staging shows.
- **What it does not do.** A re-write still reads English reports only. The media hold reads only English words
  for "verified", so a report in another language verifies nothing and §18.3 holds the story. A page that is not
  UTF-8 is read as garbage and grounds nothing. One of the twelve real pages gave no text at all.
- **Held by** `StoryLanguageTest` (9 tests), `StoryPromptTest` and `TranslateTest`. 17 rule breaks were seen to
  fail.
- **Reversible.** `pipeline.story_prompt: "v4"` on staging, and the writer is given no translated report again.
  Production writes with the third prompt and reads English only. Both move only on the owner's word.
- **After its first real run (staging, 14:57 UTC on 24 Dec).** A Hungarian report of Euronews's, "Four tankers
  hit mines in the Strait of Hormuz, drone attacks halted Iraqi oil exports", passed the gate alone and was given
  to the writer with its page (496 words). The draft was refused for four numbers (four, three, two, eleven) and
  three names (Basra, Hormuz, American). The retry ran out of room, and the cluster is held.
  **Every one of the seven was true.** The page writes the numbers in words ("négy tanker") and the names in
  Hungarian ("Bászra", "Hormuzi-szoros", "amerikai"), and GDELT read neither Basra nor Hormuz nor the United
  States in it. The writer had been told to leave such numbers and names out, and wrote plain English instead.
  So as built, a story from reports in another language alone will seldom pass: a check that reads letters
  cannot tell that "négy tanker" is four tankers. What can is a reading by something that knows both languages,
  which is a different kind of check from §9.8's. Until the owner says which way to go, staging keeps the fifth
  prompt, so that further cases are seen; a foreign report still corroborates a story, as it did before.
- **After its second run (staging, 15:58 UTC), which corrects the point above.** The same cluster was taken up
  again and its story was written. The first draft was refused for the same seven facts. The retry, which is
  told which words were refused, wrote without them and passed every check: "Drone attacks on tankers halt Iraqi
  oil exports", from the Hungarian report alone, marked unconfirmed. So a story from reports in another language
  alone **does** get through, at the second request. What stands is true and vague: "a strait" for the Strait of
  Hormuz, "several oil tankers" for four, "a war studies institute", "a Belgian shipping-data company". Its key
  figures are a year, a date and an hour, because those were the digits the page had. It took two runs and four
  writer requests. In the same run the fold job joined it to the English story of the same event (Al Jazeera's,
  written at 12:54), so one story stands with the Hungarian report among its sources.
  "Seldom pass" was said from one run. The choice put to the owner is therefore among three: wait for an English
  report; keep such reduced stories; or build the second reading.
- **The owner's answer (U-30, 22:34 UTC on 24 Dec): "Wait for English".** Staging's writer is on the fourth
  prompt again and is given no translated report. The hold's reason now reads: "Every report of this event is in
  another language. Its story is written when a report in English joins it (U-30)." The fifth prompt, the reading
  of numbers in a language's own marks, the places GDELT read and the page reader for languages written without
  spaces all stay in the engine, held by `StoryLanguageTest` under a profile that names the fifth prompt. No
  profile does. They are where a later decision would start from.

### DEV-37 · 2026-12-24 · PIP-04, DEV-15, U-15, U-29 (a request the merge judge cannot answer)
- **What happened.** The merge job asks about six pairs in one request. In production's first two runs under
  `prompt.merge.v4` (13:03 and 14:28 UTC) the first request was the same six pairs, and the judge ran out of
  room on it both times: at 8,000 tokens, and again at 16,000 with twice the room. That took eight of the job's
  twelve minutes in each run, and each run settled 12 pairs where the first prompt settled about 40.
- **Why the same six.** The pairs of held acts are asked first, the closest first (U-15), and a request that gets
  no usable answer left its pairs where they were. The six are all hard ones, of three entangled subjects: the
  US and measles (losing the elimination status, a plan to regain it, the case count), the cyberattacks on US
  states, and the war in Ukraine. Nothing says which of the six the judge could not settle.
- **What is built.** A pair whose request came back with no usable answer is not put in a batch again.
  - After one such request it is asked **alone**, before the batches, two pairs a run, a held act's pair first.
  - After a second, alone, it is **not asked again** under that prompt. It stays waiting and ages out like a
    question that was never reached. Nothing is recorded as "different" that the judge did not say.
  - One pair that fails alone ends the asking alone for that run: it cost two full requests to learn.
  - When no model answers at all, that is the models' fault and no pair's: the batch is asked again as it is.
  - A later prompt is a new question, and what an earlier one could not answer does not count against it.
- **Where it is kept.** Migration V16, a side table: `cluster_pair_try` (the pair, how many times, under which
  prompt). The row goes with its pair.
- **Tried first** on a copy of production's state of 14:52 UTC, with a judge that fails as the real one did. V16
  applies, and its way down restores the schema exactly. The first run still loses the batch once; in the second
  one pair is given up; from the third the job settles 24 to 32 pairs a run in six requests.
- **Held by** four tests in `ClusterMergeTest` and the migration tests. 10 rule breaks were seen to fail.
- **Not changed.** What the judge is asked, six pairs a request, the pairs of held acts first, and that nothing
  merges without the judge's answer.

### DEV-38 · 2026-12-25 · §9.3 step 5, U-30, U-31 (one outlet is one source, whatever its edition)
- **Why.** Under U-30 a report in another language corroborates. An outlet's own edition in another language
  must not corroborate the outlet: Euronews in Spanish and Euronews in English are one source. §9.3 step 5 counts
  an outlet once, and the engine knew an outlet by its exact address, so `es.euronews.com` and `euronews.com`
  were two.
- **Measured (25 Dec).** In production's state no outlet with a tier stood under two addresses: it reads English
  only. On staging Euronews stood under eight, its own and seven editions'. And in two staging clusters the BBC's
  two addresses, `bbc.co.uk` and `bbc.com`, both counted as independent sources.
- **What is built.**
  - An article is stored under its outlet. A sub-site of a Tier 1 or Tier 2 outlet is that outlet
    (`SourceRules.outlet`), so every comparison of addresses that the engine already makes holds for editions.
    A primary source's hosts stay apart: the European Central Bank and the Commission both stand under
    `europa.eu`, and they are two sources. So does every host without a tier.
  - Where independent sources are counted as a cluster grows, the BBC's two addresses are one outlet.
- **What it does not do.** Rows already stored keep their address, so on staging an edition stored before this
  can still stand beside its outlet for the days its cluster stays open. Production has no such row: none of
  its 3,685 addresses is a sub-site of a Tier 1 or Tier 2 outlet (state of 10:17 UTC on 25 Dec).
- **Completed the same morning.** As first pushed, the BBC's two addresses were one outlet only where a cluster
  grows. A story's sources are counted in two more places, in SQL: where a cluster joins a story and where a
  story is folded into another. There the two addresses still counted twice. That mattered for U-31: the BBC's
  services in other languages publish under `bbc.com`, and they were 2 of the 7 rows of tiered outlets in three
  quarter hours of the translated feed. Both places now read an address as its outlet (`Clusterer.outletSql`).
  In production's state 21 clusters hold both addresses and three stories do; in none do both count as
  independent, because the one's report was a copy of the other's.
- **Held by** `NormalizeTest.aSubSiteOfATieredOutletIsThatOutlet`,
  `TranslateTest.anEditionInAnotherLanguageIsStoredAsItsOutlet`,
  `ClusterTest.independenceCountsOutletsWiresAndCopiesOnce`,
  `StoryAttachTest.theBbcsTwoAddressesAreOneOutletWhenAClusterJoinsAStory` and
  `StoryFoldTest.theBbcsTwoAddressesAreOneOutletWhenAStoryIsFolded`. Eleven rule breaks were seen to fail.

### DEV-39 · 2026-12-25 · §21.2, TST-02, TST-03 (the story test set: what a case holds, and what scores it)
- **Why a deviation.** §21.2 asks for 100 stories each for plot role, world system and magnitude, with labels
  that the owner corrects. The gate's set holds exactly what the gate reads, which is headlines. What the
  writer reads is the text of up to three articles, and that text is never stored (F-02). So a story case
  cannot hold the writer's input.
- **What a case holds.** One story as it stood: its own headline, deck and summary; the headlines and links
  of up to eight of its sources, the best tier first and one report an outlet; the gate's kind; and the twelve
  stories published before it, which it could have followed from. All of it is the engine's own text,
  headlines and links.
- **And the storylines of its time.** §10.1 tells an inciting incident from an escalation by one test: whether
  a storyline already captures the event. So the set holds the title and definition of every storyline of that
  state (133) with the time it was opened, and a case is read beside those opened before it was written, the
  newest forty, which is what the writer was given. The first set pushed held none; a labeler could not have
  applied the specification's own test, and the model asked again would have been told that no storyline existed.
- **The hundred.** `golden/story-v1.json`: a seeded random sample (seed 20261225) of the 113 stories that
  stood in production's state of 12:44 UTC on 25 Dec and were written under the owner's gate
  (`prompt.story.v2` and `v3`). The 56 older ones are left out: they were written under specification 1.0's
  gate, by a model since retired. `tools/worldstate/build_story_golden.py` draws them.
- **One sample, three sets.** A label gives a case its plot role, its world system, and levels of breadth,
  depth and durability; the class of magnitude follows from the levels by §10's rule. `StoryScore` counts
  agreement on the role and on the system, and the class exact and within one class, against §21.2's targets
  (75%, 85%, 70% and 95%).
- **Who reads what.** The labelers and the owner read the story's own text and its sources' headlines. So a
  label is a judgment of the event as the story tells it, made by people who read what the app's reader reads.
  - What the writer classed each story as is not in the set, and the gate's kind is not shown to a labeler:
    a label is made without sight of an answer it will score.
- **What will score it first.** What production's writer classed each of the hundred as, when it wrote the
  story from the articles. That takes no request. Two models wrote them (52 by Nemotron 3.5 Super VL, which
  writes now; 48 by Nemotron Ultra, withdrawn on 23 Dec), so the score is given for each.
- **Asked again (TST-03; the job `golden_story`, V17).** On staging each case is put to the deployed story
  prompt once for each pair of prompt and model. The request is the writer's own (`StoryJob.asking`), with the
  story's deck and summary standing where an article's text stood.
  - The answer is read as the story job reads a draft, with its one retry. The classes it gives are kept
    whether or not the draft passed the checks, and `usable` says which.
  - A few cases a run (`golden.story_cases_per_run`, five on staging), since a draft takes minutes. A case
    answered three times with no classes to read is left, and the score does not wait for it.
  - One model answers (`golden.story_model_tier`). On staging it is the fast tier's, Nemotron 3.5 Super VL:
    the model that writes production's stories since its own writer was withdrawn.
- **Nothing is asked before the labels are fixed.** The run starts nothing while the set is unlabelled, and
  its line says so. The hundred stories themselves were written before any label existed. What stands in for
  the order there is that nobody who labels a case sees what the writer classed it as.
- **What this cannot show.** A writer that misreads an article, and then classes its own misreading rightly,
  scores as right. The grounding checks look at that, and so does the spot-check of stories against their pages.
- **Grounding and voice** (§21.2's other two story sets) need no labels: they are the engine's checks on the
  same hundred, and the spot-check.
- **The file is read strictly.** A file that is half labelled is refused; so is a case that holds anything
  that could be an article: a field of text on a source or on the story, or a summary longer than a summary is.
- **Order (U-26).** The labelers run last, when nothing else of Phases 0 to 2 is open. Then the owner's
  correction, then the scores.
- **Held by** `GoldenStoryTest`. Twenty-one rule breaks were seen to fail.

### DEV-40 · 2026-12-25 · §10.1 to §10.3, §14.4, §17.1, §21.2 (the sixth story prompt: the owner's four rulings)
- **Why.** Scored against the owner's labels, what the writer itself classed the hundred stories as missed three
  of §21.2's four targets (plot role 0.45, world system 0.78, class of magnitude 0.59 exact). The misses were of
  kinds, and the owner ruled on each (U-37).
- **What.** `prompt.story.v6` is the fourth story prompt with one passage, RULINGS, placed before the passage on
  media. It holds four sentences in the owner's words:
  - the role: "A story about something that was already going on in the world is judged by that: an outbreak in
    its seventh month is an ESCALATION, even where the app has no storyline for it yet. INCITING INCIDENT is kept
    for the event that starts something." (U-33);
  - magnitude: "Score the event this story reports, not the larger matter it belongs to.";
  - the world system: "A measure one state takes against another in a conflict, such as a sanction or an entry
    ban, belongs to CONFLICT_SECURITY.";
  - certainty: "Where a source says likely, suspected or alleged, the story says so too, in its headline as well."
  - One line before them is the engineer's, and says only where they stand: read with the taxonomy and the house
    rules, and where they differ from either, the rulings stand. It narrows nothing.
- **Built on the fourth, not the fifth.** Its writer is asked about media of uncertain origin, and is given no
  report in another language: the owner chose to wait for English (U-30). `readsLanguages` is now true of the
  fifth prompt alone, where it had been true of "the fifth and every later one".
- **Where.** `staging.json` writes with it (`pipeline.story_prompt: "v6"`), and the story set is put to it there,
  five cases a run (`golden_story`). Production writes with the fourth and moves only on the owner's word.
- **What no program checks.** The role, the system and the magnitude are scored by the story set and by nothing
  on a single draft. Whether a draft kept its source's hedge is checked by no program at all; it is read by hand.
- **A shipped prompt never changes.** The first five keep their digests, and the sixth has its own.
- **Held by** `StoryPromptTest.theSixthStoryPromptIsTheFourthWithTheOwnersFourRulings`,
  `theShippedStoryPromptsKeepTheirText` and `theProfileChoosesTheStoryPromptAndAnUnknownValueIsRefused`, and by
  `GateTest.theDefinitionSwitchPicksTheGateAndStoryPrompts`. Six rule breaks were seen to fail.

### DEV-41 · 2026-12-26 · §10.1, §14.13, §17.2 (a value of the taxonomy is read however a draft spells it)
- **Why.** Under the sixth story prompt, three of the first 26 requests on staging were refused with "primary_role
  is missing or not a plot role". Under the first five prompts no request ever was: none of 325 on staging, none
  of 706 in production. The sixth carries the owner's ruling in the owner's words, and those spell the role as a
  reader sees it (§17.2): "INCITING INCIDENT". The stored value has an underscore. One case of the story set,
  answered so on the draft and on its retry, was left with no classes at all.
- **What.** `storedValue` reads a value of the taxonomy in any case, and with spaces or hyphens where the stored
  value has underscores. The story job reads a draft's role, system, velocity, player kinds and confidence with
  it, and the story set reads a draft's classes with it.
- **What stays.** A word that is none of the values is refused as before. The refusal now says what was written
  and names the values there are, so the retry can choose one; before, it said only that something was wrong.
  The set file's own labels are still read letter for letter.
- **Not a looser check.** No fact, number, name or limit is read differently. This is the line DEV-19 drew: a
  fault of form does not lose a story.
- **What is not known.** What those three drafts wrote: an answer is not kept. The spelling is the likely cause,
  not a seen one. From here on the refusal's own text says what was written.
- **Held by** `StoriesTest.aRoleIsReadHoweverTheDraftSpellsIt` and
  `GoldenStoryTest.theClassesOfADraftAreReadHoweverItSpellsThem`. Four rule breaks were seen to fail.

### DEV-42 · 2026-12-26 · §14.1, §14.13, DEV-16, DEV-32 (the room a request may have)
- **Why.** The owner's writer, Nemotron Ultra, has answered 404 since 23 Dec, so the fast model writes on both
  profiles. It thinks through far more tokens a draft than Ultra did: 11,447 in the middle of its drafts that
  passed, against Ultra's 4,835. The engine let no request have more than 16,000.
- **Measured (2026-12-26, both profiles' states, the 194 drafts asked of that model).**
  - 61 first requests (31%) were cut off at 16,000.
  - The retry was then asked for less thought in the same room (DEV-16). It was cut off again 30 times in 60.
    When it passed it took as many tokens (7,740 to 15,518) as a first request does: asking for less thought
    does not make this model think less.
  - 21 of 32 retries after a refused draft were cut off as well. A retry carries the reasons, and the model
    thinks about those too.
  - So 51 of the 194 drafts (26%) were lost to the limit, with nothing wrong in them. On the story set, three
    of the first fourteen cases went the same way.
  - The 16,000 was this engine's own limit. OpenRouter's list gives that model 131,072 tokens an answer.
- **What.**
  - `models.token_budget_ceiling`: the most room one request may have, from 16,000 to 40,000. Unset, it is
    16,000.
  - The one retry gets twice the room whatever the first answer was refused for, up to the ceiling. Before,
    only the retry of a cut-off answer did.
  - Where no more room can be given, the retry is still asked for less thought.
- **Staging first.** `staging.json` gives every request three times its prompt's tokens (a first draft 24,000)
  and lets one request have 32,000. Production keeps twice and 16,000 until staging's runs show what the room
  does: whether the model stops when it is done or thinks into whatever room it has, and what a draft then
  takes in minutes.
- **What it costs.** Nothing in requests or money: free requests are counted, not their tokens. It costs time.
  That model gave 64 to 75 tokens a second on 24 and 25 Dec (the middle of 121 requests), so 32,000 tokens
  take seven to eight minutes of the ten a request has (DEV-32). At its slowest tenth, 50 a second, they would
  not fit.
- **Not known yet.** How much room the cut-off drafts needed: nothing above 16,000 was ever allowed.
- **Whose decision.** The engineer's, as DEV-16 was: every model is free, and no prompt, check or model moves.
  Production's move is told to the owner with staging's numbers.
- **Staging's first run with the room** (`00e6cb6`, 01:28 to 02:30 UTC on 26 Dec). None of its 13 drafts was
  cut off, where about four would have been at 16,000. Three took 16,034, 21,629 and 21,974 tokens and finished
  in their first request. The other ten took 4,910 to 14,670, as drafts did before: the model does not think
  into the room it is given. The longest request took 4.6 minutes. The story set's job asked its ten cases in
  29 minutes with 12 requests, against 33 and 34 minutes with 13 and 14 requests in the two runs before, and
  every case was answered.
- **Production's move** (`7309ab0`, the same day). The owner's file now gives both profiles three times a
  prompt's tokens and 32,000 for one request, and staging's own setting is taken out. Production's two runs on
  `00e6cb6` before it (01:15 and 01:35 UTC) were clean. One staging run is a small sample; what speaks for
  moving on it is that no draft in thirteen is unlikely by chance (under one in a hundred at the old rate), and
  that the change gives a draft more time and takes nothing away.
- **Held by** `ModelClientTest.aRetryAfterARefusalGetsTwiceTheRoom`,
  `ModelClientTest.whereTheProfileRaisesTheCeilingACutOffAnswerGetsTheRoom` and
  `StoriesTest.aDraftTheModelCouldNotFinishIsTriedAgainAtLaterRuns`. Six rule breaks were seen to fail.

### DEV-43 · 2026-12-26 · §10.1 to §10.3, §14.4, §21.2 (the writer is given Chapter 10 as it was written)
- **What was found.** The story set scores the writer against labels made by labelers who were given Chapter
  10's tables in full: each plot role with its definition, its test and its example, all that each world system
  covers, and what each level of magnitude measures (`drafts/story-labelers-brief-2.md`). The story prompt has
  carried, since its first version, the roles' definitions alone, shortened; a shorter list for each system;
  and the levels without what they measure. §14.4 says the TAXONOMY holds the "plot roles, systems, magnitude
  rubric, vocabularies". The shortening was the engineer's (P2.4), and no test held the prompt to the chapter.
  So the writer was scored on tests it had never been shown.
- **How it was found.** The sixth prompt (the owner's four rulings, U-37) after 30 of the set's stories, on
  staging:

  | | Sixth prompt | The writer's own classes, same 30 | Target |
  |---|---|---|---|
  | Plot role | 17 (0.57) | 12 (0.40) | 0.75 |
  | World system | 20 (0.67) | 23 (0.77) | 0.85 |
  | Class of magnitude, exact | 18 (0.60) | 15 (0.50) | 0.70 |
  | Within one class | 29 (0.97) | 29 (0.97) | 0.95 |

  - Nine of its 13 wrong roles are stories the labels call an ESCALATION. It called six an INCITING INCIDENT,
    two a WORLD DETAIL and one a turning point. §10.1's examples draw that very line: "The first state requires
    AI systems to disclose themselves" against "A third state passes a disclosure law".
  - Six of its ten wrong systems were filed under POWER_GOVERNANCE, where a government or a court acted on a
    data breach, a conflict, a right or the supply of energy. The chapter's list for each system is longer than
    the prompt's was ("elections as institutions", "public administration", "policing as institution" and
    "surveillance" were among the words dropped). Whether the full lists change those answers is not known.
  - Ten of its twelve wrong classes are too high, one of them by two classes. Depth is the level it sets
    highest above the labels (0.57 on average; breadth 0.17, durability 0.20), and "how much their lives
    change" is what the prompt left out of it.
- **The sanctions sentence did not work.** It is U-37's third ruling, in the engineer's wording as the owner
  chose it. Of four stories about sanctions answered, one came right by it (the EU taking a refinery off its
  list), one stayed under government (Nigeria's listing of a nurse and four firms), and two that the writer
  had right came out wrong: the EU's 22nd package, and Florida's measure against Ireland, which the labels file
  under government. It stands in the seventh prompt as the owner chose it. New wording is the owner's.
- **What.** `prompt.story.v7` is the sixth with the three passages as the specification wrote them. Nothing
  else differs, and no definition, test or example in it is the engineer's. Staging writes with it and the
  story set scores it there, from its first story again. Production writes with the fourth until the owner's
  word.
- **What it means for the scores so far.** The first score (0.45, 0.78, 0.59, 0.99) and the sixth prompt's 30
  stand as measured. They measured a writer that had not been shown the tests.
- **Not known.** Whether the tables close the gap. The seventh prompt's runs say.
- **Whose decision.** The engineer's: the prompt is brought to the specification as written, on staging, as a
  candidate that is scored and not deployed (DEV-18). The owner is told.
- **Held by** `StoryPromptTest.theSeventhStoryPromptGivesTheTaxonomyAsTheSpecificationWroteIt`, which pins the
  chapter's words, `theShippedStoryPromptsKeepTheirText` and
  `theProfileChoosesTheStoryPromptAndAnUnknownValueIsRefused`. Seven rule breaks were seen to fail.

### DEV-44 · 2026-12-26 · §10.1, §14.4, U-33 (the owner's ruling on the plot role, asked as a question)
- **What the seventh prompt showed.** Its first 15 stories of the set (staging, 02:49 to 04:09 UTC), beside the
  sixth's answers on the same 15 and the writer's own classes:

  | | Seventh | Sixth | As written | Target |
  |---|---|---|---|---|
  | Plot role | 8 | 10 | 5 | 0.75 |
  | World system | 9 | 7 | 10 | 0.85 |
  | Class of magnitude, exact | 11 | 10 | 7 | 0.70 |

  Fifteen stories are few, and two either way is within what changes between askings. What they do not show is
  the role getting better. The writer called eight of the 15 an INCITING INCIDENT where the labels have two, and
  six of its seven wrong roles are stories already going on that it called one.
- **Why the chapter's tables did not mend the role.** §10.1's test for an inciting incident is "No existing
  storyline captures it". Read against the app's list, that is the reading the owner overruled (U-33), and 81 of
  the set's 100 stories opened a storyline of their own. The ruling stands in the prompt as a sentence, and the
  writer follows the test.
- **What the labelers did.** Their brief said how the ruling meets the app's list: "where the story's own text
  shows that what it reports was already going on in the world, that is a storyline already underway too,
  whether or not the app's list holds it." Their notes show them asking that of each story: "the text says an
  April 2026 list of 48 preceded it, so the designations were already going on"; "the text calls it the
  commission's regular review, so the wage floor's rise was already going on and this starts nothing new".
- **What.** `prompt.story.v8` is the seventh with one passage and one field.
  - The writer answers first, in `classification.underway`: was what this story reports already going on in the
    world before this event? It says yes where SOURCES themselves show it, whatever the app's list holds, and
    where it matches the story to a storyline. A yes gives the words, or the storyline, that show it.
  - A draft that says yes and calls the story an INCITING INCIDENT is refused, with the reason, as a draft that
    goes against the gate's kind is. So is one that matches a storyline and says no, and one that leaves the
    question unanswered.
  - Nothing of the answer is stored. The story set's job writes it to the run's log beside the role, case by
    case, so that a wrong role can be told from a wrong answer.
- **Whose words.** The ruling, and the role it keeps an inciting incident for, are the owner's. The passage's
  own sentences and the check are the engineer's. They say what the labelers' brief said, in the prompt's terms.
  It is a candidate on staging (DEV-18), scored and not deployed, and the owner is shown the passage as it
  stands.
- **What it may cost.** A story that starts something, whose sources also speak of what came before, may now be
  kept from the role it should have. The labels have 11 inciting incidents in the hundred against 68
  escalations.
- **The world system is still short**, and no one sentence would mend it: the seventh's six wrong systems are
  six different confusions (privacy or cybersecurity, a legislature's act or what it is about, energy as
  climate or as a utility). Nothing is proposed for it yet.
- **Held by** `StoryUnderwayTest` (five tests) and
  `StoryPromptTest.theEighthStoryPromptAsksWhetherTheMatterWasAlreadyGoingOn`. Ten rule breaks were seen to
  fail.

### DEV-45 · 2026-12-26 · U-33, DEV-44 (the question asked of the matter, and staging's pace)
- **What the eighth prompt showed.** Its first 15 stories of the set (staging, 04:24 to 05:31 UTC), beside the
  earlier prompts on the same 15:

  | | Eighth | Seventh | Sixth | As written | Target |
  |---|---|---|---|---|---|
  | Plot role | 11 | 8 | 10 | 5 | 0.75 |
  | World system | 11 | 9 | 7 | 10 | 0.85 |
  | Class of magnitude, exact | 12 | 11 | 10 | 7 | 0.70 |

  The question moved the role. The run's log gives each case's answer beside its role. Eleven said "already
  going on" and chose ESCALATION (ten) or WORLD DETAIL (one); four said no and chose INCITING INCIDENT.
- **Its four wrong roles are of two kinds.**
  - Two said no where the labels have an escalation: the Federal Reserve's rate rise, which its source sets down
    to "persistent inflation", and Türkiye's wage rise, which its source calls the commission's "regular
    review". The event was new, so "was what this story reports already going on" was read of the event alone.
  - Two said yes and chose ESCALATION where the labels have a world detail: a resolution of congratulation, and
    a refinery taken off a sanctions list. Neither raises the stakes of anything.
- **What.** `prompt.story.v9` is the eighth with its question's passage reworded. It asks whether the event was
  "a further step in something that was already going on in the world before it"; says what a step is ("the
  event continues it, repeats it, answers it or adds to it"); keeps "no" for a story whose sources show nothing
  of the kind; and says to choose among the other roles "by their tests". The field, its place in the shape and
  the checks are the eighth's.
- **Whose words.** The engineer's, as the eighth's passage was; the ruling is the owner's. The four verbs come
  from the reasons the labelers' notes gave on the stories read so far. So the set's first 30 stories are not a
  fair test of this wording, and the 70 after them are.
- **Staging's pace, for the days the set is scored.** A run spent 39 to 49 of staging's 400 requests a day, 12
  to 18 of them on the set, so a hundred cases took more than a day's requests. Staging now asks the merge judge
  2 requests a run (it was 10) and the gate 3 (the owner's file gives 12), which leaves a run at about 29. Its
  own queue of clusters is read more slowly meanwhile. Both go back when the set is scored (`staging.json`,
  `_pace`).
- **What the ninth showed** (24 stories, two runs, to 08:32 UTC). Plot role 16 right, world system 17, class of
  magnitude 20; the eighth on the same 24: 18, 18 and 18. The reworded question is no better. Four roles differ
  between the two: the wage rise came right under the ninth, and three that the eighth had right came wrong.
  Two of those three were called a POSSIBLE TURNING POINT, a role the eighth never chose in 29 stories and the
  owner said not to loosen; "by their tests" is the likeliest cause, since a turning point's test is the
  loosest of the seven. So staging writes with the eighth again, and the eighth is the one carried through the
  hundred. The ninth stays in the engine as a scored candidate.
- **What it says about the measure.** Between two prompts that differ in one passage, about one role in six
  came out differently on the same stories. A difference of two or three stories in thirty between candidates
  is not a finding.
- **Held by** `StoryPromptTest.theNinthStoryPromptAsksItOfTheMatterAndNotOfTheEventAlone`, the prompts' digests
  and `ClusterMergeTest.eachProfileDeploysItsOwnJudge`. Seven rule breaks were seen to fail.

### DEV-46 · 2026-12-27 · §20.2, §21.2, U-33, U-40 (the plot role's target: a recorded deviation)
- **Changed.** §21.2 sets 0.75 for agreement on the plot role, and Phase 2's done-when (§20.2) asks that the
  golden sets meet their targets. Phase 2 closes with the plot role at 0.68: `prompt.story.v8`, answered by
  Nemotron 3.5 Super VL, on the hundred stories of `story-v1` (27 Dec). The owner's word (U-40): "Record a
  deviation".
- **Why the target is not reached.**
  - *What the measure is since the owner's ruling.* By U-33 a story about something already going on in the
    world is an ESCALATION whether or not the app holds a storyline for it, and 68 of the hundred labels are
    ESCALATION. That answer every time would have 68 as well, so the sum alone says little; where the errors
    lie says more. As production wrote them the hundred had 45 roles right and called 41 stories an inciting
    incident; the eighth prompt has 68 right and calls 24 so, 10 of them rightly (11 are, by the labels).
  - *Wording* took it from 0.45 to 0.68 over four prompts (DEV-40, DEV-43, DEV-44, DEV-45) and then stopped:
    the last rewording was no better, and two similar prompts give the same role on 28 stories of 36.
  - *Asking again* gains nothing: the answer two of three prompts gave was right on 19 roles of 30, where the
    eighth alone had 20.
  - *Another model* cannot be scored today. Every free model tried that is not NVIDIA's is limited by its own
    provider most of the time (GLM-5.3 answered none of ten requests, Particle-1 8 of 38, INTELLECT-4 one of
    five), and O-11 keeps the engine to free models.
- **What stands in its place.** The set stays the measure. Every later story prompt and every model is scored
  on it before production moves (TST-03, LLM-10), with the role read by label as well as in sum: under the
  eighth prompt an inciting incident is found 10 times in 11, an escalation 50 in 68, a world detail 4 in 9, a
  foreshadowing 3 in 8, a turning point 1 in 2 and a fallout 0 in 2. A free model that answers can be put to
  the set in about a day (`golden.story_model_tier`; each model's answers are kept under its own run).
- **What it does not cover.** The world system (0.78 against 0.85) is not part of this deviation: the owner's
  reading (U-38) is scored first, as the tenth prompt (DEV-47). The class of magnitude meets both of its
  targets (0.76 exact against 0.70, and 1.00 within one class against 0.95).
- **Shown to the owner and not chosen, for a later day:** giving the writer the store's earlier headlines on
  the same matter, so that "already going on" can be seen and not only judged; the specification's two
  requests, classify apart from write (§9.7, DEV-10), for which the allowance has room today; and a patient
  trial of a rate-limited model.
- **Where the counts are.** The log's rows of 26 and 27 Dec, and the closing section of
  `docs/history/2026-12-24-world-state-phases-audit.md`.

### DEV-47 · 2026-12-27 · §10.2, §14.4, §21.2, U-38 (the tenth story prompt: the owner's ruling on the world system)
- **Changed.** `prompt.story.v10` is the eighth prompt with a fifth ruling of the owner's beside the four of
  U-37, in the owner's words: "The world system. Choose it by what the event changes or governs, not by the kind
  of body that acted." The passage's first line says five where it said four. Nothing else differs from the
  eighth: the question of U-33, Chapter 10's tables, the ruling on sanctions and the checks are as they were.
  It is not built on the ninth.
- **Why.** Under the eighth prompt the world system stood at 0.78 on the hundred against a target of 0.85, and
  one pattern carried it: 14 of the 22 wrong systems were a story filed under POWER_GOVERNANCE that the owner's
  labels file by what the act is about (RIGHTS_SOCIETY five times, LABOR_ECONOMY three, INFRASTRUCTURE_CITIES
  and INFORMATION_MEDIA twice each, CONFLICT_SECURITY and TECH_AI once), and none went the other way. Each
  labeler had written the same reason unprompted. §10.2 lists POWER_GOVERNANCE as "Governments, legislatures,
  courts, elections as institutions", which the prompt has shown in full since the seventh; the writer still
  filed a farm law or a state's law on AI by the body that passed it. A sentence that narrows a test is a
  ruling, so it was put to the owner first (U-38).
- **What is not changed, and why.** The ruling on sanctions (U-37) stays in its words. Under the eighth prompt
  all 13 stories about sanctions in the set were filed as the labels file them: ten under CONFLICT_SECURITY
  and three under POWER_GOVERNANCE. No example from the test's stories stands in the passage.
- **How it is tried.** Staging writes with it and the story set is put to it (`golden_story`), with staging's
  pace lowered for the day as it was for the eighth (`_pace`). The eighth prompt's hundred answers are kept
  under their own run, so the two are read side by side: the system first, then whether the role and the class
  held (the eighth: 68, 78 and 76 right, all 100 within one class). Production writes with the eighth (U-39)
  and moves to the tenth only on the owner's word.
- **What it came to (27 Dec, 10:12 UTC; all hundred stories, answered by Super VL).**

  | | plot role | world system | class of magnitude, exact | within one class |
  |---|---|---|---|---|
  | target (§21.2) | 0.75 | 0.85 | 0.70 | 0.95 |
  | as the stories were written | 0.45 | 0.78 | 0.59 | 0.99 |
  | the eighth prompt | 0.68 | 0.78 | 0.76 | 1.00 |
  | the tenth prompt | 0.67 | **0.83** | 0.73 | 1.00 |

  - *The ruling did what it was for.* Stories filed under POWER_GOVERNANCE that the labels file elsewhere: 14
    under the eighth, 5 under the tenth. Of those 14, eight are now filed as the labels file them, two are
    wrong another way and four are still under POWER_GOVERNANCE.
  - *It went too far three times.* Three stories the labels do file under POWER_GOVERNANCE are filed elsewhere
    (the eighth: none), two of them about sanctions; and one sanctions story went the other way. So of the 13
    sanctions stories ten are filed as the labels file them, where the eighth had all 13.
  - *The net is five stories*, eleven gained and six lost. On the 70 stories not read while the prompts were
    written the system is right 62 times (0.89) against the eighth's 54 (0.77); on the 30 that were read, 21
    against 24. Eleven against six is a lean, not a proof: a hundred stories cannot say more.
  - *The rest held.* The role is one story lower (67 against 68) and the class three (73 against 76, above its
    target). 98 of 100 drafts passed every check, as under the eighth. 118 requests, 4 of them empty, 46 over
    16,000 tokens; the tenth is 84 characters longer than the eighth, so a draft takes what it took.
  - **The target of 0.85 is missed by two stories.** The nine other wrong systems are of mixed kinds (four of
    them a cyberattack, or a defence against one, filed by what it struck), and a sentence written for them
    would be written to the test's stories. Whether production moves to the tenth, and whether what is left of
    the miss is a deviation, are the owner's: asked 27 Dec.
- **Held by** `StoryPromptTest.theTenthStoryPromptCarriesTheOwnersRulingOnTheWorldSystem`, the prompts' digests
  and the profiles' pins. Eight rule breaks were seen to fail.


### DEV-48 · 2026-12-27 · ARC-20, DEV-03 (an upload that broke off must not stop every later save)
- **What happened.** Staging's run of 02:52 to 03:46 UTC on 27 Dec did its work, 13 cases of the story set among
  it, and failed at its last step: "The state file could not be saved: Uploading worldstate.db.gz.next did not
  answer: request timed out". By design nothing was published, and the next run redoes the work. But the upload
  had left a file on the release: `worldstate.db.gz.next`, 27,116,579 bytes, in the state "starter".
- **What such a file does.** GitHub keeps a file whose upload broke off, refuses every later upload of the same
  name (422) and does not show the file in the release itself: at 03:48 UTC `GET /releases/tags/<tag>` listed 13
  assets without it, and `GET /releases/<id>/assets` showed it. The publisher looked for a leftover `.next` only
  in the release's own list, so it could never have cleared this one. Every later run would have done its work
  and failed at the same step, until someone deleted the file by hand; one bad upload on production's state
  release would do the same there.
- **Changed.** An upload that GitHub refuses as already there (422), or that gets no answer, is made once more:
  the publisher waits five seconds, reads the release's list of assets, which shows such files, deletes whatever
  stands under the name and uploads again. A second refusal or silence is reported as before, with "(tried
  twice)". An answer of any other kind is not tried again. The old file is still deleted only after its
  replacement is up. The run command's publishers take the run's own pause, so no test waits.
- **What it does not change.** The time an upload may take: 60 seconds for a file of 27 MB, which normally
  takes a few.
- **The leftover on staging** could not be deleted from the engineer's session, which may not delete release
  files. The first run with this change clears it, and that is the change's first live test.
- **What the first run after it showed, and a correction (04:58 UTC).** The run saved its state and the leftover
  was gone, but the publisher's note of a second try is not in its log: the first upload of the name was
  accepted. So the file had been removed by then, or does not refuse a new upload of its name; which of the two
  is not known. "Refuses every later upload of the same name", above, was said from what GitHub does with a name
  that an uploaded file holds, and no refusal was seen here. What is measured: at 03:48 UTC the file was there,
  in the state "starter" and absent from the release itself; the upload at 04:57 was accepted at the first try;
  that save took 17 seconds where one takes about 5. The change is kept for what it certainly does: an upload
  that gets no answer is made once more, and on a save that goes well it makes no call.
- **Held by** `PublishTest` (a file left half uploaded is cleared; an upload with no answer is made once more;
  a second silence is reported and the old file stands; another kind of refusal is not tried again) and
  `RunTest.aStateFileLeftHalfUploadedDoesNotStopTheNextRunFromSaving`. The tests' GitHub shows such a file where
  GitHub does. Four rule breaks were seen to fail.

### DEV-49 · 2026-12-27 · ARC-20, DEV-03 (an upload that gets no answer twice must not lose the run)
- **What happened.** Production's run of 07:07 UTC on 27 Dec did seventeen minutes of work and lost it at its
  last step. Its log, at 07:26:00: "note: Uploading worldstate.db.gz.next did not answer: request timed out What
  the release holds as worldstate.db.gz.next is deleted and the upload made once more."; and at 07:27:06: "The
  state file could not be saved: Uploading worldstate.db.gz.next did not answer: request timed out (tried twice)
  Nothing was published; the next run redoes this run's work." So DEV-48's second try ran for the first time, and
  it was not enough: both uploads of the 38 MB file waited the transport's whole 60 seconds, five seconds apart.
  The next run (08:22 UTC) read the old state, did the work again and saved at its first try. It is the second
  run lost this way in four hours (staging's of 03:46 UTC was the first); none is known before 27 Dec.
- **What is not known.** Why the uploads went unanswered: GitHub's upload service slow or stalled for two
  minutes, or the connection gone bad. Both tries went through the same client, which keeps its connection and
  speaks HTTP/2 where the server does. An upload takes a few seconds as a rule, so 60 were not too few for one
  that was moving.
- **Changed.** (1) A try after the first goes out apart: on a connection of its own, over HTTP/1.1, with 180
  seconds for the answer to begin instead of 60 (`HttpCall.apart`, `ReleasePublisher.UPLOAD_APART`). That meets
  both readings: a connection gone bad is not used again, and a slow service has three times as long. (2) There
  is a third try, 30 seconds after the second fails. Before each later try the release's list of assets is read
  and whatever stands under the name deleted, as DEV-48 has it. A third refusal or silence is reported, with
  "(tried three times)". (3) The first try is as it was: it is the path that has worked every other time.
- **What it costs.** Nothing on a save that goes well. On one that goes badly, up to 60 + 5 + 180 + 30 + 180
  seconds, 7.6 minutes, before the run gives up; the workflow allows a job 120 minutes.
- **What it does not change.** A run whose state cannot be saved still publishes nothing and loses its work,
  its model requests among it: the provider has counted them, and the engine's count for the day has not. The
  state file grows by about 0.2 MB a run (production's is 38.2 MB), and the larger it is the longer an upload
  is exposed.
- **Also learned.** The publisher's `note:` lines are in a run's log: production's shows one. So their absence
  from staging's log of 04:58 UTC does mean what DEV-48's correction says, that the first upload was accepted.
- **Held by** `PublishTest` (a later try goes out apart; a second silence is followed by a third try half a
  minute later; a third silence is reported and the old file stands) and by `JdkTransportTest` against a server on
  the machine: a call apart waits its own time for the answer to begin, opens a connection of its own and does not
  offer HTTP/2. The baseline is in the same test: two plain calls share one connection, and a plain call offers
  HTTP/2. Seven rule breaks were seen to fail, and the transport's tests ran 25 times without a failure.

### DEV-50 · 2026-12-27 · §20.2, §21.2, U-38, U-41 (production writes with the tenth prompt; the world system's target is a recorded deviation)
- **Changed.** Production writes with `prompt.story.v10` (`production.json`). §21.2 sets 0.85 for agreement on
  the world system, and Phase 2's done-when (§20.2) asks that the golden sets meet their targets. Phase 2 closes
  with the world system at 0.83: the tenth prompt, answered by Nemotron 3.5 Super VL, on the hundred stories of
  `story-v1` (27 Dec; DEV-47 has the table). The owner's word (U-41): "Tenth, record the miss".
- **Why the target is not reached.** The one pattern that carried the miss is mostly gone: a story filed under
  POWER_GOVERNANCE for the body that acted, 14 times under the eighth prompt and 5 under the tenth. What is left
  is 17 wrong systems of mixed kinds: those 5; 3 the other way, where the ruling went too far; and 9 others,
  four of them a cyberattack or a defence against one filed by what it struck. No one sentence moves them that
  is not written to the test's own stories. Another model cannot be scored today (DEV-46).
- **What the move costs, as the owner was shown.** One role (67 against 68), three classes (73 against 76, above
  the target of 0.70), and three of the 13 sanctions stories, which the eighth had all filed as the labels do.
- **A correction to what the owner was told.** The question said the tenth is 84 characters longer, "so stories
  take the same time to write". That was said from the prompt's length. Measured on the set, a draft's answer is
  about 7 percent longer by the median: 13,951 tokens over 114 drafts against the eighth's 12,981 over 117,
  some 13 seconds on a draft of about three minutes. The story job has 25 minutes and production has written at
  most three stories in a run since 21 Dec, so the queue is not slowed; the sentence was still not measured.
- **What came first.**
  1. The set answered in full under the tenth: 98 of 100 drafts passed every check, as under the eighth.
  2. The pace, above.
  3. Nothing stored depends on the prompt's name: a story keeps the name of the prompt that wrote it, and no
     waiting cluster is read again when the story prompt moves.
  4. A dry run under production's profile on a copy of production's state of 09:52 UTC on 27 Dec, with its
     newest story taken out so that its cluster waits again: a passing draft became a story under
     `prompt.story.v10` in two requests (the owner's writer model answers 404, the model behind it writes), with
     24,000 tokens of room; the request carries the rulings, Chapter 10's tests, U-33's question and the
     question about media; the stories payload was built and the state's integrity held. A draft that said the
     matter was already going on and called the story an inciting incident was refused twice and held.
  5. The tests that name production's prompt moved with it.
- **What did not come first.** Staging wrote no live story with the tenth: its gate, slowed for the day while
  the set was scored, passed no cluster. So the tenth's prose is known from the set's drafts, which are checked
  and not kept, and production's first story under it is the first to be read against its sources.
- **What stands in the target's place.** The set stays the measure. Every later story prompt and every model is
  scored on it before production moves, with the system read by kind as well as in sum: wrongly under
  POWER_GOVERNANCE, the other way, and the sanctions stories.
- **Held by** `StoryPromptTest`, `GateTest` and `StoryMediaTest`, which name each profile's prompt, and the
  prompts' digests. One rule break (production's profile back on the eighth) was seen to fail three tests.

### DEV-51 · 2026-12-27 · §7.5, HND-12, DAT-04, U-42 (a part of a published story corrected on the owner's word, ahead of Phase 7)
- **Changed.** `pipeline.story_corrections` names a story, one of its text fields, the words to replace, the
  words that replace them and a note of what was wrong. The story job makes each correction before anything
  else, once. The owner's word (U-42): "Correct it now". §7.5 is Phase 7's by the plan (HND-01 to HND-20); this
  part of it is built ahead of its phase, and only this part.
- **Why now.** Production published a sentence that is false, and none of §9.8's checks could have refused it:
  every name and number of it is in the sources (the log's rows of 27 Dec). Nothing in the engine could change
  a published sentence.
- **What a correction does.**
  1. The new words go through the checks a draft's do: the words of Chapter 17; their numbers and, in the
     summary, their names against the story's own sources, read again (§7.5: "re-runs grounding checks"); and
     the field's length. A field that was past its limit already may stay as far past it, never further.
  2. The story as it stood is kept in `story_revision`, with the reason and the note (DAT-04: nothing is deleted).
  3. The story's status becomes CORRECTED, its version goes up by one and its `updated_at` is the run's time.
  4. A `tag_event` of the owner's holds the old words, the new words, the note and the date: §7.5's "dated
     note", kept for the reader's surface that Phase 7 builds.
  A correction that cannot be made changes nothing and is said in the run's log at every run until the profile
  is put right. One that is made is found made at every later run, which reads no page for it.
- **What a reader of stories sees.** Every reader asks for the stories that stand (`StoryFold.standing`), which
  now reads LIVE or CORRECTED, as the specification's own index does. So a corrected story stays in the payload
  and can be joined, folded and re-written like any other. The payload carries the corrected text and no new
  field, so the app already installed reads it as before; the note for the reader waits for an app build.
- **What is not built.** RETRACTED; the reader's note; a correction to the key figures, the quote or a tag (a
  text field only); and what a correction means for forecast nodes. Those are Phase 7's.
- **A re-write's kept copy** is made by the same function now (`StoryRewrite.keep`), where it was a stretch of
  the re-write's own code.
- **Tried before any profile names a correction.** On two copies of production's state of 09:52 UTC on 27 Dec,
  with the story's two pages read by the engine's own fetcher. The correction of the Maharashtra story as it is
  to be made was made in one run: the summary went from 169 words to 189, the status to CORRECTED, one revision
  and one event of the owner's were kept, and the payload held 14 stories before and after, the corrected
  sentence among them; the next run read nothing and changed nothing. The same correction with a number the
  page does not hold (31,221 for 30,221) was refused at both runs with "These numbers are not in SOURCES:
  31,221" and changed nothing.
- **Order.** The engine first, with no correction named in either profile. Production's one correction follows
  in a later push, after staging's run and production's own with this engine are read.
- **A correction that only takes words away (U-45, 27 Dec).** The switch took a correction for made as soon as
  its new words stood in the field, and that test came first because new words may hold the old ones. Where the
  old words hold the new, as when "The CDC said" is dropped from a sentence, the new stand there before
  anything is done, so the correction was passed over without a word. The rehearsal on a copy of production's
  state showed it before the entry was pushed. Now a correction is made already when its new words stand in the
  field and its old words do not, or are part of the new.
- **A wrongly named speaker is corrected when it is found (U-47, 28 Dec).** Until then each correction waited
  for the owner's word (U-42). Since the owner's "Yes", a sentence that gives a speaker what the source states
  itself, or one speaker another's words, is corrected without asking first, and the owner is told afterwards.
  Nothing of the switch changes: the entry is written, rehearsed and pinned as before, and the story job makes
  it. Every other kind of correction still waits for the owner's word.
- **A correction hides no truth (U-48, 28 Dec).** The owner's condition: "Only if it doesn't cover the truth". A
  sentence is corrected only where it does not tell the truth, and the new words hide none of what the story's
  reports bear out. Before a correction the point is read in the story's other reports, not only in the page
  the sentence came from: the first words for the Kyiv story were true to that one page and would have left
  out what the strike did. The engine's check cannot do this reading. It grounds the names and numbers of the
  new words in the three pages it reads, which for a story that has gained reports are not the ones the
  sentence came from.
- **A speaker's claim said in the story's own voice goes back to the speaker (U-50, 28 Dec).** Production's story
  of the India-US interim trade agreement said the deal was concluded and that it gives exporters a competitive
  edge in the US market, in its headline, cover line, crawl, summary and broadcast script. The report it was
  written from has a minister say that negotiations were substantially concluded and that the agreement gives the
  labour-intensive sector a competitive edge. Five entries: the three short lines say what was concluded; the
  summary's sentence ends ", the minister said" and no longer names a market he did not name; the script's
  sentence names him by his office. The judge of who said what cannot find this kind: it reads only sentences
  that name a speaker. Rehearsed on a copy of production's state of 12:35 UTC: five parts made, the summary at
  213 words and the script at 60, no other story touched.
- **Such a claim is corrected when it is found (U-51, 28 Dec).** The owner: "Correct when found, as long as it's
  the truth". So the two kinds of who said what stand alike: a speaker given what the sources do not have them
  say (U-47), and a speaker's claim said as plain fact. Each is corrected in a correction's order and the owner
  told afterwards, with the words before and after. New production stories are read by hand for both.
- **First under U-51: the story of the strikes on Cuba (28 Dec).** Found by reading production's stories of the
  last two days for the other kind, with an aid that shows each line naming no speaker beside its closest
  passage where that passage is someone's statement (`claims.py`, scratch; it cannot read a page that refuses a
  plain request, so it is no more than an aid). The story's headline said "United States launched airstrikes on
  Cuba, targeting drone and missile program", and its broadcast script that the strikes targeted "the
  country's drone and missile program". All its reports were read on the point: the agency's report, in three
  of them, has the president say he was using the strikes to target the program and adds in its own voice
  that "it was not clear if Cuba has such capabilities"; the fourth relays "The US says ... targeting drones
  and missiles that it claims could threaten its security"; the fifth, a partisan page, states the program as
  fact around the president's statement. Two entries: the headline now reads "..., saying it targeted a drone
  and missile program", and the script's sentence gives the aim to the administration and keeps the attack on
  the naval shipyard, which the agency reports itself, as the story's own. The summary already gave the claim
  to the president. Not added, because a correction adds no fact: the agency's own doubt that such a program
  exists. **The whole pass:** production's fifteen stories published since 26 Dec 12:00 UTC, twenty-one lines
  shown by the aid. One is this headline. Twenty were read beside their passages and stand: a report's own
  account, or a named body's act or figure that the story also names (the CDC's data, the Congolese
  government's count, Al Jazeera's own demand). Two things seen and left, since neither is untrue: the
  life-expectancy story gives as plain figures two details its page credits to other outlets' reporting of the
  CDC's data; the Ebola story's headline gives the death toll without "Congo says", which its deck does say.
- **U-52 (28 Dec, about 21:45 UTC): "Correct when found".** A line that says what none of the story's reports
  say is corrected when it is found, as a wrongly named speaker and a claim said as plain fact are, and the
  owner is told afterwards. **First under it, with U-51: the story of the Christmas cyberattacks** (production,
  13:42 UTC on 28 Dec). Its headline and crawl said "Cyberattacks hit Chinese and South Korean payment systems"
  and its deck "Hackers used AI tools to breach corporate payment systems in China and South Korea during the
  Christmas holidays." The story has eight reports. Seven were read on both points, four of them with the
  engine's own reader; the eighth, moneycontrol.com's, answers that reader with a 403 here and was left alone,
  and the story was not written from it. No report says South Korea's payment systems were hit. The agency
  report, which two outlets carry, has a university's portal breached and suspicious activity on the customs
  service's declaration platform. Bloomberg's first report relays Caixin that a wider wave of attacks on
  financial systems since late September "affected entities" in South Korea among seven places, and another
  says "similar breaches" were reported there. The story's own summary gives South Korea the university and the
  customs service. And every report gives the AI tools to a Caixin report that cites industry sources; the
  agency adds that AI "was suspected" in at least two incidents. Four entries: the headline and the crawl now
  read "... hit Chinese payment systems and South Korean institutions"; the deck names what was targeted in
  each country in the reports' words and ends "a Caixin report said AI tools were used in China"; the script's
  second sentence gives the tools to the Caixin report and the personal data to South Korea. Not added, because
  a correction adds no fact: the agency's "suspected in at least two incidents". Seen and left: two summary
  sentences and the script's third state what Caixin and Bloomberg reported without naming them.
- **Found under U-47 on 29 Dec, in three of the six stories production wrote at 21:46 and 23:16 UTC the day
  before.** (1) "India Adds Record 51.69 GW Renewable Capacity in 2026": the script had "The ministry said grid
  limits and limited storage still force frequent curtailment of solar and wind power." The report gives the
  ministry its figures and the minister his words of August, and then says in its own voice "However, grid,
  flexibility, and transmission constraints amid limited battery storage force India to frequently curtail
  solar and wind power capacity." The sentence now stands without the ministry, as the summary already had it.
  This is the fault the repair step was built for, a report's own remark in a speaker's mouth, and the remark
  is one the speaker would not make. (2) "Nevada lawmakers respond to U.S. airstrikes on Cuba": the deck had
  "Three members ... said the strikes lacked congressional authorization and called for cabinet secretaries to
  testify." The three are a senator and two representatives; the call for the two secretaries to testify is a
  fourth member's, Sen. Catherine Cortez Masto's, in the second report, and none of the three makes it. The
  deck now gives it to her. (3) "Minnesota, Iowa and New Mexico lawmakers react to Cuba airstrikes": the script
  had "The lawmakers said Congress must demand answers when it takes power in January", one sentence after
  naming the senator who defended the strikes; the reports have a state party chair say "When the new Congress
  takes power on January 3rd, Democrats will demand answers", and New Mexico's members say as much. It now
  reads "Democrats said they will demand answers when the new Congress takes power in January." And its summary
  gave "Democratic lawmakers" the words that the strikes put service members and civilians in harm's way,
  which are that party chair's: "Democratic lawmakers" became "Democrats", which all of them are.
- **Found under U-52 on 29 Dec: "US Stocks Dip After Airstrikes on Cuba"** (production, 00:44 UTC). Three
  reports; the two it was written from were read, and the third gives the engine's reader no text (its site's
  robots file refuses it) and was left alone. (1) The summary and the script had the Cuban president order
  American diplomats out of Havana. The report: "Cuban President Miguel Diaz-Canel denied that his country has
  acquired or developed offensive weapons. Cuba also accused the U.S. of violating international law and ordered
  American diplomats out of Havana." The denial is his and the order is Cuba's, and both lines now say so. (2)
  The summary said the new chip export controls "take effect on Friday"; the report says they "will become law
  on Friday", and when they take effect no report says. It now reads "become law". (3) The world line gave the
  airstrikes "an immediate, muted decline in US stock and chip prices". The report gives the stocks' fall to
  the strikes, and says of the chipmakers that "their shares began to slump after" the president said he would
  not sign the export controls. The line now speaks of stock prices only. Seen and left: "Financial experts
  said ... but noted that investor reaction to the Cuba strikes was relatively muted compared with the start of
  the US war in Iran", where the comparison is the report's own and an analyst it quotes says markets were
  "taking the Cuba news in stride".
- **Found under U-52 on 29 Dec: "US Naval Blockade Keeps 53 Iranian Tankers Stranded"** (production, 03:51
  UTC). Both its reports were read. (1) The world line said the fall in Iran's crude exports is "tightening
  global oil supply". Neither report speaks of the world's supply, of prices or of the market at all; the clause
  is gone and the rest of the line, which they do report, stays. (2) The script had "The shipping group says no
  crude tanker has left the Gulf of Oman since July." The count is United Against Nuclear Iran's, "the US-based
  advocacy group" in the report and "the advocacy group" in the story's own summary; the script now says "An
  advocacy group says". Seen and left: the summary states that the exports have fallen to effectively zero and
  what they were worth, which the report has from another newspaper's reporting, unnamed.
- **Found on 29 Dec by the judge, and then read by hand: the script of "Russia strikes Ukraine power plants
  after Trump ceasefire statement"** (production, 26 Dec; no longer in the reader's list). The story was put to
  the judge of who said what as a case of the bench (DEV-57), every line shown. It put up one sentence that was
  no fault on record: "Ukrainian officials confirmed the attacks and said the capital was left without power."
  All three of the story's reports were read again. In the two it was written from, the officials are given
  the attacks, and that the city was left without power (or "plunged into darkness") is "According to reports
  on social media", as the story's own summary has it. The third, a BBC report a Kenyan paper carried the next
  morning, has Kyiv's mayor on the water supply and no word of power. The readings by hand of 28 Dec had
  gone through a deck and a summary and never a script's sentence that names a speaker. Corrected under U-47:
  "..., and reports on social media said the capital was left without power." Read beside it, the script's next
  sentence said as plain fact that the United States has begun monitoring the truce from its European Command,
  which both of those reports give to Davyd Arakhamia, "who heads the parliamentary faction of Ukraine's ruling
  party", and the summary gives to him too; the third report does not speak of it. Corrected under U-51 with
  those words.
- **Found under U-52 on 29 Dec: the script of "Dewa expands Dubai clean energy storage with solar and battery
  projects"** (production, 10:48 UTC; in the reader's list). The script's first sentence said the authority "is
  adding battery, molten salt and pumped storage to its solar park". The story has two reports, which are one
  text carried by two outlets; both were read. They place the pumped-storage plant in Hatta, and put at the solar
  park the battery of its seventh phase and the molten salt of its fourth. Corrected to "Dubai Electricity and
  Water Authority is expanding clean energy storage with batteries, molten salt and pumped-storage hydropower.",
  which is what the story's own summary says. Seen and left in the same story: the script gives a figure of the
  International Energy Agency without naming it, as the summary does name it; the world line sets the authority's
  projects beside that figure; the story is a company's own account of its projects, carried by a state news
  agency, with one new act in it (a preferred bidder chosen).
- **Found on 29 Dec by the reader of every line, and then read by hand: two lines of two stories.** Both
  stories were put to `prompt.lines.v1` as cases of the bench (DEV-57).
  *The world line of "Russia strikes Ukraine power plants after Trump ceasefire statement"* said the attacks
  "cut power to Kyiv and Kharkiv and bring US European Command into monitoring the energy ceasefire". All three
  reports were read (one that morning; it answers no request now). None says power was cut in Kharkiv, where a
  power station "came under attack". That Kyiv was left without power is "according to reports on social media".
  The monitoring of the truce is what a faction leader said had begun; no report says the attacks brought it
  about. Nothing of the line is borne out, so it takes the words a world line has where nothing can be said:
  "Too early to say." The story is outside the reader's list.
  *The script of "Bengal sweep, women's quota law and trade deals mark Modi's 2026"* said India "signed trade
  pacts worth more than USD 60 trillion". Its two reports are one text, and both were read: the pacts "connect
  Indian businesses to markets with a combined economic value of more than USD 60 trillion". Corrected to
  "India also signed trade pacts with the US, the EU and Canada, markets with a combined economic value of more
  than USD 60 trillion." Seen and left: the first story's script has "Russian missiles hit thermal power stations
  in Kharkiv and Kyiv", where the reports have the stations "attacked" and "struck" and name missiles only for
  the capital.
- **Found on 29 Dec in two of production's six stories of 16:48 and 18:33 UTC**, each read for all three kinds
  beside its reports.
  *"India sanctions 1,177 crore for 11,864 EV chargers"*: the summary's last sentence said "In the current
  phase, 238 locations have been approved in 20 clusters", with memorandums done for 99 and pending for 139. Of
  its two reports one has those figures, and has them for Uttar Pradesh: "For instance, the Uttar Pradesh
  Renewable Energy Development Agency ... was developing public electric vehicle charging stations on a large
  scale across the State". Corrected under U-52 by putting the place back: "In Uttar Pradesh, 238 locations
  have been approved in 20 clusters in the current phase, ...". Seen and left: "a review meeting in New Delhi",
  where New Delhi is the reports' dateline.
  *"Bushfires across Australia trigger blackouts and evacuation orders"*: the summary gave its opening sentence
  to cedarnews.net. It is the opening of dailymail.com's report. cedarnews.net's page, read too, holds a
  headline and one sentence on precautionary power cuts, and it gave the run no text. Corrected under U-47:
  "..., according to dailymail.com."
- **Found on 30 Dec in one of production's three stories of 22:15 and 23:38 UTC on 29 Dec**, each read for all
  three kinds beside its reports.
  *"Trump Administration Issues Emergency Orders to Keep Coal Plants Running in Five States"*, two sentences of
  the script; both of its reports read with the engine's reader. "Nearly 25 gigawatts of coal capacity have been
  kept from retirement since January." The one report that has the figure gives it as an Energy Department
  spokesperson's words: "Since President Trump's inauguration, nearly 25 gigawatts of coal-fired electric
  generating and other dispatchable resources have been saved from going offline". The script made it coal's
  alone and dated it from January. Corrected under U-52 with the report's words and its speaker: "The department
  says nearly 25 gigawatts of coal-fired and other dispatchable resources have been saved from going offline
  since President Trump's inauguration." "Critics note the orders let plants exceed pollution limits." Neither
  report has a critic; one says in its own voice that the orders allow "regional power grid operators to push
  past normal pollution limits". Corrected under U-47: "The orders let plants exceed normal pollution limits."
  Seen and left: the summary's "Officials also cited cyberattack threats", where the report has states declaring
  emergencies over possible sabotage of the grid, and not the department giving it as a reason for these orders.
- **Found on 30 Dec, 03:20 to 04:00 UTC: five corrections in four stories.** Two lines were put up by the reader
  of every line when their stories were put to it as cases of the bench (DEV-57), and were then read by hand
  beside every report of the story that can be read. Three were found by hand in production's four stories of
  02:28 and 03:00 UTC.
  *"Bushfires across Australia trigger blackouts and evacuation orders"*, the crawl: "ESCALATION Bushfires force
  blackouts across Australia". The report has "at least 100,000 Aussies across two states" facing blackouts; it
  is the fires that are in every state and territory. The hand reading of 29 Dec had passed the crawl. Corrected
  under U-52: "... blackouts in two Australian states".
  *"Sherritt shares jump 90% after US airstrikes in Havana"*, the script: "The stock later settled at a 67 per
  cent gain." That was its level at 1:08 p.m., and the reading of 29 Dec had left "settled" as loose. The report
  has since given the close, "Shares ended the session 75 per cent higher at $0.35", so the line no longer says
  what happened. Corrected under U-52 with the report's words: "Shares ended the session 75 per cent higher."
  The summary's sentence, which gives the level with its hour, stands. The story's other page gives no text.
  *"Karnataka bans canal water for crops, blocks power for new borewells as drought worsens"*, the script:
  "Fifty to sixty wells per sub-district have already run dry." In four of the story's five reports it is the
  chief minister's figure, "I have received information that 50 to 60 borewells have already become defunct in
  every taluk", and one says of it: "That figure is his, and it has not been independently checked." The fifth
  page could not be read from here. Corrected under U-51: "He says fifty to sixty borewells in each sub-district
  are no longer working." Seen and left: "bans" in the headline and "has banned" in the script, where the chief
  minister said so to reporters and one report found no written order; the summary's "according to reports from
  December 28 and 29"; and "The reports reviewed did not mention compensation ...", a report's own remark carried
  over. Two passages of the summary rest on the page that could not be read (the Malenadu region; the Union
  government and the appointments sought).
  *"New state laws take effect Friday, raising minimum wages and regulating AI"*, two corrections. The summary
  told Friday's laws as done: "took effect", "increased", "rose", "became", "began". The report, read in all
  three of its copies, begins "The start of a new year on Friday means hundreds of new laws are taking effect",
  and the story's own headline and script have the present. Corrected under U-52: each verb is in the present
  with its day, and one clause is gone, "became the first states to", where the report calls the two laws "among
  the furthest-reaching". The script had "Illinois and New York require AI developers to create safety protocols
  with independent audits"; the report gives the audits to Illinois alone. Corrected under U-52: "..., and
  Illinois also requires independent audits." Seen and left: the script's "affecting 6.6 million workers", the
  Economic Policy Institute's projection, which the summary names.
- **Found on 30 Dec, 06:20 to 07:00 UTC: "Russian missiles hit Kyiv hours before US-brokered ceasefire"**
  (production, 04:16 UTC; written first as urgent). Seven of its nine reports were read; two pages gave an error.
  *The summary*: "... Zelenskyy warned that Russia had 70 missiles ready and urged residents to stock water and
  heed alerts." In each of the four reports that have it: "Authorities in Kyiv had earlier on Tuesday recommended
  people stock at least three days of water as Zelenskyy said Moscow had 70 missiles ready"; the president's
  own words are "heed missile alerts". Corrected under U-47: "... and urged residents to heed alerts, and Kyiv
  authorities recommended stocking water." A first wording with "at least three days of water" was refused in
  rehearsal: it took the summary to 225 words, and a summary holds 120 to 220.
  *The script*: "At least four explosions hit a social services building and a garage complex ...". The reports
  have at least four explosions heard by reporters and, by the mayor's account, one strike that hit the building
  and falling drone debris that hit the garage complex. Corrected under U-52: "At least four explosions were
  heard. A strike hit a social services building and drone debris hit a garage complex, with no immediate
  casualties reported." Seen and left: the world line, which weighs.
- **Found on 30 Dec, 09:20 to 09:45 UTC: "Singapore raises cyber threat alert after AI-enabled attacks hit
  airport, banks"** (production, 08:06 UTC), two sentences of the summary. Twenty of its twenty-three reports were
  read; three pages gave no text.
  "The Cyber Security Agency of Singapore issued the alert on December 23, saying threats are intensifying ...".
  The three pages the story was written from give the alert no date; 23 December is the day of an open letter by
  the commissioner of cybersecurity, whose words these are. Two of the story's other reports date it: "the CSA
  raised the National Cyber Threat Alert Level on Dec 21". Corrected under U-52: "The Cyber Security Agency
  raised the alert on December 21; Singapore's commissioner of cybersecurity wrote on December 23 that threats
  are intensifying and business as usual cannot continue." Two longer wordings were refused in rehearsal for the
  summary's length (216 words as written; 120 to 220 allowed).
  "Most recently, Maybank Singapore detected suspicious activity on December 24 ...". The reports name the
  breaches made known on 29 December as the latest. Corrected under U-52: the two words are gone.
  Seen and left: the script's first sentence, which has the alert follow the lottery's and the bank's breaches
  as one report has it, though the alert's date is earlier than both; the script's "Officials say AI tools are
  helping hackers attack faster across the Asia-Pacific", where officials said the attacks use AI tools and the
  speed and the region are an expert's and the report's own; the world line.
- **Held by** `StoryCorrectionTest` (seven tests) and `StoryRewriteTest.whatARewriteReplacesIsKeptWithItsPlayersAndGroups`.
  Thirty rule breaks were seen to fail.

- **Found on 31 Dec at about 00:30 UTC, in four of the seven stories production wrote between 18:58 and 23:54 UTC
  on 30 Dec; eight corrections (U-47, U-52).** Each of the seven was read line by line beside all its reports that
  can be read (31 reports; two give an error from here, and their stories' other reports were read).
  - The French parliament's websites, one (U-47): the prime minister was given the report's own statement that
    the two websites were knocked offline. The reports have him say that France faces a wave of cyberattacks.
    - summary: "The websites of France's National Assembly and legislative elections portal were knocked offline overnight by a cyberattack, Prime Minister Sébastien Lecornu said on Wednesday." → "The websites of France's National Assembly and legislative elections portal were knocked offline overnight by a cyberattack, and Prime Minister Sébastien Lecornu said on Wednesday that France faces a wave of cyberattacks."
  - Google's stolen code, three (U-47): "Experts warn" and "Security experts warn", where no report has an expert
    say it and one outlet says it in its own voice; and a count of users given to the company, which the report
    gives itself.
    - broadcast script: "Experts warn the stolen code could be used to bypass safety guardrails." → "The stolen code could be used to bypass safety guardrails, according to dailymail.com."
    - summary: "Security experts warn that the stolen code could be used to create uncensored versions of the AI that bypass safety guardrails designed to prevent harmful outputs." → "The stolen code could be used to create uncensored versions of the AI that bypass safety guardrails designed to prevent harmful outputs, according to dailymail.com."
    - summary: "The models are used by approximately 130 million Americans, according to Alphabet." → "The models are used by approximately 130 million Americans, according to dailymail.com."
  - The German court and the two women at Frankfurt airport, three (U-52): the court was said to have ordered
    their entry. No report has that: the migration office let them enter (after the ruling by one report, in
    November by another).
    - deck: "Federal Constitutional Court finds accelerated border procedures violated two Somali women's right to legal protection, orders their entry into Germany." → "Federal Constitutional Court finds accelerated border procedures violated two Somali women's right to legal protection; they have been allowed to enter Germany."
    - cover line: "Court orders entry for two women" → "Court backs two asylum seekers"
    - broadcast script: "The court ordered their entry into Germany." → "The Federal Office for Migration and Refugees granted them permission to enter Germany."
  - Cuba, one (U-47): the secretary of state was given the president's words about the secretary's talks.
    - summary: "US Secretary of State Marco Rubio said Washington’s goal is democratic elections, not domination, and reported “extremely good talks” with unnamed Cuban figures, identified by media as Raul Guillermo Rodriguez Castro." → "US Secretary of State Marco Rubio said Washington’s goal is democratic elections, not domination, and Trump said Rubio had held “extremely good talks” with unnamed Cuban figures, identified by media as Raul Guillermo Rodriguez Castro."
  Rehearsed from a file on a copy of production's state of 23:56 UTC with the stories' real pages: all eight were
  made, the four stories read CORRECTED, and the other 244 stories were unchanged.
  **Two things were put to the owner and not corrected**, because they are none of the three kinds: a line that a
  later report of the same story overtakes. The French story says in two lines that no claim of data theft has
  been made, as two of its reports do; a later one has the hacker claim 35 million lines of data from the two
  sites. The Karnataka story tells a minister's "likely to release around Rs 4,000 crore within days"; later
  reports of the story have the Centre approve Rs 3,957.83 crore and release Rs 2,762.27 crore after a deduction.

### DEV-52 · 2026-12-27 · §9.8, U-43 (a judge of who said what, measured as a candidate that refuses nothing)
- **Changed.** A new job, `speaker_screen`, after the fold and before the golden sets. Where
  `pipeline.speaker_screen_per_run` is set (staging: 4; production does not set it), it puts that many standing
  stories of the last seven days a run to the fast model, the newest first and each once: for every sentence of
  the deck and the summary, whose words are these in the story's sources, read again? The judge
  (`prompt.speaker.v1`) answers none, theirs, the report's, another's or nowhere. What it says is kept in
  `story_screen` (migration 18): how many sentences were put to it, how many it would not give to their
  speaker, and for each of those the sentence, whose the judge says it is, the source's words it read and
  whether those words stand in that source. The owner's word (U-43): "Measure a candidate".
- **It refuses nothing.** No story is changed, held or refused by it, and nothing reads its table but the
  measurement. A published story is a draft that passed every check, so what the judge puts up among them is
  what such a check would have refused.
- **Why a judge, and not a count of shared words.** On 27 Dec the count of words
  (`tools/worldstate/attribution_screen.py`) found the Maharashtra sentence and missed the second fault: "Modi
  said" before a sentence the source states in its own voice, right after his quotation ends. The name stands
  beside the words, and standing beside is not saying. It also put up five sound sentences, where a source marks
  a speaker's words only with "he said", takes a place for a speaker or sums up a list. Whose a sentence is has
  to be read.
- **Why a job of its own, and not a step of the writer's.** The story job's requests, time and tests stay as
  they are. And the judge reads stories already published, so staging's stories of the last days are judged
  within a day or two, where a step of the writer's would wait for new drafts, a few a day.
- **What it costs.** One request a story where the model answers, two where its first answer cannot be read;
  four stories a run on staging, whose ceiling is 400 requests a day. Up to three pages a story are fetched
  again. Where no model answers at all the run asks no more, and that story waits for a later run; an answer
  that cannot be read twice is kept as the judge's failure with that story, which is not asked again.
- **Not tried on a real model before it shipped.** This session holds no key. The prompt's first real answers
  are staging's; if they are poor a second version follows, and the first stays pinned as what was tried.
  Rehearsed on a copy of staging's state of 11:24 UTC with the stories' real pages and a stand-in for the model:
  the schema went from 17 to 18, each run took four stories at one request each (5,900 to 14,500 characters, 7
  to 11 sentences, two or three sources), eight rows were kept in two runs and no story was touched.
- **What the owner is brought after a few days.** Every sentence the judge put up, read by hand against its
  passage: how many are faults and how many are sound; and beside it what the count of words puts up on the
  same stories. Before a judge could ever refuse a draft it would need a golden set of its own, with blind
  labelers and the owner's word (DEV-43's rule).
- **The first wording's first answers, and a second wording (27 Dec).** Staging's run of 13:22 UTC put four
  stories to `prompt.speaker.v1`. Each was answered at the first request, in 3,701 to 8,072 tokens of the 9,000
  a request had. Of three stories it put up nothing; two of those had been read by hand as sound. Of the fourth
  (France's decree on drought damage) it put up eight of ten sentences as "the report's", and none of the eight
  says that anyone said anything: for a sentence with no speaker that the source states in its own voice, both
  "none" and "the report's" can be read into the first wording. `prompt.speaker.v2` has the judge read each
  sentence alone first and name its speaker; only a sentence with a speaker is looked for in the sources, and an
  answer in which "no speaker" and "none" do not go together is refused and asked for once more. Its room is
  5,000 tokens (15,000 a request). The first wording stays pinned as what was tried and its four rows stay; every
  story is put to the second. The wording was changed on what it got wrong in four stories, so the count brought
  to the owner is of stories judged after.
- **The judge is shown what the writer was shown.** The first build read today's choice of three among all of a
  story's articles. Measured on 27 Dec: for 8 of 54 standing stories of a week on staging, and 13 of 70 in
  production, those are other articles than the story was written from, because the story has gained reports
  since. The screen now reads the articles that were fetched together when the story was last written
  (`SpeakerScreenJob.writtenFrom`). A page can also give less later than it gave the writer: production's
  correction met one that gave 206 words where it had given 534 (the log, 27 Dec). A story one of whose sources
  gives under four fifths of the words it gave then is set apart with a note and not put to the judge, because
  what the judge would say of it says nothing of the writer. So is a story written from a report in another
  language, and one with no fetch on record.
- **The second wording's first put-ups, read by hand (27 Dec: eight stories, 72 sentences).** It put up 7
  sentences in 3 stories, and none of the seven is false in substance.
  - Five are in one story that relays a ministry's review of its year. The source quotes the ministry, states the
    next figure in its own voice and quotes the ministry again; the story gives each figure to the ministry. By
    the letter the judge is right: the source gives those sentences to no one. In substance the ministry did say
    them.
  - One gives a broadcaster the news that its own bureau was closed, which the source states in its own voice
    beside the broadcaster's statement. The judge called it "nowhere"; by its own terms it is "the report's".
  - One is a sentence that sums up four speakers, each of whom the sources do have saying it: a false alarm.

  So the letter of this rule, which is the rule that catches production's second fault, also puts up a sound
  story that relays one statement. Whether a check that refuses should hold a draft to the letter or to the
  substance is the owner's to say when the counts are in; every put-up is read both ways until then.
- **What the judge catches is measured by a planted sentence.** No story it has read holds a fault, and
  production's two are not staging's. So each request now carries one sentence made to be wrong: a sentence of
  the story that names no speaker is given to a speaker another of its sentences names ("…, the ministry said."),
  in the request and nowhere else. That is the make of both of production's faults. What the judge says of it is
  kept apart, marked as a plant with whether it was caught, and never counted among the story's own; no story
  holds it and nothing publishes it. Tried on staging's state of 15:15 UTC, the rule makes a plant for 40 of the
  60 newest stories. A plant can be true by chance, so one the judge lets pass is read by hand before it counts
  as a miss. It costs no request.
- **A request that was never made is no answer (27 Dec, fixed forward).** Staging's run of 21:17 UTC found the
  day's ceiling of requests used up. The screen kept four stories as "No usable answer: Today's ceiling of 400
  model requests is used up.", and the re-draft job kept one as "No draft passed the checks: Today's ceiling
  ...". A story with a row is not asked about again, so five stories would have been lost to the measure. Both
  jobs told a service that is down from an answer, and neither told a request that could not be sent from one.
  Now both go by the story job's own rule (`StoryJob.waitsForTheNextRun`): nothing is kept, the run asks no
  more, and the story waits. A retry the ceiling stops is no refused draft either.
- **Every article a story was written from is read again (27 Dec, fixed forward).** The same run set one story
  apart as having an article in another language. It has none: it was written from the BBC's two addresses,
  and since DEV-54 today's choice of pages takes one article an outlet, so one of the two was missing. Of the
  stories of seven days, two of staging's 51 and one of production's 69 were written from such a pair. The
  screen and the re-draft job now read every article a story was written from: the choice was made when it was
  written.
- **The rows those faults left are dropped by the jobs themselves** at their next run (`dropUnread`): a row
  whose note names a request that was never made, and a row that names another language where none of the
  story's articles is in one. Six on staging; production runs neither job and has none. A row the judge's own
  failure left stays, and so does a story that does have an article in another language. Rehearsed on a copy
  of staging's state of 21:22 UTC with the stories' real pages: four rows dropped and those four stories put
  to the judge; two rows dropped and those two stories given to the writer, the second from its three pages.
- **The pages are the text's own (28 Dec, fixed forward).** The judge is shown the pages a story was written
  from, and those were taken to be its sources' latest fetch before the story's last change. But a re-write that
  is tried and refused fetches newer reports and changes no text, and a cluster that joins moves the last change
  past that fetch. "Ukraine records Russian ceasefire violations as truce begins", written on 24 Dec from three
  pages, was put beside the two pages of such a try of 25 Dec: four of its eight sentences were put up, each
  found in no source, and its re-draft was made from the wrong pages as well. Now the pages are those fetched at
  the instant the text was written, which is the story's publication or its latest re-write; what a correction
  reads does not count. A row made beside a page the story was not written from is dropped by the job, so the
  story is judged again. A row shown fewer of its pages stays, since a copy is passed over and not recorded
  (DEV-54). Counted on staging's state of 03:11 UTC: of 31 judged rows of the second wording and 7 of re-drafts,
  that story's two are the only ones made beside other pages, so the counts given before stand.
- **A report given its own words is read as sound (28 Dec).** The judge calls a sentence "the report's" when the
  source states it in its own voice, and so it puts up "..., according to a Euronews report" as it puts up "...,
  the minister said". The first is sound. What a source states itself may be given to that source, and the
  corrections the owner approved are written so (U-45: "The report said the deals ..."; U-46: "The outlet said
  the order ..."). Of the 22 sentences the judge had put up in 37 published stories, ten were false alarms, and
  seven of the ten were of this make.
  - The reading is the engine's (`SpeakerJudge.reportsOwn`). The judge's prompt and its answers are as they were.
  - A sentence is read so only where the judge calls it "the report's", the words it read stand in the source it
    names, and the sentence's speaker is one of three: that source's outlet by name; "reports" or "a report";
    or "the report", "the outlet" or "the article" in a story that names no other report or paper than its
    outlets'.
  - An outlet's name is matched whole and against the source the judge read. "The State" is not
    thestatesmanonline.com, and a sentence that gives one outlet what another states stays put up.
  - "Official reports", "the agency" and "the broadcaster" stay put up: each can be someone the source has
    speaking.
  - A row's `put_up` is still the judge's own count. A sentence read so is kept in the row with its mark
    (`reports_own`), and each job counts them under that name, so that each can be read by hand. Rows made
    before are not changed.
  - The stored findings, read through the engine's rule: five of the seven are a report's own (Syria's three,
    two of Iran's shutdown); a sixth is one if its source was the outlet it names, which a row made before
    does not say; the seventh is not, since the judge's words for it do not stand in the source. Neither of
    the two sentences false in substance is read so, and none of the ten right by the letter.
  - A planted sentence is never given to "reports" either: it would be true.
  - Limits. "The report" after a paper the story names in other words ("the fund's outlook ... the report
    said") is read as the news report. A "the report's" the judge gives wrongly is taken at its word where its
    words stand.
- **Held by** `SpeakerJudgeTest` (twenty tests), `SpeakerRedraftTest` (nine) and `RunTest`, which names the jobs
  of a run. Sixty-two rule breaks were seen to fail, thirty of them for the five points above.

### DEV-53 · 2026-12-27 · §14.2 house rule 2, §17 (whose words a sentence may be given to: the eleventh story prompt)
- **Changed.** `prompt.story.v11` is the tenth with one passage, SPEAKERS, before the checks. It says who
  "whoever stated them" is in house rule 2 ("Attribute figures to whoever stated them"): the one SOURCES give the
  words to. A sentence says that a person or a body said something only where a source gives those words to
  them; what a source states in its own voice is written without a speaker or given to the outlet; and what a
  source has a speaker say is not joined to what it states elsewhere. Staging writes with it. Production writes
  with the tenth until the owner's word.
- **Why.** On 27 Dec production published three sentences that give a speaker what the source states itself, in
  the five stories it wrote that day: the Maharashtra sentence, corrected on the owner's word; "Modi said the
  deals ..."; and "The CDC said U.S. life expectancy remains ...". Two of them are in the three stories written
  with the tenth prompt. Every number and name stood in the sources, so every check passed. The specification's
  own rule asks the writer to attribute figures, and where a source states a figure beside a speaker it quotes,
  the writer takes that speaker for whoever stated it.
- **Not a check.** No program reads the passage, so it stands apart from CHECKS, which lists what a program
  refuses. What it changes is read from the judge of who said what (DEV-52): its put-ups on the stories staging
  writes with the eleventh against those written with the eighth to the tenth (7 sentences in 3 of 8 stories).
- **Its score on the story set waits.** The hundred take about 118 requests. `golden.story_cases_per_run` is 0 on
  staging until the eleventh is seen to change who said what; then the set is asked, and the owner is brought
  both before production could move.
- **The words are the engineer's.** The passage narrows no test of the owner's: the plot role, the world system
  and the magnitude are as the tenth has them.
- **Measured on the same stories.** Staging writes two to four stories a day, so the stories it writes with the
  eleventh would take a week to say anything. A second job, `speaker_redraft`, takes stories the judge has
  already read as published and that an earlier prompt wrote, the ones it put most up for first, two a run
  (`pipeline.speaker_redraft_per_run`, staging only). It drafts each again with the deployed prompt from the
  articles the story was written from, by the writer's own request and the story job's own reader, and puts the
  draft to the judge with a planted sentence. The judge's count for the draft is kept beside its count for the
  story as published, under the name `prompt.speaker.v2 redraft prompt.story.v11`. The draft is not kept and not
  published, and no story changes. No storyline and no earlier story is offered to the writer there: who said
  what does not turn on them. What it cannot tell apart is the prompt's doing from the chance of a second
  draft; a few stories drafted again with the tenth would say, if the difference is small.
- **Held by** `StoryPromptTest.theEleventhStoryPromptIsTheTenthWithThePassageOnSpeakers`, the digest of every
  shipped story prompt, the tests that pin each profile's prompt, and `SpeakerRedraftTest` (eight tests).
  Twenty-four rule breaks were seen to fail.

### DEV-54 · 2026-12-27 · §9.6 (the pages a story is written from say different things)
- **Changed.** Two things in how a story's pages are chosen and read, in both profiles.
  - *The order they are offered in.* One article an outlet, as corroboration counts outlets (the BBC's two
    addresses are one). Within a tier, a report the clusterer counts as independent comes before one it counts
    as a copy, and the first address of every site before a second address of any. The newest still comes first
    among equals, and a higher tier before a lower.
  - *A copy gives its place to the next.* The story job is offered three candidates more than the three it
    keeps. A page whose text is the text of one already kept, or within 3 of 64 of it by the engine's SimHash, is
    passed over, and the next candidate is read. The run's line counts them (`copies_passed_over`). A page passed
    over is not put on record, so the fetches recorded at one instant stay the pages a story was written from.
- **Why.** Production's story of 15:09 UTC on 27 Dec, with 111 reports, was written from three station sites of
  one radio network: the same 243 words three times, while another outlet's report of 613 words went unread. It
  is not rare: of production's 183 stories with their pages on record, 21 were written from two or three pages of
  the very same text, and of staging's 100, 5. A publisher's local papers, a broadcaster's stations and a
  syndicate's sites are each an outlet of their own to §9.6's "one per outlet", and the newest three are often
  one report.
- **Measured** on real pages, by SimHash of the text as the engine reads it: one agency's report on two sites
  was 0 of 64 apart (three pairs, of 623 and 626 words, 1,534 and 1,531, and 542 and 542); the BBC's one report at
  its two addresses, 5; different outlets' own reports of one event, 8 to 18. So the bound is 3.
- **Rehearsed** on a copy of production's state of 17:51 UTC with the real pages. The story on life expectancy:
  one station's page and the other outlet's 613 words, four copies passed over. The tax office's data breach
  (37 reports): three outlets, of 470 and 1,115 words and one not read from the session, where it had been
  written from three copies of 470. The court ruling in Georgia: three outlets, one of 1,308 words, where it had
  been three copies of 995. The summit story (84 reports): a Tier 1 report, an agency's of 593 words and one
  station's, where it had been three stations' copies of 231.
- **What it does not do.** A page that gives no text still takes one of the three places. The site of an address
  is guessed from its last labels and is used for the order only. The BBC's report at its two addresses is one
  outlet by the list corroboration keeps, not by its text.
- **Held by** `StoryPagesTest` (four tests). Thirteen rule breaks were seen to fail.

### DEV-55 · 2026-12-28 · §9.3 step 5, §9.4, U-11 (a story's reports are each read by the gate by itself; staging)
- **What happened.** On 27 Dec production published "Trump signs executive order banning money transfers to
  Somalia" (unconfirmed). Of its two sources one says the president would soon sign the order. By midnight four
  outlets' headlines said it was planned or coming, and one, a page built around a post on X, said it was done.
- **How it got through.** The gate passed the first report alone, and the pass was held as a single source
  (§9.4). The second outlet's report joined the cluster by likeness and lifted the hold. Nothing had read it. A
  report of the lead-up never corroborates the act (U-11, DEV-14), but only a "not yet" given to a whole cluster,
  or the merge judge, recorded a report as one. The merge judge had called the two clusters one event at 20:24
  UTC and named the other as the lead-up; that cluster was seen later, so DEV-22's guard kept the pair apart.
  The guard stays: of the nine pairs it has kept apart since 26 Dec, in four the judge's "same event" is wrong.
- **Reading the grown cluster again would not have helped.** On staging the gate read the two headlines
  together, "Bans" and "moves to ban", and passed them.
- **Changed, on staging** (`pipeline.reports_read_alone`). Before a story is written, each report it would be
  written from (the pages offered to the writer, six at most) is put to the gate by itself, as a cluster of one,
  under the deployed gate's prompt. The gate job does it after the clusters that were due, for every cluster
  whose story could be written in that run: ten reports a request, three requests a run at most.
  - A report the gate calls "not yet" is recorded as a report of the lead-up (`lead_up_report`, source GATE). The
    story is built without it and §9.4's count leaves it out, as after a "not yet" (DEV-20).
  - Any other answer leaves the report as it was. A report that is no news by itself may still be a second source.
  - A report is read once (`report_reading`, migration V19, whose down drops the table). The report a pass was
    given to by itself is not read again: the pass was that reading.
  - The story job writes no story while one of those reports is unread. The cluster waits and nothing is held. A
    request that is not answered is no reading, and nothing is kept for it.
  - Where every report of a cluster is a recorded lead-up and a reading by itself has said so since the pass, the
    cluster is held ("Every report read by itself says the act is still to come") until a report of the act
    joins. Where the records are all older than the pass, the pass is the gate's newest word and the whole
    cluster stands, as DEV-20 has it.
  - The cluster's own verdict is not touched and no verdict is added, so the gate's pass rate (U-28's band)
    counts what it counted.
- **What it costs.** One gate request for every ten reports read. Tried on staging's state of 01:30 UTC on 28
  Dec, nothing waited, so nothing would have been read: the reports that join its 115 held single sources are
  read as they come. What it does to the pace is counted on staging before production's profile sets it: how
  many reports are read a day, how many the gate calls "not yet" (each read by hand), and how many stories
  waited or were held for it.
- **Rehearsed** on a copy of production's state of 20:48 UTC on 27 Dec, with the Washington Examiner's report
  added as it joined at 21:48, and a stand-in for the gate that calls a headline of something still to come
  "not yet". With the switch on, that one report is read by itself and recorded as a report of the lead-up, the
  hold stands (now of two reports) and the writer is not asked. With it off the cluster is given to the writer,
  as it was. On production's state of 23:15 UTC under its own profile nothing changes but the schema.
- **What it does not do.** It rests on the gate's reading of one headline: a report of the lead-up that the gate
  takes for the act still counts. It reads the reports a story would be written from, not every report of the
  cluster. A story already written is not read again, and a re-write's reports are not read by themselves.
  Whether the gate calls "Trump moves to ban ... via executive order" a "not yet" by itself is not known:
  staging had written its own Somalia story before this was built.
- **With it, a plant is never given to an outlet (DEV-52).** Of the first fifteen planted sentences the three
  the judge let pass were statements of an outlet's given to that outlet, which is true. A plant is now given
  to no speaker that names one of the story's outlets, nor to "the outlet" or "the report".
- **Held by** `ReportsAloneTest` (five tests), `SpeakerJudgeTest.aPlantIsNeverGivenToAnOutlet`, and the story,
  gate and lead-up tests, whose passed clusters now carry their readings. Nine rule breaks were seen to fail.

- **The readings come first in the gate's turn (29 Dec).** They were made after the clusters that were due, inside
  the gate's fifteen minutes. From the afternoon of 28 Dec staging's gate had 190 to 364 clusters due at every
  run and read 80 to 100 of them in nine or ten requests of about 95 seconds each, which is the whole fifteen
  minutes. No report was read by itself after 14:43 UTC on 28 Dec, and staging wrote no story after that while
  four to seven clusters waited for their readings (`awaiting_readings`). Now the reports of the stories that
  were waiting when a run began are read first; what the run itself passes is read after the clusters, with what
  is left of the run's three requests and of its time; and a reading that is not answered is not asked for again
  in that run. The gate's line counts the first apart (`alone_first`).
  **What it costs the gate's turn**, measured on a copy of staging's state of 09:09 UTC on 29 Dec with a stand-in
  model that takes 95 seconds a request: as pushed, ten requests read 100 of 274 clusters due and none of the
  twenty reports that five stories waited on; with the change, two requests read the twenty reports and eight
  read 80 clusters. A run that finds stories waiting reads up to thirty clusters fewer. Production's profile
  does not set the switch; this is the pace to put to the owner if it ever should. Held by three more tests in
  `ReportsAloneTest` (eight in all); five rule breaks seen to fail.

- **Seen on staging (run of 11:38 to 13:13 UTC on 29 Dec, 6100d70).** The gate read thirty reports by themselves
  before anything else and then fifty of 339 clusters due in the rest of its fifteen minutes. The story job then
  wrote four stories, staging's first since 28 Dec; one cluster still waited for its readings. Of the thirty
  readings one said "not yet": "U.S. and China will extend trade truce for six months". Its page refuses a
  request from here and is unread; the headline is in the future tense, and five other reports of the cluster
  passed by themselves. Six reports of one storm were each turned down alone, and the cluster they had passed in
  together still became a story: a plain "no" alone holds nothing, as said above.

### DEV-56 · 2026-12-28 · §9.8, U-49 (a new story's sentences given to the wrong speaker are written again before it is published; staging)
- **Changed.** A new job, `speaker_repair`, after the story job and before the fold. Where
  `pipeline.speaker_repair` is on (staging; production does not set it), each story written or re-written in the
  run is put to the judge of who said what, as it is (`prompt.speaker.v2`). A sentence the judge would not give
  to its speaker, and that is not a report given its own words (DEV-52), is put to the writer's model with the
  sources and what the judge read (`prompt.repair.v1`): the speaker keeps what a source has them say; what a
  source states itself goes to no one or to the report; what someone else said goes to that one; what no source
  says goes out. The owner's word (U-49): "Fix the writer first".
- **A new sentence is taken only where** it loses no number and no name of the old one but the speaker's own;
  it passes the checks a draft's words do (`StoryJob.fieldFaults`: Chapter 17's words, its numbers and names
  against the sources, the field's length); and the judge, asked again about the story as it would read, gives
  it to its speaker. Otherwise the old sentence stays.
- **Where or whose the speaker is stays (added 11:10 UTC on 28 Dec, before the step's first real run).** As first
  pushed, any name inside the speaker's name could go, so "Peru's government declared an emergency" could come
  back as "An emergency was declared", with no country. Now a place in the speaker's name ("Peru's government",
  "the Peruvian president", "Ukraine's President Volodymyr Zelenskyy"), the owner in a possessive ("Kyiv's
  mayor") and every name of a speaker called by a common noun ("Odesa officials") has to stand in the field as it
  would read, a place under any of its names. A person's or a body's own name may still go. A name counts as the
  speaker's only as a whole word of the speaker's name: "US" is no part of "Russian officials". On staging's
  Nigeria story the first guard would have taken a rewrite that left the summary without the word Nigeria; this
  one refuses it.
- **A sentence that gives no one words is not the writer's (added with it).** The judge reads "Peru's government
  declared a nationwide electricity emergency" and "a policy announced by Secretary of State Marco Rubio" as a
  speaker and their words, and puts them up. Nothing is said in them. A sentence goes to the writer only where
  it holds a quotation mark or a word of speech (`SpeakerJudge.givesWords`; "announced" and "declared" count
  only before "that"). Measured on every sentence the judge had put up on staging, 45 in published stories and
  re-drafts: three hold no word of speech, and they are the three I had read by hand as an act taken for
  speech; every fault of substance and every fault by the letter holds one. The judge's own count is unchanged,
  and what is kept of its reading marks such a sentence (`no_words`). The second reading, of the story as it
  would read, makes no such allowance: a new sentence the judge puts up is not taken.
- **It moves words to whoever has them, and takes no claim out of a story (added 11:25 UTC on 28 Dec).** A
  sentence goes to the writer only where the judge read its words in a SOURCE, as the report's own or as someone
  else's, and the words it names stand in the SOURCE it names (`SpeakerJudge.reading`). Where the judge read
  them in no SOURCE there is no one to give them to. As first pushed such a sentence went to the writer too, and
  a rewrite that only dropped "the agency said" would have passed every guard and left the claim as the story's
  own word, which is worse than what it replaced. Taking the claim out on a model's word is not this step's
  either: of the 13 sentences the judge read so on staging, three are false in substance, six are faults by the
  letter and four are sound. Such a sentence is found, counted (`no_source`) and left as written, with its
  story's row KEPT and the sentence in it (LEFT). And what a SOURCE has someone else say has to be given to
  someone: a new sentence for such a fault that holds no word of speech is refused.
- **It refuses nothing (U-43).** No draft is refused and no story held. Where the judge or the writer gives no
  answer, no new sentence is taken, or the job's twelve minutes are up, the story is published as the writer
  left it, which is what happened before this step. A request the day's ceiling stops keeps no row.
- **What is kept.** The story as the writer left it (`story_revision`; the reason is not a re-write's, so the
  text's own pages are as they were). Each sentence changed, as a `tag_event` of the engine's with the old
  words and the new. What was found and done, in `story_repair` (migration 20): CLEAN, REPAIRED, KEPT or UNREAD,
  with each sentence asked about, the new words, and why they were or were not taken. And the judge's reading
  of the draft as written, where the screen keeps its own, so that the writer's faults are still counted.
- **Only this run's stories.** A story is read when its text is of this run's story job. An earlier run's
  story is published already, and changing it is a correction (DEV-51), which is the owner's.
- **Why this, and not a check that refuses.** A refusing check waits for the owner's word and for a golden set
  of the judge's own (U-43, DEV-52). This step blocks nothing: at worst a story is as it would have been. It is
  the correction the owner approved for published stories (U-47), made before publication and held to the same
  limits: the speaker is replaced or dropped, and no fact is added.
- **Why not the story prompt alone.** The eleventh prompt tells the writer whose words a sentence may be given
  to. Of 17 stories drafted again under it the judge put up 14 sentences where it had put up 26 as published,
  and the sentences false in substance went from three to two, with no control (the log, 28 Dec). A prompt
  asks; this step reads what was written.
- **What it costs.** One request to the fast model for each new story; where the judge puts a sentence up, one
  to the writer's model and one more to the fast model. The job has its own twelve minutes, so the writer's 25
  are as they were (U-18).
- **Rehearsed** on a copy of staging's state of 10:08 UTC with a real story's two pages and a stand-in for the
  models, which gave the judge's own kept answer for that story: the schema went from 19 to 20; three requests
  (11,574, 11,721 and 11,548 characters); two sentences taken, one in the deck and one in the summary; the story
  at version 2 and still LIVE, what the writer left kept, the payload built, no other story touched. A rewrite
  that garbled a name was refused ("It loses these names") and changed nothing. After the two additions: that
  story is CLEAN with one request (its two sentences put up give no one words); staging's Nigeria story, whose
  first summary sentence gives the sanctions committee what the report states, has that sentence taken with
  "according to the report" in the committee's place (three requests), and a rewrite that drops the country is
  refused ("It no longer says where or whose: nigeria").
- **Limits.** The judge is the one measured in DEV-52: of the 31 sentences it put up in 51 published stories,
  16 were false alarms. **Counted from the state with the rules above, this step would take up nine of the 31**
  (six faults by the letter, five of them one ministry given what a report states itself, and three false
  alarms), leave six as a report's own words and three as giving no one words, and **find and leave 13 whose
  words stand in no SOURCE, among them all three faults of substance.** So it mends the commoner fault, a
  source's own statement given to a speaker, and not the worse one, a speaker given what no source says: that
  one is counted run by run, and what to do about it is still to settle (drop such a sentence, hold its story,
  or have it written again from the sources are each more than this step may do without the owner's word). A
  false alarm that is taken up costs a request and can turn "the minister said" into "the report said", which is
  true and says less. A verb of speech the engine does not
  know leaves its sentence as the writer wrote it. The guard on where and whose is strict: it also refuses a
  right rewrite where the speaker's country is named nowhere else in the field. What the judge does not put up is not repaired. The names check does not see a
  name made of common words. Only the deck and the summary are read: a headline, a cover line or a world line
  that says more than the sources is not this step's. It reads the pages the story was written from and no
  others (U-48 is the rule for corrections of published stories, which read all of a story's reports).
- **A trial on published stories (added 11:40 UTC on 28 Dec; migration 21).** Staging's first run with the step
  (10:50 UTC) wrote no story, so the step had nothing to read, and the two runs before it wrote none either. At
  that pace the step would see a handful of faults a week. So where `pipeline.speaker_repair_trials_per_run` is
  set (staging: 2; production's profile does not set it) each run also tries the repair on that many published
  stories whose faults the screen has kept, newest first: the kept reading stands for the judge's first, the
  writer's model is asked, the guards are run, the judge reads the story as it would be. **Nothing of the story
  is changed.** What would have been done is kept in `story_repair_trial`, one row for a story and a repair
  prompt (WOULD_REPAIR, WOULD_KEEP, UNREAD). A story is tried only where its text still reads as the judge read
  it. These are sentences I have already read by hand beside their pages, so each new sentence can be checked
  against what is known. Rehearsed on a copy of staging's state of 11:23 UTC with a stand-in for the models: two
  runs tried four stories and asked the writer's model twice; two of the four had nothing to try once their
  pages were read (a report given its own words); no story was changed.
- **The second reading has one allowance (added 14:40 UTC on 28 Dec, after the first real fault was tried).**
  Staging's Nigeria story gives a sanctions committee what the BBC's report states itself, and the judge's first
  reading says so. The writer's model wrote exactly what was wanted, the same sentence ending ", the report
  said." The judge, asked again, called that sentence words found nowhere, and the repair was refused. So a new
  sentence that only gives the old one's words to their report is taken whatever the second reading says: the
  old speaker's words out, a report's in, and not one other word changed (`SpeakerRepair.onlyGivenToItsReport`).
  That is what the first reading asked for, and the engine checks it for itself against the words the judge
  named, which stand in the source. Any other new sentence is still read strictly. Rehearsed on that story with
  a second reading that answers as staging's did: the pure change is taken; the same change with "allegedly"
  dropped is refused.
- **The second repair prompt (`prompt.repair.v2`, in use from the same push; the first is kept and pinned).**
  From what the first did in its trials: it no longer speaks of words that stand in no source, which are not
  sent; it gives the form for a report's own words, "..., the report said."; it asks for the country or office
  of whoever is named ("Ukraine's President Volodymyr Zelenskyy said", where the first wrote "Zelenskyy said"
  and the deck lost the country); and it says to change only who said it. A trial is kept by story and prompt,
  so every story is tried again under it. Staging tries four a run now.
- **Switched off on staging (29 Dec, about 01:30 UTC), after the first run under the second prompt.** Four
  stories were tried and two sentences taken, and neither was a fault. Tamil Nadu's summary: "..., according to
  government statements released on December 23, 2026." became "..., the report said." The government's
  statements are where the report has the declaration from, so the old words were true; the new ones lose
  whose word it is and the day, and the guard against lost numbers let the date go. Ukraine's deck: "Ukraine
  says ..." became "Ukraine's President Volodymyr Zelenskyy said ...", which is true, loses nothing and was not
  needed. Both were taken on the judge's second reading, with no help from the allowance: a relay is written
  again whenever the judge reads it the same way twice. With the eight under the first prompt, ten sentences
  have been written again and none was a fault. Faults of this kind are there to be found: three of
  production's six stories of the evening of 28 Dec had one, found by hand (DEV-51), and one of them was the
  very thing the step was built for, a report's own remark given to a ministry. So the step and its trial are
  off in both profiles, and the code and the tables stay. What comes first now is to measure the judge on
  stories whose faults are known, which are production's, read by hand each day.
- **Not tried on a real model before it shipped.** This session holds no key. Staging's runs are its first real
  answers. Every sentence it changes is read by hand, old and new beside the sources, before the owner is
  brought the count; production's profile does not set the switch until the owner's word.
- **Held by** `SpeakerRepairTest` (eight tests), `SpeakerJudgeTest.aSentenceThatGivesNoOneWordsIsNoFaultToRepair`
  and `RunTest`, which names the jobs of a run; eleven tests in `SpeakerRepairTest` now, two of them the trial's.
  Fifty-eight rule breaks were seen to fail; one slept until its test case was written, and one was held by
  another test than the one I had named.

### DEV-57 · 2026-12-29 · §14, U-49 (a bench of stories whose faults are known, for the judges of a story's lines; staging)

**Not in the specification.** §14 has golden sets for the gate, the merge judge and the writer. It has no judge
of who said what at all (DEV-52), and so no set for one.

- **What it is.** `worldstate/bench/judge-cases.json`, read by `JudgeBench`: twenty-five stories of production's
  as they stood when they were read by hand, each with its own lines, links to the pages it was written from,
  and what the reading found. Fourteen hold words that were corrected afterwards: thirty-two faults, each the
  words a correction of `pipeline.story_corrections` replaced. Eleven were read and left. A fault is of one or
  two kinds: a speaker given what the reports do not have them say (ten), a speaker's claim said as plain fact
  (seven), a line that states as fact what no report says (seventeen). Ten more passages are marked as seen and
  left, with why, so that a judge that puts one up is not counted as plainly wrong.
- **Why.** The judge of who said what was built and measured on staging's own stories, where what it missed
  could not be seen: only what it put up was read. Its step was switched off when ten sentences written again
  on its word held no fault (DEV-56), on the day three of production's six evening stories had a real one.
  Here the faults are known first.
- **It is not a golden set, and it decides nothing.** The readings are one reader's, who also writes the
  prompts. A golden set's labels are two blind labelers', made from the owner's words (DEV-43), and a judge
  that refused a draft would need such a set and the owner's word (DEV-52). What these readings have is that
  they were on record first: each fault is a correction made on the owner's word or under a standing answer
  (U-42 to U-52), before any prompt was written against it. A count against the bench says whose readings it
  rests on wherever it is given.
- **What it shows before any judge is asked.** Nineteen of the thirty-two faults stand in a headline, a cover
  line, a crawl, a broadcast script or a world line. The judge was shown the deck and the summary only, so it
  could not have seen them however well it read.
- **No article text is kept** (F-02): a case holds the story's own lines and links.
- **How it was made.** `tools/worldstate/build_judge_cases.py` from a copy of production's state and the
  corrections on record: a corrected story's lines are those its first correction replaced (`story_revision`),
  and its pages are the ones fetched when it was written. The hand readings (which kind each fault is, what was
  left, which stories were read and for what) are the tables at the top of that script.
- **The job (second slice, 29 Dec).** `judge_bench` runs after the re-draft measure. Where
  `pipeline.bench_cases_per_run` is set (0 to 8; staging sets six, production sets none), that many cases a run
  are put to a judge, each judge in its turn. A case's pages are read again with the engine's own reader, and
  the judge is shown every line of the story beside them: a headline, a cover line, a crawl and a world line
  whole, and a deck, a script and a summary sentence by sentence. What it answers is kept as it gave it in
  `bench_answer` (V22), one row for a case and a judge, with the lines it was shown, what each page gave (an
  outlet, an outcome, a count of words; no text) and whether the words it quotes stand in the page it names. A
  case no page of which can be read waits and keeps no row; so does one the day's ceiling stops; an answer that
  cannot be read is kept as the judge's own failure. No story of the profile is read or changed.
- **The base line** is the judge of who said what as it stands (`prompt.speaker.v2`), shown every line though it
  was written for a deck and a summary. Twenty-five requests answer it.
- **Held by** `JudgeBenchTest` (two tests) and `JudgeBenchJobTest` (five): the bench is read strictly (a
  fault's words stand in its field letter for letter, no key the reader does not know, one story one case),
  what the bundled bench holds is pinned, every fault is a correction on record and lies across a line the
  judge is shown; a case is put to a judge once, beside its pages; no page's text is kept; a run takes its
  number and no more; staging's number and production's lack of one are pinned. Eighteen rule breaks seen to
  fail. The new table was made on a copy of production's state of 04:58 UTC.
- **The base line's first six answers (staging, 07:40 to 07:52 UTC on 29 Dec), each read by hand.** Six
  requests, about a minute and a half each; every page read, each within a few words of what it gave the writer.
  The six stories hold eleven faults on record. **Of the five where a speaker is given what the reports do not
  have them say, the judge put up three** (a minister's hunger strike, a prime minister's "connect ... markets",
  a health agency's comparison) **and passed two** (the half of a sentence that is another's, where it read two
  speakers as one; a commission given the report's own account, which it read as the commission's). **Of the
  six where a line states what no report says, it put up none by its own reading**: it reads only a line that
  names a speaker, and a headline names none. **It put up six lines besides.** Five give an outlet its own words
  ("..., 24/7 Wall St. reports"), all in one story, which the engine's own rule already sets aside. **The sixth
  was a real fault that no reading by hand had found**, in a script (DEV-51's bullet of this date), and is
  corrected. So in six stories it raised no false alarm of substance, found three of five faults of its kind and
  one more, and could not see the other kinds at all. Small numbers, and one reader's readings.
- **A limit of the bench found by its first run.** The readings by hand of the stories written before the
  afternoon of 28 Dec went through a deck and a summary for speakers, and through the lines that name no
  speaker for the rest. A script's sentence that names a speaker was read in none of them. So for the nine
  cases whose `read` does not name all three kinds, a line the judge puts up outside the deck and the summary is
  a line not yet read, and is read by hand before it is counted as anything.
- **The base line's second six answers (staging, 08:47 to 09:09 UTC on 29 Dec), each read by hand.** Seven
  requests: one came back empty at its budget and was asked again with more room. The six stories hold fifteen
  faults on record. Of three where a speaker is given what the reports do not have them say, the judge put up
  two (Nevada's three members; the Indian ministry) and passed one (Kyiv's mayor, given a second half that is
  another's: once more a sentence of two parts, read as one). Of the twelve of the kinds it cannot read, none.
  **It put up eight lines besides, each read beside the story's reports, and none is a fault to correct.** Four
  keep the report's own attribution ("Authorities reported ...", "Russia said it recorded ...", "European leaders
  and the Ukrainian president called ...", and a minister's written reply that the report calls "the statement
  laid in the Upper House"). One names a body of several speakers ("the administration said", borne out by the
  president's statement and the Pentagon's). One is a sentence of two parts of which the minister said the
  first. One gives a wire service its own words. One is close and is left as wording for the owner: "Three
  lawmakers say the strikes were unconstitutional because Congress did not authorize them", where one of the
  three wrote "grossly unconstitutional" and two wrote "illegal", each for want of Congress's authorization.
- **After twelve of the twenty-five cases** (twenty-six of the thirty-two faults): of eight faults of its own
  kind the judge put up five, and each of the three it passed is a sentence of two parts or a report's own
  account given to a body; of the eighteen of the other kinds, none; and of sixteen lines put up besides, one
  was a real fault, one is close, eight give an outlet or a wire its own words, and six are false alarms. One
  reader's readings throughout.
- **The third and fourth sixes (staging, 11:23 to 11:38 and 12:57 to 13:12 UTC on 29 Dec), each read by hand.**
  Twelve requests. The twelve stories hold six faults on record. Of two where a speaker is given what the
  reports do not have them say, the judge put up one (Minnesota's "The lawmakers said Congress must demand
  answers ...") and passed one ("Democratic lawmakers criticized ...", a group wrongly named). Of the four of the
  kinds it cannot read, none. **It put up ten lines besides, and none is a fault to correct.** Three stand in a
  page the run could not read (one of the stocks story's two pages answered that run with an error): they are
  set aside, and a count leaves out what a judge calls "in no source" where a page was not read. One is the
  stocks story's "Financial experts said ...", seen and left before. One gives a wire service its own words (a
  dateline carried into a summary). Five are false alarms: a government named for its president (Peru), a
  country for its foreign minister (Cuba), and three lines of one story that its reports bear out (Ukraine's
  strike with its own missiles).
- **After twenty-four of the twenty-five cases, which hold all thirty-two faults.** Of the ten faults of its own
  kind the judge put up six; of the four it passed, two are a sentence of two parts read as one, one is a body
  given the report's own account, and one a group wrongly named. Of the twenty-two of the other kinds, none. Of
  twenty-six lines put up besides: one real fault (corrected), one close, one seen and left before, nine an
  outlet or a wire given its own words, three set aside for a page unread, and eleven false alarms. **So the
  judge of who said what, shown every line, finds six of thirty-two known faults and one more, and raises a
  false alarm in about one story of two. It cannot be the check by itself.** What a prompt over all lines has
  to do that this one does not: read a line that names no speaker; read each part of a sentence by itself; take
  a body for its official and an official for the body; and keep a report's own attribution. One reader's
  readings throughout.
- **The twenty-fifth case (staging, 14:24 UTC on 29 Dec), and the base line's last count.** A sound story of a
  storm. The judge put up two of its lines as in no source. Both rested on pages that have been written again
  since the story was (a storm's running coverage): they cannot be checked now, the story was read beside its
  pages on the night it was written, and they are set aside. **The base line, all twenty-five cases:** six of the
  ten faults of its own kind, none of the twenty-two others, and twenty-eight lines besides: one real fault, one
  close, one seen and left before, nine an outlet or a wire given its own words, five set aside (three for a
  page unread, two for pages written again) and eleven false alarms.
- **A limit: a page changes.** What a judge calls "in no source" is true of the page as it is read now. The cases
  do not yet say what each page held when the story was written; they are to carry each page's count of words
  and its digest from production's record, so that a count can set such an answer aside by rule.
- **The third slice (29 Dec): a reader of every line.** `prompt.lines.v1` (`LinesJudge`) gives each line one
  verdict: "ok", "unsupported" (it states what no source states), "claim" (a source gives it only as what
  someone says, and the line says it plainly) or "speaker" (a speaker is given what no source has them say). For
  a line that is not "ok" it names the words of the line that fail and why, and for every line the words of a
  source it rests on. Its eight rules are the base line's findings: a body and those who speak for it are one
  speaker; a body is the speaker of the statement, the order or the figures a source reports as its own; an
  outlet may be given its own words; a verb of doing is not speech; a crawl's label is not judged; a world line is
  judged only for what it states as fact; a line of two parts is judged part by part; a line may lean on the
  lines before it. The answer is read strictly (one entry a line, in order; the failing words must be the line's
  own; a "claim" and a "speaker" must name a source's words) and kept with whether those words stand in the
  page. The bench puts its cases to it after the base line, six a run. **Whoever wrote its rules had read every
  case**: they name no story of the bench, but a count on the bench says how the prompt does on stories its
  writer knew, and each count is to say so. Stories written after 16:40 UTC on 29 Dec and read by hand are the
  fair test, and are to be added as cases.
- **Held by** `LinesJudgeTest` (four tests) and `JudgeBenchJobTest` (six): what the judge is shown, how its
  answer is read and kept, its text by its digest, and that each judge is asked in its turn in its own form.
  Ten more rule breaks seen to fail.
- **The reader of every line: its first six answers (staging, 17:44 to 18:03 UTC on 29 Dec), each read by
  hand.** The same six stories as the base line's first six. Six requests of about three minutes each (5,700 to
  16,000 tokens); the job's twenty minutes held them with a minute to spare. None was unusable. Of the 89 lines
  it called "ok", 83 name words of a source that stand in the page. Against the eleven faults on record: of the
  five where a speaker is given what the reports do not have them say it put up three: two that the base line
  had, and the half of a sentence of two parts that the base line passed. It passed two: the commission given
  the report's own account, as the base line did; and the health agency's comparison, which the base line
  caught. There the report says the thing in its own voice, and the reader took the words standing in the page
  for the agency's. Of the six that state what no report states, none: five are the lines of one story of which
  one report does say the order was signed, and the other, the better, that it was to be; the prompt has no rule
  for sources that disagree. It also passed both parts of a script that were corrected that morning, of which
  the base line had caught one. **It put up four lines besides. Two are real faults that no reading had
  found**, in lines the base line cannot read (a world line; a figure in a script): corrected, DEV-51's bullet
  of this date. One is strict and is left as wording. One is a false alarm ("an AI summit and a BRICS summit in
  New Delhi"). So far it reads the lines that name no speaker and raises fewer false alarms, and it is weaker
  than the base line where the words do stand in a source but are not the speaker's. Six cases; and whoever
  wrote its rules had read them.
- **Six fresh cases, read before any judge sees them (29 Dec, 21:10 to 21:30 UTC).** Production's six stories
  of 16:48 and 18:33 UTC were written after the reader's text was fixed (16:40 UTC). Each was read by hand for
  all three kinds beside every report that can be read, and what was found is set down here first:
  `st-b106c5bf8aedf724` (data centre permits): sound; left, its world line says in its own voice what a card
  quotes a market's post as saying. `st-1581be9b55e7f6ad` (Utah and Google): sound. `st-acce9d19826025dd`
  (Sherritt's shares): sound when written; its one report has since moved its figures on (80 per cent at 3:23
  p.m. where the story has 67 at 1:08). `st-266c7a9d1e1f04d2` (EV chargers): one fault, unsupported, the
  summary's last sentence (one state's figures given as the scheme's); left, "in New Delhi".
  `st-1d292242acdd07a5` (bushfires): one fault, a speaker's, the summary's first sentence (an outlet given
  another's report). `st-9ec33528ea11494c` (India's banks): sound. Both faults are corrected (DEV-51's bullet of
  this date). These six are to be added to the bench as they were first published, marked as fresh.
- **Three more fresh cases, read before any judge sees them (30 Dec, 00:25 to 00:40 UTC).** Production's stories
  of 22:15 and 23:38 UTC on 29 Dec. `st-6e8b73b298f06672` (coal plants): two faults, both in the script: its
  third sentence, unsupported (a figure given to the wrong thing and from the wrong time), and its fourth, a
  speaker's ("Critics note", where no report has a critic); left, the summary's "Officials also cited
  cyberattack threats". `st-beda08fe716a3af1` (Connecticut's unemployment system): sound; left, the summary's
  "adding to delays" after the Social Security Administration's verification system, which its report bears out
  only loosely. `st-26fd622f092450a3` (Pakistan's banking apps): sound; left, the script's "Six to seven banks
  suspended services as a precaution", said plainly where both reports give it to sources or to reports (the
  summary keeps "according to ARY News"). Both faults are corrected (DEV-51's bullet of 30 Dec).
- **The bench's second form (30 Dec).** 36 cases; 43 faults in 19 stories (24 unsupported, 14 a
  speaker's, 8 a claim; three faults are of two kinds); 19 passages left. Every correction on record is a fault of
  it. What changed:
  *A case, once in the bench, is kept as it stands.* The builder adds cases and faults and makes none again.
  *Eleven new cases*: the stories of the tankers and of Dubai's storage, corrected on 29 Dec, and the nine stories
  set down above as fresh. The power-plants story gained three faults and the story of the prime minister's year
  one, all corrected since the bench was first built. One passage left is added to the Utah case, noted in its
  reading and not set down then: "County officials expect ... between 750 and 900 permanent data center jobs",
  where the county's coordinator gave the figure as Google's estimate.
  *Each source says what its page's text came to when the story was written*, a count of words and a digest, and
  the job keeps the same two for the page as it reads it; no text is kept. So a count can set aside "in no
  source" where a page was not read or reads differently now.
  *A fault says whether a judge's answer led the reader to it* (`led_by`). Three do: one the base line put up and
  two the reader of every line. Such a fault is on record because that judge put it up: no fair hit of it.
  *A fair test.* A case is a fair test of a judge when its story was written after the judge's prompt was fixed:
  the prompt's writer cannot have read it first (`JudgeBench.fresh`). The reader's text was final at 16:40 UTC on
  29 Dec, nine minutes before the commit that carries it (`517a515`, 16:48:59 UTC). Two of the nine were written
  inside those minutes, at 16:48:11 UTC: they count as fair tests, and this line says so. 9 cases are fair tests
  of the reader, with 4 faults in three of them; 31 of the base line, whose text is of 27 Dec, 16:46 UTC.
  *The fair tests are asked first*, the reader's before the base line's (`JudgeBench.due`), then every other pair.
- **Four more fresh cases, read before any judge sees them (30 Dec, 03:35 to 04:00 UTC).** Production's stories
  of 02:28 and 03:00 UTC. `st-c4cc950bdca33a31` (measles): sound; left, the script's "Experts say vaccine
  hesitancy tied to political identity is fueling the surge" (one expert, and of how hard the remedy is) and the
  world line. `st-71168c733efd5028` (Karnataka's drought): one fault, a claim, the script's third sentence;
  left, "bans" in the headline and two passages of the summary; two more passages rest on a page unread from
  here. `st-23d38e0ae2ce2310` (new state laws): two faults, both unsupported: the summary, which tells Friday's
  laws as done, and the script's "with independent audits"; left, the script's "affecting 6.6 million workers".
  `st-fa1fb0ef5a122a2e` (the EU's deforestation law): sound; left, its world line. The faults are corrected
  (DEV-51's bullet of this hour). In the bench the summary's fault is the whole summary, which is coarse: any
  sentence of it put up will count.
- **The reader of every line: old cases 7 to 12 (staging, 00:57 UTC on 30 Dec), each read by hand.** Its writer
  had read every one of these cases. Of 15 faults on record it put up 6: all four of the payment-systems story,
  the Nevada deck and the ministry's sentence. It passed 9: both claims of the Cuba strikes story ("targeting
  drone and missile program", which the report gives to the president: the reader quoted his words and called
  the line borne out), all five of the India-US story ("concluded" where the report has "substantially
  concluded"; the ministry's "competitive edge"), and both of the Kyiv story. By kind, a fault of two kinds
  counted under each: unsupported 3 of 7, claim 2 of 7, speaker 2 of 3. It put up two lines besides. One is the
  Kyiv story's world line, "Russia and Ukraine resumed strikes": strict by the three pages the story was written
  from, which have only Russia's strikes after the truce; the story has 197 reports now and they were not all
  read, so it is left. The other is a sentence of the payment story's summary, for a tense ("are redirecting"
  where the report has "will be redirected ... Some banks are also restricting"): a false alarm. No digest was
  kept in this run; four pages gave a different count of words than at writing.
- **The reader of every line on its nine fair tests (staging, 02:08 and 02:59 UTC on 30 Dec), each read by hand.**
  151 lines shown, every page read; 14 of the 16 pages gave the digest they gave at writing, and two read
  differently now (sltrib.com, cbc.ca). **Of the 4 faults on record it put up 3**: the outlet credited with
  another's report, the figure dated "since January", and "Critics note", each for the right reason. It passed
  one: one state's count given as the scheme's, where the words stand in the report and the place does not. It
  put up six lines besides. Two are passages the hand reading had left, each put up for the reason it was left
  (the data-centre world line; "adding to delays"). Two are in the story whose page has changed, and are set
  aside by rule; read by hand all the same, one led to a correction (the stock that "settled"). One is a real
  fault the hand reading had passed (the crawl that put two states' blackouts across Australia): corrected. One
  is strict and no fault ("Payments appear ... within three to four days", where the report has "can expect").
  None of the six is a plain false alarm; the last is the nearest to one. Four other passages left by hand were
  not put up. Small numbers: nine stories, one model, one reader.
- **The base line on three new cases (staging, 02:59 UTC on 30 Dec):** the stories of the tankers, of Dubai's
  storage and of the EV chargers, 48 lines. Four faults on record, none put up, and no other line put up.
- **The bench after these (30 Dec, 04:00 UTC):** 40 cases, 48 faults in 22 stories, 26 passages left;
  five faults led by a judge (one by the base line, four by the reader); 13 fair tests of the reader, 35 of
  the base line.
- **A fifth fresh case of 30 Dec, read before any judge sees it (06:35 to 07:00 UTC).** `st-8081562d4bc803e0`
  (missiles on Kyiv before the New Year truce): two faults: a speaker's, the summary's third sentence (the
  president given the city authorities' advice), and one unsupported, the script's second (four explosions that
  "hit" two places); left, its world line. Both corrected (DEV-51).
- **The reader of every line on four more fair tests (staging, 04:13 UTC on 30 Dec), each read by hand.** 67
  lines, every page as at writing. It put up the claim (the chief minister's unchecked figure, for the right
  reason: the kind fired where the report itself marks the claim) and the script that gave two states the
  audits. Of the summary that told Friday's laws as done it put up one clause, "the first states", and passed
  the tense in every sentence: that fault is counted apart, as a fault of many lines (1 of its 7 lines put up).
  It put up five lines besides: four are passages the hand reading had left, each for the reason it was left,
  and one is the same projection in the deck (strict). Nothing was put up in the story of the EU's law. No false
  alarm. Its answer also showed that the page unread from here holds the Malenadu passage of the Karnataka
  story.
- **The base line on eight more new cases (staging, 04:13 and 05:05 UTC on 30 Dec), each read by hand.** 136
  lines; four of fifteen pages read differently than at writing. Of 5 faults on record it put up 2, both a
  speaker's (the outlet credited with another's report; "Critics note"), and passed the 3 unsupported. Three
  lines besides: one strict (the Bureau of Meteorology given the meteorologists' 44C and the report's own
  "expected to continue"), two false alarms (an outlet given its own words; "Indian banks have reported" read
  as speech).
- **The count (30 Dec): `python3 -I tools/worldstate/score_judge_bench.py <staging state.db>`.** For each judge,
  its fair tests and its other cases apart: faults put up, by kind; faults of many lines, apart and by their
  lines; faults the judge led to, apart and no hits; and the lines put up besides, each as left, set aside (a
  page unread or changed), or by a reading on file (`judge_bench_readings.json`: strict, false alarm, or "not a
  fault" where a reading of 29 Dec was kept in sum only). `--rows` prints a case's rows for reading by hand. It
  stops if the engine's instants and its own have come apart, or if a reading on file fits no line. What it
  gives on staging's state of 05:13 UTC on 30 Dec, the bench holding 41 cases and 50 faults:
  ```
  == prompt.speaker.v2 (its prompt was fixed 2026-12-27T16:46:17Z)
    fair tests : 31 answered of 36 (0 unusable), 510 lines | faults put up 6 of 35 (claim 0 of 7, speaker 5 of 8, unsupported 1 of 23) | of many lines 0 (0 of 0 lines put up) | it led to 0 more, no hits | besides: false alarm 8, left 1, not a fault 5, set aside 9, strict 2 | pages: differs 11, same 16, same count 34, unread 1
    other cases: 5 answered of 5 (0 unusable), 82 lines | faults put up 3 of 9 (claim 0 of 1, speaker 3 of 5, unsupported 0 of 3) | of many lines 0 (0 of 0 lines put up) | it led to 1 more, no hits | besides: set aside 3 | pages: differs 2, same count 10
  == prompt.lines.v1 (its prompt was fixed 2026-12-29T16:40:00Z)
    fair tests : 13 answered of 14 (0 unusable), 218 lines | faults put up 5 of 6 (claim 1 of 1, speaker 2 of 2, unsupported 2 of 3) | of many lines 1 (1 of 7 lines put up) | it led to 2 more, no hits | besides: left 6, set aside 1, strict 2 | pages: differs 2, same 23
    other cases: 12 answered of 27 (0 unusable), 193 lines | faults put up 9 of 28 (claim 2 of 8, speaker 5 of 9, unsupported 3 of 13) | of many lines 0 (0 of 0 lines put up) | it led to 2 more, no hits | besides: false alarm 2, strict 2 | pages: differs 5, same count 22
  ```
  Read with care. The reader's 12 other cases are ones its writer had read. The base line's faults "put up"
  are nearly all a speaker's; it was not written for the other kinds. A fault of two kinds is counted under
  each. One model, one reader, and nothing is decided by it.
- **Two more fresh cases, read before any judge sees them (30 Dec, 09:25 to 09:45 UTC).** Production's stories
  of 08:06 UTC. `st-acf95552b3b8cb75` (Oman's renewable projects): sound; left, the summary's "according to
  official statements" and "the companies said", the writer's words for what the reports say in their own voice.
  `st-c79a306bdc6867a1` (Singapore's cyber alert): two faults, both unsupported, both in the summary: the alert
  dated by the day of a letter, and "Most recently" for a breach that was not the latest; left, two sentences of
  the script and the world line. The first fault can be seen only beside a report that is not one of the three
  pages of the case: from those three a judge can say that the date is the letter's, not what the right date is.
- **The reader of every line on the Kyiv case, a fair test (staging, 07:10 UTC on 30 Dec), read by hand.** It put
  up the president given the city authorities' advice, for the right reason, and passed the script's four
  explosions that "hit". One line besides, the world line, a passage left.
- **The base line on five more new cases (staging, 07:10 UTC), each read by hand.** 83 lines. Of 4 faults on
  record it put up none, and none of the 7 lines of the summary told as done. It passed the fault that is of its
  own kind: it called the sentence that gives the president the authorities' advice the president's own. One
  line besides, "Experts say", a passage left.
- **The reader of every line on old cases 13 to 18 (staging, 08:11 UTC), each read by hand.** Its writer had read
  these cases. 101 lines. Of 6 faults on record it put up 1 (a party chair's words given to lawmakers) and passed
  5: the lawmakers' "Congress must demand answers" and all four of the stocks story, for each of which it
  quoted words of a report that stand and called the line borne out. Three lines besides: one a passage left
  ("Financial experts said ..."), two false alarms (a line that carries its own hedge, put up as a claim; the
  year of a date). Nothing was put up in two of the four sound stories.
- **The count on staging's state of 08:26 UTC on 30 Dec**, the bench holding 43 cases and 52 faults:
  ```
  == prompt.speaker.v2 (its prompt was fixed 2026-12-27T16:46:17Z)
    fair tests : 36 answered of 38 (0 unusable), 593 lines | faults put up 6 of 39 (claim 0 of 8, speaker 5 of 9, unsupported 1 of 25) | of many lines 1 (0 of 7 lines put up) | it led to 0 more, no hits | besides: false alarm 8, left 2, not a fault 5, set aside 9, strict 2 | pages: differs 12, same 26, same count 34, unread 1
    other cases: 5 answered of 5 (0 unusable), 82 lines | faults put up 3 of 9 (claim 0 of 1, speaker 3 of 5, unsupported 0 of 3) | of many lines 0 (0 of 0 lines put up) | it led to 1 more, no hits | besides: set aside 3 | pages: differs 2, same count 10
  == prompt.lines.v1 (its prompt was fixed 2026-12-29T16:40:00Z)
    fair tests : 14 answered of 16 (0 unusable), 234 lines | faults put up 6 of 8 (claim 1 of 1, speaker 3 of 3, unsupported 2 of 4) | of many lines 1 (1 of 7 lines put up) | it led to 2 more, no hits | besides: left 7, set aside 1, strict 2 | pages: differs 3, same 25
    other cases: 18 answered of 27 (0 unusable), 294 lines | faults put up 10 of 34 (claim 2 of 8, speaker 6 of 11, unsupported 3 of 17) | of many lines 0 (0 of 0 lines put up) | it led to 2 more, no hits | besides: false alarm 4, left 1, strict 2 | pages: differs 6, same 11, same count 22
  ```
  The reader's fair tests are still few. Its other cases are ones its writer had read.
- **The reader of every line on the two cases of 08:06 UTC, both fair tests (staging, 10:36 UTC on 30 Dec), read by
  hand beside the stories' reports.** 37 lines. Of the Singapore story's 2 faults it put up the alert's date and
  passed "Most recently". **Its first false alarms on fair tests, four lines in the two stories:**
  - the Singapore headline and crawl, for "AI-enabled attacks": the page shown has "criminals using AI tools" and
    "the same AI-enabled capabilities" of the recent breaches, and other reports of the story have the police and
    the agency say the breaches involved the use of AI tools;
  - the Singapore summary's "Officials and experts said AI tools are helping attackers move faster": the page shown
    has an expert say so, and another report has the central bank say so;
  - the Oman script's expected output, put up as a director's claim: one page shown states it in its own voice as
    well as in his quotation.
  One line is strict: "a series of breaches hit critical infrastructure", where the page has those words only of
  an incident a year earlier. Two lines are passages left.
- **The base line on the same two cases, read by hand.** 37 lines. It put up the sentence with the alert's date, as
  words given to another speaker, and passed "Most recently". Two false alarms: the same "Officials and experts
  said", and "Woolworths Group reporting a breach", where "reporting" was read as speech. Two passages left.
- **The reader on old cases 19 and 20** (its writer had read them): neither has a fault on record and it put up
  none; one line on a passage left. A page of each reads otherwise now than at writing.
- **What this reading showed of an earlier one.** The Singapore script's "Officials say AI tools are helping hackers
  attack faster" was left on 30 Dec with the note that the speed is an expert's and the report's own. Another of
  the story's reports has the central bank say that criminals use such tools "to launch attacks more rapidly".
  The line is borne out more fully than the note says. The case is kept as it stands and the story does not change.
- **The count on staging's state of 10:56 UTC on 30 Dec**, the bench holding 43 cases and 52 faults:
  ```
  == prompt.speaker.v2 (its prompt was fixed 2026-12-27T16:46:17Z)
    fair tests : 38 answered of 38 (0 unusable), 630 lines | faults put up 7 of 41 (claim 0 of 8, speaker 5 of 9, unsupported 2 of 27) | of many lines 1 (0 of 7 lines put up) | it led to 0 more, no hits | besides: false alarm 10, left 4, not a fault 5, set aside 9, strict 2 | pages: differs 12, same 31, same count 34, unread 1
    other cases: 5 answered of 5 (0 unusable), 82 lines | faults put up 3 of 9 (claim 0 of 1, speaker 3 of 5, unsupported 0 of 3) | of many lines 0 (0 of 0 lines put up) | it led to 1 more, no hits | besides: set aside 3 | pages: differs 2, same count 10
  == prompt.lines.v1 (its prompt was fixed 2026-12-29T16:40:00Z)
    fair tests : 16 answered of 16 (0 unusable), 271 lines | faults put up 7 of 10 (claim 1 of 1, speaker 3 of 3, unsupported 3 of 6) | of many lines 1 (1 of 7 lines put up) | it led to 2 more, no hits | besides: false alarm 4, left 9, set aside 1, strict 3 | pages: differs 3, same 30
    other cases: 20 answered of 27 (0 unusable), 326 lines | faults put up 10 of 34 (claim 2 of 8, speaker 6 of 11, unsupported 3 of 17) | of many lines 0 (0 of 0 lines put up) | it led to 2 more, no hits | besides: false alarm 4, left 2, strict 2 | pages: differs 8, same 14, same count 22
  ```
  The reader has now answered every fair test there is, sixteen stories. Its other cases are ones its writer had
  read.
- **The reader on its old cases 21 to 25 (staging, 11:51 UTC on 30 Dec), each read by hand.** Its writer had read
  these cases. 82 lines. None of the five has a fault on record. It put up six lines besides: one on a passage
  left, four that are set aside because a page reads otherwise now than at writing, and one that is strict: a
  world line's "other chip restrictions remain", where the page has a ban that starts in December 2027. The
  reader's other cases now stand at:
  ```
  other cases: 25 answered of 27 (0 unusable), 408 lines | faults put up 10 of 34 (claim 2 of 8, speaker 6 of 11, unsupported 3 of 17) | of many lines 0 (0 of 0 lines put up) | it led to 2 more, no hits | besides: false alarm 4, left 3, set aside 4, strict 3 | pages: differs 11, same 21, same count 22
  ```
- **The reader on the last two of its other cases, the two corrected stories (staging, 13:09 UTC on 30 Dec), read
  by hand.** Its writer had read these cases. 33 lines. Of 3 faults on record it put up 2 and passed 1 (a
  speaker's). One line besides, on a passage left.
- **The bench is answered in full: all 43 cases by both judges (staging's state of 13:14 UTC on 30 Dec).** Every
  answer was read by hand and no line is unread:
  ```
  == prompt.speaker.v2 (its prompt was fixed 2026-12-27T16:46:17Z)
    fair tests : 38 answered of 38 (0 unusable), 630 lines | faults put up 7 of 41 (claim 0 of 8, speaker 5 of 9, unsupported 2 of 27) | of many lines 1 (0 of 7 lines put up) | it led to 0 more, no hits | besides: false alarm 10, left 4, not a fault 5, set aside 9, strict 2 | pages: differs 12, same 31, same count 34, unread 1
    other cases: 5 answered of 5 (0 unusable), 82 lines | faults put up 3 of 9 (claim 0 of 1, speaker 3 of 5, unsupported 0 of 3) | of many lines 0 (0 of 0 lines put up) | it led to 1 more, no hits | besides: set aside 3 | pages: differs 2, same count 10
  == prompt.lines.v1 (its prompt was fixed 2026-12-29T16:40:00Z)
    fair tests : 16 answered of 16 (0 unusable), 271 lines | faults put up 7 of 10 (claim 1 of 1, speaker 3 of 3, unsupported 3 of 6) | of many lines 1 (1 of 7 lines put up) | it led to 2 more, no hits | besides: false alarm 4, left 9, set aside 1, strict 3 | pages: differs 3, same 30
    other cases: 27 answered of 27 (0 unusable), 441 lines | faults put up 12 of 37 (claim 2 of 8, speaker 6 of 12, unsupported 5 of 20) | of many lines 0 (0 of 0 lines put up) | it led to 2 more, no hits | besides: false alarm 4, left 4, set aside 4, strict 3 | pages: differs 11, same 24, same count 22
  ```
  On the stories written after its prompt was fixed the reader has put up 7 of 10 faults on record, with 4 false
  alarms in 271 lines; the base line 7 of 41, with 10 in 630. These are one reader's readings of one model's
  answers, sixteen fair stories for the reader, and they decide nothing.
- **A new case, set down before any judge saw it (30 Dec, 16:45 UTC):** production's one story of the afternoon,
  "Illinois unemployment falls to 3.7% in November, down from 4.8% a year earlier" (14:03 UTC), read line by line
  beside its three reports (one of them by the engine's own reader). **Sound in the three kinds.** Four passages
  are left: "The data was released by the Illinois Department of Employment Security" (no report names the
  agency; they have "state officials" and "Illinois labor officials"); "Officials noted that the decline marks a
  continued strengthening of the state's labor market" and "The state's labor market has been expanding steadily
  over the past year" (lines that weigh; the reports have leaders say conditions are improving and job growth
  is uneven); and the crawl's "falls to 3.7% across all counties" (poor wording, not untrue). The bench holds 44
  cases, 52 faults and 36 passages left; 17 cases are fair tests of the reader and 39 of the base line.
- **Both judges on the forty-fourth case, a fair test of each (staging, 17:19 UTC on 30 Dec), read by hand.** The
  story has no fault on record and four passages left. **The reader put up all four passages left**, each for the
  reason they were left, and one line besides, a false alarm: "Six metro areas saw job gains, while six others
  did not", which the report's "six of the state's 12" says as well. The base line put up three lines: one of
  the four passages, and two false alarms, sentences that give officials what a report does have them say. The
  fair tests now stand at:
  ```
  == prompt.speaker.v2 (its prompt was fixed 2026-12-27T16:46:17Z)
    fair tests : 39 answered of 39 (0 unusable), 650 lines | faults put up 7 of 41 (claim 0 of 8, speaker 5 of 9, unsupported 2 of 27) | of many lines 1 (0 of 7 lines put up) | it led to 0 more, no hits | besides: false alarm 12, left 5, not a fault 5, set aside 9, strict 2 | pages: differs 12, same 33, same count 34, unread 1
  == prompt.lines.v1 (its prompt was fixed 2026-12-29T16:40:00Z)
    fair tests : 17 answered of 17 (0 unusable), 291 lines | faults put up 7 of 10 (claim 1 of 1, speaker 3 of 3, unsupported 3 of 6) | of many lines 1 (1 of 7 lines put up) | it led to 2 more, no hits | besides: false alarm 5, left 13, set aside 1, strict 3 | pages: differs 3, same 32
  ```
- **A forty-fifth case, set down before any judge saw it (30 Dec, 18:45 UTC):** production's story of 18:33 UTC,
  "Texas requires vaccine conscience exemptions for state-funded private schools", read line by line beside its
  three reports (one long report, a note that points to it and a page that only leads to it). **Sound in the
  three kinds:** its dates, its figures and who said what are the report's. Three passages are left: "He noted
  more than 100,000 students currently use the program with over 100,000 on a waiting list" and the script's
  "More than 100,000 students currently use the program" (the report has the comptroller's office give both
  figures in August; he is the comptroller and wrote of the waiting list himself), and "Diocesan schools may
  forgo TEFA funding if they disagree" (his statement's words, given with no speaker). The bench holds 45 cases,
  52 faults and 39 passages left; 18 cases are fair tests of the reader and 40 of the base line.
- **Seven new cases, set down before any judge saw them (31 Dec, 00:30 UTC):** production's stories of 18:58 to
  23:54 UTC on 30 Dec. Four have faults, eight in all (five of a speaker, three unsupported; DEV-51): the French
  parliament's websites, Google's stolen code, the German court, Cuba. Three are sound in the three kinds: the
  sequoias act, the Tulsa monument, and Karnataka's drought relief, which a later report of its own overtakes.
  Eighteen passages are left, each with why. The bench holds 52 cases, 60 faults and 57 passages left; 25 cases
  are fair tests of the reader and 47 of the base line.
- **What comes next.** New production stories go on being read by hand, corrected where a fault is found, and
  added as cases; each is a fair test of both judges. The reader's findings are to be tried as what a repair is
  made from, on staging and changing nothing (DEV-56's trial), before a second version of its prompt. Production's
  profile sets nothing.

### DEV-58 · 2026-12-29 · §3.4, TCK-09, U-53 (a story stays in the reader's list for the ticker's window from when it was written; both profiles)

- **What the spec says.** TCK-09: "The ticker covers 72 hours and ends with a caught-up state." §3.4 ranks a card by
  its base score, halved for every 24 hours since the event was first reported. The engine read the first as: a
  story is listed while its first report is under 72 hours old.
- **What that did.** A story is written when its cluster has passed the gate and its turn with the writer comes,
  and that can be days after the first report: a single source waits for a second, a "not yet" waits for the
  act. Such a story was listed only for what was left of its 72 hours, and one written more than 72 hours after
  its first report was never listed: thirteen of the 198 stories written from 14 to 28 Dec, among them the
  India–US trade story that was corrected on 28 Dec and could not be shown to the owner.
- **The owner's word (U-53): "Yes"**, to counting a story's 72 hours from when it was written.
- **What is built.** `StoryPayload.listed`: a standing story is in `v1.stories.json` and `v1.ticker.json` while its
  first report, its first writing (`published_at`) or its last re-write from the reports of the act
  (`story_revision`, `StoryRewrite.REASON`) is inside `ticker.window_hours`. The console's count of live stories
  follows the same rule. The first report still counts, so no story leaves the list sooner than it did.
- **Read so, and the reading is mine.** A re-write is a writing, since the text that stands was written then:
  eight stories were re-written in December, seven to 64 hours after the report they then dated from. A
  correction is not, so correcting an old story does not bring it back.
- **What does not change.** The rank: a card's score is still halved for every 24 hours since the first report
  (§3.4), so a story written late stands low in the list, and the app says when it was first reported. The app
  is not changed and needs no build. The 72 hours within which a cluster joins a story without a question
  (DEV-30) still count from the story's first report, and so do the seven days within which a story is offered
  to a cluster or to the judge of two stories (`attach_window_days`).
- **Measured** on a copy of production's state of 12:27 UTC on 29 Dec, at a clock of 13:40 UTC: 25 stories by
  the first report, 32 with the change, none lost. The seven gained are the last seven cards of the list (first
  reports of 23 to 26 Dec, written from 26 to 28 Dec).
- **Limits.** A story whose first report is more than seven days old can be listed, and it is offered to no
  cluster and to no judge of two stories. The list can hold more cards than it did; the spec's caught-up state
  and its loading of earlier days are Phase 3's.
- **Held by** `StoryPayloadTest.aStoryStaysInTheListForItsWindowFromWhenItWasWritten`. Six rule breaks seen to
  fail.

### DEV-59 · 2026-12-30 · §9.8, U-49 (the reader of every line screens a profile's new stories; staging only; it changes and refuses nothing)

**What the specification says.** §9.8 has a story checked before it is published, by rules. It has no reader of a
published story beside its sources.

**What is built.** A job, `lines_screen`, that puts each newly written story of the profile to the reader of every
line (`prompt.lines.v1`, DEV-57) beside the pages it was written from, and keeps what the reader says in a table of
its own (V23, `lines_screen`). It is a screen for a reading by hand. It changes, holds and refuses no story, and
nothing reads the table but the person who reads its rows.

- **Switched by `pipeline.lines_screen_per_run`** (0 to 6; unset, none). Staging sets 2. Production's profile does
  not set it: whether production's stories are screened is the owner's word, asked at 06:45 UTC on 30 Dec and not
  yet answered. A test holds both.
- **A story is due once for each writing of its text**: when it is published, and again when it is re-written from
  the reports of the act. A correction is not a writing. The newest first; a story whose text is older than three
  days is left.
- **It is shown what the writer was shown.** The pages the story was written from are read again, by the rule of
  the judge of who said what (DEV-52): a story one of whose pages reads much shorter now, or is in another
  language, is set apart with a note and not asked about. A story none of whose pages can be read keeps no row
  and waits; a run looks at up to four stories for each one it may ask about, so that such a story keeps no other
  waiting. A request that the day's ceiling stops keeps no row.
- **What is kept.** The story's version, the lines shown, what each page gave (an outlet, a count of words and a
  digest, and no text), the count of lines the reader would not pass, and its answer. **A line that was passed
  keeps its verdict and none of the page's words named for it**: the state file is public, and the words named
  for every line of a story would add up to much of a page (F-02). A line put up keeps the words it was put up
  for, to 300 characters. The bench's own table keeps every line's words as before; it holds a fixed set of
  cases, on staging only.
- **What it costs.** One request a story, about three minutes each on the model in use: at two a run, up to about
  seven minutes of a staging run and two of its requests.
- **Checked before it went out.** V23 was applied to copies of production's and staging's states of 30 Dec: both
  whole, no foreign key broken. On staging's state 32 stories were written in the last three days, so the screen
  starts with the two newest and does not reach the older ones while new ones keep coming.
- **Limits.** The reader is a candidate measured on a bench of one reader's readings (DEV-57): what it puts up is a
  prompt for a reading, not a finding. It reads the story as it stands when it is asked, so a story corrected
  before it is asked is read as corrected. Its known weak points are a scheduled event told as done, a figure
  given for the wrong place, and a claim whose words stand in the report in the speaker's mouth.

- **Its first run (staging, 10:30 UTC on 30 Dec), read by hand beside the stories' reports.** Eight stories were
  due; it asked about two and set one apart. 31 lines, 2 put up, no false alarm. No line that was passed kept a
  word of a page.
  - South Korea's impeachment trial: the summary has the court's window run "to June 8, three days before Jo's
    mandatory retirement". The report has the window run to June 8 and "Jo is due to reach mandatory retirement
    three days earlier". **A real fault, of the kind U-52 corrects.** It is staging's story, which no reader
    sees, so it is counted and not corrected. Production has no story of this event.
  - France's bird flu status: the script has "France has lost its bird flu-free status". The report's body has
    "will lose" and its headline "loses". Strict.
- **A story's pages are waited for (30 Dec, after that run).** The story set apart was staging's own of that run.
  One of its pages had given the writer 648 words at 10:24 UTC; at 10:29 and 10:30 the outlet's robots.txt did not
  answer, which the fetcher reads as a refusal (RFC 9309). Measured on staging since 27 Dec: of 207 pages read
  again after giving a writer text, 3 gave none (1 of the 32 read again within fifteen minutes) and none read
  shorter. **So a story whose pages do not read as they read to the writer, or cannot be read at all, keeps no row
  while its text is under six hours old, and is then set apart with a note.** A story one of whose articles is in
  another language is set apart at once, as before. The judge of who said what is unchanged, and the row of that
  run stays as it was kept.

- **Its second run (staging, 11:43 UTC on 30 Dec), read by hand beside the stories' reports.** Two stories, 34
  lines. No story waited or was set apart. One story (the EU's deforestation law, 18 lines) had nothing put up.
  The other (India's Railways Bill, 16 lines) had 4 lines put up, each as a minister's claim said as plain fact:
  - "The legislation gives the Railway Protection Force powers ...": **a false alarm.** Two of the reports say so
    in their own voice ("gives the Railway Protection Force additional powers", "empowers RPF").
  - "A programme was under way to manufacture 17,000 ... coaches" and "Bullet train corridors are joint ventures
    ...": strict. Each is the minister's account of his own ministry's work, in a sentence that follows
    "Vaishnaw said".
  - "The Bill provides that the Railways first request the Commissioner of Railway Safety to inspect ...": **a
    real fault, a small one.** The reports have the minister say the Railways will do so once the Bill is law;
    none gives it as a provision of the Bill. Staging's story, so counted and not corrected; production has no
    story of this event.
- **The tally of the screen on staging's stories, two runs:** 4 stories, 65 lines, 6 put up: 2 real faults, 3
  strict, 1 false alarm. Only the lines it puts up are read by hand here. What it passes in a staging story is
  not read, so this says how often a line it puts up is worth the look, not how much it misses; the bench says
  that, on production's stories (DEV-57).

- **Its third run (staging, 13:04 UTC on 30 Dec), read by hand beside the stories' reports.** Two stories asked
  about, 31 lines, 3 put up, **all three real faults of one kind: officials or a body given what the reports say
  in their own voice.**
  - The Ebola toll: "DRC health officials say conflict in the east is hampering containment ...". The report has
    the officials give the toll, and says in its own voice that the conflict has hampered containment.
  - Pakistan's banks, twice: "The State Bank of Pakistan said most banking services were restored by Tuesday night
    ..." and "The State Bank of Pakistan said on Wednesday that several institutions ... suspended digital
    services on Tuesday ...". The reports say both in their own voice; the bank's statement says that some
    institutions may restrict or suspend services.
  Staging's stories, written with the eleventh story prompt: counted and not corrected. Production has no story
  of the first, and none yet of this day's report of the second.
  A third story was set apart as unread, by the rule above: its one page refuses by robots.txt, as it did when
  the story was written eight hours earlier from titles alone (EC-09, flagged as limited source text).
- **The tally of the screen on staging's stories, three runs:** 6 stories, 96 lines, 9 put up: **5 real faults, 3
  strict, 1 false alarm.** As before, only the lines it puts up are read by hand here.
- **Seen in those rows, and not the screen's business.** The Ebola story was written from one item of 94 words
  (the other page gave no text), and its summary gives that item back nearly sentence for sentence: a summary has
  to hold 120 words. Since 20 Dec production has written 117 stories: 2 from titles alone (EC-09; both before
  25 Dec), 1 from under 100 words of page text and 2 from 100 to 199. Whether a story should wait for more text
  than that is a question for the owner, with these counts; nothing is changed.

- **Its fourth run (staging, 17:12 UTC on 30 Dec), read by hand.** Two stories, 31 lines, 2 put up, both in a
  crawl and both for an extent:
  - India's chargers: "India funds 11,864 EV public chargers nationwide". The reports and the story's own other
    lines have 14 states and three union territories. **A real fault, a small one**, of the kind corrected in
    production on 30 Dec ("across Australia" for two states).
  - The winter storm: "cut power to 570,000 in Northeast", put up because the report has "from Virginia to
    Maine". **A false alarm:** the report's own headline has "in Northeast".
  And one miss that is known only because production's story of the same event was read by hand: the chargers
  story gives one state's 238 locations as the scheme's, and the reader passed it here as it passed it on the
  bench.
- **The tally, four runs:** 8 stories, 127 lines, 11 put up: **6 real faults, 3 strict, 2 false alarms**; one miss
  known.

### DEV-60 · 2026-12-30 · §9.8, U-49 (a repair made from the reader's findings is tried on published stories; staging only; it changes nothing)

**What the specification says.** §9.8 has a draft checked by rules before it is published. It has no step that
writes a faulty line again.

**What is built.** A job, `lines_mend`, that takes a published story for which the screen (DEV-59) has put a line
up, has the writer's model write those lines again from the reader's findings (`prompt.mend.v1`), puts each new
line through the checks that new words of a story go through, and has the reader read the story as it would then
stand. What came of each line is kept in a table of its own (V24, `lines_mend_trial`). **No story is changed, held
or refused.** It measures what U-49 leaves open: what a repair made from these findings would do to a story.

- **Why this, and not the first repair (DEV-56).** That one writes again what the judge of who said what puts up,
  in a deck and a summary only, and is switched off because its judge takes a relayed announcement for the
  report's own words. The reader of every line reads every field for three kinds of fault and names the part that
  fails and the source's words; on the stories written after its prompt was fixed it put up 7 of 10 faults a
  reading by hand had found (DEV-57). And the newer story prompt does not end the faults: all five real faults
  the screen has found are in stories written with it (DEV-59).
- **Switched by `pipeline.lines_mend_trials_per_run`** (0 to 4; unset, none). Staging sets 2. Production's profile
  does not set it. A test holds both. Whether a repair or a refusal ever runs on a story before it is published
  is the owner's word.
- **What a trial is.** A row of the screen with a line put up, the newest first, once for each version of the
  repair's prompt. The story has to read as the reader read it, and its pages as they read then (by their
  digests); otherwise the row is set apart with a note and no model is asked.
- **What the writer's model is told.** The three kinds and what to do with each: a speaker is given only what a
  source has that speaker say, and what a source states itself is stated with no speaker; a claim is given to
  who makes it; an unsupported part is made to say what the sources say, or left out. To read the sources
  itself, because the reader can be wrong, and to return a line that the sources bear out as it stands. To
  change only what fails. Not to write "will".
- **What counts as taken.** A new line that passes the story job's own checks for a field's new words (the words
  of Chapter 17, numbers and names against the sources, the field's length) and that the reader, asked again
  about the story as it would read, passes. Otherwise it is kept as refused, as still put up, or as left as it
  stands, with why.
- **What is kept.** For each line asked about: its old words, its new words and what became of it. These are the
  story's own lines; none of a page's words is kept.
- **What it costs.** Two requests a trial, one of the writer's model and one of the fast model: four a run on
  staging.
- **Checked before it went out.** 648 tests, six of them new; twelve rules broken once and seen to fail. V24 was
  applied to copies of production's and staging's states of 30 Dec: both whole, no foreign key broken. The job
  was run on the copy of staging's state with the real pages and no model reached: all five rows of the screen
  with a line put up are read as faults of stories that still read as they did, and the first reached the
  writer's model with its pages unchanged. On the copy of production's state the job says it is skipped.
- **How it will be read.** Each new line by hand beside the story's reports: true to them, worse than the old
  line, or a rewrite of a line that needed none. The first candidates are the five stories of DEV-59: nine lines,
  of which a reading by hand found five real faults, three strict and one false alarm.
- **Limits.** The reader that reads a new line is the reader that put the old one up, so its second reading is
  weak evidence and the reading by hand is the measure. No check reads who said what. A trial is shown only the
  pages the story was written from. Staging's writer is a trial model, not production's. Staging had used
  most of its requests of 30 Dec when this went out, so its first trials may wait for 00:00 UTC.

- **Its first run (staging, 17:55 UTC on 30 Dec).** The build and its tests passed under Gradle, and V24 was
  applied to staging's state, which is whole. Seven rows of the screen were due. No trial was made: staging had
  used its 400 requests of the day, so the job asked nothing and kept nothing. The first trials are for the first
  run after 00:00 UTC.

## Log (append-only, newest last)

| Date | Entry |
|------|-------|
| 2026-11-29 | Log created from Chapter 2 (Phase 0, step 6). U-01 recorded from the owner's instruction. |
| 2026-11-29 | O-01, O-02 and O-11 put to the owner with recommendations: GitHub Actions; an Anthropic key with a US$5 cap; personal use; a new branch. |
| 2026-11-29 | Owner's answers: GitHub Actions; "Free" (U-02); personal use; a new branch stacked on Wave 4 (PR #482 stays open). |
| 2026-11-29 | DEV-01 to DEV-04 recorded. Phase 0 plan approved by the owner. Work moves to branch `claude/world-state`. |
| 2026-11-29 | First staging run: `models.github.ai` answers 200 "OK" to everything, and GitHub retired the service on 30 July 2026. F-01 recorded; the inference probe now requires a real chat completion; the provider choice is put to the owner. |
| 2026-11-30 | The repository is found to be public (F-02), and 52 of its crash reports to carry the assistant's text (F-03). Both put to the owner, with the provider choice. |
| 2026-11-30 | Owner's answers: stay public and purge (U-03); public, headlines only (U-04); OpenRouter's free models (U-05). DEV-05 recorded. The 52 reports purged from `debug-reports`, and `ReportRedaction` added to the app. |
| 2026-12-12 | The owner adds `GUARDIAN_API_KEY` and `OPENROUTER_API_KEY`, and Phase 1 starts. Staging finds both keys working; a free model that is busy upstream now hands the probe on to the next. The Guardian's terms page is not served by its content API (403), so the Guardian stays off until the terms are read another way. DEV-06 recorded. |
| 2026-12-12 | GDELT's search API refuses GitHub's runners (most requests 429; one or two articles a run), so discovery moves to GDELT's own 15-minute files, matched by headline. DEV-07 recorded. |
| 2026-12-12 | S6: the state file is carried between runs on the prerelease `world-state-staging-data` (`worldstate.db.gz`, plus one snapshot a day kept for 14 days). The first carried-state run stopped at SQLITE_CANTOPEN, because no step made its work directory; fixed in `8015701`, and the tests now start without one. The next run saved 209,428 bytes (264 articles, 102 clusters). A restore drill from the public file matched the manifest exactly, with gzip CRC and `integrity_check` passing. A re-run carried on from it: GDELT resumed at its cursor (2 new files, 55 new articles, 319 in all, no duplicates), the daily clean-up did not run twice, and the drill matched again. |
| 2026-12-12 | S7: the owner console skeleton in the app (MENU ▸ SYSTEM ▸ World State Console). It reads the public `v1.manifest.json` with no key, keeps the last copy that read, and shows health, daily cost, the state file, jobs and probes. Pushed with `[skip ci]`; its app build is started by hand once the star catalogue has warmed on `main`, so two Gaia crawls never run at once. |
| 2026-12-12 | The owner asks for World State to be part of the News tab rather than a screen reached through a menu (U-06). S7b: News gains a World State tab after Breaking (a status panel, the developing stories, the one-outlet stories and the sources' attribution), and Breaking opens with a band of the top three developing stories. Articles open in the app's reader. The console moves from MENU ▸ SYSTEM to the tab's CONSOLE button. The app reads production and falls back to staging until production publishes, downloads the cluster list again only when the manifest names a newer run, and keeps the last good copies for offline use. That reuse compares times, so every payload of a run now carries the run's one time (`13aa489`). The star catalogue warmed on `main` (run 48981164001), and S7 and S7b go out in one app build. |
| 2026-12-12 | S7 and S7b reach the phone in LCARS build #2260 (published 23:18 UTC). |
| 2026-12-12 | S8 starts: the owner chooses "Start hourly runs" (U-07). `world-state.yml` gains a `workflow_call` entry: an `environment` input, one run per environment at a time, and a called run checks out the World State branch. Its push path passed staging (12 files, 488 articles stored). PR #484 adds `.github/workflows/world-state-schedule.yml` to `main`, hourly at minute 23, merged as `9d4bc62` with `[skip ci]`, so `main` built nothing. The first production run, started by hand at 23:28 UTC, found no state file and started one on `world-state-data` (213,813 bytes, with the day's snapshot). It stored 241 articles from 12 files and published 98 clusters (19 with two or more outlets) to the `world-state` prerelease. Production asks OpenRouter only for its catalogue, not a completion (`production.json`). The 48-hour run is counted from here. |
| 2026-12-13 | The owner reads World State as unfinished, and it is: Phase 1 only collects and groups headlines. U-08 recorded: the specification's phase order stays; proposed futures will go live without approval (D-10 off); no seed futures on the phone. Phase 2 (gate, write, verify, publish) follows Phase 1's 48-hour run and spot-check. |
| 2026-12-13 | Phase 2 starts (P2.1): `ModelClient` is the engine's one way to ask a model. Every request is a `model_call` row (prompt version, model, outcome, tokens, US$0), counted against a daily ceiling per environment under OpenRouter's 1,000 free requests a day: production 700, staging 150. A busy free model hands on to the next; a refused answer is retried once with its reasons, then goes to its fallback (§14.13). `GitHubModelsProbe` is deleted (F-01). |
| 2026-12-13 | P2.2, the gate, ran on staging for the first time. 421 clusters were waiting; it judged 30, and 4 passed (the Canada–India trade deal three times, and a single-source ceasefire report at LOW confidence). Both Gemma models answered 429 at once, and every later request went straight to Nemotron Ultra. But Nemotron took about 50 seconds a request and stopped at the 3,000-token limit on six batches of nine, spending it on reasoning, so the JSON was cut off. Fixes (P2.2b): requests carry a reasoning effort (the gate asks for low); a cut-off answer is noted and its one retry gets twice the budget; the gate's budget is 6,000 tokens; the fast tier moves to `meta/muse-ember-1.1:free`, the newest free model with JSON output (all 11 free models are reasoning models). DEV-08 and DEV-09 recorded. |
| 2026-12-13 | P2.4 wrote its first story on staging: an Unconfirmed FORESHADOWING WAVE on the US–India trade talks. Its first draft was refused (a 249-word summary, and an unsourced "two"), and the retry passed. Four single-Tier-3 clusters were held without a model request. Production's hourly schedule had not fired since #484 merged with `[skip ci]`, so the workflow was disabled and re-enabled to register it again (no push to `main`). |
| 2026-12-13 | P2.5: the run publishes `v1.ticker.json` (light cards, highest §3.4 score first) and `v1.stories.json` (the window's stories in full, with their sources as headlines and links). That is two files, not one per story as §12.5's API would serve, because a release would otherwise gain hundreds of assets uploaded every run (a DEV-03 mapping). Each story stores its base score, M × (1 + ρ), and the phone applies recency. The manifest gains a `pipeline` summary for the console. In the app, News ▸ World State lists the written stories, and each opens in place to read in full; clusters without a story stay below. The console shows the pipeline and the review queue. |
| 2026-12-13 | P2.6 starts: the gate's golden set (200 clusters, drafted labels) and its runner, which staging runs once per prompt version and model. DEV-12 recorded. The owner's correction page is private; the reference stays the draft until the owner finishes it. |
| 2026-12-13 | P2.6's first golden run on staging answered all 200 clusters in one run: precision 0.54, recall 0.67 against the draft. Prompt changes wait for the owner's corrections. |
| 2026-12-13 | Production's schedule had still not fired by 05:51, missing 04:23 and 05:23 after the re-enable. The owner chose to edit the schedule file on `main` without the skip marker: #485 merged at 05:55, and the LCARS build it started on `main` (#2263) was cancelled six seconds in, while setting up, so `latest` stayed #2262. There was still no scheduled run by 07:17. GitHub reports no incident, but this repository's only other schedule, nutrition's monthly build, has fired 6 to 9 hours late in each of its last three months. So GitHub's scheduler may be holding this repository's runs for hours. |
| 2026-12-13 | Production's first Phase 2 run, dispatched by hand at 07:18 under U-07, migrated its state to V7. It read 12 files (336 articles), gated 120 clusters (31 passed) and wrote 2 stories. Both were on the Canada–India deal: the two clusters stood at 0.58, under DEV-11's floor of 0.60. The floor moves to 0.50 (DEV-11, recalibrated). |
| 2026-12-13 | Still no scheduled run by 09:19, ten hours after #484. The repository is not a fork, every workflow reads active, and every merge and dispatch is the owner's own account. U-09 recorded: the owner chose a chain run by GitHub alone, merged as #486 with the skip marker, which started no build. Its script was run against a fake `gh` in five cases, and breaking either guard changed its case's outcome. The chain starts once the owner has added the `world-state-hourly` environment with its wait timer. |
| 2026-12-13 | GitHub's scheduler fired the workflow once, at 19:17 UTC, hours late. Its production job passed. Its `next` job named `world-state-hourly`, and GitHub created that environment there and then, unprotected, because a job had named it. The guard saw a run 12 minutes old and started nothing. The owner made `world-state-hourly2` with the 55-minute timer, and #487 (skip-marked, so no build) points the chain at it. Chain run 1 was dispatched by hand at 21:29: production passed, and `next` waited on the timer. Run 2 started itself at 22:27:59 (`github-actions[bot]`) and passed, so the chain works. Phase 1's 48-hour run is timed from run 1, to 2026-12-15 21:29 UTC. Check-ins are set for the night, +24 hours (the cluster spot-check) and +48 hours. |
| 2026-12-14 | Phase 1's 48-hour run, at 24 hours. The chain made 26 runs since run 1: 25 passed and 1 was waiting on its timer. GitHub's scheduler fired once more, and the newer-run guard absorbed it, so the chain stayed single. The longest gap between runs was 65 minutes. Production's manifest (21:35) read OK, with no job failing in a row and 26 live stories. The gate passed 257 of 1,862 verdicts in 24 hours (13.8%, inside §9.5's band), and 280 of 700 model requests were used. The S8 cluster spot-check passed 100 of 100. The sample was 100 drawn at random (seed 20261214) from the 256 multi-article clusters first seen since run 1, out of 1,237 clusters in all. Every distinct headline was read, including all 10, 16 and 20 headlines of the three largest, and each cluster groups one real event. 46 were copies of a single syndicated headline. What the sample cannot show is that one event can still be split across clusters: the holiday ceasefires in three, the EU's information-manipulation sanctions in two, the India–US trade talks in four. Joining those is DEV-11's story-level attach. |
| 2026-12-15 | Phase 1's done-when is met, and production's `ingestion` flag goes on (G-09). The 48 hours from 21:29 UTC on 12-13 held 50 runs, all passed: 48 from the chain and 2 late scheduled runs that the newer-run guard absorbed. The longest gap was 66 minutes and the median 59. Inside those runs, each job ran OK every hour, with 0 failed job runs (Guardian and the golden runner are skipped in production by design). The spot-check found 100 of 100 clusters grouped right. After 50 runs, production's state holds no duplicate articles, cluster memberships, stories, story sources or gate verdicts. The tests behind that include `IngestTest.aRerunReadsOnlyNewFilesAndStoresNothingTwice` and `StoreTest.migratingTwiceDoesNothingTheSecondTime`. The detail is in `docs/history/2026-12-15-world-state-phase-1.md`. The same day the gate passed 21.2% (372 of 1,755), above §9.5's band, which is Phase 2's work. |
| 2026-12-16 | U-10 recorded: the owner redefined world-changing by consequence, not category, and set five steps. Step 1 is built behind `pipeline.gate_definition` (DEV-13): `prompt.gate.v2` with five kinds, `prompt.story.v2` with the role rule, and migration V8. Staging runs it, and production stays on the first prompt. Step 2's labels: the 200 clusters were re-drafted by two labelers per batch, blind to every gate verdict and to each other. They agreed on 198 of 200 verdicts and on 34 of 35 kinds, and the three splits were ruled and noted. 35 pass (30 passed in the first draft, under §9.5). Two reviewers then read the change, one for fidelity to the owner's words and one for correctness. They raised 12 points, all fixed before the first push, because a shipped prompt version and a shipped migration never change. The engine suite is 261 tests, and 26 rule-break cases were each seen to fail. Read from production while this was built: the gate passes about 240 to 370 clusters a day, but the story job takes 5 clusters a run, 125 a day, and nearly half of those are single Tier 3 clusters it holds without writing. So 60% of the passed clusters older than a day were never reached. That goes to the owner with the new pass rate (step 4). |
| 2026-12-16 | Steps 2 to 4 of U-10. Staging ran gate v2 (`2db91ad`): the schema moved to 8, and the golden set answered 200 of 200 under `prompt.gate.v2` on Muse Ember. Against the U-10 draft labels it scores precision 0.56 and recall 0.83, and it passes 52 of the 200 (26%; 95% range 20 to 33%). The first prompt's stored answers, scored against the same labels at no cost, give 0.54 and 0.57, with 37 passes (18.5%). So v2 finds what the first prompt missed, and passes about 1.4 times as much. The two disagree with the labels on 29 verdicts: 23 passes the labels reject (mostly talks, proposals and statements filed as a change now, plus a few regional projects) and 6 misses. No kind mismatch changes a story's role. The owner's correction page shows those 29 and 10 seeded-random agreements, on the same private link, with answers kept in its `answers_u10` collection. Numbers given to the owner before any band: at 26% of about 1,790 gated clusters a day, about 465 would pass (240 to 370 pass now). The cost stays US$0, and requests stay near 350 a day (gate about 200; stories about 150), because the story job's cap of 5 clusters a run decides what is written, not the gate. Handling every pass would take about 550 story requests a day, which with the gate's 200 is over production's 700. The band, the cap and its order, and production's move to v2 are the owner's to decide. |
| 2026-12-16 | U-11 recorded: after reviewing gate v2's golden set the owner asked for six changes "as gate v3", gave five label corrections in the same message (the review page had saved none), and chose "Hold now, route later" for point 2. Built first (DEV-14): `prompt.gate.v3` behind `"u11"`, on staging only, with a sixth kind, a "not yet" mark on each rejection (migration V9), and a re-read of a not-yet cluster as it gains new articles. The labels: the owner's five changes; then every row that could pass (92) was labelled again from the owner's words by two blind labelers and by Claude Code, who agreed on 90 of 92 verdicts between the two labelers. Seven rows the owner had not seen flipped where all three agreed (019, 033, 059, 061, 096, 120, 157), four stay open (056, 069, 074, 114), and 25 of 200 pass. The labels were fixed before any v3 answer existed. Against them gate v2's stored answers score precision 0.42 and recall 0.88 with 52 passes; against the owner's five changes alone, 0.56 and 0.91, the review's own figure. One reviewer read the change before the push and raised 13 points; eight changed the prompt, the re-read rule, the counts or this record, and the rest are noted in DEV-14. The engine suite is 263 tests, and 32 rule-break cases were each seen to fail. Measured while planning: about 30% of the 200 golden clusters are a fragment of an event that has another cluster in the sample, and in a seeded sample of 100 of staging's clusters, 41 are. That is point 6, built next. |
| 2026-12-16 | U-11's points 6 and 2, and the free models. **Models (DEV-16):** OpenRouter withdrew the fast model between 07:50 and 08:28 UTC. Every request fell through to Nemotron Ultra at about two minutes each, and staging's gate v3 set stopped at 60 of 200. Now a withdrawn model is not asked again in a job (`8fbcdc6`), a golden set is answered only by the model it is scored for, production's fast tier names Nemotron Ultra, and staging tries replacements first: GLM-5.3 answered 429 throughout, and Nemotron 3.5 Super VL is next. **So gate v3 has no score yet.** What exists is Nemotron Ultra's answers to the first 70 cases, given as the fallback: 6 passes, none of them wrong by the labels, and 3 misses. **Point 6 (DEV-15):** the cluster merge was built, and then reworked before any push after two reviewers read it. They found no lost row, and two faults that would have joined different events. What ships merges only on the fast model's answer, leaves stories alone, has the gate read a merged cluster again, and logs every article moved. On a copy of staging's state the search took three seconds and found 581 pairs to ask among 1,716 clusters. **Point 2 (DEV-14):** the evidence prefilter is built and tested, and nothing calls it until Phase 6. On a real day 125 of 1,223 rejected clusters (10%) cleared its floor against twelve trial statements, which is about 13 requests a day, to be capped at 24. The engine suite is 298 tests, and 42 rule-break cases were each seen to fail. On a copy of production's state the new code migrates to schema 10 and gives the same gate and story queues as the code before it. One gap stays open (DEV-14): a story written after a "not yet" is dated and sourced from the whole cluster. |
| 2026-12-16 | The gap the DEV-15 review found in DEV-14 is closed. After a "not yet", a story is built from the articles that joined its cluster after that verdict: it is dated from them, fetched from them, and §9.4 counts them alone (`StoryJob.actSince`). Three tests and seven rule-break cases, each seen to fail; the engine suite is 301 tests. Nothing changes where no verdict carries the mark, which is production today. |
| 2026-12-16 | Staging's first run with the merge (`7a8ca23`, 10:10 to 10:51 UTC). The second trial model, Nemotron 3.5 Super VL, answered all 25 of its requests at about a minute each, and the gate's set reached 80 of 200 under `prompt.gate.v3`: 6 passes, none of them wrong by the labels, and 5 misses. It agrees with Nemotron Ultra on 69 of the 70 cases both have answered. The merge found 733 pairs and merged none: its one batch of 20 pairs came back empty from both models, which had spent their whole 4,000 tokens thinking. An empty answer that used its whole budget is now retried with twice the room, every request gets twice its prompt's budget (`models.token_budget_factor`), a merge batch is 10 pairs, and each golden set may run 20 minutes (DEV-16). Two tests and seven rule-break cases, each seen to fail; the engine suite is 306 tests. |
| 2026-12-16 | Two rules from reading the shipped merge once more. When no model answers, the gate and the golden jobs stop asking for that run, as the story and merge jobs do. And when the gate reads a merged cluster again and no longer passes it, a hold that was waiting on that cluster is resolved. Two tests and three rule-break cases, each seen to fail; the engine suite is 308 tests. |
| 2026-12-16 | **Gate v3's score.** Staging's run of 11:01 to 12:06 UTC (`8cb8846`) finished the golden set under `prompt.gate.v3` on Nemotron 3.5 Super VL: 15 of 200 pass (7.5%), precision 0.93 and recall 0.56 against the committed labels (25 pass), and 1.00 and 0.47 against the owner's five changes alone (32 pass). It meets the precision target and misses the recall target; v2 on Muse Ember had 52 passes, 0.42 and 0.88. Its one wrong pass is a row the owner has not seen (157), and its eleven misses are four cyberattack reports, four measured trends, the solar plant, and two it marks "not yet". The model changed with the prompt, so the fall is not all the prompt's (DEV-14). The same run made the first merges: 53 clusters joined on the judge's answer and 6 kept apart, all read, none plainly wrong, and 802 pairs still wait. The judge's own set stands at 120 of 153 with no wrong "same". Production's run of 11:08 on the new code read OK, on schema 10, with Nemotron Ultra: it gated 60 of 93 due clusters in its eight minutes and passed 1. |
| 2026-12-16 | After the score. Staging now also runs the gate's golden set under v2 and v1 on Nemotron 3.5 Super VL (`golden.also_definitions`), so the three prompts can be compared on one model and production's own gate has a score again. The gate's time limit is 15 minutes, because production's gate read 60 of 93 due clusters in 8. Staging's ceiling is 300 requests a day. One test and four rule-break cases, each seen to fail; the engine suite is 309 tests. Noted for the owner: production now starts about every 75 to 80 minutes, because the chain's timer starts when a run ends and runs take 20 to 25 minutes on the slower model (DEV-16). |
| 2026-12-16 | **The afternoon.** Staging's run of 12:17 to 13:19 UTC (`32cab84`) finished the merge judge's golden set: precision 0.99 and recall 0.91 on 153 pairs, both targets met. It took gate v2 on Super VL to 90 of 200: on those 90 cases v2 passes 22 on Muse Ember and 12 on Super VL, and v3 passes 7, so about two thirds of the fall in passes is the model's (DEV-14). 44 more clusters merged and 10 pairs were kept apart; all 97 merges so far were read and none is plainly wrong. The split rate after merging is not measured, and staging cannot measure it: each run brings about 150 new pairs and the judge answers about 55 (DEV-15). Tracing the sample read before merging found one fault, now fixed: a cluster whose question was dropped never asked about its next-closest partner. **Production** got no answer from Nemotron Ultra in two runs running (12:27 and 13:29 UTC) and gated nothing. The fast tier now names Super VL and the main tier Nemotron Ultra, each behind the other; a model that gives no answer is asked last for the rest of its job, and the record names the kind of failure (DEV-16). The engine suite is 313 tests, and 8 rule-break cases were each seen to fail. |
| 2026-12-16 | **Gate v2 on v3's model, complete.** Staging's run of 13:50 to 14:41 UTC (`9f95ce8`) took `prompt.gate.v2` on Nemotron 3.5 Super VL to 200 of 200: 28 pass (14%), precision 0.61 and recall 0.68 against the committed labels, where v3 on the same model has 15 passes, 0.93 and 0.56, and v2 on Muse Ember had 52, 0.42 and 0.88. So the model took away most of the passes (52 to 28) and the prompt most of the wrong ones: of the 14 clusters v3 no longer passes, ten are wrong passes by the labels and four are right ones (049, 056, 114, 192). Seven misses are the model's under either prompt (DEV-14). v1 stands at 50 of 200. The same run merged 56 more clusters and kept 9 pairs apart; all 153 merges so far were read, none plainly wrong and eight arguable, and the queue grew again, to 936 pairs (DEV-15). Staging used 294 of its 300 requests for the day. |
| 2026-12-16 | **The judge checked blind, and U-12.** Two blind labelers labelled the 178 pairs the merge judge had answered on staging, with 61 control pairs (one workflow, 286k tokens). Each called all 153 merges one event; of the 25 pairs kept apart they agree on 11, split on 2 and call 12 one event; and both read a lead-up and its outcome as one event (DEV-15). Production had gated every run since its models were fixed. Asked four questions, the owner chose: review the merge code and then merge in production; a lead-up and its outcome in one cluster; production to gate v3 now; and a gate v4 drafted and judged on fresh clusters (U-12). |
| 2026-12-16 | **U-12 built, as far as its review allows (DEV-17).** One reviewer read the slice before any push and found twelve things. The blocker: after a lead-up cluster joins its outcome, the lead-up's reports can still corroborate the act in every order of events but one, so `prompt.merge.v2` and production's merging are held until the lead-up's articles are known one by one. Fixed before the push: earlier passes were read in among the news; a hold after a "not yet" never held; a question that aged out stranded its cluster; the doubled reading counted every prompt's verdicts; one request without an answer demoted the tier's own model; the run's finding on its model requests had three gaps. **Shipped:** production runs `prompt.gate.v3`, a pass counts only when the deployed gate gave it, and a run in which no model answers reads DEGRADED. **Gate v4:** 100 fresh clusters labelled blind (96 agreed, 28 pass), and the draft narrowed to the owner's words by its own reader. The engine suite is 327 tests; 29 rule-break cases were each seen to fail. Workflows this arc: 2.89 million tokens. |
| 2026-12-16 | **Push 1 is out, and gate v4 is a candidate (DEV-18).** `3e2997c` went to `claude/world-state` at 20:23 UTC: staging's Gradle test step passed, and production takes gate v3 from its next run. Staging's own run reached its day's ceiling of 300 requests after six, gated nothing and still read OK, which showed one more gap in the new finding; fixed. `prompt.gate.v4` is in the engine under the definition `"u12"`: v3 with three of the owner's rulings written in. No environment gates by it. Staging's golden job scores it beside v3, on the 96 fresh clusters first and then on the 200. Every shipped gate prompt is now pinned by its digest. The engine suite is 329 tests; 14 rule breaks were each seen to fail. |
| 2026-12-16 | **Production's first run on gate v3** (21:09 to 21:33 UTC, on `473b724`). The gate had 805 clusters due, 653 of them the first gate's passes, and read 110 in its 15 minutes: 51 never read, and 59 that the first gate had rejected and that had doubled since. No earlier pass was read ahead of them. **5 passed** (4.5%: four CHANGE_NOW, one MEASURED_TREND) and **9 were marked "not yet"** (two warnings, a pledge, talks that are eyed, a moratorium proposed, a verdict awaited, a lawsuit proceeding, a partnership announced, an opinion on a deal). The story job took the five: one story written under `prompt.story.v2` (Nigeria's inflation falling for a sixth month, eight sources); one cluster attached to a story first reported on 2026-12-12, which has left the 72-hour ticker (an explainer of the United States-Vietnam trade deal; the signing itself has a story on the ticker); two held as single Tier 3 sources (§9.4); one held after the writer twice named a country its sources do not (§9.8). 18 model requests, 13 usable; 269 of the day's 700 used. Health OK, and the new finding read "13 of this run's 18 model requests gave an answer that could be used". Left over for the next runs: 42 old rejections that had doubled, then the earlier passes. The day's pass rate reads below the band's 5%; the band is still the owner's open decision. **Seen, and the owner's to settle:** a cluster the gate passes can attach to a story up to seven days old (Appendix B.3's attach window), and the ticker shows 72 hours, so an act can join a story that readers no longer see, or one whose headline still says the act is coming. |
| 2026-12-17 | **U-13.** Production's first three runs on gate v3 (16 Dec, 21:09 to 23:18 UTC) were read from its state file. 330 clusters read, the news ahead of the first gate's passes every time. 30 passed (11 of 263 news clusters, 4.2%; 19 of 67 old passes were kept) and 52 were marked "not yet". Of the 30 passes 17 were taken up: 1 story; 6 attached to stories written before the act; 6 held as single Tier 3 sources, most of them one-article fragments; 4 held after the writer's draft failed twice, three of those for form alone (a crawl of 91 characters, a quote over 14 words, a link to an id that does not exist). The India–EU trade deal was signed that day: 14 clusters reporting it passed, and they were attached to two stories headlined "scheduled to sign" and "ahead of Brussels signing", so no story said it was signed. The specification already asks for the re-write (§9.3 step 4, PIP-07: "re-write on material change"); the engine had built the attach without it (DEV-11). The owner chose the re-write, the guard before merging, the labels with 074 flipped too, and "same event" for an outcome that went the other way. **Labels changed with this row.** `gate-v1` is the owner's now: 22 of 200 pass. On Nemotron 3.5 Super VL gate v3 has 12 right passes, 3 wrong and 10 missed (precision 0.80, recall 0.55; it was 0.93 and 0.56 while 056, 069 and 074 counted as passes), and gate v2 reads 0.50 and 0.64. |
| 2026-12-17 | **A story is re-written when the act arrives (DEV-19).** §9.3 step 4 and PIP-07 ask for it, the owner chose it (U-13), and the engine had only attached. A story is due when its text rests on no pass of a gate that requires the act and such a gate has since passed one of its clusters. It is re-written from what joined after it was written, with the writer and checks of a new story, over the same story; what it replaces is kept (`story_revision`) and each changed tag writes a `tag_event` (DAT-05). On a copy of production's state four stories are due: both India–EU stories, the Vietnam trade deal story and the United Kingdom cyberattack story. With it, a deviation from §14.13 that the owner approved: on the retry a faulty quote or cover line is dropped, and a draft refused for a length or a count alone is tried again at the next three runs. Facts are as strict as before. Migration V11, side tables only. The engine suite is 339 tests; 35 rule breaks were each seen to fail. A restart of the session's worker cut the first rule-break run off and left one broken line in the working copy, which was restored from the side branch's snapshot by hash. |
| 2026-12-17 | **The re-write in production, the lead-up guard, and its review (DEV-20).** The re-write went to `claude/world-state` at 01:33 UTC (`37477e0`), just after a production run had started. Staging ran it first: migration V11 on its real state, one story due, its re-write refused by the checks (the script used "will") and the story left as it was. Production's first run on it (02:45 to 03:14 UTC) found five stories due and tried two. **"India and EU scheduled to sign free trade agreement Wednesday" now reads "India and EU sign landmark free trade agreement covering 99.5% of trade"**: Unconfirmed, on three Tier 3 outlets, dated from the first report of the signing, its role changed from INCITING_INCIDENT to ESCALATION by a tag event, and version 8 kept. The other, the Maryland emergency story, was refused for a number that is not in its sources and stays as it was. The guard records the reports of a lead-up article by article (migration V12), so a merge in either direction cannot make them corroborate the act. One reviewer read it and the pushed re-write (one workflow, about 0.45M tokens): no revert, eight findings. One was a real hole in the guard, closed before any push: a re-write could rest on recorded lead-ups after a merge. Four were in the re-write as pushed and are fixed: retries without bound for a story that keeps growing, a re-write no model answers stopping every new story, the form mark following the wrong draft, and the replaced players and groups not kept. Three are limits, named in DEV-20. Gate v4 on the 96 fresh clusters: precision 0.88 and recall 0.50, against 0.81 and 0.46 for v3 on the same model; both pass 16, and two verdicts differ. The engine suite is 359, and 35 more rule breaks were seen to fail. |
| 2026-12-17 | **The guard in staging and production, and gate v4 on the 200.** The guard's push (`8f994be`) went out at 04:14 UTC, not at the slot planned for it: the session's stop hook asks for unpushed commits to be pushed. Staging's test-and-build step passed before production took it at 04:42, and both full runs were clean. Migration V12 applied to both state files. Production recorded 79 articles of 20 "not yet" clusters in that run, each with its record, with no foreign-key or integrity fault, and tried its due re-writes in the new order: the two never tried went first. Both were refused ("will" in the Vietnam story's summary; a crawl of 104 characters and "certain" in the United Kingdom story's). **Gate v4 on the owner's 200** (Nemotron 3.5 Super VL): 20 pass, precision 0.80 and recall 0.73, against 15, 0.80 and 0.55 for gate v3. Five verdicts differ: rows 049, 071, 095 and 196, which v4's added passages were written for and which are right now, and row 120, a new wrong pass. v4 was written with the 200 in view, so the 96 fresh clusters are the fair test: precision 0.88 and recall 0.50 against 0.81 and 0.46. **The writer.** Since 16 Dec 14:30 UTC, 5 of 27 drafts passed every check under `prompt.story.v2` (5 of 12 under the first prompt). The 22 refusals name a number or a name that is not in the sources (10), a length or a count (10), "will" (10) and an id or a group that is not offered (4). **A duplicate.** At 04:59 production wrote "India and EU sign free trade agreement covering 99.5% of exports" from a two-article fragment, beside the re-written "India and EU sign landmark free trade agreement covering 99.5% of trade": the attach judge did not join them. The session's worker restarted at about 05:00 UTC and came back in plan mode; nothing was in flight. The owner answered four questions (U-14) and approved the plan. |
| 2026-12-17 | **Production merges (U-13's step 3).** `production.json` sets `cluster_merge` with six batches of ten pairs a run, under the first merge prompt; the guard that had to come first is in (DEV-20). On a copy of production's state the merge job's search takes 19 seconds over 4,114 open clusters and finds 2,438 pairs at 0.60 or more (194 at 0.82 or more, 567 from 0.75, 1,129 from 0.65, 548 below). A run asks about 60, pairs with a cluster the gate has not read first and then the closest, so the first days go to headline twins ("Inflation drops to 2.4%…" and "Inflation falls to 2.4%…"). The 37 pairs among the India–EU fragments stand between rank 194 and 1,576: most will not be asked before their stories leave the ticker. By staging's numbers, new news brings about as many pairs a run as a run asks about, so the queue is not expected to empty; what is asked is always the closest of what waits. 275 passed clusters without a story have a pair waiting. Which pairs go first, and how many a run, are for the owner to settle once a day of production merges has been read. Tests: `RunTest.aProductionRunMergesClustersAndRunsNoGoldenSet` and `ClusterMergeTest.whereTheSwitchIsOffTheJobTouchesNothing`; three rule breaks seen to fail; 359 tests. |
| 2026-12-17 | **The story job's five a run are the clusters given to the writer (U-14).** The job took five passed clusters a run whatever became of them, and 26 of the first 34 never reached the writer: they were attached to a story or held as a single source. Now it goes through the waiting clusters, newest first, until it has given five to the writer or its twelve minutes are up, and it asks nothing about a sixth. Re-writes still go first. On a copy of production's state behind a fake network, one run settles 34 of the 43 waiting clusters: 28 are single Tier 3 sources and are held (§9.4), one is attached, five go to the writer; nine are left for the next run. The attach judge is asked about 13 clusters in that run and about four in the one after. A real run is slower: the writer takes two to four minutes a cluster, so the twelve minutes usually end a run before the fifth. That 28 of 43 are single small outlets is what fragments look like at the story stage; merging is aimed at it. Tests: `StoryQueueTest` (three), with five rule breaks seen to fail; the engine suite is 362. |
| 2026-12-17 | **Staging gates by gate v4 (U-14, first half).** `staging.json` names `"u12"`, and `golden.also_definitions` now names `"u11"`, so gate v3 stays scored beside it; both sets are answered under both, so that costs no request. Production still gates by v3 until staging's run on v4 is read and merging has run once in production. On a copy of staging's state: 2,046 clusters are due, 1,955 of them never read, because staging takes in three hours of news a run and the gate reads 120. So on staging the 91 clusters v3 had passed are not reached for a second reading; no story is written from them (none waits), and stories come from what v4 passes in the news of each run. In production the gate keeps pace with the news, and the dry run before its own move will show the second readings. The tests no longer assume which gate staging deploys: the tests of the gate's mechanics and of the golden runner are pinned to the definition they were written for, the story, guard and merge fixtures give their verdicts in the deployed gate's name, and one test reads what each real profile deploys. Two rule breaks seen to fail; 362 tests. |
| 2026-12-17 | **Story prompt v3 on staging (DEV-21).** `prompt.story.v3` is v2 plus one passage that tells the writer what the checks refuse: the forbidden words and what to write instead, that every number and name has to stand in SOURCES, the lengths, the lists, the quote. Staging writes with it (`pipeline.story_prompt`); production stays on v2 until the owner says so. The measure is the share of drafts that pass every check: 5 of 27 under v2 in production. All three story prompts are now pinned by their digests. Seven rule breaks seen to fail; 366 tests. |
| 2026-12-17 | **The second merge prompt's golden pairs, labelled blind (U-14).** One workflow, two labelers, 0.34M tokens (0.45M were approved). Each labelled the 329 pairs of both merge sets in one file, in a different order, with the sides swapped for half of one labeler's pairs, from the headlines, their times and the owner's three statements (the split events of U-11, "One cluster" of U-12, "Same event" of U-13). They saw no label, no answer of the judge and not the prompt. For each pair: one event or not, and which side, if either, only reports the thing as still to come. **They agreed on "one event" for 328 of 329 and on the lead-up side for all 329**, and each answered the ten pairs that stand in both sets the same way twice. On the 176 live pairs both gave every label the set already has. On the first set's 153 they gave 146 of its labels again. Three pairs have a lead-up side: L225 (the owner's own example: Mexico and the US push for a deal, then Mexico leaves without one), p090 and p141. **Seven rows were not taken as labelled.** p158: the two labelers disagree. p150: both differ from the label two other labelers gave the first set. p131: the same, and their reasons repeat a sentence of the brief, "a later development that is not the outcome the other cluster was waiting for", which is close to the prompt's own wording. That sentence should not have been in the brief; this is the one row it visibly moved. p141: its lead-up side is one headline about two stories, read as a round-up by one labeler and as a lead-up by the other. Those four are left out of the second prompt's set. p042, p054 and p144 join one deal's reports to a piece about two deals or to a daily digest; both labelers called them one event with low confidence and marked them as round-ups, and they keep the label "different" by the judge's round-up rule, as in the first set. The sets as labelled are `merge-v2.json` (149 pairs, 109 one event, one lead-up side) and `merge-live-v2.json` (176 pairs, 165 one event, one lead-up side). They are saved on `claude/world-state-wip` and go to the branch with the prompt, in a commit of their own before it. With two lead-up pairs they can show whether the judge names a side where there is none, far more than whether it names the right one. Whether a piece about two deals is the same event as one of the deals is a question for the owner; the round-up rule answers "no" today. |
| 2026-12-17 | **Production's first run with merging, and with the story job's new count** (06:08 to 06:43 UTC). The merge job searched 4,193 clusters in under five minutes and asked six batches: **26 merges**, 31 pairs kept apart, 2,432 waiting. Read by their headlines, all 26 are one event: nine join fragments of the India–EU deal, two the Korean court's impeachment deliberations, two the producer-price release, and the rest are one pair each (a trade deal framework, a data breach, a new species, an approval). None joins a lead-up to its outcome. The earlier forecast that the India–EU fragments would mostly not be asked in time was wrong: pairs with a cluster the gate has not read go first, and those fragments were among them. What it kept apart errs on the safe side: two companies each pausing work with the same hacked supplier, a general account of states' responses against two governors' announcement. The story job re-wrote a second story on its third try: "Maryland declares emergency over cyberattacks on unemployment systems" became "AI cyberattacks disrupt state services across more than two dozen states" (Unconfirmed; three tag events; the replaced version is kept with its players and groups). The second India–EU story's re-write was refused again, for a storyline id given as a story id. **The new count did not do what its dry run showed.** The dry run settled 34 of 43 waiting clusters because a fake network answers at once. In production the two re-writes and one cluster used the twelve minutes, and 51 clusters still wait: the job reaches the cheap ones only after the slow ones ahead of them. Six writer requests, one usable. The day's requests by 06:43: 116 of 700. |
| 2026-12-17 | **Staging's first run on gate v4 and story prompt v3, and production gates by v4 (U-14).** On live news gate v4 read 120 clusters and passed 6 (5%), with 21 marked "not yet": the India–EU deal as signed (a merged cluster of 25 articles) and two of its fragments, Peru's nationwide dengue emergency, the G20 summit's commitments, and Oregon's unemployment rate, which is the closest of the six to a routine figure. No story was written from a pass of v3. Under story prompt v3 the writer gave six drafts for three clusters and one passed (the retry of the first); a story was written from it. "will" is in three of the five refusals although the passage forbids it by name; the others are a number not in the sources, numbers written in words, "crisis" without a declaration, and a name. Six drafts are too few to judge by, and the count goes on with each staging run. `production.json` now names `"u12"`. On a copy of production's state after its 06:43 run, 368 clusters are due under v4, 349 of them earlier passes; all 77 that gate v3 passed and nobody wrote up stand within the first 110 the gate reads, so they are read again in the first run or two, and no story waits on a v3 pass meanwhile. One rule break seen to fail; 366 tests. |
| 2026-12-17 | **The story job settles what needs no model, whatever its slow work reaches (U-14, fixed forward).** The count of the morning did not clear the queue alone: the job met the cheap clusters only in their turn, behind re-writes and writer requests that take minutes each. Two passes that ask nothing now stand on either side of the slow work. **Before it**, every waiting cluster that is the same event as a story at the clusterer's own similarity (0.82) joins that story. The re-writes are counted after these joins, so reports of the act that join a story have it re-written in the same run. **After it**, whatever the time limit says, each cluster that still waits is looked at once more: it joins a story at similarity, or, with no story near it and a single Tier 3 source, it is held (§9.4). The holds come after the slow work so that a lone report can still join a story written in that run; a held cluster is taken up again only when it grows. A cluster the fast model has to be asked about (0.50 to 0.82 to a story) is neither joined nor held and waits for its turn. The decisions are the loop's own: `StoryAttach.free` is the part of `decide` that sends no request, and the hold reads only the reports of the act, as the loop does. The run's notice gains `still_waiting`. **Dry run** on a copy of production's state after its 06:43 run, under the gate it had then, with a writer that takes five minutes an answer and a judge that takes eleven seconds (the dry run of the morning answered at once, which is why it showed too much): the old job leaves 47 of 50 waiting after one run and 34 after two; the new one leaves 22 and 13, with 26 single sources held and one cluster joined in the first run. The two passes take about two seconds. Two clusters end differently. Five reports that Vietnam agreed to drop its tariffs stood at 0.85 to the Vietnam story and now join it before its re-write; in the old order the re-write went first, the story's sources became the nine reports of the act, the cluster stood at 0.77 and the judge had to be asked, where a "no" makes a second story. And a drought cluster of two Tier 3 outlets is reached a run sooner. No story lost a source, and the file passes its integrity checks. Ten rule breaks seen to fail; 370 tests. |
| 2026-12-17 | **Staging's second run on gate v4 and story prompt v3** (06:49 to 07:24 UTC). Gate v4 read 100 clusters, passed 8 and marked 12 "not yet". The passes: the India–EU deal as signed (two fragments), the EU's 22nd sanctions package against Russia, the FDA's approval of a first treatment for severe Sjögren's disease, Australia's net migration at its lowest since the pandemic (measured), Louisiana's regulator approving seven gas plants for a data centre in a 4 to 1 vote, and two that read weak from their headlines: an allocation of money reported through a politician's attack on it, and a piece on a shift in China's retaliation strategy. The merge job made 49 merges, each read here by one headline from either side: all one event. One of them joined "Louisiana Public Service Commission to vote today" to "Louisiana PSC approves": a lead-up and its outcome, which the first merge prompt's own rule keeps apart. The judge did what the owner later chose, but under the first prompt nothing records which articles are the lead-up's, so they count as sources of the act. That is the case the second prompt is for. **Story prompt v3: three drafts, one passed** (an FDA approval, written). The other cluster was refused twice, and the retry's one fault was "will" in the broadcast script, after the first refusal had named that word. With the first run: **2 of 9 drafts passed** (v2 in production: 5 of 27), first drafts 1 of 5, retries 1 of 4, and "will" is in 5 of the 7 refusals. Naming the words in the prompt has not moved the writer. |
| 2026-12-17 | **A refused word comes back with its sentence and with what to write instead** (U-14, under DEV-21). The house-voice check (§17.1, §17.3) is as it was: the same words are refused in the same places. What changed is the text of the refusal, which the writer reads on its one retry (§14.13). It said only `broadcast_script uses "will", which the house voice does not allow`. It now gives the sentence back and what to write: for a forecast word, "Write what was announced, scheduled or planned, and by whom, or the present tense with its date."; for "certain", to write "some" of a kind of thing; for a judgment word, "State the fact and leave the judgment out." No prompt version changes: a refusal's text is not part of a prompt. Both profiles get it, because the check is shared; the count of drafts that pass goes on for each story prompt, first drafts and retries apart, since only retries can gain from this. A refusal's record is now kept to 900 characters (a model's raw text stays at 300): a hold's reason and a request's note had room for one such fault, and would have hidden the others from whoever reads the queue. Four rule breaks seen to fail; 372 tests. |
| 2026-12-17 | **The second merge prompt on staging (U-12 to U-14, DEV-22).** `prompt.merge.v2` is in the engine and `staging.json` names it; production's profile names nothing and stays on the first prompt. A report that one particular thing is coming and the report of how it came out are one event, an outcome that went the other way included, and the judge names the cluster that is the lead-up. That side's articles are recorded one by one (`lead_up_report`, source `JUDGE`), so a story of the merged cluster is built from the others. A side is taken only from the cluster seen first, and never where the gate's latest verdict on it is a pass by a gate that requires the act; a pair refused there is kept apart, as the first prompt kept every such pair. Each pair the first prompt called different is asked once more, and on staging one request of each run goes to the pairs that have waited longest. Against the draft, the shipped text has the owner's ruling on outcomes that went the other way ("talks toward a deal and the report that they ended without it") and a passage on the side: a cluster is the lead-up when every headline shown for it reports the thing as still to come and at least one headline of the other reports how it came out. Its golden pairs went in first, in a commit of their own. **Checked:** 23 rule breaks seen to fail; 383 tests. On a copy of staging's state behind a judge that calls every pair different, 181 of the first prompt's 184 "different" pairs are asked again and the file passes its checks. On a copy of production's state under production's own profile, the engine before this change and the engine after it were given the same answers for two runs (57 merges, 57 "different") and left the same file, compared by one digest over nine tables: the first prompt's path is unchanged. **To read next:** staging's scores on `merge-v2` and `merge-live-v2` against the judge's targets (0.95 and 0.70; the first prompt had 0.99 and 0.91 on its own set), and every merge that names a side, by its headlines. Production moves on the owner's word. |
| 2026-12-17 | **Staging's third run: the story job's two passes on live news, and story prompt v3 after three runs** (07:25 to 07:59 UTC, on the engine with the story job's fix and before the new refusal text and the second merge prompt). **The story job settled its whole queue in one run:** 11 clusters waited, 8 were held as single sources, 2 were written, 1 was refused twice, and `still_waiting` reads 0. Staging's queue is short, so the test of the fix is production's. **Story prompt v3:** five drafts for three clusters. One first draft passed ("Ghana Parliament passes anti-LGBTQ bill with prison penalties", Unconfirmed, four sources). One was refused for the script's length and for "will" in two fields, and its retry passed ("Trump signs order giving federal workers Christmas Eve off", Unconfirmed, two sources). One was refused for a summary of 315 words, and its retry for a crawl without its label, "guaranteed" and "crisis"; that cluster is held. **After three runs: 4 of 14 drafts passed** (29%; v2 in production: 5 of 27, 19%). First drafts 2 of 8, retries 2 of 6; 4 of the 8 clusters given to the writer became stories. Still too few to call, and none of these retries had the refusal that gives the sentence back. **Gate v4** read 120 clusters, passed 11 and marked 20 "not yet". The passes include acts with real reach (Ghana's bill, wages falling behind inflation for the first time in three years on 105 articles, Ottawa closing a refugee route, Ohio's order on data-centre costs) and at least one that is an act of little consequence: an order giving federal workers Christmas Eve off. That kind of pass is what the owner's rule on national acts is for ("only when they change something"), and it is a reading for the pass band, which is the owner's to settle. The merge job, still under the first prompt in this run, made 40 merges and kept 51 pairs apart. |
| 2026-12-17 | **Production's first run on gate v4, on the story job's two passes and on the new refusal text** (07:39 to 08:09 UTC; engine at `7304fb0`; health OK; 25 model requests, 141 of the day's 700 so far). **Gate v4** read 110 clusters. Of the 73 it read for the first time, none passed and 13 were marked "not yet". Of 37 passes of gate v3 that it read again, it kept 25, marked 2 "not yet" and rejected 10. The twelve it dropped are commentary and explainers on a deal already signed, an opinion piece, a company's own announcement, a resignation and state orders of narrow reach: v4 was the stricter gate here. The golden sets had said v4 passes about a third more than v3. This run does not show that, and one run is too few to say either way; `tools/worldstate/gate_verdicts.py` keeps the count. 313 earlier passes are still to be read again. **What became of the 25 passes:** 7 joined a story (five India–EU fragments, a US–India report, and five reports that Vietnam agreed to drop its tariffs), 15 are held as a single Tier 3 source (6 from this run, 9 from before), and 3 were held earlier on a refused draft. **The story job** found 13 clusters waiting and left none: 7 joined, 6 held, in eight minutes with two re-writes tried, and `still_waiting` reads 0. The fix does what its dry run showed. **No new story was written**, because nothing that waited had sources enough for the writer. **Both re-writes were refused twice** (the Vietnam story and the UK's attribution of a cyberattack). Each retry still had "will" in a sentence the first refusal had given back with what to write instead. Both sentences report what someone said is to come ("…will purchase more than 20 Boeing 777 planes…, the White House said"; "…warned that Putin will likely intensify…"). §17.3 forbids the word about future events in every text the engine produces, and house rule 7 wants announced steps reported as announcements, so the check is the specification's; the writer does not keep to it. **The merge job** made 29 merges, each read here by one headline from either side: all one event. 30 pairs were kept apart and 2,471 wait. **Where acts wait now.** In production 111 passed clusters are held as a single source. For 79 of them the merge job has already found a nearby cluster and holds the question for the judge, at places 18 to 2,458 of 2,471, and a run asks 60: one Tier 3 report that the US and Colombia tied up a trade deal stands at 0.78 to a nine-article cluster on the same deal; the EU–Indonesia pact at 0.66 to "clears final hurdle in European Parliament"; Ghana's bill at 0.74 to another report of the vote. A "same" on such a pair gives a held act its second source. Asking those pairs first would turn held acts into stories without changing any rule of corroboration. Which pairs the judge is asked first is the owner's to settle, and this is put to the owner. |
| 2026-12-17 | **Staging's first run under the second merge prompt** (08:00 to 08:57 UTC, engine at `0de2f95`). The job ran as built: 231 pairs the first prompt had called different were queued again; 49 pairs were answered in five batches (34 different, 14 merged, 1 kept apart by a guard); and one merge recorded a lead-up article. **The 14 merges, read by headlines and outlets:** 12 are one event. Nine of the 14 were pairs the first prompt had kept apart, most of them a reaction or a next step that the owner's definition counts in: Zelenskyy's refusal with Trump's call, Connecticut's recovery site with its benefits pause, Virginia's response centre with its cyberattack. **One is wrong:** three reports of Ghana's producer-price inflation (4.9%) joined the United States' producer-price cluster of 56 articles. The judge wrote that "sources disagree on whether annual inflation eased to 5.7% or 4.9%" and still called them one event. One more is doubtful (two pieces on what follows the India–US deal). **The side:** one merge named one, "Landmark EU deforestation rules to take effect from year-end" as the lead-up to "The EU's Deforestation Regulation Is Already Driving Change Across the Globe". The guards allowed it (seen first; no pass by gate v3 or v4). But the second headline is not the outcome of the first, because the rules have not taken effect. One article is recorded and nothing rests on it yet. **The guard** kept one pair apart: the judge called two Central Florida storm clusters one event and named as the lead-up a forecast that was seen three days after the other cluster began. **The cost:** the fast model thinks longer under this prompt. Three of the job's eight requests and five of the golden job's thirteen used their whole budget and returned nothing. Each was asked again with twice the room, and one golden batch failed both times. The job took 13 minutes for 49 pairs, where the first prompt answers about 90 in ten. So staging now asks **six pairs a request** (`pipeline.merge_pairs_per_request`); production's first prompt stays at ten. **Golden, so far:** 80 of `merge-v2`'s 149 pairs are answered, with no wrong "same" and six wrong "different" (1.00 and 0.92, on a part that holds only two "different" pairs, so precision is not tested yet). On these 80 the first prompt had said "same" 73 times and the second says it 72 times; they differ on three pairs. The one labelled side among them (p090) is named right, and no other side is named. `merge-live-v2` is not begun. **Story prompt v3, fourth run:** one cluster, two drafts, both refused for numbers that are not in the sources; neither had "will". Sixteen drafts so far, four passed. |
| 2026-12-17 | **Correction: merges read here as one event that were not.** Today's rows say of production's first merging run that all 26 merges read as one event, and of staging's run of 06:49 that all 49 did. Each held a merge of Ghana's producer-price release with the United States'. In production (06:10 UTC) two Ghanaian reports, "Producer price inflation eases to 4.9% in November 2026", joined "US Producer Inflation Cools, but Sticky Services Keep Fed Cautious" at 0.66. On staging "Producer inflation eases to 4.9% as industrial prices remain sticky" joined the US cluster at 0.83. Both were the first prompt's answers, and the second prompt repeated the error on staging at 08:06. I had read each merge by one headline from either side, and a statistic's headline does not name its country. **From now on a merge is read by its outlets as well as its headlines**, and a figure that differs between the two sides is a reason to look. Read that way, production stands at 1 wrong merge of 55 today (the judge's golden precision is 0.99); its other statistic merges are one event each (two on Australia's jobs figures, two on Australia's inflation expectations). The wrong cluster has no pass and no story, so nothing published rests on it. No tool takes a merge apart from its log yet, so the cluster stays as it is, and that tool is owed (§7.5). What would stop the error at its source is a third version of the prompt that says two countries' figures are two events and shows the judge each headline's outlet. It is not built, and it is the owner's to choose. |
| 2026-12-17 | **Staging used up its day's requests; the two ceilings are 600 and 400 now. And its second run under the second merge prompt.** At 09:15 UTC staging reached its ceiling of 300 model requests, on a day of several pushes that each also ran the golden sets. Its merge job had finished; the gate and the story job stopped there, and the run's health read DEGRADED, as it is built to. It was the second day running. Production's most in a day is 341 of its 700 (15 Dec), and about 450 is expected now that it merges. So production's ceiling is 600 and staging's 400: still 1,000 together, which is the account's free allowance, and a test now holds that sum. **The merge job at six pairs a request** answered 42 pairs in ten minutes (14 merged, 25 different, 2 kept apart by a guard, 1 dropped). Two of its nine requests still ran out of room, against three of eight at ten pairs. Smaller batches waste less, but they are not faster: the model's thinking goes by the pair, at about twice the first prompt's. **The 14 merges, read by headlines and outlets:** 12 are one event (an anthrax outbreak, a town rescinding a ban it had moved to undo, reactions to and explainers of the India–US deal, a discovery, a denial). Two are doubtful: a New York Fed chief's remarks joined to the Fed's own signal of the day before, and the day's market fall joined to its morning rally. None is plainly wrong. **The side, named once and right:** "LA regulators to weigh Entergy plans for Meta data center" (15 Dec) as the lead-up to "Louisiana approves Entergy's $15B plans for Meta data center" (16 Dec). The two "to weigh" articles are recorded, so a story of that cluster rests on the reports of the approval. This is the case the prompt was written for. Twice the judge saw that neither cluster was wholly a lead-up and named none. **The guard kept two pairs apart.** In both the side named was seen after the other cluster and was not a lead-up in fact: a headline that says "coming" for what another says has "hit", and a deal's legal review named as the lead-up to the report that the deal was done. So far the guard has refused three sides in 91 answered pairs, each rightly as a side; each time it also left one event in two clusters. Whether such a pair should merge with nothing recorded is a later question for the owner. **Over both runs:** 28 merges, of which 25 read as one event, 1 is wrong and 2 are doubtful; 2 sides recorded, 1 right and 1 doubtful. |
| 2026-12-17 | **The pairs of a held act are asked first (U-15), on staging.** A held act is a cluster with no story, an open hold as a single Tier 3 source, and a latest verdict that is a pass by a gate that requires the act (`ClusterMerge.heldActs`). Where `pipeline.merge_held_first` is on, the merge job asks about every waiting pair that holds such a cluster before any other pair, the closest first; then the order is as it was. `staging.json` has the switch. Production's profile gets it in a later push, once staging's run is read. The run's notice gains `held_first`. **Dry run** on a copy of production's state after its 09:05 run, with the switch on: 29 held acts, 13 waiting pairs of theirs, all 13 asked in the first run among its 60. Read by headlines and outlets, about eight are the same event as their partner: the US–Colombia deal (one report, next to a 13-article cluster on its framework), Australia's trade deal with the EU (two held clusters of different outlets, which together are two sources), the EU–Indonesia pact, Ghana's bill, Virginia's amendments, India's farm exclusions, a Trump order on visas, Colorado's data-centre rules. The others are for the judge to refuse (a second UN comment on another country, a contrary piece on the same pilot). **Unchanged where the switch is off:** given the same answers on that copy for two runs, the engine before the change and the engine after it left the same file (one digest over nine tables). Six rule breaks seen to fail; 386 tests. |
| 2026-12-17 | **Production's second run on gate v4** (09:05 to 09:45 UTC; health OK; 172 of the day's requests used). **The gate** read 100 clusters. Of 70 it read for the first time, 2 passed (a population figure at a 15-year low, and one more report of the India–EU deal) and 10 were marked "not yet". Of 30 earlier passes it kept 22. Over its two runs v4 has passed 2 of 143 new clusters (1.4%) and kept 47 of 67 of gate v3's passes: on live news it is the stricter gate, not the looser one the golden sets suggested, and it stands well under the 5% the owner's band begins at. The day's report at 21:30 UTC has the full count. **The story job** gave four clusters to the writer and all eight drafts were refused, so no story was written; it added sources to two stories. The refusals: "will" in a sentence that reports what a minister said the deal is to do, and "historic" in a sentence that reports what he called it; numbers that are not in the sources (a country's population and figures of megawatts); a summary of 224 words where 220 is the limit; "crisis" without a declaration; a group that is not in the list. Since production's models were fixed on 16 Dec, `prompt.story.v2` has passed 5 of 39 drafts there, and none of today's 12. **The writer is now what stands between a pass and a story**, more than the queue or the gate. Three things could move it, each the owner's to choose: production's move to `prompt.story.v3` (4 of 16 on staging); a second chance at the next three runs for a draft whose only fault is a forbidden word (two of this run's four clusters end on such a fault); and whether "will" and a judgment word are allowed in a sentence that attributes them to a speaker, which house rule 7 asks for and the §17.3 list, as the check applies it, refuses. **The merge job** made 33 merges, read by headlines and outlets: 31 are one event (20 of them the same wire copy in two outlets). Two are doubtful: New Zealand's drought supplies for Tonga joined to its supplies for Fiji, and a piece on the Bank of England's coming decision joined to the UK's inflation figure. Production today: 88 merges, 1 wrong, 2 doubtful. |
| 2026-12-17 | **"will" is allowed where the sentence says who said it (U-16, DEV-23).** The owner's answer: "Allow it when attributed". "will", "won't" and "going to" are now a fault only in a sentence that names no speaker; every other forecast word and every judgment word is refused outside quotes as before. Both profiles have it, and no prompt version changes. **A correction with it:** the question had told the owner that two of the day's refused drafts would have been stories. Checked against the full refusals, one would have: the re-write on the UK's attribution of a cyberattack. Three more drafts held an attributed "will" beside another fault (a number, a script's length, a quote not in its source). So this removes one of the writer's faults, not the writer's problem: of the twelve drafts, the others fell to numbers that are not in the sources (four), lengths (six), a quote, a group not in the list, "historic" and "crisis". Five rule breaks seen to fail; 387 tests. |
| 2026-12-17 | **Correction: the writer's count in production.** Rows above give `prompt.story.v2`'s record in production as "5 of 27" and then "5 of 39" drafts. Those were added up from notes. Counted from production's state file after its 09:05 run, it is **6 of 45** drafts since 16 Dec 14:30 UTC: 1 of 8 on 16 Dec and 5 of 37 on 17 Dec, with none of the twelve since 07:36. `prompt.story.v3` on staging is 4 of 16, counted the same way. From now on these counts are read from `model_call`, by prompt, each time they are given. |
| 2026-12-17 | **Production writes with story prompt v3 (U-17).** The owner's answer: "Move to story v3". `production.json` names `"story_prompt": "v3"`; taking the key out puts the writer back on v2. The prompt is v2 plus one passage on what the checks refuse (DEV-21), and its text is pinned by its digest. Stories written under v2 stand, and a re-write uses the prompt deployed when it is made. **Dry run** on a copy of production's state after its 09:05 run, behind a fake network: the story job re-wrote two stories and wrote one, all three recorded under `prompt.story.v3`, and the file passes its checks. **The measure from here** is counted from `model_call` by prompt: v2 stands at 6 of 45 drafts in production; v3 starts at 0 of 0 there (4 of 16 on staging). One rule break seen to fail; 387 tests. |
| 2026-12-17 | **A fault in the writer's number check, found and fixed: a number with letters written against it was not read.** The check (§9.8) reads the numbers in a draft and in its sources, and refuses a draft that holds a number its sources do not. Its pattern did not read a number that a letter follows directly, so "838MW", "$920m", "£2bn" and "240m people" did not exist for it, in the sources or in a draft. A draft that wrote "838 megawatts" from sources that wrote "838MW" was refused for a number that was there. **Where it showed:** the reports of Nigeria's grid collapse. The same numbers were refused in five drafts, under both story prompts, in both environments (production at 09:37 and 09:39 UTC; staging at 08:31, 09:59 and 10:02): "240 million, 838, 4,000, 39, 13,625, 4,223". I fetched six of the cluster's source pages and looked. All six numbers stand in them, as "838MW", "4,000MW", "39MW", "13,625MW", "4,223MW" and "240m people". The pages were read and deleted, and no text of theirs is kept. So the drafts were right about every one of them. **The fix** (`Voice.NUMBER`): a number is read whatever follows it. Letters that are a scale ("k", "m", "mn", "bn", "tn", "trn" and the like) scale it as the words do; any other letters are a unit and change nothing ("5km" is five). A word that only begins like a scale or a percentage ("12 millionaires", "5 percentage points") is not one. A name with a digit in it ("G20", "A320", "H5N1") is still not a number. **The rule itself does not change** (§9.8; "Facts are as strict as ever"): every number in a draft must stand in its sources. It is stricter in one place: a draft's own "950MW" used to go unread and so unchecked, and is checked now. The dates the check exempts are exempt in their attached forms as well ("1st", "10am", "1990s"). **How much it cost is not known.** Of production's 39 refused drafts under `prompt.story.v2`, 12 carried a number fault and 3 were refused for numbers alone; of staging's 16 under v3, 7 and 4. Only the grid story's are proven to be this fault; "920 million" and "180 billion" among the others have its shape. 315 of production's 14,190 stored headlines write a number with letters against it. The pass rates recorded so far for both story prompts (6 of 45; 5 of 21) were measured with the fault in place. **Still not read, and written down as limits:** a currency code written against the front of a number ("Sh3bn", "N70,000"; 10 of the 14,190 headlines), and a number written out in several words ("eight hundred thirty-eight"), which is read word by word. Two of staging's refusals may be of that second kind ("seven, eight, thirteen, hundred"); the refusal text will show it if it recurs. **Checks:** 392 tests (5 new, one of them through the story job's own reader), 9 rule breaks each seen to fail, the suite once more on an export of the commit, and the story job run twice on a copy of production's state under the engine before and after: the same stories written and re-written, the file intact. Both profiles have the fix, since it is the check and no prompt version changes. The fault was in the check as I wrote it for P2.4. |
| 2026-12-17 | **The second merge prompt after three live runs on staging, with its first golden set complete.** **Golden:** `merge-v2`, all 149 pairs answered: 102 right "same", 1 wrong "same" (p144, a round-up joined to one of the stories in it), 7 missed and 39 right "different". **Precision 0.99, recall 0.94** (targets 0.95 and 0.70; `prompt.merge.v1` scored 0.99 and 0.91 on its 153 pairs). The one labelled side (p090) is named right. `merge-live-v2`: 48 of 176 answered so far, no wrong "same" and 6 missed (precision 1.00, recall 0.87). In it the judge named a side for two pairs whose labels have none (L018, L026). Both are reports of the gains expected from the India–US deal ("eye new opportunities", "may lift exports"), read as a lead-up to other reports of the same day. **Live, three runs: 41 merges.** Read by headlines and outlets: 37 one event; 2 wrong (Ghana's producer prices with the United States', again, and a cyberattack on Virginia's systems joined to a 46-article Australian cluster headed "State's justice system targeted"); 2 doubtful. **Sides:** recorded four times, 13 articles in all. Two are textbook cases (a regulator "to weigh" plans before it approved them; a call to reject a referendum before its result). Two are not (rules "to take effect" against rules "already driving change"; "welcome the deal, seek early signing", with nine articles recorded). The guard refused three more sides, each rightly as a side, and each refusal left one event in two clusters. **What I take from it:** as a judge of "same event" the second prompt holds its targets. Its side is right about half the time (3 of 7, counting the golden pairs): it reads what is expected of a thing that has already happened as a lead-up to it. A wrong side that passes the guard takes real reports of the act out of a story's count, so **the side is not ready for production** and production stays on `prompt.merge.v1`. The owner is asked once the live set is complete. The model thinks longer under the second prompt: at six pairs a request, 2 of 9 requests were cut off in one run and none of 11 in the next. Staging's writer under `prompt.story.v3` stands at 5 of 21 drafts (from `model_call`), measured before the number check was fixed. |
| 2026-12-17 | **Production's third run on gate v4** (10:15 to 10:53 UTC, started by the schedule; health OK; 201 of the day's requests used). It started before the day's later pushes, so it ran without U-16, without story prompt v3 and without the number check's fix: its drafts are `prompt.story.v2`'s last. **The gate** read 120 clusters. Of 89 it read for the first time, 5 passed (5.6%) and 9 were marked "not yet". Of 31 earlier passes it kept 14. Over three runs gate v4 has passed 7 of 232 new clusters (3.0%). 260 earlier passes still wait to be read again. **Merging:** 30 merges; read by headlines and outlets, 29 are one event and 1 is doubtful (two reports on an unemployment system after a cyberattack, one of them from Kansas and the other naming no state). 2,490 pairs wait. **A correction with it:** rows above give production's merges before this run as 88 read, of them 85 one event. The state file holds 87 (26, 29 and 32 in its three runs), so 84 were one event, with the same 1 wrong and 2 doubtful. In all: 117 merges, 113 one event, 1 wrong, 3 doubtful. **The story job** found 23 clusters waiting and 3 stories due for a re-write. It wrote one story ("Australian cyberattacks hit 60+ organizations, expose millions' data", Unconfirmed) and re-wrote one ("US and Vietnam sign trade deal at G20; Vietnam to drop tariffs on US goods"). One re-write was refused twice and its story stays as it was; one new draft was refused twice and is held. It joined 1 cluster to a story and held 8 as single sources. **13 clusters were still waiting when its twelve minutes ended**, the first time since the job began settling what needs no model. The two re-writes took eight of the twelve minutes, at about two minutes a draft. The queue is longer than usual because gate v4 is reading v3's passes again and keeps about half of them; the newest are taken first, so news of the day is not behind them. **The writer:** 8 drafts, 2 passed. In the 6 refused: the crawl over 90 characters in 4; "will" in a sentence that says who said it in 1 (allowed since U-16); "certain" in 1; a number and a name not in the sources in 1; a summary too short in 1; "crisis" in 1. **`prompt.story.v2` ends in production at 8 of 53 drafts** since 16 Dec 14:30 UTC (from `model_call`). The next run, at about 11:50 UTC, is the first on story prompt v3, on U-16 and on the fixed number check. |
| 2026-12-17 | **The held acts' pairs first: staging's first run, then production's profile (U-15).** **Staging's run** (10:29 to 11:31 UTC, engine `5fde515`): the merge job found 54 waiting pairs that hold a held act and asked them before any other. In its eleven minutes it made 8 requests; the judge merged 10 pairs and called 23 different. **The 10 merges, by headlines and outlets:** 8 are one event (the India–EU deal; Australia's cyberattacks, three times; the Australia–EU deal, where a held act of 30 copies of one wire report gained a second outlet; Nigeria's grid collapse; and two round-ups of one wave of attacks on US states). The other 2 joined one state's report to a round-up of several states: Connecticut's unemployment system, which the round-up names, and an update from a Kansas outlet whose headline names no state, although the same judge in the same run kept "Kansas" apart from that round-up. Both turn on the question still open with the owner, whether a round-up is the same event as a story in it. Both merge prompts say it is not. **What the order does:** a held round-up brings every pair it has with the stories inside it to the front. The answers are the judge's; the order decides only which pairs are asked first. **One held report went the whole way in this run:** a single-source report of Nigeria's grid collapse was merged into the larger cluster, the gate read the merged cluster again and passed it, and the story was written ("Nigeria national grid collapse causes nationwide blackout"). It passed on its second draft: the first was refused for "240 million, 838", the fault fixed an hour later. **Production's profile has the switch** since `de93075` (11:34 UTC): the same judge (`prompt.merge.v1`), the same six requests a run, only the order. On a copy of production's newest state 37 clusters are held acts and 16 waiting pairs hold one; all 16 are asked in the first run, and about ten read as real second sources. Checks: 392 tests, 1 rule break seen to fail, the suite on an export of the commit. Taking the key out puts the order back. **Also from this run.** `merge-live-v2` stands at 114 of 176 pairs: no wrong "same", 10 missed (precision 1.00, recall 0.91). The judge named a side for seven of them, and the labels give none of the seven a side. Six are wrong (what is expected after a thing has happened, a forecast of more rain after a storm, a tariff called "proposed") and one is arguable. I re-read the three sides the guard had refused: none is a real lead-up. So of the 15 sides the second prompt has named (4 recorded live, 3 refused by the guard, 8 in the golden sets), 3 are right and 1 is arguable; the "3 of 7" in the row above left the refused ones out. Where a wrong side names the later cluster the guard keeps the pair apart, so the golden recall, which does not score the side, overstates what merges live. Staging's writer under `prompt.story.v3`: 6 of 25 drafts. The gate left one batch of ten for the next run (the model miscopied a cluster's id twice). **Staging has used 391 of its 400 requests for the day**, so its runs do no model work until 00:00 UTC, and the number check's fix is first seen live in production's run of about 11:48 UTC. |
| 2026-12-17 | **Staging's last run of the day, and what a round-up does to a cluster.** The run of 11:31 to 11:46 UTC (engine `f556205`, the first with the number check's fix; CI's own build and tests passed) spent the day's last requests on merging and then stopped at its ceiling of 400, as designed: the gate and the writer asked nothing, and the run reads DEGRADED. **The merge job** asked 38 held-act pairs first: 9 merges, 18 "different", 3 sides refused by the guard. **The 9 merges, by headlines and outlets:** 5 are one event (the India–EU deal, the EU–Indonesia deal, the G20 summit's results, the US–Colombia deal, India's military model). The other 4 joined a state's report to the round-up of attacks on several US states: Connecticut twice, Colorado, and Kansas, which the same judge had kept apart from that round-up an hour before. **What happened to that cluster:** over two runs it absorbed 8 clusters and now holds 71 articles from 68 outlets. Once one state's reports are inside it, the headlines shown for it name that state, and the next report from that state reads as the same event. A wrong merge into a round-up makes the next one more likely. Both merge prompts say that a round-up is not the same event as any one of its stories; the judge follows that where the round-up does not name the state and gives way where it does. **The second prompt live, all five runs: 60 merges.** 50 are one event, 2 are wrong, 2 are doubtful, and 6 are a state's report joined to that round-up. If a round-up is not the same event (the rule today), that is 50 right in 60; if the owner rules that it is, 56 in 60. **The three refused sides:** two are not lead-ups (a tariff rollout planned after a ratification; an update "ahead of" a relaunch). The third is a real one: "Albanese confirms Australia-EU trade deal will be signed by March" before "Australia signs trade deal with EU". The guard refused it because the other cluster, which had already absorbed earlier reports, was seen first. That leaves a lead-up report in a cluster of its own, which costs the story nothing. Of the 18 sides the second prompt has named, 4 are right in substance and 1 is arguable. Production is not affected today: it merges under the first prompt, and none of the 16 held-act pairs on its newest state is a round-up. Its next runs are read for this. |
| 2026-12-17 | **Production's first run on the day's fixes** (11:48 to 12:32 UTC; health OK; 225 of the day's 600 requests used). It ran story prompt v3, the attributed "will" (U-16), the fixed number check and the held acts' pairs first (U-15), which its own counts confirm. **Merging:** 18 held-act pairs were asked first; 23 merges. By headlines and outlets 21 are one event and 2 are wrong: "PUC Wants Data Centers To Pay For Power Lines", from an East Texas radio station, was joined to Colorado's utility commission, and the Nigerian government's inflation target for 2027 to a research firm's forecast for 2028. The first is the fault already written down: a headline that does not name its state. **11 of the 23 merges gave a held act more reports** (a Supreme Court ruling in India, the US–Colombia deal, Ghana's bill, the Australia–EU and EU–Indonesia deals, Virginia's amendments, South Korea's free AI service among them). In all production has merged 140 times: 134 one event, 3 wrong, 3 doubtful. 2,545 pairs wait. **The gate** read 88 clusters for the first time: 9 passed (10.2%) and 11 were marked "not yet". It had room for only 2 of the earlier passes and kept neither; 214 still wait. Over four runs gate v4 has passed 16 of 320 new clusters (5.0%). **The story job** found 23 clusters waiting and 2 stories due for a re-write. It re-wrote one ("Cyberattacks disrupt unemployment systems in over two dozen US states", on its second draft). The other re-write, of the India–US story, was refused twice and the story stays as it was. One new cluster reached the writer: the Supreme Court ruling, which had gained its second source through a merge in this same run. Both drafts were refused and it is held. **No new story was written, and 17 clusters were still waiting** when the job ended (13 the run before). The two re-writes took eleven of the job's twelve minutes: under story prompt v3 a draft took 2.7 minutes here (6 drafts in 16.4 minutes; 2.1 on staging over 25 drafts). Production has written four new stories since 00:00 UTC, and 113 passes are held as single sources. **The writer under `prompt.story.v3` in production: 1 of 6 drafts.** In the five refused: a length in 3; "will" in a sentence that names no speaker in 1 ("Nearly half of Indian goods exported to the US will remain duty-free under existing exemptions"); "certain" in 1; a crawl without its label in 1; an affected group that is not in the list in 1; and, twice, "two" and "India" for the ruling, which its sources (two Indian law outlets) neither count nor name. No number with letters against it was refused and none written out in several words, so this run does not test the number check's fix. |
| 2026-12-17 | **What the attach judge can settle does not wait behind the writer (U-14, fixed forward; `8112dd6`).** Of the 17 clusters the run above left waiting, 9 are further reports of the India–US and India–EU deals, which have stories. The attach judge settles such a cluster in about twelve seconds, but a cluster was put to it only when the story job's loop reached it, and the loop spends its time on drafts. The owner chose in U-14 that "attaching and single-source holds cost little, so the job clears them each run"; the job was not clearing them. **The change:** after the slow work every cluster still waiting that has a story to be compared with is put to the judge, the one closest to a story first, up to twelve questions a run (`pipeline.attach_asks_per_run`). One the judge calls the same event joins that story. One it calls new is held if it rests on a single Tier 3 source (§9.4) and otherwise waits for the writer, as in the loop. An answer that cannot be used settles nothing and ends the pass. The loop, the five a run, the re-writes and the twelve minutes are as they were. **What it costs:** up to twelve requests of the fast model a run, about three minutes at most, outside the twelve minutes. No record of a "new" answer is kept, so a cluster that is still waiting is asked about again at the next run. **How the judge has done so far:** I read all 112 clusters that have joined a story in production, at similarity or on the judge's word. 109 are reports of their story's event, 3 are the same affair seen from another side, and none is a different event. **On a copy of production's newest state,** with a writer that takes 164 seconds a draft and a judge that takes twelve: with a judge that joins each cluster to its closest story the run leaves 4 of the 17 waiting, where the engine before left 9; with one that calls every cluster new it leaves 6 and holds 7 single sources; with one that gives no usable answer nothing is settled by the pass. The file is intact after each, and the schema walks back down exactly. That dry run also shows why the judge's answer matters: the closest story to the Nigerian grid collapse is the story of Nigeria's inflation, and only the judge keeps them apart. Every join of the next run is read by its headlines. **Checks:** 396 tests (4 new), 8 rule breaks each seen to fail, the suite on an export of the commit. Both profiles have it; staging has no requests left today, so production's run of about 13:27 UTC is its first. **Still the narrow place:** the writer's time. Twelve minutes hold four to five drafts, and two re-writes with a retry each use them all. That is put to the owner. |
| 2026-12-17 | **Production's first run with the attach questions after the slow work** (13:27 to 14:19 UTC, engine `8112dd6`; health OK; 261 of the day's 600 requests used). **The new pass:** 12 questions; 7 clusters joined a story, and of those the judge called new 3 were held as single Tier 3 sources. **Every join read by its headlines:** 6 are reports of their story's event (the India–US signing, twice; the India–EU signing, twice; the two US deals; India's tariff cuts under the deal). The seventh is the same deal seen from another side: "India–US interim trade deal secures duty-free access for generics" joined "India says US purchases under trade deal are not binding commitments". None joined a different event. Of the 119 joins production has made, 115 are reports of their story's event, 4 are the same affair from another side and none is a different event. **A correction to the row above:** a question took the judge about 36 seconds here, not twelve. Two answers were cut off at the token limit and asked again with more room. The pass took seven minutes, so the story job took 26 and the run 52. **Merging:** 10 held-act pairs asked first; 23 merges, 22 of them one event and 1 doubtful (two company announcements whose headlines name no company). The Bank of England's decision to hold its rate joined the cluster that had expected a rise, seven times over, which is the owner's ruling on an outcome that went the other way. A held single-source report that the Federal Reserve had raised rates gained its second source. In all: 163 merges, 156 one event, 3 wrong, 4 doubtful. **The gate:** 7 of 83 new clusters passed (8.4%) and 14 were marked "not yet"; of 17 earlier passes it kept 7. Over five runs gate v4 has passed 23 of 403 new clusters (5.7%). **The writer wrote nothing, for the third run running.** The re-write of the India–US story was refused twice more (a third try; it now waits until its reports double): "will" in a sentence that states the deal's terms, then a summary of 244 words. One new cluster reached the writer, a large one: the Philippine Senate's conviction of the vice-president (77 articles, 33 independent). Both drafts were refused for "15", the votes to convict, and it is held. `prompt.story.v3` stands at 1 of 10 drafts in production. The four drafts took 18 minutes. **Why "15" was refused, traced.** The tally is in one of the three pages the draft was written from ("The final tally was 15 votes for conviction"), but the engine had taken 132 words of that page. The page (smh.com.au) has no `article` element, and where there is none the extractor takes the one block whose own paragraphs hold the most text; this page splits its body across several blocks. The other two pages do not give the tally. So the model wrote a number it had not been shown, the check refused it as it must, and the fault that matters is upstream: the writer was given a lead of 132 words instead of the article. Of 227 page texts production has taken, 55 are under 300 words. A better choice of the main text is the next piece of work. **What waits now is real news.** About 16 passed clusters wait for the writer and about 12 are events with no story: the Federal Reserve's rate rise, Ghana's bill, Virginia's amendments, the EU–Indonesia and Australia–EU deals, Nigeria's grid collapse, a NATO order, South Korea's free AI service. The gate, the merges, the holds and the joins now do their part; everything stands at the writer, which has passed 1 draft in 10 under the third prompt and takes two to five minutes a draft. |
| 2026-12-17 | **The page text a story is written from: a fault in choosing it, found and fixed.** A draft is written from the text of up to three source pages (§9.6). The extractor took the first `article` element of a page, or, where there was none, the one block whose own paragraphs held the most text. **What that lost, measured on 54 real source pages** fetched again with the engine's own robots rules (and deleted after): a page whose first `article` element is an empty card (jpost.com: 101 words read of 428); a page whose `article` elements are all cards beside the body (orissapost.com: nothing of 828); and pages with no `article` whose body is split across blocks (smh.com.au: 132 and 177 words of about 860; gulfnews.com: nothing of 244; newindianexpress.com: 401 of 1,411; barandbench.com: 200 of 386). In production 55 of 227 page texts are under 300 words and 29 fetches gave no text at all. **The fix** (`Fetcher.mainText`): the first `article` element whose paragraphs make an article (80 words) is read, in the page's order, because where a page holds several articles the first is the one that was asked for. Otherwise the best block is read together with the blocks of the same tag and class that hang within three levels of it: a body in pieces is pieces that look alike and stand together, and cards elsewhere on the page do not. A block with no class stands alone, as before. **On the sample:** 6 pages give more text, 44 the same and none less; two that gave nothing now give their article; 12,549 words become 15,811. What the new rule takes in at the end of three pages is one house line each ("Follow our live blog…"); nothing from another story. **On the page that started it:** the engine's own fetch of smh.com.au's report of the Philippine conviction now gives 864 words where it gave 132, and "The final tally was 15 votes for conviction" is among them. **What it does not do:** it changes no check. A draft still may hold no number its sources do not; its sources are now more of the article. Pages that build their text in the browser still give none (timesofindia, asianage). **Checks:** 398 tests (2 new, with the shapes of the real pages), 9 rule breaks each seen to fail, the suite on an export of the commit, and the story job run twice on a copy of production's state under the engine before and after with the same result. Both profiles have it: it is the extractor and no prompt version changes. The fault was in the extractor as I wrote it for P2.3. |
| 2026-12-17 | **Production's first run on the fuller page text, and the day the writer's model stopped answering** (15:14 to 15:57 UTC, engine `111cffc`; health OK; 297 of the day's 600 requests used). **Page text:** four pages were fetched: 1,046, 880 and 232 words, and one that gave none. Too few to judge the fix by; the next runs' `source_fetch` rows will. **The writer:** the main model (Nemotron Ultra) gave no answer within its minute, twice, so the model behind it wrote. It wrote one re-write on its first draft ("US strikes trade deals with Vietnam and India"). On the other, the India–US story for a fourth time, it thought through its whole budget of 16,000 tokens and returned nothing, and was asked again with the same room and did the same; that took eight minutes. The job's twelve minutes were over before it reached a new cluster. **No new story, for the third run running** (11:48, 13:27, 15:14). **A correction:** the row on the 13:27 run says "for the third run running". It was the second; the run of 10:15 had written one. **The questions after the slow work:** 12 asked, 1 join (reports of what gets cheaper under the India–EU deal joined that deal's story, rightly) and 8 lone reports held. 21 clusters still wait. **Merging:** 6 held-act pairs asked first; 33 merges, and by headlines and outlets all 33 are one event. The European Central Bank's rate rise joined the cluster that had expected it (six merges), the Bank of England's hold joined its own, and a held report of US life expectancy gained a second outlet. In all: 196 merges, 189 one event, 3 wrong, 4 doubtful. **The gate:** 13 of 97 new clusters passed (13.4%) and 18 were marked "not yet". Over six runs gate v4 has passed 36 of 500 new clusters (7.2%). **What waits for the writer** now includes three central banks' decisions of the day, the Philippine conviction, Ghana's bill and Nigeria's grid collapse. |
| 2026-12-17 | **An answer the model could not finish is not asked for twice, and loses no story (`37ba3ba`; DEV-16, DEV-19).** DEV-16 gives a reasoning model that returned nothing "twice the room" on its one retry, up to 16,000 tokens. The writer's budget is already 16,000, so its retry had no more room and ended as the first asking did, four minutes later. And an answer cut off twice was reported as "refused twice", so a new cluster would have been held until it grew, for nothing that was in a draft. **The change:** where an answer is cut off with nothing in it and there is no more room to give, the model is not asked again. An answer cut off twice reads as cut off, not as refused. A cluster whose draft the model could not finish is tried again at the next three runs, like one refused for form alone (DEV-19: a fault of form does not lose a story, and this is less than a fault of form). An answer that was cut off but holds something to read is read and retried as before. A re-write that is cut off still counts as a try, so one story cannot take the time at every run. **On a copy of production's newest state,** with a writer that is cut off every time: the engine before asks four times for two clusters and holds both until they grow; this one asks three times for three clusters, and all three wait for the next run. The file is intact after each. **Checks:** 400 tests (2 new), 4 rule breaks each seen to fail, the suite on an export of the commit. Both profiles have it. **What it does not mend:** the main model not answering, and the time. In the last three runs the re-writes took the job's whole twelve minutes, on stories whose headlines already report the act. That is with the owner. |
| 2026-12-17 | **Production's first run on the day's fixes together: a new story, with its megawatts** (16:43 to 17:27 UTC, engine `3fceb64`; health OK; 332 of the day's 600 requests used). **The story:** "Nigeria nationwide blackout after national grid collapses", the first new story since 10:38 UTC, written on its first draft and confirmed (21 sources, 9 independent). Its summary and key figures hold "838MW", "13,625MW", "4,223MW" and "over 240m people": the figures that earlier drafts of this story were refused for, until the number check could read them (`71d61d7`). **Page text:** nine pages fetched, each with text, 308 to 864 words; smh.com.au's report of the Philippine conviction gave 864 words where it had given 132. **The writer's models:** the main model gave no answer within its minute, twice more, and the one behind it wrote. It wrote the story in 7,740 tokens and ran out of room, at 16,000, on the two largest clusters. For the Philippine vice-president's conviction (89 articles) its first answer came back empty and, by the guard of `37ba3ba`, was not asked for again. For the European Central Bank's rate rise (23 articles) its first draft, 8,299 tokens, was refused for a quote that is not in its source word for word, and the retry was cut off. Both wait as faults of form and are tried again at the next runs. No re-write was due at this run, which is why the writer reached three new clusters; the job took 17 minutes. **Joins and holds:** 10 questions after the slow work; 4 clusters joined a story, each the right one by its headlines; 5 lone reports held; 19 clusters still wait, the two above among them. **Merging:** 8 held-act pairs asked first; 25 merges. By headlines and outlets 21 are one event, 2 are wrong and 2 are doubtful. Wrong: a Southern Maryland outlet's "Unemployment insurance system was offline after cyberattack", filed under its state news, joined Mississippi's cluster; and a data breach at a doctors' surgery in Cambridge, England, joined the health data breaches in Victoria, Australia. Both are the fault already written down: one kind of event in two places, under headlines that do not name the place. Four of production's five wrong merges are of that kind. Doubtful: two aspects of the India–US deal, and the Kremlin's two opposite statements on how far the ceasefire reaches. In all: 221 merges, 210 one event, 5 wrong, 6 doubtful. **The gate:** 7 of 89 new clusters passed and 2 were marked "not yet"; one batch of ten was refused because the model miscopied a cluster id, and is read at the next run. Over seven runs gate v4 has passed 43 of 589 new clusters (7.3%). **The day so far:** five new stories in production; story prompt v3 stands at 3 of 14 answered drafts there. |
| 2026-12-17 | **A model that ran out of room is asked once more to think less (`b754656`; DEV-16).** The guard of `37ba3ba` stopped a second asking that could only end as the first did. It also left a story the model cannot finish in 16,000 tokens with one asking a run, and after three such runs its cluster would be held until it grew. The stand-in model's answers to the story prompt have taken from 7,740 tokens to more than the 16,000 it may use. **The change:** where an answer is cut off with nothing in it and no more room can be given, the one retry asks for reasoning effort "low" in place of the prompt's own. Story prompt v3 asks for "medium"; every other prompt already asks for "low", so for those nothing changes and they are not asked again. No prompt's text, version or budget changes, and every check on the answer is as it was: what the model is told is the same, and how long it may think is the model client's to set, as its room already is (DEV-16). An answer that was cut off but holds something to read is retried at the prompt's own effort, as before. An answer cut off both times still reads as cut off, and its cluster still waits for the next runs. **On a copy of production's state after the 16:43 run,** with a fake network that takes the time the real one takes: a writer that is cut off at medium effort and finishes at low writes three stories in the first run and two in the second; one that is cut off either way writes nothing and holds nothing for good. The file is intact after each. **Checks:** 400 tests (two changed: the retry is expected, with its effort), 7 rule breaks each seen to fail, the suite on an export of the commit. Staging's build and tests passed on the push. Both profiles have it at once: staging has no requests left today to try it on, and the change is in the model client, not in a profile. **Not known yet:** whether the stand-in finishes these two stories at low effort, and how its drafts fare with less thought. The checks on a draft are the same, so a worse draft is refused, not published. A retry after a refused first draft is still sent at the prompt's own effort and can still be cut off, as the Central Bank story's was. Production's run of about 18:22 UTC is the first to show it. |
| 2026-12-17 | **Read after the push: what OpenRouter lists for the two models, and where a wrong merge can lead.** **The models** (OpenRouter's public listing at 18:00 UTC, which needs no key): the stories' main model, Nemotron Ultra, has its endpoint marked with a status of −2 where the fast model's is 0, and 95.6% uptime over the day against 100%. That agrees with the runs: since 15:40 UTC it has not begun an answer within its minute. The listing also shows the settings each model takes. Ultra lists reasoning effort; the fast model, which stands in for it, lists reasoning but no effort. So the retry of `b754656` may make the stand-in think no less, and then it costs about four minutes each time it is used. The run of 18:22 UTC shows which; if it does not help, it comes out again. **From the state files:** on the story prompts Ultra has given 138 answers, none cut off, at 3,700 to 5,300 tokens on average; the stand-in has given 17, of which 7 were cut off, at 11,200 and 13,100 on average. The cap of 16,000 tokens is the engine's own (the models take 65,536 and 131,072), but more room is no remedy: 16,000 tokens already take the stand-in four minutes of the job's twelve. Thirteen free models are listed today. `z-ai/glm-5.3:free` lists reasoning effort and structured output, and is the one to try on staging as the stories' model once staging's requests reset at 00:00 UTC, if Ultra is still silent. **The wrong merges:** none of production's five has reached a story. No story has one of their articles among its sources, and none of the five clusters has a story. One shows the path, though. An East Texas radio station's report joined a Colorado cluster that the gate had passed and that was held as a single source, which made two independent outlets of one. The gate read the merged cluster again and turned it down, so nothing was written; had it passed, the story would have counted a second source that reports something else. Asking about held acts first (U-15) sends the judge's mistakes to exactly those clusters. So a way to take a merge apart is owed, and a third merge prompt could show the judge each side's outlets. |
| 2026-12-17 | **Production's run of 18:22 UTC: four new stories, the two that were stuck among them** (18:22 to 19:09 UTC, engine `b754656`; every job OK; 364 of the day's 600 requests used). **The stories:** "Philippine Vice President Sara Duterte convicted and barred from office" (confirmed: 56 reports counted, 30 independent, one of them Tier 1; the cluster's other 40 articles are reports of the lead-up and are not counted), "ECB raises rates to 2.75% as Iran war fuels inflation", "Cyberattack hits Orlen fuel stations in Poland and Lithuania" and "EU removes Georgia's Kulevi oil refinery from sanctions list". The last three are marked Unconfirmed by §9.4's table, which goes by the tier of the outlets and not by their number: the ECB story has seven independent outlets, one Tier 2 and six Tier 3. The Duterte story has the tally a draft was refused for at 13:27 UTC ("15 votes for conviction and four for acquittal"), from the page that then gave 132 words and now gives 864. Production has written nine new stories today and holds 78. **The writer's models:** the main model gave no answer within its minute, twice more (18:52, 18:55 UTC). The fast model behind it was asked five times: four drafts passed every check and one was cut off. The two stories that waited from the run before were each written at the first asking, in 8,035 and 10,093 tokens, from much the same sources that had run past 16,000 tokens an hour and a half earlier. How long this model thinks varies more from asking to asking than from story to story: the draft that was cut off this time was the smallest of the four (the Kulevi refinery: three articles, pages of 87 and 177 words). **The retry of `b754656`, seen once:** that draft's retry, sent with low reasoning effort, came back whole in 14,108 tokens and passed. So the second asking wrote a story that would have waited for the next run, and it stays. But nothing shows the model thought less: 14,108 tokens is near the top of what it uses, and OpenRouter lists no effort levels for it. The plain reading is that the setting is ignored and the retry is a second asking; the row above that calls it thinking less is not borne out. **Who writes better:** under story prompt v3 in production the main model passed 1 of its 10 drafts. The fast model has been asked 12 times, was cut off 5 times, and 6 of the 7 drafts it finished passed. The two were not measured alike: the main model's drafts came before the number check and the page text were mended, and four of them were tries at one re-write. So it is a reason to try the fast model as the writer on staging, on purpose, once staging's requests reset; it is not yet a reason to move production. In all, story prompt v3 stands at 7 of 19 answered drafts in production. **The join questions ended early:** three were asked after the slow work, not twelve. The third came back cut off twice (at 4,000 tokens, then at 8,000), and one unusable answer ends the pass. Of the 86 questions this judge has been asked on this model, 10 first answers were cut off; the retry with twice the room answered 8 of them and not 2. One cluster joined a story (a report of the Indian and Italian leaders at the India–EU signing joined that deal's story, rightly), 4 lone reports are held, and 18 clusters wait. A pass that goes on to the next cluster after one unusable answer, and ends after two running, is owed. **Merging:** 14 held-act pairs asked first; 29 merges. By headlines and outlets 26 are one event, none is wrong and 3 are doubtful: two opinion columns on India's trade deals, two reports on the water that data centres' power uses (perhaps two studies), and measles cases in Cincinnati joined to the cluster on Ohio's first measles death. In all: 250 merges, 236 one event, 5 wrong, 9 doubtful; 2,765 pairs wait. **The gate:** 8 of 80 new clusters passed (10.0%) and 10 were marked "not yet"; no batch was refused. Two of the passes became stories, one joined a story, one waits for the writer (the United States' slowest population growth on record), and four are lone reports held as single sources (a New York law on mezuzahs, a Russian order to expand military sites near NATO's borders, a survey of generative AI use in Ireland, a US licence requirement for overseas data centres). Summing each run's count, as the rows above do, gate v4 has passed 51 of 669 new clusters over eight runs (7.6%). Counting the verdicts that still stand, as `gate_verdicts.py` does over the whole day (a cluster that has since merged into another drops out), it is 48 of 660 (7.3%), and it was 40 of 580 (6.9%) after the run before. The day's report uses the second count, which anyone can repeat from the state file. **Page text:** twelve pages asked for; ten gave text, 87 to 864 words; one gave none and one failed. **Seen in the new stories, none a fault of fact:** the Duterte story's key figures are three names and no number (31 of the 78 stories have a key figure with no digit in it, under every prompt and model, so the field's name misleads the models); the Orlen story's quote carries its own quotation marks and a trailing comma; the crawl has a colon after its role in one story and none in the others. They are for a later story prompt or a check of form. |
| 2026-12-17 | **The story job has 25 minutes a run (U-18; `8c28007`, pushed 19:43 UTC).** The owner's answer: "Give it 25 minutes". The job's time was a constant, twelve minutes. It is now `pipeline.story_minutes`, set to 25 in `owner.json`, so both profiles have it. **How it is read:** a whole number of minutes from 1 to 45, checked when the configuration is read, which is before a run starts; a slip cannot run the job past the workflow's own two hours. Unset, the job has the twelve it had. **What the time is for:** starting a cluster or a re-write. A draft in flight is still finished, the questions after the slow work keep their own count (twelve), and a run still gives the writer at most five clusters (U-14) and two re-writes. **The job's record says the minutes it was given** (`minutes` among its counts), so a run can be read against the limit it ran under. **On a copy of production's state after the 18:22 run** (18 clusters waiting, no re-write due), two runs each, with a fake network that takes the time a draft takes: at 2.7 minutes a draft, twelve minutes and 25 both write nine stories, because the five a run are reached either way; at four minutes a draft, which is what the stand-in model takes when it is cut off, twelve minutes write four stories (three drafts a run) and 25 write nine. The longest job took 24.9 minutes on the clock with its questions. The file is intact after each run and the schema walks down exactly. **So the five are now the limit:** with 25 minutes a run reaches its five clusters, where today's runs reached three or four. More than five a run is a separate question, and the owner's (the five were chosen in U-14). **What it costs:** a run that took about 50 minutes can take about 65, so with the chain's 55-minute wait production starts about every two hours; a few more requests a run, inside the day's 600 (364 used by 19:10 UTC). **Checks:** 403 tests (3 new, one rewritten for the new limit), 9 rule breaks each seen to fail, the suite on an export of the commit. Production's run of about 20:05 UTC is the first with it. |
| 2026-12-17 | **A run gives the writer eight clusters, not five (U-19; `779bef9`, pushed 21:08 UTC).** The owner's answer: "Raise the cap". `pipeline.stories_per_run` is 8 in `owner.json`, so both profiles have it. It is now read strictly, as the job's minutes are: a whole number from 1 to 20, checked when the configuration is read; unset, a run gives five. A cluster that joins a story or is held as a single source still uses none of them, and a run still makes two re-writes at most. **On a copy of production's state after the 20:05 run** (16 clusters waiting, one re-write due), two runs each with 25 minutes, with a fake network that takes the time a draft takes: at 2.7 minutes a draft, five a run write 9 new stories and eight a run write 15, with nothing left waiting; at four minutes a draft, 9 and 11, and it is the clock that ends the run. The story job takes up to about 29 minutes on the clock, with the draft in flight and the questions after. The file is intact after each run and the schema walks down exactly. **Checks:** 404 tests (1 new; 3 rewritten so that they hold for whatever number the file gives), 7 rule breaks each seen to fail, the suite on an export of the commit. **What it costs:** up to three more drafts a run, each a request or two, inside the day's 600. Production's run of about 21:48 UTC is the first with it. |
| 2026-12-17 | **Production's first run with 25 minutes for the story job** (20:04 to 20:53 UTC, engine `8c28007`; every job OK; 404 of the day's 600 requests used). **The time:** the job's record says 25 minutes. It gave the writer its five clusters in about 17 of them and stopped there: the five ended the run's writing, as the dry runs said, with time left for about three more. From the next run a run gives eight (U-19). **The main model answers again.** All ten drafts were its own and none timed out; it had given no answer from 15:40 to 18:55 UTC. Two of the ten passed, both on the retry: "Supreme Court clarifies human rights commissions' powers over private persons" and "Windscribe VPN moves headquarters out of Canada over surveillance law", both Unconfirmed by §9.4's tiers. Three clusters are held: Putin's order to expand military sites near NATO's borders (refused twice, the second time for "guaranteed" in a sentence that reports his words), the United States' slowest population growth on record ("historic", then a broadcast script of the wrong length) and the Russian strikes on Ukraine (a quote in a sensitive story and a name its sources do not hold, then 227 words and a crawl of 101 characters). The last two failed for form alone on the retry and are tried again at later runs. **The two writers after the day's fixes, counted from `model_call`:** the main model, 10 askings, 2 passed, none cut off, in 17 minutes; the fast model while it stood in (three runs), 12 askings, 6 passed, 5 cut off, in 41 minutes, six of which were the main model's timeouts. By the draft the fast model passes far more often, and by the minute it is a little ahead too (six stories in about 35 minutes of its own work against two in 17). These are few; staging tries the fast model as the writer on purpose once its requests reset. Story prompt v3 stands at 9 of 29 answered drafts in production. **A story that does not say where:** the Supreme Court story is India's, and neither its headline nor its text says so. Its three sources are Indian outlets that do not name the country, and the writer may name no country its sources do not. It is the gap the merges show from the other side: a headline does not say where. Telling the writer each source's country would be a new story prompt. **Joins:** two, both right. Reports that the EU adopted its Russia sanctions package joined the story of the 22nd package, which is now due for a re-write; reports of the Indian prime minister's stop in Brussels joined the story of the lead-up to the India–EU signing. Four questions were asked after the slow work, which is all there were. Seven lone reports are held and 16 clusters wait. **Merging:** 4 held-act pairs asked first; 14 merges. By headlines and outlets 11 are one event and 3 are wrong: a Minnesota paper's measles warning joined the reports of an exposure at a Philadelphia hospital, and two merges put share filings of different companies together, from a site whose headlines name no company. In all: 264 merges, 247 one event, 8 wrong, 9 doubtful. Seven of the eight wrong ones are one kind of thing in two places, or from two companies, under headlines that do not say which. In each of the three new ones the article's address does say it. **The gate:** 9 of 99 news verdicts passed (9.1%) and 12 were marked "not yet". **Page text:** eight of ten pages gave text, 271 to 776 words. Production has written eleven new stories today and holds 80. |
| 2026-12-17 | **The gate's first day under the owner's rule (U-13 step 4): 16 Dec 21:09 to 17 Dec 21:09 UTC.** The full report, with every pass and every "not yet" among the news, is `docs/history/2026-12-17-gate-first-day.md`. Counted with `gate_verdicts.py` from production's state after the 20:05 run, verdicts that still stand. **Gate v3** (until about 07:40 UTC): 632 verdicts on news it had not read, 23 passed (3.6%) and 97 "not yet"; of 328 passes of an earlier gate read again, 59 were kept. **Gate v4** (from 07:39 UTC): 757 verdicts on news, 57 passed (7.5%) and 96 "not yet"; of 108 earlier passes read again, 58 were kept. The specification's band is 5 to 20%: v3 was under it, v4 is inside it. **What became of the 80 passes:** 15 became stories, 16 joined a story already written, 36 are held as single sources (§9.4), 7 are held with a draft refused or cut off, and 6 wait for the writer. So nearly half of what the gate passes is one lone report from a Tier 3 outlet. **Read by me, not by the owner's labels:** of v3's 23 passes 19 are right, 3 doubtful and 1 wrong; of v4's 51 clusters (57 verdicts) 42 are right, 7 doubtful and 2 wrong. **Calls worth the owner's eye.** One act judged three ways: a 26-article cluster on the European Central Bank's rate rise was passed at 15:23 and 16:54 UTC and turned down at 18:36 as "a routine monetary-policy adjustment". The story was written from a second cluster of the same event and is marked Unconfirmed, while the cluster that was turned down holds a Tier 1 outlet's report of the rise: a cluster the gate turns down cannot join a story. A bill passed and not yet signed: Ghana's anti-LGBTQ bill was a pass until its cluster grew, and v4 then marked it "not yet" because the President has not assented. Small things passed: new signs in British Sign Language, a New York law on mezuzahs, an insurer's survey. **The stories:** twelve published in the 24 hours; five re-written since the re-write shipped, and one more due. **The queue:** eleven passed clusters wait for the writer with no hold on them. A NATO order for Patriot interceptors has waited since 09:13 UTC and the Federal Reserve's rate rise since 13:37 UTC, because the writer takes the cluster with the newest article first and a run gave it five. With eight a run they should be reached. |
| 2026-12-17 | **A round-up is the same event as a story in it (U-20).** The owner's answer, against the recommendation to keep them apart: "Same event". **What it changes.** (1) The rule. Both shipped merge prompts say "A roundup or digest of several stories is not the same event as any one of them", and a shipped prompt never changes, so the ruling is carried by a third merge prompt: the second prompt's text with that sentence turned to the owner's. Staging scores it first and production moves on the owner's word, as with every prompt. (2) The golden sets. Only a pair labelled "different" can change: 40 of the 149 in `merge-v2` and 11 of the 176 in `merge-live-v2`. Read through, two of the 51 are plainly a round-up with a story in it: p144 (a midday digest that carries the India–US deal, against a report of that deal) and L207 (a piece on the wave of attacks on unemployment systems, against Kansas's). Five more may be (p123, p135, L151, L167, L220): each has a piece on the wave of cyberattacks on one side, and it is not plain that the other side's story is in it. A row changes on the owner's word and not on mine, so the two were put to the owner; no labelers are needed for so few. The labels are fixed before the third prompt is run. (3) How merges are read from now on. A report of one story joined to the round-up that carries it counts as one event. On staging that makes the second prompt's 60 live merges 56 right, not 50, and its one wrong "same" in `merge-v2` (p144, a round-up) right. **What to watch.** A round-up cluster that survives its merges grows with every story it takes in (staging's reached 71 articles), and under U-15 a held round-up draws its pairs to the front. A digest of unrelated stories is the hard case: joined to one of them it must not then pull in the others. A "different" stands and each pair is judged by its clusters' own headlines, which limits that; the merge job's `largest_merged` count is the thing to read. **Also for the third prompt** (mine to propose, the owner's to deploy): show the judge each side's outlets and article addresses. Seven of production's eight wrong merges are one kind of thing in two places or from two companies under headlines that do not say which, and in the newest three the address says it. |
| 2026-12-17 | **The third merge prompt's golden sets are fixed, with the owner's two rows (`fff0bf8`).** The owner's answer: "Relabel the two". `merge-v3` and `merge-live-v3` are the second prompt's pairs and labels with p144 and L207 relabelled "one event" (110 of 149 and 166 of 176 are now one event). They are in the engine before the third prompt is written, and no profile is scored by them until it is. The second prompt's sets are unchanged: they score that prompt by the rule it states. The five pairs that may be a round-up with a story in it (p123, p135, L151, L167, L220) keep their labels. **Checks:** 405 tests (1 new, which holds that the two sets differ from the second prompt's in those two rows and nothing else), 3 rule breaks each seen to fail, the suite on an export of the commit. |
| 2026-12-18 | **Production's first two runs with eight clusters a run and 25 minutes: five new stories each** (21:23 and 23:07 UTC on 17 Dec, engine `779bef9`; every job OK; 497 of the day's 600 requests used by midnight). The first started at 21:23 because GitHub's own schedule fired and took the chain over, 25 minutes before the chain's slot. **The writer:** the main model answered every time, with no timeout and nothing cut off: 33 drafts, 11 passed (14 and 5 in the first run, 19 and 6 in the second, one of the six a re-write). The first run gave the writer seven clusters before its 25 minutes ran out, the second its eight in 25 minutes: the two limits now meet. A run with five clusters had written two. **The ten new stories:** the United States' slowest population growth on record; Oregon's unemployment rate; the EU's sanctions on a Russian businessman; Russian strikes that killed eight in Ukraine; Eurostat on generative AI use; a county in Iowa's zoning rules for data centres; the United States' net migration turning negative; Virginia's three constitutional amendments; new signs in British Sign Language; and the Federal Reserve's rate rise, which had waited since 13:37 UTC. Production wrote 21 new stories on 17 Dec and holds 90. Story prompt v3 stands at 20 of 62 answered drafts there. **The re-write** of "EU countries agree 22nd Russia sanctions package" was refused twice in the first run and written in the second: "EU adopts 22nd Russia sanctions package, pledges continued Ukraine aid". Six stories have been re-written in all. **What is not right in them.** Two stories report one Census release: the second came from a two-article cluster (two outlets that framed it their own way) that was neither merged with the first cluster nor joined to its story. Three are small by the owner's measure and the gate passed them: Oregon's rate, the county's zoning, the new signs. The Federal Reserve story carries a second article's farm debt in its headline. **Refused drafts** (22 of 33): most for a length (a crawl of 93 to 97 characters against 90, a summary of 226 to 260 words or of 111 to 117), seven for "will" in a sentence with no speaker, seven for a name the sources do not hold. Two of those names were "EU" and "European" where the sources write the other form; one draft was refused for that alone. **Still waiting:** six passed clusters whose newest article is of 15 Dec, a NATO order for Patriot interceptors among them. The writer takes the cluster with the newest article first, so these stand behind everything newer. Five more are held with a refused draft, the United States' record life expectancy among them (155 articles; a summary of 111 words). **Joins:** seven clusters joined a story, each the right one by its headlines. **Merging:** 45 merges; by headlines, outlets and addresses 43 are one event, none is wrong and 2 are less than certain. In all: 309 merges, 290 one event, 8 wrong, 11 doubtful. The largest cluster a merge made holds 155 articles. **The gate:** 24 of 236 news verdicts passed (10.2%) and 51 were marked "not yet"; since 07:00 UTC on 17 Dec, 81 of 991 (8.2%). **Page text:** 39 of 43 pages gave text, 107 to 1,110 words. **How long a run takes now:** 48 and 49 minutes, where 65 was allowed for: merging and gating took less than their limits. Production still starts about every 105 minutes. |
| 2026-12-18 | **The third merge prompt is on staging, and staging's writer is the fast model on trial (`d019ab3`, pushed 00:19 UTC; DEV-24).** **The prompt** carries the owner's ruling (U-20): it is the second prompt with the round-up sentence turned to the owner's, its other half said, and the lead-up side narrowed. DEV-24 has the three sentences. It is scored by `merge-v3` and `merge-live-v3`, fixed yesterday with the owner's two rows. Production's judge is still the first prompt. **What the outlets idea needs:** the golden sets hold headlines and times only, so a prompt that shows the judge outlets and addresses cannot be scored on them as they are. It is the next version, after the sets' articles are found again. **On a copy of staging's state,** with a judge that calls everything different: all 150 pairs the second prompt had called different are asked once more, the first run asks 59 pairs (54 of them a held act's), and the file is intact. **The writer trial:** `staging.json` names the fast model as staging's `main`, with the owner's main model behind it. In production on 17 Dec the fast model stood in for three runs (12 askings, 6 passed, 5 cut off at the 16,000-token cap, 41 minutes) and the main model then passed 13 of 43 (none cut off). Those were not measured alike, so staging measures it. Production's models are unchanged, and a test holds both. **Checks:** 407 tests (2 new), 8 rule breaks each seen to fail, the suite on an export of the commit, and production's printed configuration read: its judge, its models, 25 minutes and eight clusters are as they were. |
| 2026-12-18 | **Gate v5 is in the engine as a candidate (U-21, DEV-25; `5408614`, pushed 00:29 UTC).** The owner's answer: "Only with wider reach". Gate v5 is gate v4 with one passage: an act of one state, province, county or city, and a figure for one such place, is world-changing only when it matters beyond that place. No profile gates by it, and staging does not score it yet. **Why not yet:** golden labels are fixed before the prompt they score is run, and four rows labelled as passing are figures or events of one place. Two are plain cases of the rule: the New York City unemployment figure the owner passed by name on 16 Dec (row 083 of the first set) and the Finger Lakes measles count (row 60 of the second). Two reach further and are left as they are unless the owner says otherwise: the Texas data centres without customers (a national build-out) and Maine's portal (one state of a wave across many). The owner was asked whether the two stop passing. Then `golden.also_definitions` names `"u21"` on staging and both sets are scored. **Checks:** 407 tests, 4 rule breaks each seen to fail, the suite on an export. |
| 2026-12-18 | **The owner kept the two figures passing, and gate v5's passage was corrected before its first run (U-21, DEV-25; `40181f1`).** Asked whether the New York City unemployment figure and the Finger Lakes measles count should stop passing, the owner answered: "Keep both passing". No label changed, and both rows are the owner's now. The passage as first pushed put a figure for one place under the wider-reach rule, which is the reading the owner turned down. It now reads: an act of one state, province, county or city passes only when it matters beyond that place; a figure for one such place is judged as MEASURED_TREND says, and a routine release such as a state's monthly unemployment rate does not pass. **Why in place and not as a new version:** nothing had ever been asked under `prompt.gate.v5`. No pushed profile had named `"u21"`, and neither state file held a call or a golden run under that name. From its first asking its text is fixed like every other prompt's. Staging's `golden.also_definitions` now names `"u21"`, so staging scores it on both sets over its next two runs (30 requests); the passage had rows 60 and 86 of the second set in view, so that set's score is reported with and without them. No profile gates by it. **Checks:** 409 tests, 8 rule breaks each seen to fail, the suite on an export. |
| 2026-12-18 | **The first runs of the day, read at 01:40 UTC.** **Staging's first run under the third merge prompt** (`d019ab3`, 00:19 to 01:36 UTC): 13 merges, 12 one event and 1 wrong by its outlet (a Romanian outlet's report on banks with Spain's central bank on Spanish banks; the headline names no country). Three one-state reports joined the cluster of the wave of cyberattacks on state unemployment systems, which is the round-up ruling at work (U-20). Two lead-up sides were named: one right (the Federal Reserve's signals of more rate rises, merged with the rise) and one wrong, which the guard refused (the Australia–EU deal), so that event stays in two clusters. `merge-v3` stands at 90 of 149 pairs: no wrong merge, 7 missed. **The trial writer, the fast model:** 11 askings, 3 passed, 6 cut off at the 16,000-token cap; so far the trial says to keep production's writer. Gate v4 passed a state bill signed into law, the kind gate v5 is for. **Production's run of 00:50 UTC:** 26 merges, all one event (335 in all: 316 one event, 8 wrong, 11 doubtful); 2 new stories from 18 askings (92 stories); GitHub's cron started another run at 01:38 UTC straight after it. |
| 2026-12-18 | **Two reading faults in the story checks, found and fixed (`1bf3fe0`).** As with "838MW" on 17 Dec, the check refused correct drafts for what it could not read. **A number in words** was read word by word: "four hundred seventy" was 4, 100 and 70, so a script that wrote a source's 470 for the ear was refused, and a source's "ninety-eight" grounded a draft's 90 and 8. It is now read whole, on both sides. **A name joined to another word by a hyphen** ("Indonesia-EU", "Reagan-era") was one unknown name; a hyphen between words is now read as a space, so the compound is grounded when the sources write it whole or when every name in it is in the sources. Initials are the same name with or without their full stops ("U.S." grounds "US"). **The rule is unchanged:** every number and every name still has to be in SOURCES, and written in digits or with a space the same drafts already passed. Still refused: an abbreviation the sources only spell out, another form of a name, and a country the sources never name. **Measured:** on production's 16,475 headline and lead lines and its 92 stories no number in words reads differently. Of 76 drafts refused under story prompt v3, a name was at fault in 18 (alone in 8) and a number in 17 (alone in 7). **Checks:** 411 tests, 11 rule breaks each seen to fail, the suite on an export. |
| 2026-12-18 | **Gate v5's first scores (staging's run `40181f1`, read at 03:00 UTC).** Its first call is at 02:19 UTC, after the corrected passage went out. **On the 96 fresh clusters:** v5 passed 13, all rightly (precision 1.00, recall 0.46); v4 passed 16, 14 rightly (0.88, 0.50). Without rows 60 and 86, which the passage had in view: 1.00 and 0.50 against 0.88 and 0.54. The two differ on five rows. One of v5's two losses is the passage's doing: it turned down a company's finished data-centre campus in one city as "a local project with no stated effect beyond that place", though that is no act of a city and v4's own sentence passes a plant that is now running. Rows 60 and 86 fail under both. **On the owner's 200:** 30 answered, the same as v4; rows 083 and 114 are not reached. The golden job's 20 minutes give 15 requests a run, so the rest takes two more runs. **Not ready to recommend.** The sets hold almost no case of the rule itself; staging's gate v4 passed "Oregon unemployment rate falls to 4.7% in November" in this same run. What v5 does with such clusters shows only when a profile gates by it, which waits for the owner's word. |
| 2026-12-18 | **The second runs of the day, and a story written twice.** **Staging (third merge prompt):** 34 merges, 29 one event, 4 doubtful, 1 wrong (Ghana's producer price inflation with the United States' producer prices, as production once did under the first prompt); 47 merges under it so far, 41 one event, 2 wrong. `merge-v3` finished at precision 0.99 and recall 0.93, with the owner's round-up row right and the lead-up side right in none of the 5 pairs it was named in. The trial writer over two runs: 16 askings, 5 passed, 8 cut off. **Production's run of 01:38 UTC** (the cron's; one chain is left): 30 merges, 28 one event, 2 doubtful (365 in all: 344, 8 wrong, 13 doubtful); the writer passed 1 of 14, and 3 of 32 in the day's first two runs. **That one story is a duplicate** of the Nigeria grid story of 17 Dec. Its fragment's two headlines, from Nigerian outlets, name nothing, and a cluster joins a story only where it shares a named word (DEV-11), so no question was asked. Not fixed here: a nameless cluster sent to the judge on closeness alone would bring the wrong kind with it, and the judge sees headlines only. It goes with the next merge prompt: both judges shown the outlets. |
| 2026-12-18 | **Two small fixes to the story checks (`b73b889`).** A script refused for its number of sentences is now told how many were read and where each ended; a full stop before a capital letter or a digit ends one for this count, and the fault stood alone in 5 of production's 11 such drafts with no way to tell why. The count is unchanged. And a day beside a month abbreviated with its full stop ("Dec. 23") is a date, as §9.8 exempts; the stop had hidden the month. **Checks:** 412 tests, 4 rule breaks each seen to fail, the suite on an export. |
| 2026-12-18 | **A staging story was re-written as another event, and a re-write is now guarded (`b736087`).** One article on a Canada–Singapore partnership, whose headline does not name the other country, was joined to staging's story of the Canada–India trade deal. Gate v4 passed it as an act, the story came due, and the re-write, made from what had joined since (DEV-19), turned "Canada and India complete trade negotiations" into "Canada and Singapore sign economic partnership". **Production is clean:** its six re-writes each name every named word of the headline they replaced. **The guard:** a re-write whose headline and summary no longer hold a named word of the headline it would replace is refused, the story stays exactly as it was, and it is tried again only when its reports have doubled. Tried on a copy of production's state with a story made due and a canned draft about something else: refused, with the story, its sources and its revisions untouched. The join itself is unchanged. **Checks:** 413 tests, 4 rule breaks each seen to fail, the suite on an export. |
| 2026-12-18 | **Gate v5 on 170 of the owner's 200, and gate v6 as a second candidate (DEV-26; `b41343b`).** Gate v5 passed 14 of those 170 with 13 right (precision 0.93, recall 0.68) against 18 with 14 right for v4 (0.78, 0.74): it drops three of v4's wrong passes and loses the solar plant in Kuppam, the case v4's own sentence was written for, as a local thing. With the data-centre campus on the fresh set, both of its losses to its passage are a plant in one place. The city's unemployment rate the owner kept (row 083) fails under v4 and v5 alike. Gate v6 keeps the rule to acts of a government, names what it leaves alone and repeats v4's example of a rate that a report finds; v5's text is fixed and stays. Staging scores v6 over its next two runs, and no profile gates by a candidate. |
| 2026-12-18 | **The third runs of the day.** **Staging (third merge prompt):** 22 merges, 19 one event, 2 wrong (Australia's unemployment rate with India's; Hawaii County's ban on data centres with Snohomish County's). Under it so far: 69 merges, 60 one event, 4 wrong, each one kind of thing in two places under a headline that names no place; production's first prompt made no wrong merge in the day's 108. Staging asks again the pairs an earlier prompt kept apart, so the two are not like for like, but it is a reason not to move production to the third prompt before the judge sees the outlets. The trial writer over three runs: 19 askings, 8 passed, 8 cut off. **Production's run of 03:17 UTC**, the first with the reading fixes: 26 merges, 25 one event (391 in all: 369, 8 wrong, 14 doubtful); 3 new stories from 11 askings (96 stories; 26 passed of 104 answered under story prompt v3). Of three drafts refused for the script's sentences, two had five and one had four read as five ("The U.S. \| Supreme Court…"); two passed on the retry, which now sees how the script was read. A draft refused for "ávila, niño" led to one more reading fix (`7cb5f65`): a name is compared without its accents. |
| 2026-12-18 | **Gate v5 and the third merge prompt, scored in full (staging's run `b73b889`, read at 05:45 UTC).** **Gate v5:** on the 96 fresh clusters 13 passed, all rightly (precision 1.00, recall 0.46; v4 0.88, 0.50); on the owner's 200, 15 passed with 14 right (0.93, 0.64; v4 0.80, 0.73). It misses the recall target of 0.70 on the owner's set, which v4 meets: it drops three of v4's four wrong passes and loses two right ones, the solar plant in Kuppam to its passage and one of two clusters on the Social Security Administration's cut connections. Gate v6 is being scored. **The third merge prompt:** `merge-v3` 0.99 and 0.93, `merge-live-v3` 1.00 and 0.90 (150 merges, none wrong, 16 missed). Of the owner's two round-up rows, p144 is right and L207 is kept apart. A lead-up side was named in 12 pairs and was right once. Its 23 merges in this run are all one event; under it so far 92 merges, 83 one event, 4 wrong. **The trial writer** over four runs: 28 askings, 10 passed, 13 cut off. |
| 2026-12-18 | **Gate v6's first scores, and what the golden sets cannot show (read at 07:00 UTC).** On the 70 fresh clusters it has answered, gate v6 passed 7 with 6 right (precision 0.86, recall 0.35) against 9 with 8 right for v4 and 9 with 9 right for v5. It turned down a national rule (Kyrgyzstan's central bank on Islamic banking) as having "no indicated effect beyond Kyrgyzstan": the passage read of a country, as v5 read it of a plant. Its other differences have nothing to do with the passage: three or four rows in a hundred change between two askings, which moves recall by about a tenth. The sets show what a passage breaks. They hold almost no act of a state or a county, so they cannot show whether it does what U-21 asks, while gate v4 goes on passing such acts (production published "Ohio Governor Signs Drag Performance Ban Into Law"). **Put to the owner:** two blind labelers for about 60 live clusters whose main news is an act or a figure of one state, province, county or city. **Also:** staging's writer trial ended (`4340118`: of 37 askings 19 were cut off at the cap and 11 passed); an outlet's address now grounds its name in a draft (`5aa3276`, after a refusal for "euronews"); production's run of 04:55 UTC made 25 merges, all one event (416 in all: 394, 8 wrong, 14 doubtful), and wrote 2 stories from 10 askings. **Checks:** 414 tests, 3 rule breaks each seen to fail (one only after its test was made able to fail), the suite on an export. |
| 2026-12-18 | **Gate v6 on the fresh set and 90 of the owner's 200 (staging's run `5aa3276`, read at 08:25 UTC).** On the 96 fresh clusters v6 passed 14 with 12 right (precision 0.86, recall 0.43); v4 0.88 and 0.50, v5 1.00 and 0.46. On the first 90 of the owner's 200 it answers exactly as v4 does (0.78, 0.70; v5 0.86, 0.60). It gives back what v5 lost to its passage (the plant in Kuppam, the campus in Abilene) and also v4's wrong passes that v5 had dropped; against v4 it loses the Kyrgyz banking rule, read as having no effect "beyond Kyrgyzstan", and the G20 text. Row 083 fails under all three. On these sets v6 is v4, a little worse, and none of it measures the rule; the question of a set for the rule itself is with the owner. **The third merge prompt on staging:** 3 more wrong merges in 25 (an Ohio city's ban with an Illinois one; Vietnam's rate outlook with South Africa's; a California county's ban with Snohomish County's): 7 wrong in 132 under it, every one the same kind, while production's first prompt made none in the day's 131. **Production:** 100 stories after its run of 06:30 UTC; 440 merges (417 one event, 8 wrong, 15 doubtful), which completes the first day of merges read in full. From here they are spot-checked. |
| 2026-12-18 | **Production's morning, and Phase 2's spot-check of the published stories (read at 13:00 UTC).** Five runs since 06:30 UTC, every job OK; 249 of the day's 600 requests; 102 stories, twelve published on 18 Dec. None has been written since 08:22 UTC: the writer was given three clusters in four runs and all six drafts were refused (among them South Korea's National Assembly impeaching its chief justice: a script of five sentences, then "crisis"). Story prompt v3 stands at 32 of 131 answered drafts. Of the newest run's 24 merges one is wrong, of the known kind (a data-centre lawsuit in Minnesota with one in Tennessee). The largest cluster, Ohio's first measles death in decades (325 articles, 229 outlets), is turned down by the gate as a local health event. **The spot-check that Phase 2's done-when asks for was made for the first time** (`tools/worldstate/story_spot_check.py`, a reading apart from the engine's): of 800 numbers in the 102 stories, 789 are in the pages their writer read (three of them only in a live page's own data, read by hand), none is missing where every page could be read, and 11 in four stories could not be checked because a page refused the fetch or failed; those four are for the owner to read. The check was seen to fail on two planted numbers. Found on the way: the fetcher has read two pages of theguardian.com that came in through GDELT; the Guardian's API stays off, and whether its pages are read like any outlet's is the owner's to say. |
| 2026-12-18 | **Gate v6 scored in full (staging's run `57f9c1a`, read at 14:07 UTC).** On all 200 of the owner's set v6 passed 18 with 15 right (precision 0.83, recall 0.68); v4 0.80 and 0.73, v5 0.93 and 0.64. Without the two rows its wording had in view: 0.82 and 0.70. On the 96 fresh clusters, as before: 0.86 and 0.43. It differs from v4 on the 200 at two rows: it rightly turns down an executive order with no stated change (120), and it loses Japan's vaccine funding (138), of which its passage says nothing. So v6 is gate v4 within what two askings differ by, just under the recall target, and neither candidate is a reason to move a profile; the sets still hold almost no act of a state or a county, which is what the test set asked of the owner would supply. **The third merge prompt, live:** the run's 14 merges are all one event, so its tally is 146: 132 one event, 7 doubtful, 7 wrong. Staging has used 352 of the day's 400 requests. |
| 2026-12-18 | **Production's afternoon, and a cluster that was not offered its story (`a3bf796`; read at 21:30 UTC).** Seven runs since 12:24 UTC, every job OK; 411 of the day's 600 requests; 112 stories, 22 published on 18 Dec, ten of them since 13:00 UTC. Story prompt v3 stands at 42 of 154 answered drafts. Of the 16 newest merges none is wrong. **A reading fault:** a second cluster on the CDC's life-expectancy report stood at 0.93 to the story on that report and was given to the writer four times; only the summary's length kept a duplicate from being published. A cluster is offered a story only where their headlines share a name (DEV-11), and the extractor read "U.S." as two letters, which are no name, while the story's headlines write "US". `EntityExtractor.ofHeadline` reads initials with or without their full stops and a hyphen between two words as a space as well ("India-EU" names both); what the plain reading gives is kept. Only `StoryAttach` uses it: the story check and the clusterer read as before. 416 tests, three rule breaks each seen to fail, and a dry run on a copy of production's state: the one waiting cluster joins its story with no model request and nothing else changes. The clusterer has the same fault; measured on 18,780 articles, 55 name nothing today because of it and 2,278 would gain a name (nearly all from a hyphen), so it is left for its own measurement. Corrected from 13:00 UTC: the Korean cluster the gate passed holds reports of reactions to the impeachment, not of the impeachment. |
| 2026-12-18 | **A summary refused for its length is told what to write to (`2542e3f`).** Between 13:00 and 21:30 UTC five of production's thirteen refused drafts had a summary of 227 to 235 words against the limit of 220, three of them retries that had been told only the limit. The refusal now names a mark a tenth inside it ("Cut it to 198 words or fewer"; "Write at least 132 words"). The limit and every prompt's text are unchanged. 417 tests; three rule breaks each seen to fail, one of them moving the limit itself. Whether retries now land inside the limit is read from the next day's drafts. |
| 2026-12-18 | **Production's first run on the evening's two fixes (22:18 to 22:37 UTC).** Every job OK. The second life-expectancy cluster joined its story with no model request (the story: version 2, 170 sources, no longer "Unconfirmed"), as the dry run had it; the run's three other joins, each by the judge, are the same event by their headlines. No summary was over its limit, so the new refusal wording is not yet used. **For the owner:** "certain" is on the house voice's list of forecast words and is refused wherever it stands; in production's nine refusals that name it, it means "some" every time ("certain sanctions", "certain fuel expenses"). Reading it by its sense would change a check, so nothing is changed without the owner's word. |
| 2026-12-19 | **Production's night, and a story written twice (read at 08:30 UTC).** Seven runs since 22:38 UTC on 18 Dec, every job OK; 116 stories; 120 of the day's 600 requests by 08:01 UTC; story prompt v3 at 47 of 179 answered drafts. The first reading of the summary's mark (`2542e3f`): two of three retries landed inside the limit, where both of 18 Dec had not. Ten joins, none to a different event; of the 13 newest merges one is wrong, of the known kind (king tides in Washington State with California's coastal flooding). **The day's sanctions on Cuba were published as two stories in one run:** one cluster's headlines write "Cuba" and "US", the other's "Cuban" and "United States", so they shared no name as headlines were read and neither was offered the other, at 0.83 to each other. It is the third duplicate in three days from a name written two ways. |
| 2026-12-19 | **A place is one name however a headline names it (`47b95cb`), and a crawl or headline refused for its length is told what to cut it to (`5fc835c`).** `worldstate/places.txt` lists 213 places by the 488 names headlines give them (the country, its adjective, its people, other names in use); `Places.named` reads a headline against it, in the casing the file writes, the longer name first, a plural as its singular. `EntityExtractor.ofHeadline` adds the ids to what it reads, and only `StoryAttach` uses it: the story check and the clusterer read as before, so a draft's "Kyrgyz" is still not grounded by "Kyrgyzstan". 420 tests and seven rule breaks each seen to fail; on a copy of production's state three held clusters would now be put to the judge and nothing else changes. The two Cuba stories stand: nothing folds one story into another, and how that should be decided is the owner's to say. The second commit gives a crawl and a headline over 90 characters the mark the summary has ("Cut it to 81 or fewer"); both limits are unchanged; 421 tests and four rule breaks. |
| 2026-12-19 | **A second story from a cluster that shared no name, and DEV-27 (`10731d3`; read at 09:45 UTC).** Production's first run on the place table (08:57 UTC) was clean and its three joins, each by the judge, are the same event by their headlines. The same run wrote "AI-driven cyberattacks hit unemployment systems in 17+ US states" from a cluster at 0.83 to the story "Cyberattacks disrupt unemployment systems in over two dozen US states": the cluster's one name was "Cyberattack", the story's "Cyberattacks", so the judge was shown only a farther story. Third case in three days, so the rule changes (DEV-27): at the clusterer's own 0.82 a story is a candidate with or without a shared name, and with none in common only the fast model's answer joins it. Under 0.82 a shared name is still required: three of the ten clusters in that band are another thing of the same kind. 423 tests, three rule breaks; no decision changes in today's backlog. Production has 117 stories; three pairs of them are one event (the Nigeria grid, the Cuba sanctions, the unemployment cyberattacks), and nothing folds two stories into one. |
| 2026-12-19 | **Production's day, the writer's model refusing, and F-04 (read at 20:30 UTC; `b9e6343`).** Seven runs since 10:27 UTC, every job OK; 283 of the day's 600 requests; 120 stories (three new, among them "Delhi Assembly passes resolution congratulating Narendra Modi on trade deals", a local act of no wider consequence that gate v4 passed); story prompt v3 at 51 of 190. Six joins, each the same event and each sharing a place; none yet under DEV-27. Of nine merges read one is wrong (two cyber incidents "of the same wave"). **Since 17:21 UTC the writer's model has refused all seven of its requests** (its provider answers 400, "DEGRADED function cannot be invoked"); the fast model behind it wrote two stories and had three answers cut off. The public list still shows the model, so it is an outage and not a withdrawal; nothing is changed. **F-04:** those refusals carry the account's id, and the engine kept it in the request notes of the public state file since 16 Dec (16 notes in production, 19 on staging). An identifier, not a key. Notes are now kept without it and stored ones are cleaned at a run's start; three snapshots on each data release still hold it until they age out, which is put to the owner. |
| 2026-12-19 | **F-04 confirmed in both live state files (21:34 UTC).** Production's run of 21:08 UTC and staging's run on `b9e6343` cleaned their stored notes at their start: neither file's bytes hold an account id, no note keeps a value for the field, and refusals made in those runs were stored without it. The three snapshots of 17 to 19 Dec on each data release are unchanged and wait for the owner's word. |
| 2026-12-19 | **U-22: the six snapshots that hold the account's id are left to expire** (the owner, 22:55 UTC). Nothing is deleted or rewritten; the last of them ages out on 2 Jan 2027. F-04 is closed: notes are kept without the id, both live state files are clean, and later snapshots are made from a clean state. |
| 2026-12-19 | **U-23: duplicate stories are folded on the judge's word** (the owner, about 23:00 UTC), chosen over "Only by my hand". Built as DEV-28, for staging first. |
| 2026-12-19 | **Two stories of one event are folded into one, on staging (DEV-28, `e28f3db`).** Migration V13 (`story_fold`, `story_apart`), `StoryFold` and the `fold` job after the story job. Measured on production's 119 stories of the attach window: 17 pairs stand at 0.70 or more by their own headlines, eight of them plainly one event told twice; by the articles they rest on, one event's two tellings stand as low as 0.36 and a deal's follow-ups as high as 0.85, so the headline is the measure. Fifteen of the 17 are asked (one pair is linked as a follow-up, one has only one story resting on the act). The attach judge decides, the story with more sources stands, the folded one is kept whole and read nowhere, and `pipeline.story_unfold` takes a fold apart. 445 tests, 39 rule breaks each seen to fail, and dry runs on copies of both real state files: every fold sound, and all of them taken apart again row for row. Production's switch is off until staging's first folds are read. Of production's fifteen pairs two are among the 36 stories the phone shows now (the Cuba sanctions and the Census figures); the others are older than its 72 hours. |
| 2026-12-20 | **Staging's first folds, and production's switch (`337f46d`).** Staging's run of 00:01 UTC on `e28f3db` found seven pairs and asked five, in 45 seconds. Four folds: two of the three stories headed "US population growth slows to record low" into the third (31 sources now); "India signs trade deals with US, Canada and EU", written in that same run, into "India signs three trade deals with EU, US, Canada" before it was ever published; and "Canada and India reach trade deal" into "Canada and India conclude CEPA negotiations, agree tariff cuts". One "different": the story of the three deals beside the India–EU signing alone. Each was read by its two headlines and the judge's reason, and all five answers are right. No Unconfirmed mark changed, the folded stories' rows and own sources are as they were, their clusters belong to the survivors, and the published stories hold each event once. **Not tested there:** the pair that most needed a "different" (two different trade deals, 151 and 184 sources) was not asked, because the first of them had left the seven-day window by then. Production's profile has the switch from its next run (about 02:15 UTC); its newest state holds the same 15 pairs. 445 tests, three rule breaks each seen to fail, and the job on a copy of production's newest state under its own profile. |
| 2026-12-20 | **Production's first folds (its run of 01:15 UTC, read at 02:10).** The fold job found 15 pairs and asked six, in 52 seconds. Four folds, each plainly one event told twice, each read by its two headlines and the judge's reason: "Japanese city appeals ruling recognising overseas same-sex marriage" into "Japan city appeals ruling on overseas same-sex marriage"; "US expands sanctions on Cuban financial, manufacturing, energy entities" into "US imposes new sanctions on Cuban…" (8 sources now); "AI-driven cyberattacks hit unemployment systems in 17+ US states" into "Cyberattacks disrupt unemployment systems in over two dozen US states" (45); and "India-US interim trade deal signed, $500 billion target set for 2030" into "India and US sign interim trade agreement targeting $500 billion by 2030" (204). One "different": "India-Canada tariff cuts lift textile and footwear shares" beside "Textiles and auto parts seen as top gainers from India-Canada tariff cuts" (shares that rose, beside an analysis of who stands to gain), which is a fair reading. One unanswered: on the two India–EU stories the judge's provider answered 502 twice and the model behind it is still refusing, so nothing was settled, the pair waits for the next run, and the three pairs behind it were asked all the same. No Unconfirmed mark changed, the folded stories' rows are untouched, and the published stories hold none of them: the Cuba sanctions show once. Nine pairs wait, the two Census stories among them (the tenth held a story that has since been folded). |
| 2026-12-20 | **Production's fifteen pairs are settled: ten folds, four kept apart, one moot (read at 08:30 UTC).** Its runs of 02:37 and 03:43 UTC asked the other nine. Six more folds: the two India–EU signing stories (the question the provider had not answered at 01:31); the two Census stories; the two "Four states sue…" stories, where the judge noted that the folded story's own headline is the lawsuit and its sources' headlines are another report; the two Nigeria grid stories; "AI cyberattacks disrupt state services across more than two dozen states" into the unemployment-systems story (52 sources now); and "Iran launches operations to break US naval blockade…" into "Iran orders forces to challenge US naval blockade". Each fold was read against both stories' own summaries where the headlines left doubt: the two Iran stories report the same statement by the same official, and the state-services story opens with the unemployment systems. Three more "different": the Nvidia tracking bill beside Nvidia's suspension of shipments; "India-US trade deal in final stages, signing may take months" beside the signing; and that story beside "India, US may announce substantial completion…". So the judge keeps a lead-up and its outcome apart as stories, and both stay. Since 04:50 UTC four runs have found no pair. 18 requests in all. The published stories hold none of the ten folded ones, and on the phone's 72 hours the Cuba sanctions and the Census figures each show once. 114 of 124 stories stand. |
| 2026-12-20 | **The split check after three days of merging in production (U-11 point 6, DEV-15).** `tools/worldstate/split_check.py` on production's state of 07:57 UTC (6,941 clusters), the same seed and three neighbours as on 16 Dec. Read by headlines, 12 of 100 sampled clusters are a fragment of an event that another cluster reports (four of them close calls), against 41 of 100 on staging's state of 16 Dec before merging (about ten close). 65 of the sample were first seen before 17 Dec, when production began merging, and 11 of the 12 fragments are among those: most were out of the 72-hour window by then, two have a story, and for some the judge was asked and said "different". Of the 35 first seen since, one is a fragment: a bank's data breach beside a report of two banks' breaches, which the judge had called "different". Without reading, a neighbour stands at 0.82 or more for 6 of 100 (6 before), at 0.75 for 15 (20) and at 0.55 for 72 (68). So for news that has arrived since merging runs, about one cluster in 35 still splits an event, where four in ten did. The sample of 35 is small, and the week of 16 Dec was high for an ordinary week. What is left is mostly the judge's caution: Canada's warning on cyberattacks stands in two clusters (19 and 43 articles) because "the headlines span different dates". The night besides: 11 runs since 21:27 UTC, no failed job, 99 of the day's 600 requests by 07:57; two stories written, both by the fast model, since the writer's own model has refused every request since 17:21 UTC on 19 Dec; three clusters joined a story, each rightly; of the ten newest merges one is wrong (holiday weather in Maine with Southern California's), as the outlets show. |
| 2026-12-20 | **The merge sets for the next prompt carry each headline's outlets (`a8974b1`), and production's day (read at 20:30 UTC).** `merge-v4` and `merge-live-v4` are the third sets with pairs, labels and lead-up sides unchanged and, under each headline, the outlets it stood under, read from production's and staging's state files: 599 of 599 headlines found by title and minute (38 under several outlets) and 685 of 685 (59). They are fixed before any prompt is written; nothing reads them yet, and a row still changes only through two blind labelers and the owner's word. 446 tests, four rule breaks each seen to fail. **Production, 07:57 to 20:16 UTC:** 12 runs, no failed job, 247 of 600 requests. The fold job found no pair in any of them, so nothing new was folded or kept apart. Three stories written, all by the fast model: the writer's own model has now refused every request for 33 hours. Three clusters joined a story (a response to the UK's cyberattack finding, a second report on the measles count, Louisiana's approval of a power plan), none to a different event. Of the five newest merges none joins two places; three lump commentary on one subject. **A correction to this morning's row:** it says three clusters joined a story overnight. Two did. The count had taken a cluster that only gained articles for one that joined; joins are now read by comparing two copies of the state, which agrees with the story job's own count. One older join, made on 19 Dec, reads as doubtful: a minister's remarks on India's three trade deals stand under the story of who gains from the India–Canada tariff cuts. |
| 2026-12-21 | **The attach judge's first wrong join (read at 09:00 UTC on 21 Dec, recorded on 23 Dec: the session was cut off before it could write this row).** At 02:40 UTC on 21 Dec the attach judge was asked about a cluster of two reports on the US naval blockade of Iran ("Iran demands an immediate end to the US naval blockade…", "US naval blockade of Iran lets 122 ships pass for humanitarian aid"; closeness 0.63) and called it the same event as the story "Iran orders forces to challenge US naval blockade" of 15 Dec. It is the same standoff and another event. The first report had been recorded as a lead-up, so only the second became a source. It is a Tier 1 outlet's, and it turned the story from Unconfirmed to confirmed, though it does not report the order the story is about. It is the first join to a different event in about 165 read since 17 Dec, and nothing takes a join apart yet. That night two of the five newest merges were wrong as well: 198 reports of the Pope welcoming the holiday ceasefire merged with a report of the prisoner exchange (the gate then turned the merged cluster down), and a Bermuda paper's piece on insurers with a Minnesota paper's on two state health exchanges. |
| 2026-12-23 | **Production from 08:21 UTC on 21 Dec to 14:48 on 23 Dec (read at 16:05 on 23 Dec; no check-in ran in between).** 42 runs, no failed job; 292, 357 and 209 requests on the three days, under the 600. **The writer's own model answers again** since about 03:00 UTC on 22 Dec, after some 58 hours of refusing every request. 28 stories were written (156 in all, 144 standing). Drafts in that time: the usual model passed 17 of 92, the fast model 12 of 19 while it stood in. **The fold** was asked three times in 42 runs: "Hornsea 3 offshore wind farm starts generating electricity" was folded into the story of 18 Dec five minutes after it was written; the measles story of 9,210 cases (21 sources) was folded into "US Measles Cases Pass 9,000 as Deaths Reach 22" (62 sources), written minutes before from the same CDC count; and "India finalizes three major trade deals…" was kept apart from "India announces trade deals with US, Canada, EU and Czech Republic after Modi tour". All three read right: twelve folds so far, none wrong. **Joins:** 14, read by comparing two copies of the state, none to a different event (one cluster of 62 is itself a lump of the chip export bill with a chip theft, which is the merge judge's doing). No story's mark changed from Unconfirmed to confirmed in those two days. |
| 2026-12-23 | **Correction: the wrong join of 21 Dec was made without a question, not by the attach judge.** The row of 21 Dec above says the judge was asked and called the two events one, at a closeness of 0.63. That is wrong. The engine's own function, on the state rebuilt as it was, gives 0.823 with the names "iran" and "us" in common, which joined without a question; the 0.63 was a measure of my own, and the one question the judge answered in that job was about another cluster. The row of 23 Dec above says none of the 14 joins of those two days was to a different event. One was: a second blockade cluster joined the same story at 09:42 on 21 Dec, again without a question (0.833), while the story still told of Iran's order. I read it against the headline the story has now. In that same job the story was re-written from the three reports that had joined that day, and now reads "174 Vessels Redirected, 122 Allowed in Iran Blockade" (DEV-29). The attach judge has made no join to a different event among those read. From now on a join is read against the headline the story had then, and its closeness is taken from `StoryAttach.candidates`. |
| 2026-12-23 | **A join can be taken apart (DEV-29, `e23b630`), and the join without a question has §9.3's 72-hour window again (DEV-30, `8f8adfb`).** `pipeline.story_unjoin` takes a named cluster out of the story it joined and keeps the two apart (migration V14); it names nothing, because the story that stands under that id is now rightly about the later event. A cluster first reported more than 72 hours from a story's first report joins it only on the attach judge's answer: both clusters of 21 Dec would have been asked about, and of the 184 joins in production's state five more. 453 tests; 19 rule breaks each seen to fail. Production's data was not changed. Still the owner's: whether the smaller telling of Iran's order, folded on 20 Dec, should stand again (`pipeline.story_unfold`; tried on a copy). |
| 2026-12-23 | **Staging's runs on the join rules, and the fourth merge prompt on staging (DEV-31, `95b6519`).** Staging's run on the un-join commit (`e23b630`, 16:24 to 16:53 UTC) was clean: every job OK, migration V14 applied, `story_join_apart` empty, the state file sound. Its run on the window rule (`8f8adfb`) was still going when this row was written. Then `prompt.merge.v4` went to staging: the third merge prompt with each headline's outlets shown, six by name and the number of the rest, which count toward "different" only. Its sets are the third's pairs and labels with the outlets, fixed on 20 Dec. The first three prompts' requests are unchanged, checked against the runs kept in staging's state. 458 tests; 21 rule breaks each seen to fail. Production's judge is still the first prompt. |
| 2026-12-23 | **Staging's first runs on the window rule and under the fourth merge prompt (read at 18:45 UTC).** The run on `8f8adfb` (16:54 to 17:51) was clean. Its one join was a shipping paper's report of the EU's 22nd sanctions package to that package's story, on the judge's answer at 0.74, and it is the same event; no cluster at 0.82 arrived late, so the window has not yet turned a join into a question. The first run under `prompt.merge.v4` (`95b6519`, 17:51 to 18:44): every job OK. **22 merges, each read by headline and outlet, and all one event.** Nine pairs kept apart were read: five are one kind of thing in two places (measles in two states or two counties), and for one of them the judge's reason names the place it read from the outlet ("Carroll County (Indiana, per wlfi.com)"); one is probably one event kept apart (wild hogs in a Florida neighbourhood, from a local outlet and an international one). Golden so far: 54 of `merge-v4`'s 149 pairs, no wrong "same", and three "different" where the label says same; the third prompt had said "different" to the same three and to one more, which the fourth gets right (1.00 and 0.94 against 1.00 and 0.92 on these 54). 3 of its 18 requests came back empty and were asked again; 31 of the third's 220 did. The golden run answers about 54 pairs in its twenty minutes, so the sets need about five more runs; a staging run can be started by hand, and one was at 18:47. Production's first run on today's code had not finished. |
| 2026-12-23 | **Production's first run on the join rules (17:50 to 18:56 UTC, read at 19:50).** Migration V14 applied, every job OK, the state file sound. Its merge judge still asks under `prompt.merge.v1` (23 merges). One join: the BBC's report of Nigeria's sanctions over terror financing joined that story on the judge's answer (0.80 by the engine's measure on the state rebuilt, 24 hours apart) and confirmed it. It is the same event, read against the headline the story had before the run. No cluster at 0.82 arrived late, so the window has not yet turned a join into a question in either place. **The run took 64 minutes, because the writer's own model has slowed.** Until about 11:00 UTC a draft took one to three minutes; since 12:00 it has taken 15 to 27. The story job gets one draft and its retry into its 25 minutes, and production has written 4 stories today against 14 yesterday. The transport's 60-second limit ends when a response's headers arrive, and the service sends those at once, so nothing bounds a request that is answered slowly. |
| 2026-12-23 | **A model request has ten minutes for its whole answer (DEV-32, `29e786a`).** The writer's own model has taken 15 to 27 minutes a draft since noon, and nothing ended such a request: the transport's timeout is met when the headers arrive. Now a request past ten minutes counts as one without an answer, the next model of the chain is asked, and the slow one is asked last for the rest of that job. On a copy of production's state, behind a writer's model that takes 20 minutes, the story job took 18 minutes for five requests where it had taken 40 for two. 464 tests; six rule breaks each seen to fail. The models and their order are not changed. |
| 2026-12-23 | **Staging's second run under the fourth merge prompt (started by hand, 18:49 to 20:07 UTC).** Every job OK. 11 merges, each read by headline and outlet, and all one event: 33 of 33 so far. Seven pairs kept apart: two are one kind of thing in two places (the minimum wage rising in Michigan and in Minnesota; storm forecasts from two local stations, where the judge's reason is that each headline "most likely concerns its own region"), and one is a "same" whose lead-up side the facts refused (DEV-22). The storm pair may be one weather system kept apart. Golden: 108 of `merge-v4`'s 149 pairs, 1.00 and 0.94; on the same 108 the third prompt stands at 1.00 and 0.92. The two answers that differ (p040, p074) are both pairs the fourth gets right and the third missed; the six it misses, the third missed too. The story job of that run took 29 minutes for two drafts, as production's did: this run was still on the engine without the request limit. |
| 2026-12-23 | **Staging's first run with the request limit, and the fourth merge prompt's first set answered (`29e786a`, 20:10 to 21:19 UTC, read at 21:20).** Every job OK. **The limit worked on the real service:** the writer's own model was ended at ten minutes (`NO_ANSWER`, "OpenRouter did not answer (SlowAnswer)."), the second model then answered three drafts in two to four minutes each, all three passed the checks at the first draft, and the story job took 18 minutes and settled its seven waiting clusters, where the two runs before it took 29 minutes for two drafts each. **Merges under `prompt.merge.v4`:** nine, each read by headline and outlet: eight one event, one doubtful (two blog posts on Trump's threat to Cuba with a radio station's piece on it). That makes 42 so far: 41 one event, one doubtful, none wrong. **`merge-v4` is answered, all 149 pairs: 1.00 and 0.95** (no wrong "same", six missed), where the third prompt stands at 0.99 and 0.93 on the same pairs (one wrong "same", eight missed). The three answers that differ are all the fourth's gain: p040 and p074, which it rightly calls one event, and p156, the third's one wrong "same". `merge-live-v4`: 48 of 176 so far, 1.00 and 0.91 for both prompts; the fourth gains L001 and loses L067. Production's first run with the limit started at 20:51 and had not finished. |
| 2026-12-23 | **Production's first run with the request limit (20:51 to 21:41 UTC, read at 22:00).** Every job OK, the state file sound, the merge judge still the first prompt (22 merges), no join. In the story job the writer's own model was ended at ten minutes (`NO_ANSWER`, "OpenRouter did not answer (SlowAnswer)."); the second model then answered a draft in under three minutes, came back empty once at the token cap and was asked again with less thought (DEV-16), and answered that one too. Two stories were written, both Unconfirmed ("EPA to shut down public archive of environmental records"; "Kenya signs tougher anti-doping law ahead of WADA deadline"), three lone reports were held, and all five waiting clusters were settled in 20 minutes. The four story jobs before it took 31 to 44 minutes and wrote two stories between them. The engine's part of the run took 48 minutes against 64 and 59. The writer's own model is still slow. |
| 2026-12-24 | **U-24: the smaller Iran story of 15 Dec stays folded** (the owner, about 06:00 UTC). Nothing is taken apart. The owner also asked when the app is next updated. Nothing in the app had changed since build 2262 of 13 Dec: none of the 156 commits since touch it, and what they change reaches the phone as data. The next app update that World State brings is Phase 3, the Live Ticker; Phase 2 is not closed, because §21.2's three sets for the stories (plot role, world system, magnitude: 100 stories each, corrected by the owner) do not exist yet. The phone's own reports showed a fault of the app itself, which is fixed and is the next build (`docs/history/2026-12-24-on-stop-writes.md`). |
| 2026-12-24 | **Production's night, staging's fourth run under the fourth merge prompt, and a writer on trial (read at 07:50 UTC).** **Production:** six runs from 22:38 UTC on 23 Dec to 06:10 on 24 Dec, every job OK; a run took 29 to 60 minutes and its story job 5 to 33. The stories' own model, Nemotron Ultra, last answered at 19:55 UTC on 23 Dec. One request was then ended at ten minutes (DEV-32), and from 23:05 it answers 404 at its provider ("Function ... not found"), once a run, as it did on 21 Dec. OpenRouter's catalogue still lists it. The fast model wrote all eight stories of the night: of its 24 askings 8 passed, 5 were refused by the checks and 11 were cut off at the 16,000-token cap. They are "Serbia student movement nominates Soskic as prime minister", "Drone attacks hit oil tankers near Basra, Iraq halts exports", "Uganda breaks ground on first foot-and-mouth vaccine plant", "Poland builds 700 km defense zone on Kaliningrad border", "Australia attributes cyberattacks to offshore criminal syndicates", "Trump signs SNAP fraud executive order alongside farm bill", "Christmas ceasefire between Russia and Ukraine takes effect" and "Trump signs new five-year farm bill into law". The spot-check on the ten stories that model has written since 20:51 UTC on 23 Dec: 105 numbers, every one in the pages its writer read (27 pages asked for once; one answered 403 and was left alone). Four joins, each the same event against the headline its story had then; two came 100 and 149 hours after their stories' first reports, where DEV-30 has the judge asked. 79 merges under the first prompt: of the newest five, four are one event and one is doubtful (a Virginia station's weather alert with alerts from Maryland and Georgia). No fold question. 325 requests on 23 Dec, and 95 on 24 Dec by 06:10. **Staging** (run by hand on `93f6ed0`, 06:37 to 07:43 UTC, every job OK): 20 merges under `prompt.merge.v4`, 18 one event and 2 doubtful (both put a ransomware group's claim against Apple with Apple's security fix for an attack on its users). Of the 13 pairs kept apart, two of the eight read are probably one event (an OpenAI experiment shut down; a data-centre lawsuit in Yukon, Oklahoma). Under the fourth prompt so far: 62 merges, 59 one event, 3 doubtful, none wrong. `merge-live-v4` stands at 96 of 176: precision 1.00 and recall 0.90 (81 right, none wrong, 9 missed), where the third prompt on the same 96 has 1.00 and 0.91; they differ on L001 (the fourth right) and on L067 and L071 (the third right). **A writer on trial (DEV-16).** With Ultra gone each tier has one model that answers, not two. Staging now asks `z-ai/glm-5.3:free` first for stories (`staging.json`), with the fast model and Ultra behind it; the gate and the judges still ask the fast model first, the golden sets are answered only by the model they are named for, and production keeps `owner.json`. `ConfigTest.stagingTriesAWriterAndProductionKeepsTheOwnersModels` pins both profiles (464 tests; two rule breaks seen to fail). On 16 Dec GLM-5.3 answered 429 on every try of a run. Production's models move on the owner's word. |
| 2026-12-24 | **U-25, and the audit of Phases 0 to 2 (`AUDIT-phases-0-2.md`).** Of the 415 requirements, Phase 0's digests put 107 in Phases 1 and 2, and G-01 to G-10 hold everywhere: 117 rows. Read against the engine, its tests, the app and this file: 77 done, 14 met by a recorded deviation, 15 partly, 8 open, 3 the owner's. What the reading found that no record had named: there is no urgent path and no decision to leave it out (PIP-38, EC-10); nothing holds a story that rests on media of uncertain origin (ETH-09); the gate's pass rate has no chart and no three-day alert (PIP-11); the console shows a held story's reasons but not its sources or its draft (PIP-34); GDELT's and OpenRouter's terms were never recorded (SRC-11); no restore drill is on record for either phase (ARC-20); no test runs the whole pipeline on fixtures (TST-06, TST-09); most tests name no requirement (TST-10: 81 of the 117 IDs are named in none); O-04's sources in other languages were never built or deferred (EC-29); and the owner was never asked to review the tier list (ETH-08). Phase 2's done-when is not met while the three story test sets are missing. |
| 2026-12-24 | **Two of the audit's items closed (A8, A9).** **The restore drill for Phase 2 (ARC-20):** production's dated copy of 24 Dec (`worldstate-2026-12-24.db.gz`, 32,315,477 bytes, saved at 01:23 UTC) was downloaded and opened by the engine's own store. SQLite's integrity check answered ok, no foreign key was broken, the schema was at version 14, the engine's newest, and a run would have had no step to apply. The payload builders ran on it: 22 stories in the ticker's window, 752 clusters, 265 open review tasks; it holds 31,777 articles, 9,682 clusters, 163 stories and 1,900 job runs, the newest of 01:23 UTC. It holds no account id. The copy was deleted after the drill. No drill was recorded for Phase 1. **The terms (SRC-11, G-07):** F-05 records GDELT's and OpenRouter's as read today. GDELT asks only for the credit the app already shows. OpenRouter leaves each provider its own data practices, so what the writer is sent may be logged or trained on unless the owner's account setting forbids it (B7). The Guardian's terms page refused the request again. |
| 2026-12-24 | **Four more of the audit's items closed in the engine (A1, A2, A6, A7).** **A7 (TAX-22):** a place's country has to be one of ISO 3166-1's codes, not any two capital letters. Of the 338 places in production's 167 stories one was not: "EU". A draft with such a place is refused and told what to write; on the retry the place is left out and the story keeps the rest. That extends DEV-19 from the quote and the cover line to a place: a tag is lost, never a fact. **A6 (ARC-04, G-05):** each job's time limit is read from configuration (`jobs.<job>.timeout_minutes`). The owner's file holds the table with the values the code already used, so nothing changed that day. A name that is no job, a second key for the story job's minutes, or a limit outside 1 to 45 minutes is refused when the file is read. **A2 (TST-06, TST-07, TST-09):** `EndToEndTest` runs the `run` command under production's profile on fixtures: one of GDELT's files with one event from three outlets, their pages, and recorded answers of the gate and the writer. The story is published with its three sources; the same articles arriving again add no row and no request; a story costs US$0 and two model requests, and the test fails at any cost or above 2.5 requests. **A1 (TST-10, TST-11):** `requirements-phases-0-2.json` in the test suite is the index of the 117 rows. `RequirementsTest` holds it: a row can name only a test that exists, and has to say which item, phase or decision it rests on. `AUDIT-phases-0-2.md` is now written from it by `tools/worldstate/render_audit.py`. The test's first run found two rows of the audit that named no item, and one open item no row pointed at (B8 was added). Checked: 472 tests on the working tree and on an export of the commit; nine rule breaks seen to fail on a copy that was restored byte for byte. The audit now stands at 84 rows done, 15 by deviation, 12 partly, 3 open (the urgent path; media of uncertain origin) and 3 the owner's. |
| 2026-12-24 | **The writer trial's first candidate, and both of the owner's models down (read at 09:00 UTC).** **Staging's run of 07:59 to 08:44 UTC** (`3dd34f8`, every job OK): `z-ai/glm-5.3:free` answered 429 ("temporarily rate-limited upstream") on all seven of its requests, three for stories and four for the attach judge, as it had through a whole run on 16 Dec. The fast model wrote the run's one story. From about 08:39 the fast model gave no answer either (no response within the minute): two story requests, four attach questions and two golden requests. 22 merges under `prompt.merge.v4`: 20 one event, 2 doubtful (a Christmas Eve storm forecast for Philadelphia with forecasts for Long Island and the Berkshires; a storm across the United States with a forecast for Ontario), none wrong. Under the fourth prompt so far: 84 merges, 79 one event, 5 doubtful, none wrong. `merge-live-v4` stayed at 96 of 176, its requests unanswered. **Production:** the run of 07:08 to 07:46 UTC was whole and wrote three stories. The run of 08:43 lasted five minutes: Nemotron Ultra answered 404 twice and Nemotron 3.5 Super VL gave no answer four times, so it gated nothing and wrote nothing. Both of the owner's models are NVIDIA's, and each stands behind the other, which is no help when their provider stops. **OpenRouter's public listing at 09:00 UTC** (which needs no key): Super VL at status -5 with 60% uptime over the half hour, Ultra at -5 with 0%; `particle-ai/particle-1:free` and `recursive/flint-v1.1:free` at 0 with 100%, both with JSON output and reasoning effort; GLM-5.3 at 0 with 100%, though it refuses this account; INTELLECT-4 at -2 with 79%. **The trial now (DEV-16):** staging asks Particle-1 first for stories, and Flint 1.1 stands last in every chain in Ultra's place: two models of two other providers (`staging.json`). `ConfigTest.stagingTriesAWriterAndProductionKeepsTheOwnersModels` pins both profiles again (472 tests; three rule breaks seen to fail). Production keeps `owner.json` until the owner's word, and does no model work while NVIDIA's two are down. |
| 2026-12-24 | **U-26: the two labelers are approved, and go last** (the owner, about 09:15 UTC). The order of what Phases 0 to 2 still owe is fixed in U-26's row: Phase 1's leftovers first, then Phase 2's engineering, then Phase 2's questions, then the story test sets, then the done-when and the demo. Phase 1's four leftovers were put to the owner the same hour. |
| 2026-12-24 | **U-27: Phase 1's four leftovers are settled** (the owner, about 09:25 UTC): the Guardian's API stays off, the tier list is approved as it stands, a story is re-written only when the act arrives, and staging keeps the shared key. With that Phase 1 has nothing open. Next in U-26's order is Phase 2's engineering, the urgent path first. |
| 2026-12-24 | **The urgent path (A4, DEV-33), and what U-27 settles in the audit.** A cluster the gate passes with HIGH confidence as looking TECTONIC, with a Tier 1 or primary report of the act, is now written first in its run, before the re-writes and before every other cluster: §9.11's rule as far as an hourly run has one. Of production's 401 passed clusters 23 were urgent by it, and one of them had waited 477 minutes for the writer. Checked: 476 tests on the working tree and on an export of the commit; eight rule breaks seen to fail on a copy restored byte for byte; the shipped function on production's state (23, as counted by hand); the story job on five copies of production's state behind a model that does not answer (none had an urgent cluster waiting, and the queue's own order was unchanged). With U-27 and this, the audit stands at 87 rows done, 20 by deviation, 8 partly, 1 open (media of uncertain origin) and 1 the owner's (other languages); the tier list's note in `owner.json` says it is reviewed. |
| 2026-12-24 | **The media hold (A5, DEV-34): `prompt.story.v4` on staging.** §18.3 holds a story whose central evidence is an image, audio or video of uncertain origin unless a Tier 1 outlet or primary source has verified it. The fourth story prompt asks the writer whether the story rests on such evidence and which SOURCE says it was verified, in which words; the engine holds the story unless that SOURCE is a Tier 1 outlet's or a primary source's and its own words say so. The writer is never told the rule, and what a first draft said of it the retry cannot take back. Measured first: none of production's 170 stories rests on such evidence. Checked: 485 tests on the working tree and on an export of the commit; thirteen rule breaks seen to fail on a copy restored byte for byte, and the quote's check, whose reading the new check shares, still fails its own test when broken. Staging writes with it from this push; production stays on the third prompt until the owner's word (B9). What cannot be checked here is how a real model answers the question: each `central: true` on staging is to be read by hand. |
| 2026-12-24 | **The pass rate by day and a held story's sources, in the engine's payload (A3 and A10, first half).** PIP-11 and §12.8 ask for a chart of the gate's pass rate in the console and an alert when it is outside the band for three days; PIP-34 asks that a held story appear with its sources and draft. The pipeline summary in the manifest now carries the last fourteen UTC days (clusters judged, each once a day, and how many passed), the number of whole days in a row up to yesterday that the rate stood outside the band (three is the alert; today is not counted, and a day under 50 clusters ends the count), and for each held cluster its reports, the strongest tier first and at most six: outlet, tier, headline and link. The run's own gate line says ALERT after three such days. **Measured with the shipped function on production's state (08:48 UTC):** 8.2, 6.4, 8.3, 5.4, 4.3, 5.8 and 4.3% on 17 to 23 Dec (390 to 1,190 clusters a day), 5.6% so far today. Under the specification's 5 to 20% two of the seven whole days are outside (21 and 23 Dec), never three in a row; under 3 to 15% none is. Earlier in the day I had noted other daily figures (14.0, 6.8, 8.3, 4.8, 4.1, 5.6, 4.0, 5.5%), counted by hand another way; the function's are the ones to decide by. The review queue holds 269 open tasks, 245 of them single Tier 3 sources; the console shows the newest twenty, and the payload is 16 kB. Checked: 488 tests on the working tree and on an export; fourteen rule breaks seen to fail (one first try removed a condition another condition repeats, so it failed nothing; broken where the rule lives, the test fails). **Not yet:** the app draws none of it (one build, with the draft's answer), and a held story's draft is not kept or shown: everything the console reads is a public file, so whether a refused draft may stand in one is the owner's to say. |
| 2026-12-24 | **U-28: four answers** (the owner, about 10:35 UTC): no held draft is kept or shown; the pass band is 3 to 15%; sources in other languages are built now; the account's privacy setting stays. The band is in `owner.json` from this push, and a test reads it from both profiles. The console's chart, its alert line and a held story's sources are in the app from this push's build (the app half was saved unbuilt in `8c80471`). Other languages are a new item of the audit, A11, to be measured before it is designed: what GDELT's translated files hold, how many headlines a day, and what a translation costs of the day's requests. |
| 2026-12-24 | **Other languages (A11, U-28): measured before it is designed.** GDELT's translated feed (`lastupdate-translation.txt`, `<slot>.translation.gkg.csv.zip`) was sampled at eight quarter hours across 23 Dec, every three hours. **What it holds:** a mean of 2,164 web rows a quarter hour, about 208,000 a day, against about 68,000 in the English file: three times as much. Every row's headline is in its own language (Chinese, Spanish, Portuguese, Russian, German, Greek, Korean, Turkish, French, Italian and some forty more). Only GDELT's themes, names and places are in English. **So today's prefilter keeps nothing:** the keyword groups are matched on the headline, and kept 4 of 3,055 rows of one quarter hour (30 of 708 in the English file). Matched on GDELT's English themes, names and places they flag 14%: about 28,300 rows a day. **What a translation costs:** at forty headlines a request, 28,300 headlines are about 700 requests a day, more than production's whole ceiling of 600, before a single one of them is gated. Everything GDELT flags cannot be read at US$0. **What can:** the outlets the owner's tier list already names publish about 1,020 rows a day in other languages (Deutsche Welle, Euronews, Der Spiegel, the BBC), 276 of them flagged: about 7 requests a day. A list of 78 further outlets of record that I drew up to size the question (48 of them seen in the sample) publish about 11,500 rows a day, 2,860 flagged: about 70 requests a day, and by the English file's ratio about 500 more articles a day stored, a fifth more than today. **The fork is the owner's,** as the tier list is (ETH-08): the tier list's own outlets only, or a wider list of outlets of record that the owner approves. The mechanism is the same for both and is built for the tier list first, on staging. **Not measured:** how well a free model translates forty headlines at once, and how the gate and the merge judge do on translated headlines; both are part of the item. |
| 2026-12-24 | **The 10:45 UTC check-in: production gates and writes again, and I had told the owner it did not.** The fast model's silence lasted under an hour. It gave production's run of 08:43 UTC no answer, and by 09:00 it answered staging again. Production's next run (09:44 to 10:22 UTC, the first on the urgent path) merged 16 pairs, gated 90 clusters (3 passed, 13 not yet) and wrote two stories with the fast model, both from a single study each; the writer's own model still answers 404 and was asked once. No cluster was urgent. At 10:46 UTC I wrote to the owner that production was still not gating or writing. That rested on the listing of 09:00 UTC and on the run of 08:43; I had not read production's state since. The day's history file said the same and is corrected. **Production's 16 merges** (first merge prompt): 14 one event, 1 doubtful (price inspections after Türkiye's wage rise joined to the rise itself), 1 wrong (an Afghan strike on Pakistan joined to Pakistani strikes in Afghanistan: two acts, one in each direction). **Staging's run of 08:57 UTC** (#85, the last with GLM-5.3 first): GLM answered 429 to all three requests again; the fast model merged, gated and wrote one story. Its 21 merges under the fourth merge prompt: 20 one event, 1 doubtful (a city's moratorium and the lawsuit against it), none wrong. So 105 merges under that prompt so far: 99 one event, 6 doubtful, none wrong. `merge-live-v4` stands at 144 of 176. Run #87, the first with Particle-1 as writer, was still running. Runs #86, #88, #89 and #90 were cancelled while they waited, each by the next push. **The listing at 10:48 UTC:** the fast model 100% over thirty minutes, the writer's own 0%, Particle-1 and Flint 100%. **The phone** is on build 2264: it uploaded ten reports at 06:50 and 09:28 UTC. All ten carry faults that build 2262 recorded at 22:43 UTC on 23 Dec, one per store, sent five at each opening. None was recorded by build 2264, which was left once in that time. That is too little to call the fix confirmed: before it, not every leaving raised the fault. |
| 2026-12-24 | **App build #2265 published, and staging's run with the urgent path read.** Build #2265 passed its unit tests and published at 10:51 UTC: the console's chart of the pass rate, its alert line and a held story's sources are in the app, and A3 and A10 of the audit are done. **Staging's run of 10:05 to 11:00 UTC (#87), the first on the urgent path:** one cluster was urgent (a HIGH pass that looks TECTONIC, reported by a Tier 1 outlet) and was written first: "US Congress passes sweeping AI chip export restrictions on China", from the one Tier 1 report it has. Particle-1, asked first as writer, answered 429 (rate-limited upstream) to its one request, and the fast model wrote the story. So in three runs no model of another provider has given a draft: GLM-5.3 ten times 429, Particle-1 once. **The fourth merge prompt's two sets are finished:** `merge-live-v4` 176 of 176, precision 1.00 and recall 0.90 (149 right, none wrong, 17 missed); `merge-v4` 149 of 149, 1.00 and 0.95. Targets 0.95 and 0.70. With 105 live merges read (99 one event, 6 doubtful, none wrong), what production's move to it needs is the owner's word. |
| 2026-12-24 | **Other languages, slice 1 (A11, DEV-35): staging reads GDELT's translated feed for the tier list's outlets.** `ingest_gdelt_translated` keeps the rows of outlets with a tier that the keyword groups find in GDELT's English reading, puts their headlines into English with the fast model (`prompt.translate.v1`, a run's quarter hours together, forty to a request), and stores each with the headline it was made from beside it (`article_translation`, V15, which production's state gets as an empty table). A translated headline says so in every payload. The writer is given no translated report yet, and a cluster of translations alone is held until an English report joins it. Checked: 14 tests of its own in a suite of 503; 23 rule breaks seen to fail on a copy restored byte for byte; the shipped job on a real quarter hour (3,049 rows, 31 from outlets with a tier, 18 flagged, one request). What a real model makes of forty headlines is not known yet: staging's next runs are read by hand. |
| 2026-12-24 | **U-29: production's merge judge is the fourth prompt.** The owner: "Move merge judge". `production.json` names `merge_prompt: "v4"` with six pairs a request, the batch its evidence was gathered at; six requests a run, the ten-minute limit and "held acts first" stay. **Measured before the switch.** *Pace:* on staging the fourth prompt settled a mean of 25.9 pairs a run in 6.2 requests and 12.0 minutes (eight runs since noon on 23 Dec; 12 of 44 requests came back empty at the token limit), where production's first prompt settled 39.9 in 5.4 requests and 9.4 minutes (59 at best). *The pairs asked once more:* on a copy of production's state of 10:22 UTC, behind a judge that calls every pair different and takes 116 seconds a request, the first run under the new profile re-opened 2,453 of the 4,783 pairs the first prompt had called different (the other clusters can no longer merge), so 3,318 pairs waited where 875 had. Their closeness: 1 at 0.9 or more, 59 at 0.8, 807 at 0.7, 1,586 at 0.6; the 875 that waited before were 44 at 0.7 and 826 at 0.6. About 100 of them touch a held act and are asked first: they took the first three runs. Over sixteen runs with nothing new arriving the judge read 513 pairs, 468 of them asked once more. A pair with a cluster the gate has not read still goes before all of these, so the fragments of today's events are not kept waiting by them. **What it means:** for a day or two most of what the judge reads beyond new events is pairs the first prompt kept apart, the closest first. Those are where its two reversed rules lived (a lead-up and its outcome; a round-up and a story in it), so some become merges now. Checked: 503 tests on the working tree and on an export; two rule breaks seen to fail (the first prompt put back; ten pairs a request). Production's first run under it is to be read merge by merge, by headline and outlet. |
| 2026-12-24 | **The 13:00 UTC check-in: the first translations, the trial writer's first draft, and production's last merges under the first prompt.** **Staging's run of 12:00 to 13:12 UTC (#92), the first to read GDELT's translated feed:** V15 applied. The job read ten quarter hours (26,542 rows), found 122 rows of outlets with a tier, had 48 flagged headlines put into English and stored the 2 whose English matched a keyword group. Both are faithful, with their number and names kept: a Chinese headline of Deutsche Welle's ("European bank cyberattacks double, public should stock up on cash") and an Arabic one of Euronews's ("Bernie Sanders opens new battle against Trump: move to stop arms deals to Israel for 7 billion dollars"). Each seeded a cluster of its own, and the gate turned both down for reasons that fit them (a trend without a consequence; a proposal, not an act). The other 46 translations were kept nowhere and could not be read; from the next run every translation is in the run's log. The job took 19 minutes, ten of them waiting on Flint, which stood last in the chain and gave no answer; it is taken out of staging. Forty headlines filled a request to 7,570 of 8,000 tokens, so a request holds twenty now. GDELT's English names for the Arabic article misspell two senators ("Jane Shaheen", "Thomas Massey"): they cannot ground a name letter for letter, which the next slice has to reckon with. **The writer on trial:** Particle-1 answered its fourth request (12:55 UTC) with a draft that passed every check at the first try, in 4,352 tokens and about a minute: "First of three Christmas ceasefires begins between Russia and Ukraine". All 8 of its numbers are in the six pages it read (spot-checked; the pages deleted). Its next request, a second later, was rate-limited again: one answer in six requests over four runs. **The fourth story prompt, two runs:** six stories from 13 answered requests (five by the fast model, one by Particle-1), three requests cut off at the cap, three drafts refused (a quote not word for word, twice; a crawl without its label; "certain"). No draft said its story rests on media of uncertain origin. **Production, from its state of 12:05 UTC:** V15 applied (an empty table) and the translated job is skipped as its profile has it. Its runs of 11:19 and 11:45 UTC gated 97 clusters (5 passed), wrote one story and joined two clusters to stories, both the same event. Their 21 merges were the last under the first prompt: 16 one event, 2 doubtful, 3 wrong (a Russian attack on Ukraine joined to a Ukrainian strike on Russia; floods in North Carolina joined to a storm cluster of Maryland and Georgia; an Iowa council's vote joined to St. Cloud's moratorium). **The phone** is on build 2265. Its 16 uploads since build 2264 all carry faults that build 2262 recorded; none was recorded by 2264 or 2265. |
| 2026-12-24 | **Other languages, slice 2 (A11, DEV-36): on staging the writer reads reports in other languages; and production's first run under the new merge prompt.** **The writer.** Staging writes with `prompt.story.v5`: v4 plus one passage on SOURCES in other languages. Under it the writer is given the reports whose headline is a translation, reads the page in its own language and writes in English. The checks read the outlet's own words: a number in its own digits and marks, a place by the English name GDELT read in the article, a person or an organization only where the page writes the name as English does, and no quote. The translated headline grounds nothing, and of GDELT's names only the places do. Measured first, which overturned the plan of the morning (GDELT's English names as the ground for names): in the newest translated quarter hour GDELT gave "Antonio Coast", "Moses Erkan" and "Andrew Carla" for three people, and no person for an article headed with Zelensky's name. The engine's own page reader, number reader and place reader were then run on twelve real pages in Russian, Portuguese, Italian, Turkish, German and Spanish (fetched once, robots.txt obeyed, deleted after): eleven gave their text, the numbers that changed were the ones written in the language's marks, and the places were the articles'. 513 tests on the tree and on an export of the commit; 17 rule breaks seen to fail. Production does not read other languages and writes with the third prompt. **Production's first run under `prompt.merge.v4` (13:03 to 13:30 UTC, U-29), from its state of 13:30.** The merge job asked 2,445 earlier "different" pairs once more (the dry run said 2,453) and put the 36 pairs of held acts first. Four requests in twelve minutes: the first batch was cut off at the token limit twice (at 8,000 tokens, then at 16,000), and two were answered. 12 pairs were settled (2 merged, 10 different); 3,341 wait. Both merges are one event, read by headline and outlet: two reports that more than half of China's population uses generative AI, and the Philippine impeachment vote with its aftermath (three Philippine outlets). The first gave a lone report its second source, and the story was written in the same run ("China's generative AI users reach 711 million, adoption at 50.6 percent"). The run gated 40 clusters (6 passed) and joined two clusters to the Christmas-ceasefire story, both the same event. |
| 2026-12-24 | **A push to the work-in-progress branch started both app builds.** At 13:53 UTC slice 2 of A11 was saved on `claude/world-state-wip` while its rule breaks ran. The commit changed only the engine, but a push is measured against the branch's last tip, which was a day old, so the two apps' changes of that day counted as changed paths. Nutrition #183 was published at 13:56 with the code of #182. LCARS #2266 was cancelled at 14:05 in its build step, before its publish step; the `latest` release still holds build 2265. The standing rule said no workflow runs on that branch. It is corrected: a push there carries the skip mark. |
| 2026-12-24 | **Staging's run on the translation fixes (13:22 to 14:24 UTC, `e752b78`), read from its log.** The translated job read one quarter hour (2,567 rows, 20 from outlets with a tier, 6 flagged) and asked once, twenty to a request, in 132 seconds: without Flint nothing waited. It logged all six translations, which is what the fix was for. **All six are faithful**, with their numbers and names: three Arabic headlines of Euronews's, two Russian ones of the BBC's and an Italian one of Euronews's. **None matched a keyword group, so none was stored.** Three are rightly left out (a newsletter's review of the year, a supermoon, a seasonal piece on flu). Three are news: Israel seizing 53 digital wallets worth over 6 million dollars, testimonies from survivors of the Rapid Support Forces' prisons in Sudan, and Hezbollah suspending its protests in Beirut for two days. An English headline in the same words would have been left out as well: the bar is the one every English headline passes, and translations pass it at the same rate (2 of 54 so far; English, about one in twenty-four). What makes it bite here is the size of the feed. A large event has many English headlines and some of them match; from the tier list's outlets an event has one. So the filter is not changed, and the width of the outlet list, which is the owner's to approve, is what decides how much other languages add. The same run: the merge job lost one batch when the fast model timed out twice, then merged 14 and kept 9 apart; the gate read 80 of 1,134 due clusters (1 passed; 4% over 24 hours, inside the 3–15% band); one story was written. |
| 2026-12-24 | **The 15:05 UTC check-in: production's second run under the new merge prompt, and the batch that stood first in every run (DEV-37).** Read from production's state of 14:52 UTC. The run of 14:28 merged three pairs: the Philippine impeachment's verdict with its aftermath (one event, Philippine outlets), two reports of attacks on bridges in the war in Ukraine (one event), and a report that the EU's deforestation rules worry small farmers with a trade paper's piece against the same rules (doubtful: the same law in the same week, but one is comment). None is wrong. One cluster joined the Christmas-ceasefire story, the same event. No story was written: the one waiting cluster joined a story. **The merge job's first request was the same six pairs as in the run before, and was cut off twice again**: the two requests carried the same 2,673 and 2,712 tokens. Each run lost eight of its twelve minutes to it and settled 12 pairs. On staging this had shown once in eleven runs, so at 13:55 I had called it a one-off; production's second run showed it is not. The fix (DEV-37, V16): such a pair is asked alone next time, and one that gets no answer alone is not asked again. 517 tests on the tree and on an export; 10 rule breaks seen to fail; six runs of the fixed job on a copy of production's state. Staging's run on the translation fixes is in the row above. Staging's first run with the writer reading other languages was still going at 15:05. |
| 2026-12-24 | **Staging's first run with the writer reading other languages (14:24 to 15:12 UTC, `3c81ac1`), read from its log and state.** The translated job read one quarter hour and logged five translations, all faithful. One was kept, a Hungarian headline of Euronews's on four tankers hitting mines in the Strait of Hormuz. Of the four not kept, one is news (Deutsche Welle in Spanish: Ukraine denounces Russian attacks despite the Christmas truce) and three are rightly left out (Bethlehem at Christmas, a press review, pictures of the supermoon). The Hungarian report seeded a cluster of its own, the gate passed it (HIGH), and the writer was given it: the first story tried from a report in another language. It was refused for seven true facts and is held (DEV-36, the last point). An English story of the same event had been written two hours earlier from Al Jazeera; the attach judge kept the two apart. The same run wrote one story from English reports under the fifth prompt, merged 16 clusters, and gated 70 of 1,162 due (6 passed; 5% over 24 hours, inside the band). Particle-1 was rate-limited again. |
| 2026-12-24 | **16:27 UTC: production's first run with the merge fix, and staging's run on it; a conclusion of 15:30 corrected.** **Production (run of 15:48 to 16:13 UTC, from its state of 16:13).** V16 applied: schema version 16, integrity ok, no foreign key broken. The merge job made six requests in eleven minutes and all six were answered. The first was the batch of six that had been cut off in both earlier runs (the same 2,673 tokens): at its third asking the judge answered it in 6,291 tokens. So the new rule has not had to act, and `cluster_pair_try` is empty. 30 pairs were settled (29 different, 1 merged), against 12 in each of the two runs before. The one merge is one event: three Minnesota outlets on the state's minimum wage rising on 1 January. One cluster joined the Christmas-ceasefire story, the same event. The gate read 60 clusters (3 passed); no story was written. **Staging (run of 15:27 to 16:26 UTC, `4b02b6e`).** V16 applied. The translated job logged eleven translations: nine faithful and two loose, both from Greek ("New Turkish completed in Varosha" for new Turkish faits accomplis; "Foreign Ministry" for the foreign minister). Two were kept. One of the two, Deutsche Welle in Indonesian on Myanmar's Christmas ceasefire, joined a cluster of English reports: the first translated report to do so. Among the nine not kept, three are news (a prisoner exchange being prepared by Russia and Ukraine; Kyiv and its allies asking Russia to extend the truce; Saxony-Anhalt's government planning a "remigration" office). The story from the Hungarian report was written and then folded into the English one (DEV-36, the last point). **Corrected:** at 15:30 I recorded, and told the owner, that such a story would seldom pass. That was said from one run. Translations read so far: 28, of which 26 faithful, 2 loose, none that says something else. |
| 2026-12-24 | **The 17:45 UTC check-in: production's second run with the merge fix.** Read from production's state of 17:45 UTC. The merge job of 17:11 made seven requests in nine minutes: one was cut off at 8,000 tokens and answered on its retry with twice the room, six were answered at once. 34 pairs were settled (32 different, 2 merged); 3,360 wait and 25 aged out. No request was left without an answer, so `cluster_pair_try` is still empty. Both merges are one event, read by headline and outlet: two Indian outlets on 50 extra days of work for drought-hit states, and a report of drone deaths at the start of the Christmas ceasefire joined to the ceasefire's own cluster. The first gave a lone report its second source, and the story was written in the same run ("India approves 50 extra work days in five drought-hit states", unconfirmed, two sources). The gate read 80 clusters (2 passed, 16 not yet). The day's requests stand at 223 of 600. Merges read under `prompt.merge.v4` in production so far: 8, of which 7 one event, 1 doubtful, none wrong. **The phone** has uploaded nothing since 11:53 UTC. Its 16 uploads since build 2264 all carry faults that build 2262 recorded; none was recorded by 2264 or 2265. **The owner** has not yet answered how an event that only non-English outlets report is to be handled; staging keeps the fifth story prompt meanwhile. |
| 2026-12-24 | **The 22:30 UTC check-in: the evening's merges under `prompt.merge.v4`, and the first use of DEV-37's rule.** Read from production's state of 22:14 UTC. Four runs since 17:46 (merge jobs at 18:43, 19:16, 20:33 and 21:51) settled 27, 17, 24 and 23 pairs and merged 34. **All 34 read by headline and outlet: none is wrong, 31 are one event and 3 are doubtful.** The three are all weather: nationwide flight delays joined to a storm cluster that holds reports from Maine and from southern California; flooding in Brunswick County, North Carolina, joined to a storm cluster headed by Baltimore's and Savannah's alerts; and two floods in south-west Georgia reported by one station. A storm is one event over many places and several days, and the clusters of this one had already grown across regions under the first prompt. Under the new prompt in production so far: 42 merges read, 38 one event, 4 doubtful, none wrong. **DEV-37 acted for the first time.** At 21:51 the last batch of the run was cut off at 8,000 tokens and again at 16,000. Its six pairs each have one failure counted (`cluster_pair_try`) and are asked alone from the next run, two a run: two reports on data-centre bans and electricity bills, one editorial in two sister papers, two on banks and AI-driven cyberattacks, two on coastal flooding (the Carolinas and California), a ceasefire appeal in Ghana beside a comment on the Christmas ceasefires, and two on India's trade deals. Stories written in those runs: three (New York's data-centre law, a solar plant in Azerbaijan, pardons in Guinea-Bissau). One cluster joined a story, the same event. The day's requests: 277 of 600. **The owner** has not answered how an event that only non-English outlets report is to be handled. The question stands. |
| 2026-12-24 | **The owner's answer on other languages (U-30, 22:34 UTC): "Wait for English".** `staging.json` names the fourth story prompt again, so no profile's writer is given a report whose headline is a translation; one test reads both real profiles for it, and it was seen to fail with staging put back on the fifth. The hold of a cluster whose reports are all translations says so in the owner's terms. The fifth prompt and what it reads stay in the engine and are used by no profile. The audit's row for EC-29 says what is built and what the deviation is; A11 stays open for production's reading of the translated feed, which is the owner's word, and for the judges' reading of translated headlines as they come. On staging under the fourth and fifth prompts so far: 29 requests, 17 answered, 11 stories; no draft was refused over the media question, and no draft has yet said that its story rests on media of uncertain origin (B9 waits for one). 517 tests, on the tree and on an export of the commit. |
| 2026-12-24 | **Staging's run on the owner's rule (22:40 to 23:41 UTC, `ab2a4b5`), read from its log and state; and a translation's digits.** The translated job read twelve quarter hours (24,985 rows, 129 from outlets with a tier, 44 flagged) in three requests and four minutes, and put 43 headlines into English from sixteen languages. **42 are faithful.** One came back as "more than ۱۵۰ defense centers in Britain": the number was left in Persian digits, and the check let it through because digits belong to no script. A translation's digits are now written as English writes them, with a test and two rule breaks seen to fail. Four were kept (Iran's foreign minister on US sanctions; the US and China extending their trade truce; NASA astronauts and a nuclear test seen from space; Ukraine proposing a two-week Christmas ceasefire). Among the 39 not kept is plain news that an English headline in the same words would also have lost: four further reports of the trade truce's extension, Spain breaking up a network suspected of financing Hamas, a Dutch court banning the sale of Meta's smart glasses. **The rule of U-30 held.** The writer was given no translated report, and the four stories written rest on English reports alone. Two translated reports joined clusters of English ones, and both are the same event: Deutsche Welle in Indonesian in the Christmas-ceasefire cluster, and Euronews in Spanish beside an English report of the trade truce. No cluster of translations alone passed the gate in this run, so the hold with the owner's reason has not yet been seen outside its test. Translations read so far: 71, of which 68 faithful and 3 with a fault of wording or digits; none says something else than its original. |
| 2026-12-25 | **The owner's word on production's reading of other languages (U-31), and the first two things done beforehand.** **Staging's run on the digit fix (23:46 UTC on 24 Dec to 00:24, `449fbfe`), read from its log and state.** 28 headlines were put into English; none holds a digit of another script. 26 are faithful. Two have a fault: a French idiom given word for word ("makes Russia laugh yellow"), and a Greek number left in its own marks, "41.000 homes without power", in a headline that was kept. Three were kept. One of them, Euronews in Hungarian on the holiday ceasefires, joined the Christmas-ceasefire cluster, the same event. The writer was given no translated report, and the three stories written rest on English reports. Translations read so far: 99, of which 94 faithful and 5 with a fault of wording, digits or number marks; none says something else than its original. **A copied number is written as English writes it.** Where a translation holds a number letter for letter as the original writes it, and the original's language writes a decimal comma, "41.000" becomes 41,000 and "3,8" becomes 3.8. Three places after a comma are left alone: they may be thousands, as Mexico writes them. **One outlet is one source, whatever its edition (DEV-38).** Measured first: nothing of the kind in production's state, Euronews under eight addresses on staging, and the BBC's two addresses both independent in two staging clusters. 520 tests on the tree and on an export of the commit; seven rule breaks seen to fail. Production is not switched yet: staging runs this first, and the switch is its own push. |
| 2026-12-25 | **Before production reads other languages: an act reported only in translation waits for English too (U-30).** Found by reading the story job's two paths against U-30 before the switch, not by a run. After a "not yet" a story rests on the reports of the act alone (U-11). Where every one of those was a translation and the lead-up had been reported in English, the job did not hold the cluster, because it asked whether the whole cluster was translations. The writer would have been asked with no report to read: two requests spent, one of the run's eight clusters used, and the cluster held for the faults of a draft made from nothing. Now the job asks it of the reports the story would rest on (`Translate.onlyTranslations` with the lead-up's reports left out), and the hold says "Every report that the act has happened is in another language. Its story is written when a report of the act in English joins it (U-30)." The same in a re-write: an opinion piece in English among an act's translated reports is no report to read, and a story that waits so is counted in the run's record (`rewrites_await_english`). That path had no test of its own; it has one now. **No state holds such a cluster.** Production has no translated report. Staging's state of 00:24 UTC holds 13, four of them in clusters with a recorded lead-up report: two of those clusters have English reports of the act (462 and 6), and two are single translated reports that the gate itself called "not yet". 522 tests on the tree and on an export of the commit; five rule breaks seen to fail. |
| 2026-12-25 | **Before production reads other languages: the BBC is one outlet wherever sources are counted (DEV-38, completed).** Found by listing every place the engine compares two addresses, before the switch. The first push made the BBC's two addresses one outlet where a cluster grows. Where a cluster joins a story, and where a story is folded into another, a story's sources are counted in SQL, and there `bbc.co.uk` and `bbc.com` were still two. With the translated feed read that would be met soon: the BBC's services in other languages publish under `bbc.com`, and a report of theirs joining a story that rests on the BBC's English report would have confirmed it. Both places now read an address as its outlet. Each test reads both directions, and each case has a store of its own: one rule break slept at first, because the story in the test already held both addresses from the join before it, and the test was mended until every break failed. 524 tests on the tree and on an export of the commit; seven rule breaks seen to fail. |
| 2026-12-25 | **Production reads other languages (U-31).** `production.json` switches `sources.gdelt.translated` on, with its note. What came first, as the owner asked, each in the rows above: staging's run on the digit fix read; one outlet is one source whatever its edition or address (DEV-38, two pushes); a copied number written as English writes it; an act reported only in translation waits for English. **Staging's runs on that groundwork, read.** The run on the first push (10:37 to 11:16 UTC): 13 headlines put into English, 12 faithful and one with a loose word order ("Reaction to decision from Moscow", for a reaction from Moscow); a Spanish "35.000" came out as 35,000; one was kept, DW in Albanian on the Christmas ceasefire, stored as `dw.com` and joined to the ceasefire's cluster as no new source beside DW's own; no story from a translated report; the state clean. The run on the last push (11:18 to 11:49 UTC): 5 headlines put into English, 4 faithful and one with an idiom given word for word ("put limit to hostilities", for putting an end to them); none kept; one story written, from English reports; the state clean. **Production's own run on the groundwork, with the feed still off** (11:14 to 11:29 UTC): every job OK and the translated job skipped; 93 articles stored, each under its own address; one cluster joined a story (the Christmas ceasefire), and its two reports, from outlets the story already had, were counted as no new source; integrity and foreign keys clean; 114 of the day's 600 requests used. Translations read so far: 117, of which 110 faithful and 7 with a fault of wording, digits or number marks; none says something else than its original. **The switch, tried first.** The job under production's profile on a copy of production's state of 10:17 UTC, with two real quarter hours: one headline asked about, from Euronews in Spanish, stored as `euronews.com`, Tier 2; the same again asked nothing and stored nothing; integrity and foreign keys clean. One test takes a report in another language from GDELT's file to the published story under production's profile: it joins the English reports' cluster, the writer is not given it, nothing is fetched from its outlet, and the story names it among its sources as "[translated from German]". 525 tests on the tree and on an export of the commit; three rule breaks seen to fail. **What it costs production:** on staging one to three requests a run, six at most, of the day's 600, and up to eight minutes of a run. The same key turns it off; what was stored stays. Production's first runs with the feed are to be read next. |
| 2026-12-25 | **The merge judge's first full day in production under the fourth prompt (U-29), read.** From 22:15 UTC on 24 Dec to 11:29 on 25 Dec: twelve runs and 92 merges, every one read by its headlines and its outlets. **87 are one event, 5 are doubtful, none is wrong.** The doubtful ones: a state minister's comment on India's trade deals, joined to the foreign minister's remarks on them; two items ahead of Fiji's referendum, the prime minister's appeal and a plan for voter education; a city's moratorium, joined to the lawsuit that followed it; one county's flooding, joined to the round-up of the national storm; and an analysis piece, joined to the statement it analyses. With the 42 read on 24 Dec that is 134 merges under this prompt in production: 125 one event, 9 doubtful, none wrong. Under the first prompt the last 21 read held 3 wrong ones. **An older wrong merge still shows.** The storm cluster for Maine (71 reports) holds four reports from Southern California. A merge under the first prompt joined them on 20 Dec, as "the same winter storm … around the Christmas holiday": the kind the fourth prompt reads outlets to prevent. Two of this day's merges added Maine's reports to that cluster, rightly. **The pairs the judge could not answer in a batch (DEV-37).** Of the six, five were answered when asked alone, each "different". The sixth, two papers' copies of one editorial a week old, left the queue unanswered, as questions do that are dropped or wait out the window. Two more batches went unanswered in the night (three pairs, then six), and their pairs were asked alone in the runs after: thirteen such askings in all, every one answered. No pair had to be given up, the table of tries is empty, and no batch has been refused since 02:05 UTC. **Pace:** 8 to 36 pairs settled a run, 26 at the middle, and about 3,350 to 3,400 waiting throughout. **The day in numbers:** 298 requests on 24 Dec of the 600 (gate 118, merge 111, story 68, fold 1) and 114 by 11:29 on 25 Dec; three stories written in the night and four clusters joined to stories, on a quiet holiday. **The phone:** no report since 11:53 UTC on 24 Dec; the published build is still #2265. |
| 2026-12-25 | **Production's first run with the translated feed, read (U-31).** 12:26 to 12:44 UTC, every job OK, on `9f937ae`. The translated job took 1 minute 55 seconds and one request: nine quarter hours read (two more had no file and the newest was not out yet), 18,939 rows, 46 from outlets with a tier, 17 flagged and put into English, 4 kept. **All 17 translations are faithful.** The four kept: DW in Croatian and in Serbian on artificial intelligence and the security of banks, DW in Ukrainian on attacks despite the ceasefire, and Euronews in Russian on a measles outbreak in Switzerland. The last is stored as `euronews.com` and joined the English cluster of the same outbreak, 16 reports with it, as a new source: the cluster holds no report of Euronews' own. The other three are clusters of their own, and the gate turned each down: two are analysis, and one reports fighting that goes on. No story was written from a translated report and none is held for want of English; the run's one story, on Florida and Ireland, rests on an English report. The published clusters file shows each of the four with its mark, "[translated from Croatian]" and so on. 128 of the day's 600 requests used; integrity and foreign keys clean. **Staging's run on the switch's commit** (11:56 to 12:37 UTC): 5 translated, 4 faithful and one that lost "each other" ("Kyiv and Moscow accused of violating Christmas agreement"); 2 kept. One of them, Euronews in Turkish on the WHO and COVID-19 vaccines, was stored as `euronews.com` and joined a cluster that holds Euronews' own English report: it counts as no new source, which is DEV-38 met by a real case. Translations read so far: 139, of which 131 faithful and 8 with a fault of wording, digits or number marks; none says something else than its original. **Also read at the 12:30 check-in:** the night's three stories and four joins. Each join is the same event: three to the story of the Christmas ceasefire, one to the ruling on the ICC sanctions. That story of the ceasefire has reports under both of the BBC's addresses, counted as one source. No merge gave a held single report its second source overnight; 249 such holds are open. One run is not a pattern: the next runs are read before the audit's row EC-29 moves. |
| 2026-12-25 | **Production writes with the fourth story prompt (U-32).** `production.json` moves `pipeline.story_prompt` to "v4", with its note. The three tests that pinned production to the third prompt now pin both profiles to the fourth. One new test runs the whole pipeline under production's profile with a writer that says the story rests on media of uncertain origin and names no source that verified it: the story is held with that reason and nothing is published. 526 tests on the tree and on an export of the commit; two rule breaks seen to fail (production put back on the third prompt, and the hold taken out). **The numbers the owner chose by, counted from `model_call` on staging's state of 12:37 UTC:** 39 requests under the fourth prompt since 11:29 UTC on 24 Dec; 21 answered, 17 usable, each a story; the four refused were refused for a quote not found word for word (three), a crawl's first words and the word "certain", none for the question on media; 9 answers were cut off and 9 requests met a busy model. No hold for media exists on staging. A draft that says its story rests on such media and names a strong source that verified it leaves no mark of its own, so how often the writer has said "yes" is not known; that it has never been held or refused over it is. The prompt took 7,642 tokens a request on average against 7,015 under the third on staging, and the answers 10,654 against 11,020. **What the move does to the queue and the pace:** nothing is read again; clusters that wait are written under the fourth prompt from the next run. **Not yet read:** production's first run under it. Phase 2's questions for the owner (step 3 of U-26's order) are now all settled. |
| 2026-12-25 | **Step 4 of U-26's order begins: the story test set's design and its hundred stories (DEV-39).** `golden/story-v1.json` holds 100 of the 113 stories that stood in production's state of 12:44 UTC and were written under the owner's gate, drawn by seed 20261225. Each case is the story's own headline, deck and summary with the headlines and links of up to eight sources; no article's text, since none is ever stored (F-02). As the writer classed them: 41 INCITING_INCIDENT, 26 ESCALATION, 21 WORLD_DETAIL, 9 FORESHADOWING, 2 TURNING_POINT, 1 FALLOUT and no REVERSAL; 87 WAVE, 11 RIPPLE, 2 TECTONIC. So a rule that called every story a WAVE would score 87% on the exact class: the score of magnitude has to be read beside that number. Those classes are kept out of the set and away from the labelers. The engine reads the file strictly and can score an answer against labels (`StoryScore`). No label exists yet: by U-26 the two labelers run last. 529 tests on the tree and on an export of the commit; six rule breaks seen to fail. Still to build before them: the run that puts each case to the deployed prompt again (TST-03). |
| 2026-12-25 | **The story set can be asked again (TST-03, DEV-39).** A new job, `golden_story`, puts each case of the set to the deployed story prompt on staging: the writer's own request, with the story's deck and summary standing where an article's text stood. It keeps the classes each answer gives (a new side table, V17), five cases a run, and one model answers: Nemotron 3.5 Super VL, which writes production's stories now. **It asks nothing yet.** The set has no labels, and a set is not put to a prompt before its labels are fixed: the job is skipped with that reason, and the run's line reads "100 stories, not labelled yet". The request and the reading of its answer are now made in one place for the story job and for this one (`StoryJob.asking`), so the set measures the request as deployed. The step up to V17 and back was tried on copies of production's and staging's newest states: 62 and 30 milliseconds, integrity ok, and the schema as it was after the way down. 536 tests on the tree and on an export of the commit; eleven rule breaks seen to fail. With this, everything of step 4 that can be done before the labelers is done. What Phases 0 to 2 still have open before them: the reading of production's next runs with the translated feed and under the fourth story prompt, which settles the audit's rows EC-29 and ETH-09. |
| 2026-12-25 | **The story set: each case is read beside the storylines of its time, and a number given to the owner is corrected.** **The storylines.** Writing the labelers' brief from §10.1 showed what the first set lacked: the specification tells an inciting incident (41 of the hundred, as written) from an escalation (26) by whether a storyline already captures the event, and a case held no storyline. The set now holds all 133 storylines of that state with the time each was opened, and each case says when the text that stands was written (six of the hundred were re-written after they were published). The same hundred stories, redrawn by the same seed: every case is as it was but for that time. The run that asks again gives the model the storylines of the case's time, as the writer had them. No label existed and no case had been asked, so nothing was lost by the change. **The correction.** The owner was told at 13:12 UTC that the writer called 87 of the hundred WAVE, so that a rule which always said WAVE would score 87% on magnitude. That counted the class each story was published with. Eleven of those stories were given levels that make them TECTONIC (breadth 3, depth 2, durability 2) and were published as WAVE by the rule that a story lacking PIP-22's corroboration is capped. By the levels the writer gave, which is what a label is compared with, 76 are WAVE, 13 TECTONIC and 11 RIPPLE. So the share to read the score of magnitude beside is nearer 76%, and what it is exactly depends on the labels, which do not exist yet. 536 tests on the tree and on an export of the commit; four rule breaks seen to fail. |
| 2026-12-25 | **Production's second run with the translated feed, and its first on the new table and the fourth story prompt (13:40 to 13:56 UTC, `f25a3cb`).** Every job OK; the state stands at version 17. The translated job took 91 seconds and one request: 12 headlines put into English, 11 faithfully, 3 kept. The one fault: an Italian headline had a slip of the keyboard ("ta cui" for "tra cui"), and the two words came through untranslated: "73 people in quarantine ta cui 9 newborns". **The first hold for want of an English report (U-30).** DW in Macedonian reported a national data centre for cyber security. It stood alone, the gate passed it, and the story job held it with no request spent: "Every report of this event is in another language. Its story is written when a report in English joins it (U-30)." The published console file shows it with its source. It read "[translated from another language]": the table of language names did not know Macedonian. It now names every language met in the feed, 49 of them, and the others that GDELT's codes give a name to. **Two editions of one outlet, in production.** Euronews in Italian on the measles outbreak in Switzerland joined the cluster that Euronews in Russian had joined an hour before, and counts as no new source (DEV-38). **No story was written in this run**, so production has made no request under the fourth story prompt yet; the audit's row ETH-09 waits for its first. 139 of the day's 600 requests used. **Staging's run on the story prompt's commit** (12:57 to 13:32 UTC): 32 headlines put into English, all faithfully; 3 kept, each joined to the Christmas ceasefire's cluster. Euronews in Portuguese counted as a new source there and Euronews in Spanish, after it, did not. Translations read so far: 183, of which 174 faithful and 9 with a fault of wording, digits or number marks; none says something else than its original. **The audit's row EC-29 is settled** as the owner's deviation (U-30): production's first two runs with the feed are read, 29 headlines, 28 faithful, 7 kept, no story written from them. 536 tests on the tree and on an export of the commit; one rule break seen to fail. |
| 2026-12-25 | **Runs read, 13:30 to 15:25 UTC.** **Staging** on `203686e` (13:31 to 14:04) and on `c67438a` (14:02 to 14:48): V17 applied; `golden_story` skipped with "story-v1 has no labels yet, and a set is not put to a prompt before its labels are fixed"; 35 and 45 headlines put into English, 77 of the 80 faithfully (one drops "historic" from Japan's military budget, one leaves an outlet's typo "ta cui" as it found it, one spells a Turkish name as the Greek edition writes it); 5 and 11 kept. **One outlet, one source, on real reports (DEV-38):** staging's story "Italy and the United Nations pilot trains refugees for Italian jobs" rests on Euronews' English report and four of its editions (German, Italian, French, Portuguese). They count as one source, the story is marked Unconfirmed, and only the English page was read. **Production** at 14:53 and 15:06 (a scheduled run started beside the chain's own, so two ran back to back): every job OK; 23 and 1 headlines put into English, 23 faithfully (the same name); 5 kept; the gate passed none of the 39 clusters it read and the story job had nothing waiting. So **the fourth story prompt has still not been asked in production**, and the audit's row ETH-09 stays open. 159 of the day's 600 requests. Translations read so far: 287, of which 274 faithful and 13 with a fault of wording, digits, number marks or a name's spelling; none says something else than its original. |
| 2026-12-25 | **The keyword groups find a truce as they find a ceasefire.** Read in staging's log: one Ukrainian headline was kept in production, where the model wrote "ceasefire", and passed over on staging, where it wrote "truce". No phrase of `pipeline.queries` found the word. **Measured** on six of GDELT's English quarter hours of 22 to 25 Dec (4,446 headlines, 149 matched): "truce" adds 24. All but one are about the Christmas truce in Ukraine or the six-month extension of the trade truce between the United States and China; the other is an essay on the truce of 1914. **What production had of that extension:** five reports from small outlets, whose headlines also say "tariffs" or "inflation", in two clusters of 3 and 4 that the gate turned down as keeping things as they were. The agencies' own headline, "US and China agree to extend their trade truce for 6 months until July", had been passed over. The Christmas truce itself was not lost: 1,585 stored headlines since 22 Dec say "ceasefire". **Changed:** `owner.json` gains the phrase under CONFLICT_SECURITY, which now has 16 (§9.2 allows 10 to 30). The list is the engine's own (PIP-02), written in Phase 1; an hour earlier the owner had been told it was the specification's, and was told of the mistake. **What it costs:** in a week with two truces in the news, 16% more headlines matched in those six files; the gate's requests a run are capped as before. `IngestTest.theKeywordGroupsFindATruceAsTheyFindACeasefire` reads both real profiles on real headlines, and fails with the phrase taken out. 537 tests. |
| 2026-12-25 | **The two story sets that need no labels, and the cost (§21.2; Phase 2's done-when, measured ahead of step 5).** On the hundred stories of `story-v1` as they stood in production's state of 15:23 UTC. **Voice:** 100 of 100 pass today's limits of length and today's rules of voice (`StorySetVoice`, in the test sources). **Grounding, by a reading apart from the engine's** (`story_spot_check.py --set`): of 278 pages 252 answered, and 224 of the 245 the writer read could be read; 916 numbers, 878 found, 3 only in a page's own data, 35 not checkable in ten stories, **none missing where every page could be read**. **Grounding, by the engine's reading of today's pages** (`StorySetGrounding`, numbers in every field and names in the summary): no story has a miss where every page could be read, ten have one where a page could not. Together eleven stories could not be checked in full from here, because a page refuses an automated reader or gave no answer; they are listed with their pages in `docs/history/2026-12-24-world-state-phases-audit.md` for anyone with a browser. Each check was seen to fail on planted faults. **Mended in the spot-check tool:** a date in a story may come from a source's own date of publication, which the writer is shown (one story written from two headlines says when each report ran, and its two days and year were called not found); the tool now looks there for a date or a year and nothing else, counts a day of the month and a figure of the same value apart, and counts a page fetched twice once. **Cost:** US$0 on all 4,025 model requests production has on record (13 to 25 Dec), every one to a model whose id ends `:free`; the busiest day had 497. **Still open of the done-when:** the three labelled sets, which wait for the labelers, who wait for ETH-09. The rule break for the truce phrase ran before the two checks were added to the test sources; they hold no rule. |
| 2026-12-25 | **Production's first story under the fourth story prompt, and the audit's row ETH-09 (read at 16:45 UTC).** **Staging** on `549e931` (15:49 to 16:29), the first run with the phrase "truce": every job OK; 32 of its 300 new headlines came in by that word alone (12% more than without it), 23 of them into the Christmas ceasefire's cluster, which has its story, and 4 into the two clusters on the trade truce's extension, which the gate still turns down as keeping things as they were; 8 headlines put into English, 7 faithfully (one keeps a Hungarian spelling of an Iranian minister's name); two stories written. **Production**, 16:19 to 16:38, on the same commit: every job OK; 11 of 141 new headlines by "truce" alone, 5 into the ceasefire's cluster. The gate passed 2 of 25. **The story job wrote "Finland shoots down Russian cruise missile in its airspace" by the urgent path (DEV-33), in one draft of three minutes under `prompt.story.v4`**: seven sources, among them Politico (Tier 1) and the New York Post (Tier 2), three pages read, not marked Unconfirmed, nothing held. Read by hand against the two pages that answer: the quote stands word for word, and five other facts and two of its three key figures are there; the third figure and two sentences rest on Politico's page, which refuses an automated reader. **One thing is said more firmly than its source says it:** Finland's president called the object "highly likely" a Russian Kh-101, with the investigation under way; the deck and summary attribute the claim to Finland without the hedge, and the headline states it flatly, as Politico's own does. No check looks for that, and the house rules do not ask for it; it is put to the owner as a passage for the next story prompt. **ETH-09 is done:** the audit stands at 88 done, 23 by a recorded deviation and 6 partly, five of those parts of later phases and the sixth the story sets' labels. CPY-03's row now says which of §17.1's rules a program checks and which are the prompt's alone. Translations read so far: 295, of which 281 faithful and 14 with a fault of wording, digits, number marks or a name's spelling. 174 of the day's 600 requests. **So nothing of Phases 0 to 2 is open but the labels, and the two labelers run (U-26).** |
| 2026-12-25 | **The two blind labelers ran (U-26; step 4 of the order).** One workflow, eight agent runs (two labelers, four batches of 25 stories each), five and a half minutes, about 1.36 million tokens. Each run's own record shows that it opened the brief and its batch and nothing else, and read every line of both. **Between the two:** the same role on 92 of 100, the same system on 97, the same class of magnitude on 91 and never more than one class apart; all three the same on 84; sixteen stories carry a split. As they labelled: INCITING_INCIDENT 61 and 60, ESCALATION 14 and 14, WORLD_DETAIL 13 and 12, FORESHADOWING 9 and 11, FALLOUT 2 and 2, TURNING_POINT 1 and 1, no REVERSAL; RIPPLE 41 and 38, WAVE 56 and 59, TECTONIC 3 and 3. **What the labels show about the brief.** The brief quotes §10.1's test for an inciting incident ("No existing storyline captures it; it opens a new trajectory") and then adds a sentence that is the engineer's and not the owner's: that an existing storyline is judged "against these, and against nothing else", meaning the storylines the app held when the story was written. More than half of the notes rest on that sentence (56 and 65 of 100). In 22 stories that both labelled INCITING_INCIDENT at least one note says the thing was already going on in the world (an Ebola outbreak in its seventh month, a blockade in place since April, returns to Afghanistan since 2023), and several say that in substance the story is an ESCALATION, or a REVERSAL of something no earlier story holds. The app began reading on 13 Dec, so for such things it has no storyline. Which reading the specification means is the owner's to say, and it is put to the owner before anything else is done with the labels. **A first look, before any correction and in counts only:** against the labels as drafted, the writer's own answers would agree on 53 to 59 roles of 100 (target 75), 77 to 79 systems (85), 53 to 62 classes exactly (70) and 99 within one class (95), whichever way the sixteen splits fall. Of the 22 stories that the reading moves, the writer called 8 an inciting incident and 14 something else, so which way the reading moves the score is open. No story's answer is shown to anyone who labels or corrects. **Also seen:** 81 of the hundred stories opened a storyline of their own (the state held 133 storylines for 183 stories), and the writer is shown the newest forty; storylines join few stories yet, and the job that keeps them is Phase 4's. The answers as the labelers gave them are kept on `claude/world-state-wip`. The set stays unlabelled, and nothing is asked of any model, until the owner has corrected them. |
| 2026-12-25 | **The third blind labeler ran under the second brief (U-33, U-34), and what it showed of the plan.** Four agent runs, four minutes, about 0.66 million tokens. Each run's own record shows that it opened the second brief and its batch and nothing else, and read every line of both. **Under the owner's ruling it called 71 of the 100 stories an ESCALATION**, 10 an INCITING_INCIDENT, 8 FORESHADOWING, 7 WORLD_DETAIL, 2 FALLOUT and 2 TURNING_POINT. Of the 57 that the first two had both called an inciting incident it kept 10 and called 46 an escalation; it moved 6 of their 11 agreed WORLD_DETAILs to ESCALATION too. It read any further step of something already going on as an escalation: another round of sanctions, a sixth month of falling inflation, a ratification, one more country in a wave of cyberattacks. That is how §10.1's own example of an escalation reads ("A third state passes a disclosure law"). **The system and the class settle by two of three everywhere:** the system by all three on 96 stories and by two on 4; the class on 83 and 17. **The role does not:** all three agree on 37; two of three on 5; on 21 the third labeler's role is named in a note of the first two; and 37 rest on the third labeler alone, because the first two read under the overruled sentence and their notes do not name its role. **The plan put to the owner as U-34 had a flaw, and it is the engineer's.** Once the test itself is ruled anew, the first two labelers' roles are no reading of it, so "two of three" has one voice under the ruling. The standing rule is two blind labelers working from the owner's words. The 37 are put to the owner: a fourth labeler over those stories under the second brief, or the owner's own check of them. `story_label_batches.py` now makes batches of chosen stories; its two batches of the 37 hold each story exactly as the full batches give it. The answers are kept on `claude/world-state-wip`. The set stays unlabelled. |
| 2026-12-25 | **The fourth blind labeler ran (U-35), and the labels are settled but for three.** Two agent runs over the 37 stories, three and a half minutes, about 0.30 million tokens. Each run's own record shows that it opened the second brief and its batch and nothing else, and read every line of both. **It gave the third labeler's role on 34 of the 37.** So the role stands on 97 stories: by all of the first three on 37, by two of three on 5, by the third labeler where a note of the first two names its role on 21, and by the two who read under the ruling on 34. The system and the class of magnitude stand on all 100 by two of three (by all three on 96 and on 83). **Three stories are the owner's to settle**, each with the third labeler against the other three: a cyberattack on Libya's government sites (INCITING_INCIDENT or ESCALATION), Eurostat's count of who used generative AI and Idaho's place in a ranking of population growth (WORLD_DETAIL or ESCALATION). **As settled, with the third labeler's role standing in for those three:** ESCALATION 71, INCITING_INCIDENT 10, FORESHADOWING 8, WORLD_DETAIL 7, FALLOUT 2, TURNING_POINT 2, no REVERSAL; WAVE 58, RIPPLE 38, TECTONIC 4; CONFLICT_SECURITY 30, LABOR_ECONOMY 18, TECH_AI 11, POWER_GOVERNANCE 10, HEALTH_BIOLOGY 9, RIGHTS_SOCIETY 8, CLIMATE_ENVIRONMENT 5, INFRASTRUCTURE_CITIES 5, INFORMATION_MEDIA 4, no SCIENCE_FRONTIERS. The four labelers' answers as they gave them, the settled draft and the owner's table are in `docs/world-state/drafts/story-labels/`; the table opens with every story at a glance and shows no model's answer. The four runs came to about 2.3 million tokens in all. The set stays unlabelled, and nothing is scored or asked, until the owner has checked the table. |
| 2026-12-25 | **The story test set's labels are the owner's (U-36), and they are in the set before anything is scored.** `story_labels.py apply` lays the owner's three answers (`drafts/story-labels/owner.json`) over the settled draft and writes one label a case into `golden/story-v1.json`: plot role, world system, and levels of breadth, depth and durability. Nothing else in a case or a storyline changed. **As labelled:** ESCALATION 68, INCITING_INCIDENT 11, WORLD_DETAIL 9, FORESHADOWING 8, FALLOUT 2, TURNING_POINT 2; WAVE 58, RIPPLE 38, TECTONIC 4; nine of the ten world systems. `GoldenStoryTest` pins the counts, the three the owner settled himself and a digest of all hundred labels, and holds the rule that an unlabelled set is put to no model on a set of its own, now that the bundled one has labels. **This commit carries the labels and nothing that scores them:** what the writer classed each story as is not bundled yet, and no model has been asked. From the next staging run the job `golden_story` puts five cases a run to the deployed story prompt. The audit's row TST-02 is done: the gate's set and the three story sets exist and are the owner's. What is left of Phase 2 is its done-when: the scores against §21.2's targets, and the demo. Five rule breaks were seen to fail. 537 tests on the tree and on an export of the commit. |
| 2026-12-25 | **The first score of the story sets: what the writer itself classed the hundred as, against the owner's labels.** `golden/story-v1-written.json` is bundled now, after the labels (`13c62fb`), and the engine's `StoryScore` reads it with no request. **Of the 100:** plot role 0.45 (target 0.75), world system 0.78 (0.85), class of magnitude 0.59 exact (0.70) and 0.99 within one class (0.95). **Three of §21.2's four targets are missed, so Phase 2's done-when is not met by what was written.** By model: Nemotron 3.5 Super VL, which writes now, 0.33, 0.73, 0.58 and 0.98 on its 52 stories; Nemotron Ultra, withdrawn on 23 Dec, 0.58, 0.83, 0.60 and 1.00 on its 48. **Beside the class mix:** a rule that called every story an ESCALATION would score 0.68 on the role, and one that called every story a WAVE 0.58 on the class; the writer is under the first and level with the second. On the system the commonest label is 0.30 of the set, so 0.78 is skill. **Where the role differs (55 stories):** the label is ESCALATION and the writer said INCITING_INCIDENT on 28 and WORLD_DETAIL on 12. The writer was never told the owner's ruling of U-33: its prompts carry §10.1's test as written, and it read "no existing storyline" as the app's own list, as the first two labelers did under the engineer's sentence. **Where the class differs (41):** the writer is a class higher on 38 (a RIPPLE called a WAVE on 27, a WAVE called TECTONIC on 10, a RIPPLE called TECTONIC on 1) and lower on 3; §14.4 tells it to "score magnitude with the rubric; do not inflate". **Where the system differs (22):** the label is CONFLICT_SECURITY and the writer said POWER_GOVERNANCE on 7, every one a story about sanctions. **What would meet the targets** is a story prompt that carries the ruling and holds the rubric closer, which is a new prompt version and so the owner's to ask for; it is put to the owner with the hedge that production's first story under the fourth prompt dropped. **Asked again:** from staging's next run `golden_story` puts five cases a run to `prompt.story.v4` on Super VL, so that prompt's own score comes over about twenty runs. `GoldenStoryTest.whatTheWriterClassedTheHundredAsFallsShortOfThreeTargets` pins the counts and the engine's three lines. Three rule breaks were seen to fail. 538 tests on the tree and on an export of the commit. |
| 2026-12-25 | **The sixth story prompt, with the owner's four rulings, is on staging (U-37, DEV-40).** `prompt.story.v6` is the fourth with one passage of four sentences in the owner's words: a story about something already going on in the world is judged by that; score the event the story reports and not the larger matter; a measure one state takes against another in a conflict belongs to CONFLICT_SECURITY; where a source says likely, suspected or alleged, the story says so too. Staging writes with it from its next run, and `golden_story` puts five cases of the story set to it each run, so its score comes over about twenty runs. Production stays on the fourth. What the fourth scores when asked again is not measured: one run's five cases at most, before staging moved. The first score stands for it, since the fourth differs from the third only by the passage on media. 539 tests on the tree and on an export of the commit; six rule breaks seen to fail. |
| 2026-12-25 | **Staging's first run that asked the story set (21:25 to 22:19 UTC, `98e85eb`), and the pace.** Every job OK; 38 requests, 288 of the day's 400. `golden_story` asked five cases under `prompt.story.v4` in 16 minutes with 7 requests. Four answered with a draft that passed every check, one of them on its retry. The fifth was cut off at the token limit on its first try and again on the retry, so it has no classes yet and is asked again. At five a run the hundred would take twenty runs and two days of staging's ceiling. **Changed on staging:** ten cases a run, and 45 minutes for the job that asks them, which is the most a job may have. Four answers say nothing yet of the fourth prompt, and that run was its only one: staging writes with the sixth from `6658dda`. Two rule breaks seen to fail. 539 tests on the tree and on an export of the commit. |
| 2026-12-26 | **The sixth story prompt's first two runs on staging, and a fault it brought (DEV-41).** Runs of 22:20 to 23:07 and 23:07 to 00:18 UTC, every job OK. `golden_story` asked 5 and then 10 cases (17 and 34 minutes, 7 and 14 requests). **Under the sixth prompt so far: 14 cases asked, 10 with classes.** Of those ten the role agrees with the owner's label on 9, where what the writer itself had classed the same ten as agrees on 5. The world system agrees on 5 (as written: 7) and the class of magnitude on 6 (as written: 4), within one class on all ten. Ten cases are no score. **The four without classes:** three were cut off at the 16,000-token limit with nothing in them, on the draft and on the retry, and one was refused twice because its role was "not a plot role". **That fault is new:** three requests of the sixth prompt's first 26, none of 1,031 under the first five. The ruling's own words spell the role "INCITING INCIDENT", as a reader sees it; the reader now takes that spelling, and a refusal says what was written (DEV-41). **The sentence on sanctions does not hold so far.** Of three stories about sanctions answered, two are still filed under POWER_GOVERNANCE: the EU's 22nd package and Nigeria's listing of a nurse and four firms. In neither does "one state" act "against another", so the sentence as worded does not reach them. The wording was the engineer's, and the owner chose it as shown; a better one is a new prompt version and the owner's word. **Cut off more often:** 9 of 26 requests under the sixth prompt, against 15 of 66 under the fourth and 32 of 179 under the third on staging. **Staging's own stories under it:** three written, read by hand. Each attributes what it reports ("according to reports", "preliminary data"), and none had a source's "likely", "suspected" or "alleged" to keep or to drop. The next run was started by hand at 00:19 UTC, since no push was waiting. 541 tests on the tree and on an export of the commit; four rule breaks seen to fail. |
| 2026-12-26 | **One draft in four is lost to the token limit, and staging tries more room (DEV-42).** Found while waiting for the story set: under the sixth prompt 9 of 26 requests were cut off at 16,000 tokens. It is not the prompt. Since the owner's writer was withdrawn on 23 Dec the fast model writes on both profiles, and of the 194 drafts asked of it, 61 first requests were cut off, the retry in the same room was cut off again 30 times in 60, and 21 of 32 retries after a refused draft were cut off too: 51 drafts lost with nothing wrong in them. The earlier trial of that model as writer (18 Dec) had counted 19 cut off in 37 and taken the 16,000 as given. It is this engine's own limit: OpenRouter gives the model 131,072. Staging now gives a first draft 24,000 and a retry 32,000; production is unchanged. 543 tests on the tree and on an export of the commit; six rule breaks seen to fail. |
| 2026-12-26 | **The sixth prompt after 30 stories, the room, and a seventh prompt (DEV-42, DEV-43).** Staging's runs of 00:19 to 01:28 and 01:28 to 02:30 UTC, every job OK. **The story set under the sixth prompt, 30 of 100 answered:** plot role 17 right, world system 20, class of magnitude 18 exact and 29 within one, against 12, 23, 15 and 29 for the writer's own classes on the same 30. Short of three targets, and the system is worse than it was. **The cause found:** the labelers were given Chapter 10's tables in full and the story prompt never was (DEV-43). Staging now writes with `prompt.story.v7`, the sixth with the chapter's own tables; the set starts again under it. **The room:** the second of the two runs was the first with 24,000 tokens for a first draft, and none of its 13 drafts was cut off; the owner's file now gives production the same (DEV-42). **Production** ran clean on the new code at 01:15 and 01:35 UTC and wrote two stories, one after a cut-off and its retry. **Staging's stories under the sixth prompt:** five written in all, read by hand; none of their sources' headlines carried a "likely", "suspected" or "alleged" to keep or to drop, so that ruling is still untested. **The pace:** with a draft finished in one request, ten cases took 29 minutes, so staging asks fifteen a run. 544 tests on the tree and on an export of the commit; ten rule breaks seen to fail. |
| 2026-12-26 | **The seventh prompt's first fifteen, and an eighth (DEV-44).** Staging's run of 02:49 to 04:09 UTC, every job OK; the story set's job asked 15 cases in 41 minutes with 18 requests and all 15 were answered. **Under the seventh prompt, 15 of 100:** plot role 8 right, world system 9, class of magnitude 11, where the sixth had 10, 7 and 10 on the same 15. The chapter's tables helped the system and the class a little and not the role: the writer still calls a story about something already going on an inciting incident (six of seven wrong roles). The labelers had been told how the owner's ruling meets the app's list and asked it of every story. `prompt.story.v8` asks the writer the same question first and checks the role against its answer. **All three sanctions stories among the 15 were filed under CONFLICT_SECURITY** under the seventh, where the sixth had one of three: with the chapter's full lists the sanctions sentence may need no new wording, and the stories still to come say. **The room:** of the run's 21 drafts one was cut off, at 24,000 tokens, and its retry with 32,000 passed. Five took more than 16,000, which the old limit would have cut off. A second run under the seventh, started at 04:13 UTC, was stopped when the eighth was ready: the eighth carries the same tables, so its answers measure them too, and the day's requests go further. 550 tests on the tree and on an export of the commit; ten rule breaks seen to fail. |
| 2026-12-26 | **The eighth prompt's first fifteen: the question moved the role (DEV-45).** Staging's run of 04:24 to 05:31 UTC, every job OK; the set's job asked 15 cases in 43 minutes with 18 requests, all 15 answered and all 15 drafts passed every check. **Under the eighth prompt, 15 of 100:** plot role 11 right, world system 11, class of magnitude 12, all 15 within one class; the seventh had 8, 9 and 11 on the same 15 and the sixth 10, 7 and 10. Two of its four wrong roles were a "no" to the question for an event its own source placed in something already going on, so the ninth prompt asks the question of the matter and not of the event alone. **The world system:** three of its four wrong systems are a government's or a court's act filed under government, where the labels file it by what the act is about; across the hundred the writer's own classes put 21 stories under POWER_GOVERNANCE and the labels 10. All three labelers wrote the same reason in their notes ("by what the law changes, and not by its being a law"). That is a reading of §10.2's "as institutions", and it is put to the owner before any prompt says it. **Production's** runs of 02:41 and 03:49 UTC were clean and neither had a draft to write (one cluster joined a story in the first, none waited in the second), so the extra room is still untested there. **Staging's pace** is lowered while the set is scored. 551 tests on the tree and on an export of the commit; seven rule breaks seen to fail. |
| 2026-12-26 | **The eighth prompt on 29 stories, and the ninth's first twelve.** Staging's runs of 05:32 to 06:34 (the eighth, 14 more cases) and 06:34 to 07:34 UTC (the ninth, 12 cases), every job OK. **Under the eighth prompt, 29 of 100:** plot role 20 right (0.69), world system 23 (0.79), class of magnitude 22 exact (0.76) and all 29 within one; the sixth had 17, 19 and 18 on the same 29, and the writer's own classes 12, 22 and 15. The class of magnitude is past both its targets on these 29; the role and the system are short of theirs (0.75, 0.85). **The role by what the label is:** an inciting incident 3 of 3, an escalation 15 of 18, a world detail 1 of 3, a foreshadowing 1 of 3, a fallout 0 of 2. What is still missed is mostly the rarer roles: of the hundred's labels 68 are escalations, and the 70 stories no wording has seen hold no fallout, five world details and five foreshadowings. **Under the ninth, 12 of 100:** role 10, system 8, class 11, where the eighth had 9, 9 and 10 on the same 12. The reworded question turned the wage rise at a "regular review" to a yes; the rate rise amid "persistent inflation" is still a no. **A draft takes longer under the question:** 16,390 tokens in the middle under the ninth against 11,756 under the sixth, three minutes a request, so the set's job fits 12 to 14 cases into its 45 minutes where it fitted 15. Two requests in 53 under the eighth and ninth were cut off, at 24,000. **Two refusals new to these prompts:** a draft kept from "inciting incident" chose FALLOUT or REVERSAL without naming the earlier story, was refused for that as §10.1 asks, and passed on its retry. **Staging's stories under the eighth and ninth:** two written, read by hand; neither's sources carried a hedge in their headlines. The next run was started by hand at 07:36 UTC. |
| 2026-12-26 | **The ninth prompt is no better, and staging goes back to the eighth.** Staging's run of 07:36 to 08:32 UTC, every job OK; the set's job asked 12 cases in 47 minutes with 16 requests. **Under the ninth, 24 of 100:** plot role 16 right (0.67), world system 17 (0.71), class of magnitude 20 (0.83), all within one; the eighth on the same 24: 18, 18 and 18. The ninth twice answered POSSIBLE TURNING POINT where the eighth never did. Staging's profile names the eighth again (DEV-45). **An hour was lost:** no notice came when that run ended, and staging stood idle from 08:32 to 09:50 UTC, when the check-in found it. Two runs are now started at a time, one waiting behind the other, and the check-in comes two hours on. 551 tests on the tree and on an export of the commit; one rule break seen to fail. |
| 2026-12-26 | **The eighth prompt on 40 stories: the role is not coming into reach.** Staging's runs of 09:50 to 10:48 (the ninth's last, 12 cases) and 10:48 to 11:53 UTC (the eighth, 11 cases from s030), every job OK. **Under the eighth, 40 of 100:** plot role 25 right (0.62), world system 33 (0.82), class of magnitude 29 exact (0.72), all 40 within one; the writer's own classes on the same 40: 17, 31 and 22. **Seen and unseen apart:** on the 30 stories read while the prompts were written, 20, 24 and 22; on the first ten after them, 5, 9 and 7, where the writer's own classes have 5, 8 and 7. Ten stories say little, and what they say is that the role is no better there. **The role by what the label is:** an escalation 20 of 27, an inciting incident 3 of 3, a world detail 1 of 5, a foreshadowing 1 of 3, a fallout 0 of 2. At those rates the hundred would come to about 0.66, against a target of 0.75. **Why escalations are still missed:** five of the seven were answered "not going on". The labelers' notes on those five give three kinds of reason: the text further down shows it (a military government already in power), the app's storylines hold the same kind of thing elsewhere (attacks on other governments' systems), or a race is plainly under way (model releases). The question as asked reaches only the first, and the labels themselves are not of one mind on the second: the owner called a cyberattack on Libya an inciting incident where the list held other such attacks. **Under the ninth, 36 of 100 in all:** role 22, system 28, class 26, and a third POSSIBLE TURNING POINT. **Production** wrote two stories at 08:39 UTC under the fourth prompt, at 12,977 and 13,783 tokens, neither near the old limit; its writer's own model still answers 404. Two runs are kept going at a time, one waiting behind the other. |
| 2026-12-26 | **The eighth prompt on 66 stories: where each score stands, and why.** Staging's runs of 11:53 to 12:50 and 12:50 to 13:47 UTC, every job OK, 26 cases between them. **Under the eighth, 66 of 100:** plot role 43 right (0.65), world system 52 (0.79), class of magnitude 50 exact (0.76), all 66 within one, and all 66 drafts passed every check. **On the 36 stories no wording has seen** (s031 on): 23, 28 and 28, where the writer's own classes have 17, 29 and 23. So the gain on the role holds where nothing was tuned (0.64 against 0.47), and so does the class (0.78 against 0.64). **The class of magnitude meets both its targets.** **The world system is one pattern:** of its 14 wrong systems, 10 are a story filed under POWER_GOVERNANCE that the labels file elsewhere (a farm law, a central bank's rate, a state's AI law, a constitutional amendment, a bank's restrictions), and no story the labels file under POWER_GOVERNANCE was filed elsewhere. Were those ten right, the system would stand at 0.94. That is the reading put to the owner on 26 Dec at 05:45 UTC, still unanswered; no prompt carries it. **The sanctions sentence needs no new wording:** all ten stories about sanctions asked so far are filed as the labels file them, the three under POWER_GOVERNANCE included. **The plot role by what the label is:** an inciting incident 7 of 7, an escalation 33 of 45, a world detail 2 of 7, a foreshadowing 1 of 5, a fallout 0 of 2; at those rates the hundred comes to 0.65. **The room (DEV-42), since it was given:** 165 drafts asked on staging, 7 cut off, and 56 took more than 16,000 tokens, which the old limit would have cut off. Two more runs were started at 13:48 UTC and take the day's requests to about 393 of 400; the last ten stories are asked after 00:00 UTC. |
| 2026-12-26 | **The eighth prompt on 83 stories: the role cannot reach its target under it, and a third writer goes on trial.** Staging's runs of 13:48 to 14:50 and 14:50 to 15:51 UTC, every job OK; nine and eight cases fitted in the job's 45 minutes, where 15 and 11 had. **Under the eighth, 83 of 100:** plot role 57 right (0.69), world system 64 (0.77), class of magnitude 65 exact (0.78), all 83 within one; 81 of the 83 drafts passed every check. The writer's own classes on the same 83: 37, 65 and 50. **On the 53 stories no wording has seen:** 37, 40 and 43 (0.70, 0.75, 0.81), where the writer's own classes have 25, 42 and 35. **What the last 17 can still change:** nothing of the verdict on the role. With 57 right of 83 the hundred ends between 57 and 74, and the target is 75. **What the role score is made of:** 68 of the hundred labels are ESCALATION since the owner's ruling U-33, so a writer that answered ESCALATION every time would have 58 of these 83 right, one more than the eighth prompt. The eighth has every inciting incident (8 of 8) and the one turning point, 43 of 58 escalations, 3 of 8 world details, 2 of 6 foreshadowings and neither fallout. It answered INCITING INCIDENT 21 times and was right 8 times; 10 of the other 13 are escalations by the labels. **Asking more than once would not help:** on the 30 stories that the sixth, eighth and ninth prompts all answered, the answer two of the three gave is right on 19 roles, 22 systems and 22 classes, where the eighth alone has 20, 24 and 22; the eighth and the ninth give the same role on 28 of 36. **The role was short before the ruling too:** the first two blind labelers, who labelled before U-33, agree with each other on 92 roles and call 61 and 60 of the hundred an inciting incident; the writer's own roles match each of them on 56, and the final labels on 45. **The world system:** 19 wrong, of which 12 are a story filed under POWER_GOVERNANCE that the labels file elsewhere (RIGHTS_SOCIETY 4, LABOR_ECONOMY 3, INFRASTRUCTURE_CITIES 2, and one each of three others) and none the other way; were those 12 right, the system would stand at 0.92. Three of the other seven are a cyberattack filed under TECH_AI or INFORMATION_MEDIA where the labels say CONFLICT_SECURITY. **The room (DEV-42) on staging since it was given:** 186 drafts asked, 8 cut off, 65 over 16,000 tokens. **Production** (state of 15:18 UTC): every job OK, 171 requests today; four stories since 08:39 under the fourth prompt, at 8,088 to 15,305 tokens, so no draft there has needed the room yet; its own writer still answers 404. A second request for each draft, as §9.7 has it, would add at most what the writer asks now, 13 to 61 requests a day, to days of 244 to 357 out of 600 (21 to 25 Dec): the allowance DEV-10 gave as its reason has room for it today. **A third writer on trial (DEV-16):** staging asks `prime-intellect/intellect-4:free` first for stories, which OpenRouter has listed as free since 19 Dec, in place of `particle-ai/particle-1:free`, which answered 8 of its 38 requests in three days and 429 to the rest (five of its six drafts passed every check, at 3,844 to 8,399 tokens). If the new one answers, the story set is put to it under the eighth prompt once the eighth's hundred are in: the role is short by judgment, and another model is the one thing not yet tried. Staging had 25 of the day's 400 requests left when this was pushed, so its run may stop at the ceiling. |
| 2026-12-26 | **The eighth prompt on 94 stories; the model on trial has not been asked yet.** Staging's run of 16:05 to 17:05 UTC on `fac5ba5`, every job OK, 20 requests, which took the day to 395 of 400. Its story job had one cluster waiting, which joined a story, so no draft was asked for and `prime-intellect/intellect-4:free` has not had a request. The story set got 11 more cases (13 requests). **Under the eighth, 94 of 100:** plot role 65 right (0.69), world system 72 (0.77), class of magnitude 71 exact (0.76), all 94 within one; 92 of the 94 drafts passed every check (one summary of 223 words; one FALLOUT that named no earlier story). The writer's own classes on the same 94: 42, 74 and 55, and 93 within one. **On the 64 stories no wording has seen:** 45, 48 and 49 (0.70, 0.75, 0.77), where the writer's own classes have 30, 51 and 40. **The six left** (s095 to s100) are four escalations and two foreshadowings by the labels, so the role ends between 65 and 71 of 100. **By the label:** an inciting incident 10 of 11, an escalation 48 of 64, a world detail 4 of 9, a foreshadowing 2 of 6, a turning point 1 of 2, a fallout 0 of 2; ESCALATION every time would have 64 of the 94. INCITING INCIDENT was answered 23 times, 10 rightly, and POSSIBLE TURNING POINT four times, once rightly. **The world system:** 22 wrong, 14 of them a story filed under POWER_GOVERNANCE that the labels file elsewhere and none the other way (0.91 were those right); four of the other eight are a cyberattack filed under TECH_AI or INFORMATION_MEDIA where the labels say CONFLICT_SECURITY. All twelve stories about sanctions are filed as the labels file them. **The room (DEV-42) on staging:** 199 drafts asked, 9 cut off, 70 over 16,000 tokens. The last six cases are asked after 00:00 UTC. Then the set is to be put to the model on trial under the same prompt, which is also where it is first asked. |
| 2026-12-27 | **The eighth prompt on the hundred: two targets met, two missed.** Staging's run of 00:05 to 00:40 UTC on `deb20bd`, every job OK, 17 requests; the last six cases took nine. **Under `prompt.story.v8`, answered by Nemotron 3.5 Super VL, all 100:** plot role 68 right (0.68; target 0.75, missed), world system 78 (0.78; target 0.85, missed), class of magnitude 76 exact (0.76; target 0.70, met) and 100 within one class (1.00; target 0.95, met). The writer's own classes of the same hundred: 45, 78, 59 and 99. **On the 70 stories no wording has seen:** 48, 54 and 54 (0.69, 0.77, 0.77), all 70 within one, where the writer's own classes have 33, 55 and 44; on the 30 read while the prompts were written, 20, 24 and 22 against 12, 23 and 15. **The role by the label:** an inciting incident 10 of 11, an escalation 50 of 68, a world detail 4 of 9, a foreshadowing 3 of 8, a turning point 1 of 2, a fallout 0 of 2. ESCALATION every time would have 68, the same. What the eighth prompt changes is where the errors lie: it answered INCITING INCIDENT 24 times (10 rightly; 11 of the other 14 are escalations by the labels) where the writer's own classes say it 41 times, and POSSIBLE TURNING POINT five times, once rightly. **The world system:** 22 wrong; 14 are a story filed under POWER_GOVERNANCE that the labels file elsewhere (RIGHTS_SOCIETY 5, LABOR_ECONOMY 3, INFRASTRUCTURE_CITIES 2, INFORMATION_MEDIA 2, CONFLICT_SECURITY 1, TECH_AI 1) and none goes the other way; were those right the system would stand at 0.92. Four of the other eight are a cyberattack filed under TECH_AI or INFORMATION_MEDIA where the labels say CONFLICT_SECURITY. All 13 stories about sanctions are filed as the labels file them. **The class:** of 24 misses, 12 call a ripple a wave and 8 a wave a ripple. **The drafts:** 98 of the 100 passed every check at the first try or the retry (one summary of 223 words, one FALLOUT that named no earlier story); the set took 120 requests, of which 6 came back empty and one drew no answer, and 41 answers took more than 16,000 tokens. **The model on trial** has still had no request: the run's two waiting clusters were held as single sources. **So the set goes to it now** (`golden.story_model_tier` is "main" on staging): under the same prompt, each model's answers under its own run, and its first request is also the first sign of whether it answers. **The pace, for the question of production's prompt:** a draft under the eighth prompt took a median of 12,998 tokens and 170 seconds on staging (116 drafts, 101 of which passed every check), where the fourth took 11,391 (36 drafts); production has written at most three stories in one run since 21 Dec, in a job whose median is 4 minutes of its 25, so the longer draft would not hold its queue. |
| 2026-12-27 | **The second model answers one request in five, so the set cannot be put to it, and staging goes back to the model that answers.** Staging's runs of 00:44 and 00:55 UTC on `c22c623`, every job OK. `prime-intellect/intellect-4:free` had five requests: one for a story, which it answered in about a minute with a draft that passed every check at the first try (8,997 tokens, where the fast model's median is 12,998), and four for the story set, each answered 429, "temporarily rate-limited upstream", so no case of the set was answered. That is Particle-1's rate (8 of 38 from 24 to 26 Dec) and better than GLM-5.3's (none of ten): every free model tried that is not NVIDIA's has been limited by its own provider most of the time, whatever this account sends. **What it means for the role.** A model that answers one request in five cannot be production's writer or its classifier, and the story-set job, which leaves a case for the next run after two refusals, would need some hundreds of runs for the hundred. Scoring it patiently, a minute between tries, would take about 500 requests and two days of staging or more, for a score production could not use as things are. So it is not done without the owner's word. **Where that leaves the plot role:** 0.68 under the eighth prompt with the one free model that answers, against a target of 0.75; wording, asking again and the other free models are each tried. What is left is the owner's to choose: a recorded deviation; the store's earlier headlines on the same matter given to the writer, so that "already going on" can be seen and not only judged (one to two days, the gain unknown); the specification's two requests (§9.7; about a day, and little gain expected, since the same model judges); or a patient trial of the limited model. **Staging is put back:** the story set's tier is "fast" again (each model's answers stay under their own run), the merge judge is asked 10 requests a run again and the gate the owner's 12 (`_pace`, lowered on 26 Dec for the days of scoring). INTELLECT-4 stays first for staging's own stories, as the writer on trial. |
| 2026-12-27 | **The owner's three answers (U-38, U-39, U-40), given at about 01:20 UTC in one dialog.** The world system: "Use that reading (Recommended)", so the tenth story prompt carries the ruling and staging scores it (DEV-47). The plot role's target: "Record a deviation (Recommended)" (DEV-46). Production's story prompt: "Only if there is nothing else that needs to be done first in the processes." That is read as U-31's answer was: what has to come first is found, done in order and said, and only then `production.json`. |
| 2026-12-27 | **Production writes with the eighth story prompt (U-39), after what had to come first.** The owner's condition was "only if there is nothing else that needs to be done first in the processes", so what a production story prompt needs before it moves was listed and done in order. **1. Staging wrote with it first:** since 04:42 UTC on 26 Dec, in the story job (four stories from four drafts, each passing every check at the first try) and on the test set. **2. Its live stories were read against their sources:** a wave of cyberattacks in France, Spain and Poland, the Ebola death toll in Congo passing 7,000, Pakistan closing Al Jazeera's bureau, and the strikes on Kyiv after the Christmas truce. Each is an ESCALATION under a world system that fits what it is about (CONFLICT_SECURITY, HEALTH_BIOLOGY, INFORMATION_MEDIA, CONFLICT_SECURITY), and each headline says what its sources' headlines say. Two summaries carry a hedge ("is believed to be", "may have violated"); no source's headline had one, so the owner's ruling on a source's hedge (U-37) is still not seen at work in a headline. Production's fourth prompt wrote the Al Jazeera closure the same afternoon as an INCITING INCIDENT; the eighth, shown the dispute and the restrictions since August, calls it an escalation, which is the owner's ruling (U-33). **3. The set was answered in full:** 0.68, 0.78, 0.76 and 1.00, against 0.45, 0.78, 0.59 and 0.99 as production wrote the same hundred. **4. The pace was measured:** a draft takes a median of 12,998 tokens and 170 seconds where the fourth took 11,391 tokens; the room for it is in production since DEV-42 (24,000 tokens, 32,000 on the retry); production has written at most three stories in one run since 21 Dec. **5. Nothing stored hangs on the prompt's name:** the story job writes it into a story's row and reads it nowhere, so stories already written stand and nothing is read again. **6. The story job was run under production's profile on a copy of production's state** (the state of 15:18 UTC on 26 Dec with its newest story taken out, so that the story's cluster waits again; a network that answers 404 for the owner's writer, as it does today, and takes 170 seconds a draft). With a draft that passes, one story was written under `prompt.story.v8` in two requests, the stories payload was built and the file had no fault; the request had 24,000 tokens of room and 27,823 characters, with the owner's rulings, Chapter 10's tests, the question of U-33 and the question on media. With a draft that says the matter was already going on and calls the story an INCITING INCIDENT, both tries were refused, no story was written and the cluster was held for the owner with that reason. **7. The tests that held production on the fourth moved** (`GateTest`, `StoryPromptTest`, `StoryMediaTest`, `StoryUnderwayTest`; the suite found the fourth of them, which the search for the prompt's name had missed), and naming the fourth again was seen to fail all four. Only then `production.json`. One setting takes it back. |
| 2026-12-27 | **The tenth story prompt, on staging (U-38, DEV-47).** `prompt.story.v10` is the eighth with the owner's ruling on the world system beside the four of U-37, in the owner's words: "Choose it by what the event changes or governs, not by the kind of body that acted." Its text was printed beside the eighth's and read: two lines of 96 differ, the count ("five" for "four") and the world system's line, where the new ruling stands first and the one on sanctions after it word for word; 84 characters more. Staging writes with it and the story set is put to it from its next run, with staging's pace lowered again for the day (`_pace`: the merge judge 2 requests a run, the gate 3). Production writes with the eighth and moves to the tenth only on the owner's word. 552 tests on the tree and on an export of the commit; eight rule breaks seen to fail. |
| 2026-12-27 | **A staging run lost to one upload, and what the upload left behind (DEV-48).** The second run under the tenth prompt (02:52 to 03:46 UTC) did its work and failed at the save: the upload of the state file got no answer in 60 seconds. Nothing was published, as designed. The upload left `worldstate.db.gz.next` on staging's state release in the state "starter": GitHub refuses that name until the file is deleted and does not show it in the release itself, so every later run would have failed at the same step. Production's two releases and staging's payloads hold no such file (read at 03:49 UTC). The engineer's session may not delete release files, so the publisher is changed to clear such a file itself: an upload refused as already there, or unanswered, is made once more after what stands under its name is deleted. The first staging run with the change is its live test. The first run under the tenth prompt (01:51 to 02:50 UTC, every job OK) had saved 14 cases of the set; the 13 of the failed run are asked again. 557 tests on the tree and on an export of the commit; four rule breaks seen to fail. |
| 2026-12-27 | **The run after the lost one saved, and what was said of the leftover is corrected.** Staging's run of 04:00 to 04:58 UTC on `23d1611`, every job OK: "State: saved worldstate.db.gz (27195976 bytes)", and the release's list of assets holds no file in the state "starter" any more. The publisher's second try did not run (its note is not in the log): the first upload was accepted. So DEV-48's "GitHub refuses every later upload of that name" is not shown: the file was removed within the hour, or does not stand in a new upload's way (corrected there). The change is kept for what it certainly does: an upload that gets no answer is made once more. **The tenth prompt's first 24 cases** (s001 to s024, all among the stories read while the prompts were written): plot role 16 right, world system 16, class of magnitude 20, all within one; the eighth on the same 24: 18, 18 and 18. The system has not moved. The tenth files two stories under POWER_GOVERNANCE that the labels file elsewhere (one of them about sanctions, which the eighth had right) and files elsewhere one that the labels file there. Twenty-four cases settle nothing: two similar prompts differ on about one role in five. Two of its 24 drafts were refused twice for numbers not in SOURCES (12 and 20; 12 and 22), where the eighth's drafts of the same two stories passed; the count is watched as the set goes on. **Production** (state of 04:27 UTC): three runs since its story prompt moved (02:01, 03:07, 04:19), every job OK and the state saved each time; the gate passed none of the 41 clusters it read, so no story has been written under the eighth prompt yet. Its two releases hold no half-uploaded file. |
| 2026-12-27 | **Production's first story under the eighth prompt has a sentence its source does not bear out. The tenth prompt at half the set.** **Production** (state of 06:11 UTC): five runs since its story prompt moved, every job OK and the state saved each time; the gate passed 1 of the 62 clusters it read, and the run of 05:24 wrote the first story under `prompt.story.v8`: "Maharashtra declared 316 of 358 talukas drought-hit" (`st-1ccd48f370d89522`; two reports, Unconfirmed; one draft, 19,540 tokens of answer, the first production draft past 16,000, so DEV-42's room has now been needed there). Read sentence by sentence against its two pages, every number and name is in them and one sentence is false: "Union Agriculture Minister Shivraj Singh Chouhan told the Lok Sabha that Maratha reservation activist Manoj Jarange-Patil began an indefinite hunger strike in Beed on December 19." The source says two things, sixteen paragraphs apart: that on 22 December the minister told the Lok Sabha the state's request for Rs 30,221 crore of drought assistance was awaiting a decision by the Centre, and that the activist began a hunger strike on 19 December. The draft joined the head of the first to the body of the second. **Not the page reader:** run on the saved page (`Fetcher.mainText`), it gives the writer both sentences whole (536 words; the run recorded 534). **No check sees it:** §9.8's checks are schema, lengths, forbidden words, numbers, names, corroboration and sensitivity, and all are built; none reads who said what. **How common** (a screen, `tools/worldstate/attribution_screen.py`, and reading by hand): production's 20 newest stories (two with no page that could be read) and staging's five under the eighth prompt: 238 sentences, 73 naming a speaker beside a verb of saying, five put up for reading. One is false (this one; the screen was seen to put it up). One is loose: a story of 26 Dec under the fourth prompt has a deputy minister say what is the newspaper's own description ("which he said is at its strongest in decades"). Three are sound. Nine of the 25 stories were also read in full, sentence by sentence: nothing else. One story in six under the eighth prompt against none in nineteen under the third and fourth is too little to say the prompt matters. The pages fetched for this are deleted. **Open, and the owner's:** the story stands as it was written. The specification's remedy is §7.5's CORRECTED, the fixed text with a dated note (HND-12), which the plan builds in Phase 7; today nothing in the engine changes a published sentence and the payload carries no note, and the order of the phases is the owner's (U-08, U-25). Asked on 27 Dec. Until it is settled, each new story's sentences that name a speaker are read against its pages at every check-in. **The tenth prompt** (`prompt.story.v10`, Super VL) has s001 to s051; the two staging runs dispatched at 05:00 UTC both saved their state. Plot role 30 (0.59), world system 41 (0.80), class of magnitude 36 (0.71), all 51 within one; the eighth on the same 51: 32, 42 and 39. On the 30 read while the prompts were written the system is right 21 times (the eighth 24); on the 21 not read, 20 (the eighth 18). What the ruling aims at did move: stories put under POWER_GOVERNANCE that the labels file elsewhere, 6 under the eighth, 2 under the tenth. But the tenth files elsewhere three stories that the labels do put under POWER_GOVERNANCE (the eighth: none in the hundred), two of them about sanctions, and of the nine sanctions stories so far it has six right where the eighth had nine. So at half the set the tenth is not better than the eighth, and differences of this size are what two similar prompts show anyway (about one role in five changes between askings). Of its 51 drafts 49 passed every check (the two refused are still s003 and s023); 65 requests, 4 empty, 24 over 16,000 tokens. Staging has used 148 of the day's 400 requests. |
| 2026-12-27 | **Production lost a run at its save, and the upload is made sturdier (DEV-49). The tenth prompt at 81 of 100. Production's second story under the eighth prompt, and reviews of the year.** **The lost run:** production's run of 07:07 UTC failed at "The state file could not be saved … (tried twice)": DEV-48's second try ran for the first time and both uploads went unanswered for 60 seconds. The next run redid the work and saved. A later try of an upload now goes out on a connection of its own, over HTTP/1.1, with 180 seconds, and there is a third try (DEV-49; 560 tests, seven rule breaks). **Production** (state of 08:45 UTC): the runs of 06:07 and 08:24 are whole, every job OK; no hold; 73 of the day's 600 requests in the engine's count, which misses the lost run's. Its second story under `prompt.story.v8`, at 08:41: "India-UK free trade deal entered into force, expanding 46 billion pounds trade" (`st-20e8ce0856445f7b`; two reports of one agency text, Unconfirmed; one draft, 15,390 tokens of answer). Read sentence by sentence against its page, every sentence stands, and the screen put nothing up. One fault of form: the summary opens with the source's dateline, "London, Dec 26:". **Reviews of the year.** Both of production's stories of 27 Dec are written from year-end reviews ("Maharashtra in 2026: …", "India-UK free trade deal implementation propels ties in 2026"); the deal took force on 15 July. The gate's definition asks that something has happened, not when, and no gate prompt speaks of looking back. Since 25 Dec 09:00 UTC the gate read 749 clusters and passed 31; of the 21 whose headlines look back on the year it turned down 19 and passed these two. Whether a review of the year is news is a ruling on the gate's definition, so it is the owner's, and it goes to the owner with the other questions. All 15 stories in the app's list at 06:11 UTC were screened for who said what: the Maharashtra sentence is the only false one; the owner has not yet answered on it, and the story stands. **The tenth prompt** has s001 to s081: plot role 55 (0.68), world system 67 (0.83), class of magnitude 61 (0.75), all 81 within one; the eighth on the same 81: 56, 62 and 64. At half the set the two were level; the thirty cases since put the tenth five ahead on the system. On the 51 cases not read while the prompts were written the system is right 46 times (0.90) against the eighth's 38 (0.75); on the 30 that were read, 21 against 24. Stories wrongly under POWER_GOVERNANCE: 12 under the eighth, 4 under the tenth. The other side is unchanged: three stories the labels put under POWER_GOVERNANCE are filed elsewhere (the eighth: none), and of ten sanctions stories the tenth has seven right, the eighth ten. For 0.85 on the hundred the tenth needs 18 of the last 19 (the eighth had 16 of them). 79 of 81 drafts passed every check; 98 requests, 4 empty, 35 over 16,000 tokens, the longest 28,393. Staging has used 191 of the day's 400 requests. |
| 2026-12-27 | **The tenth story prompt on the whole set: the world system 0.83 against the eighth's 0.78 and a target of 0.85.** Staging's run of 09:50 UTC (the first on `e41cb9b`; it saved at its first try) answered the last cases. Plot role 67, world system 83, class of magnitude 73, all 100 within one class; the eighth: 68, 78, 76, 100; as written: 45, 78, 59, 99 (DEV-47 has the table). Wrongly under POWER_GOVERNANCE: 14 under the eighth, 5 under the tenth; three stories the labels file there are filed elsewhere, and ten of 13 sanctions stories are right where the eighth had 13. Eleven stories gained and six lost: a lean, not a proof. The target is missed by two stories. **Staging's pace is back** (the merge judge 10 requests a run, the gate the owner's 12). **The audit's step 5 and Phase 2's done-when are brought up to date**: one target of §21.2 is short, the world system. **Production** (state of 09:52 UTC): its first run on `e41cb9b` (09:41) is whole, every job OK, and it saved at its first try; the gate passed 1 of 25 clusters, held as a single Tier 3 source; no new story; 83 of the day's 600 requests in the engine's count. **Put to the owner in one dialog:** the story prompt and the world system's target; reviews of the year at the gate; the false sentence in the Maharashtra story; a check for who said what. |
| 2026-12-27 | **The owner's four answers** (10:23 UTC; U-41 to U-44). Production moves to the tenth story prompt, and the world system's miss of two stories is a recorded deviation. The false sentence is corrected now, by a small correction switch built ahead of Phase 7. A check for who said what is measured as a candidate that refuses nothing. A review of the year stays news, and the gate is left as it is. The work follows in that order, each part in its own push: production's prompt after a dry run on a copy of its state; the correction, the engine first and production's one correction after staging's run with it is read; the candidate. |
| 2026-12-27 | **Production writes with the tenth story prompt (U-41, DEV-50).** What came first: the set answered in full (98 of 100 drafts passed every check); the pace measured (a draft's answer about 7 percent longer by the median, where the owner had been told "the same time" from the prompt's length alone: corrected in DEV-50); a dry run under production's profile on a copy of its state of 09:52 UTC, in which a passing draft became a story under `prompt.story.v10` and a draft that broke U-33's rule was refused twice and held; the tests that name production's prompt. What did not: staging wrote no live story with it, because its gate passed nothing while the set was scored, so production's first story under the tenth is the first to be read against its sources. The world system's miss of two stories is a recorded deviation beside the plot role's, and the audit's step 5 has only the demo left. |
| 2026-12-27 | **The correction switch is in the engine (U-42, DEV-51); no profile names a correction yet.** `pipeline.story_corrections`: a story, a text field, the words to replace, the words that replace them, a note. The new words are checked as a draft's are, against the story's sources read again; what is replaced is kept; the status becomes CORRECTED and the story stays in the payload; an event of the owner's holds the dated note. 566 tests; fifteen rule breaks seen to fail. Rehearsed on two copies of production's state of 09:52 UTC with the real pages: the Maharashtra correction was made once and found made at the next run, and a version with a number the page does not hold was refused. Production's one correction is named in a later push, after staging's run and production's own with this engine are read. |
| 2026-12-27 | **The first stories under the tenth prompt, read against their sources: a second sentence that gives a speaker what the report says in its own voice.** **Staging**'s first run with the correction engine (`602e7a1`, 10:56 to 11:24 UTC): built and tested in CI, every job OK, saved at its first try, no correction named and none made. With its pace back the gate passed two clusters and staging wrote its first two live stories under `prompt.story.v10`: a minister's speech on three trade deals, and New York's law on data centers (filed under TECH_AI, by what the law governs). Read sentence by sentence against their pages: sound. The screen put up two sentences of the first, both rightly the speaker's: the source reports one man's speech and says "he said". **Production**'s first run under the tenth prompt (10:47 to 11:24 UTC): every job OK; the gate passed 1 of 33; two stories written, in five requests (the owner's writer model 404; one answer empty at 24,000 tokens and made again with more room; one draft refused; two passed, of 17,476 and 20,342 tokens). (1) "Tamil Nadu declared 24 districts drought-hit, earmarked 1,000 crore rupees relief" (`st-3d92f3a22a4883ba`): every sentence stands; one is loose ("urged inclusion" where the source has an official "expressed confidence" of it). (2) "Bengal sweep, women's quota law and trade deals mark Modi's 2026" (`st-4c1ac345dbd55e86`), from a review of the year: one sentence is wrong in the way of the Maharashtra one, though less far: "Modi said the deals with the European Union, the United States and Canada connect Indian businesses to markets worth more than USD 60 trillion." The source ends the prime minister's quotation, on a market of Rs 1,500 lakh crore across 30 countries, with "Modi said at the BJP national executive meeting", and then says in its own voice that the agreements "will connect Indian businesses to markets with a combined economic value of more than USD 60 trillion". **The screen did not put it up:** the name stands beside the words, and standing beside is not saying. So the screen misses a report's own sentence that follows a speaker's quotation, and puts up a speaker's sentences that the source marks only with "he said". A check for who said what has to read whose sentence it is, which a count of shared words cannot; the candidate of U-43 is built with that known. **So far**, of 14 stories read sentence by sentence (production and staging, under the fourth, eighth and tenth prompts) three have a sentence that gives a named speaker what the source does not have them say: one plainly false (Maharashtra), two of this nearer kind (this one, and a deputy minister given the newspaper's description on 26 Dec). **Form:** two summaries open with the source's dateline ("London, Dec 26:", "NEW DELHI:"). **Whether this second sentence is corrected is the owner's**, as each correction is (U-42): asked 27 Dec. The first correction is named after production's run with the correction engine, which starts at about 12:19 UTC. |
| 2026-12-27 | **Production names its one correction (U-42).** Before it: staging's run with the correction engine (10:56 to 11:24 UTC) and production's own (12:19 to 12:32 UTC, on `6ba31be`) were read: each built and tested the engine, every job OK, the state saved at the first try, no correction named and none made; production's 181 standing stories and its payload of 15 were as before. `production.json` now holds the entry for `st-1ccd48f370d89522`: in its summary, "Union Agriculture Minister Shivraj Singh Chouhan told the Lok Sabha that Maratha reservation activist Manoj Jarange-Patil began an indefinite hunger strike in Beed on December 19." becomes "Union Agriculture Minister Shivraj Singh Chouhan told the Lok Sabha on December 22 that Maharashtra's request for Rs 30,221 crore in additional drought assistance was awaiting a decision by the Centre. Maratha reservation activist Manoj Jarange-Patil began an indefinite hunger strike in Beed on December 19." The words are those rehearsed at 10:47 UTC on a copy of production's state with the story's real pages. Production's next run, at about 13:28 UTC, makes it. The second sentence found today (`st-4c1ac345dbd55e86`) is not named: the owner has not answered on it. |
| 2026-12-27 | **The candidate check is on staging (U-43, DEV-52): a judge of who said what that refuses nothing.** A new job, `speaker_screen`, puts four standing stories a run to the fast model on staging and keeps what it says in `story_screen` (migration 18); production does not set it, and no story is changed, held or refused. 574 tests; fourteen rule breaks seen to fail; rehearsed on a copy of staging's state with the real pages and a stand-in for the model. The prompt's first real answers are staging's. |
| 2026-12-27 | **Production's first try at the correction was refused, and no check was loosened (U-42).** Its run of 13:27 UTC, on `c3b744e`, read the Maharashtra story's two sources again and refused the correction: the number 30,221 and ten names of the new words were not in them. One of the two pages (moneycontrol.com) gave that run 206 words, where it gave 534 when the story was written and 536 to a fetch from the session a few minutes after; on a copy of the same state with that reading the same correction was made. What the run was served is not known: no run of the article's paragraphs has its fingerprint. Of 137 articles production has fetched more than once, 5 gave under four fifths of another reading. The correction is tried at every run and is made when a run reads the page in full; until then the story stands as it was. |
| 2026-12-27 | **The judge of who said what: its first answers, a second wording, and what it is shown (U-43, DEV-52).** Staging's first run with it asked four stories, one request each. Three: nothing put up. One: eight of ten sentences put up that name no speaker at all, a fault of the first wording. `prompt.speaker.v2` names the speaker first; the first wording stays pinned. The screen now reads the articles a story was written from, since today's choice among all its articles is another set for about one story in six, and sets apart a story whose source reads shorter now than it did. 576 tests; twenty-three rule breaks seen to fail. |
| 2026-12-27 | **The correction is made and live (U-42).** A scheduled production run began at 13:42 UTC, while the chain waited, on `c3b744e`. It read the Maharashtra story's two pages again (moneycontrol.com gave 536 words this time) and made the correction at 13:54:18 UTC: the summary now has the minister tell the Lok Sabha on December 22 that the state's request for Rs 30,221 crore was awaiting a decision, and reports the hunger strike in a sentence of its own. The story's status is CORRECTED and its version 2; what it replaced is kept as revision 1, with one event of the owner's. The published list (`v1.stories.json`, 13:54:34 UTC) carries the new sentence and not the old. Read from the run's log, the saved state and the published file. |
| 2026-12-27 | **The judge's second wording, first answers (U-43, DEV-52).** Staging's run of 14:18 UTC put the same four stories to `prompt.speaker.v2`: 37 sentences, none put up; the eight sentences of the story on France's decree that the first wording put up are gone. Read by hand against their pages, all four stories are sound on who said what (two were read in the morning, two after this run), so the judge and the reading agree on them. That says nothing yet of what it catches: none of the four holds a fault, and the two known faults are in production's stories, which the screen does not read. Of five requests one was cut off at 15,000 tokens and answered when asked again (2,374 to 9,072 tokens for the others); the job took 8 minutes 18 seconds for four stories. |
| 2026-12-27 | **The judge's put-ups read by hand, and a planted sentence to measure what it catches (U-43, DEV-52).** After eight stories under the second wording: 72 sentences, 7 put up in 3 stories, none false in substance (five in a story that relays one ministry's review, where the judge is right by the letter; one given to a broadcaster that the source states beside its statement; one false alarm on a sentence of four speakers). The four stories it put nothing up for read sound by hand. Each request now carries one planted sentence, a sentence with no speaker given to a speaker the story names, so that what the judge catches is counted too; it is kept apart and marked. 578 tests; nine more rule breaks seen to fail; rehearsed on a copy of staging's state with the real pages and a stand-in for the model. |
| 2026-12-27 | **Production's run of 14:50 UTC, and its new story read.** On `04f245a`: every job passed, the state was saved at the first try, and the correction already made was not tried again (no line of it, no fetch of the story's pages after 13:54:18). It wrote one story, "U.S. Life Expectancy Reaches Record High Of 79.3 Years" (the tenth story prompt, Unconfirmed). Read sentence by sentence against its source: nine of its ten summary sentences stand in the source nearly word for word. The tenth reads "The CDC said U.S. life expectancy remains higher than global average but lower than that of peer countries"; the source states that in its own voice, after the figures it gives to the CDC. It is the make of the "Bengal sweep" sentence: the third such in production's stories, and the owner is asked about both. Its three pages were three station sites of one radio network holding the same 243 words (one fingerprint), while the one report of another outlet was not read: the choice of pages takes one per address, not one per outlet. |
| 2026-12-27 | **Staging writes with the eleventh story prompt (DEV-53).** The tenth with one passage on whose words a sentence may be given to, after production's third sentence of the day that gives a speaker what the source states itself. Production stays on the tenth; the story set is not asked under the eleventh yet. 579 tests; six rule breaks seen to fail. |
| 2026-12-27 | **The first planted sentences: three made, three caught (U-43, DEV-52).** Staging's run of 15:29 UTC put four more stories to the judge, one request each. It gave none of the three plants to the speaker it was planted on ("the report's" twice, "nowhere" once). Of the stories' own 44 sentences it put up two, both in one story and both a false alarm: each ends "according to reports", which gives the sentence to the reports themselves, and the judge named "reports" as a speaker the source does not have speaking. After twelve stories under the second wording: 116 sentences, 9 put up in 4 stories; none false in substance, 6 right by the letter, 3 false alarms. The job took ten and a half minutes for four stories: two answers took over 12,000 tokens each. |
| 2026-12-27 | **The eleventh story prompt is measured on stories drafted again (DEV-53).** Staging's first run with the eleventh wrote no story (no cluster had passed). A new job, `speaker_redraft`, drafts two judged stories a run again with the deployed prompt from the articles they were written from, and puts each draft to the judge; nothing is published and no story changes. Staging only. 585 tests; eighteen rule breaks seen to fail; rehearsed on a copy of staging's state with the real pages and no model: it took the two stories the judge had put most up for (five sentences and two) and asked the writer under the eleventh. After sixteen stories under the judge's second wording: 164 sentences, 9 put up in 4 stories; five planted sentences, five caught. |
| 2026-12-27 | **The first two stories drafted again under the eleventh prompt, and the judge's first catch (DEV-52, DEV-53).** Staging's run of 16:46 UTC drafted again the two stories the judge had put most up for, each at the first draft (15,446 and 17,763 tokens). The story that relays a ministry's review: five of ten sentences put up as published, two of eight in the draft, where the writer still gave the ministry one sentence the source states itself and joined a second to what the ministry did say. The story on Iran's shutdown: two of twelve as published (both the false alarm on "according to reports"), none of ten in the draft. Two stories say little, and a second draft differs by chance as well. The same run put four more published stories to the judge. One of its three put-ups is false in substance, the first such on staging: "The SSA said no public reporting indicates monthly ... payments were disrupted", where the source is the outlet's own explainer and says no such thing of the agency. One plant was let pass and is true by chance: a sentence of Fox News' own report, given to Fox News. After twenty published stories under the judge's second wording: 202 sentences, 12 put up in 7 stories (1 false in substance, 8 right by the letter in whole or in part, 3 false alarms); seven planted sentences, six caught and the seventh true. Staging has used 372 of its 400 requests of the day, so its next runs are after 00:00 UTC. |
| 2026-12-27 | **The pages a story is written from say different things (DEV-54).** Production's story of 15:09 UTC was written from one text three times; 21 of its 183 stories with pages on record had two or three pages of the very same text. Now independent reports are offered before copies, a site's first address before its second, and a page that copies one already kept gives its place to the next of three spare candidates. 589 tests; thirteen rule breaks seen to fail; rehearsed on a copy of production's state with the real pages. Production's run of 17:28 UTC was clean and wrote no story. |
| 2026-12-27 | **The first runs with the new choice of pages, and the measure after a day (DEV-52, DEV-53, DEV-54).** Production's scheduled run of 19:09 UTC was the first on `ba8b850`: built, every job passed, one cluster joined a story and none was written, so no writer has been given pages by the new order yet. Staging's run on the same commit passed too and ended the day at 399 of its 400 requests. It drafted one more story again under the eleventh prompt (the judge puts up none of its nine sentences; one of eight as published, a false alarm), after a first draft the checks refused; a second story was set apart because one of its pages gave no text to that run. Of four more published stories the judge put up two sentences. One is false in substance: "The bank ... said it had no specific timeline", where the source says the bank has not announced one. The other is a false alarm on "according to official reports", which two sources bear out. After twenty-four published stories under the judge's second wording: 240 sentences, 14 put up in 9 stories (2 false in substance, 8 right by the letter in whole or in part, 4 false alarms); eight planted sentences, seven caught and the eighth true. Three stories drafted again: 8 sentences put up as published, 2 in the drafts. |
| 2026-12-27 | **Two more corrections on the owner's word (U-45: "Correct both").** Production's profile names them beside U-42's: in the story on the prime minister's year, "Modi said the deals ..." becomes "The report said the deals ..."; in the story on life expectancy, "The CDC said" is dropped and the rest of the sentence stands. Rehearsed twice on a copy of production's state of 20:48 UTC with the stories' real pages. The first rehearsal made the one and passed the other over in silence, because its new words stand inside its old ones: the switch read that as a correction already made (DEV-51, fixed). The second, with the profile as committed, made both: each story CORRECTED, what it replaced kept, one event of the owner's each, the published list carrying the new words, and a second run reading nothing. 590 tests; four rule breaks seen to fail. |
| 2026-12-27 | **A request never made was kept as an answer, and a story's own articles were chosen again (DEV-52, DEV-53, DEV-54; fixed forward).** Staging's run of 21:17 UTC on `b1e7c6c` found the day's ceiling of requests used up, as expected, and showed two faults in the measuring jobs. The screen kept four stories, and the re-draft job one, as an answer or a draft that could not be used, where no request had been made: those stories would not have been asked about again. And the re-draft job set a story apart as having an article in another language, where it was written from the BBC's two addresses and the choice of pages (DEV-54) now takes one article an outlet. Both jobs now keep nothing for a request that was never made, read every article a story was written from, and drop the six rows at their next run. Nothing published is touched: production runs neither job. 595 tests; nine rule breaks seen to fail; rehearsed on a copy of staging's state with real pages, and production's two corrections rehearsed again on this tree. |
| 2026-12-27 | **The two corrections are live, and the same run's new story says an order was signed where its better source says it will be (U-45).** Production's run of 21:44 UTC on `fd403bf` passed every job. It made both corrections at 22:03:30 UTC: each story is CORRECTED with what it replaced kept and one event of the owner's, the first correction is untouched, and the list published at 22:08 UTC carries the new words and none of the old. The run also wrote one story, the first under the new choice of pages (DEV-54): two pages of two outlets, different texts, 170 and 104 words. It is headed "Trump signs executive order banning money transfers to Somalia" and marked unconfirmed. Of its two sources, the Washington Examiner reports that the president said he would soon sign such an order; 24/7 Wall St., on a page built around a prediction market's post that says he "announces" it, writes that he signed it. A third outlet's headline in the state, outside the cluster, says "Trump to ban". The story gives each report to its outlet, so no sentence names a wrong speaker; but its headline, cover line, crawl and broadcast script state the signing as fact, and nothing in it says that the reports differ. No check reads whether a story's sources agree that the act has happened, and the gate passed the cluster on the first headline alone. A correction is the owner's to give (U-42). One is drafted and rehearsed on a copy of that state, with every check passed: the headline becomes "Trump says he will sign order banning money transfers to Somalia", the cover line, crawl and broadcast script follow it, and the summary says that the reports differ. The owner is asked. |
| 2026-12-28 | **The Somalia story stands as written while the owner's word is awaited: how rare its fault is, and how it got through.** By 00:20 UTC four outlets' headlines in production's state say the order is planned or coming (the Straits Times "Trump to ban", AOL "Trump plans", the Washington Examiner "Trump moves to ban", and Cedar News at 22:07 UTC "Trump Says an Executive Order Is Coming"); only 24/7 Wall St.'s card says it is done. Three of the four lie in clusters of their own, outside the story's. The 197 stories written since 13 Dec were screened for the same fault, a headline that states an act as done while a source's headline marks it as planned: a rough filter put up 20, each was read against its sources' headlines and dates, and the Somalia story is the only one. In "Trump signs SNAP fraud executive order" the report that says "to issue" is the earlier of the two and the later one says "signs". How it got through: the gate passed the cluster on its first article alone, and the pass was held as a single source. The second outlet's report, which says the order is still to be signed, joined by likeness and released the story. A report of the lead-up never corroborates the act (U-11, DEV-14), but only the gate's "not yet" and the merge judge record a report as one, and neither reads an article that joins a cluster already passed. Nothing is changed for it yet. Staging's first run of 28 Dec gates the same reports together, which shows what the deployed gate says of the two headlines side by side. Production's run of 22:59 UTC passed every job and wrote no story; a cluster joined the corrected life-expectancy story, and its corrected sentence stands. |
| 2026-12-28 | **The new day's first staging run, and the path by which the Somalia story was released (DEV-22, DEV-52, DEV-53).** Staging's run of 00:20 UTC passed every job (33 requests, 70 minutes). *The measure.* The rows of 27 Dec that named the ceiling are gone and none took their place. Three more published stories were judged, two of them the first written with the eleventh prompt, and one was set apart (a page gave no text). Of their 29 sentences the judge put up one, "Central Maine Power reported tens of thousands of customers without power", which the source states in its own voice: right by the letter. After 27 published stories: 269 sentences, 15 put up (2 false in substance, 9 right by the letter, 4 false alarms). Two more stories were drafted again under the eleventh prompt, the Nigeria story from its three pages. Each draft repeats the one sentence the judge put up in the story as published, and one of the two is the sentence that is false in substance ("The SSA said no public reports indicated ..."). After five stories drafted again: 10 sentences put up as published, 4 in the drafts. Fifteen plants so far: twelve caught, and the three let pass are true, each a statement of an outlet's given to that outlet, so a plant should never be given to an outlet. The first story of the eleventh prompt, read by hand (Israel's strikes in the Bekaa): no wrongly named speaker, and what the outlet states itself is given to the outlet; but "Hezbollah's military commander south of Beirut" lost "south of Beirut". *The Somalia reports on staging.* The gate read the card's "Bans" and the Washington Examiner's "moves to ban" as one cluster of two and passed it. It read the three reports that say the order is planned as another cluster and said "not yet", as production's gate did twice. Staging's writer, under the eleventh prompt, then wrote "Trump signed executive order banning money transfers to Somalia" and left the second source's account out altogether. *How production released it.* At 20:24 UTC on 27 Dec production's merge judge said the two clusters are one event and named the "to ban" cluster as the lead-up. That cluster was first seen an hour after the card's, so the guard of DEV-22 kept the pair apart and the answer went unused; the gate then passed the card alone, and the Washington Examiner's report joined it and lifted the hold. Of the nine pairs that guard has kept apart since 26 Dec this is the only one with a pass on one side and a "not yet" on the other. In four of the other eight the judge's "same event" is wrong (storms of other days and other coasts), so the guard is right to keep such pairs apart and is left as it is. What is missing is on the other side: a report that joins a held act lifts the hold without being read by anything. To be built next, on staging first: the gate reads such a report by itself, and one it calls "not yet" is recorded as a report of the lead-up, which never corroborates the act (U-11). |
| 2026-12-28 | **A story's reports are each read by the gate by itself, on staging (DEV-55).** Production's runs of 00:11 and 01:19 UTC passed every job and wrote no story; the Somalia story stands as written and the owner's word on it is awaited. Built from how that story was released: before a story is written, each report it would be written from is put to the gate as a cluster of one, and a report the gate calls "not yet" is recorded as a report of the lead-up, which is no source in §9.4's count. A report is read once (`report_reading`, V19); a story waits while one is unread; production's profile does not set the switch. Rehearsed on a copy of production's state from before the story, with a stand-in gate: with the switch on the hold stands and the writer is not asked, with it off the cluster goes to the writer. With it, a planted sentence is never given to an outlet. 601 tests (six new); nine rule breaks seen to fail. |
| 2026-12-28 | **Staging's run of 02:20 UTC; the judge is shown the text's own pages (DEV-52, DEV-53; fixed forward); production's first run on `b4d1b0a`.** CI built and tested `b4d1b0a` at 03:13 UTC, and production's scheduled run of 02:58 UTC ran on it: built, every job passed, no story written, and nothing read alone, as its profile has it. Staging's run judged four more published stories and drafted two again. One story's four put-ups were a fault of the measure: it had been put beside the pages of a re-write tried and refused, not the pages it was written from (DEV-52). The other story with put-ups, "Syria's new pound weakens as inflation reaches 38%", had three, each "according to a Euronews report" or "according to the report" for what that report states itself: false alarms, and the clearest case yet that the judge must know a report may be the speaker. Its re-draft under the eleventh prompt has a fault the story as published has not: three inflation figures given to the body that reported one of them, where the source gives the other two to another centre; the judge put it up. Plants: four made, four caught. On rows made beside the right pages: 29 published stories, 287 sentences, 18 put up (2 false in substance, 9 right by the letter, 7 false alarms); six stories drafted again, 13 put up as published (1 false in substance) and 5 in the drafts (2 false in substance). Too few to say what the eleventh prompt does, and no sign yet that it lowers the faults of substance. 603 tests; four rule breaks seen to fail. |
| 2026-12-28 | **The Somalia story is corrected on the owner's word (U-46: "Correct the story only after anything that needs to be done has been done already in the process").** Done in a correction's order. First the facts, read again at 03:32 UTC from production's state of 03:13: no report since 22:07 UTC on 27 Dec, none says the order was signed, the gate's newest reading of the three "planned" reports is still "not yet", and each passage to replace stands once in the story. Then the rehearsal on a copy of that state with the story's two real pages (170 and 104 words): five parts corrected, the story CORRECTED with five revisions kept and five events of the owner's, no other story touched, the three earlier corrections as they were, and a second run reading nothing. Then production's profile, which names the five parts beside the three it had: the headline becomes "Trump says he will sign order banning money transfers to Somalia"; the cover line "Trump moves to ban Somalia remittances"; the crawl "Trump moves to ban money transfers to Somalia"; the broadcast script gives the president's words to the Washington Examiner's report and the signing to 24/7 Wall St.'s; and the summary gives its second sentence to that outlet and adds "The reports differ on whether the order has been signed." Rehearsed once more with the profile as committed. 603 tests; four rule breaks seen to fail. |
| 2026-12-28 | **The Somalia story's correction is live (U-46); staging's first run with reports read alone (DEV-55).** CI built and tested `6711d50` at 03:56 UTC. Production's run of 04:09 UTC ran on it: built, every job passed, and it made the five parts at 04:23:23 UTC. The story is CORRECTED and headed "Trump says he will sign order banning money transfers to Somalia", with five revisions kept and five events of the owner's. The three earlier corrections and every other story are as they were. The list published at 04:23 UTC and the ticker carry the new words and nowhere "Trump signs executive order". Staging's run of 03:11 UTC on `b4d1b0a` was the first with DEV-55: nothing waited for its story, so nothing was read alone, and one new pass is held as a single source. It judged four published stories, each beside its own pages: one set apart (a page reads shorter), and "WhatsApp Rolls Out Post-Quantum Encryption for Messages" with two put up, both "according to the report" for what that report states itself (false alarms). Two more stories were drafted again under the eleventh prompt. That story: two put up as published and one in the draft ("Meta says the first phase includes ... and the feature is gradually rolling out in some group chats", where the source gives the first half to Meta and the second to "reports"). "US blockade halts Iran's seaborne crude exports": one as published and two in the draft ("Iranian officials say exports continue through unofficial channels", twice, where the source has an oil and gas expert say it). Plants: three made, three caught, none given to an outlet. On rows made beside the right pages: 32 published stories, 317 sentences, 20 put up (2 false in substance, 9 right by the letter, 9 false alarms, eight of them a report named as the speaker of its own words); eight stories drafted again, 16 put up as published and 8 in the drafts. |
| 2026-12-28 | **Production's story of 05:39 UTC; staging's run of 03:39 UTC; a report's own words (DEV-52).** Production's run of 05:19 UTC was clean and wrote one story, "Trump allowed China AI chip bill to become law without signing", from DW's page; the second report's page gave no text. Read sentence by sentence, two things are for the owner. Its last sentence has the European Commission say what the bill would require of the Netherlands and Japan, which is DW's own account; the Commission's words in the source are that the act "would introduce extraterritorial export control measures". Its world line says "US law now restricts ...", where DW says the bill becomes law within ten days without a signature. A correction of each was rehearsed on a copy of production's state with the real page and passes the checks; none is made without the owner's word. No newer report names Somalia. Staging's run of 03:39 UTC on `6711d50` dropped the Ukraine story's two rows and judged it beside its own three pages: two of eight put up, "Ukraine says ..." for what its president wrote (a false alarm), and a sentence that gives The Associated Press a second figure the source gives to "a report" (right by the letter in part). Three more published stories had nothing put up. One story was drafted again, "China's generative AI users reach 711 million": one of ten put up, "according to official reports", beside a page that refuses to be read (403) and is left alone. The Ukraine story's new draft was refused by the checks for its length. Four plants, four caught. No report has been read alone yet (DEV-55): nothing waited for its story. Counted from the state: 37 published stories judged, 363 sentences, 22 put up (2 false in substance, 10 right by the letter in whole or part, 10 false alarms); the counts given before were one story of eight sentences short. Nine stories drafted again: 17 put up as published and 9 in the drafts, which is 12 and 9 once the reports' own words are taken out. Plants on the rows that stand: 24 made, 21 caught. The reading of a report's own words went out with this row: 606 tests, 17 rule breaks seen to fail. |
| 2026-12-28 | **The AI chip story's two lines are corrected on the owner's word (U-47).** The owner answered "Yes" at about 07:15 UTC. The facts were read again at 07:18 UTC: the report's page reads as before, nothing on it says the bill is in force, and no report in production's state of 07:08 UTC says so. The story stood as it had been read, at version 1. Rehearsed on a copy of that state with the real page, first from a file and then with the profile as committed: both parts made, the story CORRECTED at version 3 with what each replaced kept and two events of the owner's; the four earlier corrections and every other story untouched. `production.json` names ten entries and the test pins their words; four rule breaks were seen to fail. Production's next run builds and tests the commit before it makes them. |
| 2026-12-28 | **The first sentence corrected as found (U-47), and a story put to the owner.** With the owner's answer, the eight stories of production's published list not yet read for who said what were read, each beside the pages it was written from; three pages that refuse a plain request were read with the engine's own fetcher, which they answer. **Corrected.** "Russia strikes Ukraine power plants after Trump ceasefire statement" (26 Dec) says "Zelenskyy said Ukraine was caught off guard and learned of it from social media". Both of its sources have him say the first; both give the second to "a senior source in Ukraine's presidential office", who told ABC News. The sentence now ends "... caught off guard. A senior source in Ukraine's presidential office told ABC News that he learned of it from social media." Rehearsed on a copy of production's state of 07:08 UTC with the real pages, from a file and with the profile as committed: made, 216 words, the story CORRECTED and no other touched. `production.json` names eleven entries; three rule breaks seen to fail. **Put to the owner, not corrected.** "Russia resumes missile strikes on Kyiv as Christmas truce ends" (26 Dec) has the mayor say that thousands of households were left without heating, and its broadcast script says so of the strike; the source says in its own voice that they had already been without heating in recent days. That is more than a speaker: it waits for the owner's word. Its correction as first worded was refused in rehearsal: a correction reads the top three of all a story's articles, and of this story's 197 those are not the page the sentence came from. **Left as they are.** In the same story the police are followed by "and a drone strike wounded two people in Kherson", which the source gives to the emergency service: the sentence can be read either way. "Italy and UN pilot refugee job training in Ethiopia" has a UNHCR representative describe routes "that let refugees reach Italy without relying on smugglers", where she says "a safe and dignified way to arrive in Italy" and both reports add the rest in their own voice: a description rounded out, no claim of hers that she did not make. The other five have each speaker's sentence in the sources as given. |
| 2026-12-28 | **Three corrections live (U-47); the Kyiv story corrected on the owner's condition (U-48); a new story read.** Production's run of 08:04 UTC ran on `5279332`: built and tested, every job passed, and it made the three corrections at 08:33 UTC. The AI chip story and the power-plants story are CORRECTED with what each part replaced kept; the list published at 08:38 UTC carries the three new passages and none of the old; the four earlier corrections are untouched. *The Kyiv story.* The owner: "Only if it doesn't cover the truth". Read with the engine's own fetcher, nine more of the story's 197 reports: the mayor is quoted by four as saying that an infrastructure facility was hit and that the left bank and part of the right bank were left without water, and by none on heating; the grid operator is quoted on power cut to parts of the city; one report says in its own voice that thousands of households had already been without heating in recent days. So the story's sentence is not the truth, and the words shown to the owner at 07:40 UTC would have hidden what the strike did. The summary now reads "Kyiv's mayor said an infrastructure facility was hit, leaving the city's left bank and part of its right bank without water. Reports said thousands of households in Kyiv had already been without heating in recent days, with temperatures around zero degrees.", and the broadcast script follows it. Rehearsed on a copy of production's state of 08:38 UTC with real pages, from a file and with the profile as committed: both parts made, 189 and 51 words, no other story touched. `production.json` names thirteen entries; four rule breaks seen to fail; 606 tests. The power cut is in the reports and not in the story: it is not added. The same reading was given to the power-plants correction after it was pushed: its third report does not speak of the point. *The new story.* "Peru declares nationwide electricity emergency over El Nino risk" (08:33 UTC, two reports, unconfirmed): read beside both pages; each speaker's sentence is in the sources as given, and the decree it reports is published. |
| 2026-12-28 | **Staging's runs of 06:35 and 07:32 UTC: the first reports read alone (DEV-55), and the first sentence the engine reads as a report's own (DEV-52).** Both runs passed every job. *Reports read alone.* Seven in the two runs. The cluster on the AI chip bill: DW's report passed by itself; "Trump to let bill curbing Chinese access to AI chips become law without his assent" was read as "not yet", rightly, and is recorded as a report of the lead-up; a third, of a warning, was turned down. That cluster then joined staging's story on the bill. In production the same two reports made a story marked confirmed. "Then came the trade deal" passed by itself. The three reports of Ukraine's missile strike in Russia were each turned down alone, two as a tactical event and one as a firm's unverified claim, and the three passed together an hour later: a story was written, marked unconfirmed. A report turned down alone holds nothing; only a "not yet" does. *The judge, published stories.* Eight more judged, 5 put up: the EU deforestation story 2 (the Commission is given what a page of its own material states; small farmers are given what the report says of them: right by the letter), the Somali refugees story 1 ("a policy announced by" the secretary read as speech: a false alarm), the Mozambique drought 1 (officials and farmers do say it: a false alarm), and staging's AI chip story 1, "..., according to the report", which the Irish Times states in its own voice. The engine marked that one as a report's own and counted it apart, rightly. *Drafted again under the eleventh prompt.* Four more: the EU deforestation story 2 as published and 4 in the draft (three right by the letter; the fourth is Brazil's president's own words, a false alarm), the Bank of India story 1 and 0 (its sentence false in substance is gone), the Maine storm 1 and 0, the Somali refugees story 1 and 0. *Plants.* Eight made, seven caught; the eighth is true by chance, since the source gives that sentence to that minister. *Counted from the state of 08:25 UTC.* Published: 45 stories judged, 446 sentences, 27 put up (2 false in substance, 12 right by the letter in whole or part, 13 false alarms, eight of them a report given its own words). Drafted again: 13 stories, 22 put up as published and 13 in the drafts; false in substance, 2 and 2. Plants on rows that stand: 32 made, 28 caught, and each of the four let pass is true by chance. *Written with the eleventh prompt.* "Ukraine strikes Russian plant with first domestic ballistic missile": read beside its three pages, each speaker's sentence is in them as given. |
| 2026-12-28 | **The Kyiv story's correction is live (U-48); production's new story; staging's runs of 08:26 and 09:20 UTC.** Production's run of 09:34 UTC ran on `f95855c`: built and tested, every job passed, and it made both parts at 10:03 UTC. The story is CORRECTED at version 5 with what each part replaced kept and two events of the owner's; seven stories are corrected in all and the six earlier are as they were. The list published at 10:10 UTC carries "leaving the city's left bank and part of its right bank without water" in the summary and the broadcast script, and nowhere "were left without heating". *The new story.* "Ukraine says it struck inside Russia with domestically developed missiles" (10:03 UTC, four reports, unconfirmed): read beside the three pages it was written from, each speaker's sentence is in them as given, and what is unverified is said to be. It writes the plant's name two ways, as its sources do. *Staging.* Both runs passed every job. Three more reports were read alone: both of Peru's emergency passed by themselves and a story was written; one, of unrest in Bangladesh, was turned down. Ten read so far: four passed, one "not yet", five turned down; no story has waited or been held. The judge read six more published stories and put up 4 sentences: two of staging's own Peru story, where "the government declared" is an act and not speech (false alarms); "according to government statements" in the Tamil Nadu story, which the report bears out (a false alarm); and "Kriya says the therapy is expected to ... and it is not a cure", where the report states the first part itself and no page has the last: false in substance, the third found. Four more stories were drafted again under the eleventh prompt: 4 put up as published and 1 in the drafts, the new one giving European officials the report's own headline. Six plants, six caught. *Counted from the state of 10:08 UTC.* Published: 51 stories judged, 502 sentences, 31 put up (3 false in substance, 12 right by the letter, 16 false alarms). Drafted again: 17 stories, 26 put up as published and 14 in the drafts; false in substance, 3 and 2. Plants on rows that stand: 39 made, 35 caught, each of the four let pass true by chance. |
| 2026-12-28 | **The writer's who-said-what faults: a repair before publication, on staging (U-49, DEV-56).** The owner: "Fix the writer first". Built as a step that refuses nothing: each story written in a run is put to the judge, and a sentence it would not give to its speaker is written again by the writer's model, taken only where it loses no number or name, passes a draft's checks, and the judge gives it to its speaker when asked again. `staging.json` sets `pipeline.speaker_repair`; production's profile does not. Migration 20 (`story_repair`). 614 tests; sixteen rule breaks seen to fail; rehearsed on a copy of staging's state of 10:08 UTC with a real story's pages and a stand-in for the models. What comes next, in order: read every sentence it changes on staging by hand; count what it found, changed and left; bring the owner the count and ask before production's profile sets it. |
| 2026-12-28 | **The repair step before its first real run: two faults of my own, found and fixed (DEV-56).** Reading the guard against real sentences while staging's first run with the step was still waiting: (1) the guard let any name inside the speaker's name go, so a rewrite could drop the country of "Peru's government"; (2) a sentence that reports an act and quotes no one ("the government declared an emergency") went to the writer whenever the judge put it up. Fixed: where or whose the speaker is has to stay in the field, and a sentence with no word of speech is left as the writer wrote it. Measured on the 45 sentences the judge had put up: the second rule leaves out three, all false alarms, and none of the faults. 615 tests; fourteen more rule breaks seen to fail; rehearsed on two real staging stories. Staging only; production's profile does not set the step. |
| 2026-12-28 | **The repair step: what it takes up, settled before its results are read (DEV-56).** A third fault of the first push, found by reading its logic: a sentence whose words the judge read in no source went to the writer, and a rewrite that only dropped the speaker would have left the claim as the story's own word. Now the step takes up a sentence only where a source verifiably has the words (the report's own, or someone else's), and finds, counts and leaves the rest. Counted on the 31 sentences the judge had put up in staging's published stories: nine would be taken up, six are a report's own words, three give no one words, and 13 stand in no source, among them all three faults of substance. 616 tests; seven more rule breaks seen to fail; rehearsed on the real story that holds one of the three. **What this means for U-49:** the step mends a source's own statement given to a speaker; it does not mend a speaker given what no source says. The second is counted from now on and is the next thing to settle. Staging's run on the first push (10:50 UTC) is the only one that ran the step as first written; everything it did is read by hand. |
| 2026-12-28 | **The repair is tried on published stories, changing none (DEV-56, migration 21).** Staging's first run with the step (10:50 UTC, on the first push) wrote no story: `speaker_repair` skipped, "No story was written in this run." Its run of 10:14 UTC wrote none either (one pass, held for a second source). So `staging.json` sets `pipeline.speaker_repair_trials_per_run` to 2: each run tries the repair on two published stories whose faults the screen kept and records what it would have done (`story_repair_trial`). 618 tests; eight rule breaks seen to fail; rehearsed on a copy of staging's newest state. Production's first run on the new engine (11:07 UTC, on 7402944) built and tested it; its results are read at the next check. |
| 2026-12-28 | **Production's first run on the engine with the repair step in it (11:06 UTC, on 7402944), and its three new stories read by hand.** Built and tested by the run itself; schema 20; every job ok; `speaker_repair: skipped — No story's sentences are written again here`, as production's profile sets nothing; 18 of its 20 model requests answered; saved and published. The gate passed 5 of 51 and the story job wrote three stories at 11:30 UTC, each read sentence by sentence beside the pages it was written from. **(1) "United States launched airstrikes on Cuba, targeting drone and missile program"** (three pages: the AP's report, a second outlet with the president's and two secretaries' statements, a third): every one of its seven sentences that names a speaker gives that speaker what the pages have them say, the Pentagon's F-35s included (the AP has the Pentagon say fighter jets carried out the strikes; the secretary's own post names the F-35). **(2) "Scotland's Inch Cape wind farm delivers first power to UK grid"**: clean. **(3) "India-US interim trade deal concluded, giving exporters an edge"** (two pages): its named speaker is given what he said, but the fault runs the other way. The agency's report has the minister say, in a written reply to parliament, that the agreement gives India's labour-intensive sector a competitive edge; the story says so in its own voice, in the summary's second sentence and in the headline. The headline also says "concluded" where the minister said negotiations were "substantially concluded", and the other page says the 17 per cent rate is not yet in force and that most of the gain is modest. **This is not a wrongly named speaker, so it is not mine to correct under U-47: it is put to the owner.** It is also a kind of fault the judge of who said what cannot see, since it reads only sentences that name a speaker: a speaker's claim given to no one. Counted from now on beside the other. Fetched pages deleted. |
| 2026-12-28 | **The repair step's first real run (staging, 11:23 to 12:21 UTC, on b7db906), read by hand.** Staging wrote two stories with the eleventh prompt, its own of the strikes on Cuba and of the Inch Cape wind farm, and the step read both: five requests, four and a half minutes. The writer's first model was busy (429) and the second answered in form. **(1) The Cuba story: one sentence put up, read as in no source, left as written.** Its deck: "President Donald Trump said the United States launched precision strikes on a naval shipyard in Havana, the third major U.S. military action this year." By hand: the president said the first part; the count is the agency's own. A fault by the letter, which the judge, with one answer for a sentence, called "nowhere". **(2) The wind farm story: one sentence written again, and it was a false alarm.** Before: "The 15 MW turbines are now the largest offshore wind turbines in operation in the UK, one outlet reported." After: "The 15 MW turbines are now the largest offshore wind turbines in operation in the UK." One outlet does state exactly that in its own voice, so the sentence gave a report its own words, which is sound (DEV-52); the engine's reading knew "a report" and "reports" and an outlet's name, and not "one outlet". The new sentence is true to the source, but what was taken away was true as well: that one outlet of the two reported it. **Fixed forward:** an outlet or an article that is not named ("one outlet", "an outlet", "another report", "outlets") is read as a report given its own words; run on the kept finding, the shipped reading now leaves that sentence alone. Three rule breaks seen to fail; 618 tests. Staging's story stays as repaired, with its first text kept. **So of the step's first two real readings, neither mended a fault:** one fault was found and left, one sound sentence was changed. **Reports read alone (DEV-55):** eight more at 11:40 UTC, seven passed and one turned down (calls for an impeachment), none "not yet"; 18 in all: 11 passed, 1 "not yet", 6 turned down. |
| 2026-12-28 | **The repair's first trials (staging, 12:27 to 13:00 UTC, on 0c8863f), read by hand.** The run's one new story (Russian strikes on Ukraine, eleventh prompt) was read by the step and is clean by the judge. Two published stories were tried and neither was changed, as a trial changes none. **(1) Tamil Nadu's drought declaration.** Asked about: "The Tamil Nadu government declared 24 of the state's 38 districts drought-affected because of a deficit in the Northeast monsoon, according to government statements released on December 23, 2026." The writer's first model was busy; the second wrote: "The Hindu reported that the Tamil Nadu government declared 24 of the state's 38 districts drought-affected because of a deficit in the Northeast monsoon on December 23, 2026." Refused: "The new words name what SOURCES do not: hindu". By hand: the old sentence is one I had read as sound, so keeping it is the right end; the reason is not. The name check grounds an outlet's name in its address as the address is spelled, and thehindu.com does not spell "Hindu" as a word. **Fixed for the repair:** the name an address spells joined to "the" ("hindu", "guardian") is offered to the check beside the address; "news" and the like are not. Three rule breaks seen to fail; 619 tests. **The same limit stands in the draft check of both profiles and is not changed here:** the eleventh prompt asks the writer to give a report's own words "to the outlet by name", and that check would refuse "The Hindu". To settle before that prompt could move. **(2) The US chip bill story:** nothing to try once its pages were read (a report given its own words). **The re-drafts of that run (eleventh prompt):** the Kenya anti-doping story's draft has four sentences put up, all four a report given its own words by its address ("according to hapakenya.com"), which the engine marks and which is sound if ungainly; the Guinea banknote story's draft has two ("The bank said ...", of sentences the report states itself after one it gives to the bank's statement): faults by the letter. One planted sentence was let pass and is true by chance. |
| 2026-12-28 | **U-50: the India-US trade story corrected on the owner's word ("Agai, as long as it's the truth.").** Five entries in production's profile, eighteen in all, pinned word for word. Headline: "India-US interim trade deal concluded, giving exporters an edge" becomes "India-US trade talks substantially concluded; minister: labour-intensive sector gains edge". Cover line and crawl: "... trade deal concluded" becomes "... trade talks substantially concluded". Summary: "a competitive edge in the United States market." becomes "a competitive edge, the minister said." Broadcast script: "The deal gives India's labour-intensive exporters a competitive edge in the US market." becomes "India's minister of micro, small and medium enterprises said the deal gives the country's labour-intensive sector a competitive edge." The report was read again before the words were written: it has the minister speak of the sector and of no market. Production makes the correction at its next run and it is checked in the published list. |
| 2026-12-28 | **U-51: a speaker's claim said as plain fact is corrected when found.** The owner, asked once after U-50: "Correct when found, as long as it's the truth". Recorded with its reading; the standing rules in `CLAUDE.md` say so. Nothing in the engine changes. The India–US correction (U-50) waits for production's next run, which starts at about 14:40 UTC. |
| 2026-12-28 | **First correction under U-51: the Cuba strikes story's headline and broadcast script.** Headline: "United States launched airstrikes on Cuba, targeting drone and missile program" becomes "United States launched airstrikes on Cuba, saying it targeted a drone and missile program". Script: "The strikes targeted a naval shipyard in Havana and the country's drone and missile program." becomes "The strikes targeted a naval shipyard in Havana, and the administration said they were aimed at a Cuban drone and missile program." The agency's report gives the program to the president and says it was not clear whether Cuba has such capabilities. Twenty entries in production's profile now, pinned word for word. Rehearsed on a copy of production's state of 12:35 UTC. The owner is told afterwards, as U-51 has it. |
| 2026-12-28 | **Production's stories of the last two days read for the other kind of fault (U-51).** Fifteen stories, published since 26 Dec 12:00 UTC, each line that names no speaker set beside its closest passage where that passage is someone's statement: twenty-one lines shown, one fault (the Cuba headline, corrected with its broadcast line), twenty sound. The India–US story's fault did not show, because the page that holds the minister's statement refuses a plain request: the aid is no check, and a story is still read by hand. Fetched pages deleted. |
| 2026-12-28 | **The first real fault put to the repair, and what stopped it (staging, 13:45 to 14:29 UTC, on 24edc5b).** The run wrote no story. Its two trials, nothing changed: **(1) Nigeria's sanctions list.** Asked about: "Nigeria has blacklisted seven individuals and four companies for allegedly financing terror networks and armed groups, the Nigeria Sanctions Committee said." The writer's model (the second again; the first busy) wrote: "Nigeria has blacklisted seven individuals and four companies for allegedly financing terror networks and armed groups, the report said." That is the sentence I would have written. Refused: the judge, asked about the story as it would read, called the new sentence words found nowhere, of words it had itself read in the report a minute before. **(2) Syria's pound:** nothing to try once its pages were read. **Fixed forward:** a new sentence that only gives the words to their report is taken whatever the second reading says (DEV-56), and a second repair prompt is in use, so every story is tried again. 620 tests; seven rule breaks seen to fail; rehearsed on the Nigeria story. **Pushed with the run skipped:** staging had used 348 of its 400 requests for the day by 14:29 UTC, so a run now would be stopped by the ceiling before its trials; one is asked for after 00:00 UTC. **The trials so far, counted from the state:** six stories tried under the first prompt, three sentences put to the writer's model, none taken. All three refusals were the guards', and in two of them the guard was at fault and is mended (an outlet's name; the second reading); in the third the guard was right (a deck that would no longer name Ukraine). |
| 2026-12-28 | **Both corrections made by production (run of 14:41 to 15:12 UTC, on 07d90e6); one of the two stories is not in the reader's list, and never was.** Built and tested by the run; seven lines "corrected on the owner's word", five for the India–US trade story and two for the Cuba strikes story; both CORRECTED in the state of 15:12 UTC, with five and two OWNER events and as many revisions kept; `speaker_repair` skipped there. **The Cuba story is in the published list of 15:12:35 UTC with its new headline and its new broadcast sentence; the old sentence is gone.** **The trade story is in no published list.** The list holds the standing stories whose FIRST REPORT is within `ticker.window_hours` (72) of now, and that story's first report is of 23 Dec 03:45 UTC, though it was written on 28 Dec. So its fault never reached the reader, its correction cannot be seen there either, and what the owner was told to look for on the phone at 13:50 UTC was wrong: said so in the reply of 15:30 UTC. **Counted from the state:** of the 198 standing stories published since 14 Dec, 13 were written when their first report was already more than 72 hours old and so were never listed (the trade story, Tamil Nadu's drought declaration and the Australian cyberattacks among them), and 16 more were written with under a day of their window left. TCK-09 says "The ticker covers 72 hours"; which hour a story's 72 are counted from is not said there. Put to the owner as a question of its own, since it decides what the reader sees. |
| 2026-12-28 | **The India trial: five sentences, none taken, and the refusals were the right end (staging, 14:14 to 15:19 UTC, on a3a12c0, the last run under the first repair prompt).** The run's new story (an Israeli strike near Beirut, eleventh prompt) is clean by the judge. Trials: Iran's shutdown, nothing to try; **India's renewable capacity, five sentences put to the writer's model**, each a figure "the ministry said" that the judge read as the report's own. The model wrote "The report said ..." in each one's place, in the third keeping the ministry for what it did say ("The ministry described it as the highest-ever annual addition."). All five refused by the second reading. **Read by hand, that is as well.** The page is a report of the ministry's own year-end figures: it gives them to the ministry at the top and then states them plainly. "The ministry said" is true in substance and says whose figures they are; "The report said" five times over is true by the letter and hides it, which is what a correction may not do (U-48). The Nigeria sentence is of the same make: the BBC states the blacklisting itself, and it is the committee that announced it. **So the judge's "the report's own" holds two different things the repair cannot tell apart:** a report's own remark put in a speaker's mouth, which is a fault (the corrections of U-45 and U-47 were of this kind), and a body's own announcement that the report relays without repeating "said", which is no fault. Of the nine sentences this step would have taken up in staging's published stories, none is clearly of the first kind. **Tally under the first prompt, from the state:** eight stories tried, four with nothing to try once their pages were read, eight sentences written again by the writer's model, none taken. **What this means for U-49:** the step as built does not yet mend what the owner asked to have mended, and the allowance of 14:40 UTC would take up relays if the story named no other report. To settle before any more is built on it: a judge that reads a relayed announcement as the speaker's own (a new version of its prompt), and the draft written again with its faults named. Staging only; production's profile sets nothing. |
| 2026-12-28 | **Production's new story of 13:42 UTC read for both kinds: "Cyberattacks hit Chinese and South Korean payment systems".** In the reader's list. Three pages: Bloomberg's report, an Indian agency's round-up, a third outlet's report. **A wrong fact, which is not mine to correct without the owner's word:** the headline, the crawl and the deck say South Korean payment systems were hit. The South Korean incidents in its sources are a breach of a university's portal and suspicious activity on the customs service's declaration platform; only the Chinese ones are of payment systems. **Claims said as plain fact (U-51):** the deck and the broadcast script say hackers used AI tools, which every source gives to a Caixin report that cites industry sources, one adding that AI "was suspected" in at least two incidents; the summary's first and fourth sentences and the script's third state what Bloomberg gives to people familiar with the matter and what Caixin reported. The summary's own second sentence gives the AI tools to "industry sources", and its sentences on the university, the customs service and Maybank give each what it said. Both kinds sit in the same lines, so the story is corrected in one piece, on the owner's answer to the wrong fact. Fetched pages deleted. |
| 2026-12-28 | **Checked after the three rows above (15:34 UTC), and what the list's rule would change.** **The two trial stories' pages read again.** India: both pages open "as per the year-ender review of the Ministry of New and Renewable Energy. According to the Ministry, ...", so the figures are the ministry's, relayed. Nigeria: the BBC states the blacklisting in its own first sentence and then quotes the committee's statement for what the investigation found; the committee is the body whose statement it cites. Both readings above stand. **The list.** The app keeps no window of its own: it shows what the list holds and ranks each card by its score halved with age since the first report (`StoryFeed.ranked`). So counting a story's 72 hours from when it was written is a change to the engine alone, and the late stories would stand low in the list. At 15:12 UTC the list would hold 22 stories, not 14: the eight more are Tamil Nadu's drought declaration, the India–US trade talks and the Australian cyberattacks (never listed), and five that left the list before their 72 hours from writing were up. About 11 KB a story. Asked of the owner at 15:45 UTC; nothing changed. **Staging's own stories of two of today's events, written with the eleventh story prompt, read for a claim said as plain fact:** the Cuba story gives the strikes to the president throughout and states no purpose; the payment firms story says "AI-powered" in its headline and its script as plain fact and "industry sources say" in its deck, and says the central bank "issued a warning" where the report says a warning "attributed to" it. One of two: the eleventh prompt does not cure this kind by itself, and neither judge reads for it. **The cyberattacks story, read again line by line:** what is to be corrected is the three lines that say South Korea's payment systems were hit (headline, crawl, deck; a wrong fact, on the owner's word) and the two that say "Hackers used AI tools" as plain fact (deck, broadcast script; U-51). Seen and left, as before with the life-expectancy story: two summary sentences and one of the script's that state what Caixin and Bloomberg reported without naming them. That narrows the row above, which counted those three among the claims. |
| 2026-12-28 | **U-52 recorded, and the story of the Christmas cyberattacks corrected under it (21:45 to 22:05 UTC).** The owner's answer of about 21:45 UTC, "Correct when found", is the row U-52 above; the list's 72 hours stay asked. **The reading before the correction.** Production's state of 20:24 UTC gives the story eight reports, not only the three it was written from. Read on both points: those three once more, and with the engine's own reader Bloomberg's first report (in The Business Times), a Pakistani outlet's, the Hindustan Times page (184 words, nothing on either point) and the second copy of the agency report; moneycontrol.com's page answers that reader with a 403 here and was left alone. What they say is in DEV-51's bullet. **The words, before and after.** Headline and crawl: "Cyberattacks hit Chinese and South Korean payment systems" became "Cyberattacks hit Chinese payment systems and South Korean institutions". Deck: "Hackers used AI tools to breach corporate payment systems in China and South Korea during the Christmas holidays." became "Hackers targeted corporate payment systems in China and university records and government databases in South Korea during the Christmas holidays; a Caixin report said AI tools were used in China." Broadcast script, second sentence: "Hackers used AI tools to target payment systems and expose personal data." became "Hackers targeted payment systems in China, where a Caixin report said they used AI tools, and exposed personal data in South Korea." They differ from the drafts shown to the owner at 15:45 UTC in three small ways, each toward the reports' own words: "corporate payment systems" (the story's and Bloomberg's) for "payment accounts"; "university records and government databases" (the agency's) for "university and government records"; "during" for "over". **Rehearsed** on a copy of production's state of 20:24 UTC with the real pages, from a file and with the profile as committed: four parts made, the story CORRECTED at version 5 with four revisions kept and four OWNER events, the other 208 stories untouched, no model request. `production.json` names twenty-four entries. 620 tests; five rule breaks seen to fail (the headline keeps the wrong fact; the crawl not corrected; the tools said as fact in the deck, and in the script; a deck over thirty words). Pushed with the staging run skipped, staging's requests for the day being used; production takes it at its next run, about 23:00 UTC. **The five stories production wrote between 16:39 and 20:07 UTC, read for all three kinds beside the pages they were written from:** the Qingdao to Hong Kong rail service, Miami's cancelled flights to Cuba, Cuba's break of diplomatic ties, SK hynix's HBM4E production, CXMT taken off the US military list. No speaker is given what the reports do not have them say (the Cuban president's "limited but unjustified" is his: "limited but completely unjustified"); no party's claim is said as plain fact; no line says what no report says. Seen and left: the Miami script's "Travelers should check flight status and allow extra time", the officials' advice said in the script's own voice, which is advice and no statement of fact; the SK hynix script's "Large volumes are tied to Nvidia's Rubin Ultra platform", one analyst's reading that the second report repeats in its own voice with "likely", and the summary's "Analysts said" for that one analyst; the CXMT summary's "described in the sources as", the writer's working word in a published line, poor but not untrue; and the CXMT story's role, ESCALATION for a removal from a list, which is a role and the owner's. **The Cuba strikes story** has gained reports since its correction (47 now, version 11) and still reads as corrected. Fetched pages deleted. |
| 2026-12-29 | **The cyberattacks story's four corrections made by production (a scheduled run of 22:46 to 23:20 UTC on 28 Dec, on 2b592cf).** Built and tested by the run; four lines "corrected on the owner's word"; the story CORRECTED at version 5 in the state of 23:20 UTC, four revisions kept, four OWNER events. The published list of 23:20:08 UTC holds the story with its new headline, crawl, deck and script, and none of "South Korean payment systems" or "Hackers used AI tools". The owner told at 00:30 UTC on 29 Dec. **Staging:** a run asked for at 00:11 UTC on 29 Dec, the day's requests having reset; it is the first under the second repair prompt. |
| 2026-12-29 | **Production's six stories of 21:46 and 23:16 UTC on 28 Dec read for all three kinds, each beside the pages it was written from: four parts of three stories corrected under U-47.** The words before and after are in DEV-51's bullet "Found under U-47 on 29 Dec": a ministry given the report's own remark on the grid (India's renewable capacity, the script); three members given a fourth's call for testimony (Nevada's lawmakers, the deck); "the lawmakers" given what Democrats said, and lawmakers a party chair's words (Minnesota, Iowa and New Mexico, the script and the summary). Rehearsed on a copy of production's state of 23:20 UTC with the real pages, from a file and with the profile as committed: four parts made, three stories CORRECTED, the other 212 untouched, no model request. `production.json` names twenty-eight entries. 620 tests; four rule breaks seen to fail (the ministry given the grid again; the three calling for testimony again; the lawmakers given the Democrats' words; the summary not corrected). Pushed with the staging run skipped, one being in progress; production takes it at the run that starts about 01:50 UTC. **Read and found sound:** "Nebraska leaders respond to US airstrikes on Cuba" (every statement is its speaker's; the script's "others backed the strikes" rests on one congressman's statement and is a summing-up, left); "Wyoming Declared State of Emergency After Cyberattacks" (the order's number, the four attacks, the guard and the ranking stand in its pages); "Bomb cyclone hits East Coast" (each figure with the body the reports give it to). Seen and left: the Nevada summary's "according to the sources" and "The sources described", the writer's working word again; the Nevada script's "Nevada's congressional delegation is speaking out", where four of its members did. **For the owner, not a correction: three of the six are the statements of one state's politicians about the strikes on Cuba** (Nebraska; Nevada; Minnesota, Iowa and New Mexico), each passed by the gate as its own event, each written as its own story, and each a local station's round-up. Nothing in them is untrue. Whether a round of statements is an event that moves the plot is the gate's question and the owner's rule (U-10, U-11). Fetched pages deleted. |
| 2026-12-29 | **Staging's first run under the second repair prompt (00:11 to 01:10 UTC, on 2b592cf), read by hand; the step switched off.** The run wrote no story (three wait for their reports to be read alone). Trials, four stories, nothing changed: **Ukraine's truce:** its deck "Ukraine says Russian forces violated a Christmas ceasefire with drone strikes and shelling as the truce began." written again as "Ukraine's President Volodymyr Zelenskyy said Russian forces violated ..." and taken, the country kept as the second prompt asks; its sentence ending "according to The Associated Press" read "nowhere" and left. **Tamil Nadu's drought:** "The Tamil Nadu government declared 24 of the state's 38 districts drought-affected because of a deficit in the Northeast monsoon, according to government statements released on December 23, 2026." written again as "..., the report said." and taken. **The US chip bill:** nothing to try. **WhatsApp:** its "according to the report" sentence left. Five requests (the writer's first model busy, the second wrote both); 34 in the whole run. **Read beside the stories and their pages:** neither sentence taken was a fault, and the second rewrite is worse than what it replaces (DEV-56's bullet of this date). So `staging.json` sets the step and its trial off, with why, and `SpeakerRepairTest` pins that neither profile sets them. 620 tests; two rule breaks seen to fail. The push starts a staging run, the first with the step off. |
| 2026-12-29 | **Four corrections of 00:22 UTC made by production (run of 01:55 to 02:26 UTC on f1ebc53); staging's run with the repair step off; one more story corrected.** **Live.** Built and tested by the run; four lines "corrected on the owner's word"; the stories of India's renewable capacity, of Nevada's lawmakers and of Minnesota's, Iowa's and New Mexico's CORRECTED in the state of 02:26 UTC; the published list of 02:25:56 UTC holds all three with the four new texts and none of the old. **Staging (01:19 to 02:09 UTC on f1ebc53):** every job ok, `speaker_repair` skipped. It wrote no story, for the second run running: four clusters wait for their reports to be read alone (DEV-55), and the gate, with 255 clusters due and 100 read, read none alone in either run. Staging ran seldom on 28 Dec because its requests were used up, and what is due has piled up; a run was asked for at 02:57 UTC and more are to follow until it has caught up. If it does not, the reading alone needs its own place in the gate's turn. **Production's one new story, "US Stocks Dip After Airstrikes on Cuba" (00:44 UTC), read for all three kinds:** four parts corrected under U-52, the words in DEV-51's bullet of this date. Rehearsed on a copy of production's state of 02:26 UTC with the real pages, from a file and with the profile as committed: four parts made, two of them in the summary, the story CORRECTED, the other 215 untouched. `production.json` names thirty-two entries. 620 tests; four rule breaks seen to fail (the president ordering again; the controls coming into force; the chips given to the strikes; the summary's first part not corrected). Pushed with the staging run skipped, one being in progress; production takes it at the run that starts about 03:25 UTC. Fetched pages deleted. |
| 2026-12-29 | **The bench of known faults (DEV-57), its first slice: the cases and their reader.** Twenty-five stories of production's, fourteen with thirty-two faults that are corrections on record and eleven read and left; built by `tools/worldstate/build_judge_cases.py` from production's state of 02:26 UTC. `JudgeBench` reads it strictly. 622 tests; seven rule breaks seen to fail. No judge is asked anything yet: the job, the prompts and the count are the next slices. Pushed with the staging run skipped, one being in progress. |
| 2026-12-29 | **The stocks story's four corrections made by production (run of 03:21 to 03:54 UTC on 045b4a4), and one more story corrected.** **Live.** Built and tested by the run, the first build with the bench's test in it; four lines "corrected on the owner's word"; the story CORRECTED in the state of 04:58 UTC with four revisions kept; the published list of 04:58:03 UTC holds its new summary, script and world line and none of "Diaz-Canel ordered", "take effect on Friday" or "stock and chip prices". **Production's one new story, "US Naval Blockade Keeps 53 Iranian Tankers Stranded" (03:51 UTC), read for all three kinds beside both its reports:** two parts corrected under U-52, the words in DEV-51's bullet of this date. Rehearsed on a copy of production's state of 04:58 UTC with the real pages, from a file and with the profile as committed: two parts made, the story CORRECTED, the other 216 untouched. `production.json` names thirty-four entries. 622 tests; two rule breaks seen to fail. Pushed with the staging run skipped, one being in progress; production takes it at its next run. Fetched pages deleted. **Staging (02:57 to 03:50 UTC on f1ebc53):** no story again, the third run running: seven clusters wait for their reports to be read alone, and the gate, with 316 due and 80 read, read none alone. What is due grows from run to run (190, 255, 316), so more runs will not cure it: the readings alone need their own place in the gate's turn. A run was asked for at 05:56 UTC. |
| 2026-12-29 | **The bench's second slice: the job (DEV-57), on staging.** `judge_bench` puts six cases a run to the judge of who said what, each beside its pages read again and with every line of the story shown; what the judge says is kept in `bench_answer` (migration V22). Production's profile sets no number and the job says so there. 627 tests; eleven rule breaks seen to fail (a case asked about at every run; an unread case put to the judge; the day's ceiling kept as an answer; a run taking every case; a headline not shown; a summary shown whole; the switch not said; staging's number; production given one; a page's text kept; the table not made). The new step was run on a copy of production's state of 04:58 UTC: schema 22, an empty table, no fault of integrity or of a foreign key. The push starts a staging run, the first to ask the bench; its answers are to be read by hand before anything is counted. |
| 2026-12-29 | **The bench's first answers, and a fault they found (staging, 06:49 to 07:52 UTC on f2c6812).** `judge_bench` put six cases to the judge of who said what: six answers, six requests, eleven minutes. Read by hand, case by case, in DEV-57's bullet of this date: three of five faults of its kind put up, none of six of the kind it cannot read, five outlets given their own words, and one sentence that was a real fault on no record, now corrected with the sentence after it (DEV-51's bullet; `production.json` names thirty-six entries; rehearsed on a copy of production's state of 04:58 UTC with the real pages, from a file and with the profile as committed: both parts made, the script 59 words, the other stories untouched). **Staging itself** wrote no story again: the gate had 364 clusters due, read 90 and none alone. The next run was asked for at 07:53 UTC. |
| 2026-12-29 | **The tankers story's two corrections are live, and production's two stories of 06:18 UTC are read.** Production's run of 07:28 to 07:59 UTC built and tested on f2c6812, took its state to schema 22 (`bench_answer` empty there, `judge_bench` skipped: "put to no judge here") and made both parts (`corrected=2`); the story is CORRECTED, and the list generated at 07:58:26 UTC carries "... under the US naval blockade." and "An advocacy group says no crude tanker ...", with none of "tightening global oil supply" or "The shipping group says". **Read for all three kinds, nothing to correct:** "Tamil Nadu declares all 38 districts drought-hit, allocates Rs 6,000 crore" (three reports; The Hindu's and BusinessLine's read, and every line they can bear out stands; the reservoir figures, "officials said drinking water can be supplied ... only till April" and the minister's remark stood in the third report when the story was written, since the draft's check of numbers and names passed, and that page (bignewsnetwork.com, 440 words to the run) answers a request from here with a 403, so it is left alone and those two sentences are unread) and "Turkey's first nuclear reactor enters startup phase" (both reports read). **Seen and left for the owner:** the Turkish story's world line says "Turkey begins operating its first nuclear power plant, adding Russian-designed reactor capacity to the global electricity supply", where the reports have the first reactor's start-up begun and first power hoped for from the end of March; and its summary says plainly that Rosatom is discussing a stake with a Turkish company, which the report gives to Rosatom's chief, speaking of his own firm. The power-plants story's two parts (c1c2b8f, 08:01 UTC) are for production's next run, about 09:00 UTC. |
| 2026-12-29 | **The power-plants story's two corrections are made; the bench's second six; the readings alone come first on staging.** Production's run of 08:54 to 09:23 UTC made both parts of the script (`corrected=2`; the story is CORRECTED, version 5, and stands outside the reader's list by its first report). Production wrote no story between 06:19 and 09:23 UTC. **The bench** (staging's run of 07:53 to 09:09 UTC): six more cases, read by hand in DEV-57's two bullets of this date; no fault to correct among the eight lines put up besides, one left as wording. **Staging wrote no story again** (gate: 362 due, 100 read, none alone; seven clusters waiting for their readings), and the cause is found and fixed in DEV-55's bullet of this date: the clusters due used the gate's whole fifteen minutes, so the readings alone, made last, were never made. They are now made first for the stories that were waiting. 630 tests; five rule breaks seen to fail; the gate's turn run both ways on a copy of staging's state with a stand-in model that takes the time a request takes. The push starts a staging run, the first to read reports alone since 14:43 UTC on 28 Dec. |
| 2026-12-29 | **Staging writes again; the bench is read to twenty-four; one more correction.** Staging's run on 6100d70 (11:38 to 13:13 UTC): the gate's line shows `alone_first` 30 and `read_alone` 30, and the story job wrote four stories (DEV-55's bullet of this date). Production's runs since 11:53 UTC build and test on 6100d70, and its gate line is as before. **The bench:** twelve more cases read by hand (DEV-57's two bullets of this date): the base line finds six of the thirty-two known faults and one more, and cannot be the check by itself. **Production's two stories of 10:48 UTC, read for all three kinds.** "Gaza war death toll reached 75,000 despite ceasefire": both reports read (one with the engine's reader); nothing to correct; seen and left, the headline gives the health ministry's toll as plain fact, which the deck gives to the ministry. "Dewa expands Dubai clean energy storage with solar and battery projects": one sentence of the script corrected under U-52 (DEV-51's bullet of this date; `production.json` names thirty-seven entries; rehearsed on a copy of production's state of 12:27 UTC with the real pages, from a file and as committed: made, the script 43 words, the other 220 stories untouched; 630 tests; the new pin broken once and seen to fail). The next staging run was asked for at 13:14 UTC, for the bench's last case. |
| 2026-12-29 | **U-53: the owner's "Yes"; a story stays in the list for 72 hours from when it was written (DEV-58), both profiles.** The question had stood since 15:45 UTC on 28 Dec. `StoryPayload.listed` counts the ticker's window from a story's first report, its first writing or its last re-write from the reports of the act, whichever is latest; the console's count follows it. 631 tests; six rule breaks seen to fail (the writing does not count; a re-write does not count; a correction counts as a writing; the first report no longer counts; the console counts by the first report; the window's edge). The list as production would publish it was built from a copy of its state of 12:27 UTC at a clock of 13:40 UTC: 32 stories against 25, none lost, the seven gained at the foot of the list. The app is not changed. The push starts a staging run. |
| 2026-12-29 | **U-53 is live, and so is the Dubai story's correction.** A scheduled run of production built and tested on b35accb and published at 15:09:40 UTC. The list holds 34 stories: exactly the 34 its own state gives under DEV-58's rule (compared id by id; none missing, none besides), where the first report alone would give 27. The seven gained are the ticker's last seven cards: Maharashtra's drought, Pakistan and Al Jazeera, the India–UK trade deal, US life expectancy, Italy and the UN's refugee training, Tamil Nadu's 24 districts and the India–US trade talks. The ticker holds the same 34, and the manifest counts 34 live stories. The same run made the correction of the Dubai storage story's script (`corrected=1`; the story is CORRECTED, version 2; the list carries the new sentence and not the old). Staging's run on b35accb built, tested and ended in success at 15:21 UTC. Production wrote two stories since (13:55 and 14:40 UTC), still to be read. |
| 2026-12-29 | **The base line is read in full; a reader of every line is on the bench (DEV-57).** The twenty-fifth case and the base line's last count are in DEV-57's bullets of this date, with a limit they showed (a page changes after a story is written). `prompt.lines.v1` (`LinesJudge`) reads every line of a story for all three kinds and is put to the bench's cases on staging after the base line; it changes, holds and refuses nothing, and production's profile sets no number. 636 tests; ten rule breaks seen to fail. **Production's two stories of 13:55 and 14:40 UTC, read for all three kinds:** "Minimum Wages Increase in 16 States on January 1" (one report read; the other refuses by robots.txt and is left alone) and "US Sanctions Pressure Tightens on Cuba's GAESA Conglomerate" (its one report read): nothing to correct. Seen and left: the first's world line gives an institute's estimate of the workers affected without naming it, as its deck and script do name it; the second's world line calls the conglomerate "the financial backbone of Cuba's government", an expert's phrase in the report. **Staging** (two runs, 13:14 to 15:21 UTC): five more stories written; in the first, five reports read alone before the clusters; in the second none waited at its start, the gate's own passes were not read in its fifteen minutes, and one cluster waits for the next run. One of the five stories ("Emerge signs 25-year solar power deal ...") was written from two reports that the gate, reading each alone, had both turned down. The push starts a staging run, the first to ask the new reader. |
| 2026-12-29 | **The reader of every line: its first six answers, and two more corrections.** Staging's run on 517a515 (16:49 to 18:04 UTC) put six cases to `prompt.lines.v1`: six usable answers, read by hand in DEV-57's bullet of this date. Two of the four lines it put up besides the faults on record are real faults: a world line and a script's figure, corrected under U-52 (DEV-51's bullet of this date; `production.json` names thirty-nine entries; rehearsed on a copy of production's state of about 16:00 UTC with the real pages, from a file and as committed: both made, the other 221 stories untouched; 636 tests; both new pins broken once and seen to fail). The run also wrote two stories on staging. Staging has used 370 of its 400 requests of the day, so no further run is asked for before 00:00 UTC. |
| 2026-12-29 | **Two corrections live; production's six stories of the evening read; two more corrections.** Production's run of 19:52 to 20:22 UTC made both corrections of b39ad6e (`corrected=2`; the power-plants world line reads "Too early to say."; the list of 20:22:05 UTC carries the corrected script of the story of the Indian prime minister's year and not the old). **The six stories of 16:48 and 18:33 UTC**, read for all three kinds: four sound, two with one fault each, corrected under U-52 and U-47 (DEV-51's bullet of this date; `production.json` names forty-one entries; rehearsed on a copy of production's state of 20:22 UTC with the real pages, from a file and as committed: both made, the other 227 stories untouched; 636 tests; both new pins broken once and seen to fail). The six were written after the reader of every line was fixed, and what was found in them is set down in DEV-57 before any judge is shown them. |
| 2026-12-30 | **Two corrections live; three more stories read; two more corrections.** Production's scheduled run of 21:23 to 23:13 UTC on 29 Dec made both corrections of 72ecb16 at 22:15 UTC (`corrected=2`; both stories CORRECTED, version 2); the list of 23:41:04 UTC carries "In Uttar Pradesh, 238 locations" and "fire conditions, according to dailymail.com" and neither old sentence. **The three stories of 22:15 and 23:38 UTC**, read for all three kinds: two sound, one with two faults in its script, corrected under U-52 and U-47 (DEV-51's bullet of 30 Dec; `production.json` names forty-three entries; rehearsed on a copy of production's state of 23:41 UTC with the real pages, from a file and as committed: both made, the other 231 stories untouched; 636 tests; both new pins broken once and seen to fail). The three are fresh cases for the bench (DEV-57). Staging's first run of the day was asked for at 00:21 UTC: it puts cases 7 to 12 to the reader of every line. |
| 2026-12-30 | **The bench's second form.** `judge-cases.json` holds 36 cases and 43 faults in 19 stories, every correction on record among them (a test holds that both ways). A case in the bench is kept as it stands; eleven are new: two stories corrected on 29 Dec and the nine read by hand since the reader of every line was fixed. Each source carries its page's count of words and digest from when the story was written, each fault whether a judge's answer led the reader to it (three do), and the job keeps a digest of every page it reads. A case is a fair test of a judge when its story was written after the judge's prompt was fixed: 9 for the reader, 31 for the base line. The fair tests are asked first, the reader's before the base line's. 637 tests; twelve rules broken once and seen to fail; the builder run twice gives the same file. Staging only: it refuses and changes nothing. |
| 2026-12-30 | **The coal story's corrections live; the reader's first fair tests; five more corrections.** Production's run of 00:36 UTC made both corrections of e36e08f at 01:04 UTC (`corrected=2`; the story CORRECTED, version 3; the list of 03:03:25 UTC carries both new sentences and neither old). **Staging put 18 pairs to the judges in three runs** (00:57, 02:08, 02:59 UTC), each answer read by hand: the reader of every line on old cases 7 to 12 (6 of 15 faults put up) and on its nine fair tests (**3 of 4 faults put up**; six lines besides: two passages left, two set aside for a page that has changed, one real fault, one strict); the base line on three new cases (0 of 4). The digests kept since 9b48df2 work: 14 of 16 pages read as at writing. **Five corrections** (DEV-51's bullet of this hour): two that the reader led to, three found by hand in production's four stories of 02:28 and 03:00 UTC, which are set down as fresh cases before any judge sees them. `production.json` names forty-eight entries; the bench holds 40 cases and 48 faults; rehearsed on a copy of production's state of 03:03 UTC with the real pages, from a file and as committed: all five made, the other 232 stories untouched; 637 tests; five new pins broken once and seen to fail. |
| 2026-12-30 | **Five corrections live; the count; two more corrections.** Production's run of 03:59 UTC made the five corrections of fc2ea2f at 04:16 UTC (`corrected=5`; the four stories CORRECTED; the list and the ticker of 05:33:58 UTC carry the new words and none of the old). Staging put twelve more pairs to the judges (04:13, 05:05 UTC), each answer read by hand (DEV-57). **The count is built** (`tools/worldstate/score_judge_bench.py`, with one reader's readings on file): on its fair tests the reader of every line has put up 5 of 6 faults, and one line of the seven of a summary told as done; the base line 6 of 35, nearly all a speaker's. **Two corrections** in production's story of 04:16 UTC on the missiles on Kyiv (DEV-51): the president given the city authorities' advice (U-47), and four explosions that "hit" where one strike did (U-52). `production.json` names fifty entries; the bench holds 41 cases and 50 faults; rehearsed on a copy of production's state of 05:33 UTC with the real pages, from a file and as committed: both made, the other 236 stories untouched; a first wording was refused for the summary's length and shortened; 637 tests; two new pins broken once and seen to fail. |
| 2026-12-30 | **The Kyiv corrections live; twelve more answers read; two corrections.** Production's run of 07:46 UTC made both corrections of a0429fe at 08:06 UTC (`corrected=2`; the story CORRECTED, version 3; the list of 08:08:28 UTC carries both new sentences and neither old). Staging put twelve more pairs to the judges (07:10, 08:11 UTC), each answer read by hand (DEV-57): the reader put up the speaker's fault of its fourteenth fair test and passed that story's other fault; the base line put up none of four on five new cases; on six cases its writer had read, the reader put up one of six faults. **Two corrections** in production's story of 08:06 UTC on Singapore's cyber alert (DEV-51), found by hand beside twenty of its twenty-three reports: the alert dated by the day of a letter, and a breach called the most recent that was not. `production.json` names fifty-two entries; the bench holds 43 cases and 52 faults; rehearsed on a copy of production's state of 08:08 UTC with the real pages, from a file and as committed: both made, the other 238 stories untouched; two longer wordings were refused for the summary's length; 637 tests; two new pins broken once and seen to fail. The owner was asked at 06:45 UTC whether production should screen its new stories with the reader, changing and refusing nothing; no answer yet. |
| 2026-12-30 | **The reader of every line screens staging's new stories (DEV-59).** A job, `lines_screen`, and a table of its own (V23): each newly written story is put to the reader beside the pages it was written from, two a run on staging, and what it says is kept for a reading by hand. It changes, holds and refuses no story. A line that was passed keeps none of a page's words, because the state file is public. Production's profile does not set the key: that is the owner's word, asked at 06:45 UTC and not yet answered. 642 tests; eleven rules broken once and seen to fail; V23 applied to copies of both profiles' real states. |
| 2026-12-30 | **The Singapore corrections live; the new table in production; the screen's first rows.** Production's run of 10:25 UTC made both corrections of the Singapore story (corrected=2, CORRECTED v3; the list of 10:48:52 UTC carries "raised the alert on December 21" and neither the old sentence nor "Most recently"), applied V23 (its state whole, no row in the new table) and skipped the screen by name. It has written no story since 08:06 UTC. Staging's first run of the screen read two stories and put up two lines, one a real fault and one strict (DEV-59). The bench's two newest cases brought the reader's first false alarms on fair tests, four lines in two stories (DEV-57). A story's pages are now waited for up to six hours before it is set apart. 642 tests; five rules broken once and seen to fail. |
| 2026-12-30 | **The screen's second run; the reader's old cases 21 to 25.** Staging's run of 11:12 UTC: the screen read two more stories and put up four lines, all in one story and all as a minister's claim said as plain fact: one false alarm, two strict, one small real fault (DEV-59). Over two runs: 4 stories, 65 lines, 6 put up, 2 of them real faults, 3 strict, 1 a false alarm. The reader has answered 25 of its 27 other cases; one more reading filed (DEV-57). Production's profile is unchanged. |
| 2026-12-30 | **The bench answered in full; the screen's third run.** Staging's run of 12:22 UTC put the reader to the last two of its other cases, so all 43 cases are answered by both judges and every answer is read (DEV-57): on the sixteen stories written after its prompt was fixed the reader has put up 7 of 10 faults with 4 false alarms; the base line 7 of 41 with 10 on thirty-eight. The screen read two more of staging's stories and put up three lines, all three real faults of one kind, officials or a body given what the reports say in their own voice; over three runs 6 stories, 96 lines, 9 put up: 5 real, 3 strict, 1 false alarm (DEV-59). Production has written no story since 08:06 UTC and its profile is unchanged. |
| 2026-12-30 | **Production's one story of the afternoon read; a new case.** Production wrote one story between 08:06 and 15:34 UTC, Illinois's unemployment rate (14:03 UTC). Read beside its three reports it is sound in the three kinds, with four passages left, and it is the bench's forty-fourth case, set down before any judge saw it (DEV-57). It is also the first production story whose cluster held a copy (DEV-54): of two pages carrying one wire item one was passed over, and the story was written from the other and from a third outlet's own text. No correction; production's profile is unchanged. 642 tests; one rule broken once and seen to fail. |
| 2026-12-30 | **A repair made from the reader's findings, as a trial that changes nothing (DEV-60).** A job, `lines_mend`, a prompt of its own (`prompt.mend.v1`) and a table (V24): on staging, two published stories a run for which the screen has put a line up have those lines written again by the writer's model, checked as new words of a story are checked, and read once more by the reader; what came of each line is kept for a reading by hand. No story is changed. Production's profile sets nothing. 648 tests; twelve rules broken once and seen to fail; V24 applied to copies of both real states, and the job rehearsed on staging's with real pages and no model. The push starts a staging run, which builds and tests it; staging had used most of its requests of the day, so the first trials may wait for 00:00 UTC. |
| 2026-12-30 | **The forty-fourth case answered; the screen's fourth run; the repair trial built on staging.** Both judges answered the new case: the reader put up all four passages a reading by hand had left, and one false alarm; the base line three lines, two of them false alarms (DEV-57). The screen read two more of staging's stories and put up two crawls, one a small real fault and one a false alarm; over four runs 8 stories, 127 lines, 11 put up: 6 real, 3 strict, 2 false alarms, and one miss known (DEV-59). The repair trial passed its build and tests under Gradle and V24 was applied to staging's state; staging's requests of the day were used up, so no trial was made yet (DEV-60). Production has written no story since 14:03 UTC and its profile is unchanged. |
| 2026-12-30 | **Production on the new code; its evening story read; a new case.** Production's run of 17:59 UTC was its first on the head that carries the repair trial: it built and tested it, applied V24, and says by name that the trial, the screen, the bench and the judge are skipped there; its state of 18:36 UTC is at schema 24, whole, with no foreign key broken and no row in either new table. It wrote one story, Texas's rule on vaccine exemptions (18:33 UTC): read beside its three reports it is sound in the three kinds, with three passages left, and it is the bench's forty-fifth case (DEV-57). No correction; production's profile is unchanged. 648 tests; one rule broken once and seen to fail. |
| 2026-12-31 | **Seven stories of the evening read; eight corrections; a question for the owner.** Production wrote seven stories between 18:58 and 23:54 UTC on 30 Dec. Each was read beside all its reports. Four needed a correction, eight in all (DEV-51): a prime minister given the report's own statement; "experts" no report has, twice, and a count given to a company; a court said to have ordered what an office granted, in three fields; a secretary of state given the president's words. Three are sound. All seven are cases of the bench now: 52 cases, 60 faults (DEV-57). Two stories hold lines that a later report of the same story overtakes; that is none of the three kinds, so it is put to the owner. The repair trial's first real run was dispatched at 00:15 UTC. 648 tests; three rules broken once and seen to fail. |
