#!/usr/bin/env python3
"""Builds the bench of known faults for the judges of a story's lines (DECISIONS DEV-57).

    python3 -I tools/worldstate/build_judge_cases.py <production state.db> <production.json> <out.json>

The state is a copy of production's (release tag world-state-data, worldstate.db.gz, gunzipped). A corrected
story's lines are those its first correction replaced (story_revision); its pages are the ones fetched when it was
written. No article text is read or kept: a case holds the story's own lines and links to its pages.

The tables below are the hand readings, one reader's: which kind each correction of pipeline.story_corrections
is (by its place in that list, so the list and KINDS have to be changed together), what was seen and left in a
story and why, and which stories were read and found sound. The engine's JudgeBenchTest holds the result.
"""
import sqlite3, json, sys
db, prodjson, out = sys.argv[1], sys.argv[2], sys.argv[3]
con = sqlite3.connect(db)
corr = json.load(open(prodjson, encoding='utf-8'))['pipeline']['story_corrections']
FIELDS = ['headline', 'deck', 'cover_line', 'crawl', 'world_line', 'broadcast_script', 'summary']
S, C, U = 'speaker', 'claim', 'unsupported'
KINDS = {0: [S], 1: [S], 2: [S], 3: [U], 4: [U], 5: [U], 6: [U], 7: [U], 8: [S], 9: [U], 10: [S], 11: [S], 12: [U],
         13: [U, C], 14: [U], 15: [U], 16: [C], 17: [C], 18: [C], 19: [C], 20: [U], 21: [U], 22: [U, C], 23: [C],
         24: [S], 25: [S], 26: [S], 27: [S], 28: [U], 29: [U], 30: [U], 31: [U]}
assert len(corr) == 32 == len(KINDS)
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
cols = [r[1] for r in con.execute("PRAGMA table_info(story)")]
def sources(sid, T):
    return con.execute("SELECT a.url, a.outlet_domain, a.tier, f.words FROM source_fetch f JOIN source_article a ON a.id=f.article_id JOIN story_source ss ON ss.source_article_id=f.article_id AND ss.story_id=? WHERE f.fetched_at=? AND f.outcome='TEXT' ORDER BY f.words DESC", (sid, T)).fetchall()
def case(sid, lines, written, prompt, faults, read):
    T = written; src = sources(sid, T)
    c = {'id': sid, 'written': written, 'prompt': prompt, 'read': read,
         'lines': {f: lines.get(f) for f in FIELDS},
         'sources': [{'outlet': o, 'tier': t, 'url': u} for u, o, t, w in src],
         'faults': faults, 'left': [{'field': f, 'text': t, 'why': w} for f, t, w in LEFT.get(sid, [])]}
    for x in c['faults'] + c['left']:
        assert x['text'] in (c['lines'][x['field']] or ''), (sid, x['field'], x['text'][:60])
    return c, [w for u, o, t, w in src]
cases = []; report = []
by = {}
for i, e in enumerate(corr): by.setdefault(e['story'], []).append((i, e))
for sid, es in by.items():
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
    faults = []; missing = []
    for i, e in es:
        if e['from'] in (j.get(e['field']) or ''): faults.append({'field': e['field'], 'text': e['from'], 'kinds': KINDS[i]})
        else: missing.append((i, e['field']))
    read = READ_FAULTY.get(sid, [S, C, U])
    c, words = case(sid, j, T, j.get('prompt'), faults, read)
    cases.append(c); report.append((sid, 'FAULTY', T[:16], j.get('prompt', '')[-3:], len(faults), missing, [(s['outlet']) for s in c['sources']], words, len(revs), j['headline'][:50]))
for sid, read in SOUND:
    r = con.execute("SELECT * FROM story WHERE id=?", (sid,)).fetchone(); j = dict(zip(cols, r))
    revs = con.execute("SELECT version, replaced_at, substr(reason,1,30) FROM story_revision WHERE story_id=?", (sid,)).fetchall()
    rew = [x[1] for x in revs if x[2].startswith('Re-written')]
    T = max(rew) if rew else j['published_at']
    c, words = case(sid, j, T, j['prompt'], [], read)
    cases.append(c); report.append((sid, 'sound', T[:16], j['prompt'][-3:], 0, [], [s['outlet'] for s in c['sources']], words, len(revs), j['headline'][:50]))
note = ("A bench for the judges of a story's lines, not a golden set. Each case is a story of production's as it stood when it was read by hand, with the pages it was written from (links only; no article text is kept). "
        "'faults' are the words that were corrected afterwards, each on the owner's word or under a standing answer of the owner's (pipeline.story_corrections in production.json; DECISIONS DEV-51): "
        "'speaker' is a speaker given what the reports do not have them say (U-47), 'claim' a speaker's claim said as plain fact (U-51), 'unsupported' a line that states as fact what no report says (U-52). "
        "'left' are words that were seen and left as not untrue, and 'read' says which kinds the story was read for. The readings are one reader's, the writer of the judges' prompts, and were on record before those prompts: "
        "a score against this file is a working aid, and nothing is decided by it (DEV-43, DEV-52, DEV-57).")
json.dump({'_note': note, 'cases': cases}, open(out, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
for r in report: print(*r, sep=' | ')
print('cases', len(cases), '| faulty', sum(1 for c in cases if c['faults']), '| faults', sum(len(c['faults']) for c in cases), '| left', sum(len(c['left']) for c in cases), '| with no source', [c['id'] for c in cases if not c['sources']], '| bytes', len(open(out, 'rb').read()))
