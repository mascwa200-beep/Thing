# Phases 0 to 2 against the specification

Audit of 24 December 2026, kept current as its items close. This file is written from the requirements index of
the engine's test suite (`tools/worldstate/render_audit.py`); change the index, not this file.

## Why

The owner was asked on 24 Dec whether to start the Live Ticker (Phase 3) while Phase 2's test sets were still
open, and answered: **"Not yet, we still need ti finish what's unfinished for the phases."** (U-25). This file
says what is unfinished.

## How it was made

Phase 0 read the specification and gave each of its 415 requirements a phase (`audit/digest-*.json`). 107 of
them fall in Phases 1 and 2, and G-01 to G-10 apply to every phase: 117 rows. Each was read against the
engine, its tests, the app and `DECISIONS.md`. A row names only tests that exist: `RequirementsTest` fails
otherwise.

| Status | Rows | Meaning |
|---|---|---|
| Done | 89 | Built, and held by the tests or the code named. |
| Deviation | 23 | Met another way, under the decision named. |
| Partly | 5 | Part is done. The note says what is left and whose it is. |
| Open | 0 | Unfinished, and the engineer's to finish. |
| Owner | 0 | Waits on the owner's word. |

## Each phase's "done when"

- **Phase 0.** Met: the plan was approved, and O-01, O-02 and O-11 were answered.
- **Phase 1.** Met on 15 Dec (the log): 50 runs in 48 hours with no failed job; 100 of 100 clusters grouped
  right; no duplicate after 50 runs. One part of its scope is not live: the Guardian (B2).
- **Phase 2.** Not met: one target of §21.2 is short.
  - *Golden-set targets (§21.2).* The gate's set meets them on the owner's 200 clusters (0.80 and 0.73 against
    0.80 and 0.70); on 96 fresh clusters its recall is 0.50. The story set is one hundred stories for the plot
    role, the world system and the magnitude (DEV-39), with the owner's labels (U-33 to U-36). Under the prompt
    production writes with it scores 0.68 on the plot role (target 0.75; a recorded deviation, U-40), **0.78 on
    the world system (0.85)**, 0.76 on the exact class of magnitude (0.70) and 1.00 within one class (0.95).
    Under the tenth prompt, on staging, the world system is 0.83 (U-38). Grounding and voice are held by the
    checks every draft passes.
  - *The spot-check.* 18 Dec: 800 numbers in 102 stories, none missing where every page could be read. 24 Dec:
    105 numbers in the ten newest stories, all found.
  - *Daily cost.* US$0.

## The order of what is left (U-26)

The owner approved the two blind labelers "only if everything is done from the phases, in the process and step by
step that needs to be done first before moving on". So what is left is taken in this order, one step at a time.

| Step | What | State |
|---|---|---|
| 1 | Phase 1's leftovers, which were the owner's to settle: the Guardian (B2), the tier list (B3), the wider re-write (B6), staging's own key (B8). | **Done 24 Dec** (U-27). Phase 1 has nothing open. |
| 2 | Phase 2's engineering: the urgent path (A4); media of uncertain origin (A5); the pass rate's chart and alert (A3); a held story's sources (A10), with one app build for A3 and A10; and, since U-28, sources in other languages (A11). | **Done 25 Dec.** A4, A3, A10, A11 and A5. Other languages (A11) are in both profiles since 25 Dec (U-31) and production's first runs with them are read. The fourth story prompt (A5) is in both profiles since 25 Dec (U-32), and production's first story under it is read. |
| 3 | Phase 2's questions for the owner: the pass band (B5), other languages (B4), the account's privacy setting (B7), production's move to the fourth story prompt (B9). | **Done 25 Dec.** The band (B5) and the privacy setting (B7) are settled, other languages (B4) answered "Build it now" (U-28), and production's move to the fourth story prompt (B9) answered "Move to story v4" (U-32). |
| 4 | The story test sets (B1): their design, the hundred stories, the two blind labelers (approved by U-26, to run last), the owner's correction, the scores against §21.2's targets. | **The sets are done 25 Dec:** the design (DEV-39), the hundred stories, four blind labelers, the owner's ruling and correction (U-33 to U-36); voice and grounding measured. The scores against §21.2's targets are step 5's. |
| 5 | Phase 2's done-when read again, and its demo to the owner (§20.2). | Open. **The scores** against the owner's labels (targets: plot role 0.75, world system 0.85, exact class of magnitude 0.70, within one class 0.95): as the stories were written 0.45, 0.78, 0.59 and 0.99; under the eighth story prompt, which production writes with since 27 Dec (U-39), 0.68, 0.78, 0.76 and 1.00; under the tenth, which carries the owner's ruling on the world system (U-38, DEV-47) and which staging writes with, 0.67, 0.83, 0.73 and 1.00. Both targets for the class are met. The plot role's miss is a recorded deviation (U-40, DEV-46). **The world system is the target left:** the tenth misses it by two stories in a hundred, and whether production moves to the tenth and whether what is left of the miss is a deviation are the owner's (asked 27 Dec). Measured and met on 25 Dec: the spot-check of a hundred published stories (no ungrounded number found; 35 numbers in ten stories not checkable from here), voice (100 of 100) and the cost (US$0 on all 4,025 requests on record). **Found on 27 Dec, outside the done-when:** none of §9.8's checks reads who said what, and production published one sentence that gives a minister another paragraph's fact; correcting a published story is §7.5 (HND-12), which the plan builds in Phase 7, so that is the owner's as well. The demo comes last. |

## Unfinished, and the engineer's to finish (0 of 11 still open)

