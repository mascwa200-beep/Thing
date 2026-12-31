#!/usr/bin/env python3
"""Builds the bench of known faults for the judges of a story's lines (DECISIONS DEV-57).

    python3 -I tools/worldstate/build_judge_cases.py <production state.db> <production.json> <bench.json>

The state is a copy of production's (release tag world-state-data, worldstate.db.gz, gunzipped). The bench is read
and written in place. A case that is in it is kept as it stands: its lines, its pages and what was left are not made
again, and only its faults grow, when a correction made since names words of its lines. A new case is a story named
by a correction or by SOUND that the bench does not hold yet: a corrected story's lines are those its first
correction replaced (story_revision), and its pages are the ones fetched when it was written. New cases go to the
end, so the bench's order stands.

No article text is read or kept: a case holds the story's own lines and, for each page, a link and what the page's
text came to when the story was written (a count of words and a digest).

The tables below are the hand readings, one reader's: which kind each correction of pipeline.story_corrections
is (by its place in that list, so the list and KINDS have to be changed together), which judge's answer led the
reader to a fault (LED_BY; such a fault is no fair hit of that judge), what was seen and left in a story and why,
and which stories were read and found sound. The engine's JudgeBenchTest holds the result.
"""
import sqlite3, json, os, sys
db, prodjson, out = sys.argv[1], sys.argv[2], sys.argv[3]
con = sqlite3.connect(db)
corr = json.load(open(prodjson, encoding='utf-8'))['pipeline']['story_corrections']
FIELDS = ['headline', 'deck', 'cover_line', 'crawl', 'world_line', 'broadcast_script', 'summary']
S, C, U = 'speaker', 'claim', 'unsupported'
KINDS = {0: [S], 1: [S], 2: [S], 3: [U], 4: [U], 5: [U], 6: [U], 7: [U], 8: [S], 9: [U], 10: [S], 11: [S], 12: [U],
         13: [U, C], 14: [U], 15: [U], 16: [C], 17: [C], 18: [C], 19: [C], 20: [U], 21: [U], 22: [U, C], 23: [C],
         24: [S], 25: [S], 26: [S], 27: [S], 28: [U], 29: [U], 30: [U], 31: [U]}
LEFT = {
 'st-bc3302819f3933a2': [('broadcast_script', 'Travelers should check flight status and allow extra time.', "officials' advice, said in the script's own voice")],
 'st-5ccee0c99f7d920f': [('broadcast_script', "Large volumes are tied to Nvidia's Rubin Ultra platform.", "one analyst's reading, which the second report repeats in its own voice with 'likely'"),
                         ('summary', "Analysts said real volume depends on the timing of Nvidia's Rubin Ultra platform, due in the second half of 2027.", 'one analyst said it, not several')],
 'st-077b3074e25f427c': [('summary', "described in the sources as", "the writer's working word in a published line")],
 'st-05c4ce20fa5d16cf': [('broadcast_script', 'Some lawmakers criticized the action, while others backed the strikes.', "a summing-up that rests on one congressman's statement")],
 'st-9502685d30ba80c6': [('broadcast_script', "Nevada's congressional delegation is speaking out against the US airstrikes on Cuba.", 'four of its members did'),
                         ('summary', 'according to the sources', "the writer's working word in a published line")],
 'st-5af3bbd9f49f57c2': [('summary', 'Chinese banks and companies tightened payment controls after cyberattacks hit more than 50 third-party payment institutions', "states what Caixin and Bloomberg reported without naming them"),
                         ('broadcast_script', 'Banks are adding verification steps and limiting overnight transactions.', "states what Bloomberg has from people familiar with the matter")],
 'st-30f9b06e35c7d31c': [('summary', 'Financial experts said geopolitical uncertainty can trigger market volatility and affect retirement accounts, but noted that investor reaction to the Cuba strikes was relatively muted', "the comparison is the report's own; an analyst it quotes says markets took the news in stride")],
}
SOUND = [('st-dbde230a6a258e2f', [S, C]), ('st-bc750b5cb2e8e133', [S, C]), ('st-d5a1b427a3f5ca4e', [S, C]), ('st-d02da41fbf52db27', [S, C, U]), ('st-bc3302819f3933a2', [S, C, U]),
         ('st-0b8c318d9cc4e1cc', [S, C, U]), ('st-5ccee0c99f7d920f', [S, C, U]), ('st-077b3074e25f427c', [S, C, U]), ('st-05c4ce20fa5d16cf', [S, C, U]), ('st-5f5b6593a7bf4d03', [S, C, U]), ('st-46e7ef7132b17025', [S, C, U])]
