# -*- coding: utf-8 -*-
"""
接口完整性核对工具。

作用：把「运行中的应用实际暴露的路由」与「需求文档里承诺的接口清单」逐条比对，
      用于回答"文档写了 83 个接口，代码真的都实现了吗"。

用法（先启动后端，再运行）：
    python compare-api.py
    python compare-api.py --base http://127.0.0.1:8081 --docs ..
    端口默认从 application.yml 自动识别，也可用 --base 显式指定。

输出：
    文档清单数 / 实际路由数 / 缺失项 / 多余项 / 按 HTTP 方法统计
    完全一致时退出码 0，否则 1（便于接入 CI）
"""
import argparse
import json
import re
import sys
import urllib.request
from collections import Counter
from pathlib import Path


def load_expected(doc_path: Path):
    """从 docs/03 第 2 节的接口清单表格里提取 (方法, 规范化路径)"""
    text = doc_path.read_text(encoding="utf-8")
    if "## 2. 接口清单" not in text:
        sys.exit(f"✗ 在 {doc_path} 中找不到「## 2. 接口清单」章节")
    sec = text.split("## 2. 接口清单")[1].split("## 3.")[0]

    rows = re.findall(
        r"^\|\s*\*{0,2}(GET|POST|PUT|DELETE|WS)\*{0,2}\s*\|\s*\*{0,2}`([^`]+)`\*{0,2}\s*\|",
        sec, re.M)

    expected = set()
    for method, path in rows:
        if method == "WS":
            continue          # WebSocket 端点不在 OpenAPI 里
        expected.add((method, normalize(path)))
    return expected


def normalize(path: str) -> str:
    """去掉查询串与尾部斜杠，并把所有路径变量统一成 {} 便于比较"""
    path = path.split("?")[0].rstrip("/")
    return re.sub(r"\{[^}]+\}", "{}", path)


def load_actual(base: str):
    """从运行中的应用抓 OpenAPI，提取实际暴露的 REST 路由"""
    url = base.rstrip("/") + "/v3/api-docs"
    try:
        with urllib.request.urlopen(url, timeout=20) as resp:
            spec = json.loads(resp.read().decode("utf-8"))
    except Exception as e:
        sys.exit(f"✗ 无法获取 {url}：{e}\n  请先启动后端（java -jar target/tieba-backend-1.0.0.jar）")

    actual = set()
    for path, ops in spec.get("paths", {}).items():
        for method in ops:
            mu = method.upper()
            if mu in ("GET", "POST", "PUT", "DELETE", "PATCH"):
                actual.add((mu, normalize(path)))
    return actual


def detect_base() -> str:
    """从 application.yml 读端口，避免工具里的地址与配置漂移"""
    import os
    port = 8081
    yml = Path(__file__).resolve().parent / "src" / "main" / "resources" / "application.yml"
    if yml.exists():
        m = re.search(r"SERVER_PORT:(\d+)", yml.read_text(encoding="utf-8"))
        if m:
            port = int(m.group(1))
    if os.environ.get("SERVER_PORT"):
        port = int(os.environ["SERVER_PORT"])
    return f"http://127.0.0.1:{port}"


def main():
    parser = argparse.ArgumentParser(description="核对接口实现与需求文档是否一致")
    parser.add_argument("--base", default=None,
                        help="后端地址，默认从 application.yml 自动识别端口")
    parser.add_argument("--docs", default=str(Path(__file__).resolve().parent.parent),
                        help="需求文档目录，默认脚本的上一级目录")
    args = parser.parse_args()

    base = args.base or detect_base()
    print(f"后端地址：{base}")

    doc = Path(args.docs) / "03-接口规范与接口清单.md"
    if not doc.exists():
        sys.exit(f"✗ 找不到需求文档：{doc}")

    expected = load_expected(doc)
    actual = load_actual(base)

    print(f"文档清单（03 文档 §2）REST 接口数 : {len(expected)}")
    print(f"应用实际暴露的 REST 路由数       : {len(actual)}")
    print("=" * 72)

    missing = sorted(expected - actual)
    extra = sorted(actual - expected)

    if missing:
        print(f"✗ 文档里有、但应用未实现（{len(missing)} 个）：")
        for m, p in missing:
            print(f"   {m:6s} {p}")
    else:
        print("✓ 文档中的接口已全部实现，无遗漏")

    if extra:
        print(f"\n⚠ 应用有、但文档未列（{len(extra)} 个）：")
        for m, p in extra:
            print(f"   {m:6s} {p}")

    print("=" * 72)
    ce, ca = Counter(m for m, _ in expected), Counter(m for m, _ in actual)
    print("方法   文档  实际")
    for k in ("GET", "POST", "PUT", "DELETE"):
        print(f"{k:6s} {ce.get(k, 0):4d}  {ca.get(k, 0):4d}")

    print("=" * 72)
    ok = not missing
    print("结论：" + ("接口清单与文档完全一致" if ok else "存在未实现的接口"))
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
