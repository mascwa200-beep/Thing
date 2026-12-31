#!/usr/bin/env python3
"""Counts what the judges of a story's lines said of the bench's cases (DECISIONS DEV-57).

    python3 -I tools/worldstate/score_judge_bench.py <staging state.db> [--rows <case id> ...] [--since <time>]

The state is a copy of staging's (release tag world-state-staging-data, worldstate.db.gz, gunzipped); its table
bench_answer holds one row for a case and a judge. The bench is the one bundled with the engine.

What is counted, for each judge, with its fair tests and its other cases apart:

- **Faults put up.** A fault is words that a correction on record replaced. It is put up when the judge gave any
  verdict but "sound" to a line that overlaps it; the kind the judge named is shown beside the kind on record and
  is not required to match. A fault that is of two kinds is counted under each.
- **Faults of many lines.** A fault that covers more than two of the lines shown, such as a whole summary whose
  tense was put right, is counted apart and by its lines: one line of it put up is not the fault put up.
- **Faults this judge led to.** A fault whose `led_by` names the judge is on record because that judge put it up.
  It is listed apart and is no hit.
- **Lines put up besides.** Each is one of: `left` (it overlaps a passage the hand reading had seen and left: the
  judge is strict, not wrong), `set aside` (a page of the case was not read in that run, or reads differently
  than when the story was written, so "in no report" cannot be held against the story), a reading on file
  (judge_bench_readings.json: `strict`, `false alarm`, or `not a fault` where a reading of 29 Dec was kept in sum
  only), or `not read`: someone has to read it beside the reports.

A case is a fair test of a judge when its story was written after the judge's prompt was fixed (JudgeBench.fresh).
The readings are one reader's, who also writes the judges' prompts. This count is a working aid and decides
nothing (DEV-43, DEV-52).

--rows prints every line of the named cases' rows that bears on the count, for reading by hand.
--since counts only rows kept at or after that time.
"""
import json, os, sqlite3, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
BENCH = os.path.join(ROOT, 'worldstate-engine/src/main/resources/worldstate/bench/judge-cases.json')
KOTLIN = os.path.join(ROOT, 'worldstate-engine/src/main/kotlin/dev/mascwa/worldstate/engine/JudgeBench.kt')
READINGS = os.path.join(HERE, 'judge_bench_readings.json')
# When each judge's prompt was fixed. The engine holds the same instants (JudgeBench.Judge.fixed), and this
# script stops if the two have come apart.
FIXED = {'prompt.speaker.v2': '2026-12-27T16:46:17Z', 'prompt.lines.v1': '2026-12-29T16:40:00Z'}
SOUND_WHOSE = (None, 'none', 'theirs')
VERDICTS = ('strict', 'false alarm', 'not a fault')
SAME = ('same', 'same count')


def put_up(entry):
    """Whether a judge's entry for a line is anything but "sound". The two judges answer in two forms."""
    if 'verdict' in entry:
        return entry['verdict'] != 'ok'
    return entry.get('whose') not in SOUND_WHOSE


def said(entry):
    if 'verdict' in entry:
        return 'verdict=%s part=%r why=%r | words=%r stands=%s' % (
            entry['verdict'], entry.get('part'), entry.get('why'), (entry.get('words') or '')[:170], entry.get('stands'))
    return 'whose=%r speaker=%r | words=%r stands=%s' % (
        entry.get('whose'), entry.get('speaker'), (entry.get('words') or '')[:170], entry.get('stands'))


def overlaps(field_text, a, b):
    """Whether two passages of one field share any of its text."""
    i, j = field_text.find(a), field_text.find(b)
    if i >= 0 and j >= 0:
        return i < j + len(b) and j < i + len(a)
    return a in b or b in a


def pages_state(case, pages):
    """Each page of a row beside what the case holds from when the story was written."""
    out = []
    for source, page in zip(case['sources'], pages):
        assert source['outlet'] == page['outlet'], (case['id'], source['outlet'], page['outlet'])
        if page['outcome'] != 'TEXT':
            out.append((page['outlet'], 'unread'))
        elif 'sha256' in page:
            out.append((page['outlet'], 'same' if page['sha256'] == source['sha256'] else 'differs'))
        else:   # a row kept before the job kept a digest
            out.append((page['outlet'], 'same count' if page['words'] == source['words'] else 'differs'))
    assert len(out) == len(case['sources']), case['id']
    return out