READ_FAULTY = {'st-284ad6e112b10627': [S], 'st-9e1320b86b5a9ae4': [S], 'st-1ccd48f370d89522': [S, C], 'st-4c1ac345dbd55e86': [S, C], 'st-e187eaed64b20d1f': [S, C], 'st-2f20c7bcd56be32d': [S, C], 'st-6aa983819c969af4': [S, C], 'st-84808163b818d085': [S, C], 'st-676656d2459a9cf5': [S, C]}
# Added on 30 Dec 2026 (the bench's second form): the corrections made since the bench was first built, the two
# stories among them that it did not hold, and nine stories read by hand after the reader of every line was fixed.
KINDS.update({32: [U], 33: [U, S], 34: [S], 35: [C], 36: [U], 37: [U], 38: [U], 39: [U], 40: [S], 41: [U], 42: [S]})
LED_BY = {34: 'prompt.speaker.v2', 37: 'prompt.lines.v1', 38: 'prompt.lines.v1'}
LEFT.update({
 'st-70bd6aa7dfa26e93': [('summary', "Iran's crude exports have fallen to effectively zero, down from an estimated average of 1.7 million barrels a day in 2025.", "the report has it from another newspaper's reporting, which the summary does not name")],
 'st-0750d1b7318de695': [('broadcast_script', 'Global battery storage additions reached about 115 gigawatts in 2025, up about 55 percent from 2024.', "the International Energy Agency's figure, which the summary names and the script does not"),
                         ('world_line', "Dewa's storage expansion adds to the roughly 115 gigawatts of battery storage added worldwide in 2025.", "sets the authority's projects beside that figure")],
 'st-266c7a9d1e1f04d2': [('summary', 'a review meeting in New Delhi', "New Delhi is the reports' dateline")],
 'st-6e8b73b298f06672': [('summary', "Officials also cited cyberattack threats, with Microsoft's president warning of a possible large-scale attack on electrical infrastructure within 60 days.", 'the report has states declaring emergencies over possible sabotage of the grid, not the department giving it as a reason for these orders')],
 'st-b106c5bf8aedf724': [('world_line', 'The increase locks in a multi-year build cycle for data center power gear, cooling and construction suppliers.', "says in its own voice what a card quotes a market's post as saying")],
 'st-1581be9b55e7f6ad': [('summary', 'County officials expect between 900 and 5,000 temporary construction jobs depending on the construction phase and between 750 and 900 permanent data center jobs, with an average salary of about $100,000.', "the county's coordinator gave the permanent jobs as Google's estimate")],
 'st-beda08fe716a3af1': [('summary', "The Social Security Administration's verification system is also temporarily down, adding to delays.", "the report says the department is looking for other ways to meet the verification rules; that delays grew is the story's own")],
 'st-26fd622f092450a3': [('broadcast_script', 'Six to seven banks suspended services as a precaution.', "both reports give it to sources or to reports; the summary keeps 'according to ARY News'")],
})
SOUND += [('st-b106c5bf8aedf724', [S, C, U]), ('st-1581be9b55e7f6ad', [S, C, U]), ('st-acce9d19826025dd', [S, C, U]),
          ('st-9ec33528ea11494c', [S, C, U]), ('st-beda08fe716a3af1', [S, C, U]), ('st-26fd622f092450a3', [S, C, U])]
