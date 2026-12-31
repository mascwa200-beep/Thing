# History index

`CLAUDE-archive-2026-11-30.md` is the whole project log as it stood on 30 November 2026, when
CLAUDE.md was cut down to its standing rules. It is **frozen**: never edit it. New history goes in
`docs/history/YYYY-MM-DD-<slug>.md` files beside it (see CLAUDE.md, "Writing history").

Every heading is listed with its line number, so a section can be read without loading the file:
`sed -n '<from>,<to>p' docs/history/CLAUDE-archive-2026-11-30.md`, or the Read tool with an offset.
Code comments that say a lesson is "recorded in CLAUDE.md" mean this archive. Grep it by keyword:
`grep -n 'keyword' docs/history/CLAUDE-archive-2026-11-30.md`.

351 headings. Indentation is heading depth.

| Line | Section |
|---:|---|
| 7 | What this is |
| 14 | Build / CI / release model |
| 34 | Branch strategy (IMPORTANT) |
| 42 | Key subsystems (where things live) |
| 78 | On-device setup the user must do |
| 84 | Status (as of this handoff) |
| 94 | &nbsp;&nbsp;&nbsp;&nbsp;Shipped this session (dev branch `claude/loving-edison-bd65oa`) |
| 163 | &nbsp;&nbsp;&nbsp;&nbsp;Owner-reported this session (updater fix + J.A.R.V.I.S. redesign — in progress) |
| 180 | &nbsp;&nbsp;&nbsp;&nbsp;Shipped this session — visual overhaul (dev branch `claude/loving-edison-bd65oa`, #53–#60 all merged) |
| 229 | &nbsp;&nbsp;&nbsp;&nbsp;Owner batch — Pip-Boy nav + fixes (this session cont., #64–#67 all merged) |
| 257 | &nbsp;&nbsp;&nbsp;&nbsp;Tab redesign + cleanups (this session cont., #69–#76 all merged) |
| 286 | &nbsp;&nbsp;&nbsp;&nbsp;Pip-Boy build-out + objectives overhaul + auto-update (this session cont., #79–#93 all merged) |
| 326 | &nbsp;&nbsp;&nbsp;&nbsp;Radio overhaul + cleanups (this session cont., #94–#98 all merged) |
| 356 | &nbsp;&nbsp;&nbsp;&nbsp;Radio sleep timer + screenshot-driven Fallout batch (this session cont., #100–#106 all merged) |
| 388 | &nbsp;&nbsp;&nbsp;&nbsp;Screenshot-driven Fallout batch #2 (this session cont., #108–#111 all merged) |
| 413 | &nbsp;&nbsp;&nbsp;&nbsp;Owner follow-ups — PipFrame feeds · ICY now-playing · condition figure (this session cont., #113–#115 merged) |
| 433 | &nbsp;&nbsp;&nbsp;&nbsp;GrapheneOS / Pixel security arc + Spaceballs Ludicrous Speed (this session, #197–#200 merged + a WiFi/audit batch) |
| 484 | &nbsp;&nbsp;&nbsp;&nbsp;Reflection pass · console fixes · Phase 4 skills (this session cont., #202–#206 merged + a procedure tool) |
| 515 | &nbsp;&nbsp;&nbsp;&nbsp;Keyboard flush · markets readability · launcher integrations · Reactor Dial (this session cont., #208–#214 merged) |
| 559 | &nbsp;&nbsp;&nbsp;&nbsp;Reactor Deck + Iron-Man-OS wallpaper + breadth/mood + trace-driven fixes (this session cont., #215–#229 all merged) |
| 602 | &nbsp;&nbsp;&nbsp;&nbsp;"Blackbox" tamper-evident audit ledger — Slice 1 (this session cont.) |
| 724 | &nbsp;&nbsp;&nbsp;&nbsp;Removed — both "deck" features (this session, owner asked "remove the entire deck tab and features") |
| 735 | &nbsp;&nbsp;&nbsp;&nbsp;S.P.E.C.I.A.L. → a real game (owner: "make S.P.E.C.I.A.L. actually do something, write a whole game") |
| 780 | &nbsp;&nbsp;&nbsp;&nbsp;S.P.E.C.I.A.L. → a real-world game — the "bleed into reality" expansion (this session, #243–#248 all merged) |
| 828 | &nbsp;&nbsp;&nbsp;&nbsp;S.P.E.C.I.A.L. — more game features + the CP2077-on-mobile gesture redesign (this session cont., #249–#258 merged + gesture slice) |
| 863 | &nbsp;&nbsp;&nbsp;&nbsp;S.P.E.C.I.A.L. → a Fallout LIFE-SIM ("The Sims but I'm the Sim") — accepted brief, in progress |
| 995 | &nbsp;&nbsp;&nbsp;&nbsp;Life-sim follow-up — ambient-sensing privacy toggle (post-#259, new PR) |
| 1004 | &nbsp;&nbsp;&nbsp;&nbsp;TOOLS visual unification — sibling tabs to the STATS Pip-Boy look (PR #261) |
| 1032 | &nbsp;&nbsp;&nbsp;&nbsp;PIP-BOY navigation restructure — STATS/ITEMS/DATA on top, the game split across them (PR #262, merged) |
| 1065 | &nbsp;&nbsp;&nbsp;&nbsp;Life profile — the operator's REAL self bleeds into the S.P.E.C.I.A.L. game (PR #263, merged) |
| 1143 | &nbsp;&nbsp;&nbsp;&nbsp;Survival check-in push notifications (PR #270, merged, commit — squash) |
| 1158 | &nbsp;&nbsp;&nbsp;&nbsp;Survival TIPS push notifications — 310-tip rotating catalog (PR #271, merged, commit — squash) |
| 1172 | &nbsp;&nbsp;&nbsp;&nbsp;ITEMS page — catalog 22→37 + a LOADOUT panel (PR #272, merged, commit — squash) |
| 1188 | &nbsp;&nbsp;&nbsp;&nbsp;Item economy — crafting tier-up + rarity-weighted loot table (PR #273, merged, commit — squash) |
| 1271 | &nbsp;&nbsp;&nbsp;&nbsp;GEO-GATED WASTELAND — the "go there to get/do things" overhaul (accepted, in progress) |
| 1329 | &nbsp;&nbsp;&nbsp;&nbsp;Survival-tip notification — stuck-on-tip-0 + too-frequent (owner screenshot, PR #282) |
| 1342 | &nbsp;&nbsp;&nbsp;&nbsp;LARP batch L1–L5 + depth batch + AR camera (this session, dev branch `claude/loving-edison-bd65oa`, #286–#292) |
| 1396 | &nbsp;&nbsp;&nbsp;&nbsp;Shipped (prior session, dev branch `claude/nice-cori-0zkrjm`) |
| 1480 | &nbsp;&nbsp;&nbsp;&nbsp;Known follow-ups / not done |
| 1488 | &nbsp;&nbsp;&nbsp;&nbsp;AR wasteland + LARP batch (owner-driven, in progress) |
| 1501 | &nbsp;&nbsp;&nbsp;&nbsp;AR wasteland 3D rework — the "real, indoor/outdoor, geo-anchored" arc (this session, #315–#318 all merged) |
| 1541 | &nbsp;&nbsp;&nbsp;&nbsp;AR wasteland Fallout AESTHETIC arc — Slices 1–4 + a quest fix (this session, #322–#328 all merged) |
| 1584 | &nbsp;&nbsp;&nbsp;&nbsp;Survival-needs DEPTH arc — a real Sims-style survival layer (this session, #333–#346 all merged) |
| 1629 | &nbsp;&nbsp;&nbsp;&nbsp;Item-economy + well-fed buff follow-ups (this session, #344–#348 all merged) |
| 1642 | &nbsp;&nbsp;&nbsp;&nbsp;PHONE PENALTIES — "neglect bites the phone" (owner ask, #349–#353 all merged, OPT-IN default OFF) |
| 1692 | &nbsp;&nbsp;&nbsp;&nbsp;CAMERA/MIC DETECT THE NEEDS — auto-care (owner ask, #354–#356 all merged) |
| 1710 | &nbsp;&nbsp;&nbsp;&nbsp;SMART FULL-SCREEN SELF-CARE CHECK-INS (owner ask, #358–#360 all merged) |
| 1743 | &nbsp;&nbsp;&nbsp;&nbsp;Deep-links · RAM diet · INVASIVE LOCK · SURVIVE search (owner batch, #362–#367 all merged) |
| 1793 | &nbsp;&nbsp;&nbsp;&nbsp;Survival visual diagrams + Sexual-Health guide + the FLOATING GAME OVERLAY (this session, #369–#374 merged) |
| 1839 | &nbsp;&nbsp;&nbsp;&nbsp;Autonomous continuation — classifier fix, encounters, overlay S3 (this session cont., #376–#378 merged) |
| 1870 | &nbsp;&nbsp;&nbsp;&nbsp;News: Trending page · EMERGENCY alert type · market strip under each article (#380–#382 merged) |
| 1908 | &nbsp;&nbsp;&nbsp;&nbsp;Ambient-sensing audit — "is it just visual?" (#386 merged) |
| 1925 | &nbsp;&nbsp;&nbsp;&nbsp;Survival offline/depth · animal-habitat map · Trading-Places market strip · Social→News (this session, #387–#390 merged) |
| 1967 | &nbsp;&nbsp;&nbsp;&nbsp;Market strip ×40 · news infographics · BREAKING NEWS takeover (this session cont., #392–#395 merged) |
| 2002 | &nbsp;&nbsp;&nbsp;&nbsp;ORACLE — the magnum opus: J.A.R.V.I.S.'s cross-signal foresight engine (this session, #397–#399 merged) |
| 2030 | &nbsp;&nbsp;&nbsp;&nbsp;News reaction-strip cleanup + Windows desktop port (Phase A) + Starfleet identity overhaul (Phase 1.1–1.5) + MOOD→blocky-segments (this session, dev branch `claude/loving-edison-bd65oa`) |
| 2097 | &nbsp;&nbsp;&nbsp;&nbsp;THE FOUR-PART DIRECTIVE (this session, all shipped on `claude/loving-edison-bd65oa`, PR #425 open) |
| 2163 | &nbsp;&nbsp;&nbsp;&nbsp;DESKTOP COMPANION + LAN REMOTE CONTROL — "AnyDesk minus the video" (this session, S1–S7 shipped) |
| 2224 | &nbsp;&nbsp;&nbsp;&nbsp;KB engine state (task #73, standing) — UPDATED this session |
| 2294 | &nbsp;&nbsp;&nbsp;&nbsp;"MARKET REACTION + IMPACT" desk-note card (owner spec, this session) |
| 2349 | &nbsp;&nbsp;&nbsp;&nbsp;⚠️ WEEKLY USAGE LIMIT hit mid-KB-waves (resets Aug 12, 4pm UTC) |
| 2356 | &nbsp;&nbsp;&nbsp;&nbsp;SENSORIUM — ambient environment sensing, rebuilt overpowered (this session, S1–S6) |
| 2410 | &nbsp;&nbsp;&nbsp;&nbsp;MAPS & SKY overhaul — owner directive, in progress (this session, PR #426) |
| 2468 | &nbsp;&nbsp;&nbsp;&nbsp;MAP (#90/#91) — the last program of the MAPS & SKY overhaul (this session, all pushed) |
| 2545 | &nbsp;&nbsp;&nbsp;&nbsp;WEATHER — rebuilt to the MAPS & SKY standard (this session, PR #427) |
| 2611 | &nbsp;&nbsp;&nbsp;&nbsp;ORACLE gains the comfort core (`5a5fad7`, same PR) |
| 2633 | &nbsp;&nbsp;&nbsp;&nbsp;The brief says what the temperature does (#428, merged `61d28df`) |
| 2653 | &nbsp;&nbsp;&nbsp;&nbsp;THE LCARS IDENTITY ARC — the app becomes the ship's computer (this session, PR #430) |
| 2770 | &nbsp;&nbsp;&nbsp;&nbsp;THE ORACLE ARC — it reaches you again, and starts learning (this session, PR #431, merged `abf7a07`) |
| 2846 | &nbsp;&nbsp;&nbsp;&nbsp;HOME LEADS WITH THE ORACLE (PR #432, merged `c63c811`) |
| 2871 | &nbsp;&nbsp;&nbsp;&nbsp;MARKETS LEARNS WHAT IT WAS ALREADY BEING HANDED (PR #433) |
| 2918 | &nbsp;&nbsp;&nbsp;&nbsp;ECONOMY SAYS HOW OLD ITS NUMBERS ARE (PR #434) |
| 2972 | &nbsp;&nbsp;&nbsp;&nbsp;THREE PLACES THE APP WAS MORE CONFIDENT THAN ITS DATA (PR #435, merged `f6fc38e`) |
| 3016 | &nbsp;&nbsp;&nbsp;&nbsp;DAY AHEAD — the Computer stops describing now and starts projecting forward (PR #437) |
| 3082 | &nbsp;&nbsp;&nbsp;&nbsp;THE COMPUTER READS ITS OWN APP (PR #438) |
| 3142 | &nbsp;&nbsp;&nbsp;&nbsp;THE EMERGENCY PATH (PR #439) |
| 3193 | &nbsp;&nbsp;&nbsp;&nbsp;THE VOICE PATH (this session, PR #440) |
| 3260 | &nbsp;&nbsp;&nbsp;&nbsp;SEARCH THIS DEVICE (this session cont., PR #440) |
| 3299 | &nbsp;&nbsp;&nbsp;&nbsp;Notes and diary can be corrected (same PR) |
| 3318 | &nbsp;&nbsp;&nbsp;&nbsp;THE CONSOLE GETS WHAT THE VOICE PATH GOT (this session cont., PR #441) |
| 3363 | &nbsp;&nbsp;&nbsp;&nbsp;THE COMPUTER TEACHES YOU (this session cont., PR #442) |
| 3433 | &nbsp;&nbsp;&nbsp;&nbsp;THE DESKTOP LEARNS TOO — the Windows companion moves in tandem (this session, PR #443) |
| 3522 | &nbsp;&nbsp;&nbsp;&nbsp;HOW MUCH TO TRUST WHAT YOU ARE SEEING (this session, PR #444) |
| 3583 | &nbsp;&nbsp;&nbsp;&nbsp;THE DESKTOP UPDATES ITSELF (this session, PR #445) |
| 3640 | &nbsp;&nbsp;&nbsp;&nbsp;STUDY, OVERPOWERED — marked answers, a real record, and a way back (this session, PR #446) |
| 3707 | &nbsp;&nbsp;&nbsp;&nbsp;THE STUDY RECORD REACHES YOU WHERE YOU ARE (this session cont., PR #447) |
| 3752 | &nbsp;&nbsp;&nbsp;&nbsp;KHAN LEARNING · LIVE DESKTOP NEWS · EXPANSION PACKS (this session, PR #448) |
| 3874 | &nbsp;&nbsp;&nbsp;&nbsp;PROCEDURES BECOME QUESTIONS · packs on the phone (this session cont., PR #448) |
| 3916 | &nbsp;&nbsp;&nbsp;&nbsp;THE WARNINGS THE APP HELD AND NEVER SAID (this session cont., PR #448) |
| 3970 | &nbsp;&nbsp;&nbsp;&nbsp;THE ORIGINAL-SERIES ARC — the console changes era, and gains a lore library (PR #448) |
| 4054 | &nbsp;&nbsp;&nbsp;&nbsp;FILLING THE LIBRARY'S HOLES (owner chose this over more lore waves; task #179) |
| 4106 | &nbsp;&nbsp;&nbsp;&nbsp;FILLING THE LIBRARY'S REAL HOLES (this session, PR #448) |
| 4186 | &nbsp;&nbsp;&nbsp;&nbsp;THE SAFETY FEEDS WERE BEING HANDED MORE THAN THEY READ (this session, PR #448) |
| 4253 | &nbsp;&nbsp;&nbsp;&nbsp;THREE SHELVES THAT DID NOT HOLD WHAT THEY ADVERTISED (this session, PR #448) |
| 4323 | &nbsp;&nbsp;&nbsp;&nbsp;LIVE TELEVISION — both platforms (this session, PR #448 cont., V1–V5 all pushed) |
| 4419 | &nbsp;&nbsp;&nbsp;&nbsp;THE THIRD SOUND SOURCE, and a way to compile Android here at last (this session cont.) |
| 4465 | &nbsp;&nbsp;&nbsp;&nbsp;SIX MORE PLACES THE APP WAS MORE CONFIDENT THAN ITS DATA (this session, PR #448) |
| 4549 | &nbsp;&nbsp;&nbsp;&nbsp;THE CHANNEL LIST GOES WORLDWIDE — 5 curated channels become 41 (this session, PR #448) |
| 4631 | &nbsp;&nbsp;&nbsp;&nbsp;THE GUIDE DIAGRAMS COST 68 MB TO SHOW 780 PIXELS (this session, PR #448) |
| 4689 | &nbsp;&nbsp;&nbsp;&nbsp;STARDATES: THE CORE GETS ITS CALLERS (this session, PR #448) |
| 4785 | &nbsp;&nbsp;&nbsp;&nbsp;ALERTS THAT MEAN SOMETHING — the four-part directive (this session, PR #448) |
| 4852 | &nbsp;&nbsp;&nbsp;&nbsp;THE SWEEP — the feed audit's remaining MEDIUM findings (same PR, `a2a7431`, `a5423d4`) |
| 4902 | &nbsp;&nbsp;&nbsp;&nbsp;THEATER + THE CONSISTENCY ARC — the owner's two-part rebuke, answered (this session, PR #449) |
| 5028 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;B10b + the two review triages (this session cont. — the arc COMPLETE, all pushed) |
| 5071 | &nbsp;&nbsp;&nbsp;&nbsp;S10 — the standalone star map, finished (this session, PR #464) |
| 5211 | &nbsp;&nbsp;&nbsp;&nbsp;S10g — the star map keeps itself current, and three claims are corrected (this session, PR #464) |
| 5321 | &nbsp;&nbsp;&nbsp;&nbsp;A NINTH BOARD ROW WOULD HAVE BEEN UNDROPPABLE BY SILENCE (this session cont.) |
| 5354 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ The enum sweep: 86 enums, ZERO findings — and a bug in the sweep itself |
| 5375 | How to continue (new session) |
| 5382 | &nbsp;&nbsp;&nbsp;&nbsp;ONE WIDGET, AND IT SAYS WHY (this session, `8daebdd`) |
| 5461 | &nbsp;&nbsp;&nbsp;&nbsp;THE GATES THAT COULD NOT FIRE (this session, PR on `claude/loving-edison-bd65oa`) |
| 5582 | &nbsp;&nbsp;&nbsp;&nbsp;THE CABLE BOX — live TV gets channel numbers, on both platforms (this session, PR #449) |
| 5661 | &nbsp;&nbsp;&nbsp;&nbsp;THE IMAGE ARC FINISHED, AND FIVE BUGS UNDER IT (this session cont., PR #449) |
| 5720 | &nbsp;&nbsp;&nbsp;&nbsp;FIVE BUGS, ALL IN CODE CI COULD ONLY COMPILE |
| 5782 | &nbsp;&nbsp;&nbsp;&nbsp;SIX MORE, FOUND BY FOLLOWING RESOURCES AND ENUMERATING IDENTIFIERS (this session cont., PR #449) |
| 5884 | &nbsp;&nbsp;&nbsp;&nbsp;THE IMAGE WAVE FINISHED, AND HALF ITS PICKS WERE WRONG (this session cont., PR #449) |
| 5946 | &nbsp;&nbsp;&nbsp;&nbsp;THE ACOUSTIC INTERROGATOR — N0 + P1 (this session, PR on `claude/loving-edison-bd65oa`) |
| 6091 | &nbsp;&nbsp;&nbsp;&nbsp;R1 — the rolling transcript, and a correction to the plan (this session cont.) |
| 6145 | &nbsp;&nbsp;&nbsp;&nbsp;THE INTERROGATOR'S NATIVE LAYER AND CAPTURE PATH — R1, N1, N2, VAD (this session cont.) |
| 6251 | &nbsp;&nbsp;&nbsp;&nbsp;THE ACOUSTIC INTERROGATOR — slices N0–U1 (this session, PR #449, branch `claude/loving-edison-bd65oa`) |
| 6394 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The adjudicator links — the ggml pin, measured (run 1833 green) |
| 6446 | &nbsp;&nbsp;&nbsp;&nbsp;THE READER — a DOM decimator, on both platforms (this session, PR #449) |
| 6549 | &nbsp;&nbsp;&nbsp;&nbsp;FEATURES 3 & 4 — the media engine, SponsorBlock, and the hardware harvester (this session, PR #449) |
| 6633 | &nbsp;&nbsp;&nbsp;&nbsp;KB CONTENT — two waves merged this session (Fable ultracode workflows) |
| 6666 | &nbsp;&nbsp;&nbsp;&nbsp;THE DESKTOP BECOMES THE PHONE — `:core:feeds`, and the switches that did nothing (this session, PR #449 cont., branch `claude/loving-edison-bd65oa`) |
| 6774 | &nbsp;&nbsp;&nbsp;&nbsp;PART D FINISHED, AND PART E's SUB-PAGES — the map, the crash console, the sibling rail |
| 6879 | &nbsp;&nbsp;&nbsp;&nbsp;THEATER's 403, and PART G — the desktop stops being one window (this session, PR #449 cont.) |
| 6979 | &nbsp;&nbsp;&nbsp;&nbsp;THE 403 ARC — a JavaScript engine in the APK, and a radio that stays tuned (this session, PR #450) |
| 7079 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;T4 shipped, then a 20-agent verification pass — and it falsified one of its own blockers |
| 7154 | &nbsp;&nbsp;&nbsp;&nbsp;THE ENGINE SAYS WHAT IT IS — D1/D2/D3, and a forensic case of mine that was wrong (this session) |
| 7252 | &nbsp;&nbsp;&nbsp;&nbsp;THE WIDGET LAYER — seven providers diagnosed, three kept (this session, `a40c3a5`, CI 1911 green) |
| 7367 | &nbsp;&nbsp;&nbsp;&nbsp;BOTH APPS UPDATE THEMSELVES, and the image sourcer stops picking the wrong article (this session, `4bb1d2c` + `2c97d12`) |
| 7374 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Part B — the tap is gone, and the note in this file that said it could not be was stale |
| 7429 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Part A — the image sourcer chose the wrong article and *refused the right one* |
| 7475 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Also settled this session |
| 7484 | &nbsp;&nbsp;&nbsp;&nbsp;THE STANDBY DISPLAY, AND BOTH APPS UPDATING THEMSELVES WITH NOBODY WATCHING (this session, PR #450) |
| 7656 | &nbsp;&nbsp;&nbsp;&nbsp;THE THEATER 403 — R8 renamed away the class Python looks up (this session, PR #451, merged) |
| 7738 | &nbsp;&nbsp;&nbsp;&nbsp;THE LONG WATCH — the desktop remembers the world, and tells you what is strange (this session) |
| 7873 | &nbsp;&nbsp;&nbsp;&nbsp;SINCE YOU LAST LOOKED — the long watch's last slice (this session, PR #453) |
| 8000 | &nbsp;&nbsp;&nbsp;&nbsp;HEALTH — a MacroFactor-class nutrition and body tab (this session, PR #454, branch `claude/loving-edison-bd65oa`) |
| 8143 | &nbsp;&nbsp;&nbsp;&nbsp;THE HEALTH TAB FINISHED — export, custom foods, photographs, Health Connect (this session cont.) |
| 8276 | &nbsp;&nbsp;&nbsp;&nbsp;The desktop "Error" dialog on SPACE WEATHER (this session, PR #455) |
| 8346 | &nbsp;&nbsp;&nbsp;&nbsp;THE FAULT SAYS WHERE, AND THE HARNESS GAINS THE REAL DIRECTORY (this session, PR #455 follow-up) |
| 8417 | &nbsp;&nbsp;&nbsp;&nbsp;THE CLAMP, AND THE CENSUS THAT SAYS WHY IT IS ONLY A CONTAINMENT (PR #456, merged `1d7a736`) |
| 8551 | &nbsp;&nbsp;&nbsp;&nbsp;EVERY FOOD BARCODE, OFFLINE — and the gate that reported clean having compiled nothing (PR #457) |
| 8698 | &nbsp;&nbsp;&nbsp;&nbsp;THE HEALTH RECORD, FINISHED — eight slices closing the request (this session, PR #458) |
| 8808 | &nbsp;&nbsp;&nbsp;&nbsp;FOUR THINGS THE HEALTH TAB DID NOT DO, HAVING SAID IT DID (this session, PR #459) |
| 8927 | &nbsp;&nbsp;&nbsp;&nbsp;A LOCAL DAY IS NOT 86,400,000 MILLISECONDS (this session, PRs #460–#462, all merged) |
| 9029 | &nbsp;&nbsp;&nbsp;&nbsp;EVERY MACRO THE FOOD CARRIES, AND A STANDALONE APP THAT IS ONLY THIS (this session, PR #464) |
| 9044 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The measurements that decided the design |
| 9064 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;What shipped |
| 9109 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Three defects found by reading, each of which would have shipped |
| 9129 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ AN UNEXPLAINED CI DEATH, and how to read this shape |
| 9155 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Verification, all local and free |
| 9176 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Still to do |
| 9193 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Both apps green on `0d0600b`, and the measured sizes |
| 9233 | &nbsp;&nbsp;&nbsp;&nbsp;THE STANDALONE NUTRITION APP — the health tab as its own application (this session, PR #464) |
| 9366 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The same PR, continued — the recipe, Guava, and the five gaps |
| 9503 | &nbsp;&nbsp;&nbsp;&nbsp;TWO APPLICATIONS, ONE HEAP CEILING — and the gate that could not see past a test name (this session, PR #464) |
| 9614 | &nbsp;&nbsp;&nbsp;&nbsp;FOUR REASONS THERE WAS NO DOWNLOAD ARROW (this session, PR #464) |
| 9678 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ CORRECTION, one round later: THE STEP SUMMARY RENDERS NOWHERE ON THE OWNER'S PHONE |
| 9715 | &nbsp;&nbsp;&nbsp;&nbsp;THE HEALTH TAB, FINISHED — and two things it computed and never showed (this session, PR #464) |
| 9793 | &nbsp;&nbsp;&nbsp;&nbsp;FOUR THINGS THAT WERE RIGHT AND HAD NO CALLER (this session, PR #464 cont.) |
| 9898 | &nbsp;&nbsp;&nbsp;&nbsp;THE 63-FINDING AUDIT BACKLOG, WORKED — and the gate that was believed impossible (this session, PR #464) |
| 10036 | &nbsp;&nbsp;&nbsp;&nbsp;THE POTATO PASS — both apps adapt to the device they are actually on (this session, PR #464) |
| 10062 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The measurements that changed or cancelled a plan item |
| 10078 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;What the slices actually found |
| 10115 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ THE OPERATIONAL FAILURE OF THIS ARC, and it is the most important line here |
| 10131 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Verification, and a sixth way a green test proves nothing |
| 10158 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Still unwired, and said plainly |
| 10176 | &nbsp;&nbsp;&nbsp;&nbsp;THE FIVE BUDGETS NOTHING READ, AND THE EMERGENCY FEED'S FIVE-HOUR ERROR (this session cont., PR #464) |
| 10275 | &nbsp;&nbsp;&nbsp;&nbsp;THREE FEED DATES, AND A BUNDLE THAT ANSWERED AN EMPTY SHELF (this session cont., PR #464) |
| 10376 | &nbsp;&nbsp;&nbsp;&nbsp;THE DISK VEIN, CLOSED — and four models where the notes said two (this session, PR #464) |
| 10475 | &nbsp;&nbsp;&nbsp;&nbsp;THE SKY ARC — comets, and the companion catches up (this session, PR #464) |
| 10578 | &nbsp;&nbsp;&nbsp;&nbsp;THE PLANETARIUM — the sky map becomes Stellarium (this session, PR #464, S1–S7) |
| 10611 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The measurements that overruled the plan |
| 10635 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The defects, all found by running shipped code rather than reading it |
| 10660 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Design decisions worth keeping |
| 10681 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;S7c — the ecliptic and the celestial equator (this commit) |
| 10745 | &nbsp;&nbsp;&nbsp;&nbsp;S11 — THE DEEP TIER: what it costs, what it buys, and why it is NOT built (this session, PR #464) |
| 10808 | &nbsp;&nbsp;&nbsp;&nbsp;What DID ship: the map stops lying about its own ceiling (`b2ff8cb`) |
| 10833 | &nbsp;&nbsp;&nbsp;&nbsp;`:core:sky` gets its first test source set, and it found a trap (`this commit`) |
| 10885 | &nbsp;&nbsp;&nbsp;&nbsp;THE STAR MAP STANDS ON ITS OWN — horizon-locked, tiered, and down to API 23 (this session, PR #464) |
| 10903 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Part A — the map opens following the phone |
| 10918 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Part C — SkyBudget, and the trap the whole file is shaped around |
| 10948 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Part B — independence proved, not asserted |
| 10979 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Part D — minSdk 26 → 23, and three things that had to be true first |
| 11018 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Method notes worth reusing |
| 11094 | &nbsp;&nbsp;&nbsp;&nbsp;THE SKY MAP SPUN WHEN YOU POINTED IT UP — one sign, negated twice (this session, PR #464) |
| 11162 | &nbsp;&nbsp;&nbsp;&nbsp;The horizon, the planets and every tap join the stars' frame (same PR) |
| 11224 | &nbsp;&nbsp;&nbsp;&nbsp;S11 — THE DEEP TIER: G<15, 36.9 million stars, built in CI (this session, PR #464) |
| 11242 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The builder had to stop holding the sky in memory |
| 11266 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ THE FINDING WORTH KEEPING: the archive does not answer twice the same way |
| 11280 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;What is now where, and why |
| 11303 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Two defects found on the way, neither of them the thing being built |
| 11312 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The test's split, and why it stops pinning numbers |
| 11338 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ Not committed, and untracking saves nothing retroactively |
| 11346 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The updater says when a build will not fit |
| 11355 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ Owner-verify on the Pixel — and the cost you accepted |
| 11379 | &nbsp;&nbsp;&nbsp;&nbsp;S11 continued — the first cold build, and the verifier that rejected a correct catalogue |
| 11523 | &nbsp;&nbsp;&nbsp;&nbsp;THE RIFT QUESTION, MEASURED — item G answered, and the rebuild it argues for (this session) |
| 11588 | &nbsp;&nbsp;&nbsp;&nbsp;THE MILKY WAY IS REBUILT FROM G<15 (this session, `706cb7c` + `550d76e`, PR #464) |
| 11599 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ THE RESCALE WAS THE POINT, NOT THE ASSET — and one measurement is the whole argument |
| 11622 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ THE LIKE-FOR-LIKE TRAP, AND IT NEARLY SHIPPED A FALSE CLAIM |
| 11643 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The gate, and why each piece is load-bearing |
| 11662 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Verification worth copying |
| 11684 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ A SIXTH WAY A GREEN TEST PROVES NOTHING |
| 11697 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Two figures the first green run corrected (`550d76e`) |
| 11709 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Also corrected in `MilkyWay.kt` |
| 11728 | &nbsp;&nbsp;&nbsp;&nbsp;THE NUTRITION APP — scanner, database and layout (this session, PR #464) |
| 11745 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The scanner (`2f47cac`) — the defect was one omission, proven not guessed |
| 11785 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The database leaves the APK (`841029a`) |
| 11812 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;CI: the corpus can finally grow (`2b43c5d`) |
| 11824 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Layout: `Row` does not wrap, and 19 of 23 held controls that cannot shrink |
| 11846 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ New gate: `tools/kotlin_missing_return.py` |
| 11858 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Verification, and two more of the recurring habit |
| 11881 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Open |
| 11903 | &nbsp;&nbsp;&nbsp;&nbsp;THE NUTRITION APP, CONTINUED — the pack that deleted itself, and the search that never was (this session, PR #464) |
| 11964 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ AN EMPTY EXPRESSION IN A COMMENT, AND THE TWO RUNS IT COST |
| 11996 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ `actions/cache` DECLARES `post-if: success()` — a failed job never banks its work |
| 12017 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ `tools/nutrition_compile_check.sh` — the gate the CI failure named |
| 12037 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ A `Row` NEITHER WRAPS NOR SHRINKS: whatever does not fit is simply not drawn |
| 12063 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Measured, from the two green runs |
| 12085 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ A cost to be deliberate about before touching the builder |
| 12120 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Open |
| 12142 | &nbsp;&nbsp;&nbsp;&nbsp;THE WIDGET BECOMES THE MOCKUP — six slices (this session, PR on `claude/loving-edison-bd65oa`) |
| 12164 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Platform facts, read out of `android-all` rather than recalled |
| 12177 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The water block, and why probing first changed the design |
| 12205 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Petrol, data used, and a cycle day that is not a day every month has |
| 12232 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Texts and mail, and the credential gate that did not exist |
| 12269 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Two silent-truncation defects I introduced, and the fix |
| 12278 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Method notes worth reusing |
| 12316 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The station list is now proven to reach the phone (`ceb0aac4`, run 2161 green) |
| 12354 | &nbsp;&nbsp;&nbsp;&nbsp;THE WIDGET REACHES THE MOCKUP, AND EMAIL LINKS WITH NO PASSWORD (this session, PR #464) |
| 12371 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The widget half — and the two defects were worth more than the features |
| 12411 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The mail half — what the number means is the whole design |
| 12464 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Verification techniques worth reusing |
| 12481 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ TWO NEW FALSE-POSITIVE SHAPES FOR `tools/android_resolve_check.sh`, both now in its own header |
| 12496 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ M4 — RETIRING IMAP — IS DELIBERATELY NOT DONE |
| 12505 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ Owner-verify on the Pixel — CI compiles a widget, it never draws one or reads a notification |
| 12518 | &nbsp;&nbsp;&nbsp;&nbsp;"I CAN'T FIND IT" — the mail setting was findable four ways and none of them worked (this session, `b1c0d032`) |
| 12537 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ WHICH FIELD TAKES THE WORDS IS THE WHOLE DESIGN |
| 12564 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The verification, and it is the reusable part |
| 12588 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Considered and rejected, each on evidence |
| 12607 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Also corrected |
| 12615 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ The systemic gap — recorded, deliberately not fixed |
| 12624 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Shipped |
| 12635 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ Owner-verify on the Pixel |
| 12645 | &nbsp;&nbsp;&nbsp;&nbsp;THE SENSORIUM STOPS THROWING AWAY WHAT IT COLLECTS — S0 of the nervous-system arc (this session) |
| 12770 | &nbsp;&nbsp;&nbsp;&nbsp;THE SENSORIUM GETS A MOTOR CORTEX — S1–S5 of the nervous-system arc (this session) |
| 12897 | &nbsp;&nbsp;&nbsp;&nbsp;THE ACTING LAYER — S1–S8, and the Sensorium gets a motor cortex (this session cont.) |
| 12920 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ The six safety rules, and where each one lives |
| 12944 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ Five actions were DELETED rather than implemented, on measurement |
| 12963 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ Safety rule 5 is arithmetic, in a module with no Android in it |
| 12974 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ Survive death is the single most dangerous failure in the design |
| 12988 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ Two rules were split into the core purely so CI could hold them |
| 13008 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ Safety is exempt from the settle gate, and the torch is gated on darkness |
| 13019 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ The capability filter takes a vararg, and that is not generality for its own sake |
| 13036 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The scanner, deliberately before the invasive tiers |
| 13044 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ What is asserted and read by nothing, said plainly |
| 13053 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The ledger, and where the line is |
| 13064 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;S8 — the announcement, and D5 finally closes |
| 13071 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Verification, and an eighth way a green test proves nothing |
| 13098 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ Owner-verify on the Pixel — CI compiles this and cannot sense anything |
| 13113 | &nbsp;&nbsp;&nbsp;&nbsp;PR #464 MERGED TO MAIN — and a CI cache trap that costs 100 minutes (this session) |
| 13128 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ A GITHUB ACTIONS CACHE MADE ON A FEATURE BRANCH IS INVISIBLE TO MAIN |
| 13152 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Two judgement calls, stated rather than buried |
| 13176 | &nbsp;&nbsp;&nbsp;&nbsp;TROVE — the movie-hacker "just knows everything" screen (this session, PR #465, S1–S7) |
| 13205 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ THE LOAD-BEARING BUG: a Long's inverse overflows, and the sweep never ran |
| 13216 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ MY OWN TEST EXPECTATION WAS WRONG WHERE THE CODE WAS RIGHT — again |
| 13223 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The honesty invariants — this app's signature, baked into the core rather than the UI |
| 13244 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The OUI vendor table — the "we resolved it" payoff |
| 13259 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The scanners, and one deviation from the plan |
| 13282 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Small fixes found by reading, not by CI |
| 13291 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Verification |
| 13320 | &nbsp;&nbsp;&nbsp;&nbsp;THE THROTTLES THAT WERE WRITTEN AND READ BY NOTHING (this session, `0cabc489`) |
| 13439 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The same arc, continued: a fourth pass, and a gate so it cannot recur (`9c83cb3c`, `cb10f0a1`) |
| 13504 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;A third direction, swept and CLEAN — and a harness that produced false alarms (same session) |
| 13537 | &nbsp;&nbsp;&nbsp;&nbsp;"SPONSORBLOCK" FINDS THE SETTING — the findability gap, closed (this session) |
| 13554 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ THE MEASUREMENT THAT RESHAPED THE DESIGN, and the naive version is a REGRESSION |
| 13585 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ A KIND'S LABEL IS SCORED — worth knowing before naming one |
| 13593 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The rest of the design, briefly |
| 13607 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ FOUR HARNESSES WERE WRONG BEFORE ONE WAS RIGHT, and the pattern is always the same |
| 13625 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ TWO OF THE NEW GATE'S OWN RULES WERE ASLEEP, and one was this arc's defect one level up |
| 13635 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;`tools/kotlin_missing_return.py` — the char-literal blind spot |
| 13662 | &nbsp;&nbsp;&nbsp;&nbsp;#466 MERGED, AND THE DESKTOP'S SEARCH CAN FIND A SCREEN (this session cont.) |
| 13682 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The desktop's search could not find a screen (`701e1c7c`) |
| 13739 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;A desktop-only commit stopped rebuilding the phone app (`5f709313`) |
| 13785 | &nbsp;&nbsp;&nbsp;&nbsp;EVERY SETTINGS ROW CAN BE FOUND BY TYPING ITS OWN NAME (this session, PR #468) |
| 13851 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ TWO CORRECTIONS TO THIS FILE'S OWN OPEN LIST, both measured |
| 13875 | &nbsp;&nbsp;&nbsp;&nbsp;THE DESKTOP'S SETTINGS CAN BE FOUND BY WHAT IT CONTROLS (this session, PR #469) |
| 13908 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ Nothing taken is a word another screen owns, and that discipline is the whole design |
| 13928 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The gate runs the shipped search rather than a copy of its rules |
| 13943 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ Two of the gate's own guards came back asleep, both mechanism #3 |
| 13967 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;A real defect in a local gate, found by it reporting this very test as broken |
| 13980 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Verification |
| 13993 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ A CI-cost assumption of mine that was wrong, checked before acting on it |
| 14008 | &nbsp;&nbsp;&nbsp;&nbsp;EVERY ORACLE RULE CAN FIRE, AND EVERY SIGNAL IT READS IS FILLED IN (this session, PR #470) |
| 14081 | &nbsp;&nbsp;&nbsp;&nbsp;THE SECOND RULE ENGINE GETS THE SAME TWO QUESTIONS (this session cont., PR #470) |
| 14113 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;`SourceGate` — the plumbing behind four gates, extracted with its own test |
| 14131 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ Extracting it immediately found a latent hole in the Oracle gate written an hour earlier |
| 14146 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ TWO SELF-OWNS WORTH NOT REPEATING |
| 14164 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The import gate: the promised comparison, and one word |
| 14175 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Verification |
| 14198 | &nbsp;&nbsp;&nbsp;&nbsp;FOUR THINGS THAT EXISTED AND WERE READ BY NOTHING — the search corpus (this session, PR #470) |
| 14206 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The knowledge base was write-only from the user's side (`5bd3c8eb`) |
| 14236 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;A study card was being reported as a document (`72c886ab`) |
| 14255 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;A saved study deck was invisible to search in a fresh process (`340a262f`) |
| 14276 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Three more on the desktop corpus, one of them live on the PHONE (`ec3dc4a7`) |
| 14306 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Verification |
| 14330 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Decided against, with the reasoning |
| 14348 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The same question asked of every desktop view model (`abe9d206`) |
| 14383 | &nbsp;&nbsp;&nbsp;&nbsp;THE PHONE'S SEARCH STOPS BURYING THE SCREEN YOU ASKED FOR (this session, PR #471) |
| 14407 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Defect 1 — eleven screens are not first for their own full name |
| 14440 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Defect 2 — a screen's synonyms were printed as its description |
| 14461 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ BOTH OF THE HARNESS'S COMPILE CHECKS WERE WRONG BEFORE THEY WERE RIGHT |
| 14505 | &nbsp;&nbsp;&nbsp;&nbsp;A TOOL THAT COULD NEVER RUN, AND A CORPUS THE MODEL WAS NOT TOLD ABOUT (this session, PR #472) |
| 14518 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The find: two registered tools were both called `open` |
| 14539 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;And the search tool named seven kinds while the index emitted ten |
| 14559 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The gate, and the one design decision in it |
| 14571 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Verification |
| 14610 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Two more ways a tool can be dead, gated in the same file (`this commit`) |
| 14678 | &nbsp;&nbsp;&nbsp;&nbsp;EVERY ASSET READER, AGAINST EVERY PACKAGING GATE — the recorded gap, measured and CLEAN |
| 14735 | &nbsp;&nbsp;&nbsp;&nbsp;THE STAR MAP AT STELLARIUM ACCURACY — S1–S4 of six (this session, PR to come on `claude/loving-edison-bd65oa`) |
| 14840 | &nbsp;&nbsp;&nbsp;&nbsp;THE STAR MAP AT STELLARIUM ACCURACY — S5, the atmosphere's other two halves (this session, same branch) |
| 14930 | &nbsp;&nbsp;&nbsp;&nbsp;THE STAR MAP AT STELLARIUM ACCURACY — S6, the things Stellarium shows (this session) |
| 15008 | &nbsp;&nbsp;&nbsp;&nbsp;S7 — THE THREE THE ARC LEFT: comets aberrated, a tap names only what is drawn, the deep sky fades with the stars (this session) |
| 15073 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;S7 follow-up — CI caught a test the local run skipped, and the review caught four more (same PR) |
| 15120 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;S7 merged — PR #475 → `main` as `066eb392` (this session) |
| 15152 | &nbsp;&nbsp;&nbsp;&nbsp;THE WIDGET GETS A REAL CALENDAR, AND EVERY PART OF IT ANSWERS A TAP (this session, PR #476) |
| 15167 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;⚠️ A1 AND A2 WERE LOST ONCE. Nothing verified sits unpushed. |
| 15179 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;What shipped |
| 15194 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;The decisions worth keeping |
| 15264 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;Verification (all local and free, then CI) |
| 15301 | &nbsp;&nbsp;&nbsp;&nbsp;THE SCREENSHOT FIXES — location, the advisory, and four text defects (this session, PR #476) |
| 15381 | &nbsp;&nbsp;&nbsp;&nbsp;THE LOCK-SCREEN BOARD — the widget's board is the first thing seen on wake (this session) |
| 15449 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;"I still have to swipe" — the phone was on #2225; the board was never installed (this session) |
| 15493 | &nbsp;&nbsp;&nbsp;&nbsp;THE LCARS CONSOLE — a full lock screen, a home screen, and one power-up run both ways (this session, PR #477) |
| 15602 | &nbsp;&nbsp;&nbsp;&nbsp;THE CONSOLE IS THE DEFAULT — merged #477, the top bar, Home and lock screen (this session) |
| 15677 | &nbsp;&nbsp;&nbsp;&nbsp;LCARS TAKES OVER THE REST OF THE PHONE — Wave 1: notices, controls, recents (this session) |
| 15746 | &nbsp;&nbsp;&nbsp;&nbsp;LCARS BEHIND ANDROID'S OWN SCREENS — Wave 2: wallpaper, screensaver, assistant (PR #479, merged `01eb349`) |
| 15789 | &nbsp;&nbsp;&nbsp;&nbsp;THE KEYBOARD AND OTHER APPS' WIDGETS — Wave 3 (this session, PR #480) |
| 15877 | &nbsp;&nbsp;&nbsp;&nbsp;THE KEYBOARD AT GBOARD'S SIZE, WORKING THE WAY GBOARD DOES — K1–K5 (this session) |
| 16037 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;K5 — glide typing (this session, PR #481) |
| 16102 | &nbsp;&nbsp;&nbsp;&nbsp;THE PHONE — Wave 4: LCARS becomes the phone app (this session, P1–P5) |
| 16143 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;P1 — the pure cores |
| 16186 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;P2 — the phone screen: keypad, recents, contacts |
| 16260 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;P3 — the call screen, and the call's one notification (Wave 4, P3) |
| 16326 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;P4 — missed calls, posted by LCARS on Android's behalf (Wave 4, P4) |
| 16370 | &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;P5 — the Settings switch, the crash-loop guard, and Settings (Wave 4, P5 — Wave 4 COMPLETE) |
| 16451 | &nbsp;&nbsp;&nbsp;&nbsp;WORLD STATE — Phase 0: plan, decisions, staging (this session, branch `claude/world-state`) |
