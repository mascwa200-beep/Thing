# World State, 19 December 2026: one place, one name

The day before is `2026-12-18-world-state-u20.md`. Decisions are in `docs/world-state/DECISIONS.md`.

## Production's night (22:38 UTC on 18 Dec to 08:01 UTC on 19 Dec, read at 08:30)

Seven runs, every job OK; the state file passes its integrity and foreign-key checks.

- **Requests:** 448 on 18 Dec in all. 120 of 19 Dec's 600 by 08:01 UTC; ten answers came back cut off and
  were asked again with more room (merge 7, gate 2, story 1).
- **The gate** passed 30 of 396 verdicts and called 73 "not yet". **Merges:** 197.
- **Stories: 116.** Four were written: "Rubio determines Somali refugees without green cards may be deported",
  "FDA approves first multi-cancer blood test for adults 50 and older", and the day's sanctions on Cuba
  **twice** (the next section).
- **A re-write, at 23:48 UTC:** "US measles cases top 7,828 this year, CDC says" became "US measles cases hit
  9,210, highest since 1991; elimination status lost". It still names what the replaced headline named, and
  `rewrites_strayed` has not appeared. A second re-write, of the India–US story, was refused at three runs
  ("will" with no speaker; a summary of 311, then 228, then 222 words), so by the rule it is tried again only
  when its reports have doubled.
- **The writer:** 23 answered drafts, 5 passed; story prompt v3 stands at 47 of 179 in production. Among the
  18 refusals (a draft can carry several faults): a summary over its limit 6, "will" with no speaker 6, a
  crawl over its 90 characters 5, a script of five sentences 2, and once each "certain" (the Georgia Power
  draft again, where it means "some"), a name not in the sources ("Korean"), a headline of 93 characters and
  an unknown sector.
- **The first reading of `2542e3f`** (a summary refused for its length is told "Cut it to 198 words or
  fewer"): of three first drafts refused for it, two retries landed inside the limit (238 and 223 words came
  back passing) and one did not (311 came back at 228). Both such retries of 18 Dec had come back over.
- **Joins: ten, each read by its headline against its story's.** None is to a different event. One went to a
  poorer home than it had: a 33-article round-up of India's three trade deals joined the story on the
  India–Canada tariff cuts and not the round-up story. "U.S. Population Grows at Lowest Rate in History"
  joined the story whose headlines write "US": the reading of 18 Dec at work.
- **Merges, the 13 newest read by headline and outlet:** 12 one event and one wrong, of the known kind: a
  Washington State paper's "King tides could bring minor flooding to area shorelines next week" with two
  California outlets' coastal-flooding forecasts.

## The story written twice

- **What happened.** At 01:15 and 01:16 UTC the writer passed two drafts, and production published "US expands
  sanctions on Cuban financial, manufacturing, energy entities" and "US imposes new sanctions on Cuban
  financial, manufacturing, energy entities". Later reports have since joined each of the two.
- **Why.** The first story's cluster held "United States Expands Sanctions Targeting Cuban Regime, Including
  State and Private Enterprises" and "SecState Rubio Sanctions 'Individuals' and State-Owned 'Entities'
  Enabling Cuban Repression". The second cluster held "Cuba's GDP collapses, US imposes new sanctions: What we
  know". The two stand at 0.83 to each other, over the clusterer's own 0.82. A cluster is offered a story only
  where their headlines share a name (DEV-11), and as headlines were read "Cuba" and "Cuban" are two names, as
  are "US" and "United States" (whose two words name nothing by themselves). They shared nothing, so the second
  was not offered the first, no question was put to the judge, and it was written as its own story.
- **It is the third duplicate of this kind in three days,** each from a different way of writing one name: a
  cluster that named nothing (the Nigeria grid, 18 Dec, published), "U.S." beside "US" (life expectancy,
  18 Dec, caught by the writer's own failures), and now a country beside its adjective.

## One place, one name (`47b95cb`)

- **The table.** `worldstate/places.txt` lists 213 places by the 488 names headlines give them: a country, its
  adjective and its people, and for some the other names in use ("Britain", "Holland", "Burma", "DRC"). A
  handful of regions are listed so that their names are not read as a country's ("Latin American" is not the
  United States).
- **The reading (`Places.named`).** A name is matched as the file writes it, capitals included: "US" is the
  country and "us" is not, and "turkey" in small letters is no place. Where one name holds another the longer
  is read ("South Sudanese" is not Sudan; "Guinea-Bissau" is not Guinea). A plural in "s" and a possessive are
  read as the name. The words of one name stand together.
- **Where it is used.** `EntityExtractor.ofHeadline` adds each place's id to what it already reads, so a
  headline can only gain names, and only `StoryAttach` reads headlines that way. The story check on a draft
  and the clusterer read as before. So "Kyrgyz" in a draft is still not grounded by "Kyrgyzstan" in its
  sources: that would loosen a check, which is the owner's to say.
