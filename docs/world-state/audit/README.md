# Phase 0 audit notes — raw, superseded by PLAN.md

Phase 0 read the specification against this repository. These files are the raw notes from that reading, kept
because they record where each requirement came from. **They are not the plan.** Where they disagree with
`../PLAN.md` or `../DECISIONS.md`, those two files win: the notes were written before the owner answered
O-01, O-02 and O-11, so a recommendation in them may already have been overtaken.

| File | Covers | Entries |
|---|---|---|
| `digest-engine.json` | Ch 9 pipeline, Ch 10 taxonomy, Ch 11 forecast engine, Ch 13 schema, Ch 14 prompts, Appendix D seed futures | 142 |
| `digest-experience.json` | Ch 4 story screen, Ch 5 futures, Ch 6 missed branches, Ch 7 hindsight and the Record, Ch 8 participation, Ch 16 visual design, Ch 17 copy, Appendix C mockups | 175 |
| `digest-platform.json` | Ch 12 architecture, Ch 15 sources, Ch 18 ethics, Ch 19 edge cases, Ch 21 tests, Ch 22, Appendices A, B and E | 98 |
| `requirement-ids.txt` | Every requirement ID the specification defines, one per line | 415 IDs |

**What the digests do not cover.** Together they hold 415 entries, but that is not the 415 in
`requirement-ids.txt`. The digests include the 30 edge cases EC-01 to EC-30, which are not requirement IDs.
They leave out G-01 to G-10 (the global rules) and TCK-01 to TCK-20 (Chapter 3, the Live Ticker). The
specification says to read Chapters 2, 3 and 12 first, and those were read directly while planning rather
than digested. Measured with a set difference, not assumed.

Each digest has the same shape: `part`, `summary`, `requirements`, `key_rules`, `entities`, `screens`,
`external`, `app_conflicts`, `repo_findings`, `risks`, `open_questions` and `recommendation`.

The specification itself is `../World_State_Feature_Spec.pdf`, with a text copy in `../spec.txt`
(made with `pdftotext -layout`). Quote line numbers from `spec.txt` when citing it; the PDF's page
headers and footers sit between the lines of anything that crosses a page break.
