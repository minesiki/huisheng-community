# -*- coding: utf-8 -*-
"""跨文档一致性核验（人物关注 + 热搜改真实计数之后）。

检查：
  1) 02 用例清单是否恰好 UC01–UC86，无缺失无重复
  2) 各计数表的算术是否自洽（参与者 86 / 模块 86 / 接口分节 86 / 核心+一般 86）
  3) 关键计数是否跨文档一致（86 用例 / 86 接口 / 18 张表 / 103 项）
  4) 建表脚本是否真有 18 张表、且 tb_hot_search 确实已移除
  5) 是否残留过期计数（列出位置供人工判断）

用法：
    python check-docs.py
完全一致时退出码 0，否则 1（便于接入 CI）。
"""
import re
import sys
from pathlib import Path
from collections import Counter

ROOT = Path(__file__).resolve().parent.parent
EXPECT_UC = 86
EXPECT_TABLES = 18
ok = True


def fail(msg):
    global ok
    ok = False
    print("  ✗ " + msg)


def good(msg):
    print("  ✓ " + msg)


def read(name):
    p = ROOT / name
    if not p.exists():
        print(f"  ✗ 找不到文档 {p}")
        sys.exit(1)
    return p.read_text(encoding="utf-8")


print("=" * 74)
print("1. 02 用例清单完整性")
print("=" * 74)
d02 = read("02-用例清单与用例规约.md")
sec4 = d02.split("## 4. 用例清单")[1].split("## 5.")[0]
# ⭐ 高亮行的编号是加粗的（| **UC20** |），正则需要容忍 **
listed = re.findall(r"^\|\s*\*{0,2}(UC\d{2})\*{0,2}\s*\|", sec4, re.M)
c = Counter(listed)
expected = {f"UC{i:02d}" for i in range(1, EXPECT_UC + 1)}
missing = sorted(expected - set(c))
dup = sorted(k for k, v in c.items() if v > 1)
print(f"  §4 清单条数 = {len(listed)}，去重 = {len(c)}")
if missing:
    fail(f"缺失用例: {missing}")
else:
    good(f"UC01–UC{EXPECT_UC:02d} 全部在 §4 清单中")
if dup:
    fail(f"重复用例: {dup}")
else:
    good("无重复用例")

print()
print("=" * 74)
print("2. 各计数表算术自洽")
print("=" * 74)

# 2.1 参与者表（列：参与者 | 用例编号区间 | 数量 | 占比）
parts = {}
for name in ("游客", "普通用户", "吧主", "管理员"):
    mm = re.search(r"^\|\s*" + name + r"\s*\|[^|\n]*\|\s*(\d+)\s*\|", d02, re.M)
    if mm:
        parts[name] = int(mm.group(1))
if len(parts) == 4:
    total = sum(parts.values())
    print(f"  按参与者: {[parts[k] for k in ('游客','普通用户','吧主','管理员')]} 合计 = {total}")
    if total == EXPECT_UC:
        good(f"参与者分配合计 {EXPECT_UC}")
    else:
        fail(f"参与者分配合计 {total} ≠ {EXPECT_UC}")
else:
    fail(f"未能解析参与者计数表（解析到 {list(parts)}）")

# 2.2 模块表
sec11 = d02.split("### 1.1 用例分布")[1].split("### 1.2")[0]
mods = re.findall(r"^\|\s*M\d[^|]*\|\s*(\d+)\s*\|", sec11, re.M)
if mods:
    nums = [int(x) for x in mods]
    print(f"  按模块:   {nums} 合计 = {sum(nums)}")
    if sum(nums) == EXPECT_UC:
        good(f"模块划分合计 {EXPECT_UC}")
    else:
        fail(f"模块划分合计 {sum(nums)} ≠ {EXPECT_UC}")
else:
    fail("未能解析模块计数表")

# 2.3 03 接口分节表
d03 = read("03-接口规范与接口清单.md")
sec20 = d03.split("### 2.0 分节数量与总数核对")[1].split("### 2.1")[0]
secs = re.findall(r"^\|\s*2\.\d\s*\|\s*[^|]*\|\s*(\d+)\s*\|", sec20, re.M)
if secs:
    nums = [int(x) for x in secs]
    expr = " + ".join(str(n) for n in nums)
    print(f"  接口分节: {nums}（{expr}）合计 = {sum(nums)}")
    if sum(nums) == EXPECT_UC:
        good(f"接口分节合计 {EXPECT_UC}")
    else:
        fail(f"接口分节合计 {sum(nums)} ≠ {EXPECT_UC}")
