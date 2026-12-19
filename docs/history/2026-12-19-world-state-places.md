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

## Numbers

- Engine tests: 421. Rule breaks seen to fail on 19 Dec: 7 (the place table) and 4 (the crawl and the headline).
