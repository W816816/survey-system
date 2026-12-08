# -*- coding: utf-8 -*-
"""生成在线问卷平台 业务闭环流程图 (SVG)"""

W, H = 1240, 965
OUT = "flow-diagram.svg"
FONT = '"Microsoft YaHei", "Segoe UI", sans-serif'

LANE = {
    "admin": {"fill": "#EEEDFE", "stroke": "#AFA9EC", "head": "#534AB7",
              "title": "#26215C", "sub": "#534AB7"},
    "sys":   {"fill": "#F1EFE8", "stroke": "#B4B2A9", "head": "#5F5E5A",
              "title": "#2C2C2A", "sub": "#6B6A64"},
    "user":  {"fill": "#E6F1FB", "stroke": "#85B7EB", "head": "#185FA5",
              "title": "#042C53", "sub": "#185FA5"},
}

NODES = {}
ARROWS = []
DASHES = []
TEXTS = []


def node(key, lane, x, y, title, sub, w=280, h=56):
    NODES[key] = (lane, x, y, w, h)
    c = LANE[lane]
    cy = y + h / 2
    TEXTS.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="9" '
                 f'fill="{c["fill"]}" stroke="{c["stroke"]}" stroke-width="1.2"/>')
    TEXTS.append(f'<text x="{x+w/2}" y="{cy-9}" font-size="12.5" font-weight="500" '
                 f'fill="{c["title"]}" text-anchor="middle" '
                 f'dominant-baseline="central">{title}</text>')
    TEXTS.append(f'<text x="{x+w/2}" y="{cy+11}" font-size="10.5" '
                 f'fill="{c["sub"]}" text-anchor="middle" '
                 f'dominant-baseline="central">{sub}</text>')


def center(k):
    _, x, y, w, h = NODES[k]
    return x + w / 2, y + h / 2


def edge(k, pts):
    ARROWS.append(pts)


def dashed(k, pts):
    DASHES.append(pts)


def path_d(pts):
    return " ".join(f"{'M' if i == 0 else 'L'}{p[0]} {p[1]}" for i, p in enumerate(pts))


# ---------- 布局 ----------
AX, SX, UX, NW = 120, 500, 880, 280

node("A1", "admin", AX, 90, "登录后台", "账号密码鉴权")
node("A2", "admin", AX, 190, "新建问卷", "填写标题与说明")
node("A3", "admin", AX, 290, "配置题目", "三题型 · 必填 · 排序")
node("A4", "admin", AX, 390, "发布问卷", "点击启用")
node("A5", "admin", AX, 760, "查看答卷与统计", "明细 · 占比 · 图表")
node("A6", "admin", AX, 850, "导出数据 / 关闭问卷", "答卷结束")

node("S1", "sys", SX, 390, "发布前校验", "至少 1 题，每题 ≥2 选项")
node("S2", "sys", SX, 490, "状态置为已发布", "前台可见、可作答")
node("S3", "sys", SX, 670, "提交校验", "必填项 + 防重复提交")
node("S4", "sys", SX, 760, "写入答卷与明细", "一答卷对应多条明细")

node("U1", "user", UX, 490, "浏览问卷列表", "仅显示已发布问卷")
node("U2", "user", UX, 580, "在线填写", "单选 · 多选 · 填空")
node("U3", "user", UX, 670, "提交答卷", "需登录，每份问卷仅一次")

svg = []
svg.append(f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" '
           f'viewBox="0 0 {W} {H}" font-family=\'{FONT}\'>')
svg.append('<defs>'
           '<marker id="arw" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="7" '
           'markerHeight="7" orient="auto-start-reverse">'
           '<path d="M2 1L8 5L2 9" fill="none" stroke="context-stroke" '
           'stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/>'
           '</marker></defs>')
svg.append(f'<rect width="{W}" height="{H}" fill="#FFFFFF"/>')

# ---------- 泳道表头 ----------
HEADS = [("admin", 100, "管理员（后台管理端）"), ("sys", 480, "系统（平台处理）"),
         ("user", 860, "用户（前台答卷端）")]
for lane, x, label in HEADS:
    c = LANE[lane]
    svg.append(f'<rect x="{x}" y="40" width="320" height="32" rx="8" fill="{c["head"]}"/>')
    svg.append(f'<text x="{x+16}" y="57" font-size="12.5" font-weight="500" fill="#FFFFFF" '
               f'dominant-baseline="central">{label}</text>')

# ---------- 箭头 ----------
AXr, AXc = AX + NW, AX + NW / 2          # 400, 260
SXr, SXc = SX + NW, SX + NW / 2          # 780, 640
UXl, UXc = UX, UX + NW / 2               # 880, 1020

