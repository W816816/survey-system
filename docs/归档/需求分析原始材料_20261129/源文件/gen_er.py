# -*- coding: utf-8 -*-
"""生成在线问卷平台 E-R 图 (SVG)"""

W, H = 1200, 790
OUT = "er-diagram.svg"

FONT = '"Microsoft YaHei", "Segoe UI", sans-serif'

# 配色：按模块分色
C = {
    "survey": {"head": "#534AB7", "bar": "#EEEDFE", "line": "#AFA9EC"},
    "quest":  {"head": "#1D9E75", "bar": "#E1F5EE", "line": "#5DCAA5"},
    "answer": {"head": "#BA7517", "bar": "#FAEEDA", "line": "#EF9F27"},
}

# 表结构: (key, 中文名, 英文名, x, y, width, [(字段, 类型, 标记)])
TABLES = [
    ("user", "系统用户表", "sys_user", 40, 50, 230, [
        ("id", "int", "PK"),
        ("username", "varchar(50)", "UK"),
        ("password", "varchar(100)", ""),
        ("role", "varchar(20)", ""),
        ("can_publish", "tinyint", ""),
        ("status", "tinyint", ""),
        ("create_time", "datetime", ""),
    ]),
    ("survey", "问卷表", "survey", 500, 40, 250, [
        ("id", "int", "PK"),
        ("title", "varchar(100)", ""),
        ("description", "varchar(500)", ""),
        ("status", "tinyint", ""),
        ("creator_id", "int", "FK"),
        ("create_time", "datetime", ""),
    ]),
    ("question", "题目表", "question", 500, 280, 250, [
        ("id", "int", "PK"),
        ("survey_id", "int", "FK"),
        ("type", "tinyint", ""),
        ("title", "varchar(200)", ""),
        ("is_required", "tinyint", ""),
        ("sort_order", "int", ""),
    ]),
    ("option", "选项表", "question_option", 900, 280, 250, [
        ("id", "int", "PK"),
        ("question_id", "int", "FK"),
        ("content", "varchar(200)", ""),
        ("sort_order", "int", ""),
    ]),
    ("sheet", "答卷表", "answer_sheet", 40, 440, 230, [
        ("id", "int", "PK"),
        ("survey_id", "int", "FK"),
        ("user_id", "int", "FK"),
        ("submit_time", "datetime", ""),
    ]),
    ("detail", "作答明细表", "answer_detail", 500, 580, 270, [
        ("id", "int", "PK"),
        ("sheet_id", "int", "FK"),
        ("question_id", "int", "FK"),
        ("option_id", "int", "FK"),
        ("text_value", "varchar(1000)", ""),
    ]),
]

GROUP = {"user": "survey", "survey": "survey", "sheet": "answer",
         "question": "quest", "option": "quest", "detail": "answer"}

ROW_H, HEAD_H = 22, 34
BOX = {t[0]: (t[3], t[4], t[5], HEAD_H + ROW_H * len(t[6])) for t in TABLES}


def row_cy(key, idx):
    x, y, w, h = BOX[key]
    return y + HEAD_H + ROW_H * idx + ROW_H / 2


def esc(s):
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


svg = []
svg.append(f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" '
           f'viewBox="0 0 {W} {H}" font-family=\'{FONT}\'>')
svg.append(f'<rect width="{W}" height="{H}" fill="#FFFFFF"/>')

# ---------- 关系连线（先画，压在下层） ----------
LINK = "#7F77DD"
EDGES = []


def poly(points, dashed=False):
    d = " ".join(f"{'M' if i == 0 else 'L'}{p[0]} {p[1]}" for i, p in enumerate(points))
    dash = ' stroke-dasharray="5 4"' if dashed else ""
    svg.append(f'<path d="{d}" fill="none" stroke="{LINK}" stroke-width="1.2" '
               f'stroke-linejoin="round"{dash}/>')


