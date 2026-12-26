#!/usr/bin/env python3
"""Phase 2's spot-check: is every number in a published story in the pages its writer read?

The plan's done-when for Phase 2 asks for "a spot-check of 100 published stories [that] finds no
ungrounded numbers". This is that check, made apart from the engine: it uses none of the engine's
own reading (Voice.kt), so a fault in that reading does not hide here.

    story_spot_check.py list  <state.db>               prints "<name> <address>" for each page to fetch
    story_spot_check.py check <state.db> <pages dir>   reads <pages dir>/<name>.html and reports

With --set <golden/story-v1.json> both read only the stories of that test set (§21.2's Grounding set is the
same hundred stories as the plot-role set, DEV-39).

Fetch each page once, as a reader would, and keep the pages out of the repository: full article text
is never stored (F-02). A page the engine was told by robots.txt not to read is not listed, and a page
that refuses the fetch is left alone: its numbers are reported as "not checkable here", never as found.

What it reports for each number of a story (headline, deck, summary, cover line, script, crawl, world
line, quote, key figures, affected groups):
  found          in the visible text of a page, or in a source's headline; a date or a year also in a source's own
                 date of publication, which the writer is shown beside each headline (and nothing but a date or a
                 year is looked for there: a day of the month proves no figure)
  embedded       only in a page's own data (a live blog keeps its text there); read these by hand
  NOT FOUND      in no page, and every page the writer read was read here: a number to look into
  not checkable  in no page read here, and a page the writer read could not be read here
With --context it also lists numbers that are found but beside none of the words they stand beside
in the story. That is a list to read by hand, not a verdict.

Run it with `python3 -I`: the pages are other people's data.
"""
import collections
import hashlib
import html
import json
import os
import re
import sqlite3
import sys

FIELDS = ('headline', 'deck', 'summary', 'cover_line', 'broadcast_script', 'crawl', 'world_line')
WORDS = {'two': 2, 'three': 3, 'four': 4, 'five': 5, 'six': 6, 'seven': 7, 'eight': 8, 'nine': 9, 'ten': 10,
         'eleven': 11, 'twelve': 12, 'thirteen': 13, 'fourteen': 14, 'fifteen': 15, 'sixteen': 16,
         'seventeen': 17, 'eighteen': 18, 'nineteen': 19, 'twenty': 20, 'thirty': 30, 'forty': 40, 'fifty': 50,
         'sixty': 60, 'seventy': 70, 'eighty': 80, 'ninety': 90, 'dozen': 12, 'hundred': 100}
AS_WORDS = collections.defaultdict(list)
for _w, _v in WORDS.items():
    AS_WORDS[_v].append(_w)
MONTHS = ('january|february|march|april|may|june|july|august|september|october|november|december|'
          'jan|feb|mar|apr|jun|jul|aug|sep|sept|oct|nov|dec')
SCALES = {'million': ('million', 'mn', 'm', 'mln'), 'billion': ('billion', 'bn', 'b'),
          'trillion': ('trillion', 'tn', 'trn'), 'thousand': ('thousand', 'k')}
POWER = {'thousand': 3, 'million': 6, 'billion': 9, 'trillion': 12}
STOP = set('about after against around because before between could first their there these those which while '
           'would other under since still where every being according reported percent million billion'.split())
MIN_WORDS = 150   # fewer visible words than this is a refusal or an error page, not an article


def name_of(article_id):
    return hashlib.sha1(article_id.encode()).hexdigest()[:16]


def strip_tags(s):
    return re.sub(r'<[^>]+>', ' ', s)


def page_texts(raw):
    """The page as a reader sees it, and apart from that the text held in the page's own data."""
    parts = []
    for m in re.finditer(r'<script[^>]*application/ld\+json[^>]*>(.*?)</script>', raw, re.S | re.I):
        for key in ('articleBody', 'description', 'headline'):
            for mm in re.finditer(r'"%s"\s*:\s*"((?:[^"\\]|\\.)*)"' % key, m.group(1)):
                try:
                    parts.append(json.loads('"' + mm.group(1) + '"'))
                except ValueError:
                    parts.append(mm.group(1))
    for m in re.finditer(r'<meta[^>]+content="([^"]{20,})"', raw, re.I):
        parts.append(m.group(1))
    body = re.sub(r'<(script|style|noscript|svg)\b[^>]*>.*?</\1>', ' ', raw, flags=re.S | re.I)
    body = strip_tags(re.sub(r'<!--.*?-->', ' ', body, flags=re.S))
    data = ' '.join(m.group(1) for m in re.finditer(r'<script\b[^>]*>(.*?)</script>', raw, re.S | re.I))
    data = re.sub(r'\\u([0-9a-fA-F]{4})', lambda m: chr(int(m.group(1), 16)), data)
    return html.unescape(' '.join(parts) + ' ' + body), len(body.split()), html.unescape(strip_tags(data))


