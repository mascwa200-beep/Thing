#!/usr/bin/env python3
"""Writes docs/world-state/AUDIT-phases-0-2.md from the requirements index of the engine's test suite.

    render_audit.py           writes the file
    render_audit.py --check   exits 1 when the file is not what the index gives

The index (worldstate-engine/src/test/resources/worldstate/requirements-phases-0-2.json) is the one place where a
row's status, note and tests are kept; RequirementsTest holds it. Change a row there, then run this.
"""
import collections
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
INDEX = os.path.join(ROOT, 'worldstate-engine/src/test/resources/worldstate/requirements-phases-0-2.json')
DOC = os.path.join(ROOT, 'docs/world-state/AUDIT-phases-0-2.md')
WORD = {'DONE': 'Done', 'DEVIATION': 'Deviation', 'PARTLY': 'Partly', 'OPEN': 'Open', 'OWNER': 'Owner'}
NAMES = collections.OrderedDict([
    ('G', 'General rules'), ('ARC', 'Architecture (Chapter 12)'), ('DAT', 'Data (Chapter 13)'), ('PIP', 'Pipeline (Chapter 9)'),
    ('TAX', 'Taxonomy (Chapter 10)'), ('LLM', 'Prompts and models (Chapter 14)'), ('CPY', 'Copy (Chapter 17)'),
    ('SRC', 'Sources (Chapter 15)'), ('ETH', 'Handle with care (Chapter 18)'), ('EC', 'Edge cases (Chapter 19)'), ('TST', 'Proof (Chapter 21)'),
])


def render():
    index = json.load(open(INDEX, encoding='utf-8'))
    rows = index['rows']
    count = collections.Counter(r['status'] for r in rows)

    def line(r):
        tests = '<br>'.join('`' + t + '`' for t in r['tests']) or 'none'
        return (f"| {r['id']} | {r['phase']} | {r['level']} | {r['requirement'].replace('|', '/')} | **{WORD[r['status']]}** "
                f"| {r['note']} | {tests} |")

    def items(kind):
        out = ['| | Rows | What is owed | State |', '|---|---|---|---|']
        out += [f"| {it['key']} | {it['rows']} | {it['what']} | {it['state']} |" for it in index[kind]]
        return '\n'.join(out)

    body = []
    for family, name in NAMES.items():
        mine = sorted((r for r in rows if r['id'].split('-')[0] == family), key=lambda r: r['id'])
        body.append(f"### {name}\n\n| ID | Phase | Level | Requirement | Status | Note | Held by |\n|---|---|---|---|---|---|---|")
        body += [line(r) for r in mine]
        body.append('')
    assert sum(1 for r in rows if r['id'].split('-')[0] in NAMES) == len(rows)
    # An item is open while its state begins with the word, so a state can say how far it has come.
    still = sum(1 for it in index['engineer'] if it['state'].startswith('Open'))
    order = '\n'.join(['| Step | What | State |', '|---|---|---|'] + [f"| {o['step']} | {o['what']} | {o['state']} |" for o in index['order']])
    return f'''# Phases 0 to 2 against the specification

Audit of 24 December 2026, kept current as its items close. This file is written from the requirements index of
the engine's test suite (`tools/worldstate/render_audit.py`); change the index, not this file.

## Why

The owner was asked on 24 Dec whether to start the Live Ticker (Phase 3) while Phase 2's test sets were still
open, and answered: **"Not yet, we still need ti finish what's unfinished for the phases."** (U-25). This file
says what is unfinished.

## How it was made

Phase 0 read the specification and gave each of its 415 requirements a phase (`audit/digest-*.json`). 107 of
them fall in Phases 1 and 2, and G-01 to G-10 apply to every phase: {len(rows)} rows. Each was read against the
engine, its tests, the app and `DECISIONS.md`. A row names only tests that exist: `RequirementsTest` fails
otherwise.

| Status | Rows | Meaning |
|---|---|---|
| Done | {count['DONE']} | Built, and held by the tests or the code named. |
| Deviation | {count['DEVIATION']} | Met another way, under the decision named. |
| Partly | {count['PARTLY']} | Part is done. The note says what is left and whose it is. |
| Open | {count['OPEN']} | Unfinished, and the engineer's to finish. |
| Owner | {count['OWNER']} | Waits on the owner's word. |

## Each phase's "done when"

- **Phase 0.** Met: the plan was approved, and O-01, O-02 and O-11 were answered.
- **Phase 1.** Met on 15 Dec (the log): 50 runs in 48 hours with no failed job; 100 of 100 clusters grouped
  right; no duplicate after 50 runs. One part of its scope is not live: the Guardian (B2).
- **Phase 2.** Met, with two of §21.2's targets recorded as deviations on the owner's word. Its demo is left.
  - *Golden-set targets (§21.2).* The gate's set meets them on the owner's 200 clusters (0.80 and 0.73 against
    0.80 and 0.70); on 96 fresh clusters its recall is 0.50. The story set is one hundred stories for the plot
    role, the world system and the magnitude (DEV-39), with the owner's labels (U-33 to U-36). Under the prompt
    production writes with, the tenth (U-41), it scores 0.67 on the plot role (target 0.75; a recorded
    deviation, U-40), 0.83 on the world system (0.85; a recorded deviation, U-41), 0.73 on the exact class of
    magnitude (0.70) and 1.00 within one class (0.95). Grounding and voice are held by the checks every draft
    passes.
  - *The spot-check.* 18 Dec: 800 numbers in 102 stories, none missing where every page could be read. 24 Dec:
    105 numbers in the ten newest stories, all found.
  - *Daily cost.* US$0.

## The order of what is left (U-26)

The owner approved the two blind labelers "only if everything is done from the phases, in the process and step by
step that needs to be done first before moving on". So what is left is taken in this order, one step at a time.

{order}

## Unfinished, and the engineer's to finish ({still} of {len(index['engineer'])} still open)

{items('engineer')}

## Unfinished, and the owner's

{items('owner')}

Already with the owner before this audit: "certain" as "some"; the test set for local acts; production's merge
judge; production's models.

## Rests on a later phase, by the specification's own order

G-04 (the reader sees tag history: Phase 4), PIP-02 (a storyline's keyword group is kept by the codex job: Phase
4), PIP-35 and TAX-01 (linking stories to futures: Phase 6), CPY-07 (engine and what-if text: Phases 6 and 9),
EC-01 ("also carried by N outlets": the Sources panel, Phase 4), EC-05 (a notice to the phone: Phase 11).

## Every row

''' + '\n'.join(body)


def main(argv):
    text = render()
    if '--check' in argv:
        current = open(DOC, encoding='utf-8').read() if os.path.exists(DOC) else ''
        if current != text:
            print('docs/world-state/AUDIT-phases-0-2.md is not what the index gives. Run tools/worldstate/render_audit.py.')
            return 1
        print('docs/world-state/AUDIT-phases-0-2.md matches the index.')
        return 0
    open(DOC, 'w', encoding='utf-8').write(text)
    print('written:', DOC)
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv))