- **Checked before the push:** 420 tests (three new, their values read from the shipped function first); seven
  rule breaks on a copy of the engine, each seen to fail (the table not read; the shorter name tried first;
  small letters taken as the same word; a plural of one word and of a longer name not read; anything allowed
  between a name's words; a name listed twice accepted), the copy intact afterwards; the suite on an export of
  the commit.
- **Dry run on a copy of production's state after its run of 08:00 UTC.** Of 429 passed clusters with no story
  none is waiting. The decision changes for three held clusters, each by being put to the judge where it had no
  candidate at all. One is plainly the case the table is for: "UK plans to house more asylum seekers in wealthy
  areas" stands at 0.78 to the story "UK plans to house more asylum seekers in wealthier areas", whose sources
  write "Britain". The other two would cost a question each and get a "none" (an Israeli arms story at 0.53 to
  the Iran sanctions story; an article on America's data centres at 0.50 to the story of the hacked agencies).
- **What it does not mend.** The two Cuba stories stand: a cluster with a story never merges, and nothing
  folds one story into another. The same holds for the second Nigeria grid story and the round-up of the three
  trade deals. A way to fold one story into another is owed, and how it is decided (the judge, or the owner
  from the console) is a question for the owner.

## A crawl or a headline refused for its length is told what to cut it to (`5fc835c`)

- Five of the night's 18 refusals were a crawl over its 90 characters, and one of 99 came back from its retry
  at 93, having been told only the limit. The refusal now names a mark a tenth inside it, as the summary's
  does: "Cut it to 81 or fewer, counting its role label." The same for a headline. Both limits are where they
  were (90 characters pass, 91 are refused) and no prompt's text changes.
- 421 tests (one new, two pinned wordings updated); four rule breaks, each seen to fail, two of them moving a
  limit itself.

## Production's first run on the place table, and a third duplicate (read at 09:45 UTC)

- The run of 08:57 UTC: every job OK. Its three joins were the judge's and each is the same event by its
  headline: the Woolworths attack (179 articles) onto the story of Australia's cyberattacks, a report on who
  gains from the India–US deal onto that story, and "ECB hikes rates by a quarter point" onto the ECB story.
  Staging's run on `5fc835c` ended without a failed job.
- **The same run wrote a second story on the unemployment cyberattacks:** "AI-driven cyberattacks hit
  unemployment systems in 17+ US states", from five reports of states restoring their systems. That cluster
  stands at 0.83 to "Cyberattacks disrupt unemployment systems in over two dozen US states" (40 sources). Four of
  its five headlines name nothing, and the fifth, in title case, gives the one name "Cyberattack"; the story's
  headlines write "Cyberattacks" and name states. No name was shared, so the judge was shown only a farther
  story that did share one, and said no.

## At the clusterer's own similarity the judge is asked, name or no name (DEV-27, `10731d3`)

- **The pattern.** Three duplicates in three days, each at 0.83 or more to the story of its own event, each
  from a name written two ways. Two were mended by reading headlines better. A third way turned up the next
  morning, so the rule itself is narrowed where it failed.
- **The change.** At 0.82 or more a story is a candidate whether or not a name is shared. With no name in common
  nothing joins on closeness alone: the fast model is asked, and its "none" or its silence leaves the cluster a
  story of its own. The closest candidate decides what costs no request.
- **Measured before it.** Passed clusters that stand at 0.50 or more to a story and share a name with none: 60
  between 0.50 and 0.70, ten between 0.70 and 0.82, none at 0.82 or more today. Of the ten, five to seven are
  the same event by their headlines and three are another thing of the same kind (two other wind farms beside
  the Hornsea 3 story; an explainer beside the hacked-agencies story). So the band under 0.82 is left alone
  until the judges see the outlets.
- **Checked:** 423 tests; three rule breaks each seen to fail; on a copy of production's state the story at 0.83
  is now among that cluster's candidates, and over the 427 passed clusters with no story no decision changes.
- **Three pairs of stories now stand for one event each** (the Nigeria grid, the Cuba sanctions, the
  unemployment cyberattacks), beside the round-up of the three trade deals.

## Production's day (read at 20:30 UTC)

- Seven runs since 10:27 UTC, every job OK. 283 of the day's 600 requests: 255 answered, 21 cut off and asked
  again with more room, 7 refused (the next section).
- **Stories: 120, eight published on 19 Dec.** Three since the morning: "Supreme Court of Canada rules Quebec
  random traffic stops unconstitutional", "AI cyberattacks intensify against banks amid cash stockpiling" and
  "Delhi Assembly passes resolution congratulating Narendra Modi on trade deals". The last is a local body's
  resolution with no consequence beyond its chamber, and gate v4 passed it: one more case for the owner's
  ruling on local acts (U-21). Story prompt v3 stands at 51 of 190 answered drafts.
- **Joins: six, each the same event by its headline, each sharing a place with its story** (India and the US
  twice, the EU and Russia, the US and Iran, the US and Cuba, the US and Vietnam). No cluster has yet stood at
  0.82 to a story without a shared name, so DEV-27 has not been used.
- **Merges: 185.** Of nine of the newest, read by headline and outlet: seven one event, one doubtful, and one
  wrong: a report on Australian supermarkets restocking after the Woolworths attack joined the breach at the
  loyalty vendor Yotpo, as "the same wave of cyberattacks".
- No draft was refused for a length today, so there is no second reading of the marks.

## The writer's model refuses (from 17:21 UTC)

- Every request to the main model since 17:21 UTC, seven in all, came back 400 from its provider: "DEGRADED
  function cannot be invoked". The fast model behind it in the tier wrote instead: two stories, three answers
  cut off at the 16,000-token cap, two drafts refused by the checks.
- OpenRouter's public list still shows the model, so this is an outage at the provider and not a withdrawal.
  Nothing is changed: the tier's second model is doing the work, and production's models move only on the
  owner's word. While it lasts, stories come at the fast model's rate, and each draft costs one refused request.

## The public state file kept the provider's account id (F-04, `b9e6343`)

- **Found** in those refusals. OpenRouter ends a refusal with the id of the account it was sent from; the engine
  kept the first 300 characters of the error as the request's note; the state file is an asset of a public
  release. So the id stood in the public state files from 16 Dec: 16 notes in production, 19 on staging.
- **What it is.** An identifier, not a key. No key was ever kept (it is redacted before any text is stored), and
  the published payloads never held the id.
- **The fix.** Text kept from an answer loses an account's id before it is cut to length (`withoutAccountIds`,
  in `excerpt`): the field in whatever form it stands, and an id standing alone. A run cleans the notes already
  stored as its first act and rebuilds the file; the daily clean-up does the same.
- **Checked:** 426 tests (three new, one of them an end-to-end run that searches the saved file's bytes); on
  copies of both real state files 16 and 19 notes are cleaned and neither file's bytes hold the id or any id of
  that shape afterwards.
- **One rule break did not fail, and is not counted:** with the rebuild of the file removed, the end-to-end test
  still passed, and on a copy of production's state the ids were gone from the bytes without it (the new text
  is written over the old). The rebuild stays as a safeguard. No test shows it is needed.
- **Left for the owner:** the snapshots of 17, 18 and 19 Dec on each data release hold the notes as they were,
  and age out 14 days after they were taken.
- **Confirmed at 21:34 UTC.** Production's run of 21:08 UTC and staging's run on `b9e6343` each cleaned their
  state: neither live file's bytes hold an id of that shape, no note keeps a value for the field (18 and 27
  notes now read "[removed]", the two and eight refusals of those runs among them), and both files pass their
  integrity check. The writer's model was still refusing in both runs.

## Two stories of one event are folded into one (U-23, DEV-28, `e28f3db`)

The owner answered the open question at about 23:00 UTC: **"Fold on the judge's word"**.

**Measured first**, on production's state of 21:27 UTC (119 stories in the seven-day attach window). By the
articles they rest on, 64 pairs stand at 0.70 or more, and about forty of them are a trade deal and its
follow-ups. By their own headlines, 17 pairs stand at 0.70 or more:

| Headlines | Sources | The two stories (sources) | Reading |
|---|---|---|---|
| 0.97 | 0.96 | "Japan city appeals ruling on overseas same-sex marriage" (2) / "Japanese city appeals ruling recognising…" (2) | one event |
| 0.94 | 0.89 | the two Cuba sanctions stories (3 / 5) | one event |
| 0.94 | 0.63 | "India and EU sign landmark free trade agreement covering 99.5% of trade" (41) / "…99.5% of exports" (2) | one event |
| 0.87 | 0.83 | "Cyberattacks disrupt unemployment systems in over two dozen US states" (40) / "AI-driven cyberattacks hit unemployment systems in 17+ US states" (5) | one event |
| 0.87 | 0.89 | "India and US sign interim trade agreement targeting $500 billion by 2030" (181) / "India-US interim trade deal signed…" (23) | one event |
| 0.81 | 0.70 | "Textiles and auto parts seen as top gainers from India-Canada tariff cuts" (43) / "India-Canada tariff cuts lift textile and footwear shares" (2) | the judge's to say |
| 0.81 | 0.83 | "EU countries agree 22nd Russia sanctions package" (11) / "EU adopts 22nd Russia sanctions package…" (3) | not asked: only the second rests on the act |
| 0.80 | 0.79 | the two Census stories (21 / 4) | one event |
| 0.80 | 0.36 | "Four states sue to halt new AI model development until safety proven" (37) / "Four states sue major AI companies over high-risk systems safety" (4) | one event |
| 0.79 | 0.73 | the two Nigeria grid stories (22 / 2) | one event |
| 0.77 | 0.71 | "Congress advances bill to track Nvidia AI chips…" (2) / "Nvidia suspends China shipments of AI chips that met US rules" (4) | two events |
| 0.75 | 0.65 | "AI cyberattacks disrupt state services across more than two dozen states" (7) / the 17+ states story (5) | the judge's to say |
| 0.73 | 0.80 | "India-US trade deal in final stages, signing may take months" (12) / the signing (181) | a lead-up and its outcome |
| 0.73 | 0.75 | the state-services story (7) / the unemployment-systems story (40) | the judge's to say |
| 0.72 | 0.72 | "Iran orders forces to challenge US naval blockade" (3) / "Iran launches operations to break US naval blockade…" (2) | the judge's to say |
| 0.71 | 0.72 | the "final stages" story (12) / "India-US interim trade deal signed…" (23) | not asked: one names the other as what it follows from |
| 0.71 | 0.74 | "India, US may announce substantial completion of trade deal at G20" (17) / the "final stages" story (12) | two lead-ups of one deal |

So the headline is the measure, and fifteen pairs are asked. Staging's state gives eight, three stories headed
"US population growth slows to record low" among them (headlines 1.00 and 0.93, sources 0.67 to 0.85).

**What was built** is DEV-28 in `docs/world-state/DECISIONS.md`: migration V13 (`story_fold`, `story_apart`),
`StoryFold`, and the `fold` job after the story job. In short: the attach judge is asked its own question about
each pair, the closest headlines first, six a run; on "same" the story with fewer sources is folded into the one
with more, which takes its sources and its clusters; the folded story is kept whole and read nowhere; a fold is
taken apart by naming the folded story in `pipeline.story_unfold`. Staging has the switch; production does not
yet.

**One thing differs from what the owner was told:** the fuller story stands, not the earlier one. In three of
the fifteen pairs the earlier story is the smaller.

**Checked:** 445 tests (19 new), 39 rule breaks each seen to fail, and the job run on copies of both real
state files behind a made-up judge that says "same" to everything: 13 folds in three runs on production's (216
seconds for six questions at the 36 seconds a real one takes) and 6 on staging's. Integrity and foreign keys
sound, no folded story's source missing from its survivor, no cluster left pointing at a folded story, no
Unconfirmed mark changed, no re-write newly due. Then every fold was taken apart, the last first: stories,
story sources (1,838 and 935 rows) and clusters (6,954 and 5,580) were row for row as before.

**On the phone**, two of production's fifteen pairs are among the 36 stories of the last 72 hours: the Cuba
sanctions and the Census figures. The Nigeria grid and the unemployment pairs are older than that already.

**Found on the way, not changed:** "Four states sue major AI companies over high-risk systems safety" rests on
four articles headed "Trump willing to export more AI chips to China, Beijing state media reports" and "The
Latest: Beijing says Trump told Xi…". The page the writer read was a live page that carried several items, and
the story is about another item than the page's headline. Every check passed, because the text was there. A
story's sources then do not head its event, which is how this pair came to stand at 0.36 by its sources.

**Staging's first run with it (00:01 to 00:40 UTC on 20 Dec, `e28f3db`).** Migration V13 applied, every job OK.
The fold job found seven pairs, not the eight of the evening before: "Canada and India conclude trade
negotiations" had left the seven-day window, and the story job of that run had written "India signs trade deals
with US, Canada and EU". It asked five questions in 45 seconds (the judge answered each at once, 600 to 1,050
tokens):

| Headlines | Sources | Folded (sources) | Into (sources after) | The judge |
|---|---|---|---|---|
| 1.00 | 0.67 | "US population growth slows to record low" (3) | "US population growth slows to record low" (31) | same |
| 0.95 | 0.58 | "India signs trade deals with US, Canada and EU" (2), written at 00:30 in that run | "India signs three trade deals with EU, US, Canada" (12) | same |
| 0.93 | 0.86 | "US population growth slows to record low, census shows" (6) | the same survivor (31) | same |
| 0.75 | 0.84 | "Canada and India reach trade deal" (2) | "Canada and India conclude CEPA negotiations, agree tariff cuts" (8) | same |
| 0.72 | 0.72 | "India signs three trade deals with EU, US, Canada" | "India and EU sign free trade agreement covering $27 trillion market" | different: "the story only covers an India-EU free trade agreement" |

All five answers are right by the headlines. The two pairs left over were between stories that had just been
folded. No Unconfirmed mark changed; the folded stories' rows and own sources are as they were; their clusters
belong to the survivors; and the published stories hold "US population growth slows to record low" once, with 31
sources, where there were three. The second telling of the three deals was folded nine minutes after it was
written and never published.

**Not tested on staging:** the pair that most needed a "different", "Canada and India conclude trade
negotiations" (151 sources) beside "India and US conclude bilateral trade agreement negotiations" (184), was not
asked, because the first had left the window. Production holds no pair of two large stories.