def norm(t):
    t = t.replace('\u00a0', ' ').replace('\u202f', ' ').replace('\u2009', ' ')
    t = re.sub(r'(?<=\d),(?=\d{3}\b)', '', t)      # 1,300 is 1300
    t = re.sub(r'(?<=\d) (?=\d{3}\b)', '', t)      # so is 1 300
    return re.sub(r'\s+', ' ', t).lower()


def whole(digits):
    """The number as a whole number: 433 is in "433.00MW" and not in "1433", "4335" or "433.5"."""
    if '.' in digits:
        return r'(?<![\d.])' + re.escape(digits.rstrip('0').rstrip('.')) + r'0*(?!\d)' if digits.rstrip('0').endswith('.') \
            else r'(?<![\d.])' + re.escape(digits.rstrip('0')) + r'0*(?!\d)'
    return r'(?<![\d.])' + re.escape(digits) + r'(?:\.0+)?(?!\d|\.\d)'


def tokens(text):
    t = norm(text)
    out = []
    pattern = r'(?<![\w.])(\d+(?:\.\d+)?)(st|nd|rd|th)?(?:\s?(%|percent|per cent|million|billion|trillion|thousand|bn|mn|m|k)\b)?'
    for m in re.finditer(pattern, t):
        digits, scale = m.group(1), m.group(3)
        scale = {'bn': 'billion', 'mn': 'million', 'm': 'million', 'k': 'thousand'}.get(scale, scale)
        before, after = t[max(0, m.start() - 24):m.start()], t[m.end():m.end() + 16]
        kind = 'number'
        if re.fullmatch(r'(19|20)\d\d', digits) and not scale:
            kind = 'year'
        elif re.search(r'\b(%s)\.? $' % MONTHS, before) or re.match(r' (%s)\b' % MONTHS, after):
            kind = 'date'
        out.append((digits, scale, kind, t[max(0, m.start() - 45):m.end() + 35]))
    for m in re.finditer(r'\b(%s)\b' % '|'.join(WORDS), t):
        out.append((m.group(1), None, 'word', t[max(0, m.start() - 45):m.end() + 35]))
    return out


def found(token, hay):
    """True, False, or 'scale' when the figure is there but never beside its million or billion."""
    digits, scale, kind, _ = token
    if kind == 'word':
        return bool(re.search(r'\b%s\b' % digits, hay) or re.search(whole(str(WORDS[digits])), hay))
    if '.' not in digits and int(digits) in AS_WORDS and any(re.search(r'\b%s\b' % w, hay) for w in AS_WORDS[int(digits)]):
        return True
    if not re.search(whole(digits), hay):
        return False
    if scale in SCALES:
        if re.search(whole(digits) + r'\s?-?(%s)\b' % '|'.join(SCALES[scale]), hay):
            return True
        written_out = str(int(round(float(digits) * 10 ** POWER[scale])))
        return True if re.search(whole(written_out), hay) else 'scale'
    return True


def beside(token, hay):
    """Is the number, somewhere in the pages, beside one of the words it stands beside in the story?"""
    digits, _, kind, context = token
    if kind != 'number':
        return True
    near = {w[:6] for w in re.findall(r'[a-z]{5,}', context) if w not in STOP}
    if not near:
        return True
    for m in re.finditer(whole(digits), hay):
        window = hay[max(0, m.start() - 160):m.end() + 160]
        if any(w in window for w in near):
            return True
    return False


def story_texts(db, story):
    texts = [(f, story[f]) for f in FIELDS if story[f]]
    try:
        quote = json.loads(story['quote']) if story['quote'] else None
        if isinstance(quote, dict) and quote.get('text'):
            texts.append(('quote', str(quote['text'])))
    except ValueError:
        pass
    try:
        for figure in json.loads(story['key_figures'] or '[]'):
            texts.append(('key_figure', ' '.join(str(figure.get(k) or '') for k in ('figure', 'label'))))
    except ValueError:
        pass
    for (effect,) in db.execute("select effect_summary from story_group where story_id = ?", (story['id'],)):
        texts.append(('group', effect or ''))
    return texts