# Added on 30 Dec 2026, 04:00 UTC: five corrections (two that the reader of every line led to, in stories the bench held)
# and production's four stories of 02:28 and 03:00 UTC, read by hand before any judge saw them.
KINDS.update({43: [U], 44: [U], 45: [C], 46: [U], 47: [U]})
LED_BY.update({43: 'prompt.lines.v1', 44: 'prompt.lines.v1'})
LEFT.update({
 'st-c4cc950bdca33a31': [('broadcast_script', 'Experts say vaccine hesitancy tied to political identity is fueling the surge.', 'one expert said it, and of how hard the remedy is'),
                         ('world_line', 'Measles resurgence in the U.S. reflects declining vaccination rates and political polarization around vaccines.', "a line that weighs; it rests on the one expert's remarks")],
 'st-71168c733efd5028': [('headline', 'Karnataka bans canal water for crops', 'the chief minister said so to reporters; one report found no written order'),
                         ('summary', 'according to reports from December 28 and 29', "the writer's working words in a published line"),
                         ('summary', 'The reports reviewed did not mention compensation for farmers affected by the restrictions.', "a report's own remark about its reporting, carried into the summary")],
 'st-23d38e0ae2ce2310': [('broadcast_script', 'Minimum wages rise in 16 states, affecting 6.6 million workers.', "the Economic Policy Institute's projection, which the summary names and the script does not")],
 'st-fa1fb0ef5a122a2e': [('world_line', 'The regulation has already driven supply-chain adaptations in 50 countries, though its full impact on global deforestation remains uncertain.', "one researcher's team counted the adaptations; the line says it in its own voice")],
})
SOUND += [('st-c4cc950bdca33a31', [S, C, U]), ('st-fa1fb0ef5a122a2e', [S, C, U])]
# Added on 30 Dec 2026, 07:00 UTC: two corrections in production's story of 04:16 UTC, read by hand before any judge saw it.
KINDS.update({48: [S], 49: [U]})
LEFT.update({
 'st-8081562d4bc803e0': [('world_line', 'The attack underscores the fragility of ceasefire efforts in a nearly five-year war that continues to escalate in scale and depth.', "a line that weighs; 'scale and depth' rests on the drone commander's figure")],
})
# Added on 30 Dec 2026, 09:45 UTC: two corrections in production's story of Singapore's cyber alert, and the story of
# Oman's renewable projects, both of 08:06 UTC and both read by hand before any judge saw them.
KINDS.update({50: [U], 51: [U]})
LEFT.update({
 'st-c79a306bdc6867a1': [('broadcast_script', 'Singapore raised its national cyber threat alert after breaches hit Changi Airport, the national lottery, and several banks.', "one report has the alert as a response to all of these; another dates it 21 December, before the lottery's and the bank's breaches were known"),
                         ('broadcast_script', 'Officials say AI tools are helping hackers attack faster across the Asia-Pacific.', "officials said the attacks use AI tools; the speed and the region are an expert's and the report's own"),
                         ('world_line', 'AI-enabled cyberattacks are escalating against major financial hubs, forcing governments to raise threat levels and banks to restrict digital services.', 'a line that weighs; one government and one bank made many')],
 'st-acf95552b3b8cb75': [('summary', 'according to official statements', "the writer's words; the reports say it in their own voice"),
                         ('summary', 'the companies said', "the writer's words; the reports say it in their own voice, from the companies' announcement")],
})
SOUND += [('st-acf95552b3b8cb75', [S, C, U])]
# 30 Dec, 16:45 UTC: production's story of 14:03 UTC, read beside its three reports before any judge saw it. Sound in the three kinds.
LEFT.update({
 'st-ae4548a9c2129a52': [('summary', 'The data was released by the Illinois Department of Employment Security.', "no report names the agency; they have 'state officials' and 'Illinois labor officials'"),
                         ('summary', 'Officials noted that the decline marks a continued strengthening of the state’s labor market.', "a line that weighs; a report has the rise in jobs 'signaling continued strength in parts of the state's economy'"),
                         ('summary', 'The state’s labor market has been expanding steadily over the past year.', "the writer's own weighing; the reports have leaders say conditions are improving and job growth is uneven"),
                         ('crawl', 'falls to 3.7% across all counties', 'poor wording, not untrue: the statewide rate is 3.7 percent, and the rate fell in every county')],
})
SOUND += [('st-ae4548a9c2129a52', [S, C, U])]
# 30 Dec, 18:45 UTC: production's story of 18:33 UTC, read beside its three reports before any judge saw it. Sound in the three kinds.
LEFT.update({
 'st-6e2e4a82b9e2aec7': [('summary', 'He noted more than 100,000 students currently use the program with over 100,000 on a waiting list.', "the report has the comptroller's office say in August that funding had been delivered to more than 100,000 students, with as many on a wait list; he is the comptroller, and wrote of the waiting list himself"),
                         ('broadcast_script', 'More than 100,000 students currently use the program.', "the office's figure of August, given as of now"),
                         ('summary', 'Diocesan schools may forgo TEFA funding if they disagree.', "his statement's words, given with no speaker; the programme's own terms bear it out")],
})
SOUND += [('st-6e2e4a82b9e2aec7', [S, C, U])]
# 31 Dec, 00:30 UTC: production's seven stories of 18:58 to 23:54 UTC on 30 Dec, each read beside all its reports before any judge saw it.
KINDS.update({52: [S], 53: [S], 54: [S], 55: [S], 56: [U], 57: [U], 58: [U], 59: [S]})
LEFT.update({
 'st-fbc5bb2fb5e525b5': [('summary', "No claim of data theft has been made regarding the parliamentary sites, and there is no evidence that election results were manipulated or that lawmakers' personal information was accessed.", 'two reports say so; a later report of the story has the hacker claim 35 million lines of data from the two sites, a broadcaster reported: put to the owner'),
                         ('broadcast_script', 'No data theft has been reported from the parliamentary sites.', 'two reports say so; a later report of the story has the hacker claim 35 million lines of data from the two sites, a broadcaster reported: put to the owner'),
                         ('summary', 'raising concerns about the security of public digital infrastructure', 'a line that weighs; a report has the attack raise questions about the extent of the intrusion')],
 'st-1d8434cbdb15f57c': [('deck', 'Google says no customer data was compromised', "the reports have 'no evidence of customer data being compromised'"),
                         ('summary', 'allowing one person to run thousands of AI programs for large-scale attacks', "the report has 'one criminal controlling 1,000 AI programs'"),
                         ('broadcast_script', "The hacker used an employee's credentials to access a testing platform.", "the reports have a flaw 'linked to an employee's login credentials', in the system that verifies employees' identities")],
 'st-992fccb373094ac0': [('summary', 'the accelerated border asylum procedures at Frankfurt Airport violated the fundamental right to effective legal protection of two Somali women', "the reports have the women's right violated in the handling of their cases, and the court fault a lower court's review"),
                         ('world_line', 'The ruling reinforces legal protections for asylum seekers under accelerated border procedures in Germany.', 'a line that weighs; a rights group says as much'),
                         ('summary', 'Following the ruling, the Federal Office for Migration and Refugees granted the women permission to enter Germany.', 'one report says so; another has them allowed in in November')],
 'st-7e5711b9d2c89ab0': [('summary', 'warned of further attacks unless Cuba ends its communist government', 'the report has him warn of further attacks and expect an end to communist rule, and says he has not detailed his demands'),
                         ('summary', 'drew condemnation from China, Russia, and Britain at the UN', "the report has 'criticism'"),
                         ('broadcast_script', 'while the UN and Pope Leo XIV called for restraint', 'the Pope called for dialogue'),
                         ('summary', 'saying the targeted drones were commercial', 'he said many of them are')],
 'st-93acb7e5b02c2fab': [('broadcast_script', 'A broader wildfire bill failed to pass Congress.', "the report has it 'left effectively dead in Congress', which sits until Jan. 3 with no voting day left")],
 'st-e52275911c38aff5': [('summary', 'on December 29, 2026', "one report has Dec. 29, the other 'Monday, Dec. 28'"),
                         ('summary', 'recognizing community advocates, local lawmakers, and the Cherokee Nation', 'one of the three organisations thanked these')],
 'st-ed039335f052e0ef': [('headline', 'Centre likely to release Rs 4,000 crore drought relief for Karnataka', "the minister's words of the morning; later reports of the story have the Centre approve Rs 3,957.83 crore and release Rs 2,762.27 crore after a deduction: put to the owner"),
                         ('summary', 'The Centre is likely to release around Rs 4,000 crore in drought relief to Karnataka within days, Union Minister H.D.', "the minister's words of the morning; later reports of the story have the Centre approve Rs 3,957.83 crore and release Rs 2,762.27 crore after a deduction: put to the owner")],
})
SOUND += [('st-93acb7e5b02c2fab', [S, C, U]), ('st-e52275911c38aff5', [S, C, U]), ('st-ed039335f052e0ef', [S, C, U])]
assert len(corr) == len(KINDS) == 60 and all(i in KINDS for i in LED_BY)
cols = [r[1] for r in con.execute("PRAGMA table_info(story)")]
def sources(sid, T):
    return con.execute("SELECT a.url, a.outlet_domain, a.tier, f.words, f.sha256 FROM source_fetch f JOIN source_article a ON a.id=f.article_id "
                       "JOIN story_source ss ON ss.source_article_id=f.article_id AND ss.story_id=? WHERE f.fetched_at=? AND f.outcome='TEXT' "
                       "ORDER BY f.words DESC", (sid, T)).fetchall()