else:
    fail("未能解析 03 §2.0 分节表")

# 2.3b 03 各分节标题声明的条数 = 该节表格实际行数（抽查前几节）
for sec_no, title in (("2.1", "认证与用户"), ("2.2", "吧与成员"), ("2.3", "帖子与回复"),
                      ("2.4", "互动"), ("2.5", "通知")):
    mh = re.search(r"### " + re.escape(sec_no) + r"[^\n（]*（(\d+) 个）", d03)
    if not mh:
        continue
    body = d03.split("### " + sec_no)[1]
    nxt = re.search(r"\n### 2\.\d", body)
    if nxt:
        body = body[:nxt.start()]
    rows = len(re.findall(r"^\|\s*\*{0,2}(?:GET|POST|PUT|DELETE|PATCH)\*{0,2}\s*\|", body, re.M))
    declared = int(mh.group(1))
    if rows == declared:
        good(f"03 §{sec_no} 标题声明 {declared} = 表格实际 {rows} 行")
    else:
        fail(f"03 §{sec_no} 标题声明 {declared} ≠ 表格实际 {rows} 行")

# 2.4 02 核心 + 一般规约
sec5 = d02.split("## 5. 核心用例规约")[1].split("## 6.")[0]
core = re.findall(r"^### (UC\d{2})", sec5, re.M)
sec6 = d02.split("## 6. 一般用例规约")[1].split("## 7.")[0]
general = re.findall(r"^\|\s*\*{0,2}(UC\d{2})\*{0,2}\s*\|", sec6, re.M)
print(f"  核心规约 {len(core)} 个 + 一般规约 {len(general)} 个 = {len(core) + len(general)}")
if len(core) + len(general) == EXPECT_UC:
    good(f"核心 + 一般规约覆盖全部 {EXPECT_UC} 个用例且不重叠")
else:
    fail(f"核心 {len(core)} + 一般 {len(general)} = {len(core) + len(general)} ≠ {EXPECT_UC}")
overlap = set(core) & set(general)
if overlap:
    fail(f"核心与一般规约重叠: {sorted(overlap)}")
else:
    good("核心与一般规约无重叠")
m6 = re.search(r"## 6\. 一般用例规约（其余 (\d+) 个）", d02)
subs = [int(x) for x in re.findall(r"^### 6\.\d[^（]*（(\d+) 个", sec6, re.M)]
if m6 and subs:
    declared = int(m6.group(1))
    print(f"  §6 标题声明 {declared} 个，子节相加 {subs} = {sum(subs)}")
    if declared == sum(subs) == len(general):
        good("§6 标题数量 = 子节相加 = 实际条数")
    else:
        fail(f"§6 数量不一致：标题 {declared}、子节 {sum(subs)}、实际 {len(general)}")

print()
print("=" * 74)
print("3. 跨文档关键计数一致性")
print("=" * 74)
checks = [
    ("00-跨文档统一约定.md", r"业务用例 \*\*86 个\*\*", "00 计数口径 86 用例"),
    ("00-跨文档统一约定.md", r"总数为 \*\*103 项\*\*", "00 含技术项总数 103"),
    ("02-用例清单与用例规约.md", r"\| 业务用例总数 \| \*\*86 个\*\*", "02 用例总数 86"),
    ("02-用例清单与用例规约.md", r"UC01 – UC86 全覆盖", "02 模块表覆盖 UC01–UC86"),
    ("02-用例清单与用例规约.md", r"UC84", "02 含新用例 UC84"),
    ("02-用例清单与用例规约.md", r"UC86", "02 含新用例 UC86"),
    ("03-接口规范与接口清单.md", r"\*\*86 个 REST 接口 \+ 1 个 WebSocket 端点\*\*", "03 接口总数 86"),
    ("03-接口规范与接口清单.md", r"全部 \*\*86 个业务用例\*\*", "03 用例覆盖 86"),
    ("03-接口规范与接口清单.md", r"searchCount", "03 热搜字段为 searchCount"),
    ("03-接口规范与接口清单.md", r"/users/me/following", "03 含人物关注接口"),
    ("01-数据库设计.md", r"\| 表数量[^\n]*\| 18 张", "01 表数量 18"),
    ("01-数据库设计.md", r"tb_user_follow", "01 含 tb_user_follow"),
    ("01-数据库设计.md", r"tb_search_log", "01 含 tb_search_log"),
    ("05-开发实现指南.md", r"18 张表、索引", "05 引用 18 张表"),
    ("05-开发实现指南.md", r"86 个用例 \+ 规约", "05 引用 86 用例"),
    ("05-开发实现指南.md", r"86 个接口 \+ DTO", "05 引用 86 接口"),
    ("05-开发实现指南.md", r"86 个用例，建议打印", "05 开发顺序表标题为 86"),
]
for fname, pat, label in checks:
    if re.search(pat, read(fname)):
        good(label)
    else:
        fail(f"{label} —— 未在 {fname} 中匹配到")

