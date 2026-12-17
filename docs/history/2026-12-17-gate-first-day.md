# World State: the gate's first day under the owner's rule (16 Dec 21:09 to 17 Dec 21:09 UTC)

U-13 step 4, as promised to the owner. Production gated by `prompt.gate.v3` from 16 Dec 21:09 UTC (U-12) and by
`prompt.gate.v4` from the run of 07:39 UTC on 17 Dec (U-14). Everything here is read from production's state file as
it stood after the run of 20:05 UTC on 17 Dec, with `tools/worldstate/gate_verdicts.py <state.db> 2026-12-16T21:09:00Z`
(once for each prompt). It counts the verdicts that still stand: a cluster that has since merged into another drops
out, and a cluster the gate read again as it grew is counted each time.

## The numbers

| | gate v3 (to about 07:40) | gate v4 (from 07:39) |
|---|---|---|
| Verdicts | 960 | 865 |
| On news the gate had not read | 632 | 757 |
| Passed, of the news | 23 (3.6%) | 57 (7.5%) |
| Marked "not yet", of the news | 97 | 96 |
| Passes of an earlier gate, read again | 328 | 108 |
| Kept as a pass | 59 | 58 |
| Marked "not yet" | 106 | 17 |
| Turned down | 163 | 33 |

The band the specification asks for is 5 to 20% of the news. Gate v3 was under it and gate v4 is inside it.

## What became of the 80 passes among the news

| What became of it | gate v3 | gate v4 | both |
|---|---|---|---|
| Became a story | 4 | 11 | 15 |
| Joined a story that was already written | 8 | 8 | 16 |
| Held as a single source (§9.4) | 10 | 26 | 36 |
| Held: the draft was refused or cut off | 1 | 6 | 7 |
| Waiting for the writer | 0 | 6 | 6 |
| All | 23 | 57 | 80 |

| Kind of consequence | gate v3 | gate v4 |
|---|---|---|
| Change now | 20 | 43 |
| Measured trend | 2 | 9 |
| First or pilot | 1 | 2 |
| New normal | 0 | 2 |
| Binding commitment | 0 | 1 |

- Nearly half are lone reports held as a single Tier 3 source (§9.4). Several clusters appear more than once, because
  the gate read them again as they grew: gate v4's 57 verdicts are 51 clusters.
- **Read by me, not by the owner's labels:** of gate v3's 23, 19 are acts or measured changes of consequence, 3 are
  doubtful and 1 is wrong; of gate v4's 51 clusters, 42 are right, 7 doubtful and 2 wrong. The marks are in the tables.

## The stories and the queue

- Twelve stories were published in the 24 hours (eleven of them on 17 Dec UTC); production holds 80.
- Five stories have been re-written since the re-write shipped: the first India–EU story, the US–Vietnam story,
  "US strikes trade deals with Vietnam and India", and the two stories of the cyberattacks on US state systems.
  One more is due: "EU countries agree 22nd Russia sanctions package", now that the package is adopted.
- Eleven passed clusters wait for the writer with no hold on them. The oldest is a NATO order for Patriot
  interceptors (passed 09:13 UTC), and the Federal Reserve's rate rise has waited since 13:37 UTC: the writer takes
  the cluster with the newest article first, and until 21:08 UTC a run gave it five clusters.

## Calls worth the owner's eye

- **The same act, judged three ways.** A 26-article cluster on the European Central Bank's rate rise was passed at
  15:23 and 16:54 UTC and turned down at 18:36 as "a routine monetary-policy adjustment". The story was written from
  a second cluster of the same event. That story is marked Unconfirmed, while the cluster that was turned down holds
  a Tier 1 outlet's report of the rise: a cluster the gate turns down cannot join a story.
- **A bill passed, not yet signed.** Ghana's anti-LGBTQ bill was a pass until its cluster grew to 11 articles; gate v4
  then marked it "not yet", because the President has not assented. A parliament's vote is an act in itself.
- **Small things that passed:** signs for "deepfake" and "AI slop" added to British Sign Language (waiting for the
  writer), a New York law on mezuzahs, an insurer's survey of gig workers' savings, a hospital's announcement of trials.
- **The Montana minimum wage** was marked "not yet" because the rise takes effect on 1 January. It is set by law.

## Gate v3: every pass among the news

| # | Read at (UTC) | Articles | Kind | What became of it | Headline | My reading |
|---|---|---|---|---|---|---|
| 1 | 16 Dec 21:10 | 1 | change now | held: single source | He Has $700,000 in a 401(k) Target-Date Fund and Has Never Picked a Stock in His Life. A New Rule Le | wrong |
| 2 | 16 Dec 21:10 | 8 | change now | held: draft refused | Rwanda hits back at EU sanctions on mining minister | right |
| 3 | 16 Dec 21:10 | 9 | change now | joined a story | Vietnam has a US trade deal and a Trump tower. What does it mean for Vietnam? | right |
| 4 | 16 Dec 21:10 | 8 | measured trend | story | Nigeria's Inflation Falls to 13.92 Percent in November - NBS | right |
| 5 | 16 Dec 22:30 | 4 | change now | story | U.S. Treasury sanctions alleged Bahamas drug network with ties to Dominican Republic | right |
| 6 | 16 Dec 22:30 | 1 | change now | held: single source | Germany deporting large group of Ukrainians to Ukraine for first time since Russian invasion – media | right |
| 7 | 16 Dec 22:30 | 1 | change now | held: single source | PUCO orders FirstEnergy to implement data center tariffs | doubtful |
| 8 | 16 Dec 22:30 | 57 | change now | joined a story | UK sanctions Russian security agency over cyberattack | right |
| 9 | 16 Dec 22:51 | 1 | change now | joined a story | India-EU trade deal opens 'golden chapter' in ties, says PM Modi; eyes millions of jobs | right |
| 10 | 16 Dec 22:51 | 1 | change now | joined a story | India-EU seal 'mother of all trade deals': 2 billion people in focus, cheaper luxury cars and wines | right |
| 11 | 17 Dec 00:15 | 1 | change now | held: single source | Ottawa closes the last door for Sudanese refugees with no family in Canada | right |
| 12 | 17 Dec 01:34 | 6 | change now | joined a story | US sanctions 17 people, six firms, alleging ties to Bahamas drug ring | right |
| 13 | 17 Dec 01:34 | 1 | change now | held: single source | Trump signs Executive Order banning trans advocates from getting US Visas | right |
| 14 | 17 Dec 01:34 | 1 | change now | held: single source | Colombia and US announce preliminary trade deal | doubtful |
| 15 | 17 Dec 01:34 | 1 | change now | joined a story | "History Created After 25 Years Of Talks": Piyush Goyal On EU Trade Deal | right |
| 16 | 17 Dec 01:34 | 1 | change now | joined a story | India-EU Trade Deal: Here Are 6 Key Outcomes Of The Agreement | right |
| 17 | 17 Dec 02:47 | 1 | change now | story | EU appoints de Cos new head of European Central Bank | right |
| 18 | 17 Dec 02:47 | 1 | first or pilot | held: single source | BT and EE quietly start pilot of Starlink based UK rural broadband service | doubtful |
| 19 | 17 Dec 03:23 | 1 | change now | joined a story | India-EU Free Trade Agreement: Mega trade deal, €500 million climate package and more: 6 key outcome | right |
| 20 | 17 Dec 04:43 | 1 | change now | held: single source | G20 Doral Summit Yields $625 Billion In Commitments, New Asia-Europe Trade Corridor, And Holiday Cea | right |
| 21 | 17 Dec 06:15 | 4 | change now | story | Nigeria faces widespread electricity outage after power grid failure | right |
| 22 | 17 Dec 06:15 | 20 | measured trend | held: single source | Net migration falls to lowest level since pandemic | right |
| 23 | 17 Dec 06:15 | 1 | change now | held: single source | Peru Dengue Outbreak: Peru declares 90-day nationwide health emergency as El Niño causes dengue fear | right |