def read_row(case, judge, items, answer, pages, readings):
    lines = {i['n']: i for i in items}
    ups = [a for a in answer if put_up(a)]
    state = pages_state(case, pages)
    changed = any(s not in SAME for _, s in state)
    faults, besides, used = [], [], set()
    for f in case['faults']:
        text = case['lines'][f['field']]
        over = [a for a in answer if lines[a['n']]['field'] == f['field'] and overlaps(text, f['text'], lines[a['n']]['text'])]
        hit = [a for a in over if put_up(a)]
        used.update(a['n'] for a in hit)
        faults.append((f, hit, over))
    for a in ups:
        if a['n'] in used:
            continue
        line = lines[a['n']]
        text = case['lines'][line['field']]
        left = next((x for x in case['left'] if x['field'] == line['field'] and overlaps(text, x['text'], line['text'])), None)
        reading = readings.get('%s|%s|%d' % (case['id'], judge, a['n']))
        if reading is not None:
            assert line['text'].startswith(reading['line']), (case['id'], judge, a['n'], 'the reading on file is of another line')
        kind = 'left' if left else reading['verdict'] if reading else 'set aside' if changed else 'not read'
        besides.append((a, line, kind, left, reading))
    return faults, besides, state


def main(argv):
    if len(argv) < 2:
        sys.exit(__doc__)
    db = argv[1]
    rest = argv[2:]
    rows_for, since = [], None
    while rest:
        flag = rest.pop(0)
        if flag == '--rows':
            while rest and not rest[0].startswith('--'):
                rows_for.append(rest.pop(0))
        elif flag == '--since':
            since = rest.pop(0)
        else:
            sys.exit('unknown argument %r\n%s' % (flag, __doc__))
    kotlin = open(KOTLIN, encoding='utf-8').read()
    for judge, at in FIXED.items():
        assert 'Instant.parse("%s")' % at in kotlin, 'the engine no longer fixes %s at %s' % (judge, at)
    cases = json.load(open(BENCH, encoding='utf-8'))['cases']
    by_id = {c['id']: (n + 1, c) for n, c in enumerate(cases)}
    readings = {k: v for k, v in json.load(open(READINGS, encoding='utf-8')).items() if not k.startswith('_')}
    for k, v in readings.items():
        assert v['verdict'] in VERDICTS and v['why'].strip() and k.split('|')[0] in by_id and k.split('|')[1] in FIXED, k
    con = sqlite3.connect(db)
    rows = con.execute("SELECT case_id, judge, at, items, pages, answer, COALESCE(note, '') FROM bench_answer ORDER BY at, rowid").fetchall()
    seen_readings = set()
    totals = {}
    listing = {judge: [] for judge in FIXED}
    for case_id, judge, at, items, pages, answer, note in rows:
        if since and at < since:
            continue
        if case_id not in by_id:   # a row of a case the bench no longer holds would be a slip: cases are kept
            sys.exit('bench_answer holds %s, which the bench does not' % case_id)
        number, case = by_id[case_id]
        fair = case['written'] > FIXED[judge]
        t = totals.setdefault((judge, fair), {'cases': 0, 'unusable': 0, 'lines': 0, 'faults': 0, 'up': 0, 'kinds': {}, 'led': 0, 'led_up': 0, 'wide': 0, 'wide_up': 0, 'wide_lines': 0,
                                               'besides': {}, 'pages': {}})
        items, pages, answer = json.loads(items), json.loads(pages), json.loads(answer)
        if not answer:
            t['unusable'] += 1
            listing[judge].append('   case %2d %s %s unusable: %s' % (number, case_id, 'fair ' if fair else 'other', note[:80]))
            continue
        faults, besides, state = read_row(case, judge, items, answer, pages, readings)
        t['cases'] += 1
        t['lines'] += len(items)
        for _, s in state:
            t['pages'][s] = t['pages'].get(s, 0) + 1
        ups = led = wide = 0
        for f, hit, over in faults:
            if f['led_by'] == judge:
                t['led'] += 1
                t['led_up'] += bool(hit)
                led += 1
                continue
            if len(over) > 2:
                t['wide'] += 1
                t['wide_up'] += len(hit)
                t['wide_lines'] += len(over)
                wide += 1
                continue
            t['faults'] += 1
            t['up'] += bool(hit)
            ups += bool(hit)
            for k in f['kinds']:
                a, b = t['kinds'].get(k, (0, 0))
                t['kinds'][k] = (a + bool(hit), b + 1)
        for a, line, kind, left, reading in besides:
            t['besides'][kind] = t['besides'].get(kind, 0) + 1
            if reading is not None and not left:
                seen_readings.add('%s|%s|%d' % (case_id, judge, a['n']))
        listing[judge].append('   case %2d %s %s | faults put up %d of %d%s | besides %s | pages %s' % (
            number, case_id, 'fair ' if fair else 'other', ups, len(faults) - led - wide,
            (' (+%d it led to)' % led if led else '') + (' (+%d of many lines)' % wide if wide else ''),
            ', '.join('%s n%d' % (kind, a['n']) for a, line, kind, left, reading in besides) or '-',
            ', '.join('%s %s' % (o, s) for o, s in state if s not in SAME) or 'as at writing'))
        if case_id in rows_for:
            print('===== case %d %s | %s | %s | kept %s | %s' % (number, case_id, judge, 'a fair test' if fair else 'not a fair test', at, case['lines']['headline'][:70]))
            print('   pages: %s | lines shown %d' % (', '.join('%s %s' % x for x in state), len(items)))
            lines = {i['n']: i for i in items}
            for f, hit, over in faults:
                mark = ('LED TO' if f['led_by'] == judge else 'OF MANY LINES, %d of %d put up' % (len(hit), len(over)) if len(over) > 2
                        else 'PUT UP' if hit else 'PASSED')
                print('   %s %s %s: %s' % (mark, f['kinds'], f['field'], f['text'][:150]))
                for a in (hit or over):
                    print('        n%d %s' % (a['n'], said(a)))
            for a, line, kind, left, reading in besides:
                print('   BESIDES (%s) n%d %s: %s' % (kind, a['n'], line['field'], line['text'][:260]))
                print('        %s' % said(a))
                if left:
                    print('        left because: %s' % left['why'])
                if reading:
                    print('        read by hand: %s' % reading['why'])
            sound = [a for a in answer if not put_up(a)]
            print('   lines called sound: %d, of them %d name words of a page that stand, %d words that do not' % (
                len(sound), sum(1 for a in sound if a.get('stands') is True), sum(1 for a in sound if a.get('words') and a.get('stands') is False)))
    if not since:
        stale = sorted(set(readings) - seen_readings)
        assert not stale, 'readings on file for lines no row puts up, or that are faults or passages left now: %s' % stale
    for judge in FIXED:
        print('== %s (its prompt was fixed %s)' % (judge, FIXED[judge]))
        for fair in (True, False):
            t = totals.get((judge, fair))
            name = 'fair tests ' if fair else 'other cases'
            if t is None:
                print('  %s: none answered' % name)
                continue
            holds = sum(1 for c in cases if (c['written'] > FIXED[judge]) == fair)
            print('  %s: %d answered of %d (%d unusable), %d lines | faults put up %d of %d (%s) | of many lines %d (%d of %d lines put up) | it led to %d more, no hits | besides: %s | pages: %s' % (
                name, t['cases'], holds, t['unusable'], t['lines'], t['up'], t['faults'],
                ', '.join('%s %d of %d' % (k, a, b) for k, (a, b) in sorted(t['kinds'].items())) or 'none on record',
                t['wide'], t['wide_up'], t['wide_lines'], t['led'], ', '.join('%s %d' % kv for kv in sorted(t['besides'].items())) or 'none',
                ', '.join('%s %d' % kv for kv in sorted(t['pages'].items()))))
        print('\n'.join(listing[judge]))


if __name__ == '__main__':
    main(sys.argv)
