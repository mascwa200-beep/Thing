#!/usr/bin/env python3
"""Lists what the live gate did, from a World State state file (U-12, DEV-17).

Usage: python3 -I tools/worldstate/gate_verdicts.py <state.db> <since, e.g. 2026-12-16T21:00:00Z> [prompt]

For every verdict the prompt gave since that time (default prompt.gate.v3) it prints:
  - how many clusters were read, split into news the deployed gate had not read and passes of an earlier gate
    that it read again (DEV-17: those come after the news);
  - every pass, with its kind, its newest headline, the model's reason and where the cluster went: a story, a
    story it was attached to, a hold, or still waiting;
  - every rejection marked "not yet", with its headline and reason;
  - the jobs that ran, the stories written and the model requests, since that time.

It asks no model and changes nothing. The owner chose to move production to gate v3 with every pass and every
"not yet" of the first day read and reported; this is how they are read.

To get production's state file:
  gh api repos/<owner>/<repo>/releases/tags/world-state-data --jq '.assets[] | select(.name=="worldstate.db.gz") | .url'
  gh api -H "Accept: application/octet-stream" <that url> > worldstate.db.gz && gunzip worldstate.db.gz
"""
import sqlite3, sys
from collections import Counter


def main():
    if len(sys.argv) not in (3, 4):
        sys.exit(__doc__)
    path, since = sys.argv[1], sys.argv[2]
    prompt = sys.argv[3] if len(sys.argv) == 4 else 'prompt.gate.v3'
    db = sqlite3.connect(f'file:{path}?mode=ro', uri=True)
    db.row_factory = sqlite3.Row

    def title(cluster):
        r = db.execute(
            "SELECT a.title FROM cluster_member cm JOIN source_article a ON a.id = cm.source_article_id "
            "WHERE cm.cluster_id = ? ORDER BY a.published_at DESC, a.id LIMIT 1", (cluster,)).fetchone()
        return r[0] if r else '(the cluster has gone: merged or past the window)'

    def went(cluster):
        c = db.execute("SELECT story_id FROM event_cluster WHERE id = ?", (cluster,)).fetchone()
        if c is None:
            return 'the cluster has gone'
        if c['story_id']:
            s = db.execute("SELECT cluster_id, headline, first_reported_at, prompt FROM story WHERE id = ?", (c['story_id'],)).fetchone()
            how = 'STORY' if s['cluster_id'] == cluster else 'ATTACHED to the story'
            return f"{how}: {s['headline'][:90]} (first reported {s['first_reported_at'][:16]}, {s['prompt']})"
        t = db.execute("SELECT kind, reason FROM review_task WHERE cluster_id = ? ORDER BY created_at DESC LIMIT 1", (cluster,)).fetchone()
        return f"HELD ({t['kind']}): {t['reason'][:110]}" if t else 'waiting for the story job'

    rows = db.execute(
        """SELECT v.id, v.cluster_id, v.at, v.members, v.passed, v.reason, v.model,
                  (SELECT kind FROM gate_kind k WHERE k.verdict_id = v.id) AS kind,
                  EXISTS (SELECT 1 FROM gate_not_yet n WHERE n.verdict_id = v.id) AS not_yet,
                  EXISTS (SELECT 1 FROM gate_verdict e WHERE e.cluster_id = v.cluster_id AND e.prompt <> v.prompt
                          AND e.passed = 1 AND e.at < v.at) AS earlier_pass,
                  (SELECT COUNT(*) FROM gate_verdict e WHERE e.cluster_id = v.cluster_id AND e.at < v.at) AS read_before
           FROM gate_verdict v WHERE v.prompt = ? AND v.at >= ? ORDER BY v.id""", (prompt, since)).fetchall()
    news = [r for r in rows if not r['earlier_pass']]
    again = [r for r in rows if r['earlier_pass']]
    print(f"{prompt} since {since}: {len(rows)} verdicts, by {dict(Counter(r['model'] for r in rows))}")
    for name, group in (('news the deployed gate had not read', news), ('passes of an earlier gate, read again', again)):
        if not group:
            print(f"  {name}: none")
            continue
        passed = sum(r['passed'] for r in group)
        print(f"  {name}: {len(group)} read, {passed} passed ({100 * passed / len(group):.1f}%), "
              f"{sum(r['not_yet'] for r in group)} not yet; never read by any gate before: {sum(1 for r in group if r['read_before'] == 0)}")
    for name, group in (('PASSES among the news', [r for r in news if r['passed']]),
                        ('PASSES kept from an earlier gate', [r for r in again if r['passed']])):
        print(f"\n{name}: {len(group)}")
        for r in group:
            print(f"  {r['at'][5:16]} [{r['members']:3d} articles] {r['kind'] or '':18s} {title(r['cluster_id'])[:100]}")
            print(f"        why: {r['reason'][:170]}")
            print(f"        -> {went(r['cluster_id'])}")
    for name, group in (('NOT YET among the news', [r for r in news if r['not_yet']]),
                        ('NOT YET among an earlier gate\'s passes', [r for r in again if r['not_yet']])):
        print(f"\n{name}: {len(group)}")
        for r in group:
            print(f"  {r['at'][5:16]} [{r['members']:3d} articles] {title(r['cluster_id'])[:100]}")
            print(f"        why: {r['reason'][:170]}")
    dropped = [r for r in again if not r['passed'] and not r['not_yet']]
    print(f"\nAn earlier gate's passes that this gate rejected outright: {len(dropped)}")
    for r in dropped[:40]:
        print(f"  [{r['members']:3d}] {title(r['cluster_id'])[:100]}")
    if len(dropped) > 40:
        print(f"  ... and {len(dropped) - 40} more")

    print('\njobs since:')
    for r in db.execute("SELECT job, started_at, finished_at, status, counts FROM job_run WHERE started_at >= ? AND job IN ('gate', 'story', 'merge') ORDER BY started_at", (since,)):
        print('  ', r['job'], r['started_at'][5:16], (r['finished_at'] or '')[11:16], r['status'], (r['counts'] or '')[:220])
    print('stories written since:')
    for r in db.execute("SELECT published_at, prompt, headline FROM story WHERE published_at >= ? ORDER BY published_at", (since,)):
        print('  ', r['published_at'][5:16], r['prompt'], '|', r['headline'][:110])
    print('model requests since (job, prompt, outcome, usable, count):')
    for r in db.execute("SELECT job, prompt, outcome, valid, COUNT(*) FROM model_call WHERE at >= ? GROUP BY 1, 2, 3, 4 ORDER BY 1, 2", (since,)):
        print('  ', tuple(r))
    day = since[:10] + 'T00:00:00Z'
    print(f"model requests on {since[:10]} (UTC):", db.execute("SELECT COUNT(*) FROM model_call WHERE at >= ?", (day,)).fetchone()[0])


if __name__ == '__main__':
    main()