## Gate v4: every pass among the news

| # | Read at (UTC) | Articles | Kind | What became of it | Headline | My reading |
|---|---|---|---|---|---|---|
| 1 | 17 Dec 09:13 | 1 | measured trend | held: single source | Australia's population growth hits a 15-year low outside the pandemic | right |
| 2 | 17 Dec 09:13 | 1 | change now | joined a story | Europe and India seal free trade deal - Shafaqna English / International Shia News & Fatwas | right |
| 3 | 17 Dec 10:21 | 2 | measured trend | held: single source | 74 percent Gig Workers Are Now Investing for Retirement, Up from 68 percent: Axis Max Life's Bharosa | doubtful |
| 4 | 17 Dec 10:21 | 1 | change now | held: single source | US removes North Korean national from sanctions blacklist in apparent first | right |
| 5 | 17 Dec 10:21 | 1 | change now | story | Human rights panels can probe private individuals in some cases: SC | right |
| 6 | 17 Dec 10:21 | 2 | change now | story | Australia cyberattacks expose data of millions across more than 60 organisations | right |
| 7 | 17 Dec 12:00 | 5 | measured trend | held: single source | US Life Expectancy Hits New High, CDC Reports Gains For 2025 / NewsRadio WKCY | right |
| 8 | 17 Dec 12:00 | 2 | change now | story | Human rights panels can probe private individuals in some cases: SC | right |
| 9 | 17 Dec 12:00 | 3 | change now | joined a story | In Images: PM Modi shares 'amazing conversations' with European leaders after historic India-EU trad | right |
| 10 | 17 Dec 12:00 | 4 | measured trend | waiting for the writer | Global wildfire emissions hit lowest level on record, despite European heatwaves | right |
| 11 | 17 Dec 12:00 | 1 | binding commitment | held: single source | Maharashtra Reserves 25% Of District Funds For Drought Relief In 2026-27 | doubtful |
| 12 | 17 Dec 12:00 | 1 | change now | held: single source | Kenya attains WHO Level 3 in medicines, vaccines regulation | right |
| 13 | 17 Dec 12:00 | 1 | change now | joined a story | India-EU Free Trade Deal Signed After Two Decades of Talks — What It Means for Sri Lanka | right |
| 14 | 17 Dec 12:00 | 5 | change now | waiting for the writer | Virginia constitutional amendments signed into law | right |
| 15 | 17 Dec 13:37 | 77 | change now | story | THE PHILIPPINES-PASAY CITY-SENATE-SARA DUTERTE-IMPEACHMENT | right |
| 16 | 17 Dec 13:37 | 1 | change now | held: single source | Parliament passes Constitution Bill after support from Tikoduadua and Kiran | right |
| 17 | 17 Dec 13:37 | 1 | change now | held: single source | Property brokers welcome central bank's move to ease credit controls | right |
| 18 | 17 Dec 13:37 | 1 | measured trend | held: single source | In post-MGNREGA era, rural employment drops in 70% of drought-hit Maharashtra gram panchayats: LibTe | right |
| 19 | 17 Dec 13:37 | 1 | measured trend | waiting for the writer | Eurostat: Nearly half of the people in the EU use generative AI | right |
| 20 | 17 Dec 13:37 | 2 | change now | waiting for the writer | Federal Reserve raises interest rates amid persistent inflation | right |
| 21 | 17 Dec 13:37 | 2 | change now | waiting for the writer | The Republic of Korea has launched a free artificial intelligence service for all its citizens. | right |
| 22 | 17 Dec 15:23 | 15 | change now | held: draft refused | ECB lifts interest rates again amid 'persistent' energy shock | right |
| 23 | 17 Dec 15:23 | 11 | change now | story | European Central Bank raises rates by a quarter point to contain inflation intensified by Iran war | right |
| 24 | 17 Dec 15:23 | 83 | change now | story | THE PHILIPPINES-PASAY CITY-SENATE-SARA DUTERTE-IMPEACHMENT | right |
| 25 | 17 Dec 15:23 | 1 | change now | held: single source | Health: Govt has rolled out vaccine to tackle tick outbreak | right |
| 26 | 17 Dec 15:23 | 1 | change now | held: single source | Germany moves €5 billion Israeli arms deal for Elbit rockets | doubtful |
| 27 | 17 Dec 15:23 | 1 | change now | held: single source | EU Reimposes Sanctions on Three LNG Tankers After Russian Gas Deliveries | right |
| 28 | 17 Dec 15:23 | 5 | change now | joined a story | Skoda, Audi welcome India-EU free trade deal | right |
| 29 | 17 Dec 15:23 | 1 | change now | held: draft refused | Russian strikes kill 8 in Ukraine as EU responds with new sanctions | right |
| 30 | 17 Dec 15:23 | 1 | change now | story | Arab News / EU lifts sanctions on Georgian oil refinery after it halted Russian imports | right |
| 31 | 17 Dec 15:23 | 4 | new normal | waiting for the writer | Deepfake and AI slop among signs added to BSL by Edinburgh researchers | wrong |
| 32 | 17 Dec 15:23 | 1 | change now | held: single source | Bushfires, droughts, extreme heat: El Niño impacts force 15 Pacific Islands to declare national emer | right |
| 33 | 17 Dec 15:23 | 1 | change now | story | VPN Provider Windscribe to Move HQ Out of Canada Over Surveillance Law | right |
| 34 | 17 Dec 16:54 | 23 | change now | held: draft refused | ECB lifts interest rates again amid 'persistent' energy shock | right |
| 35 | 17 Dec 16:54 | 1 | change now | joined a story | Why the EU stopped negotiating and signed the India trade deal | right |
| 36 | 17 Dec 16:54 | 1 | change now | held: single source | India Trade Deal Opens Major Market to Slovak Businesses - News - Rádio RSI English | doubtful |
| 37 | 17 Dec 16:54 | 1 | first or pilot | held: single source | Belgium's Nobelwind offshore wind farm tests direct vessel charging at sea without interrupting elec | right |
| 38 | 17 Dec 16:54 | 1 | change now | joined a story | India and EU sign trade deal as Sri Lankan garment makers fear double blow | right |
| 39 | 17 Dec 16:54 | 1 | change now | held: single source | Simon Harris cut carbon tax despite warning of monetary impact on low-income households | right |
| 40 | 17 Dec 16:54 | 1 | new normal | held: single source | Massachusetts Towns Adopt Data Center Limits Amid Power and Water Supply Concerns | right |
| 41 | 17 Dec 18:36 | 4 | change now | story | Orlen stations in Lithuania halted after cyberattack | right |
| 42 | 17 Dec 18:36 | 2 | change now | held: single source | Religious freedom victory: New York protects Jews' right to affix mezuzahs | doubtful |
| 43 | 17 Dec 18:36 | 3 | change now | story | Arab News / EU lifts sanctions on Georgian oil refinery after it halted Russian imports | right |
| 44 | 17 Dec 18:36 | 1 | change now | joined a story | India-Eu Free Trade Agreement: Another 'Melodi' moment: PM Modi, Meloni exchange salute and bow as I | right |
| 45 | 17 Dec 18:36 | 1 | change now | held: draft refused | Putin says increase in size of Russia's military a response to NATO 'expansion' | right |
| 46 | 17 Dec 18:36 | 2 | measured trend | held: draft refused | U.S. population grows at slowest rate in history, census numbers show | right |
| 47 | 17 Dec 18:36 | 1 | measured trend | held: single source | Ireland a 'lead adopter' of generative AI with almost 60% using it in past three months, report says | doubtful |
| 48 | 17 Dec 18:36 | 1 | change now | held: single source | License Requirement Added- Overseas Data Centers Targeted by BIS | right |
| 49 | 17 Dec 20:19 | 1 | change now | held: single source | After signing 3 historic trade deals, PM Modi to arrive in Delhi today | doubtful |
| 50 | 17 Dec 20:19 | 2 | change now | joined a story | EU has imposed sanctions on cryptocurrency platforms in Russia and several other countries | right |
| 51 | 17 Dec 20:19 | 1 | measured trend | held: single source | Iran's economy contracts 10.8% in 1st half of Iranian calendar year amid war, US sanctions | right |
| 52 | 17 Dec 20:19 | 3 | change now | story | Human rights panels can probe private individuals in some cases: SC | right |
| 53 | 17 Dec 20:19 | 2 | change now | held: draft refused | Putin says increase in size of Russia's military a response to NATO 'expansion' | right |
| 54 | 17 Dec 20:19 | 1 | first or pilot | held: single source | Children's Hospital Colorado announces three first-in-human CAR T-cell clinical trials | wrong |
| 55 | 17 Dec 20:19 | 1 | change now | held: single source | Two new British wind farms come online with enough energy for 4.6m homes — as one provider laments t | right |
| 56 | 17 Dec 20:19 | 1 | change now | held: single source | EU sanctions Kyrgyzstan's largest private bank over Russia | right |
| 57 | 17 Dec 20:19 | 1 | change now | held: single source | Senior Venezuelan officials sought by ICC warrant for human rights violations | right |