def lab(x, y, txt, anchor="middle"):
    svg.append(f'<rect x="{x-8}" y="{y-9}" width="16" height="18" fill="#FFFFFF"/>')
    svg.append(f'<text x="{x}" y="{y}" font-size="11.5" fill="#534AB7" '
               f'text-anchor="{anchor}" dominant-baseline="central">{txt}</text>')


# 1 用户(id) 1 -- N 问卷(creator_id)
y1 = row_cy("survey", 4)
poly([(270, y1), (500, y1)])
lab(288, y1, "1"); lab(482, y1, "N")

# 2 问卷 1 -- N 题目
poly([(625, 206), (625, 280)])
lab(625, 222, "1"); lab(625, 264, "N")

# 3 题目 1 -- N 选项
y3 = row_cy("option", 0)
poly([(750, y3), (900, y3)])
lab(768, y3, "1"); lab(882, y3, "N")

# 4 用户 1 -- N 答卷(user_id)
y4 = row_cy("sheet", 2)
poly([(155, 238), (155, 440)])
lab(155, 256, "1"); lab(155, 422, "N")

# 5 问卷 1 -- N 答卷(survey_id)  绕行左侧通道
y5a, y5b = 195, row_cy("sheet", 1)
poly([(500, y5a), (350, y5a), (350, y5b), (270, y5b)])
lab(482, y5a, "1"); lab(288, y5b, "N")

# 6 答卷 1 -- N 明细(sheet_id)
y6a, y6b = 540, row_cy("detail", 1)
poly([(270, y6a), (400, y6a), (400, y6b), (500, y6b)])
lab(288, y6a, "1"); lab(482, y6b, "N")

# 7 题目 1 -- N 明细(question_id)
poly([(625, 446), (625, 580)])
lab(625, 462, "1"); lab(625, 564, "N")

# 8 选项 1 -- N 明细(option_id，填空题为空，虚线)
y8 = row_cy("detail", 3)
poly([(1025, 402), (1025, y8), (770, y8)], dashed=True)
lab(1025, 420, "1"); lab(788, y8, "N")

# ---------- 表 ----------
for key, cn, en, x, y, w, rows in TABLES:
    h = HEAD_H + ROW_H * len(rows)
    c = C[GROUP[key]]
    svg.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="8" '
               f'fill="#FFFFFF" stroke="{c["line"]}" stroke-width="1"/>')
    svg.append(f'<path d="M{x+8} {y} h{w-16} a8 8 0 0 1 8 8 v{HEAD_H-8} h{-w} '
               f'v{-(HEAD_H-8)} a8 8 0 0 1 8 -8 z" fill="{c["head"]}"/>')
    svg.append(f'<text x="{x+14}" y="{y+17}" font-size="13" font-weight="500" '
               f'fill="#FFFFFF" dominant-baseline="central">{esc(cn)}</text>')
    svg.append(f'<text x="{x+w-14}" y="{y+17}" font-size="11" fill="#FFFFFF" '
               f'opacity="0.75" text-anchor="end" dominant-baseline="central">{en}</text>')

    for i, (f, t, tag) in enumerate(rows):
        cy = y + HEAD_H + ROW_H * i + ROW_H / 2
        if i:
            svg.append(f'<line x1="{x+1}" y1="{y+HEAD_H+ROW_H*i}" x2="{x+w-1}" '
                       f'y2="{y+HEAD_H+ROW_H*i}" stroke="{c["line"]}" stroke-width="0.4"/>')
        tx = x + 12
        if tag:
            tc = {"PK": "#A32D2D", "FK": "#185FA5", "UK": "#854F0B"}[tag]
            svg.append(f'<rect x="{tx}" y="{cy-7}" width="22" height="14" rx="3" '
                       f'fill="none" stroke="{tc}" stroke-width="0.8"/>')
            svg.append(f'<text x="{tx+11}" y="{cy}" font-size="9.5" fill="{tc}" '
                       f'text-anchor="middle" dominant-baseline="central">{tag}</text>')
            tx += 28
        svg.append(f'<text x="{tx}" y="{cy}" font-size="11.5" fill="#2C2C2A" '
                   f'dominant-baseline="central">{f}</text>')
        svg.append(f'<text x="{x+w-12}" y="{cy}" font-size="10.5" fill="#888780" '
                   f'text-anchor="end" dominant-baseline="central">{esc(t)}</text>')

