"""用 uiautomator dump 做「按文本找控件并点」的小工具（不依赖坐标写死）。

用法：
    python tools/ui-probe.py list                 # 列出有文本/描述的节点与 bounds
    python tools/ui-probe.py tap "全部源"          # 点第一个文本/描述包含该串的节点
    python tools/ui-probe.py tap-exact "E-Hentai" # 精确匹配
    python tools/ui-probe.py dump                 # 只 dump 不点

串口默认 emulator-5560，可用 --serial 覆盖。文本包含匹配时优先选可点击的祖先节点。
"""

import argparse
import os
import re
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET

ADB = r"D:\dev\android-toolchain\sdk\platform-tools\adb.exe"


def run(serial, *args):
    return subprocess.run([ADB, "-s", serial, *args], capture_output=True, text=True, encoding="utf-8", errors="replace")


def dump(serial):
    run(serial, "shell", "uiautomator", "dump", "/sdcard/ui-probe.xml")
    path = os.path.join(tempfile.gettempdir(), "ui-probe.xml")
    run(serial, "pull", "/sdcard/ui-probe.xml", path)
    return ET.parse(path).getroot()


def center(bounds):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds or "")
    if not m:
        return None
    x1, y1, x2, y2 = map(int, m.groups())
    return (x1 + x2) // 2, (y1 + y2) // 2


def clickable_self(node):
    return node.get("clickable") == "true" or node.get("long-clickable") == "true"


def find(root, needle, exact=False):
    """返回 (node, hit)；hit 是可点击祖先或自己。"""
    parents = {child: parent for parent in root.iter() for child in parent}

    def match(node):
        for key in ("text", "content-desc"):
            value = node.get(key) or ""
            if (value == needle) if exact else (needle in value):
                return True
        return False

    for node in root.iter("node"):
        if not match(node):
            continue
        hit = node
        cur = node
        while cur is not None and not clickable_self(cur):
            cur = parents.get(cur)
        if cur is not None:
            hit = cur
        return node, hit
    return None, None


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("action", choices=["list", "tap", "tap-exact", "dump", "wait"])
    parser.add_argument("needle", nargs="?", default="")
    parser.add_argument("--serial", default="emulator-5560")
    parser.add_argument("--timeout", type=float, default=15.0)
    args = parser.parse_args()

    if args.action == "list":
        root = dump(args.serial)
        for node in root.iter("node"):
            text = node.get("text") or ""
            desc = node.get("content-desc") or ""
            if text or desc:
                print(f"{text!r:28} {desc!r:22} {node.get('bounds')} clickable={node.get('clickable')}")
        return 0

    if args.action == "dump":
        root = dump(args.serial)
        print(ET.tostring(root, encoding="unicode")[:2000])
        return 0

    import time

    deadline = time.time() + args.timeout
    while True:
        root = dump(args.serial)
        node, hit = find(root, args.needle, exact=args.action == "tap-exact")
        if hit is not None:
            pos = center(hit.get("bounds"))
            if pos:
                print(f"tap {args.needle!r} -> {pos} bounds={hit.get('bounds')} text={node.get('text')!r}")
                run(args.serial, "shell", "input", "tap", str(pos[0]), str(pos[1]))
                return 0
        if time.time() > deadline:
            print(f"not found: {args.needle!r}")
            return 1
        time.sleep(1)


if __name__ == "__main__":
    sys.exit(main())
