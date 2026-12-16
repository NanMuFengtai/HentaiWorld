#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""分类页数据源实测探针（2026-12-16）。

探三件不用账号/一次登录就够的事：
  jm        禁漫：c=<code> 分类筛选各值是否有效、search_query 是否可用
  nhentai   /api/v2/tags/tag 标签目录、language:/标签搜索是否生效
  htmanga   绅士漫画：albums-index-cate-<id>.html 哪些分类 id 有效

用法：python tools/category-probe.py [jm|nhentai|htmanga|all]
禁漫账号沿用 tools/jm-chain-probe.py 那份（D:/dev/credentials/hentaiworld-accounts.txt），不打印密码。
"""
import base64
import hashlib
import http.cookiejar
import json
import os
import re
import sys
import time
import urllib.parse
import urllib.request

from Crypto.Cipher import AES

SECRET = "185Hcomic3PAPP7R"
VERSION = "2.1.13"
HOSTS = ["www.cdnhjk.net", "www.cdngwc.cc", "www.cdngwc.net", "www.cdngwc.club"]
UA = (
    "Mozilla/5.0 (Linux; Android 9; V1938CT Build/PQ3A.190705.11211812; wv) "
    "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/91.0.4472.114 Safari/537.36"
)
ACCOUNTS = os.environ.get("HW_ACCOUNTS", r"D:/dev/credentials/hentaiworld-accounts.txt")


def md5(text):
    return hashlib.md5(text.encode()).hexdigest()


def decrypt(data, ts):
    key = md5(f"{ts}{SECRET}").encode()
    cipher = AES.new(key, AES.MODE_ECB)
    plain = cipher.decrypt(base64.b64decode(data))
    pad = plain[-1] if isinstance(plain[-1], int) else ord(plain[-1])
    return plain[: len(plain) - min(pad, 32)].decode("utf-8", "ignore")


def _opener():
    jar = http.cookiejar.CookieJar()
    return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))


jm_opener = _opener()


def jm_request(path, params=None, form=None):
    query = ("?" + urllib.parse.urlencode(params)) if params else ""
    last = None
    for host in HOSTS:
        ts = int(time.time())
        headers = {
            "User-Agent": UA,
            "token": md5(f"{ts}{SECRET}"),
            "tokenparam": f"{ts},{VERSION}",
            "Accept": "application/json",
        }
        url = f"https://{host}{path}{query}"
        try:
            data = urllib.parse.urlencode(form).encode() if form else None
            req = urllib.request.Request(url, headers=headers, data=data)
            env = json.loads(jm_opener.open(req, timeout=20).read().decode("utf-8", "ignore"))
            if not isinstance(env.get("data"), str):
                return env
            return json.loads(decrypt(env["data"], ts))
        except Exception as exc:  # noqa: BLE001
            last = exc
    raise last


def jm_creds():
    user = pwd = None
    section = None
    try:
        with open(ACCOUNTS, encoding="utf-8") as f:
            for line in f:
                line = line.strip()
                if line.startswith("["):
                    section = line
                    continue
                if section and ("禁漫" in section or "JM" in section):
                    if line.startswith("username"):
                        user = line.split("=", 1)[1].strip()
                    elif line.startswith("password"):
                        pwd = line.split("=", 1)[1].strip()
    except OSError:
        pass
    return user, pwd


def probe_jm():
    print("== JM 分类筛选（c 值）")
    user, pwd = jm_creds()
    if user and pwd:
        try:
            info = jm_request("/login", form={"username": user, "password": pwd})
            print(f"  登录 uid={info.get('uid')}")
        except Exception as exc:  # noqa: BLE001
            print(f"  登录失败（继续匿名）: {exc}")
    codes = [
        ("", "全部"),
        ("0", "最新A漫"),
        ("doujin", "同人"),
        ("single", "单本"),
        ("short", "短篇"),
        ("another", "其他类"),
        ("hanman", "韩漫"),
        ("meiman", "美漫"),
        ("another_cosplay", "Cosplay"),
        ("3D", "3D"),
        ("禁漫漢化組", "禁漫漢化組(分类)"),
    ]
    for code, label in codes:
        params = {"page": "1", "order": "", "o": "mr"}
        if code:
            params["c"] = code
        try:
            page = jm_request("/categories/filter", params)
            items = (page.get("content") or [])[:2]
            titles = " | ".join((it.get("name") or "")[:16] for it in items)
            print(f"  c={code!r:<18} ({label}) total={page.get('total')}  -> {titles}")
        except Exception as exc:  # noqa: BLE001
            print(f"  c={code!r:<18} ({label}) 失败: {exc}")
    print("== JM 搜索关键词（Pica 的 search 类标签）")
    for kw in ["巨乳", "純愛", "NTR", "女僕", "足交", "站長推薦", "無修正", "禁漫漢化組"]:
        params = {"page": "1", "search_query": "*" + kw + "*" if len(kw) == 1 else kw, "o": "mr"}
        try:
            page = jm_request("/search", params)
            items = (page.get("content") or [])[:2]
            titles = " | ".join((it.get("name") or "")[:16] for it in items)
            print(f"  q={kw:<8} total={page.get('total')}  -> {titles}")
        except Exception as exc:  # noqa: BLE001
            print(f"  q={kw:<8} 失败: {exc}")


JM_PICA_SEARCH_GROUPS = {
    "主題A漫": ["無修正", "劇情向", "青年漫", "校服", "純愛", "人妻", "教師", "百合", "Yaoi", "性轉", "NTR",
             "女裝", "癡女", "全彩", "女性向", "完結", "禁漫漢化組"],
    "角色扮演": ["御姐", "熟女", "巨乳", "貧乳", "女性支配", "教師", "女僕", "護士", "泳裝", "眼鏡", "連褲襪",
             "其他制服", "兔女郎"],
    "特殊PLAY": ["群交", "足交", "束縛", "肛交", "阿黑顏", "藥物", "扶他", "調教", "野外露出", "催眠", "自慰",
             "觸手", "獸交", "亞人", "怪物女孩", "皮物", "ryona", "騎大車"],
    "其它": ["CG", "重口", "獵奇", "非H", "血腥暴力", "站長推薦"],
}


def probe_jm_keywords():
    print("== JM Pica 全部 search 类标签逐条 total")
    user, pwd = jm_creds()
    if user and pwd:
        try:
            jm_request("/login", form={"username": user, "password": pwd})
        except Exception as exc:  # noqa: BLE001
            print(f"  登录失败（继续匿名）: {exc}")
    for group, words in JM_PICA_SEARCH_GROUPS.items():
        zeros = []
        for kw in dict.fromkeys(words):
            params = {"page": "1", "search_query": kw, "o": "mr"}
            try:
                page = jm_request("/search", params)
                total = page.get("total")
                if not total:
                    zeros.append(kw)
                print(f"  [{group}] {kw:<8} total={total}")
            except Exception as exc:  # noqa: BLE001
                print(f"  [{group}] {kw:<8} 失败: {exc}")
        print(f"  -> {group}: 0 条的词 = {zeros or '无'}")


def http_get(url, headers=None, timeout=25):
    req = urllib.request.Request(url, headers=headers or {"User-Agent": "Mozilla/5.0"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.getcode(), r.read().decode("utf-8", "replace")


def probe_nhentai():
    print("== nhentai /api/v2/tags/tag?page=1&per_page=100")
    try:
        code, text = http_get(
            "https://nhentai.net/api/v2/tags/tag?page=1&per_page=100",
            {"User-Agent": "Mozilla/5.0", "Accept": "application/json"},
        )
        data = json.loads(text)
        result = data.get("result") or []
        print(f"  HTTP {code} 返回 {len(result)} 个标签, num_pages={data.get('num_pages')} per_page={data.get('per_page')}")
        for t in result[:6]:
            print(f"    id={t.get('id')} name={t.get('name')!r} type={t.get('type')!r} count={t.get('count')}")
    except Exception as exc:  # noqa: BLE001
        print(f"  失败: {exc}")

    print("== nhentai 搜索：language 与标签")
    for query in ["language:chinese", '"big breasts"', 'big breasts', '"big breasts" language:chinese']:
        try:
            url = "https://nhentai.net/api/v2/search?" + urllib.parse.urlencode(
                {"query": query, "sort": "date", "page": 1}
            )
            code, text = http_get(url, {"User-Agent": "Mozilla/5.0", "Accept": "application/json"})
            data = json.loads(text)
            items = data.get("result") or []
            print(f"  query={query!r:<36} total={data.get('total')} first={[x.get('id') for x in items[:2]]}")
        except Exception as exc:  # noqa: BLE001
            print(f"  query={query!r:<36} 失败: {exc}")


HTMANGA_IDS = [
    (5, "同人志"), (1, "同人志-汉化"), (12, "同人志-日语"), (16, "同人志-English"),
    (2, "同人志-CG画集"), (22, "同人志-3D漫画"), (3, "同人志-Cosplay"),
    (6, "单行本"), (9, "单行本-汉化"), (13, "单行本-日语"), (17, "单行本-English"),
    (7, "杂志&短篇"), (10, "杂志&短篇-汉化"), (14, "杂志&短篇-日语"), (18, "杂志&短篇-English"),
    (19, "韩漫"), (20, "韩漫-汉化"), (21, "韩漫-其它"),
    (37, "AI圖集(我方列表)"),
]


def probe_htmanga():
    print("== 绅士漫画 albums-index-cate-<id>.html")
    base = "https://www.wnacg.com"
    for cid, label in HTMANGA_IDS:
        url = f"{base}/albums-index-cate-{cid}.html"
        last = None
        code = html = None
        for _ in range(4):
            try:
                code, html = http_get(url)
                last = None
                break
            except Exception as exc:  # noqa: BLE001
                last = exc
                time.sleep(1.5)
        try:
            if last is not None:
                raise last
            title = re.search(r"<title>([^<]*)</title>", html)
            # 列表里每条会有 /photos-index-aid- 或 albums 计数
            n_aid = len(re.findall(r"aid-\d+", html))
            print(f"  cate={cid:<3} {label:<16} HTTP {code} len={len(html)} aidLinks={n_aid} title={title.group(1).strip()[:40] if title else '-'}")
        except Exception as exc:  # noqa: BLE001
            print(f"  cate={cid:<3} {label:<16} 失败: {exc}")


def main():
    what = sys.argv[1] if len(sys.argv) > 1 else "all"
    if what in ("jm", "all"):
        probe_jm()
    if what == "jmkw":
        probe_jm_keywords()
    if what in ("nhentai", "all"):
        probe_nhentai()
    if what in ("htmanga", "all"):
        probe_htmanga()


if __name__ == "__main__":
    main()
