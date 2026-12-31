#!/usr/bin/env python3
"""Scores the gate's golden answers held in a World State state file (U-11, DEV-14).

Usage: python3 -I tools/worldstate/score_gate_golden.py <state.db> [--all]

It reads every golden run of the gate in the state file (the newest prompt only, unless --all) and prints, for
each: how many of the 200 cases were answered and by which model, the pass rate with its 95% range, and
precision and recall against three readings of the labels in golden/gate-v1.json:

  1. the labels as committed (22 pass): the owner's five changes, the seven rows U-11's rules flipped, and the
     owner's rulings of 2026-12-17 on the open rows (U-13: 056, 069 and 074 are "not yet"; 114 stays a pass);
  2. the labels before those rulings, with 056, 069 and 074 still passes (25 pass), which is what every score
     recorded before 2026-12-17 was measured against;
  3. the owner's first five changes alone, with the seven rule-driven flips back as passes too (32 pass).

Then the wrong passes and the misses by headline, each with the model's reason. It asks no model and changes
nothing. A run counts as a score only when all 200 are answered by the model it is named for.

After that it does the same for the second set, golden/gate-fresh-v1.json (U-12, DEV-18): 96 clusters labelled
before gate v4's text was in the engine, so no prompt was written after them. Every prompt run on that set is
printed, because the point of the set is to compare them: the whole set, its random half (which gives the pass
rate) and the half drawn from what the first gate had passed.
"""
import json, math, pathlib, sqlite3, sys
from collections import Counter

RULE_FLIPS = [19, 33, 59, 61, 96, 120, 157]   # flipped to "not" by U-11's rules; the owner saw them on 2026-12-17
RULED_NOT_YET = [56, 69, 74]                  # passes until the owner ruled them "not yet" on 2026-12-17 (U-13)

def wilson(k, n, z=1.96):
    p = k / n; d = 1 + z * z / n; c = p + z * z / (2 * n); h = z * math.sqrt(p * (1 - p) / n + z * z / (4 * n * n))
    return (c - h) / d, (c + h) / d

def score(reference, pred):
    tp = sum(1 for c, t in reference.items() if t and pred.get(c) is True)
    fp = sum(1 for c, t in reference.items() if not t and pred.get(c) is True)
    fn = sum(1 for c, t in reference.items() if t and pred.get(c) is False)
    tn = sum(1 for c, t in reference.items() if not t and pred.get(c) is False)
    return tp, fp, fn, tn

def fresh(db, root):
    """The second set: every prompt that has answered it, side by side."""
    cases = json.load(open(root / 'worldstate-engine/src/main/resources/worldstate/golden/gate-fresh-v1.json'))['cases']
    ref = {c['id']: c['world_changing'] for c in cases}
    title = {c['id']: c['articles'][0]['title'] for c in cases}
    n_of = {c['id']: i + 1 for i, c in enumerate(cases)}
    halves = (('the whole set', set(ref)),
              ('its random half', {c['id'] for c in cases if c['stratum'] == 'random'}),
              ('the half the first gate had passed', {c['id'] for c in cases if c['stratum'] != 'random'}))
    labelled_not_yet = {c['id'] for c in cases if c.get('not_yet') is True}
    runs = db.execute("select id, prompt, model, started_at from golden_run where set_name = 'gate-fresh-v1' order by prompt, id").fetchall()
    print(f"\n\n######## gate-fresh-v1: {len(cases)} clusters, {sum(ref.values())} pass by the labels "
          f"({sum(1 for c in halves[1][1] if ref[c])} of the {len(halves[1][1])} in the random half)")
    if not runs: print('   no prompt has answered it yet.')
    preds = {}
    for rid, prompt, model, started in runs:
        rows = db.execute("select case_id, passed, model from golden_prediction where run_id = ?", (rid,)).fetchall()
        pred = {c: bool(p) for c, p, _ in rows}; by = Counter(m for _, _, m in rows)
        print(f'\n== {prompt}, run named for {model} (started {started}): {len(pred)} of {len(cases)} answered')
        if len(pred) < len(cases) or set(by) != {model}:
            print('   NOT A SCORE: the set is incomplete, or another model answered in this one\'s name.')
        if not pred: continue
        preds[prompt] = pred
        for name, ids in halves:
            part = {c: v for c, v in pred.items() if c in ids}
            if not part: continue
            tp, fp, fn, tn = score({c: ref[c] for c in ids}, part)
            passes = sum(part.values()); lo, hi = wilson(passes, len(part))
            p = tp / (tp + fp) if tp + fp else float('nan'); r = tp / (tp + fn) if tp + fn else float('nan')
            print(f'   {name:36}: passes {passes} of {len(part)} = {100 * passes / len(part):4.1f}% ({100 * lo:.0f} to {100 * hi:.0f}%)'
                  f'  TP {tp} FP {fp} FN {fn} TN {tn}  precision {p:.2f}  recall {r:.2f}')
        detail = {c: (k, r) for c, k, r in db.execute("select case_id, kind, reason from golden_detail where run_id = ?", (rid,))}
        ny = {c for (c,) in db.execute("select case_id from golden_not_yet where run_id = ?", (rid,))}
        print('   kinds of its passes:', dict(Counter(detail.get(c, (None, ''))[0] for c in pred if pred[c])))
        print(f'   "not yet": it marks {len(ny)}; of the {len(labelled_not_yet)} rows both labelers marked, it marks {len(ny & labelled_not_yet)}')
        print('   WRONG PASSES (the gate passes, the labels reject):')
        for c in sorted((c for c in pred if pred[c] and not ref[c]), key=lambda c: n_of[c]):
            kind, reason = detail.get(c, (None, ''))
            print(f'     F{n_of[c]:03d} {str(kind):<18} {title[c][:80]}\n            {reason[:160]}')
        print('   MISSES (the labels pass, the gate rejects):')
        for c in sorted((c for c in pred if not pred[c] and ref[c]), key=lambda c: n_of[c]):
            kind, reason = detail.get(c, (None, ''))
            mark = 'not yet' if c in ny else '       '
            print(f'     F{n_of[c]:03d} {mark} label {str(cases[n_of[c] - 1].get("kind")):<18} {title[c][:70]}\n            {reason[:160]}')
    names = sorted(preds)
    for i, a in enumerate(names):
        for b in names[i + 1:]:
            both = [c for c in preds[a] if c in preds[b]]
            moved = [c for c in both if preds[a][c] != preds[b][c]]
            print(f'\n== {a} against {b}, on the {len(both)} clusters both answered: {len(moved)} verdicts differ')
            for c in sorted(moved, key=lambda c: n_of[c]):
                print(f'     F{n_of[c]:03d} label {"pass" if ref[c] else "not "}  {a.split(".")[-1]} {"pass" if preds[a][c] else "not "}  '
                      f'{b.split(".")[-1]} {"pass" if preds[b][c] else "not "}  {title[c][:80]}')