**Production's switch (`337f46d`, 00:47 UTC on 20 Dec).** `production.json` sets `story_fold`; the engine is
unchanged. Three rule breaks each seen to fail, and the job on a copy of production's newest state (saved 23:49
UTC) under its own profile: the same 15 pairs, 13 folds over three runs behind the made-up judge, everything
sound, and all taken apart again row for row. Production's run of 00:45 UTC had started two minutes before the
push, so its first questions go out at the run after, about 02:15 UTC.

**Production's first folds (its run of 01:15 UTC on 20 Dec, read at 02:10).** GitHub's own schedule started that
run an hour before the chain would have, so it was the first with the switch. The fold job found the 15 pairs
and asked six in 52 seconds:

| Headlines | Folded (sources) | Into (sources after) | The judge |
|---|---|---|---|
| 0.97 | "Japanese city appeals ruling recognising overseas same-sex marriage" (2) | "Japan city appeals ruling on overseas same-sex marriage" (4) | same: both are Amagasaki's appeal |
| 0.94 | "US expands sanctions on Cuban financial, manufacturing, energy entities" (3) | "US imposes new sanctions on Cuban…" (8) | same |
| 0.94 | "India and EU sign free trade agreement covering 99.5% of exports" (2) | "India and EU sign landmark free trade agreement covering 99.5% of trade" | no answer: the provider answered 502 twice |
| 0.87 | "AI-driven cyberattacks hit unemployment systems in 17+ US states" (5) | "Cyberattacks disrupt unemployment systems in over two dozen US states" (45) | same |
| 0.87 | "India-US interim trade deal signed, $500 billion target set for 2030" (23) | "India and US sign interim trade agreement targeting $500 billion by 2030" (204) | same |
| 0.81 | "India-Canada tariff cuts lift textile and footwear shares" (2) | "Textiles and auto parts seen as top gainers from India-Canada tariff cuts" | different: named shares that rose, beside an analysis of who stands to gain |

The four folds are right and the "different" is a fair reading. The question that got no answer settled
nothing and did not hold up the three behind it, which is what that rule is for; the model behind the judge is
still refusing every request. No Unconfirmed mark changed, the four folded rows are as they were, and the
published stories hold none of them: of the four, the Cuba sanctions are on the phone's 72 hours and now show
once. Nine pairs wait for the next runs, the two Census stories among them (a tenth held a story that has
since been folded).

**Production's other nine pairs (its runs of 02:37 and 03:43 UTC on 20 Dec, read at 08:30).**

| Headlines | Folded (sources) | Into (sources after) | The judge |
|---|---|---|---|
| 0.94 | "India and EU sign free trade agreement covering 99.5% of exports" (2) | "India and EU sign landmark free trade agreement covering 99.5% of trade" (43) | same (unanswered the run before) |
| 0.80 | "US net migration turns negative for first time in decades, Census says" (4) | "US population growth slows to 0.15% as net migration turns negative" (25) | same |
| 0.80 | "Four states sue major AI companies over high-risk systems safety" (4) | "Four states sue to halt new AI model development until safety proven" (41) | same: "the cluster's first title describes the same lawsuit…, while the other cluster titles concern a separate Trump-China AI chip export report" |
| 0.79 | "Nigeria national grid collapses, generation drops to zero" (2) | "Nigeria nationwide blackout after national grid collapses" (24) | same |
| 0.77 | "Congress advances bill to track Nvidia AI chips and prevent diversion to China" | "Nvidia suspends China shipments of AI chips that met US rules" | different: other actors, other act |
| 0.73 | "India-US trade deal in final stages, signing may take months" | "India and US sign interim trade agreement targeting $500 billion by 2030" | different: awaiting signing, against signed |
| 0.73 | "AI cyberattacks disrupt state services across more than two dozen states" (7) | "Cyberattacks disrupt unemployment systems in over two dozen US states" (52) | same |
| 0.72 | "Iran launches operations to break US naval blockade in Strait of Hormuz" (2) | "Iran orders forces to challenge US naval blockade" (5) | same |
| 0.71 | "India-US trade deal in final stages, signing may take months" | "India, US may announce substantial completion of trade deal at G20" | different: two statements on two occasions |

