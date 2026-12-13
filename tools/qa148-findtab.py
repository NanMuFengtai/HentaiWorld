import sys, re
import xml.etree.ElementTree as ET

# 用法: python qa148-findtab.py <dump.xml> <tab文字>
# 找源标签条上的 tab（y 在 230..380），命中输出 "x y"（点中心），否则 NONE
path, name = sys.argv[1], sys.argv[2]
root = ET.parse(path).getroot()
for n in root.iter('node'):
    if (n.get('text') or '') != name:
        continue
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    if not (230 <= y1 <= 380):
        continue
    print(f"{(x1 + x2) // 2} {(y1 + y2) // 2}")
    sys.exit(0)
print("NONE")