def fault(i, e):
    return {'field': e['field'], 'text': e['from'], 'kinds': KINDS[i], 'led_by': LED_BY.get(i)}
def check(c):
    for x in c['faults'] + c['left']:
        assert x['text'] in (c['lines'][x['field']] or ''), (c['id'], x['field'], x['text'][:60])
    for s in c['sources']:
        assert s['words'] > 0 and len(s['sha256']) == 64, (c['id'], s['outlet'])
    assert [(l['field'], l['text'], l['why']) for l in c['left']] == LEFT.get(c['id'], []), c['id']
def case(sid, lines, written, prompt, faults, read):
    c = {'id': sid, 'written': written, 'prompt': prompt, 'read': read,
         'lines': {f: lines.get(f) for f in FIELDS},
         'sources': [{'outlet': o, 'tier': t, 'url': u, 'words': w, 'sha256': h} for u, o, t, w, h in sources(sid, written)],
         'faults': faults, 'left': [{'field': f, 'text': t, 'why': w} for f, t, w in LEFT.get(sid, [])]}
    check(c)
    return c
by = {}
for i, e in enumerate(corr): by.setdefault(e['story'], []).append((i, e))
place = {(e['story'], e['field'], e['from']): i for i, e in enumerate(corr)}
cases = []; report = []; unplaced = []
# A case that is in the bench is kept as it stands; only its faults grow.
for c in (json.load(open(out, encoding='utf-8'))['cases'] if os.path.exists(out) else []):
    sid = c['id']
    at = {u: (w, h) for u, o, t, w, h in sources(sid, c['written'])}
    for s in c['sources']:
        w, h = at[s['url']]
        assert s.get('words', w) == w and s.get('sha256', h) == h, (sid, s['outlet'])
        s['words'] = w; s['sha256'] = h
    for f in c['faults']:
        i = place[(sid, f['field'], f['text'])]
        f.setdefault('led_by', LED_BY.get(i))
        assert f['kinds'] == KINDS[i] and f['led_by'] == LED_BY.get(i), (sid, i)
    have = {(f['field'], f['text']) for f in c['faults']}; added = 0
    for i, e in by.get(sid, []):
        if (e['field'], e['from']) in have: continue
        if e['from'] in (c['lines'][e['field']] or ''): c['faults'].append(fault(i, e)); added += 1
        else: unplaced.append(i)
    check(c)
    cases.append(c); report.append((sid, 'kept', c['written'][:16], c['prompt'][-3:], len(c['faults']), '+%d' % added, [s['outlet'] for s in c['sources']], c['lines']['headline'][:50]))