print()
print("=" * 74)
print("4. 建表脚本与初始数据")
print("=" * 74)
sql = read("01-schema.sql")
tables = re.findall(r"^CREATE TABLE (\w+)", sql, re.M)
print(f"  01-schema.sql 中 CREATE TABLE 共 {len(tables)} 个")
if len(tables) == EXPECT_TABLES:
    good(f"建表脚本确为 {EXPECT_TABLES} 张表")
else:
    fail(f"建表脚本 {len(tables)} 张表 ≠ {EXPECT_TABLES}")
for t in ("tb_user_follow", "tb_search_log"):
    if t in tables:
        good(f"包含新表 {t}")
    else:
        fail(f"缺少 {t}")
if "tb_hot_search" in tables:
    fail("tb_hot_search 仍然存在——热搜已改真实计数，这张表应当已删除（避免冗余表）")
else:
    good("已移除失去意义的 tb_hot_search")
if re.search(r"共 18 张表", sql):
    good("脚本注释已更新为「共 18 张表」")
else:
    fail("脚本注释仍写着旧表数")

data = read("01-data.sql")
for pat, label in ((r"INSERT INTO tb_search_log", "01-data.sql 含热搜演示搜索记录"),
                   (r"INSERT INTO tb_user", "01-data.sql 含演示账号"),
                   (r"INSERT INTO tb_post", "01-data.sql 含演示帖子")):
    if re.search(pat, data):
        good(label)
    else:
        fail(f"{label} —— 缺失，全新数据库将无法演示")
if re.search(r"tb_hot_search", data):
    fail("01-data.sql 仍在给已删除的 tb_hot_search 灌数据")
else:
    good("01-data.sql 未再引用 tb_hot_search")

print()
print("=" * 74)
print("5. 残留过期计数扫描（需人工判断是否为历史记录）")
print("=" * 74)
stale = re.compile(r"(83 个(?:业务)?用例|83 个接口|83 REST|17 张表|16 张表|100 项|tb_hot_search|heat)")
found = 0
for f in ["00-跨文档统一约定.md", "01-数据库设计.md", "02-用例清单与用例规约.md",
          "03-接口规范与接口清单.md", "04-评审回复.md", "05-开发实现指南.md"]:
    for i, line in enumerate(read(f).splitlines(), 1):
        if stale.search(line):
            found += 1
            tag = ""
            if re.search(r"\|\s*v1\.\d\s*\|", line):
                tag = "  ← 变更记录（历史值，正常）"
            elif "不重新编号" in line or "不重编" in line:
                tag = "  ← 说明为何追加编号（正常）"
            elif f == "04-评审回复.md":
                tag = "  ← 04 为历史存档（已在文首声明）"
            print(f"  {f}:{i}{tag}")
            print(f"      {line.strip()[:110]}")
if found == 0:
    print("  未发现任何旧计数残留 ✓")
else:
    print("  （以上若均有标注即属正常；无标注的需人工确认）")

print()
print("=" * 74)
print("结论：" + ("全部一致性检查通过" if ok else "存在不一致，见上面的 ✗"))
print("=" * 74)
sys.exit(0 if ok else 1)
