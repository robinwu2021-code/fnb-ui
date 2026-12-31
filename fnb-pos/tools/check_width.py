"""行宽检查：一行不超过 140 个字符。由 check.py 调用。

扫 app/src、ui/src 下所有 .kt（测试也算）。import、package 行不算：它们没法折行。
一个中文字算一个字符。基线按「文件 + 超限行数」记，行号变了不会误报；
代价是同一个文件里改短一行、又加长一行，数量没变就看不出来。
"""
from pathlib import Path

LIMIT = 140
RULE = f"行宽 超过 {LIMIT} 个字符"
DIRS = ("app/src", "ui/src")


def hits(root: Path):
    """回传 [(规则, 位置键, 文件:行, 说明)]，位置键是文件。"""
    out = []
    for d in DIRS:
        for f in sorted((root / d).rglob("*.kt")):
            rel = f.relative_to(root).as_posix()
            for no, line in enumerate(f.read_text(encoding="utf-8").split("\n"), 1):
                if len(line) > LIMIT and not line.startswith(("import ", "package ")):
                    out.append((RULE, rel, f"{rel}:{no}", f"{len(line)} 个字符"))
    return out