## Gate v3: every "not yet" among the news

Each line is the newest headline of the cluster, its number of articles, and the gate's reason.

- Canada urges public to be prepared for cyberattacks, stockpile cash (4): Ottawa issues warnings about cyber threats and adversary hostilities, but no attack or defensive act has occurred.
- Jeffries pledges swift action on AI safety early in the next Congress (1): Jeffries' pledge to act on AI safety in the next Congress is an intention, not an adopted law or policy.
- eyes immediate follow-up Russia-Ukraine peace talks (1): The US eyeing follow-up Russia-Ukraine peace talks is an intention, not agreed peace terms or a ceasefire.
- Australian unemployment tipped to jump as economists warn of rising recession risk (1): Economists warn of a future unemployment jump; no labor-market act or data has occurred yet.
- Opinion: What the Canada-India trade deal means for Alberta (2): The trade deal is described as unclear and not finalized, so it remains an intention rather than a concluded binding commitment.
- 'We need to slow down': Washington's public lands commissioner proposes data center moratorium / Spo (2): A commissioner has proposed a data center moratorium, but the rule has not been adopted.
- PHILIPPINES-PASAY CITY-SENATE-SARA DUTERTE-IMPEACHMENT (21): The Senate verdict has not yet been delivered; only closing arguments and anticipation are reported.
- and Maybell Partner to Scale Cryogenic Infrastructure for Fault-Tolerant Quantum Computing (8): A partnership to scale quantum infrastructure is an announced deal, not yet technology deployed at scale.
- California lawsuit proceeds against feds over wind farms (7): A lawsuit proceeding is not a court ruling; a ruling with broad effect would be world-changing but has not been issued.
- Opoku-Agyemang demands sanctions against health facilities charging NHIS subscribers extra fees (8): The main news is a call for sanctions, not an imposed sanction or adopted policy.
- Canada Cyberattack: Iran, Russia post threat, Carney says (2): The main news is a stated cyber threat, not an occurred attack or imposed response.
- Dave Upthegrove calls for a data center moratorium on state lands (2): The main news is a call for a data center moratorium, not an adopted policy.
- Mitsotakis Sets Out Greece's EU Budget Priorities and Welcomes India Trade Deal - Mitsotakis Sets Ou (1): The main news is a statement of budget priorities and welcome for a trade deal, not a concluded agreement.
- Planned US Data Center Gas Plants Surge 76%, Report Says (1): Reports planned gas plants for data centers, not yet deployed at scale.
- Lower Mount Bethel planners review zoning change for data center project (1): Reports planners reviewing a zoning change, not yet adopted or in use.
- Trump, India Tout Trade Deal Gains as Details Remain Unpublished (1): The trade deal is being touted but details remain unpublished, so it is an announcement or intention rather than a concluded agreement.
- Advocates, lawmakers expect debates over data centers during upcoming legislative session (1): Debates over data centers are expected in an upcoming session, so no legislative act has happened yet.
- With more power next year, Texas Democrats eye intercity rail, public transit – KTBB News, Weather, (7): Texas Democrats are only eyeing intercity rail and public transit after gaining power next year, so no rail or transit policy has been adopted or built yet.
- Russia announces 48-hour ceasefires in Ukraine over holiday season (4): Russia announced 48-hour holiday ceasefires in Ukraine, but an announced ceasefire is an intention rather than an agreed or implemented cessation of hostilities.
- Envoy Vinay Kwatra calls US-India interim trade deal (16): Cluster reports discussion of an interim trade deal toward a goal, not a concluded agreement.
- Russia likely to escalate attacks on Ukraine, avoid war with NATO, UK intelligence says (47): Cluster reports an intelligence warning of likely future escalation, not an event that has occurred.
- PM Burnham pledges AI safety to be G20 'urgent priority' in 2027 (5): Cluster reports a pledge to prioritize AI safety at a future G20, which is an intention rather than a binding act.
- India-US interim trade deal raises hopes for Bihar's Makhana industry, expected to benefit farmers (59): The titles describe an anticipated India-US trade deal and supporting commentary, not a concluded agreement.
- "Both sides are optimistic": Former US NSA John Bolton says expectation on bilateral trade deal clos (8): The titles report high expectations for a future bilateral trade deal, not a deal that has closed.
- How will Congress regulate data centers? (6): The titles ask how Congress might regulate data centers and report no adopted law or policy.
- "India in strong position to leverage global markets": USISPF President Mukesh Aghi enthusiastic of (4): The titles quote a trade group president's enthusiasm about a prospective India-US deal, not a signed pact.
- G20 summit opens in Florida as world leaders arrive in Miami; Trump to host Xi dinner and sign trade (50): The titles report a G20 summit opening and planned trade-deal signings that have not yet taken place.
- G20: Mexico will continue pushing for trade deal with U.S. (28): Mexico and the US are pushing for an interim trade deal, but no deal has been concluded yet.
- regulations recently discussed with Anthropic and OpenAI, Carney says - National (1): The cluster reports only discussions about AI regulations, not enacted rules.
- Renewal Of Civil Rights Cold Case Review Board Awaits Trump (1): The cluster reports a civil rights board renewal awaiting executive action, not an adopted policy or appointment.
- Planned US Data Center Gas Plants Surge 76%, Report Says (2): The cluster reports a surge in planned gas plants, not plants that have been built or are operating.
- Tracking Quantica's proposed data center in Eastern Montana: See our latest coverage (2): The cluster tracks a proposed data center, not one under construction or operating.
- 'A mess': Ohio data center regulation bill sputtering?: Ohio lame duck session update / Local (1): The cluster reports a data center regulation bill that is sputtering, not a law that has passed.
- Auto industry braces for potential doubling of U.S. tariffs (1): The potential doubling of U.S. tariffs is anticipated but not yet imposed, so it remains an intention rather than a concluded national act.
- Auddia touts new data-center model that preserves ag land (2): A company touting a new data-center model is an announcement or press release, not a deployed change or binding commitment.
- Riley Moore teams up with AOC on bill to block wagers on clinical trials (1): A bill to block wagers on clinical trials is a legislative proposal, not an enacted law or binding commitment.
- Mexico will continue pushing for trade deal with US after boosting ties with Brazil and Canada (19): The cluster reports an intention to keep pushing for a trade deal, not a concluded agreement.
- Cutting data center power may prevent grid outages (11): The grid agency only warns that cutting power may be necessary; no outage prevention act has occurred yet.
- Tk 790cr plan to shield key sectors from cyberattacks (1): Only a plan to shield key sectors from cyberattacks is announced; no appropriation or implementation has occurred, so it remains an intention rather than a binding act.
- Why PJM may need to cut power to data centers this summer – NBC4 Washington (1): PJM warns that cutting power to data centers may be needed to prevent outages, which is a proposed measure rather than an action taken.
- European defence bosses 'could be assassinated by Russia as NATO invasion risk growing' (2): Reports a warning that European defence bosses could be assassinated and invasion risk is growing, which is a threat rather than an event that has occurred.
- Carney says Canada, US will have talks on a trade deal in coming days (1): Reports that Canada-US trade deal talks have resumed, which is a negotiation step rather than a concluded deal.
- WV's Moore, AOC team up on bipartisan bill to ban betting on clinical trials, FDA decisions (1): The article reports lawmakers teaming up on a bipartisan bill, an intention that has not yet passed.
- Indonesia targets January 1 rollout for zero-percent IEU-CEPA tariffs (1): The article reports Indonesia targeting a January 1 tariff rollout, an announced intention that has not yet taken effect.
- Wisconsin Gov.-elect David Crowley to sign executive order on taxes that increases take-home pay for (1): The cluster reports a governor-elect planning to sign a tax executive order, an announced intention that has not yet taken effect.
- Data center proposal could take years, commissioners warn as Harrison County weighs impact (1): A data center proposal under review is only an intention; no approval or construction has happened.
- UC Merced researcher is inventing super cool concrete. How it could prepare us for climate change (1): A researcher inventing concrete is an early invention, not a deployed technology or validated finding.
- Minimum wage increases coming to 16 states in 2027 (1): Minimum wage increases announced for 2027 are future intentions, not changes that have taken effect.
- Trump tried to make states choose between voting rights and stopping terrorism (1): Trump tried to make states choose between voting rights and stopping terrorism reports an attempted policy choice, not a concluded act that changed anything.
- Opoku-Agyemang demands sanctions against health facilities charging NHIS subscribers extra fees (20): The cluster reports a call for sanctions, not sanctions imposed, so the act has not yet happened.
- Sara Duterte: Impeachment court votes to oust Philippine vice-president (7): The cluster reports an upcoming Senate vote on impeachment, which has not yet occurred.
- Carney says Canada, US will have talks on a trade deal in coming days (2): The cluster reports planned trade-deal talks, which are an intention and have not produced a deal.
- anger over Labour plan to use private cash to hit 3.5% Nato funding target (1): The cluster reports a government plan to use private cash for NATO funding, which would be a binding national commitment only once adopted, not merely announced or planne
- Joint statement by Prime Minister Carney and Prime Minister Wong on supply chain resilience (12): A joint statement by two prime ministers is a statement of intent, not a binding appropriation, policy, or date.
- Appalachian Power plans lifting of Smith Mountain drought-related restrictions (1): Appalachian Power plans to lift drought-related restrictions, but the plan has not yet taken effect.
- Mozambique Backs US$7.9-a-Tonne Carbon Tax (1): The title reports Mozambique backing a carbon tax, which would be a national policy if adopted but is only support so far.
- Data centers can drive up Texans' electric bills. New state regulations could shield consumers (1): Proposed state regulations to shield consumers from data-center-driven electric bills have not been adopted, so no change has taken effect yet.
- Norfolk considers data center restrictions (2): Norfolk is only considering data center restrictions, so no rule has been adopted yet.
- Wisconsin Gov.-elect David Crowley to sign executive order on taxes that increases take-home pay for (3): The governor-elect plans to sign a tax executive order, but the signing has not yet occurred.
- Clinton County data center ordinance goes to public hearing / Local (1): A data center ordinance going to a public hearing is a pre-adoption step, not an enacted rule.
- Government pledges to end deforestation: Environment minister - Interview (1): A government minister's pledge to end deforestation is an intention, not an appropriation, adopted policy, or set date.
- Sara set to be convicted in impeachment trial (1): An impeachment ruling against a vice president would be a national act, but the title indicates it is pending rather than decided.
- Minimum wage in Michigan set to increase in 2027 (1): Michigan's minimum wage is set to increase in the future; the increase has not yet taken effect.
- Conditionally Approves SpaceX Orbital Data Centers (1): The FCC's conditional approval is a step toward future deployment, not a change that has taken effect.
- Hamilton County To Host Data Center Community Feedback Town Halls In January (2): Hamilton County is only scheduling town halls to gather input on future data-center regulations; no rule has been adopted.
- Cutting data center power may prevent grid outages (28): A grid agency warns that cutting power to data centers may be necessary, but no outage prevention order or policy has been issued.
- Climate change will drive 'catastrophic' mass coral bleaching over next six months (1): Carbon Brief projects catastrophic coral bleaching over the next six months; the event has not yet occurred.
- Bernstein family proposes data center campus on 145 acres in Strasburg (2): The Bernstein family has only proposed a data-center campus; no construction or approval has occurred.
- Commissioner Upthegrove seeks AI safety moratorium - KIRO 7 News Seattle (1): A commissioner seeks an AI safety moratorium, but the moratorium has not been enacted.
- Pitkin County joins regional neighbors in efforts toward net zero construction codes (1): A county is working toward net zero construction codes, but the codes have not been adopted and the effect would be local.
- Jo's impeachment not discussed in Constitutional Court's full-bench deliberations: official (1): The court is only deliberating on an impeachment; no ruling or removal has occurred yet.
- Why Microsoft's Brad Smith Asks Congress for AI Safety Law (1): Asking Congress for an AI safety law is an intention; no law has been passed yet.
- City of Fresno considers 10-year ban on data centers amid environmental concerns (1): Fresno is only considering a data-center ban; no ban has been enacted.
- PHILIPPINES-PASAY CITY-SENATE-SARA DUTERTE-IMPEACHMENT (28): The Philippine Senate impeachment verdict is reported as pending or live, not yet delivered, so no national act has occurred.
- Bank of England Holds Interest Rates Steady as ECB Raises Borrowing Costs (45): Reports a likely Bank of England interest-rate rise that has not yet occurred.
- Us States Ai Safety Lawsuit: Why four US states want AI giants to face independent safety checks (1): Reports a lawsuit filed to require AI safety measures, not a court ruling or enacted requirement.
- India-EU Trade Deal to Grant Immediate Zero-Duty Access to 90.7% of Exports - Trak.in - Indian Busin (1): It reports an India-EU trade deal that would grant zero-duty access but does not state the deal has been signed or concluded.
- Argentina's domestic airport fee is heading to US$15 by 2029, then it will follow U.S. inflation (1): It reports an airport fee increase planned for 2029, an intention not yet in effect.
- Ghana to put US$46m into children's vaccines in 2027 (1): Ghana's planned vaccine spending for 2027 is a future appropriation, not a binding act that has already occurred.
- Border area farmers fear US trade deal can undercut Indian agriculture (1): Farmers fearing a U.S. trade deal's impact suggests a trade agreement may be pending or proposed, but no concluded deal is reported.
- Taiwanese chipmaker TSMC to invest $22.6 billion in new US chip plant in Texas (1): TSMC announces a planned $22.6 billion chip plant, but the investment has not yet been made or deployed.
- Wyoming Democrats bring bill to end data center sales tax exemption (1): A bill introduced by Wyoming Democrats would change tax policy if passed, but it has not been enacted.
- Is Christmas Eve a federal holiday in 2026? What to know about Trump's executive order (1): The title is an explainer about an executive order whose enactment is not confirmed, so no national act is verified.
- Harlingen residents weigh in on proposed data center rules (2): Proposed data center rules are only under discussion and no rule has been adopted or takes effect.
- Jo's impeachment not discussed in Constitutional Court's full-bench deliberations: official (2): The constitutional court is deliberating an impeachment but has not issued a ruling, so no governing change has occurred yet.
- The BOE and ECB take centre stage as the central bank bonanza comes back into focus today (2): Central bank meetings are scheduled but no policy decisions or rate changes have been announced yet.
- Ghana to put US$46m into children's vaccines in 2027 (3): Ghana's plan to spend US$46m on children's vaccines in 2027 is a future appropriation that has not yet occurred.
- Bank of England Holds Interest Rates Steady as ECB Raises Borrowing Costs (105): The Bank of England is only reported as likely to raise interest rates; the decision has not been made.
- Japan Prepares To Beaming Solar Power From Space to Earth (1): Japan is preparing to beam solar power from space, but no transmission or deployment has taken place.
- Presses UN on Haiti Gang Sanctions (1): The United States is pressing the United Nations for sanctions, but no sanctions have been imposed.
- Harris mulling 2028 run, backs universal healthcare and $25 minimum wage (1): Harris is considering a 2028 run and endorsing policies, but no candidacy or legislation has been enacted.
- Meloni backs India-EU trade deal, flags 2 billion-strong market: 'Italy ready to play leading role' (1): Meloni expressed support for an India-EU trade deal, but no agreement has been concluded or signed.
- Pa. business owners worried about raising minimum wage (1): Pennsylvania business owners are worried about a potential minimum wage increase, but no wage law has been adopted or took effect.
- Rapid City data center rules head to council (2): Proposed data center rules are heading to a council vote but have not been adopted.
- Pro-conviction rally on eve of impeachment voting (1): A rally before an impeachment vote reports an impending political act, not a concluded vote or removal.
- Proposed Entergy power plant expansion for Meta data center draws opposition at Shreveport hearing (1): Main news is a proposed power plant expansion facing opposition; no approval or construction has occurred.
- Renewal Of Civil Rights Cold Case Review Board Awaits Trump (2): Civil Rights Cold Case Review Board renewal awaits Trump; no renewal or policy change has occurred yet.

