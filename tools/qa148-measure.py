import sys, re
import xml.etree.ElementTree as ET

# 用法: python qa148-measure.py <dump.xml> <home|search>
# 输出: KEY=VALUE 行，供 bash 解析
path, mode = sys.argv[1], sys.argv[2]
root = ET.parse(path).getroot()

def bounds(n):
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None

pill = None
edit = None
for n in root.iter('node'):
    b = bounds(n)
    if not b:
        continue
    x1, y1, x2, y2 = b
    cls = n.get('class') or ''
    if cls.endswith('EditText') and edit is None:
        edit = (x1, y1, x2, y2, n.get('text') or '')
    if (n.get('clickable') == 'true' and (x2 - x1) >= 900
            and 50 <= (y2 - y1) <= 260 and y1 < 400 and pill is None):
        pill = (x1, y1, x2, y2)

if mode == 'search':
    if edit:
        x1, y1, x2, y2, t = edit
        print(f"EDIT_TOP={y1}")
        print(f"EDIT_BOT={y2}")
        print(f"EDIT_LEFT={x1}")
        print(f"EDIT_RIGHT={x2}")
        print(f"EDIT_TEXT={t}")
    else:
        print("EDIT_TOP=NONE")
else:
    if pill:
        x1, y1, x2, y2 = pill
        print(f"PILL_TOP={y1}")
        print(f"PILL_BOT={y2}")
        print(f"PILL_LEFT={x1}")
        print(f"PILL_RIGHT={x2}")
    else:
        print("PILL_TOP=NONE")
