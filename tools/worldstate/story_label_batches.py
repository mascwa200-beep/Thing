#!/usr/bin/env python3
"""What the two blind labelers of the story test set are given (§21.2, TST-02, DEV-39): batches of 25 cases.

    story_label_batches.py <golden/story-v1.json> <directory for the batches> [<file of case ids>]

With a file of case ids (s001 …, separated by spaces or lines) only those cases are batched, in the set's order
and in batches of near-equal size: what a labeler is given who reads some of the stories again.

A batch holds each story's own text, its sources' headlines, the earlier stories it could follow from and the
storylines that existed when it was written. It holds no story id, no link, no gate kind and nothing the writer
answered: a label is made without sight of an answer it will score. The brief the labelers work from is
docs/world-state/drafts/story-labelers-brief.md, which carries the owner's words only.
"""
import json, sys
src, outdir = sys.argv[1], sys.argv[2]
only = set(open(sys.argv[3]).read().split()) if len(sys.argv) > 3 else None
d = json.load(open(src))
lines = sorted(d['storylines'], key=lambda l: (l['created_at'], l['id']))
number = {l['id']: i + 1 for i, l in enumerate(lines)}
cases = []
keymap = {}
for c in d['cases']:
    existing = [l for l in lines if l['created_at'] < c['written_at']]
    window = existing[-40:]                      # the newest forty, as the writer was given
    earlier = [{'id': f'e{i + 1}', 'date': e['date'], 'headline': e['headline']} for i, e in enumerate(c['earlier_stories'])]
    keymap[c['id']] = {f'e{i + 1}': e['id'] for i, e in enumerate(c['earlier_stories'])}
    cases.append({
        'id': c['id'], 'written': c['written_at'][:10],
        'headline': c['story']['headline'], 'deck': c['story']['deck'], 'summary': c['story']['summary'],
        'sources': [{'outlet': s['outlet'], 'tier': s['tier'], 'date': s['published_at'][:10], 'headline': s['title']} for s in c['sources']],
        'sources_in_all': c['sources_in_all'],
        'earlier_stories': earlier,
        'storylines_that_existed': [number[l['id']] for l in window],
    })
if only is not None:
    unknown = only - {c['id'] for c in cases}
    if unknown:
        sys.exit(f'not cases of the set: {sorted(unknown)[:8]}')
    cases = [c for c in cases if c['id'] in only]
size = 25
if only is not None:
    size = -(-len(cases) // -(-len(cases) // 25))      # as many batches as 25 a batch needs, of near-equal size
for b in range(0, len(cases), size):
    part = cases[b:b + size]
    used = sorted({n for c in part for n in c['storylines_that_existed']})
    json.dump({
        'batch': b // size + 1,
        'storylines': [{'number': n, 'title': lines[n - 1]['title'], 'definition': lines[n - 1]['definition']} for n in used],
        'cases': part,
    }, open(f'{outdir}/batch-{b // size + 1}.json', 'w'), indent=1, ensure_ascii=False)
if only is None:
    json.dump(keymap, open(f'{outdir}/../earlier-keys.json', 'w'), indent=1)
import os
print('batches:', [(f, os.path.getsize(f'{outdir}/{f}')) for f in sorted(os.listdir(outdir)) if f.startswith('batch-')])
blob = ' '.join(open(f'{outdir}/{f}').read() for f in os.listdir(outdir) if f.startswith('batch-'))
for word in ('story_id', 'gate_kind', 'st-', 'primary_role', 'WAVE', 'TECTONIC', 'RIPPLE', 'INCITING', 'ESCALATION', 'WORLD_DETAIL', 'FORESHADOWING', 'TURNING_POINT', 'FALLOUT', 'REVERSAL', 'url', 'http'):
    print(f'   "{word}" occurs', blob.count(word))