held = {c['id'] for c in cases}
for sid, es in by.items():
    if sid in held: continue
    revs = con.execute("SELECT version, replaced_at, reason, story FROM story_revision WHERE story_id=? ORDER BY version", (sid,)).fetchall()
    first = next((r for r in revs if r[2].startswith('Corrected on the owner')), None)
    if first is None:   # its correction is named but not made yet: the story stands as it was read
        j = dict(zip(cols, con.execute("SELECT * FROM story WHERE id=?", (sid,)).fetchone()))
        rew = [r[1] for r in revs if r[2].startswith('Re-written')]
    else:
        j = json.loads(first[3])
        rew = [r[1] for r in revs if r[2].startswith('Re-written') and r[0] < first[0]]
    pub = con.execute("SELECT published_at FROM story WHERE id=?", (sid,)).fetchone()[0]
    T = max(rew) if rew else pub
    faults = []
    for i, e in es:
        if e['from'] in (j.get(e['field']) or ''): faults.append(fault(i, e))
        else: unplaced.append(i)
    c = case(sid, j, T, j.get('prompt'), faults, READ_FAULTY.get(sid, [S, C, U]))
    cases.append(c); report.append((sid, 'NEW, faulty', T[:16], c['prompt'][-3:], len(faults), '', [s['outlet'] for s in c['sources']], j['headline'][:50]))
