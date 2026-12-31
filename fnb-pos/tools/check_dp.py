"""写死尺寸检查：页面里不直接写 `数字.dp`。由 check.py 调用。

页面的间距、宽高应该来自设计系统（PosDims、CardPadding 等）或 kit 里起了名字的常数（例如 FlowWidth），
各页自己写数字，同一种间距就会这里 10、那里 12。现有的先记进基线，只挡新增。

算：
- ui/src/main 下的 .kt，除了 ui/kit/（公用件给尺寸起名字正是它的事，不查）；
- 数字后面直接接 .dp 的每一处：12.dp、1.5.dp、0.5f.dp。一行里有两个算两处；
- 页面里自己起名字的常数也算（private val W = 320.dp）：数字还是写在页面里。

不算：
- 0.dp：是「没有」，不是尺寸；
- 1.dp：发丝线，分隔线和细边框都是它；
- 注释里的；
- 经变数来的（n.dp、(a + b).dp）和设计系统给的（PosDims.gap）：这里只认字面的数字；
- 测试和调试目录（src/test、src/debug）、app/：不是页面。

基线按「文件 + 处数」记，行号变了不会误报；代价和行宽一样：同一个文件里去掉一处、又加一处，数量没变就看不出来。
"""
import re
from pathlib import Path

RULE = "写死尺寸 数字.dp"
DIR = "ui/src/main"
SKIP = "/ui/kit/"
ALLOWED = (0.0, 1.0)
DP = re.compile(r"(?<![\w.])(\d[\d_]*(?:\.\d+)?)[fF]?\.dp\b")
LINE_COMMENT = re.compile(r"(?<!:)//.*")


def code_lines(text: str):
    """一行一行给出去掉注释以后的代码：(行号, 代码)。/* */ 可以跨行；字串里的 // 只认得出网址那一种。"""
    inside = False
    for no, line in enumerate(text.split("\n"), 1):
        out = ""
        while line:
            if inside:
                end = line.find("*/")
                if end < 0:
                    break
                line, inside = line[end + 2:], False
            else:
                start = line.find("/*")
                if start < 0:
                    out += line
                    break
                out, line, inside = out + line[:start], line[start + 2:], True
        yield no, LINE_COMMENT.sub("", out)


def hits(root: Path):
    """回传 [(规则, 位置键, 文件:行, 说明)]，位置键是文件。"""
    out = []
    for f in sorted((root / DIR).rglob("*.kt")):
        rel = f.relative_to(root).as_posix()
        if SKIP in rel:
            continue
        for no, code in code_lines(f.read_text(encoding="utf-8")):
            for m in DP.finditer(code):
                if float(m.group(1).replace("_", "")) not in ALLOWED:
                    out.append((RULE, rel, f"{rel}:{no}", f"{m.group(0)}  {code.strip()}"))
    return out
