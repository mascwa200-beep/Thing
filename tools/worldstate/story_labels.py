#!/usr/bin/env python3
"""The story test set's labels (§21.2, TST-02, DEV-39): what two blind labelers answered, side by side.

    story_labels.py compare <cases.json> <labels-A.json> <labels-B.json> [<written.json>]
    story_labels.py apply   <cases.json> <labels.json> <out.json> [--reviewed]

`compare` checks that each labeler answered every case once and in the terms of the brief, counts where the two
agree, and lists every case where they split: those are the owner's to settle, since nobody labels a set alone.
With the writer's answers it also lists the cases where both labelers agree with each other and not with the
writer, which are the ones the score turns on.

`apply` writes one label a case into the set and marks it labelled.
"""
import json, sys

ROLES = ['FORESHADOWING', 'INCITING_INCIDENT', 'ESCALATION', 'TURNING_POINT', 'FALLOUT', 'REVERSAL', 'WORLD_DETAIL']
SYSTEMS = ['TECH_AI', 'LABOR_ECONOMY', 'POWER_GOVERNANCE', 'RIGHTS_SOCIETY', 'CLIMATE_ENVIRONMENT', 'HEALTH_BIOLOGY',
           'INFRASTRUCTURE_CITIES', 'INFORMATION_MEDIA', 'CONFLICT_SECURITY', 'SCIENCE_FRONTIERS']
CLASSES = ['RIPPLE', 'WAVE', 'TECTONIC']


def magnitude(b, d, u):
    """§10.3: M = breadth + depth + durability; TECTONIC needs breadth and durability of 2 or more."""
    m = b + d + u
    return 'RIPPLE' if m <= 3 else ('TECTONIC' if m >= 7 and b >= 2 and u >= 2 else 'WAVE')


def load_labels(path, ids):
    rows = json.load(open(path))
    rows = rows['labels'] if isinstance(rows, dict) else rows
    out, faults = {}, []
    for r in rows:
        i = r.get('id')
        if i not in ids: faults.append(f'{i}: not a case of the set'); continue
        if i in out: faults.append(f'{i}: answered twice'); continue
        if r.get('role') not in ROLES: faults.append(f'{i}: role {r.get("role")!r}')
        if r.get('system') not in SYSTEMS: faults.append(f'{i}: system {r.get("system")!r}')
        for k in ('breadth', 'depth', 'durability'):
            if not (isinstance(r.get(k), int) and not isinstance(r.get(k), bool) and 0 <= r[k] <= 3): faults.append(f'{i}: {k} {r.get(k)!r}')
        if r.get('role') in ('FALLOUT', 'REVERSAL') and not r.get('follows'): faults.append(f'{i}: a {r["role"]} names no earlier story')
        out[i] = r
    faults += [f'{i}: not answered' for i in ids if i not in out]
    return out, faults


def cls(r): return magnitude(r['breadth'], r['depth'], r['durability'])


def compare(argv):
    cases = json.load(open(argv[0]))['cases']
    ids = [c['id'] for c in cases]
    head = {c['id']: c['story']['headline'] for c in cases}
    a, fa = load_labels(argv[1], ids)
    b, fb = load_labels(argv[2], ids)
    for name, faults in (('A', fa), ('B', fb)):
        print(f'labeler {name}: {len(faults)} faults' + (': ' + '; '.join(faults[:12]) if faults else ''))
    if fa or fb: sys.exit(1)
    n = len(ids)
    same = {k: sum(1 for i in ids if a[i][k] == b[i][k]) for k in ('role', 'system', 'breadth', 'depth', 'durability')}
    same['class'] = sum(1 for i in ids if cls(a[i]) == cls(b[i]))
    near = sum(1 for i in ids if abs(CLASSES.index(cls(a[i])) - CLASSES.index(cls(b[i]))) <= 1)
    print(f'{n} cases. The two agree on: role {same["role"]}, system {same["system"]}, class of magnitude {same["class"]} (within one class {near}); '
          f'levels: breadth {same["breadth"]}, depth {same["depth"]}, durability {same["durability"]}')
    whole = [i for i in ids if a[i]['role'] == b[i]['role'] and a[i]['system'] == b[i]['system'] and cls(a[i]) == cls(b[i])]
    print(f'agree on all three of role, system and class: {len(whole)} of {n}')
    print('\nSPLITS (the owner settles these)')
    for i in ids:
        parts = []
        if a[i]['role'] != b[i]['role']: parts.append(f'role {a[i]["role"]} / {b[i]["role"]}')
        if a[i]['system'] != b[i]['system']: parts.append(f'system {a[i]["system"]} / {b[i]["system"]}')
        if cls(a[i]) != cls(b[i]):
            parts.append(f'class {cls(a[i])} ({a[i]["breadth"]},{a[i]["depth"]},{a[i]["durability"]}) / {cls(b[i])} ({b[i]["breadth"]},{b[i]["depth"]},{b[i]["durability"]})')
        if parts: print(f'  {i} {head[i][:70]}\n       ' + '; '.join(parts))
    if len(argv) > 3:
        w = {x['id']: x for x in json.load(open(argv[3]))['written']}
        print('\nBOTH LABELERS AGREE, AND THE WRITER ANSWERED OTHERWISE')
        counts = {'role': 0, 'system': 0, 'class': 0}
        for i in ids:
            parts = []
            if a[i]['role'] == b[i]['role'] != w[i]['role']: parts.append(f'role {a[i]["role"]}, writer {w[i]["role"]}'); counts['role'] += 1
            if a[i]['system'] == b[i]['system'] != w[i]['system']: parts.append(f'system {a[i]["system"]}, writer {w[i]["system"]}'); counts['system'] += 1
            if cls(a[i]) == cls(b[i]) != cls(w[i]): parts.append(f'class {cls(a[i])}, writer {cls(w[i])}'); counts['class'] += 1
            if parts: print(f'  {i} {head[i][:70]} [{w[i]["model"].split("/")[-1]}]\n       ' + '; '.join(parts))
        print(f'\nwhere the two agree, the writer differs on: role {counts["role"]}, system {counts["system"]}, class {counts["class"]}')


def apply(argv):
    reviewed = '--reviewed' in argv
    argv = [x for x in argv if x != '--reviewed']
    d = json.load(open(argv[0]))
    ids = [c['id'] for c in d['cases']]
    labels, faults = load_labels(argv[1], ids)
    if faults: sys.exit('faults: ' + '; '.join(faults[:12]))
    for c in d['cases']:
        r = labels[c['id']]
        c['label'] = {k: r[k] for k in ('role', 'system', 'breadth', 'depth', 'durability')}
        if r.get('note'): c['label_note'] = r['note']
    d['labelled'] = True
    d['reviewed'] = reviewed
    json.dump(d, open(argv[2], 'w'), indent=1, ensure_ascii=False)
    open(argv[2], 'a').write('\n')
    print(f'{len(ids)} cases labelled; reviewed: {reviewed}')


if __name__ == '__main__':
    {'compare': compare, 'apply': apply}[sys.argv[1]](sys.argv[2:])