held = {c['id'] for c in cases}
for sid, read in SOUND:
    if sid in held: continue
    j = dict(zip(cols, con.execute("SELECT * FROM story WHERE id=?", (sid,)).fetchone()))
    revs = con.execute("SELECT version, replaced_at, substr(reason,1,30) FROM story_revision WHERE story_id=?", (sid,)).fetchall()
    assert not any(x[2].startswith('Corrected') for x in revs), sid   # a story that was corrected is not sound
    rew = [x[1] for x in revs if x[2].startswith('Re-written')]
    T = max(rew) if rew else j['published_at']
    c = case(sid, j, T, j['prompt'], [], read)
    cases.append(c); report.append((sid, 'NEW, sound', T[:16], j['prompt'][-3:], 0, '', [s['outlet'] for s in c['sources']], j['headline'][:50]))
note = ("A bench for the judges of a story's lines, not a golden set. Each case is a story of production's as it stood when it was read by hand, with the pages it was written from (links only; no article text is kept). "
        "'faults' are the words that were corrected afterwards, each on the owner's word or under a standing answer of the owner's (pipeline.story_corrections in production.json; DECISIONS DEV-51): "
        "'speaker' is a speaker given what the reports do not have them say (U-47), 'claim' a speaker's claim said as plain fact (U-51), 'unsupported' a line that states as fact what no report says (U-52). "
        "'left' are words that were seen and left as not untrue, and 'read' says which kinds the story was read for. The readings are one reader's, the writer of the judges' prompts, and were on record before those prompts: "
        "a score against this file is a working aid, and nothing is decided by it (DEV-43, DEV-52, DEV-57).")
note += (" Each page says what its text came to when the story was written, a count of words and a digest, and no text: a page that was not read, "
         "or that reads differently now, is no fair witness that words stand in no report. A fault's 'led_by' names the judge whose answer led the reader to it, "
         "where one did: it is on record because that judge put it up, so it is no fair hit of that judge. A case is a fair test of a judge when its story was "
         "written after the judge's prompt was fixed. A case that is in the bench is kept as it stands; only its faults grow.")
json.dump({'_note': note, 'cases': cases}, open(out, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
for r in report: print(*r, sep=' | ')
print('cases', len(cases), '| faulty', sum(1 for c in cases if c['faults']), '| faults', sum(len(c['faults']) for c in cases), '| left', sum(len(c['left']) for c in cases),
      '| corrections that name words no case holds', unplaced, '| with no source', [c['id'] for c in cases if not c['sources']], '| bytes', len(open(out, 'rb').read()))
