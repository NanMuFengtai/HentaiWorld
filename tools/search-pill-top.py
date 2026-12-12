#!/usr/bin/env python3
"""量「首页搜索胶囊顶边」：找一整行连续的胶囊底色，而不是第一行非背景像素。

为什么不用「第一行非背景」：顶栏本身有一层很浅的底色（比内容区略偏粉），
那一条会被误判成胶囊上沿（E 站页实测报 40px，实际胶囊在 63px）。

做法：
  1) 取左边缘 (5, 100) 作为「顶栏底色」参考（那里永远在胶囊左边、不在胶囊里）；
  2) 从上往下逐行扫，找第一行「有 >= 600 个连续像素与顶栏底色明显不同」的；
     胶囊是一整条圆角矩形，宽度接近满屏，所以这一行一定是胶囊的上沿。

用法：search-pill-top.py <截图.png> [--min-run 600] [--tol 8]
输出：PILL_TOP=<y> 或 NONE
"""
import sys
from collections import Counter

from PIL import Image


def bg_color(img):
    small = img.resize((img.width // 4 or 1, img.height // 4 or 1))
    return Counter(list(small.convert("RGB").getdata())).most_common(1)[0][0]


def dist(a, b):
    return abs(a[0] - b[0]) + abs(a[1] - b[1]) + abs(a[2] - b[2])


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    png = sys.argv[1]
    min_run, tol = 600, 8
    for i, a in enumerate(sys.argv):
        if a == "--min-run":
            min_run = int(sys.argv[i + 1])
        if a == "--tol":
            tol = int(sys.argv[i + 1])

    img = Image.open(png).convert("RGB")
    px = img.load()
    bar_bg = px[5, min(100, img.height - 1)]

    for y in range(40, min(400, img.height)):
        run = best = 0
        for x in range(0, img.width, 2):
            if dist(px[x, y], bar_bg) > tol:
                run += 1
                best = max(best, run)
            else:
                run = 0
        # 每 2px 取一点，所以候选长度要换算
        if best * 2 >= min_run:
            print("BAR_BG=%02x%02x%02x" % bar_bg)
            print("RUN=%d" % (best * 2))
            print("PILL_TOP=%d" % y)
            return 0
    print("PILL_TOP=NONE")
    return 1


if __name__ == "__main__":
    sys.exit(main())