def main(argv):
    if len(argv) < 3 or argv[1] not in ('list', 'check'):
        print(__doc__)
        return 2
    db = sqlite3.connect(argv[2])
    db.row_factory = sqlite3.Row
    only = None
    if '--set' in argv:
        at = argv.index('--set')
        only = {case['story_id'] for case in json.load(open(argv[at + 1], encoding='utf-8'))['cases']}
        del argv[at:at + 2]
        absent = only - {row['id'] for row in db.execute("select id from story")}
        if absent:
            print(f"{len(absent)} of the set's {len(only)} stories are not in this state file: {sorted(absent)[:5]}")
            return 2
    if argv[1] == 'list':
        seen_pages = set()
        for row in db.execute("""select distinct ss.story_id, sa.id, sa.url from story_source ss
                join source_fetch sf on sf.article_id = ss.source_article_id
                join source_article sa on sa.id = ss.source_article_id
                where sf.outcome <> 'ROBOTS_DISALLOW' order by sa.id"""):
            if (only is None or row['story_id'] in only) and row['id'] not in seen_pages:
                seen_pages.add(row['id'])
                print(name_of(row['id']), row['url'])
        return 0
    pages = argv[3]
    context = '--context' in argv
    total = collections.Counter()
    report = []
    for story in db.execute("select * from story order by published_at, id"):
        if only is not None and story['id'] not in only:
            continue
        seen_text, data_text, read_by_writer, read_here, missing, dates = [], [], 0, 0, [], []
        # A page fetched again for a re-write has two fetches on record, and is still one page: the fetch that
        # gave the writer text is the one that counts.
        for a in db.execute("""select sa.id, sa.title, sa.outlet_domain, coalesce(sa.published_at, sa.fetched_at) as at,
                (select sf.outcome from source_fetch sf where sf.article_id = sa.id
                 order by sf.outcome = 'TEXT' desc, sf.outcome <> 'ROBOTS_DISALLOW' desc limit 1) as outcome
                from story_source ss join source_article sa on sa.id = ss.source_article_id
                where ss.story_id = ?""", (story['id'],)):
            seen_text.append(a['title'] or '')
            # Only a source that was put to the writer has a fetch on record, and its date went with it.
            if a['outcome'] is not None:
                dates.append((a['at'] or '')[:10])
            if a['outcome'] is None or a['outcome'] == 'ROBOTS_DISALLOW':
                continue
            wrote_from = a['outcome'] == 'TEXT'
            read_by_writer += wrote_from
            path = os.path.join(pages, name_of(a['id']) + '.html')
            visible, words, data = page_texts(open(path, encoding='utf-8', errors='replace').read()) if os.path.exists(path) else ('', 0, '')
            if words >= MIN_WORDS:
                seen_text.append(visible)
                data_text.append(data)
                read_here += wrote_from
            elif wrote_from:
                missing.append(a['outlet_domain'])
        hay, hay_data, hay_dates = norm(' \n '.join(seen_text)), norm(' \n '.join(data_text)), ' '.join(dates)
        seen, lines = set(), []
        for field, text in story_texts(db, story):
            for token in tokens(text):
                # A day of the month and a figure of the same value are two things to find: the one may stand in a
                # source's date, the other only in what a page says.
                key = (token[0], token[1], token[2] in ('date', 'year'))
                if key in seen:
                    continue
                seen.add(key)
                total['numbers'] += 1
                verdict = found(token, hay)
                if verdict is not True and token[2] in ('date', 'year') and found(token, hay_dates) is True:
                    verdict = True
                    total["of them in a source's date"] += 1
                label = None
                if verdict is True:
                    total['found'] += 1
                    if context and not beside(token, hay):
                        label = 'context'
                        total['found, to read in context'] += 1
                else:
                    # A short bare number in a page's data proves nothing: scripts are full of them.
                    in_data = found(token, hay_data) is True and bool(token[1] or '.' in token[0] or len(token[0]) >= 3)
                    if in_data:
                        label = 'embedded'
                    elif missing:
                        label = 'not checkable'
                    else:
                        label = 'NOT FOUND' if verdict is False else 'NOT FOUND beside its scale'
                    total[label] += 1
                if label:
                    lines.append(f"    {label:13} {token[2]:6} {token[0]}{' ' + token[1] if token[1] else ''} [{field}] …{token[3]}…")
        total['stories'] += 1
        total['pages the writer read'] += read_by_writer
        total['of them read here'] += read_here
        if any('NOT FOUND' in line for line in lines):
            total['stories with a number not found'] += 1
        if any('not checkable' in line for line in lines):
            total['stories with a number not checkable here'] += 1
        if lines:
            report.append(f"\n{story['id'][3:11]} {story['published_at'][5:16]} {story['prompt'][-2:]} | {story['headline'][:88]}"
                          f" | pages read here {read_here} of {read_by_writer}"
                          + (f", not read here: {', '.join(missing)}" if missing else ''))
            report.extend(lines)
    print('\n'.join(report))
    print('\n' + ' | '.join(f"{k}: {v}" for k, v in total.items()))
    not_found = total['NOT FOUND'] + total['NOT FOUND beside its scale']
    print(f"VERDICT: {total['numbers']} numbers in {total['stories']} stories; {not_found} not found, "
          f"{total['not checkable']} not checkable here, {total['embedded']} only in a page's own data.")
    return 1 if not_found else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv))