# ---------- 关键约束标注 ----------
svg.append('<text x="44" y="582" font-size="10.5" fill="#993C1D" '
           'dominant-baseline="central">注：UNIQUE(user_id, survey_id)</text>')
svg.append('<text x="44" y="600" font-size="10.5" fill="#993C1D" '
           'dominant-baseline="central">同一用户对同一问卷只能提交一次</text>')
svg.append('<path d="M44 614 h210" stroke="#F0997B" stroke-width="0.8" stroke-dasharray="3 3"/>')
svg.append('<text x="44" y="632" font-size="10.5" fill="#993C1D" '
           'dominant-baseline="central">明细表 option_id / text_value 互斥：</text>')
svg.append('<text x="44" y="650" font-size="10.5" fill="#993C1D" '
           'dominant-baseline="central">选择题填 option_id，填空题填 text_value</text>')
svg.append('<text x="44" y="676" font-size="10" fill="#8A8780" '
           'dominant-baseline="central">注：物理实现另含 is_deleted / update_time /</text>')
svg.append('<text x="44" y="694" font-size="10" fill="#8A8780" '
           'dominant-baseline="central">max_choice / duration_sec，详见物理结构图</text>')

# ---------- 图例 ----------
ly = 750
svg.append(f'<line x1="40" y1="{ly-22}" x2="1160" y2="{ly-22}" stroke="#E6E4DC" stroke-width="1"/>')
svg.append(f'<text x="40" y="{ly}" font-size="11" fill="#5F5E5A" dominant-baseline="central">'
           f'图例：</text>')
svg.append(f'<rect x="86" y="{ly-7}" width="22" height="14" rx="3" fill="none" stroke="#A32D2D" stroke-width="0.8"/>')
svg.append(f'<text x="97" y="{ly}" font-size="9.5" fill="#A32D2D" text-anchor="middle" dominant-baseline="central">PK</text>')
svg.append(f'<text x="114" y="{ly}" font-size="11" fill="#5F5E5A" dominant-baseline="central">主键</text>')
svg.append(f'<rect x="156" y="{ly-7}" width="22" height="14" rx="3" fill="none" stroke="#185FA5" stroke-width="0.8"/>')
svg.append(f'<text x="167" y="{ly}" font-size="9.5" fill="#185FA5" text-anchor="middle" dominant-baseline="central">FK</text>')
svg.append(f'<text x="184" y="{ly}" font-size="11" fill="#5F5E5A" dominant-baseline="central">外键</text>')
svg.append(f'<rect x="226" y="{ly-7}" width="22" height="14" rx="3" fill="none" stroke="#854F0B" stroke-width="0.8"/>')
svg.append(f'<text x="237" y="{ly}" font-size="9.5" fill="#854F0B" text-anchor="middle" dominant-baseline="central">UK</text>')
svg.append(f'<text x="254" y="{ly}" font-size="11" fill="#5F5E5A" dominant-baseline="central">唯一约束</text>')
svg.append(f'<text x="330" y="{ly}" font-size="11" fill="#5F5E5A" dominant-baseline="central">'
           f'1 —— N 一对多联系，连线上的数字表示参与基数；虚线段表示可为空的弱引用（填空题无选项）</text>')

svg.append('</svg>')

with open(OUT, "w", encoding="utf-8") as f:
    f.write("\n".join(svg))
print("written:", OUT, len("\n".join(svg)), "bytes")