The fifteen pairs are settled: ten folds, four kept apart, and one that fell away when its story was folded.
Where the headlines left doubt the stories' own summaries were read. The two Iran stories report the same
statement by the same official (the General Staff's first order to break the blockade), one under an outlet's
headline that calls it "launch operations". The state-services story opens with the attacks on 17 states'
unemployment systems. So all ten are one event told twice. The judge keeps a lead-up and its outcome apart as
stories, and both stay. In the "Four states" fold it leaned on the folded story's own headline, which is why
that headline is shown to it first. Since 04:50 UTC four runs have found no pair. 18 requests in all, 14
answered. The published stories hold none of the ten; 114 of 124 stories stand.

## The split check after three days of merging (20 Dec, U-11 point 6)

`tools/worldstate/split_check.py` on production's state of 07:57 UTC on 20 Dec (6,941 clusters), with the seed
and the three neighbours of the first check. Read by headlines, **12 of 100** sampled clusters are a fragment of
an event another cluster reports, four of them close calls. Before merging it was 41 of 100, about ten close
(staging's state of 16 Dec).

- **By age.** 65 of the sample were first seen before 17 Dec, when production began merging, and 11 of the 12
  fragments are among those: most were out of the 72-hour window by then, and two have a story, which never
  merges. Of the 35 first seen since, **one** is a fragment, and the judge had been asked about it and said
  "different" (a bank's data breach beside a report of two banks' breaches).
- **Without reading.** A neighbour at 0.82 or more: 6 of 100 (6 before); at 0.75: 15 (20); at 0.55: 72 (68).
  These bounds barely move, because most close neighbours are another thing of the same kind (data centre
  disputes in other towns, other provinces' inflation, another state's bird flu at 0.87), which is right to
  keep apart.
- **What is left is mostly the judge's caution.** Canada's warning on cyberattacks stands in two clusters (19
  and 43 articles): asked on 19 Dec, the judge said the headlines "span different dates and describe different
  claims". The Houthi drone attack on Riyadh and the two reports of one economist's remarks were kept apart the
  same way.
- **What it means.** For news that has arrived since merging runs, about one cluster in 35 still splits an
  event, where four in ten did. The 35 are a small sample, and the week of 16 Dec, with one trade deal filling
  the stream, was high for an ordinary week.

**Production's night besides** (21:27 UTC on 19 Dec to 07:57 on 20 Dec): 11 runs, 65 jobs OK and 36 skipped, none
failed; 99 of the day's 600 requests. Two stories written, both by the fast model and both Unconfirmed: the
writer's own model has refused every request since 17:21 UTC on 19 Dec (its last answer was at 11:46). As the
writer the fast model gave three drafts that passed, two the checks refused and five cut off at the 16,000
cap. "Ebola cases rise to 13,423 with 6,714 deaths, Africa CDC says" is a later count of the outbreak that a
story of 14 Dec reported at 13,037; they are two stories, since nothing re-writes a story for a later figure
(PIP-07's wider re-write, the owner's to settle). Two clusters joined a story (first written here as three; one had only gained articles): one on the Somali refugees
ruling, and one of an ambassador's remarks on the India–US deal, which joined the deal's story. Of the ten
newest merges one is wrong, as its outlets show: holiday weather in Maine with Southern California's.

## Done the next evening: the outlets are in the merge sets (`a8974b1`, 20 Dec)

`merge-v4` and `merge-live-v4` are the third sets with their pairs, labels and lead-up sides unchanged, and under
each headline the outlets it stood under, as production's and staging's state files held them on 20 Dec: 599 of
599 headlines found by title and minute (38 under several outlets) and 685 of 685 (59). All outlets of a
headline are listed, in order. They are fixed before any prompt is written. Nothing reads them yet: no prompt, no
profile. The labels were made from headlines alone, and a pair that reads differently once its outlets are
seen still changes only through two blind labelers and the owner's word. 446 tests (one new), four rule breaks
each seen to fail. Next is the prompt that shows the outlets, on staging first.

**Production on 20 Dec, 07:57 to 20:16 UTC:** 12 runs, no failed job, 247 of 600 requests. The fold job found no
pair in any run. Three stories, all by the fast model ("Afghan central bank lifts customer banking
restrictions", "Iran orders one-day government shutdown to save energy", "Russia and Ukraine Agree to Holiday
Ceasefires and Prisoner Swap", which is a later act than the Christmas pause Russia announced on 14 Dec). The
writer's own model refused nine more requests and has answered nothing since 11:46 UTC on 19 Dec. Three
clusters joined a story, none to a different event. Joins are now read by comparing two copies of the state,
which agrees with the story job's own count; the morning's reading had counted clusters that were only
touched. One older join, of 19 Dec, is doubtful: a minister's remarks on India's three trade deals under the
story of who gains from the India–Canada tariff cuts.

## 21 to 23 Dec: a wrong join, and two days unread

The check-in of 21 Dec read the night and was cut off before it wrote anything down; the session came back on
23 Dec at 16:05 UTC. No check-in ran in between. This section is both readings.

**The wrong join (21 Dec, 02:30 UTC).** A cluster of two reports on the US naval blockade of Iran joined the
story "Iran orders forces to challenge US naval blockade" of 15 Dec. They are the same standoff and another
event: one report is Iran demanding the blockade's end, the other that the blockade lets 122 ships pass for
humanitarian aid. The gate had called the first a lead-up on 19 Dec, so only the second became a source of the
story. It is a Tier 1 outlet's article, and one Tier 1 source is what §9.4 asks for, so the story went from
Unconfirmed to confirmed on a report that does not carry its act.

*Corrected on 23 Dec.* This paragraph first said that the attach judge had been asked and had called them one
event, at 0.63. That was wrong. The cluster joined without a question, at the clusterer's own similarity; the
0.63 was a measure of my own, and the judge's one answer in that job was about another cluster. The whole
account is two sections down.

**Merges that night.** Two of the five newest were wrong. 198 reports of the Pope welcoming the holiday
ceasefire were merged with one report of the prisoner exchange, and the gate then turned the merged cluster
down; the exchange has its story from another cluster. And a Bermuda paper's piece on insurers was merged with
a Minnesota paper's on two state health exchanges, which the outlets show at once.

**Production, 08:21 UTC on 21 Dec to 14:48 on 23 Dec.** 42 runs, no failed job, 292, 357 and 209 requests on
the three days. The writer's own model answers again since about 03:00 UTC on 22 Dec; it had refused every
request for some 58 hours. 28 stories were written, 156 in all, of which 144 stand. In that time the usual
model passed 17 of 92 drafts. The fast model, while it stood in, passed 12 of 19, and over the whole outage 19
of 48 with 16 cut off at the cap: where its answer is not cut off it passes more often than the usual model
does.

**The fold** was asked three times in 42 runs, and all three answers read right. "Hornsea 3 offshore wind farm
starts generating electricity" was folded into the story of 18 Dec five minutes after it was written, so it was
never published twice. The measles story of 9,210 cases (21 sources) was folded into "US Measles Cases Pass
9,000 as Deaths Reach 22" (62 sources), written minutes before from the same CDC count. "India finalizes three
major trade deals with Canada, US, EU" was kept apart from "India announces trade deals with US, Canada, EU and
Czech Republic after Modi tour". Twelve folds so far, none wrong.

**Joins.** 14 in the two days, by comparing two copies of the state, which is also the story job's own count.
One joined cluster of 62 is itself a lump: reports of the chip export bill with reports of chips stolen in
Taiwan, which is the merge judge's doing; the join to the story of the bill is right. No story's mark changed
from Unconfirmed to confirmed.

*Corrected on 23 Dec.* This first said that none of the 14 was to a different event. One was: the second
blockade cluster joined the Iran story at 09:42 on 21 Dec, while that story still told of Iran's order. I had
read it against the headline the story has now, which is the re-written one. The other 13 stand as read.

## What the wrong join did, and two fixes (DEV-29 `e23b630`, DEV-30 `8f8adfb`; 23 Dec)

**What happened**, from the job records and from the engine's own measure on the state rebuilt as it was.

| 21 Dec, UTC | What |
|---|---|
| 02:29 | The gate passes a cluster of two reports on the blockade, first seen on 19 Dec. |
| 02:30 | The story job joins it to "Iran orders forces to challenge US naval blockade" **without a question**: 0.823 against the bar of 0.82, the names "iran" and "us" in common, first reported 102 hours after the story. Its Tier 1 article confirms the story. |
| 02:30, 03:59, 05:24 | The story is from before the gate required the act, and a gate that does has now passed one of its clusters, so by DEV-19 it is due for a re-write. Three tries are refused by the checks. |
| 09:29 | The gate passes a second cluster: 174 ships redirected, seven vessels disabled. |
| 09:42 | It joins the same story without a question, at 0.833 and 150 hours after the story's first report; the first wrong source had moved the story's place toward it. The story's reports have doubled, so the re-write is tried once more, and passes. |

The story now reads "174 Vessels Redirected, 122 Allowed in Iran Blockade", on the three reports that joined that
day. The guard on re-writes asks that the new text name what the old headline named, and both events name Iran
and the US. The story of Iran's order, with its eight sources, is kept in `story_revision`. The telling folded
into it on 20 Dec ("Iran launches operations to break US naval blockade in Strait of Hormuz") is hidden, as
every folded story is. Both were older than the 72 hours the phone shows. What stands under the id is a right
story of the blockade's enforcement.

**Two readings of mine were wrong.** On 21 Dec I put the join down to the attach judge, from a closeness I had
computed myself and from the one question answered in that job. And on 23 Dec I read the second join against
the headline the story has now. So: a join is read against the headline the story had then, and its closeness
is taken from `StoryAttach.candidates` on the state rebuilt, never from a script of mine.

**DEV-30: the join without a question has §9.3's window again.** Step 3 calls two reports one event at 0.82
"within a 72-hour window" with a shared name, and step 4 attaches by step 3. The story-level step had the 0.82
and the name and had left the window out. Now a cluster first reported more than 72 hours from the story's first
report joins only on the attach judge's answer. On the two states rebuilt as they were, both clusters are put to
the judge. Of the 184 joins in production's state of 23 Dec, 58 would still be made without a question, 116 were
asked anyway, 5 stand under the floor now, and 5 more would be asked: later coverage of one sanctions package
and two trade deals, among them the doubtful join recorded on 20 Dec. About one more question a day. 453 tests,
and five rule breaks each seen to fail.

**DEV-29: a join can be taken apart.** `pipeline.story_unjoin` names clusters. The story job takes each out of
the story it joined before it settles anything: the story loses those sources and §9.4 counts again, the cluster
is taken up like any passed cluster, and `story_join_apart` (migration V14) keeps the two apart for good, in
the attach step and in the fold. 14 rule breaks each seen to fail.

**It names nothing.** It was built for the first blockade cluster. The dry run on a copy of production's state
showed the re-write: that cluster's report is now a rightful source of the story that stands there, and taking
it out would have made a right story Unconfirmed. Production's data was not changed.

**What could be given back.** Taking the fold of 20 Dec apart would let the smaller telling of Iran's order
stand again, with two Tier 3 sources, Unconfirmed. Tried on a copy, it leaves the state sound. That is the
owner's to say.

**Can it happen again?** Not this way. A re-write is due only for a story written before the gate required the
act, and none of those can still be joined: none was first reported in the last seven days. And a late cluster
no longer joins on closeness alone.

**Staging's first run on the un-join (`e23b630`, 16:24 to 16:53 UTC on 23 Dec).** Every job OK, migration V14
applied, `story_join_apart` there and empty, the state file sound and free of anything of the account id's
shape. Its story job held two lone reports and joined nothing.

**Staging's run on the window rule (`8f8adfb`, 16:54 to 17:51 UTC on 23 Dec).** Clean. One join: a shipping paper's
report of the EU's 22nd sanctions package joined that package's story on the judge's answer, at 0.74 by the
engine's measure and 131 hours after the story's first report. It is the same event. No cluster at 0.82 arrived
late in this run, so the window itself has not yet turned a join into a question.

**Production's first run on the join rules (17:50 to 18:56 UTC on 23 Dec).** Migration V14 applied, every job OK,
the state file sound, the merge judge still the first prompt. One join: the BBC's report of Nigeria's sanctions
over terror financing joined that story on the judge's answer, at 0.80 by the engine's measure on the state
rebuilt and 24 hours after the story's first report, and confirmed it. It is the same event. No cluster at 0.82
arrived late, so the window has not yet turned a join into a question in either place.

**The writer's own model has slowed.** That run took 64 minutes. Until about 11:00 UTC a draft took one to three
minutes; since 12:00 it has taken 15 to 27. The story job gets one draft and its retry into its 25 minutes:

| Story job (UTC) | Minutes | Drafts, minutes each | Written |
|---|---|---|---|
| 10:51 | 2 | 2, 1 | 1 |
| 12:14 | 31 | 3, 3, 6, 19 | 0 |
| 14:11 | 37 | 16, 21 | 1 |
| 16:10 | 44 | 18, 27 | 0 |
| 18:20 | 36 | 15, 21 | 0 |

Production has written 4 stories today against 14 yesterday. The transport's 60-second limit ends when a
response's headers arrive, and the service sends those at once, so nothing bounds a request that is answered
slowly.

**Fixed the same evening (DEV-32, `29e786a`).** Every model request now carries a limit for its whole answer, ten
minutes. Past it the request counts as one without an answer, the next model of the tier's chain is asked, and
the slow model is asked last for the rest of that job; the next job asks it first again. Of the 378 drafts
production's two models answered before the slowdown, the two longest took 8.7 and 10.1 minutes. On a copy of production's state, behind a writer's model that takes 20 minutes an
answer and a second that takes two, the story job took 18 minutes for five requests and settled both of its
waiting clusters, where without the limit it took 40 minutes for two requests and settled one. Three of the six
new tests run the real transport against a server on the same machine that sends its headers and then stalls.
The models and their order are the owner's and are not changed: while the writer's own model is slow, the
second of its chain writes, as it did from 19 to 22 Dec.

**Seen working on staging an hour later (`29e786a`, the story job of 20:38 UTC).** The writer's own model was ended
at ten minutes and recorded as "OpenRouter did not answer (SlowAnswer)." The second model then answered three
drafts in two to four minutes each, all three passed the checks at the first draft, and the job took 18 minutes
and settled its seven waiting clusters. The two story jobs before it on staging took 29 minutes for two drafts
each.

**And in production (the run of 20:51 UTC).** The writer's own model was ended at ten minutes. The second model then
answered a draft in under three minutes, came back empty once at the token cap, was asked again with less
thought and answered that one too. Two stories were written ("EPA to shut down public archive of environmental
records"; "Kenya signs tougher anti-doping law ahead of WADA deadline"), three lone reports were held, and all
five waiting clusters were settled in 20 minutes. The four story jobs before it took 31 to 44 minutes and wrote
two stories between them.

## The judges and the outlets: step one

Both judges compare headlines, and a headline does not say which country, state or company it is about; that
is every wrong merge read so far. Showing them the outlets needs the golden pairs' articles found again.
Measured on production's and staging's state files: every headline of both merge sets is found by its title and
minute, 599 of 599 in `merge-v3` (149 pairs) and 685 of 685 in `merge-live-v3` (176 pairs). 38 and 59 of them
stand under several outlets at once (syndicated copies). The articles of 12 Dec leave the state on 27 Dec
(retention is 15 days), so the outlets have to be written into the sets before then. No prompt is written yet.

## The judges and the outlets: step two, the fourth merge prompt (DEV-31, `95b6519`, 23 Dec)

**`prompt.merge.v4` is the third prompt with each headline's outlets shown.** A test holds the difference sentence
by sentence: the sentence that says what a cluster gives now names the outlets, one paragraph says how to read
them, and the last line names them too. A local or regional outlet's headline that names no place is most
likely about that outlet's own place, and so is a governor, a senate, a court or a council it names without
one. A national outlet's headline on a domestic matter is most likely about its own country. A wire service,
an international outlet, an outlet the judge cannot place, and a headline that outlets of many places carried
say nothing about where. The outlets are read only where two clusters report one kind of happening and nothing
in the headlines shows whether it is one happening or two; two headlines that are then about two different
places report two happenings. Where the headlines name the same bill, deal, incident, person or place, the
outlets do not matter. Outlets never make two clusters one event.

The first wording read the outlets wherever the headlines "do not name the same place, person or organization".
Read before it shipped, that would have called two local stations' own headlines on one national bill two
events, so it was reworded, and every check was run again on the final text.

**One pair of a request as it now goes out** (staging's state of 23 Dec):

| Side | Headline | Outlets |
|---|---|---|
| a | St. Joseph County leads the state in number of measles cases ? WLKM Radio 95.9 FM | wlkm.com |
| b | Measles Cases Are On The Rise In Kentucky | wabx.net |

In the same request, a headline that 42 outlets carried goes out with six of them by name and
`"more_outlets": 36`.

**The first three prompts are sent what they always were.** For the five sets kept in staging's state, the
fingerprint of what the judge is sent is the same under the new code as in the runs the old code wrote.

**On a copy of staging's state**, behind a judge that says "different" and takes 75 seconds an answer, the merge
job asked 42 pairs in eight requests of 1,400 to 3,500 characters, the third prompt's 370 "different" stood
without a question, and the golden run answered 96 of the 325 pairs in its twenty minutes. So the two sets need
about four staging runs.

**How it will be judged.** By `merge-v4` and `merge-live-v4` against the targets (0.95 and 0.70), and by reading
its live merges by headline and outlet, as the third's were (132 of 146 one event, 7 wrong). The sets were drawn
before any judge saw an outlet, so they hold few pairs of one kind of thing in two places: they show what the
prompt loses, and the live merges show what it gains. A pair whose label reads differently once the outlets are
seen goes to the owner. Production's judge is still the first prompt.

458 tests, five of them new, and 21 rule breaks each seen to fail.

**Its first run on staging (`95b6519`, 17:51 to 18:44 UTC).** Every job OK.

- **22 merges, each read by headline and outlet: all one event.** Among them: three clusters on two measles cases
  in King County, five on the deadline for Somali refugees and the lawsuit against it, a Ghanaian paper's
  "Electricity tariffs to increase by 3.80%" with another's report of the same regulator's decision, and a
  measles alert "for West Cork town" with the report that names Clonakilty.
- **Nine pairs kept apart were read.** Five are one kind of thing in two places: measles in Kentucky and in
  Wisconsin, in Michigan and in Wisconsin, a first case in Newaygo County and one in Marshall County, a case in
  Carroll County and two in King County. For that last pair the judge's reason reads "Carroll County (Indiana,
  per wlfi.com)": it read the place from the outlet. One pair is probably one event kept apart: wild hogs in a
  Florida neighbourhood after flooding, from a local outlet that names the county and an international one
  that does not.
- **Golden so far:** 54 of `merge-v4`'s 149 pairs. No wrong "same". Three "different" where the label says same
  (p029, p051, p052). The third prompt had answered "different" to all three, and to p040, which the fourth
  gets right: on these 54 pairs the third stands at 1.00 and 0.92, the fourth at 1.00 and 0.94.
- **Empty answers:** 3 of its 18 requests, each asked again. The third had 31 of 220.
- The golden run answers about 54 pairs in its twenty minutes, so the two sets need about five more runs. A
  staging run can be started by hand (`workflow_dispatch` on the World State branch), and one was at 18:47.

**Its second run (started by hand, 18:49 to 20:07 UTC).** Every job OK. 11 merges, each read by headline and outlet
and all one event, which makes 33 of 33. Seven pairs kept apart, among them the minimum wage rising in Michigan
and in Minnesota, and storm forecasts from two local stations, where the judge's reason is that each headline
"most likely concerns its own region"; that pair may be one weather system kept apart. One "same" was not
applied, because the facts refused the lead-up side the judge named (DEV-22). Golden: 108 of `merge-v4`'s 149
pairs, at 1.00 and 0.94, where the third prompt stands at 1.00 and 0.92 on the same pairs. The two answers that
differ (p040, p074) are pairs the fourth gets right and the third missed; the six it misses, the third missed
too.

**Its third run (`29e786a`, 20:10 to 21:19 UTC), and the first set answered.** Nine merges, each read by headline
and outlet: eight one event and one doubtful, two blog posts on Trump's threat to Cuba with a radio station's
piece on it. That makes 42 merges so far: 41 one event, one doubtful, none wrong. Three pairs kept apart, one of
them storm forecasts from Alabama and from Delaware, told apart by their stations.

| Set | Pairs answered | Fourth prompt | Third prompt, same pairs |
|---|---|---|---|
| `merge-v4` | 149 of 149 | 1.00 / 0.95 (no wrong "same", 6 missed) | 0.99 / 0.93 (1 wrong "same", 8 missed) |
| `merge-live-v4` | 48 of 176 | 1.00 / 0.91 | 1.00 / 0.91 |

On `merge-v4` the three answers that differ are all the fourth's gain: p040 and p074, which it rightly calls one
event, and p156, the third's one wrong "same". On the live set it gains L001 and loses L067 so far.

## 24 Dec: the night, the writer's model gone again, and a writer on trial

Read at 07:50 UTC from production's state after its run that ended at 06:10, and staging's after its run
that ended at 07:43.

**Production, six runs (22:38 UTC on 23 Dec to 06:10 on 24 Dec).** Every job OK.

| Run began (UTC) | Engine, minutes | Story job, minutes | Written |
|---|---|---|---|
| 22:38 | 44 | 17 | 2 |
| 23:24 | 29 | 5 | 1 |
| 00:51 | 33 | 5 | 1 |
| 02:20 | 60 | 33 | 1 |
| 03:31 | 59 | 27 | 1 |
| 05:28 | 43 | 16 | 2 |

- **The stories' own model.** Nemotron Ultra last answered at 19:55 UTC on 23 Dec. One request was ended at
  ten minutes (DEV-32). From 23:05 it answers 404 at its provider ("Function ... not found"), once a run,
  as it did on 21 Dec. OpenRouter's catalogue still lists it.
- **The fast model wrote all eight stories.** Of its 24 askings 8 passed, 5 were refused by the checks and
  11 were cut off at the 16,000-token cap.
- **The spot-check** (`story_spot_check.py`) on the ten stories that model has written since 20:51 UTC on
  23 Dec: 105 numbers, every one in the pages its writer read. 27 pages were asked for once; one answered
  403 and was left alone. The pages were deleted after the check.
- **Four joins**, each the same event against the headline its story had then: Australia's cyberattacks (39
  articles), the Somali refugees order (100 hours after the story's first report), the gene therapy trial in
  Toronto, and the EU's sanctions on Kyrgyz banks (149 hours). Past 72 hours DEV-30 has the judge asked.
- **79 merges** under the first prompt. Of the newest five, four are one event and one is doubtful: a
  Virginia station's weather alert with alerts from Maryland and Georgia.
- No fold question. 325 requests on 23 Dec, and 95 on 24 Dec by 06:10.
- All eight stories carry the magnitude WAVE; so do 153 of production's 167.

**Staging, one run by hand (`93f6ed0`, 06:37 to 07:43 UTC).** Every job OK.

- 20 merges under `prompt.merge.v4`: 18 one event, 2 doubtful. Both doubtful ones put a ransomware group's
  claim against Apple with Apple's security fix for an attack on its users.
- 13 pairs kept apart. Of the eight read, two are probably one event: an OpenAI experiment shut down, told
  with two different details, and a data-centre lawsuit in Yukon, Oklahoma, told with two different sums.
  Where the outlets decided (a storm on Long Island against one in Ontario) the judge read them rightly.
- Under the fourth prompt so far: **62 merges, 59 one event, 3 doubtful, none wrong.**
- `merge-live-v4`: 96 of 176 answered.

| On the same 96 pairs | Right "same" | Wrong "same" | Missed | Precision | Recall |
|---|---|---|---|---|---|
| The fourth prompt | 81 | 0 | 9 | 1.00 | 0.90 |
| The third prompt | 82 | 0 | 8 | 1.00 | 0.91 |

  They differ on three pairs: L001 (the fourth right), L067 and L071 (the third right).

**A writer on trial (DEV-16).** With Ultra gone, each tier has one model that answers, not two: if the fast
model stops, nothing is gated and nothing is written, as on 16 Dec. So staging asks `z-ai/glm-5.3:free`
first for stories from this push on (`staging.json`). It lists reasoning effort and structured output; on
16 Dec it answered 429 on every try of a run. The fast model and Ultra stand behind it. The gate and the
judges still ask the fast model first, and the golden sets are answered only by the model they are named
for. Production keeps `owner.json` until the owner's word.
`ConfigTest.stagingTriesAWriterAndProductionKeepsTheOwnersModels` pins both profiles: 464 tests, and two rule
breaks seen to fail (staging without the trial model; production with it).

## 24 Dec, 09:00 UTC: the first candidate refused, and both of the owner's models down

**Staging's run of 07:59 to 08:44 UTC** (`3dd34f8`) was the first with `z-ai/glm-5.3:free` asked first for
stories. Every job OK.

- GLM-5.3 answered 429 ("temporarily rate-limited upstream") on all seven of its requests: three for stories,
  four for the attach judge. It did the same through a whole run on 16 Dec.
- The fast model wrote the run's one story ("First patient receives gene therapy for type 1 diabetes",
  Unconfirmed, two sources). From about 08:39 it gave no answer either: two story requests, four attach
  questions and two golden requests ended with no response inside the minute.
- 22 merges under `prompt.merge.v4`: 20 one event, 2 doubtful, none wrong. Both doubtful ones are weather: a
  Christmas Eve storm forecast for Philadelphia joined forecasts for Long Island and the Berkshires, and a
  storm across the United States joined a forecast for Ontario. Under the fourth prompt so far: **84 merges,
  79 one event, 5 doubtful, none wrong.**
- `merge-live-v4` stayed at 96 of 176: its two requests got no answer.

**Production.** The run of 07:08 to 07:46 UTC was whole and wrote three stories. The run of 08:43 lasted five
minutes: Ultra answered 404 twice, Super VL gave no answer four times, and the run gated nothing and wrote
nothing.

**Why two models were not enough.** Both are NVIDIA's. "Each behind the other" covers one model failing, and
not their provider stopping.

| OpenRouter's listing at 09:00 UTC | Provider | Status | Uptime, last half hour |
|---|---|---|---|
| `nvidia/nemotron-3.5-super-vl:free` (fast tier) | NVIDIA | -5 | 60% |
| `nvidia/nemotron-3-ultra-550b-a55b:free` (stories) | NVIDIA | -5 | 0% |
| `particle-ai/particle-1:free` | Particle AI | 0 | 100% |
| `recursive/flint-v1.1:free` | Recursive | 0 | 100% |
| `z-ai/glm-5.3:free` | Decart | 0 | 100% (it refuses this account with 429) |
| `prime-intellect/intellect-4:free` | Prime Intellect | -2 | 79% |

**The trial now.** Staging asks Particle-1 first for stories, and Flint 1.1 stands last in every chain in
Ultra's place (`staging.json`). The gate and the judges still ask Super VL first, so on staging Particle-1
answers them only when Super VL gives nothing. The pin is
`ConfigTest.stagingTriesAWriterAndProductionKeepsTheOwnersModels`: 472 tests, three rule breaks seen to fail.
Production keeps `owner.json` until the owner's word.

## Open with the owner

- "certain" where it means "some" (ten refusals now, all of that sense). Nothing is changed.
- Two blind labelers for a 60-cluster test set on the local-acts rule (U-21).
- Settled the same evening (U-23): duplicate stories are folded on the judge's word. Staging's first folds were read and
  production has the switch since 00:47 UTC on 20 Dec.
- A story written from a live page about another item than the page's headline (see the fold's section).
- Settled the same evening (U-22): the six snapshots that hold the account's id are left to expire. The last ages out on
  2 Jan 2027.

## Numbers

- Engine tests: 445. Rule breaks seen to fail on 19 Dec: 7 (the place table), 4 (the crawl and the headline), 3 (DEV-27), 5
  (the account's id; a sixth did not fail and is not counted) and 39 (the fold).
