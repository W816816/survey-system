# -*- coding: utf-8 -*-
"""生成在线问卷平台 系统用例图 (UML, SVG)"""

W, H = 1240, 920
OUT = "usecase-diagram.svg"
FONT = '"Microsoft YaHei", "Segoe UI", sans-serif'

BLUE = {"fill": "#E6F1FB", "stroke": "#378ADD", "text": "#0C447C"}
PURPLE = {"fill": "#EEEDFE", "stroke": "#7F77DD", "text": "#26215C"}
INC = {"fill": "#FFFFFF", "stroke": "#85B7EB", "text": "#185FA5"}

# (key, 名称, 副标题, cx, cy, rx, ry, 样式)
UC = [
    ("U1", "登录 / 注册", "", 350, 175, 76, 28, BLUE),
    ("U2", "浏览问卷列表", "", 350, 300, 76, 28, BLUE),
    ("U3", "查看问卷详情", "", 350, 425, 76, 28, BLUE),
    ("U4", "填写问卷", "单选 · 多选 · 填空", 350, 550, 76, 28, BLUE),
    ("U5", "提交答卷", "整卷一次性提交", 350, 675, 76, 28, BLUE),
    ("U6", "查看我的答卷", "", 350, 800, 76, 28, BLUE),
    ("I1", "必填项校验", "", 580, 620, 62, 26, INC),
    ("I2", "防重复提交", "", 580, 730, 62, 26, INC),
    ("A1", "登录后台", "", 840, 175, 82, 28, PURPLE),
    ("A2", "管理问卷", "新建 · 编辑 · 删除", 840, 253, 82, 28, PURPLE),
    ("A3", "设计题目", "三题型 · 必填 · 排序", 840, 331, 82, 28, PURPLE),
    ("A4", "发布 / 关闭问卷", "", 840, 409, 82, 28, PURPLE),
    ("A5", "查看答卷", "列表与详情", 840, 487, 82, 28, PURPLE),
    ("A6", "导出答卷数据", "CSV · Excel", 840, 565, 82, 28, PURPLE),
    ("A7", "查看统计结果", "人数与占比", 840, 643, 82, 28, PURPLE),
    ("A8", "管理用户账号", "增删改 · 启停用", 840, 721, 82, 28, PURPLE),
    ("A9", "分配发布权限", "", 840, 799, 82, 28, PURPLE),
]

E = {u[0]: (u[3], u[4], u[5], u[6]) for u in UC}
LEFT_ACTOR = (95, 460)
RIGHT_ACTOR = (1128, 460)
L_ANCHOR = (LEFT_ACTOR[0] + 20, 452)
R_ANCHOR = (RIGHT_ACTOR[0] - 20, 452)

out = []
out.append(f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" '
           f'viewBox="0 0 {W} {H}" font-family=\'{FONT}\'>')
out.append('<defs>'
           '<marker id="open" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="8" '
           'markerHeight="8" orient="auto-start-reverse">'
           '<path d="M1 1 L9 5 L1 9" fill="none" stroke="context-stroke" stroke-width="1.3" '
           'stroke-linecap="round" stroke-linejoin="round"/></marker></defs>')
out.append(f'<rect width="{W}" height="{H}" fill="#FFFFFF"/>')


def vpt(key, side):
    """椭圆上朝左/右的顶点"""
    cx, cy, rx, ry = E[key]
    return (cx - rx, cy) if side == "l" else (cx + rx, cy)


def assoc(a, b):
    out.append(f'<line x1="{a[0]}" y1="{a[1]}" x2="{b[0]}" y2="{b[1]}" '
               f'stroke="#9A9890" stroke-width="1"/>')


def inc(src, dst, lx, ly):
    out.append(f'<line x1="{src[0]}" y1="{src[1]}" x2="{dst[0]}" y2="{dst[1]}" '
               f'stroke="#378ADD" stroke-width="1" stroke-dasharray="6 4" '
               f'marker-end="url(#open)"/>')
    out.append(f'<text x="{lx}" y="{ly}" font-size="9" fill="#185FA5" text-anchor="middle" '
               f'dominant-baseline="central">«include»</text>')


def actor(cx, cy, name):
    out.append(f'<circle cx="{cx}" cy="{cy-40}" r="11" fill="#FFFFFF" stroke="#2C2C2A" stroke-width="1.4"/>')
    out.append(f'<line x1="{cx}" y1="{cy-29}" x2="{cx}" y2="{cy+2}" stroke="#2C2C2A" stroke-width="1.4"/>')
    out.append(f'<line x1="{cx-18}" y1="{cy-18}" x2="{cx+18}" y2="{cy-18}" stroke="#2C2C2A" stroke-width="1.4"/>')
    out.append(f'<line x1="{cx-14}" y1="{cy+22}" x2="{cx}" y2="{cy+2}" stroke="#2C2C2A" stroke-width="1.4"/>')
    out.append(f'<line x1="{cx+14}" y1="{cy+22}" x2="{cx}" y2="{cy+2}" stroke="#2C2C2A" stroke-width="1.4"/>')
    out.append(f'<text x="{cx}" y="{cy+44}" font-size="12.5" font-weight="500" fill="#2C2C2A" '
               f'text-anchor="middle" dominant-baseline="central">{name}</text>')


