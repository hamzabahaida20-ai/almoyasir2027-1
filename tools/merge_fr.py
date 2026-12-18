#!/usr/bin/env python3
"""يدمج نصاً فرنسياً (ملف .txt) في حزمة قانون JSON موجودة، فيُضاف لكل مادة الحقل "fr".

الاستعمال:
    python3 tools/merge_fr.py app/src/main/assets/laws/25-public-procurement-decree.json french.txt \
        --title-fr "Décret relatif aux marchés publics"

صيغة الملف الفرنسي: كل مادة تبدأ بسطر يبدأ بـ «Article N» (أو «Article 1er» أو «Article 5 bis»)،
وما بعده حتى «Article» التالي هو نص المادة. اختيارياً: سطر «## عنوان الباب» يضبط عنوان الباب (frHeading)
للمواد التي تليه. لا تُمسّ النصوص العربية. يطبع التقرير: المواد المدمجة وغير المطابقة.
"""
import argparse, json, re, sys

ART = re.compile(r'^\s*Article\s+(\d+|premier)\s*(?:er|ère|ᵉʳ)?\s*(bis|ter|quater)?\s*[:.\-–—]?\s*(.*)$', re.I)
SUFFIX = {'bis': 'مكرر', 'ter': 'مكرر ثلاث مرات', 'quater': 'مكرر أربع مرات'}

def parse_fr(path):
    arts, cur, heading = {}, None, ''
    for raw in open(path, encoding='utf-8'):
        line = raw.rstrip('\n')
        if line.startswith('## '):
            heading = line[3:].strip(); continue
        m = ART.match(line)
        if m:
            num = ('1' if m.group(1).lower() == 'premier' else m.group(1)) + ((' ' + SUFFIX[m.group(2).lower()]) if m.group(2) else '')
            cur = {'n': num, 'heading': heading, 'lines': []}
            if m.group(3).strip(): cur['lines'].append(m.group(3).strip())
            arts[num] = cur
        elif cur is not None and line.strip():
            cur['lines'].append(line.strip())
    return arts

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('pack'); ap.add_argument('french_txt')
    ap.add_argument('--title-fr', default='')
    ap.add_argument('--out', default='')
    a = ap.parse_args()
    pack = json.load(open(a.pack, encoding='utf-8'))
    fr = parse_fr(a.french_txt)
    merged, missing = 0, []
    for art in pack['articles']:
        key = str(art['n']).strip()
        f = fr.pop(key, None)
        if f and f['lines']:
            art['fr'] = '\n'.join(f['lines']).strip()
            if f['heading']: art['frHeading'] = f['heading']
            merged += 1
        else:
            missing.append(key)
    if a.title_fr: pack['law']['titleFr'] = a.title_fr
    out = a.out or a.pack
    json.dump(pack, open(out, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    print(f'تم دمج {merged} مادة من أصل {len(pack["articles"])}.')
    if missing: print('مواد عربية بلا مقابل فرنسي:', ', '.join(missing[:40]), '…' if len(missing) > 40 else '')
    if fr: print('مواد فرنسية بلا مقابل عربي:', ', '.join(list(fr)[:40]))

if __name__ == '__main__':
    sys.exit(main())