## Gate v4: every "not yet" among the news

Each line is the newest headline of the cluster, its number of articles, and the gate's reason.

- Sara Duterte: Impeachment court votes to oust Philippine vice-president (11): The Philippine Senate impeachment vote is underway or imminent, but no verdict or removal has occurred yet.
- Us States Ai Safety Lawsuit: Why four US states want AI giants to face independent safety checks (2): A lawsuit seeking AI safety requirements has been filed, but no court ruling or binding rule has been issued.
- European Central Bank expected to raise interest rates again (1): The ECB rate rise is only expected, not announced or implemented.
- Fahmi: MCMC to audit social media platforms over age verification for under-16 users (1): The audit is announced as a future action, so it remains an intention rather than a completed binding act.
- Hochul's proposed changes to data center bill draw concern (1): The data center bill changes are proposed, not enacted, so they remain an intention.
- China's Carbon Emissions Set for First Drop in a Decade as Oil Demand Slumps (4): The titles project a future emissions fall rather than reporting an enacted change or measured trend.
- Kyrgyz National Bank says banking sector remains resilient ahead of new EU sanctions (2): The titles describe EU sanctions being readied and threatened, not yet imposed.
- House passes bill designating Taiwan "NATO Plus" (1): The US House passing a bill is a legislative step, not an enacted law that changes governance.
- Argentina moves closer to sanctions on firms exploiting Falklands resources (1): The title says Argentina moves closer to sanctions, which is an intention not yet enacted.
- interview / Aerospace manufacturing, supply chains to get fresh push with India-EU FTA, says FEBI (1): An official says an India-EU trade deal would give aerospace and supply chains a push, but the deal is not concluded.
- Sudan Groups Put Truce Before Peace Talks (1): It reports groups demanding a truce before peace talks, which would be world-changing only if a truce or peace terms are actually agreed.
- Spies Warn of More Russia Sabotage in 2027 but Doubt NATO War (4): reports warnings and expectations of future Russian sabotage and attacks, no act has occurred
- PHILIPPINES-PASAY CITY-SENATE-SARA DUTERTE-IMPEACHMENT (40): The Philippine Senate is convening to deliver an impeachment verdict, but the verdict itself has not been reported as concluded.
- Statkraft AS: Statkraft plans to repower Smøla wind farm in Norway (1): Statkraft announces plans to repower a wind farm, but the repowering has not yet occurred.
- All Armenian opposition MPs pledge to oppose referendum on new Constitution (1): Opposition MPs pledge to oppose a constitutional referendum, but the pledge is an intention and no constitutional change has occurred.
- Sara set to be convicted in impeachment trial (2): An impeachment verdict against the vice president is pending, but no removal or governmental change has occurred.
- Victims and Human Rights Groups Say Bill Under Consideration by Legislature Will Undermine Trust in (1): War crimes court bill is under consideration but has not passed; no legislative act has occurred.
- MATCH Act faces growing opposition in Europe over risks to global chip supply chains (1): The US MATCH Act faces opposition but has not passed, so no binding act or policy change has occurred.
- Nscale Just Paused a $45 Billion Anthropic Data Center While It Looks for Financing. Here's What Tha (3): A $45 billion data center is paused while financing is sought, so no deployment has occurred.
- Health experts preparing for measles cases to show up in Greater Cincinnati (1): Health experts are preparing for possible measles cases, but no outbreak has occurred.
- Bromsgrove residents invited to shape renewable energy (1): Residents were invited to shape renewable energy, but no policy has been adopted or change implemented yet.
- Ohio bill that regulates data centers, locks in tax breaks off to DeWine (2): The Ohio data center bill has been sent to the governor but has not yet been signed into law.
- Bank of England Holds Interest Rates Steady as ECB Raises Borrowing Costs (158): The Bank of England is expected to announce an interest-rate decision, but no decision has been made yet.
- Stung by former chief minister Siddaramaiah's public rebuke, deputy chief minister Parameshwara says (2): A former chief minister demands implementation of a caste census report; no government act has occurred yet.
- Telangana to offer data centre operators power subsidies for 10 years, sets 70% renewable energy con (1): Telangana announces planned power subsidies for data centers; the offer has not been reported as implemented.
- interest rates could rise today; failing English water companies to be taken under mutual ownersh (1): Reports a possible interest-rate rise and planned mutual ownership of water companies; neither act has occurred.
- European Energy plans 600 MW of renewables and storage for Australian data center (1): The article reports a plan for renewables and storage, which is an intention not yet acted upon.
- Dutch gov't planning modern, small-scale nuclear power plants in Gelderland, Groningen (1): The article reports that the Dutch government is planning nuclear plants, an intention not yet implemented.
- Bill sets out constitution change with two thirds MPs support and more than half of those who vote i (1): The article describes a bill setting out constitutional change subject to a future referendum, so the change has not happened.
- China's Carbon Emissions Set for First Drop in a Decade as Oil Demand Slumps (8): The reports project a future emissions fall rather than reporting a measured decline, so the change has not yet occurred.
- Nigeria: FG Targets Single-Digit Inflation in 2027 As November Rate Falls to 13.92 Percent (5): Nigeria's single-digit inflation target is a future goal, not an enacted change.
- China's Carbon Emissions Set for First Drop in a Decade as Oil Demand Slumps (12): China's emissions drop is projected, not yet confirmed as having occurred.
- ₹2,000 monthly drought relief separate from PM-Kisan, Namo aid: Maha govt (7): Maharashtra's drought relief package is an announcement, not yet appropriated or binding.
- accelerates building alliance-based space launch support system (2): NATO is accelerating construction of a space launch support system, but no system is deployed or agreement concluded.
- Ministry: Process of lifting CAATSA sanctions on Türkiye and procuring F-35 fighter jets to begin af (1): The ministry says a process to lift sanctions and procure F-35s will begin only after the S-400 transfer, so the act has not yet happened.
- Bank of England Weighs Inflation and Slower Pay Ahead of Dec. 17 Decision (2): The Bank of England decision is ahead and has not yet been made, so no act has occurred.
- AirTrunk and European Energy AUSTRALIA progress 650MW of proposed renewable energy AND STORAGE proje (1): The renewable energy and storage projects are only proposed and being progressed, not yet built or running.
- States 'outgunned' by AI cyberattacks brace for escalating crisis (1): States are bracing for a future AI crisis; the crisis itself has not happened.
- Metsola promises swift vote on EU-India trade deal (1): A promised vote on a trade deal is an intention, not a concluded agreement.
- set for 3rd rate hike this year to 1.5% amid inflation concerns (1): A central bank rate hike described as "set for" has not yet occurred.
- Europe Today: Zelenskyy seeks EU support as ceasefire talks intensify (1): The cluster reports intensifying ceasefire talks and a request for EU support, but no agreement or ceasefire has been concluded, so the consequential act has not yet happ
- Ohio bill that regulates data centers, locks in tax breaks off to DeWine (4): Ohio data-center bill passed the legislature and awaits the governor's signature, so the legal change has not yet taken effect.
- Maharashtra's Rs 57,757-crore drought package puts focus on building long-term drought resilience (2): Maharashtra drought package is announced as a focus on resilience but is not shown to be appropriated or adopted.
- India-US trade deal was never hanging by a thread, says Piyush Goyal (3): India-US trade deal is described as near the finish line but unfinished, so no agreement has been concluded.
- Australia's Great Barrier Reef at risk of suffering severe coral bleaching due to climate change (1): The cluster reports a risk of future coral bleaching, which would be a disaster with structural consequences if it occurs.
- suggests Feb 3rd 2027 for elections and referendum (1): The Fijian PM suggested a 2027 election and referendum date, an intention that has not yet been scheduled or held.
- ReNew to invest ₹13,000 crore in 2 GW renewable energy projects in Gujarat (1): ReNew announced a planned ₹13,000 crore renewable energy investment in Gujarat, an intention not yet funded or built.
- Heatwaves, coldwaves, typhoons: China steps up extreme weather warnings for 2027 (1): China plans to step up extreme weather warnings for 2027, an announced future step rather than a change that has occurred.
- Local governments want input on any legislation to allow autonomous vehicles (1): Local governments are seeking input on future autonomous-vehicle legislation, so no change has taken effect yet.
- Canada urges public to be prepared for cyberattacks, stockpile cash (8): The Canadian government issued warnings and urged preparation for cyberattacks, but no attack or binding act has occurred.
- Group - Africa Newsroom / Press release / Lesotho Government will Partner with Communities to Co (1): The Lesotho government announced a future partnership to combat grasshoppers in a press release, but the action has not happened.
- New Zealand urges public to stockpile essentials amid cyberattack fears (3): New Zealand advised citizens to stockpile essentials amid cyberattack fears, but no attack or structural consequence has occurred yet.
- Ocean Winds Set to Take 50% Stake in PGE's 1.3GW Polish Offshore Wind Farm (1): Ocean Winds is set to take a stake in a wind farm, but the deal has not yet concluded.
- Shamokin government study commission weighs potential 2027 home rule referendum (1): A study commission is weighing a potential 2027 home-rule referendum, which has not been called or held.
- Korean central bank move fought / The Arkansas Democrat-Gazette - Arkansas' Best News Source (1): The central bank move is being fought, so the act itself has not happened.
- ReNew to invest ₹13,000 crore in 2 GW renewable energy projects in Gujarat (2): ReNew announces a planned renewable energy investment, but the money has not yet been appropriated or projects built.
- Why PJM may need to cut power to data centers this summer – NBC4 Washington (3): PJM warns it may need to cut power to data centers, but no outage or cut has occurred.
- Commerce Sec. Howard Lutnick To Face Senate Grilling Over AI Chips And China (3): Commerce Secretary is scheduled to face Senate questioning, but no policy act or ruling has happened yet.
- "Whoever snatches away rights will lose their chair": Akhilesh Yadav vows caste census amid Nishad c (2): A politician's vow to conduct a caste census is an intention, not an adopted policy or census underway.
- Italy, France, Sweden, Greece: Europe's big backing of landmark trade deal with India (1): European backing of an India trade deal is support for a deal that is not reported as concluded.
- How Data Centers Can Build the Clean Energy Workforce / World Resources Institute (1): The article is analysis about how data centers can build a clean energy workforce; no act has occurred.
- Minimum wage in Michigan set to increase in 2027 (2): Michigan's minimum wage is set to increase in the future; the increase has not taken effect.
- 'A world we thought was fast disappearing': Anand Mahindra on the two men behind India EU trade deal (1): Commentary on an India-EU trade deal does not state the deal has been concluded.
- International response to large-scale prisoner swap in Belarus: springboard for peace talks (1): The cluster reports a prisoner swap framed as a springboard for peace talks, but the talks have not been concluded.
- Brazil Price Basket to Trim 2027 Inflation (1): The cluster reports a future price-basket measure intended to trim 2027 inflation that has not yet been implemented.
- How Bird Flu on a Utah Mink Farm Could Turn Into a Deadly 'Experiment' (2): The cluster reports a warning that bird flu could turn into a deadly experiment, an event that has not occurred.
- Zelensky seeks Irish help to secure ceasefire in Ukraine (1): Zelensky is seeking help for a ceasefire; the ceasefire itself has not been agreed or implemented.
- KuCoin Says It Will Seek EU Review of Russia Sanctions Transaction Ban (1): It reports an intention to seek a review, not a review or sanctions change that has happened.
- Planned US Data Center Gas Plants Surge 76%, Report Says (4): It reports planned gas plants, not plants built or operating.
- Trump Admin Opens New Legal Fight To Secure Voting Rights (1): The cluster reports only the opening of a legal fight, not a passed law, court ruling, or adopted policy.
- Australia's Great Barrier Reef at risk of suffering severe coral bleaching due to climate change (2): The reef is described as at risk of bleaching, which is a warning rather than an occurred crisis.
- Major milestone as onshore work begins for Berwick Bank wind farm (1): Onshore work beginning is construction starting, not an operating plant or completed change.
- Compass Plans to Donate COMP360 Psilocybin to VA for Veterans With TRD, Pending FDA Approval (1): A planned psilocybin donation to the VA is pending FDA approval and has not yet occurred.
- Minimum wage in Michigan set to increase in 2027 (3): Michigan's minimum wage increase is scheduled for 2027 and has not yet taken effect.
- County and Vaccine Vets Expand Access to Free Preventive Pet Care Through 15 Community Events in (1): The cluster announces free pet care events scheduled for 2027, which have not yet occurred.
- Broadcom is reportedly adding a glass substrate pilot line to its AI chip supply chain — TOPPAN join (1): The cluster reports a planned glass substrate pilot line for 2027, which has not yet been built.
- Plans for wind farm development off Waterford coast progress to next stage (2): The wind farm plans progressing to the next stage are pre-construction development, not an operating plant.
- Montana Minimum Wage Set to Increase January 1st (3): The Montana minimum wage increase is announced for a future date and has not yet taken effect.
- Cutting data center power may prevent grid outages (62): The grid operator warns that power cuts may be needed, but no cut or outage has occurred.
- Calls for Tougher Russian Arctic LNG Sanctions and Icebreaker Repair Curbs (1): CSIS urges sanctions and repair curbs, but no sanctions have been imposed.
- Donald Trump could put off threatened tariffs: Hoekstra (7): The articles report only that threatened tariffs might be postponed, which is an intention rather than an imposed sanction or concluded deal.
- Holiday Ceasefire to Cover Black Sea if Ukraine Refrains From Strikes, Peskov Says (3): Conflicting reports describe a proposed holiday ceasefire that has not been agreed or implemented.
- Arab News / UN Yemen envoy seeks Iran's support to avert further escalation, revive peace talks (1): The UN Yemen envoy is seeking Iran's support to revive peace talks, but talks have not been revived and no ceasefire has been agreed.
- warns Mali, Burkina Faso, Niger of major sanctions over Iran deal (1): The US warned Mali, Burkina Faso and Niger of major sanctions over an Iran deal, but sanctions have not been imposed.
- ConnectWise Execs: Agentic AI Will Change How MSPs Deliver Services, Fight Cyberattacks In 2027 (1): It reports an executive prediction that agentic AI will change services in 2027, an intention not yet occurred.
- Stung by former chief minister Siddaramaiah's public rebuke, deputy chief minister Parameshwara says (3): The articles report demands and plans to discuss implementing a caste census report, but no implementation has occurred.
- Springfield seeks public input on data center ban or regulations; shares possible plans (1): Springfield is only seeking public input on possible data center bans or regulations; no rule has been adopted.
- Shetland MSP Hannah Mary Goodlad highlights 'a lot of misinformation' around data centres in Scotlan (1): The cluster reports a policy announcement about data centres in Scotland, an announced rule that has not yet been adopted or implemented.
- Hochul seeks narrower data center rules as Dec. 23 deadline nears (1): The governor is seeking narrower data-center rules before a deadline, which is a proposal not yet enacted.
- US, EU trade deals to boost Indian optical fibre makers, improve export competitiveness: STL (1): The title describes trade deals that would boost exports, but the deals are anticipated, not concluded or signed.
- India's trade deals could bring weighted average import tariff down to 5% from 6% (1): The title says trade deals could lower tariffs, but this is a possible future effect, not an enacted change.
- India-EU trade deal may hit Turkey in Europe and India (1): An India-EU trade deal may affect Turkey and India, but the deal is not reported as concluded or signed.
- Report recommends taxing data center energy use to offset impacts, existing incentives (1): A report recommends taxing data center energy use, but the tax has not been adopted or implemented.
- Temple weighs data center agreements for Synergy Industrial Park (1): A city is weighing data center agreements, but no deal has been concluded or signed.
- Minneapolis City Council votes on data center regulations after Frey veto (1): The Minneapolis City Council is voting on data center regulations after a veto, but no adopted rule or override outcome is reported.
- seeks Speaker's help in impeachment 'bribery' probe (1): An impeachment probe seeking assistance is an ongoing investigative step, not a concluded act that changes governance.

