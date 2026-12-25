#!/usr/bin/env python3
"""The story test set's labels (§21.2, TST-02, DEV-39): what two blind labelers answered, side by side.

    story_labels.py compare <cases.json> <labels-A.json> <labels-B.json> [<written.json>]
    story_labels.py settle  <cases.json> <labels-A.json> <labels-B.json> <labels-C.json> <out-labels.json> <out-table.md> [<labels-D.json>]
    story_labels.py apply   <cases.json> <labels.json> <out.json> [--reviewed] [--owner <answers.json>]

`compare` checks that each labeler answered every case once and in the terms of the brief, counts where the two
agree, and lists every case where they split: those are the owner's to settle, since nobody labels a set alone.
With the writer's answers it also lists the cases where both labelers agree with each other and not with the
writer, which are the ones the score turns on.

`settle` makes one draft label a case from three labelers, as the owner ruled on 25 Dec 2026 (U-33, U-34), and
writes the table the owner checks. A and B read the first brief, whose sentence on storylines the owner overruled;
C read the second, which carries the ruling.
  - The system and the class of magnitude: what two of three say. The levels kept are those of the first labeler,
    in the order A, B, C, whose class is the settled one; only the class is scored.
  - The role: where all three agree, or where A and B split and C agrees with one, that stands. Where A and B
    agree and C does not, C's role stands if A's or B's own note names it (as the close call, or as what the story
    is in substance); otherwise the row is marked for the owner, with C's role shown as the one made under the
    ruling. Three different roles are marked too.
  - A fourth labeler D, who read the second brief too, may have read some of the stories (U-35): those whose role
    rested on C alone. Where D gives C's role, two labelers under the ruling agree and the role stands; where D
    gives another, the row stays marked and shows both.
A marked row is not settled: the table lists it first.

`apply` writes one label a case into the set and marks it labelled. With --owner, the owner's own answers are laid
over the draft first: a file {"note": …, "answers": {"s003": {"role": "INCITING_INCIDENT"}, …}}. What the owner
answers is the label, whatever the labelers said.
"""
import json, os, sys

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


