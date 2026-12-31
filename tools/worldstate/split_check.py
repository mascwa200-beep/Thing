#!/usr/bin/env python3
"""The split check of World State's clustering (U-11 point 6, DEV-15).

The Phase 1 spot-check reads 100 clusters and asks whether each holds one event. It cannot show the opposite
fault: one event spread over several clusters. This prints what a reader needs to count that.

For a seeded-random sample of clusters it prints each cluster's headlines, and under it the other clusters whose
most similar article stands at --floor or more to one of its own, inside the 72-hour window. The reader marks a
sampled cluster as a FRAGMENT when one of those neighbours reports the same event, and the split rate is
fragments / sample. The script cannot judge that itself: the same event and another one overlap in similarity,
which is why the engine asks a model.

It also prints, without any reading, how many sampled clusters have a neighbour at each level. Those are upper
bounds on the split rate, and they fall as the merge job joins clusters.

    tools/worldstate/split_check.py STATE.db [--sample 100] [--seed 20261216] [--floor 0.55] [--neighbours 4]

STATE.db is a state file as the engine saves it (gunzip worldstate.db.gz from the `<tag>-data` release). It is
opened read-only. Needs numpy; it is a reader's tool and runs in no workflow.
"""
import argparse
import random
import sqlite3
import sys
from collections import defaultdict
from datetime import datetime

WINDOW_SECONDS = 72 * 3600  # §9.3 step 3


def seconds(stamp):
    return datetime.fromisoformat(stamp.replace("Z", "+00:00")).timestamp()


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("state")
    parser.add_argument("--sample", type=int, default=100)
    parser.add_argument("--seed", type=int, default=20261216)
    parser.add_argument("--floor", type=float, default=0.55)
    parser.add_argument("--neighbours", type=int, default=4)
    args = parser.parse_args()
    try:
        import numpy as np
    except ImportError:
        sys.exit("split_check needs numpy (pip install numpy).")

    db = sqlite3.connect(f"file:{args.state}?mode=ro", uri=True)
    rows = db.execute(
        """
        SELECT a.id, a.title, a.embedding, COALESCE(a.published_at, a.fetched_at), m.cluster_id
        FROM cluster_member m JOIN source_article a ON a.id = m.source_article_id
        WHERE a.embedding IS NOT NULL ORDER BY a.id
        """
    ).fetchall()
    if not rows:
        sys.exit("The state file holds no clustered article with a vector.")
    # Vectors are 384 half-precision floats, little-endian, already of unit length (Embedder.encode).
    vectors = np.stack([np.frombuffer(r[2], dtype="<f2").astype(np.float32) for r in rows])
    times = np.array([seconds(r[3]) for r in rows])
    clusters = sorted({r[4] for r in rows})
    index = {c: i for i, c in enumerate(clusters)}
    of = np.array([index[r[4]] for r in rows])
    members = defaultdict(list)
    for i, c in enumerate(of):
        members[int(c)].append(i)

    random.seed(args.seed)
    sample = sorted(random.sample(range(len(clusters)), min(args.sample, len(clusters))))
    levels = (0.82, 0.75, 0.65, 0.55)
    reach = {level: 0 for level in levels}
    print(f"{len(clusters)} clusters and {len(rows)} articles with vectors; sample of {len(sample)}, seed {args.seed}.")
    print(f"Neighbours are other clusters with an article at {args.floor} or more, within 72 hours.\n")
    for number, c in enumerate(sample, 1):
        mine = members[c]
        scores = vectors[mine] @ vectors.T
        scores[:, of == c] = -1.0
        for row, i in enumerate(mine):
            scores[row, abs(times - times[i]) > WINDOW_SECONDS] = -1.0
        best = {}
        for j in range(len(rows)):
            s = float(scores[:, j].max())
            if s >= min(args.floor, min(levels)):
                other = int(of[j])
                if s > best.get(other, (0.0, 0))[0]:
                    best[other] = (s, j)
        top = max((s for s, _ in best.values()), default=0.0)
        for level in levels:
            if top >= level:
                reach[level] += 1
        titles = []
        for i in mine:
            if rows[i][1] not in titles:
                titles.append(rows[i][1])
        print(f"[{number}] {len(mine)} article(s)  {clusters[c][:8]}")
        for t in titles[:3]:
            print(f"      {t[:130]}")
        near = sorted(((s, j, o) for o, (s, j) in best.items() if s >= args.floor), reverse=True)[: args.neighbours]
        for s, j, o in near:
            print(f"   {s:.2f}  ({len(members[o])})  {rows[j][1][:120]}")
        if not near:
            print("   no neighbour")
        print()
    print("Sampled clusters with a neighbour at or above each level (upper bounds on the split rate):")
    for level in levels:
        print(f"  {level:.2f}: {reach[level]} of {len(sample)}")


if __name__ == "__main__":
    main()
