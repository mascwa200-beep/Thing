#!/usr/bin/env python3
"""Draws the story test set's cases from a state file (§21.2, TST-02).

    build_story_golden.py <state.db> <seed> <cases.json> <written.json> "<where the state came from>"

A case is one story as it stood in that state: its own headline, deck and summary, the headlines and links of up
to eight of its sources, the gate's kind, and the earlier stories it could have followed from. The set also holds
every storyline's title and definition with the time it was opened, so that each case can be read beside the
storylines that existed when it was written: §10.1 tells an inciting incident from an escalation by whether a
storyline already captures the event. All of it is the engine's own text, headlines and links, and never an
article's text (F-02).

What the writer classed the story as goes to a second file, which is kept away from whoever labels the cases
until the labels are fixed: a label is made without sight of the answer it will score.
"""
import json, random, sqlite3, sys

FRAME_PROMPTS = ('prompt.story.v2', 'prompt.story.v3')   # written under the owner's gate (U-10, U-11)
SIZE, SOURCES, EARLIER = 100, 8, 12
TIERS = ['PRIMARY', 'TIER_1', 'TIER_2', 'TIER_3']


def main():
    state, seed, cases_path, written_path, origin = sys.argv[1], int(sys.argv[2]), sys.argv[3], sys.argv[4], sys.argv[5]
    db = sqlite3.connect('file:' + state + '?mode=ro', uri=True)
    db.row_factory = sqlite3.Row
    marks = ','.join('?' * len(FRAME_PROMPTS))
    frame = [r['id'] for r in db.execute(
        f"SELECT id FROM story WHERE prompt IN ({marks}) AND id NOT IN (SELECT folded_id FROM story_fold) ORDER BY id", FRAME_PROMPTS)]
    if len(frame) < SIZE:
        sys.exit(f'only {len(frame)} stories stand under {FRAME_PROMPTS}; {SIZE} are needed')
    chosen = sorted(random.Random(seed).sample(frame, SIZE))
    cases, written = [], []
    for n, sid in enumerate(chosen, 1):
        s = db.execute('SELECT * FROM story WHERE id = ?', (sid,)).fetchone()
        rows = db.execute(
            """SELECT a.outlet_domain, a.tier, COALESCE(a.published_at, a.fetched_at) AS at, a.title, a.url, a.is_opinion,
                      EXISTS (SELECT 1 FROM article_translation t WHERE t.source_article_id = a.id) AS translated
               FROM story_source ss JOIN source_article a ON a.id = ss.source_article_id WHERE ss.story_id = ?""", (sid,)).fetchall()
        # The best tier first, then the newest, one report an outlet: as the writer's own choice goes (Fetcher.ranked).
        ranked, seen = [], set()
        for r in sorted((r for r in rows if not r['is_opinion'] and not r['translated']),
                        key=lambda r: (TIERS.index(r['tier']) if r['tier'] in TIERS else len(TIERS), [-ord(c) for c in r['at']], r['url'])):
            if r['outlet_domain'] in seen:
                continue
            seen.add(r['outlet_domain'])
            ranked.append({'outlet': r['outlet_domain'], 'tier': r['tier'], 'published_at': r['at'], 'title': r['title'], 'url': r['url']})
        kind = db.execute(
            """SELECT k.kind FROM gate_verdict g LEFT JOIN gate_kind k ON k.verdict_id = g.id
               WHERE g.cluster_id = ? AND g.passed = 1 ORDER BY g.at DESC, g.id DESC LIMIT 1""", (s['cluster_id'],)).fetchone()
        earlier = [{'id': e['id'], 'date': (e['published_at'] or '')[:10], 'headline': e['headline']} for e in db.execute(
            """SELECT id, published_at, headline FROM story WHERE published_at < ? AND id <> ?
               AND id NOT IN (SELECT folded_id FROM story_fold) ORDER BY published_at DESC, id LIMIT ?""",
            (s['published_at'], sid, EARLIER))]
        # When the text that stands was written: at the story's last re-write, or else when it was published.
        rewritten = db.execute('SELECT MAX(replaced_at) FROM story_revision WHERE story_id = ?', (sid,)).fetchone()[0]
        case_id = f's{n:03d}'
        cases.append({
            'id': case_id, 'story_id': sid, 'published_at': s['published_at'], 'written_at': rewritten or s['published_at'],
            'story': {'headline': s['headline'], 'deck': s['deck'], 'summary': s['summary']},
            'gate_kind': kind['kind'] if kind else None,
            'sources': ranked[:SOURCES], 'sources_in_all': len(rows),
            'earlier_stories': earlier,
        })
        written.append({
            'id': case_id, 'story_id': sid, 'prompt': s['prompt'], 'model': s['model'], 'version': s['version'],
            'role': s['primary_role'], 'system': s['primary_system'], 'breadth': s['breadth'], 'depth': s['depth'],
            'durability': s['durability'], 'magnitude': s['magnitude'], 'follows_from_id': s['follows_from_id'],
            'unconfirmed': bool(s['unconfirmed']), 'storyline_id': s['storyline_id'],
        })
    storylines = [{'id': r['id'], 'title': r['title'], 'definition': r['definition'], 'created_at': r['created_at']}
                  for r in db.execute('SELECT id, title, definition, created_at FROM storyline ORDER BY created_at, id')]
    about = (
        "The story test set's cases (§21.2, TST-02): 100 stories, for the plot role, world system and magnitude sets. "
        f"Drawn from {origin}: a seeded random sample (seed {seed}) of the {len(frame)} stories that stood there and were written under the owner's gate "
        f"({' and '.join(FRAME_PROMPTS)}). Each case is the story as it stood: its own headline, deck and summary, up to {SOURCES} of its sources "
        "(the best tier first, one report an outlet; headline and link only, F-02), the gate's kind, and the earlier stories it could have followed from. "
        f"'storylines' holds the title and definition of each of the {len(storylines)} storylines of that state with the time it was opened: a case is read beside those "
        "opened before its 'written_at', the newest forty, which is what the writer was given. "
        "No article's text is here, and neither is what the writer classed the story as: that is kept apart until the labels are fixed. "
        "The cases carry no labels yet: two blind labelers draft them from the owner's words, and the owner corrects them."
    )
    json.dump({'_about': about, 'set': 'story-v1', 'reviewed': False, 'labelled': False, 'storylines': storylines, 'cases': cases},
              open(cases_path, 'w'), indent=1, ensure_ascii=False)
    open(cases_path, 'a').write('\n')
    json.dump({'set': 'story-v1', 'origin': origin, 'written': written}, open(written_path, 'w'), indent=1, ensure_ascii=False)
    print(f'{len(frame)} stories stand under the owner\'s gate; {len(cases)} drawn by seed {seed}')


if __name__ == '__main__':
    main()
