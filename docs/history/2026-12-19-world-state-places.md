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

## Not done today

The outlets were not yet written into the merge golden sets. The articles of 12 Dec leave the state on 27 Dec,
so there is a week for it.

## The judges and the outlets: step one

Both judges compare headlines, and a headline does not say which country, state or company it is about; that
is every wrong merge read so far. Showing them the outlets needs the golden pairs' articles found again.
Measured on production's and staging's state files: every headline of both merge sets is found by its title and
minute, 599 of 599 in `merge-v3` (149 pairs) and 685 of 685 in `merge-live-v3` (176 pairs). 38 and 59 of them
stand under several outlets at once (syndicated copies). The articles of 12 Dec leave the state on 27 Dec
(retention is 15 days), so the outlets have to be written into the sets before then. No prompt is written yet.

## Open with the owner

- "certain" where it means "some" (ten refusals now, all of that sense). Nothing is changed.
- Two blind labelers for a 60-cluster test set on the local-acts rule (U-21).
- How one story is folded into another.
- Settled the same evening (U-22): the six snapshots that hold the account's id are left to expire. The last ages out on
  2 Jan 2027.

## Numbers

- Engine tests: 426. Rule breaks seen to fail on 19 Dec: 7 (the place table), 4 (the crawl and the headline), 3 (DEV-27) and 5
  (the account's id; a sixth did not fail and is not counted).
