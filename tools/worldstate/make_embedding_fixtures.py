#!/usr/bin/env python3
"""Writes the World State engine's embedding fixtures from Hugging Face's own tokenizer and ONNX Runtime.

The engine tokenizes and embeds in Kotlin (worldstate-engine/.../Embeddings.kt). This script is the
reference it is checked against. Run it with the model directory, which holds `tokenizer.json` and
`model.onnx` from sentence-transformers/all-MiniLM-L6-v2 at the revision below:

    python3 -I tools/worldstate/make_embedding_fixtures.py --model <dir>

It writes worldstate-engine/src/test/resources/worldstate/embedding-fixtures.json, which is committed.
It needs `tokenizers`, `onnxruntime` and `numpy`. CI does not run it.
"""
import argparse
import json
import pathlib
import sys

import numpy as np
import onnxruntime as ort
from tokenizers import Tokenizer

REVISION = "1110a243fdf4706b3f48f1d95db1a4f5529b4d41"
OUT = pathlib.Path(__file__).resolve().parents[2] / "worldstate-engine/src/test/resources/worldstate/embedding-fixtures.json"

LONG = " ".join(
    "Negotiators from both sides said on Thursday that the talks, which began in the spring and have "
    "stalled twice since, would resume next week in Geneva with a narrower agenda covering prisoner "
    "exchanges, humanitarian corridors and the return of displaced civilians to towns along the front."
    .split() * 4
)

# Headlines chosen to reach every branch of BERT's normaliser and WordPiece: accents, quotes, dashes,
# currency, CJK, scripts with combining marks, emoji, controls, invisible characters, a word over 100
# characters, an empty string, and a text longer than 128 tokens.
HEADLINES = [
    "Fed holds interest rates steady as inflation cools",
    "Federal Reserve keeps rates unchanged and signals cuts later this year",
    "Wildfires force thousands to evacuate in southern California",
    "Ukraine and Russia agree to prisoner exchange after talks in Istanbul",
    "Société Générale shares jump 8% after record quarterly profit",
    "Zürich court rules on Nestlé water case",
    "‘We will not back down’: protesters fill Tbilisi’s main avenue",
    "U.S. Senate passes $1.2tn infrastructure bill – live updates",
    "Xi Jinping (习近平) meets Brazil’s Lula in Beijing",
    "Earthquake of magnitude 7.1 strikes off Japan's coast; tsunami warning issued",
    "COP31: Nations reach deal on climate finance after all-night session",
    "Apple unveils iPhone 18 with on-device AI features 📱",
    "İstanbul mayor detained, Turkish lira slides",
    "ΑΘΗΝΑΣ: Πρωθυπουργός ανακοινώνει νέα μέτρα",
    "भारत ने चंद्रयान मिशन लॉन्च किया",
    "مصر تعلن عن خطة اقتصادية جديدة",
    "Tab\tseparated and\nnew line\r\nheadline",
    "Zero​width space and non breaking space",
    "Control\u0007char, private use  here and unassigned ͸ there",
    "Supercalifragilisticexpialidocious" * 4 + " is not a word",
    "Boeing 737 MAX-9 grounded by FAA after door-plug blowout",
    "Gaza ceasefire talks resume in Cairo — Hamas, Israel delegations attend",
    "NASA's Artemis III crew named; launch set for 2027",
    "Bitcoin tops $150,000 for the first time",
    "WHO declares mpox outbreak a public health emergency",
    "Opinion | Why the euro still matters",
    "Naïve café owners’ coöperative fêted in Montréal",
    "Emoji only 🔥🔥🔥",
    "Ｆｕｌｌｗｉｄｔｈ ｌｅｔｔｅｒｓ ａｎｄ ２０２６",
    "Mixed scripts: 東京 and 서울 and ひらがな",
    "Ligature ﬁnance ﬂows",
    "Ångström-level precision: Swedish lab’s breakthrough",
    'Dr. Smith\'s "miracle" drug — FDA says no',
    "",
    "   ",
    "Áccent combining",
    "Straße in München gesperrt; GROẞE Sorge",
    "Ǆ digraph ǅ titlecase ǆ",
    "Hyphen-ated, slash/separated & ampersand",
    "Melting face 🫠 emoji and skin tone 👍🏻 modifier",
    "Tag\U000E0001char, plane-15 private\U000F0000use and \u2066isolate\u2069 marks",
    "Ancient punctuation x\u2e4fy is newer than the library's tables",
    # The 126th word piece falls inside a word here, so the cut is made mid-word.
    "news " * 125 + "antidisestablishmentarianism ends here",
    LONG,
]

# Full vectors for these, to check the Kotlin embedder against ONNX Runtime in Python.
VECTORS = [0, 1, 2, 4, 11, len(HEADLINES) - 1]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--model", required=True, type=pathlib.Path)
    args = parser.parse_args()
    tokenizer = Tokenizer.from_file(str(args.model / "tokenizer.json"))
    tokenizer.no_padding()
    tokenizer.enable_truncation(128)
    session = ort.InferenceSession(str(args.model / "model.onnx"), providers=["CPUExecutionProvider"])

    tokens = [{"text": t, "ids": tokenizer.encode(t).ids} for t in HEADLINES]

    def embed(text):
        ids = np.array([tokenizer.encode(text).ids], dtype=np.int64)
        mask = np.ones_like(ids)
        hidden = session.run(None, {"input_ids": ids, "attention_mask": mask, "token_type_ids": np.zeros_like(ids)})[0][0]
        v = hidden.mean(axis=0)
        return v / np.linalg.norm(v)

    vectors = [{"text": HEADLINES[i], "vector": [round(float(x), 6) for x in embed(HEADLINES[i])]} for i in VECTORS]
    data = {
        "_about": "Made by tools/worldstate/make_embedding_fixtures.py from Hugging Face tokenizers and ONNX Runtime.",
        "model": "sentence-transformers/all-MiniLM-L6-v2",
        "revision": REVISION,
        "tokens": tokens,
        "vectors": vectors,
    }
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(data, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    v = {i: np.array(x["vector"]) for i, x in zip(VECTORS, vectors)}
    for a, b in [(0, 1), (0, 2), (1, 2), (0, 4), (2, 11)]:
        print(f"cosine {a}-{b}: {float(v[a] @ v[b]):.4f}", file=sys.stderr)
    print(f"wrote {OUT} ({len(tokens)} token cases, {len(vectors)} vectors)", file=sys.stderr)


if __name__ == "__main__":
    main()
