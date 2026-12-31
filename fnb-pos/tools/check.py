#!/usr/bin/env python3
"""平板的静态检查，一条命令跑完：尺寸、行宽、写死尺寸、代码规则、页面组件、文案键、和脚手架同名。

用法（在哪个目录跑都可以）：
  tools/check.py                 和基线比：哪一处比基线多就失败，退出码 1
  tools/check.py --write         把现在的数量记成基线（清掉一批后用）
  tools/check.py --list [规则]   列出每一处；规则名开头相同就算，例如 --list 行宽、--list 写死尺寸、--list 结-12
  tools/check.py --totals        只比每条规则的总数：哪条规则的总数比基线多才失败

基线在 tools/baseline/，一个检查一份，三栏：规则、位置、数量。位置多半是文件。
只挡新增：同一条规则在同一个位置比基线多才失败；比基线少只提醒，用 --write 重记。

--totals 给搬文件、拆文件的人用：代码从一个文件搬到另一个文件，总数没变，缺省的比法也会报新文件「比基线多」。
它放得过「这个文件多一处、那个文件少一处」，所以搬完以后用 --write 重记基线，评审时看基线的改动。
尺寸（类型 200 行、方法 40 行）没有基线，超标就失败。

行宽、写死尺寸是平板自己的检查，见 check_width.py、check_dp.py（哪些写法算、哪些不算写在那里）。
其余四个用 Pocket 仓库的脚本，怎么套上平板见 check_pocket.py。
"""
import subprocess
import sys
from collections import Counter
from pathlib import Path

import check_dp
import check_pocket
import check_width

ROOT = Path(__file__).resolve().parents[1]
BASELINE = ROOT / "tools/baseline"
HEAD = "# 规则\t位置\t数量。由 tools/check.py --write 生成，不要手改\n"
PAGE = "页面："


def checks():
    """[(名字, 基线文件, 每一处)]。每一处是 (规则, 位置键, 文件:行, 说明)，基线按「规则 + 位置键」记数量。"""
    rules = check_pocket.rule_hits()
    return [
        ("行宽", "width.tsv", check_width.hits(ROOT)),
        ("写死尺寸", "dp.tsv", check_dp.hits(ROOT)),
        ("代码规则", "rules.tsv", [h for h in rules if not h[0].startswith(PAGE)]),
        ("页面组件", "pages.tsv", [h for h in rules if h[0].startswith(PAGE)]),
        ("文案键", "strings.tsv", check_pocket.string_hits()),
        ("同名", "duplicates.tsv", check_pocket.duplicate_hits()),
    ]


def size_ok() -> bool:
    """尺寸直接用脚手架的脚本，它本来就能给目录。"""
    tool = check_pocket.scaffold_dir() / "tools/size_check.py"
    run = subprocess.run([sys.executable, str(tool), "--strict", "app/src", "ui/src"], cwd=ROOT, capture_output=True, text=True)
    if run.returncode:
        print((run.stdout + run.stderr).rstrip())
    print(f"{'✗' if run.returncode else '·'} 尺寸：类型不超过 200 行、方法不超过 40 行，{'有超标，没通过' if run.returncode else '通过'}")
    return run.returncode == 0


def read_baseline(name):
    f = BASELINE / name
    if not f.exists():
        return {}
    rows = [l.split("\t") for l in f.read_text(encoding="utf-8").splitlines() if l and not l.startswith("#")]
    return {(r[0], r[1]): int(r[2]) for r in rows}


def write_baseline(name, now):
    f = BASELINE / name
    if not now:
        f.unlink(missing_ok=True)   # 一处都没有就不留文件：没有基线 = 要求为零
        return
    BASELINE.mkdir(exist_ok=True)
    f.write_text(HEAD + "".join(f"{r}\t{k}\t{n}\n" for (r, k), n in sorted(now.items())), encoding="utf-8")


def by_rule(c):
    out = Counter()
    for (rule, _), n in c.items():
        out[rule] += n
    return out


def compare(title, hits, old, totals=False) -> bool:
    """和基线比，印出比基线多的每一处。通过回传 True。totals：只比每条规则的总数。"""
    now = Counter((r, k) for r, k, _, _ in hits)
    more = {k: n for k, n in now.items() if n > old.get(k, 0)}
    was, cur = by_rule(old), by_rule(now)
    bad = {r for r, n in cur.items() if n > was[r]} if totals else {r for r, _ in more}
    for rule in sorted(bad):
        if totals:
            print(f"✗ {rule}：总数现在 {cur[rule]} 处，基线 {was[rule]} 处；比基线多的位置：")
        for (r, key), n in sorted(more.items()):
            if r != rule:
                continue
            print(f"{'    ' if totals else '✗ ' + rule + '：'}{key} 现在 {n} 处，基线 {old.get((r, key), 0)} 处")
            for r2, k2, at, text in hits:
                if (r2, k2) == (r, key):
                    print(f"        {at}  {text[:120]}")
    total, base = sum(now.values()), sum(old.values())
    gone = sum(max(0, n - now.get(k, 0)) for k, n in old.items())
    tail = (f"总数比基线多的规则 {len(bad)} 条" if totals else f"比基线多的位置 {len(more)} 个") + "，没通过" if bad else "通过"
    print(f"{'✗' if bad else '·'} {title}：{total} 处（基线 {base}），{tail}" + (f"；基线里有 {gone} 处已经不在了，用 --write 重记" if gone else ""))
    return not bad


def main(argv) -> int:
    if "--list" in argv:
        i = argv.index("--list")
        want = argv[i + 1] if len(argv) > i + 1 else ""
        for _, _, hits in checks():
            for rule, _, at, text in sorted(hits):
                if rule.startswith(want):
                    print(f"{rule}\t{at}\t{text[:140]}")
        return 0
    if "--write" in argv:
        for title, name, hits in checks():
            now = Counter((r, k) for r, k, _, _ in hits)
            write_baseline(name, now)
            print(f"· {title}：登记 {sum(now.values())} 处，{len(now)} 条")
        return 0
    ok = size_ok()
    for title, name, hits in checks():
        ok = compare(title, hits, read_baseline(name), "--totals" in argv) and ok
    print("全部通过" if ok else "没通过：见上面 ✗ 的行。新增的要改掉；只是搬了位置的，用 --totals 确认总数没多，再 --write 重记基线")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