def settle(argv):
    import re
    cases = json.load(open(argv[0]))['cases']
    ids = [c['id'] for c in cases]
    head = {c['id']: c['story']['headline'] for c in cases}
    A, fa = load_labels(argv[1], ids)
    B, fb = load_labels(argv[2], ids)
    C, fc = load_labels(argv[3], ids)
    for name, faults in (('A', fa), ('B', fb), ('C', fc)):
        if faults:
            sys.exit(f'labeler {name}: {len(faults)} faults: ' + '; '.join(faults[:12]))
    D = {}
    if len(argv) > 6:
        D, fd = load_labels(argv[6], ids)
        fd = [f for f in fd if not f.endswith(': not answered')]      # D reads some of the stories, not all
        if fd:
            sys.exit(f'labeler D: {len(fd)} faults: ' + '; '.join(fd[:12]))

    def named(role, row):
        return bool(re.search(r'\b' + role + r'\b', row.get('note') or ''))

    out, rows, count = [], [], {'role': {}, 'system': {}, 'class': {}}

    def tally(field, how):
        count[field][how] = count[field].get(how, 0) + 1

    for i in ids:
        a, b, c = A[i], B[i], C[i]
        marks = []
        # the role
        if a['role'] == b['role'] == c['role']:
            role, how = c['role'], 'all three'
        elif a['role'] != b['role'] and c['role'] in (a['role'], b['role']):
            role, how = c['role'], 'two of three'
        elif a['role'] == b['role'] and (named(c['role'], a) or named(c['role'], b)):
            role, how = c['role'], 'under the ruling, and named in the first notes'
        elif i in D and D[i]['role'] == c['role']:
            role, how = c['role'], 'under the ruling, by two labelers'
        else:
            role, how = c['role'], 'MARKED'
            marks.append('role')
        tally('role', how)
        follows = c.get('follows') if role in ('FALLOUT', 'REVERSAL') else None
        if follows and i in D and D[i]['role'] == role and D[i].get('follows') != follows and 'role' not in marks:
            how, _ = 'MARKED', marks.append('role')                       # the same role, linked to different stories
        # the system
        systems = [a['system'], b['system'], c['system']]
        top = max(set(systems), key=systems.count)
        if systems.count(top) >= 2:
            system, show = top, ('all three' if systems.count(top) == 3 else 'two of three')
        else:
            system, show = c['system'], 'MARKED'
            marks.append('system')
        tally('system', show)
        # the class of magnitude
        classes = [cls(a), cls(b), cls(c)]
        top = max(set(classes), key=classes.count)
        if classes.count(top) >= 2:
            klass, chow = top, ('all three' if classes.count(top) == 3 else 'two of three')
        else:
            klass, chow = 'WAVE', 'MARKED'
            marks.append('class')
        tally('class', chow)
        levels = next((r for r in (a, b, c) if cls(r) == klass), c)
        basis = f'role: {how}; system: {show}; class: {chow}'
        out.append({'id': i, 'role': role, 'follows': follows, 'system': system, 'breadth': levels['breadth'],
                    'depth': levels['depth'], 'durability': levels['durability'], 'note': basis})
        rows.append((i, marks, how, show, chow, role, system, klass))
    json.dump({'set': 'story-v1', 'labels': out}, open(argv[4], 'w'), indent=1, ensure_ascii=False)

    def answers(i, field):
        f = cls if field == 'class' else (lambda r: r[field])
        return ' / '.join(f(r[i]) for r in (A, B, C)) + (' / ' + f(D[i]) if i in D else '')

    def short(text, n=260):
        text = ' '.join((text or '').split()).replace('|', '/')
        return text if len(text) <= n else text[:n - 1] + '…'

    lines = ['# The story test set: every settled label, for the owner to check', '',
             'Made by `tools/worldstate/story_labels.py settle` from the blind labelers. A and B read the first brief.',
             'C read the second, which carries the ruling of 25 December (U-33)'
             + ('; so did D, who read the stories whose role' if D else '.'),
             ('rested on C alone (U-35). ' if D else '') + 'No answer of any model is shown here. Each cell reads A / B / C'
             + (', and A / B / C / D' if D else '') + ('.' if not D else ''),
             ('where the fourth labeler read the story.' if D else ''), '']
    marked = [r for r in rows if r[1]]
    ruled = [r for r in rows if not r[1] and r[2].startswith('under the ruling')]
    split = [r for r in rows if not r[1] and not r[2].startswith('under the ruling') and 'two of three' in (r[2], r[3], r[4])]
    whole = [r for r in rows if not r[1] and r not in ruled and r not in split]
    lines += [f'- {len(marked)} stories are **marked**: something in them is not settled, and they come first.',
              f'- {len(ruled)} stories have a role read **under the ruling** that is backed: a note of the first two names it, '
              'or the fourth labeler gave it too.',
              f'- {len(split)} stories had a split that **two of three** settle.',
              f'- {len(whole)} stories have all three labelers agreeing on role, system and class.', '']

    lines.extend(['## Every story at a glance', '', '| Case | Story | Role | System | Class | |', '|---|---|---|---|---|---|'])
    for i, marks, how, show, chow, role, system, klass in rows:
        mark = 'not settled: ' + ', '.join(marks) if marks else ''
        lines.append(f'| {i} | {short(head[i], 80)} | {role} | {system} | {klass} | {mark} |')
    lines.append('')

    def table(title, group, notes):
        if not group:
            return
        lines.extend(['## ' + title, ''])
        for i, marks, how, show, chow, role, system, klass in group:
            lines.append(f'### {i} · {head[i]}')
            lines.append('')
            lines.append('| | A / B / C' + (' / D' if i in D else '') + ' | Draft label | How |')
            lines.append('|---|---|---|---|')
            lines.append(f'| Role | {answers(i, "role")} | **{role}**' + (' (not settled)' if 'role' in marks else '') + f' | {how} |')
            lines.append(f'| System | {answers(i, "system")} | **{system}**' + (' (not settled)' if 'system' in marks else '') + f' | {show} |')
            lines.append(f'| Class | {answers(i, "class")} | **{klass}**' + (' (not settled)' if 'class' in marks else '') + f' | {chow} |')
            lines.append('')
            if notes:
                for name, r in (('A', A[i]), ('B', B[i]), ('C', C[i])) + ((('D', D[i]),) if i in D else ()):
                    lines.append(f'- {name}: {short(r["note"], 420)}')
                lines.append('')

    table('Marked for the owner', marked, True)
    table('Read under the ruling, and backed', ruled, True)
    table('Settled by two of three', split, True)
    if whole:
        lines.extend(['## All three agree', '', '| Case | Story | Role | System | Class |', '|---|---|---|---|---|'])
        for i, marks, how, show, chow, role, system, klass in whole:
            lines.append(f'| {i} | {short(head[i], 90)} | {role} | {system} | {klass} |')
        lines.append('')
    open(argv[5], 'w').write('\n'.join(lines))
    print(f'{len(ids)} stories: {len(marked)} marked for the owner, {len(ruled)} read under the ruling and backed, '
          f'{len(split)} settled by two of three, {len(whole)} with all three agreeing')
    for field in ('role', 'system', 'class'):
        print(f'  {field}: ' + ', '.join(f'{k} {v}' for k, v in sorted(count[field].items())))
    roles = {}
    for r in out:
        roles[r['role']] = roles.get(r['role'], 0) + 1
    print('  draft roles: ' + ', '.join(f'{k} {v}' for k, v in sorted(roles.items(), key=lambda x: -x[1])))


def apply(argv):
    reviewed = '--reviewed' in argv
    argv = [x for x in argv if x != '--reviewed']
    owner = None
    if '--owner' in argv:
        at = argv.index('--owner')
        owner = json.load(open(argv[at + 1]))
        del argv[at:at + 2]
    d = json.load(open(argv[0]))
    ids = [c['id'] for c in d['cases']]
    rows = json.load(open(argv[1]))
    rows = rows['labels'] if isinstance(rows, dict) else rows
    if owner:
        by = {r['id']: r for r in rows}
        for i, answer in owner['answers'].items():
            if i not in by: sys.exit(f'{i}: the owner answered a case the draft does not hold')
            if set(answer) - {'role', 'follows', 'system', 'breadth', 'depth', 'durability'}: sys.exit(f'{i}: an answer names what a label does not hold')
            by[i].update(answer)
            by[i]['note'] = owner['note']
        json.dump({'labels': rows}, open(argv[2] + '.labels', 'w'))
        argv[1] = argv[2] + '.labels'
    labels, faults = load_labels(argv[1], ids)
    if owner: os.remove(argv[1])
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
    {'compare': compare, 'settle': settle, 'apply': apply}[sys.argv[1]](sys.argv[2:])