def main():
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    if len(args) != 1:
        sys.exit(__doc__)
    root = pathlib.Path(__file__).resolve().parents[2]
    gold = root / 'worldstate-engine/src/main/resources/worldstate/golden/gate-v1.json'
    cases = json.load(open(gold))['cases']
    n_of = {c['id']: i + 1 for i, c in enumerate(cases)}
    title = {c['id']: c['articles'][0]['title'] for c in cases}
    ref = {c['id']: c['world_changing'] for c in cases}
    before = dict(ref)
    for n in RULED_NOT_YET: before[cases[n - 1]['id']] = True
    five = dict(before)
    for n in RULE_FLIPS: five[cases[n - 1]['id']] = True
    readings = (
        (f'the labels as committed ({sum(ref.values())} pass)', ref),
        (f"before the owner's rulings of 12-17 ({sum(before.values())} pass)", before),
        (f"the owner's first five changes alone ({sum(five.values())} pass)", five),
    )
    db = sqlite3.connect(f'file:{args[0]}?mode=ro', uri=True)
    print('schema', db.execute('pragma user_version').fetchone()[0])
    runs = db.execute("select id, prompt, model, started_at from golden_run where set_name = 'gate-v1' order by id").fetchall()
    newest = max((r[1] for r in runs), default=None)
    for rid, prompt, model, started in runs:
        if prompt != newest and '--all' not in sys.argv: continue
        rows = db.execute("select case_id, passed, model from golden_prediction where run_id = ?", (rid,)).fetchall()
        pred = {c: bool(p) for c, p, _ in rows}
        by = Counter(m for _, _, m in rows)
        print(f'\n== {prompt}, run named for {model} (started {started}): {len(pred)} of {len(cases)} answered')
        print('   answered by:', dict(by) or 'nobody')
        if len(pred) < len(cases) or set(by) != {model}:
            print('   NOT A SCORE: the set is incomplete, or another model answered in this one\'s name.')
        if not pred: continue
        passes = sum(pred.values()); lo, hi = wilson(passes, len(pred))
        print(f'   passes {passes} of {len(pred)} = {100 * passes / len(pred):.1f}% (95% range {100 * lo:.1f} to {100 * hi:.1f}%)')
        for name, reference in readings:
            tp, fp, fn, tn = score(reference, pred)
            p = tp / (tp + fp) if tp + fp else float('nan'); r = tp / (tp + fn) if tp + fn else float('nan')
            print(f'   against {name:55}: TP {tp} FP {fp} FN {fn} TN {tn}  precision {p:.2f}  recall {r:.2f}')
        detail = {c: (k, r) for c, k, r in db.execute("select case_id, kind, reason from golden_detail where run_id = ?", (rid,))}
        ny = {c for (c,) in db.execute("select case_id from golden_not_yet where run_id = ?", (rid,))}
        print('   kinds of its passes:', dict(Counter(detail.get(c, (None, ''))[0] for c in pred if pred[c])))
        print('   rejected as "not yet":', len(ny), 'of', sum(1 for c in pred if not pred[c]), 'rejections')
        print('\n   WRONG PASSES (the gate passes, the labels reject):')
        for c in sorted((c for c in pred if pred[c] and not ref[c]), key=lambda c: n_of[c]):
            kind, reason = detail.get(c, (None, ''))
            print(f'     #{n_of[c]:03d} {str(kind):<18} {title[c][:80]}\n            {reason[:160]}')
        print('\n   MISSES (the labels pass, the gate rejects):')
        for c in sorted((c for c in pred if not pred[c] and ref[c]), key=lambda c: n_of[c]):
            kind, reason = detail.get(c, (None, ''))
            mark = 'not yet' if c in ny else '       '
            print(f'     #{n_of[c]:03d} {mark} label {str(cases[n_of[c] - 1].get("kind")):<18} {title[c][:70]}\n            {reason[:160]}')
    fresh(db, root)
    print('\nlive gate by prompt (verdicts, passes):', db.execute("select prompt, count(*), sum(passed) from gate_verdict group by prompt").fetchall())
    print('live "not yet" marks:', db.execute("select count(*) from gate_not_yet").fetchone()[0])

if __name__ == '__main__':
    main()
