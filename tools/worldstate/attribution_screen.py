#!/usr/bin/env python3
"""A screen for sentences that say who said something: does the source have that speaker say it?

§9.8's checks ground a draft's numbers and names. None of them reads who said what, so a sentence can pass
with every name and number in the sources and still be false: on 2026-12-27 production published "Minister A
told parliament that B began a hunger strike", made of the head of one source sentence and the body of
another, sixteen paragraphs apart. This screen finds such sentences for reading by hand. It is not a verdict.

    attribution_screen.py <state.db> <pages dir> <how many of the newest stories> [prompt]

For each live story (the newest first; with [prompt], only those written under it, e.g. prompt.story.v8) it
fetches up to six of the pages the engine read, one an outlet, once each, into <pages dir>. For each sentence
of the deck and summary that has a name before a verb of saying (or after "according to"), it takes the page
sentences that hold the speaker's last name, each with its neighbours, and measures how many of the sentence's
other words stand there. Under half, the sentence is printed with the passage beside the name, and with how
much of it stands anywhere in the pages at all: high there and low beside the name is the shape of the fault.

Expect false alarms: a place taken for a speaker, a summary of a list, a spokesman the source names otherwise.
On its first use (25 stories, 73 such sentences) it put up five, and one was the fault.

Keep <pages dir> out of the repository and delete it afterwards: full article text is never stored (F-02).
Only pages the engine itself fetched are asked for, and a page that refuses the fetch is left alone.
Run it with `python3 -I`: the pages are other people's data.
"""
import sqlite3, re, html, sys, os, subprocess, hashlib, shutil
db=sqlite3.connect(f'file:{sys.argv[1]}?mode=ro', uri=True); out=sys.argv[2]; limit=int(sys.argv[3]); only=sys.argv[4] if len(sys.argv)>4 else None
UA="Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36"
ABBR=r'\b(Dec|Jan|Feb|Mar|Apr|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Mr|Mrs|Ms|Dr|Gen|Col|Lt|St|Rs|No|Inc|Ltd|Co|vs|U\.S|U\.K|U\.N)\.'
def paras(p):
    t=open(p, encoding='utf-8', errors='replace').read()
    t=re.sub(r'(?is)<(script|style|noscript)[^>]*>.*?</\1>', ' ', t)
    ps=[re.sub(r'\s+',' ',html.unescape(re.sub(r'(?s)<[^>]+>',' ',m))).strip() for m in re.findall(r'(?is)<p[\s>].*?</p>', t)]
    return [x for x in ps if len(x.split())>=6]
def sents(t):
    t=re.sub(ABBR, lambda m: m.group(0).replace('.', '\x00'), t)
    return [s.replace('\x00','.').strip() for s in re.split(r'(?<=[.!?”"])\s+(?=[A-Z0-9“"])', t) if len(s.strip())>20]
STOP=set('that this with from have been were will would their there which about after before while when where than then also into over under more most some such said says told they them these those what because between during against other others another'.split())
def toks(s): return set(w for w in (x.lower().replace('’',"'").removesuffix("'s") for x in re.findall(r"[A-Za-z][A-Za-z'’-]{3,}|\d[\d,.]*\d|\d", s)) if w not in STOP)
VERB=r"(said|says|told|announced|called|warned|stated|urged|claimed|reported|added|wrote|posted|confirmed|described|accused|ordered|declared|attributed|rejected|condemned|criticised|criticized)"
def speakers(sen):
    found=[]
    for m in re.finditer(r'\b'+VERB+r'\b', sen):
        before=sen[:m.start()].split()[-7:]
        proper=[re.sub(r"[^A-Za-z-]", '', w.replace("’s",'').replace("'s",'')) for w in before if re.match(r"[A-Z][a-z]", w)]
        proper=[p for p in proper if len(p)>2 and p not in ('The','A','An','In','On','At','It','He','She','They','But','And')]
        if proper: found.append((m.group(1), proper))
    for m in re.finditer(r'according to ((?:[a-z]+ ){0,3}(?:[A-Z][\w’\'-]+ ?){1,5})', sen):
        proper=[re.sub(r"[^A-Za-z-]", '', w.replace("’s",'').replace("'s",'')) for w in m.group(1).split() if re.match(r"[A-Z][a-z]", w)]
        if proper: found.append(('according to', proper))
    return found
q="SELECT id, substr(published_at,1,16), prompt, model, headline, deck, summary FROM story WHERE status='LIVE' AND NOT EXISTS (SELECT 1 FROM story_fold f WHERE f.folded_id=story.id) "+("AND prompt=? " if only else "")+"ORDER BY published_at DESC LIMIT ?"
rows=db.execute(q, ((only, limit) if only else (limit,))).fetchall()
tot=dict(stories=0, sentences=0, attributed=0, flagged=0, fetched=0, refused=0)
for sid, at, prompt, model, head, deck, summ in rows:
    d=os.path.join(out, sid[-8:]); os.makedirs(d, exist_ok=True)
    srcs=db.execute("SELECT a.url, a.outlet_domain, a.tier FROM story_source s JOIN source_article a ON a.id=s.source_article_id LEFT JOIN source_fetch f ON f.article_id=a.id WHERE s.story_id=? AND COALESCE(f.outcome,'')='TEXT' ORDER BY CASE a.tier WHEN 'PRIMARY' THEN 0 WHEN 'TIER_1' THEN 1 WHEN 'TIER_2' THEN 2 ELSE 3 END, f.words DESC", (sid,)).fetchall()
    S=[]; outlets=[]
    for url, outlet, tier in srcs:
        if len(outlets)>=6: break
        if outlet in outlets: continue
        p=os.path.join(d, hashlib.sha1(url.encode()).hexdigest()[:10]+'.html')
        if not os.path.exists(p):
            r=subprocess.run(['curl','-sS','-L','--max-time','40','-A',UA,'-o',p,'-w','%{http_code}',url], capture_output=True, text=True)
            if r.stdout.strip()!='200':
                if os.path.exists(p): os.remove(p)
                tot['refused']+=1; continue
            tot['fetched']+=1
        ps=paras(p)
        if not ps: continue
        outlets.append(outlet)
        for para in ps: S.extend((outlet, s) for s in sents(para))
    tot['stories']+=1; lines=[]
    for sen in sents(deck)+sents(summ):
        tot['sentences']+=1
        sp=speakers(sen)
        if not sp: continue
        tot['attributed']+=1
        for verb, proper in sp:
            surname=proper[-1].lower(); R=toks(sen)-set(x.lower() for x in proper)
            cand=[i for i,(o,s) in enumerate(S) if surname in s.lower()]
            if not cand or not R: continue
            best=(0.0,'')
            for i in cand:
                w=' '.join(s for o,s in S[max(0,i-1):i+2]); ov=len(R & toks(w))/len(R)
                if ov>best[0]: best=(ov, w)
            anywhere=max((len(R & toks(' '.join(s for o,s in S[i:i+2])))/len(R) for i in range(len(S))), default=0)
            if best[0] < 0.5:
                tot['flagged']+=1
                lines.append(f'   beside "{proper[-1]}" {best[0]:.2f}, best anywhere {anywhere:.2f} | {sen}\n        beside the name: {best[1][:420]}')
                break
    print(f'{at} {prompt[-3:]} {len(outlets)} pages | {head[:90]}' + ('' if lines else ' | nothing to read'))
    for l in lines: print(l)
print(tot)