edge("A1", [(AXc, 146), (AXc, 188)])
edge("A2", [(AXc, 246), (AXc, 288)])
edge("A3", [(AXc, 346), (AXc, 388)])
edge("A4", [(AXr, 418), (SX - 2, 418)])
edge("S1", [(SXc, 446), (SXc, 488)])
edge("S2", [(SXr, 518), (UXl - 2, 518)])
edge("U1", [(UXc, 546), (UXc, 578)])
edge("U2", [(UXc, 636), (UXc, 668)])
edge("U3", [(UXl, 698), (SXr + 2, 698)])
edge("S3", [(SXc, 726), (SXc, 758)])
edge("S4", [(SX, 788), (AXr + 2, 788)])
edge("A5", [(AXc, 816), (AXc, 848)])

# 闭环回路：导出 → 新一轮问卷（从 A6 左侧出，沿最左侧上行回到 A1）
LOOP = [(AX, 878), (58, 878), (58, 118), (AX - 2, 118)]
LOOP_LABEL = (70, 690)

# 校验失败的退回路径
dashed("S1", [(SXc, 390), (SXc, 320), (AXr + 2, 320)])
dashed("S3", [(SXc, 670), (SXc, 608), (UXl - 2, 608)])

# 先画淡色泳道分隔
for x in (460, 840):
    svg.append(f'<path d="M{x} 84 V930" stroke="#E6E4DC" stroke-width="1" '
               f'stroke-dasharray="4 6"/>')

for pts in ARROWS:
    svg.append(f'<path d="{path_d(pts)}" fill="none" stroke="#888780" stroke-width="1.4" '
               f'stroke-linejoin="round" marker-end="url(#arw)"/>')

svg.append(f'<path d="{path_d(LOOP)}" fill="none" stroke="#534AB7" stroke-width="1.6" '
           f'stroke-linejoin="round" marker-end="url(#arw)"/>')

for pts in DASHES:
    svg.append(f'<path d="{path_d(pts)}" fill="none" stroke="#D85A30" stroke-width="1.2" '
               f'stroke-dasharray="5 4" stroke-linejoin="round" marker-end="url(#arw)"/>')

svg.extend(TEXTS)

# ---------- 文字标注 ----------
svg.append(f'<text x="{LOOP_LABEL[0]}" y="{LOOP_LABEL[1]}" font-size="11" fill="#534AB7" '
           f'dominant-baseline="central">闭环：导出统计后开始新一轮问卷</text>')
svg.append('<rect x="466" y="290" width="168" height="20" fill="#FFFFFF"/>')
svg.append('<text x="550" y="300" font-size="11" fill="#D85A30" text-anchor="middle" '
           'dominant-baseline="central">校验不通过 · 返回改题</text>')
svg.append('<rect x="650" y="578" width="176" height="20" fill="#FFFFFF"/>')
svg.append('<text x="738" y="588" font-size="11" fill="#D85A30" text-anchor="middle" '
           'dominant-baseline="central">校验不通过 · 退回重填</text>')

# ---------- 图例 ----------
ly = 946
svg.append(f'<line x1="120" y1="{ly-16}" x2="1160" y2="{ly-16}" stroke="#E6E4DC" stroke-width="1"/>')
svg.append(f'<text x="120" y="{ly}" font-size="11" fill="#5F5E5A" dominant-baseline="central">图例：</text>')
svg.append(f'<path d="M172 {ly} h34" fill="none" stroke="#888780" stroke-width="1.4" marker-end="url(#arw)"/>')
svg.append(f'<text x="214" y="{ly}" font-size="11" fill="#5F5E5A" dominant-baseline="central">正常业务流程</text>')
svg.append(f'<path d="M306 {ly} h34" fill="none" stroke="#D85A30" stroke-width="1.2" stroke-dasharray="5 4" marker-end="url(#arw)"/>')
svg.append(f'<text x="348" y="{ly}" font-size="11" fill="#5F5E5A" dominant-baseline="central">校验失败退回</text>')
svg.append(f'<path d="M440 {ly} h34" fill="none" stroke="#534AB7" stroke-width="1.6" marker-end="url(#arw)"/>')
svg.append(f'<text x="482" y="{ly}" font-size="11" fill="#5F5E5A" dominant-baseline="central">闭环回路</text>')
svg.append(f'<text x="556" y="{ly}" font-size="11" fill="#5F5E5A" dominant-baseline="central">'
           f'问卷状态：0 草稿 → 1 已发布 → 2 已关闭，仅“已发布”可被作答</text>')

svg.append('</svg>')

with open(OUT, "w", encoding="utf-8") as f:
    f.write("\n".join(svg))
print("written:", OUT)