# ---------- 系统边界 ----------
out.append(f'<rect x="200" y="56" width="812" height="816" rx="18" fill="#FCFCFA" '
           f'stroke="#B4B2A9" stroke-width="1.2"/>')
out.append('<text x="224" y="86" font-size="13" font-weight="500" fill="#2C2C2A" '
           'dominant-baseline="central">在线问卷平台</text>')

# ---------- 两个功能分区 ----------
out.append(f'<rect x="220" y="112" width="438" height="733" rx="12" fill="none" '
           f'stroke="#85B7EB" stroke-width="1" stroke-dasharray="7 5"/>')
out.append(f'<text x="238" y="132" font-size="11.5" fill="#185FA5" '
           f'dominant-baseline="central">答卷端（前台）</text>')
out.append(f'<rect x="690" y="112" width="302" height="733" rx="12" fill="none" '
           f'stroke="#7F77DD" stroke-width="1" stroke-dasharray="7 5"/>')
out.append(f'<text x="708" y="132" font-size="11.5" fill="#534AB7" '
           f'dominant-baseline="central">管理端（后台）</text>')

# ---------- 关联线（先画，压在用例下层） ----------
for k in ("U1", "U2", "U3", "U4", "U5", "U6"):
    assoc(L_ANCHOR, vpt(k, "l"))
for k in ("A1", "A2", "A3", "A4", "A5", "A6", "A7", "A8", "A9"):
    assoc(R_ANCHOR, vpt(k, "r"))

# ---------- 用例椭圆 ----------
for key, name, sub, cx, cy, rx, ry, st in UC:
    dash = ' stroke-dasharray="5 4"' if st is INC else ""
    out.append(f'<ellipse cx="{cx}" cy="{cy}" rx="{rx}" ry="{ry}" fill="{st["fill"]}" '
               f'stroke="{st["stroke"]}" stroke-width="1.1"{dash}/>')
    if sub:
        out.append(f'<text x="{cx}" y="{cy-7}" font-size="11.5" font-weight="500" fill="{st["text"]}" '
                   f'text-anchor="middle" dominant-baseline="central">{name}</text>')
        out.append(f'<text x="{cx}" y="{cy+11}" font-size="9.5" fill="{st["text"]}" '
                   f'text-anchor="middle" dominant-baseline="central" opacity="0.8">{sub}</text>')
    else:
        out.append(f'<text x="{cx}" y="{cy}" font-size="11.5" font-weight="500" fill="{st["text"]}" '
                   f'text-anchor="middle" dominant-baseline="central">{name}</text>')

# ---------- include 关系 ----------
inc((426, 675), (518, 620), 472, 634)
inc((426, 675), (518, 730), 472, 716)

# ---------- 参与者 ----------
actor(LEFT_ACTOR[0], LEFT_ACTOR[1], "普通用户")
actor(RIGHT_ACTOR[0], RIGHT_ACTOR[1], "管理员")

# ---------- 图例 ----------
ly = 902
out.append(f'<line x1="200" y1="{ly-18}" x2="1012" y2="{ly-18}" stroke="#E6E4DC" stroke-width="1"/>')
out.append(f'<line x1="204" y1="{ly}" x2="240" y2="{ly}" stroke="#9A9890" stroke-width="1"/>')
out.append(f'<text x="248" y="{ly}" font-size="11" fill="#5F5E5A" dominant-baseline="central">关联</text>')
out.append(f'<line x1="300" y1="{ly}" x2="336" y2="{ly}" stroke="#378ADD" stroke-width="1" '
           f'stroke-dasharray="6 4" marker-end="url(#open)"/>')
out.append(f'<text x="344" y="{ly}" font-size="11" fill="#5F5E5A" dominant-baseline="central">«include» 必含关系</text>')
out.append(f'<text x="500" y="{ly}" font-size="11" fill="#5F5E5A" dominant-baseline="central">'
           f'提交答卷时系统必含“必填项校验”与“防重复提交”两个子用例；虚线椭圆表示被包含用例</text>')

out.append('</svg>')

with open(OUT, "w", encoding="utf-8") as f:
    f.write("\n".join(out))
print("written:", OUT)