| | Rows | What is owed | State |
|---|---|---|---|
| A1 | TST-10, TST-11 | Tests name the requirements they cover: an index of these 117 rows inside the test suite, which fails when a test it names is gone. | **Done 24 Dec.** `requirements-phases-0-2.json` in the test suite is the index, and `RequirementsTest` holds it. |
| A2 | TST-06, TST-07, TST-09, ARC-05 | One test that runs the whole pipeline on recorded fixtures, from the articles to the published story; runs it twice and finds nothing doubled; and computes the cost per story. | **Done 24 Dec.** `EndToEndTest`: one event from GDELT's file to the published story, then the same articles again. |
| A3 | PIP-11 | The pass rate by day in the manifest, an alert after three days outside the band, and the chart in the console. | **Done 24 Dec** (U-28; app build #2265). To see on the Pixel: the chart in the console. |
| A4 | PIP-38, EC-10 | The urgent path. Runs are hourly (DEV-03), so nothing can be synchronous: a likely TECTONIC cluster is written first in its run, and the deviation is recorded. | **Done 24 Dec** (DEV-33). Of production's 401 passed clusters 23 were urgent by the rule; one had waited 477 minutes for the writer. |
| A5 | ETH-09 | A story whose central evidence is an image, audio or video of uncertain origin is held unless a Tier 1 outlet or a primary source has verified it. It needs a new story prompt version, tried on staging first. | **Built 24 Dec** (DEV-34), and in both profiles since 25 Dec (U-32): staging and production write with `prompt.story.v4`. **Done 25 Dec:** production's first story under it (16:35 UTC) took one draft, was held for nothing and is read. |
| A6 | ARC-04, G-05 | Each job's time limit read from configuration. | **Done 24 Dec.** The owner's file holds the table (`jobs`); a name that is no job or a limit outside 1 to 45 minutes is refused. |
| A7 | TAX-22 | A place's country checked against the ISO 3166 list. | **Done 24 Dec.** Of the 338 places in production's stories one was not a country ("EU"). |
| A8 | ARC-20 | A restore drill for this phase: a daily copy brought back and read by the engine, and recorded. | **Done 24 Dec.** The copy of 24 Dec (01:23 UTC, 32 MB) was sound, needed no migration and gave the payloads. |
| A9 | SRC-11, G-07 | GDELT's and OpenRouter's terms read as they stand now, and recorded. | **Done 24 Dec** (F-05). The Guardian's page refused the request, so its terms stay with the owner (B2). One thing found is the owner's (B7). |
| A10 | PIP-34 | The sources and the draft of each held story in the console. | **Done 24 Dec** (U-28: reasons and sources, no draft; app build #2265). |
| A11 | EC-29 | Sources in other languages, built now on the owner's word (U-28): read GDELT's translated feed, put the headlines into English at US$0, and test the gate and the merge judge again on them. | **Done 25 Dec** (U-31; DEV-35, DEV-36, DEV-38): both profiles read the translated feed. The owner chose to wait for English (U-30): a report in another language corroborates, and no story is written from such reports alone. Production's first two runs with it are read and clean. The gate and the merge judge go on being read on translated headlines as they come. A translated headline says so in words wherever it is shown; a label of its own can come with a later app build. A wider list of outlets is the owner's to approve. |

## Unfinished, and the owner's

| | Rows | What is owed | State |
|---|---|---|---|
| B1 | TST-02 | The three story test sets. By the rule that whoever writes a prompt never labels its set alone, the draft labels need two blind labelers, which the owner has to approve; then the owner corrects them. | **Settled 25 Dec** (U-33 to U-36). Four blind labelers drafted the labels; the owner ruled that the role is judged by the world and not by the app's own list of storylines, checked the table of all hundred and settled the last three himself. The labels are in `golden/story-v1.json`, each pinned by a test. Voice and grounding, the two sets that need no labels, were measured on the hundred: 100 of 100, and nothing ungrounded found. |
| B2 | SRC-02 | The Guardian's terms have to be read before its reader is switched on, or the owner decides to leave it off. The terms page refuses automated readers. | **Settled 24 Dec** (U-27): "Leave it off". The Guardian's own API stays unused. |
| B3 | ETH-08 | The owner reviews the tier list for balance. | **Settled 24 Dec** (U-27): "Approve as it stands", with all 100 entries shown. |
| B4 | EC-29 | O-04 put sources in other languages in Phase 2. GDELT's translated feed is not read. Whether to build it now, and how the headlines get into English at US$0, is the owner's call. | **Answered 24 Dec** (U-28): "Build it now". It is the engineer's now (A11). |
| B5 | PIP-11 | The pass band. The specification's 5 to 20% does not fit the owner's gate: on 17 to 23 Dec it passed 4.3 to 8.3% of a day's clusters, and two of the seven days fell under 5%. | **Settled 24 Dec** (U-28): "3 to 15%". |
| B6 | PIP-07 | Whether a story is re-written on any material change, or only when the act arrives (DEV-19). | **Settled 24 Dec** (U-27): "Only when the act arrives". |
| B7 | ETH-16, PIP-17 | The OpenRouter account's privacy setting for free models: whether requests may go to providers that train on what they are sent. The engine keeps no article text, but it sends the writer the text of up to three public articles (F-05). | **Settled 24 Dec** (U-28): "Leave it as it is". |
| B8 | ARC-19 | A SHOULD. Staging shares production's one OpenRouter key; a key of its own needs a second account. Nothing is wrong with sharing it while both ceilings fit the account's allowance. | **Settled 24 Dec** (U-27): "Keep sharing". |
| B9 | ETH-09 | Production's move to the fourth story prompt, which asks about media of uncertain origin (DEV-34). Staging tries it first; the third prompt moved on the owner's word too (U-17). | **Settled 25 Dec** (U-32): "Move to story v4". Production writes with the fourth story prompt. |

Already with the owner before this audit: "certain" as "some"; the test set for local acts; production's merge
judge; production's models.

## Rests on a later phase, by the specification's own order

G-04 (the reader sees tag history: Phase 4), PIP-02 (a storyline's keyword group is kept by the codex job: Phase
4), PIP-35 and TAX-01 (linking stories to futures: Phase 6), CPY-07 (engine and what-if text: Phases 6 and 9),
EC-01 ("also carried by N outlets": the Sources panel, Phase 4), EC-05 (a notice to the phone: Phase 11).

## Every row

### General rules

| ID | Phase | Level | Requirement | Status | Note | Held by |
|---|---|---|---|---|---|---|
| G-01 | all | MUST | No API key, token or secret for any third-party service ships inside the mobile app. Every call to the Claude API, news APIs, market APIs and data APIs goes through the backend. | **Done** | The app reads public release files and holds no key; the engine's keys are Actions secrets and never reach a record. | `ModelClientTest.theKeyNeverReachesTheRecord`<br>`JobsTest.aSecretNeverReachesTheJobLog`<br>`IngestTest.aRefusalNeverQuotesTheKey` |
| G-02 | all | MUST | The app never states that a future event will happen. Forecasts are probabilities with dates (Chapter 17.3). | **Done** | For stories: forecast words are refused unless the sentence names who said it (U-16, DEV-23). Forecast screens are Phase 6. | `VoiceTest.theHouseVoiceRefusesJudgmentAndForecastWordsOutsideQuotes`<br>`VoiceTest.aForecastWordIsAllowedWhereTheSentenceSaysWhoSaidIt` |
| G-03 | all | MUST | Every factual claim shown to the reader traces to at least one stored source with a link the reader can open. | **Done** | Every story is published with its sources and their links, and the reader opens them; every number and name must stand in a source. | `StoryPayloadTest.theStoriesPayloadCarriesLabelsSourcesPlayersAndGroups`<br>`VoiceTest.everyFigureMustAppearInTheSources`<br>`VoiceTest.everyNamedWordMustAppearInTheSources` |
| G-04 | all | MUST | Every change the system makes to a published tag, odds figure or status is recorded with a time, a reason and the evidence, and the history is visible to the reader. Nothing is edited silently. | **Partly** | Every changed tag writes a tag_event and what a re-write replaces is kept. Showing that history to the reader is the Tag history panel (Phase 4). | `StoryRewriteTest.whatARewriteReplacesIsKeptWithItsPlayersAndGroups`<br>`StoriesTest.aStoryWrittenBeforeTheActIsRewrittenFromTheReportsOfTheAct` |
| G-05 | all | MUST | Model IDs, weights, thresholds, schedules and caps live in configuration (Appendix B.3), not scattered through code. | **Done** | Models, thresholds, caps and each job's time limit are configuration. | `ConfigTest.theDefaultsAreAppendixB3`<br>`ConfigTest.theOwnersFreeAnswerIsWhatARunUses`<br>`ConfigTest.theOwnersFileGivesEveryJobItsLimit` |
| G-06 | all | MUST | Generated text follows the plain-news voice rules in Chapter 17, including the magazine and broadcast formats. | **Done** | The voice rules of Chapter 17 are checks every draft has to pass. | `VoiceTest.theHouseVoiceRefusesJudgmentAndForecastWordsOutsideQuotes`<br>`StoriesTest.lengthsAndTheCrawlLabelAreChecked` |
| G-07 | all | MUST | Third-party terms are checked at integration time. Chapter 15 reflects what was verified in November 2026, and terms change. | **Done** | GDELT's and OpenRouter's terms were read on 24 Dec and are on record (F-05). The Guardian's own API is not used (U-27). | none |
| G-08 | all | SHOULD | Use the official Anthropic SDK on the backend and the current API documentation for headers, versions and parameters. | **Deviation** | F-01, DEV-05: the provider is OpenRouter's free models, so the Anthropic SDK is not used. | none |
| G-09 | all | SHOULD | Ship each phase behind a feature flag so the owner can turn the feature off without a release. | **Done** | Each phase has a flag, off unless the profile turns it on. | `HealthTest.everyPhaseIsOffAndListedInBuildOrder`<br>`ConfigTest.aPhaseTheConfigurationDoesNotMentionIsOff`<br>`ConfigTest.aMisspeltFlagIsRefusedRatherThanLeftOff` |
| G-10 | all | MUST | Personal profile data for the "for you" lens stays on the device (Chapter 8.6). | **Done** | Nothing about the reader leaves the phone. The "for you" lens itself is Phase 9. | none |

### Architecture (Chapter 12)

| ID | Phase | Level | Requirement | Status | Note | Held by |
|---|---|---|---|---|---|---|
| ARC-01 | 1 | MUST | A backend exists and holds every secret. | **Done** | GitHub Actions is the backend and its secrets store holds the keys. | `JobsTest.aSecretNeverReachesTheJobLog` |
| ARC-02 | 1 | MUST | Backend provides Postgres+vectors, scheduler, durable retrying queue, secrets store, HTTPS API, always-on worker. | **Deviation** | DEV-03: SQLite, static v1 files and hourly runs stand in for the database server, queue, API and worker. | none |
| ARC-03 | 1 | MUST | Backend option chosen after repository audit and approved by the owner (O-01). | **Done** | O-01: GitHub Actions, approved by the owner. | none |
| ARC-04 | 1 | MUST | Jobs run §12.4 schedules, timeouts and retries, from configuration. | **Deviation** | DEV-03, U-09: runs are hourly and a retry is the next run. Each job's time limit is read from configuration: the owner's file holds the table, and the story job's minutes are the owner's own (U-18). | `JobsTest.aJobsLimitIsTheOneConfigurationGivesIt`<br>`ConfigTest.theOwnersFileGivesEveryJobItsLimit`<br>`ConfigTest.theJobsTableIsReadStrictly`<br>`JobsTest.aJobCanSeeItsDeadline`<br>`StoryQueueTest.theJobsMinutesAreTheOwnersAndAreReadStrictly` |
| ARC-05 | 1 | MUST | Jobs idempotent: re-runs never duplicate stories, evidence or snapshots. | **Done** | Re-running stores nothing twice, job by job and for a whole run over the same input. | `EndToEndTest.fromGdeltsFileToThePublishedStoryAndTheSameInputAgainAddsNothing`<br>`IngestTest.aRerunReadsOnlyNewFilesAndStoresNothingTwice`<br>`IngestTest.anArticleIsStoredOnceWhateverAddressItArrivesUnder`<br>`ClusterTest.theJobSeedsJoinsAndBumpsAVersionOnce`<br>`GateTest.aPassedClusterIsNotGatedAgain`<br>`StoreTest.migratingTwiceDoesNothingTheSecondTime` |
| ARC-06 | 1 | MUST | API follows §12.5, versioned under /v1. | **Deviation** | DEV-03: the API is the set of static files named v1.*. | `HealthTest.payloadNamesCarryTheSchemaVersionAndNoSlash` |
| ARC-07 | 2 | MUST | Public read endpoints require no account. | **Done** | The payloads are public release files. | none |
| ARC-08 | 1 | MUST | Owner endpoints require owner authentication and are absent from the reader UI. | **Deviation** | DEV-03: there are no owner endpoints. The owner acts through the repository, and the console is a screen apart from the reader. | none |
| ARC-11 | 1 | MUST | Security measures and retention follow §12.7. | **Done** | Keys stay out of logs, job logs go after 90 days, and article text is never kept at all. Account tokens and rate limits belong to Phase 9. | `JobsTest.aSecretNeverReachesTheJobLog`<br>`RetentionTest.jobRunsAreKeptForNinetyDays`<br>`FetchTest.anArticleIsReadFromItsMainTextAndItsTextIsNeverKeptBeyondTheResult` |
| ARC-13 | 1 | MUST | Every job run records counts, timings, failures and cost. | **Done** |  | `JobsTest.aRunIsRecordedWithItsCountsTimesAndRun`<br>`JobsTest.aJobThatThrowsIsRecordedAsFailedAndTheNextJobStillRuns` |
| ARC-17 | 1 | MUST | All timestamps stored in UTC. | **Done** | Every stored time is UTC. | `RunTest.everyPayloadOfARunCarriesTheRunsOneTime` |
| ARC-18 | 1 | MUST | Database migrations are versioned and reversible. | **Done** |  | `StoreTest.everyStepDownRestoresTheSchemaBeforeIt`<br>`StoreTest.allTheWayDownLeavesNothingAndTheWayBackUpWorks` |
| ARC-19 | 1 | SHOULD | Staging mirrors production with its own keys and budget limits. | **Deviation** | U-27: a SHOULD, and by the owner's word staging keeps the shared OpenRouter key. It has its own profile, release, state and request ceiling. | `ModelClientTest.theTwoCeilingsTogetherFitTheAccountsAllowance` |
| ARC-20 | 1 | MUST | Daily restorable database backups, restore tested once per phase. | **Done** | A dated copy is saved each day and fourteen are kept. Phase 2's restore drill was made on 24 Dec: that day's copy, opened by the engine, was sound, needed no migration and gave the payloads (the log). No drill was recorded for Phase 1. | `StateTest.theDaysFirstSaveTakesASnapshotAndAFortnightIsKept`<br>`StateTest.withTheFileGoneTheNewestSnapshotIsRead`<br>`StateTest.aSavedStateFileIsRestoredWhole` |

### Data (Chapter 13)

| ID | Phase | Level | Requirement | Status | Note | Held by |
|---|---|---|---|---|---|---|
| DAT-01 | 1 | MUST | Source articles, stories and links stored per 13.2 | **Done** |  | `IngestTest.anArticleIsStoredOnceWhateverAddressItArrivesUnder`<br>`StoreTest.anEmptyFileMigratesToTheNewestSchema` |
| DAT-02 | 1 | MUST | Enumerations match 13.2 exactly and Chapter 10 taxonomy | **Done** |  | `StoreTest.anEnumerationRefusesAValueTheSpecDoesNotList` |
| DAT-03 | 2 | MUST | Stories store model IDs and prompt versions used | **Done** | Each story keeps the model and the prompt version that wrote it. | `StoriesTest.aPassedClusterBecomesALiveStoryInANewStoryline` |
| DAT-04 | 2 | MUST | Story status changes (CORRECTED, RETRACTED) never delete rows | **Done** | No job deletes a story: a folded or re-written one is kept whole. Correcting and retracting are owner actions of later phases. | `StoryFoldTest.aFoldedStoryIsReadNowhere`<br>`RetentionTest.articlesGoAFortnightAfterTheyWereFetchedUnlessAStoryUsesThem` |
| DAT-05 | 2 | MUST | Every tag change writes a tag_event | **Done** |  | `StoriesTest.aStoryWrittenBeforeTheActIsRewrittenFromTheReportsOfTheAct` |
| DAT-17 | 1 | MUST | Configuration stored with who changed it and when | **Deviation** | DEV-03: configuration is files in the repository, where git records who changed what and when. The table of §13.2 exists and is empty. | none |

### Pipeline (Chapter 9)

| ID | Phase | Level | Requirement | Status | Note | Held by |
|---|---|---|---|---|---|---|
| PIP-01 | 1 | MUST | Ingestion per 9.2 every 15 minutes with throttling and backoff | **Deviation** | DEV-03, DEV-07: an hourly run reads every 15-minute file since the last one, politely. | `IngestTest.thePacerKeepsTheGapBetweenRequests`<br>`IngestTest.aRefusedRequestWaitsAndTriesAgain`<br>`IngestTest.theFirstRunReadsTheLastThreeHoursOldestFirstAndKeepsMatchingHeadlines` |
| PIP-02 | 1 | MUST | Query sets per world system and per active storyline live in configuration | **Partly** | Each world system's keyword groups are configuration. A storyline's own group is "maintained by the codex job" (§9.2), which is Phase 4. | `IngestTest.keywordGroupsMatchHeadlinesByWholeWords` |
| PIP-03 | 1 | MUST | Every article normalized to a source_article with a license class | **Done** |  | `IngestTest.anArticleIsStoredOnceWhateverAddressItArrivesUnder` |
| PIP-04 | 1 | MUST | URL canonicalization per 9.3 step 1 | **Done** |  | `NormalizeTest.theHostIsLoweredAndWwwDropped`<br>`NormalizeTest.trackingParametersGoAndTheRestAreSorted`<br>`NormalizeTest.ampAndMobileVariantsMeetTheirOriginal` |
| PIP-05 | 1 | MUST | SimHash copy detection; copies count as one source | **Done** |  | `NormalizeTest.theSameTextIsACopyWhateverItsCaseAndPunctuation`<br>`ClusterTest.aCopyJoinsWhateverItsVectorSays` |
| PIP-06 | 1 | MUST | Event clustering: similarity, window, shared-entity rules; model tie-break in gray band | **Done** | With the merge judge added by DEV-15. | `ClusterTest.theSameEventNeedsTheThresholdAndASharedEntity`<br>`ClusterTest.theGrayBandNeedsTwoSharedEntities`<br>`ClusterTest.articlesMoreThan72HoursApartAreNotTheSameEvent`<br>`ClusterMergeTest.nothingMergesWithoutAnAnswerAndADifferentIsFinal` |
| PIP-07 | 1 | MUST | Developing stories attach within 7 days and re-write on material change | **Deviation** | U-27, DEV-19: attaching within seven days is as written. "Re-write on material change" is, by the owner's word, the re-write when the act arrives; no wider trigger is built. | `ClusterTest.aClusterTakesArticlesOnlyWithinSevenDaysOfItsFirst`<br>`StoryAttachTest.aClusterAtSimilarityWithASharedNameJoinsWithoutAskingAModel`<br>`StoriesTest.aStoryWrittenBeforeTheActIsRewrittenFromTheReportsOfTheAct` |
| PIP-08 | 1 | MUST | Independence defined per 9.3 step 5 | **Done** |  | `ClusterTest.independenceCountsOutletsWiresAndCopiesOnce`<br>`CorroborationTest.onlyIndependentReportingCounts` |
| PIP-10 | 2 | MUST | Gate runs on every new cluster with the 9.5 rubric | **Deviation** | U-10, U-11 (DEV-13, DEV-14): the gate judges by the owner's definition, on every cluster while it is in the ticker's window. | `GateTest.aClusterIsGatedOnceSettledAndWhileInTheTickersWindow`<br>`GateTest.requestsPerRunAreCappedNewestFirst` |
| PIP-11 | 2 | MUST | Gate pass rate charted; alert outside 5-20% for 3 consecutive days | **Deviation** | U-28: the band is the owner's, 3 to 15%, in place of 5 to 20%. Each run says whether the day's pass rate is in it and says ALERT after three whole days outside it; the console charts fourteen days of the rate against the band and shows the alert (app build #2265). | `GateTest.thePassRateIsJudgedAgainstTheBand`<br>`GateTest.theRunsGateLineSaysHowManyPassedAndWhetherTheRateIsInTheBand`<br>`GateTest.thePassRateIsCountedByDayForTheConsolesChart`<br>`GateTest.threeWholeDaysOutsideTheBandAreAnAlert`<br>`GateTest.theBandThePassRateIsJudgedAgainstIsTheOwners` |
| PIP-12 | 2 | MUST | Opinion and editorial content never used as a source of fact | **Done** |  | `GateTest.anOpinionPieceNeverPasses`<br>`IngestTest.opinionAndUnknownOutletsAreMarked` |
| PIP-15 | 2 | MUST | Source text fetched only where licensed or permitted by robots.txt and terms | **Done** |  | `FetchTest.robotsRulesFollowTheStandard`<br>`FetchTest.robotsIsReadOncePerHostAndAnUnreadableOneDisallowsEverything` |
| PIP-16 | 2 | MUST | At most 3 articles and 6,000 words each per story | **Done** |  | `FetchTest.theTextIsCappedAtTheConfiguredWords`<br>`FetchTest.theArticlesFetchedAreTheBestTiersFromDistinctOutlets` |
| PIP-17 | 2 | MUST | Fetched text deleted after 72 hours | **Done** | Stricter than asked: see ETH-16. | `FetchTest.onlyTheOutcomeWordsAndHashOfAFetchAreKept` |
| PIP-18 | 2 | MUST | No-source-text stories flagged; omit key figures not present in lead | **Done** |  | `StoriesTest.titlesOnlyNeedNoFigures` |
| PIP-20 | 2 | MUST | Owner maintains tier list; unknown domains default to Tier 3 | **Done** | The list is a file the owner can edit in the repository. | `NormalizeTest.theLongestMatchingEntryDecidesTheTier`<br>`IngestTest.opinionAndUnknownOutletsAreMarked` |
| PIP-21 | 2 | MUST | Publish, Unconfirmed and Hold outcomes follow 9.4 | **Done** |  | `CorroborationTest.theOutcomeFollowsTheTable`<br>`StoriesTest.thinSourcesPublishMarkedUnconfirmed`<br>`StoriesTest.aSingleTierThreeSourceIsHeldWithoutAskingAModel` |
| PIP-22 | 2 | MUST | TURNING_POINT/TECTONIC need two independent sources including one Tier 1 or primary | **Done** |  | `CorroborationTest.bigClaimsNeedTwoIndependentSourcesOneOfThemStrong`<br>`StoriesTest.bigClaimsWithoutStrongSourcesPublishLower`<br>`StoriesTest.aSecondaryTurningPointNeedsTheSameSources` |
| PIP-25 | 2 | MUST | Classify and write use Chapter 14 schemas with static context cached | **Deviation** | The schemas are Chapter 14's; caching is DEV-04. | `StoriesTest.theCannedDraftPasses` |
| PIP-30 | 2 | MUST | Every generated story passes schema, length, forbidden-word checks before publishing | **Done** |  | `StoriesTest.lengthsAndTheCrawlLabelAreChecked`<br>`StoriesTest.ungroundedNumbersNamesAndForbiddenWordsAreRefused` |
| PIP-31 | 2 | MUST | Numeric grounding per 9.8 | **Done** |  | `VoiceTest.everyFigureMustAppearInTheSources`<br>`VoiceTest.numbersAreReadAndNormalised`<br>`StoriesTest.aDraftIsNotRefusedForANumberTheSourcesWriteWithItsUnit` |
| PIP-32 | 2 | MUST | Entity grounding per 9.8 | **Done** |  | `VoiceTest.everyNamedWordMustAppearInTheSources`<br>`VoiceTest.aNameJoinedByAHyphenIsReadAsItsParts` |
| PIP-33 | 2 | MUST | One retry with failures listed; second failure HOLDs the story | **Done** | With DEV-19 for faults of form. | `StoriesTest.aDraftRefusedTwiceIsHeldWithItsReasonsAndNoStory`<br>`StoryRefusalTest.aHoldNamesEveryFaultOfTheDraftAndTheRetryReadsThemAll` |
| PIP-34 | 2 | MUST | Held stories shown in owner console with failure reasons, sources and draft | **Deviation** | U-28: held stories appear in the console with their reasons and their sources (app build #2265). By the owner's word no refused draft is kept or shown, because the console reads public files. | `StoryPayloadTest.thePipelineSummaryIsTheConsolesView`<br>`StoryPayloadTest.aHeldClustersReportsAreListedTheStrongestFirstAndAtMostSix` |
| PIP-35 | 2 | MUST | Publishing computes ticker base score and enqueues linking | **Partly** | The base score is computed at publishing. "Enqueues linking" is the evidence job of Phase 6. | `StoryPayloadTest.theBaseScoreAndItsRecencyFollowChapterThree` |
| PIP-38 | 2 | MUST | Urgent path processes likely TECTONIC stories synchronously | **Deviation** | DEV-33: runs are hourly (DEV-03), so nothing is synchronous. A cluster the gate passes with HIGH confidence as looking TECTONIC, with a Tier 1 or primary report of the act, is written first in its run, before the re-writes and before every other cluster. | `StoryQueueTest.aLikelyTectonicClusterWithAStrongSourceIsWrittenFirst`<br>`StoryQueueTest.onlyAHighConfidenceTectonicPassWithAStrongReportOfTheActIsUrgent`<br>`StoryRewriteTest.anUrgentClusterIsWrittenBeforeAReWriteIsTried`<br>`StoryRewriteTest.anUrgentClusterNoModelAnswersEndsTheRunsWriting` |
| PIP-39 | 2 | MUST | Budget alert and stop thresholds with 9.11 degradation order | **Deviation** | O-11: alert and stop are both US$0. See EC-26. | `BudgetTest.aFreeBudgetAllowsFreeCallsAndRefusesAnyCost`<br>`BudgetTest.aPaidBudgetAlertsThenStops` |
| PIP-40 | 1 | MUST | Every pipeline stage records counts, timings, failures and cost per run | **Done** |  | `JobsTest.aRunIsRecordedWithItsCountsTimesAndRun` |

### Taxonomy (Chapter 10)

| ID | Phase | Level | Requirement | Status | Note | Held by |
|---|---|---|---|---|---|---|
| TAX-01 | 2 | MUST | Stories categorized by plot role, world system, magnitude and futures fed | **Partly** | Role, system and magnitude are on every story. "The futures they feed" is Phase 6. | `StoryPayloadTest.theStoriesPayloadCarriesLabelsSourcesPlayersAndGroups` |
| TAX-02 | 2 | MUST | Seven plot roles and stored values exactly as 10.1 | **Done** |  | `StoreTest.anEnumerationRefusesAValueTheSpecDoesNotList`<br>`VoiceTest.theLabelsAreSeventeenTwosOwn` |
| TAX-03 | 2 | MUST | One primary role and at most one secondary role per story | **Done** | Read strictly from the draft. | `StoriesTest.theCannedDraftPasses` |
| TAX-04 | 2 | MUST | FALLOUT and REVERSAL stories link to the story they follow or undo | **Done** |  | `StoriesTest.falloutMustNameAnEarlierStoryFromTheCandidates` |
| TAX-05 | 2 | MUST | TURNING_POINT tags always start PROVISIONAL | **Done** | The schema's default, and the label POSSIBLE TURNING POINT. | `VoiceTest.theLabelsAreSeventeenTwosOwn` |
| TAX-10 | 2 | MUST | Ten world systems and stored values exactly as 10.2 | **Done** |  | `StoreTest.anEnumerationRefusesAValueTheSpecDoesNotList` |
| TAX-11 | 2 | MUST | One primary system and at most two secondary systems | **Done** | Read strictly from the draft: more than two secondary systems is a fault. | `StoriesTest.theCannedDraftPasses` |
| TAX-15 | 2 | MUST | Magnitude uses three-dimension rubric and class rules of 10.3 | **Done** |  | `VoiceTest.magnitudeFollowsTheRubric` |
| TAX-16 | 2 | MUST | TECTONIC requires breadth>=2 and durability>=2 as well as M>=7 | **Done** |  | `VoiceTest.magnitudeFollowsTheRubric` |
| TAX-20 | 2 | MUST | Groups, player kinds, places, sectors use 10.4 vocabularies | **Done** | A sector, group or player kind outside §10.4's lists is a fault of the draft. | `StoriesTest.theCannedDraftPasses` |
| TAX-21 | 2 | MUST | Private individuals never become power players | **Done** | A rule of the prompt. No automated check can tell a private person from a public one. | `StoryPromptTest.theShippedStoryPromptsKeepTheirText` |
| TAX-22 | 2 | MUST | Places use ISO 3166 codes | **Done** | A place's country has to be a real ISO 3166-1 code. On the retry a place that names none is left out (DEV-19). | `StoriesTest.aPlaceNamesARealCountryAndOnTheRetryOneThatDoesNotIsLeftOut` |
| TAX-30 | 2 | MUST | Vocabulary changes versioned; existing tags keep their assigned version | **Done** | The vocabularies are part of the prompt text, which is pinned by its digest: a change is a new prompt version, and each story keeps the version that wrote it. | `StoryPromptTest.theShippedStoryPromptsKeepTheirText` |

### Prompts and models (Chapter 14)

| ID | Phase | Level | Requirement | Status | Note | Held by |
|---|---|---|---|---|---|---|
| LLM-01 | 2 | MUST | Model assignments follow 14.1, model IDs in configuration | **Deviation** | F-01, DEV-05, DEV-16: the tiers name free models, in configuration. | `ModelClientTest.eachTierAsksItsOwnModelFirst`<br>`ConfigTest.aZeroStopRefusesAModelThatIsNotFree` |
| LLM-02 | 2 | MUST | Batch processing for every call not urgent path or resolution | **Deviation** | DEV-04: batch processing does not apply to the free models. | none |
| LLM-03 | 2 | MUST | House rules and other static context are cached prefixes | **Deviation** | DEV-04: prompt caching does not apply to the free models. | none |
| LLM-04 | 2 | MUST | Every call uses structured outputs with Chapter 14 types | **Done** | Every answer is a JSON object of its chapter's type, read strictly. | `ModelClientTest.aFencedOrWrappedObjectIsStillRead`<br>`GateTest.everyVerdictMustNameAClusterOfItsBatchExactlyOnce` |
| LLM-05 | 2 | MUST | Every output validated in code per 14.13 | **Done** |  | `StoriesTest.ungroundedNumbersNamesAndForbiddenWordsAreRefused`<br>`StoriesTest.lengthsAndTheCrawlLabelAreChecked` |
| LLM-06 | 2 | MUST | Model-returned IDs must appear in the candidates given | **Done** |  | `GateTest.everyVerdictMustNameAClusterOfItsBatchExactlyOnce`<br>`StoryAttachTest.theModelsAnswerMustNameACandidateOrNone`<br>`StoriesTest.falloutMustNameAnEarlierStoryFromTheCandidates`<br>`StoriesTest.aStorylineIsAnExistingOneOrAFullNewOne` |
| LLM-08 | 2 | MUST | Retry once with errors, then apply 14.13 fallback | **Done** | With DEV-19 for faults of form. | `ModelClientTest.aRefusedAnswerIsAskedForOnceMoreWithTheReasons`<br>`StoriesTest.aDraftRefusedTwiceIsHeldWithItsReasonsAndNoStory` |
| LLM-09 | 2 | MUST | Prompts versioned; outputs record model ID and prompt version | **Done** |  | `ModelClientTest.theTiersModelAnswersAndTheRequestIsRecorded`<br>`StoryPromptTest.theShippedStoryPromptsKeepTheirText`<br>`GateTest.theShippedGatePromptsKeepTheirText`<br>`ClusterMergeTest.theShippedMergePromptKeepsItsText` |
| LLM-10 | 2 | MUST | Prompt changes re-run their golden set before deployment | **Done** |  | `GoldenTest.aNewModelIsANewRun`<br>`GoldenTest.stagingScoresTheCandidateGateAndNoProfileGatesByIt` |
| LLM-14 | 2 | MUST | Model usage and cost recorded per job run | **Done** |  | `ModelClientTest.theTiersModelAnswersAndTheRequestIsRecorded`<br>`JobsTest.aRunIsRecordedWithItsCountsTimesAndRun` |

### Copy (Chapter 17)

| ID | Phase | Level | Requirement | Status | Note | Held by |
|---|---|---|---|---|---|---|
| CPY-01 | 2 | MUST | All reader-facing text is plain news with plot tags (Q2) | **Done** |  | `StoryPayloadTest.theStoriesPayloadCarriesLabelsSourcesPlayersAndGroups` |
| CPY-02 | 2 | MUST | Labels match §17.2 exactly | **Done** |  | `VoiceTest.theLabelsAreSeventeenTwosOwn` |
| CPY-03 | 2 | MUST | Generated text follows the six rules in §17.1 | **Done** | Rules 4 to 6 and the forbidden list are checked on every draft. Rules 1 to 3 are house rules in every prompt, in Chapter 14's own words, with no automated check; the owner's voice review (CPY-11) is Phase 11. Read on 25 Dec: one headline states flatly what its source's speaker called "highly likely", while its deck attributes it. | `VoiceTest.theHouseVoiceRefusesJudgmentAndForecastWordsOutsideQuotes`<br>`StoriesTest.lengthsAndTheCrawlLabelAreChecked` |
| CPY-04 | 2 | MUST | Automated forbidden-words check runs on every generated text before publishing | **Done** |  | `StoriesTest.ungroundedNumbersNamesAndForbiddenWordsAreRefused` |
| CPY-05 | 2 | MUST | 'Crisis' appears only when formally declared and attributed | **Done** |  | `VoiceTest.crisisNeedsAFormalDeclaration` |
| CPY-06 | 2 | MUST | Forecast language follows §17.3 | **Done** | For stories, with U-16's one exception (DEV-23). Forecast text is Phase 6. | `VoiceTest.aForecastWordIsAllowedWhereTheSentenceSaysWhoSaidIt` |
| CPY-07 | 2 | MUST | Automated certainty check flags forbidden forecast words in engine and what-if text | **Partly** | The check runs on every story. Engine and what-if text do not exist before Phases 6 and 9. | `VoiceTest.theHouseVoiceRefusesJudgmentAndForecastWordsOutsideQuotes` |
| CPY-12 | 2 | MUST | Direct quotes exempt from forbidden-words check but count toward one-quote limit | **Done** |  | `VoiceTest.theHouseVoiceRefusesJudgmentAndForecastWordsOutsideQuotes`<br>`StoriesTest.aQuoteMustBeWordForWordInItsSource` |

### Sources (Chapter 15)

| ID | Phase | Level | Requirement | Status | Note | Held by |
|---|---|---|---|---|---|---|
| SRC-01 | 1 | MUST | GDELT DOC 2.0 is the default discovery source, queried politely. | **Deviation** | DEV-07: GDELT's 15-minute GKG files, not the DOC 2.0 API. | `IngestTest.thePacerKeepsTheGapBetweenRequests` |
| SRC-02 | 1 | MUST | Guardian text used only under the terms of the key held. | **Deviation** | U-27: by the owner's word the Guardian's own API stays unused; its terms page refuses automated readers (F-05). Its reader is built and switched off, and Guardian articles arrive as headlines and links through GDELT. | `IngestTest.theGuardianIsSkippedWhileSwitchedOffOrWithoutAKey`<br>`IngestTest.theGuardiansArticlesAreReadAndItsOpinionMarked` |
| SRC-03 | 1 | MUST | NewsAPI.org free plan never used outside development. | **Done** | NewsAPI.org is not used anywhere. | none |
| SRC-11 | 1 | MUST | Every source's terms re-verified at integration and recorded in DECISIONS.md. | **Done** | GDELT's and OpenRouter's terms were read on 24 Dec and recorded (F-05); the credit GDELT asks for is in the clusters payload and the News tab. The Guardian's own API is not used (U-27). | `ClusterPayloadTest.aDayOfClustersIsListedTheLargestFirst` |

### Handle with care (Chapter 18)

| ID | Phase | Level | Requirement | Status | Note | Held by |
|---|---|---|---|---|---|---|
| ETH-07 | 2 | MUST | Generated text characterizes no political side. | **Done** | A house rule in every prompt. No automated check; the owner's monthly voice review (CPY-11) is Phase 11. | `StoryPromptTest.theShippedStoryPromptsKeepTheirText` |
| ETH-08 | 1 | MUST | Source tiers never depend on outlet politics; owner reviews list for balance. | **Done** | Tiers follow reach and editorial standards, never politics. The owner reviewed the list for balance on 24 Dec and approved it as it stands (U-27). | `NormalizeTest.theLongestMatchingEntryDecidesTheTier` |
| ETH-09 | 2 | MUST | Media of uncertain origin held unless verified by Tier 1 or primary source. | **Done** | DEV-34, U-32: built, and in both profiles: the writer is asked by the fourth story prompt and the engine holds the story unless a Tier 1 or primary source's own words say it was verified (A5). Staging writes with it since 24 Dec and production since 25 Dec, on the owner's word (U-32, B9). Production's first story under it was written at 16:35 UTC on 25 Dec, in one draft and with no hold, and was read by hand against the pages that answer. | `EndToEndTest.underProductionsProfileAStoryThatRestsOnUnverifiedMediaIsHeld`<br>`StoryMediaTest.onlyAStrongSourcesOwnWordsOfVerificationReleaseTheStory`<br>`StoryMediaTest.wordsThatSayItCouldNotBeVerifiedVerifyNothing`<br>`StoryMediaTest.aStoryThatRestsOnUnverifiedMediaIsHeldAndWrittenAgainWhenItsClusterGrows`<br>`StoryMediaTest.whatTheFirstDraftSaidOfMediaTheRetryCannotTakeBack`<br>`StoryRewriteTest.aReWriteThatRestsOnUnverifiedMediaReplacesNothing`<br>`StoryPromptTest.storyPromptFourIsThreeWithThePassageOnMediaAndItsField` |
| ETH-15 | 2 | MUST | At most one quote per story, under 15 words, attributed. | **Done** |  | `StoriesTest.aQuoteMustBeWordForWordInItsSource`<br>`StoriesTest.lengthsAndTheCrawlLabelAreChecked` |
| ETH-16 | 2 | MUST | Article text is deleted within 72 hours. | **Done** | Stricter than asked: the engine never stores article text, only its word count and hash. What a model's provider keeps of the text it is sent depends on the account's setting, which the owner leaves as it is (U-28, F-05). | `FetchTest.anArticleIsReadFromItsMainTextAndItsTextIsNeverKeptBeyondTheResult`<br>`FetchTest.onlyTheOutcomeWordsAndHashOfAFetchAreKept` |
| ETH-18 | 2 | MUST | Public figures described only through sourced facts. | **Done** |  | `VoiceTest.everyNamedWordMustAppearInTheSources` |

### Edge cases (Chapter 19)

| ID | Phase | Level | Requirement | Status | Note | Held by |
|---|---|---|---|---|---|---|
| EC-01 | 1 | EDGE | Syndicated text in 30 outlets = one source; 'also carried by 29 outlets.' | **Done** | Copies and wire text count as one source. The line "also carried by N outlets" belongs to the Sources panel (Phase 4). | `ClusterTest.independenceCountsOutletsWiresAndCopiesOnce`<br>`ClusterTest.aCopyJoinsWhateverItsVectorSays` |
| EC-02 | 2 | EDGE | Conflicting figures: attribute both; higher-tier figure; may publish Unconfirmed. | **Done** | House rule 3 of §14.2 is in every story prompt, and each key figure is attributed. No automated check reads it. | `StoryPromptTest.theShippedStoryPromptsKeepTheirText` |
| EC-03 | 2 | EDGE | Developing story attaches within 7 days; rewrite on material change; version increments; tags logged. | **Done** |  | `StoriesTest.aStoryWrittenBeforeTheActIsRewrittenFromTheReportsOfTheAct`<br>`StoryRewriteTest.whatARewriteReplacesIsKeptWithItsPlayersAndGroups` |
| EC-05 | 1 | EDGE | Source down: others continue; owner alerted after 6 hours; nothing shown to readers. | **Done** | One failing source does not stop the rest, and three failed runs in a row read DEGRADED in the console. A notice to the phone is Phase 11. | `JobsTest.aJobThatThrowsIsRecordedAsFailedAndTheNextJobStillRuns`<br>`HealthTest.aJobFailingThreeRunsInARowDegradesHealth` |
| EC-06 | 2 | EDGE | Claude API errors: retry with backoff; urgent stories wait; ticker serves cache. | **Done** | A model that does not answer is passed over, paused for once, and asked again at the next run. | `ModelClientTest.aBusyModelHandsOnToTheNextOne`<br>`ModelClientTest.whenNoModelAnswersItPausesOnceThenGivesUp` |
| EC-07 | 2 | EDGE | Malformed model output: one retry with errors, then the task's fallback. | **Done** |  | `ModelClientTest.aRefusedAnswerIsAskedForOnceMoreWithTheReasons`<br>`ModelClientTest.aSecondRefusalIsAFailureNotAThirdRequest` |
| EC-08 | 2 | EDGE | Summary number not in sources: retry, then HOLD for owner. | **Done** |  | `StoriesTest.aDraftRefusedTwiceIsHeldWithItsReasonsAndNoStory` |
| EC-09 | 2 | EDGE | Paywalled text: use title and lead; flag limited text; no figures beyond lead. | **Done** |  | `StoriesTest.titlesOnlyNeedNoFigures` |
| EC-10 | 2 | EDGE | TECTONIC at 03:00: urgent path synchronous; notifications respect quiet hours. | **Deviation** | DEV-33: see PIP-38. Notices that respect quiet hours belong to Phase 11. | `StoryQueueTest.aLikelyTectonicClusterWithAStrongSourceIsWrittenFirst`<br>`StoryRewriteTest.anUrgentClusterIsWrittenBeforeAReWriteIsTried` |
| EC-26 | 2 | EDGE | Daily budget stop reached: degrade in §9.11 order; owner alerted. | **Deviation** | O-11: the stop is US$0, so any cost stops model work and the day's request ceiling reads DEGRADED. §9.11's order names jobs of later phases. | `BudgetTest.onAFreeBudgetAnyRecordedCostStopsSpending`<br>`ModelClientTest.theDaysCeilingIsKept`<br>`RunTest.aRunInWhichNoModelAnswersSaysSoAndReadsDegraded` |
| EC-29 | 2 | EDGE | Non-English first report: use GDELT translation; English summary crediting original outlet. | **Deviation** | U-28, U-30, U-31, DEV-35, DEV-36, DEV-38: GDELT's translated feed is read for the outlets of the tier list, on staging since 24 Dec and in production since 25 Dec (the owner, U-31), and each headline is put into English and stored with the one it was made from. Such a report is clustered, gated, shown as a source and counted as corroboration; an outlet's edition in another language is stored as the outlet, and is no second source beside the outlet's own report. The deviation is the owner's (U-30, "Wait for English"): no story is written from reports in another language alone. The cluster is held until a report in English joins it, and so is an act that only such reports tell of. Production's first two runs with the feed are read (25 Dec): 29 headlines put into English, 28 faithfully, 7 kept, none written from, and the first such hold made. Left to the owner: a wider list of outlets than the tier list's. | `IngestTest.theFileListNamesTheNewestEnglishFile`<br>`TranslateTest.anEditionInAnotherLanguageIsStoredAsItsOutlet`<br>`TranslateTest.aNumberCopiedInTheOriginalsMarksIsWrittenAsEnglishWritesIt`<br>`TranslateTest.afterANotYetAnActReportedOnlyInTranslationWaitsForEnglish`<br>`EndToEndTest.aReportInAnotherLanguageCorroboratesTheStoryAndTheWriterDoesNotReadIt`<br>`TranslateTest.onlyTheHeadlinesOfOutletsWithATierThatGdeltsReadingFlagsArePutIntoEnglish`<br>`TranslateTest.theQuarterHoursOfARunAreAskedAboutTogether`<br>`TranslateTest.whenNoModelAnswersTheQuarterHourWaitsForTheNextRun`<br>`TranslateTest.anAnswerHasToGiveEveryHeadlineOneLineOfEnglish`<br>`TranslateTest.theWriterIsGivenNoTranslatedReportAndAClusterOfTranslationsWaits`<br>`TranslateTest.aTranslatedHeadlineSaysSoWhereverAPayloadShowsIt`<br>`StoryLanguageTest.aReportInAnotherLanguageIsReadInItsOwnWordsAndTheStoryIsWrittenInEnglish`<br>`StoryLanguageTest.theTranslatedHeadlineGroundsNeitherANumberNorAName`<br>`StoryLanguageTest.whatGdeltCallsAPersonGroundsNoName` |

### Proof (Chapter 21)

| ID | Phase | Level | Requirement | Status | Note | Held by |
|---|---|---|---|---|---|---|
| TST-02 | 2 | MUST | Golden sets exist, owner-corrected, with §21.2 targets. | **Done** | The gate's set exists and is the owner's (U-13). The three story sets (plot role, world system, magnitude) are one hundred stories (story-v1, DEV-39) whose labels are the owner's since 25 Dec: four blind labelers drafted them, the role under the owner's ruling that a story about something already going on in the world is judged by that (U-33), and the owner checked the table and settled the last three (U-36). Every label is pinned by a test. Voice and grounding, the two sets that need no labels, were measured on the same hundred: 100 of 100, and no number or name that no page holds. Whether the targets are met is Phase 2's done-when (step 5). | `GoldenTest.theBundledSetHoldsTwoHundredClustersAsTheGateReadsThem`<br>`GoldenStoryTest.theSetIsNotPutToAPromptBeforeItsLabelsAreFixed`<br>`GoldenStoryTest.theBundledStorySetHoldsAHundredStoriesAndNoArticleText`<br>`GoldenStoryTest.theScoreCountsAgreementOnRoleSystemAndTheClassOfMagnitude` |
| TST-03 | 2 | MUST | Golden sets re-run on every prompt or model change (LLM-10). | **Done** |  | `GoldenTest.aNewModelIsANewRun`<br>`GoldenTest.theSetAlsoRunsUnderTheEarlierDefinitionsThatAreNamed`<br>`GoldenStoryTest.eachCaseIsPutOnceToTheDeployedStoryPromptAndTheNamedModel` |
| TST-06 | 2 | MUST | End-to-end fixture tests per §21.5. | **Done** | On fixtures of articles, pages and model answers. Market responses belong to Phase 8. | `EndToEndTest.fromGdeltsFileToThePublishedStoryAndTheSameInputAgainAddsNothing` |
| TST-07 | 1 | MUST | Job idempotency tests. | **Done** |  | `EndToEndTest.fromGdeltsFileToThePublishedStoryAndTheSameInputAgainAddsNothing`<br>`IngestTest.aRerunReadsOnlyNewFilesAndStoresNothingTwice`<br>`ClusterTest.theJobSeedsJoinsAndBumpsAVersionOnce` |
| TST-09 | 2 | MUST | Cost regression check: fail build if cost per story rises over 25%. | **Done** | Under O-11 a story costs US$0, and the test fails on any recorded cost. It also fails when a story takes over 25% more model requests than the two on record. | `EndToEndTest.fromGdeltsFileToThePublishedStoryAndTheSameInputAgainAddsNothing` |
| TST-10 | 1 | MUST | Tests reference the requirement IDs they cover. | **Done** | By an index inside the test suite: each of these rows names the tests that hold it, and a row cannot name a test that does not exist. This file is written from that index. | `RequirementsTest.everyTestTheIndexNamesExists`<br>`RequirementsTest.theIndexHoldsEveryRequirementOfPhasesZeroToTwoOnce` |
| TST-11 | 1 | MUST | Each phase's acceptance criteria verified by tests where automatable. | **Done** | What can be automated is: no duplicates and the cost of a story (the end-to-end test), and the golden targets, scored by the golden runs. Phase 1's 48 hours and both spot-checks were made by hand and are in the log. | `EndToEndTest.fromGdeltsFileToThePublishedStoryAndTheSameInputAgainAddsNothing`<br>`GoldenTest.precisionAndRecallCountOnlyTheAnsweredCases` |
