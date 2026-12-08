# -*- coding: utf-8 -*-
"""生成需求分析交付图：功能结构图、数据库物理结构图（SVG）"""
import os

OUT_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FONT = '"Microsoft YaHei", "Segoe UI", sans-serif'


def esc(s):
    return str(s).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


# =============================================================
# 一、功能结构图  1400 x 980
# =============================================================
def build_function_tree():
    W, H = 945, 980
    s = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" '
         f'viewBox="0 0 {W} {H}" font-family=\'{FONT}\'>',
         f'<rect width="{W}" height="{H}" fill="#FFFFFF"/>']

    s.append(f'<text x="40" y="46" font-size="19" font-weight="600" fill="#2C2C2A">'
             f'图 1  在线问卷平台功能结构图</text>')
    s.append(f'<text x="40" y="70" font-size="11.5" fill="#888780">'
             f'三层结构：平台 → 子系统 → 功能项；共 2 个子系统、13 项功能</text>')

    ROOT = "#534AB7"
    FRONT = "#185FA5"
    BACK = "#0F6E56"

    s.append(f'<rect x="46" y="473" width="150" height="64" rx="8" fill="{ROOT}"/>')
    s.append(f'<text x="121" y="500" font-size="14.5" font-weight="600" fill="#FFFFFF" '
             f'text-anchor="middle" dominant-baseline="central">在线问卷平台</text>')
    s.append(f'<text x="121" y="520" font-size="9.5" fill="#D9D6F5" text-anchor="middle" '
             f'dominant-baseline="central">Survey System</text>')

    front_items = [
        ("登录 / 注册", "账号密码校验，注册查重（BCrypt 存储）"),
        ("浏览问卷列表", "仅展示 status=1，支持分页与关键字"),
        ("查看问卷详情", "题目按 sort_order 有序展示"),
        ("在线填写答卷", "单选 / 多选 / 填空三种题型"),
        ("提交答卷与校验", "必填校验 + 防重复提交，单事务落库"),
        ("我的答卷", "只读回看历史作答，不提供修改"),
    ]
    back_items = [
        ("后台登录鉴权", "非管理员访问 /admin/** 返回 403"),
        ("问卷管理", "新建 / 编辑 / 逻辑删除（二次确认）"),
        ("题目设计", "题型、必填、最多选项、上下移排序"),
        ("问卷状态管理", "发布 ↔ 关闭，已关闭可重新启用"),
        ("答卷管理", "列表筛选 / 详情还原 / 导出 CSV"),
        ("数据统计", "选项人数与占比、填空内容汇总"),
        ("用户管理", "账号维护、禁用、分配发布权限"),
    ]

    def group(x, cy, w, h, title, sub, color, light):
        s.append(f'<rect x="{x}" y="{cy - h / 2}" width="{w}" height="{h}" rx="8" '
                 f'fill="{light}" stroke="{color}" stroke-width="1.2"/>')
        s.append(f'<text x="{x + w / 2}" y="{cy - 5}" font-size="13.5" font-weight="600" '
                 f'fill="{color}" text-anchor="middle" dominant-baseline="central">{title}</text>')
        s.append(f'<text x="{x + w / 2}" y="{cy + 13}" font-size="10" fill="{color}" '
                 f'opacity="0.8" text-anchor="middle" dominant-baseline="central">{sub}</text>')

    def leaves(items, x, start_y, w, h, gap, color, light, border):
        centers = []
        for i, (name, desc) in enumerate(items):
            y = start_y + i * (h + gap)
            cy = y + h / 2
            centers.append(cy)
            s.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="6" '
                     f'fill="{light}" stroke="{border}" stroke-width="1"/>')
            s.append(f'<rect x="{x}" y="{y}" width="3.5" height="{h}" rx="2" fill="{color}"/>')
            s.append(f'<text x="{x + 16}" y="{cy - 7}" font-size="13" fill="#2C2C2A" '
                     f'dominant-baseline="central">{name}</text>')
            s.append(f'<text x="{x + 16}" y="{cy + 9}" font-size="10" fill="#7C7A73" '
                     f'dominant-baseline="central">{desc}</text>')
        return centers

    f_start, f_h, f_gap = 176, 42, 16
    f_centers = leaves(front_items, 470, f_start, 420, f_h, f_gap, FRONT, "#F2F7FC", "#BFD8EE")
    f_node_cy = (f_centers[0] + f_centers[-1]) / 2

    b_start = 520
    b_centers = leaves(back_items, 470, b_start, 420, f_h, f_gap, BACK, "#F0F8F5", "#B7DECE")
    b_node_cy = (b_centers[0] + b_centers[-1]) / 2

    group(262, f_node_cy, 156, 62, "前台答卷端", "普通用户 / 游客", FRONT, "#E8F2FB")
    group(262, b_node_cy, 156, 62, "后台管理端", "管理员", BACK, "#E4F4EE")

    # 根节点 → 两个子系统
    s.append(f'<path d="M196 505 H230 V{f_node_cy} H262" fill="none" stroke="#B4B0A8" stroke-width="1.3"/>')
    s.append(f'<path d="M230 505 V{b_node_cy} H262" fill="none" stroke="#B4B0A8" stroke-width="1.3"/>')

    # 子系统 → 叶子
    for cy in f_centers:
        s.append(f'<path d="M418 {f_node_cy} H444 V{cy} H470" fill="none" '
                 f'stroke="#CDD9E4" stroke-width="1.1"/>')
    for cy in b_centers:
        s.append(f'<path d="M418 {b_node_cy} H444 V{cy} H470" fill="none" '
                 f'stroke="#CFE0D8" stroke-width="1.1"/>')

    # 图例
    ly = H - 44
    s.append(f'<line x1="46" y1="{ly - 22}" x2="{W - 46}" y2="{ly - 22}" stroke="#E6E4DC"/>')
    s.append(f'<rect x="46" y="{ly - 8}" width="16" height="16" rx="4" fill="{ROOT}"/>')
    s.append(f'<text x="70" y="{ly}" font-size="11" fill="#5F5E5A" dominant-baseline="central">平台</text>')
    s.append(f'<rect x="116" y="{ly - 8}" width="16" height="16" rx="4" fill="#E8F2FB" stroke="{FRONT}"/>')
    s.append(f'<text x="140" y="{ly}" font-size="11" fill="#5F5E5A" dominant-baseline="central">子系统</text>')
    s.append(f'<rect x="192" y="{ly - 8}" width="16" height="16" rx="3" fill="#F2F7FC" stroke="#BFD8EE"/>')
    s.append(f'<text x="216" y="{ly}" font-size="11" fill="#5F5E5A" dominant-baseline="central">功能项（附实现要点）</text>')
    s.append(f'<text x="{W - 46}" y="{ly}" font-size="11" fill="#888780" text-anchor="end" '
             f'dominant-baseline="central">编号 FR-01 ~ FR-18</text>')

    s.append('</svg>')
    p = os.path.join(OUT_DIR, "源文件", "fig_功能结构图.svg")
    open(p, "w", encoding="utf-8").write("\n".join(s))
    return p


# =============================================================
# 二、数据库物理结构图  1600 x 950
# =============================================================
TABLES = [
    dict(cn="系统用户表", en="sys_user", color="#534AB7", light="#F4F3FE", border="#CCC7F0",
         cols=[
             ("id", "BIGINT", "NO", "PK", "AUTO", "用户ID"),
             ("username", "VARCHAR(50)", "NO", "UK", "—", "登录账号"),
             ("password", "VARCHAR(100)", "NO", "", "—", "BCrypt 密文"),
             ("role", "VARCHAR(20)", "NO", "", "'USER'", "ADMIN / USER"),
             ("can_publish", "TINYINT", "NO", "", "1", "是否可发布问卷"),
             ("status", "TINYINT", "NO", "", "1", "1 正常 / 0 禁用"),
             ("create_time", "DATETIME", "NO", "", "NOW()", "注册时间"),
         ],
         idx=["PRIMARY (id)", "uk_username (username) UNIQUE"]),
    dict(cn="问卷表", en="survey", color="#534AB7", light="#F4F3FE", border="#CCC7F0",
         cols=[
             ("id", "BIGINT", "NO", "PK", "AUTO", "问卷ID"),
             ("title", "VARCHAR(100)", "NO", "", "—", "问卷标题"),
             ("description", "VARCHAR(500)", "YES", "", "NULL", "问卷说明"),
             ("status", "TINYINT", "NO", "", "0", "0草稿/1发布/2关闭"),
             ("creator_id", "BIGINT", "NO", "FK", "—", "创建人 → sys_user"),
             ("is_deleted", "TINYINT", "NO", "", "0", "逻辑删除标记"),
             ("create_time", "DATETIME", "NO", "", "NOW()", "创建时间"),
             ("update_time", "DATETIME", "NO", "", "NOW()", "自动更新时间"),
         ],
         idx=["PRIMARY (id)", "idx_status (status, is_deleted)", "idx_creator (creator_id)"]),
    dict(cn="答卷表", en="answer_sheet", color="#BA7517", light="#FEF8EC", border="#EFD2A0",
         cols=[
             ("id", "BIGINT", "NO", "PK", "AUTO", "答卷ID"),
             ("survey_id", "BIGINT", "NO", "FK", "—", "所属问卷 → survey"),
             ("user_id", "BIGINT", "NO", "FK", "—", "答卷人 → sys_user"),
             ("submit_time", "DATETIME", "NO", "", "NOW()", "提交时间"),
             ("duration_sec", "INT", "YES", "", "NULL", "答题耗时（秒）"),
         ],
         idx=["PRIMARY (id)", "uk_survey_user (survey_id, user_id) UNIQUE",
              "idx_survey / idx_user"]),
    dict(cn="题目表", en="question", color="#1D9E75", light="#F1FAF6", border="#B7DECE",
         cols=[
             ("id", "BIGINT", "NO", "PK", "AUTO", "题目ID"),
             ("survey_id", "BIGINT", "NO", "FK", "—", "所属问卷 → survey"),
             ("type", "TINYINT", "NO", "", "—", "1单选/2多选/3填空"),
             ("title", "VARCHAR(200)", "NO", "", "—", "题干"),
             ("is_required", "TINYINT", "NO", "", "1", "是否必填"),
             ("sort_order", "INT", "NO", "", "0", "题目顺序"),
             ("max_choice", "INT", "YES", "", "NULL", "多选上限，NULL不限"),
             ("is_deleted", "TINYINT", "NO", "", "0", "逻辑删除标记"),
         ],
         idx=["PRIMARY (id)", "idx_survey_sort (survey_id, sort_order)"]),
    dict(cn="选项表", en="question_option", color="#1D9E75", light="#F1FAF6", border="#B7DECE",
         cols=[
             ("id", "BIGINT", "NO", "PK", "AUTO", "选项ID"),
             ("question_id", "BIGINT", "NO", "FK", "—", "所属题目 → question"),
             ("content", "VARCHAR(200)", "NO", "", "—", "选项文案"),
             ("sort_order", "INT", "NO", "", "0", "A/B/C/D 顺序"),
             ("is_deleted", "TINYINT", "NO", "", "0", "逻辑删除标记"),
         ],
         idx=["PRIMARY (id)", "idx_q_sort (question_id, sort_order)"]),
    dict(cn="作答明细表", en="answer_detail", color="#BA7517", light="#FEF8EC", border="#EFD2A0",
         cols=[
             ("id", "BIGINT", "NO", "PK", "AUTO", "明细ID"),
             ("sheet_id", "BIGINT", "NO", "FK", "—", "所属答卷 → answer_sheet"),
             ("question_id", "BIGINT", "NO", "FK", "—", "对应题目 → question"),
             ("option_id", "BIGINT", "YES", "FK", "NULL", "选择题选项，填空为NULL"),
             ("text_value", "VARCHAR(1000)", "YES", "", "NULL", "填空题文本"),
         ],
         idx=["PRIMARY (id)", "uk_sheet_q_opt (sheet_id, question_id, option_id) UNIQUE",
              "idx_q_opt (question_id, option_id)"]),
]


def build_physical():
    W = 1600
    CANVAS_H = 1010
    CARD_W = 744
    ROW_H, HEAD_H, COL_H = 20, 34, 22
    GAP = 26
    XS = [40, 816]
    TOP = 108

    s = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{CANVAS_H}" '
         f'viewBox="0 0 {W} {CANVAS_H}" font-family=\'{FONT}\'>',
         f'<rect width="{W}" height="{CANVAS_H}" fill="#FFFFFF"/>']
    s.append(f'<text x="40" y="48" font-size="19" font-weight="600" fill="#2C2C2A">'
             f'图 5  在线问卷平台数据库物理结构图</text>')
    s.append(f'<text x="40" y="72" font-size="11.5" fill="#888780">'
             f'MySQL 8.0 / InnoDB / utf8mb4_general_ci ｜ 6 张表 · 8 个外键 · 3 个唯一约束 · 4 个二级索引</text>')

    def card_height(t):
        return HEAD_H + COL_H + ROW_H * len(t["cols"]) + 10 + 13 * len(t["idx"]) + 10

    heights = [card_height(t) for t in TABLES]
    col_a = [0, 1, 2]
    col_b = [3, 4, 5]
    ys = {}
    for ci, idxs in ((0, col_a), (1, col_b)):
        y = TOP
        for i in idxs:
            ys[i] = y
            y += heights[i] + GAP

    for i, t in enumerate(TABLES):
        x = XS[0] if i in col_a else XS[1]
        y = ys[i]
        h = heights[i]
        c, light, border = t["color"], t["light"], t["border"]

        s.append(f'<rect x="{x}" y="{y}" width="{CARD_W}" height="{h}" rx="7" fill="#FFFFFF" '
                 f'stroke="{border}" stroke-width="1.2"/>')
        # 表头
        s.append(f'<path d="M{x+7} {y} h{CARD_W-14} a7 7 0 0 1 7 7 v{HEAD_H-7} h{-CARD_W} '
                 f'v{-(HEAD_H-7)} a7 7 0 0 1 7 -7 z" fill="{c}"/>')
        s.append(f'<text x="{x+14}" y="{y+17}" font-size="13.5" font-weight="600" fill="#FFFFFF" '
                 f'dominant-baseline="central">{t["cn"]}</text>')
        s.append(f'<text x="{x+120}" y="{y+17}" font-size="11.5" fill="#FFFFFF" opacity="0.75" '
                 f'dominant-baseline="central">{t["en"]}</text>')
        s.append(f'<text x="{x+CARD_W-14}" y="{y+17}" font-size="9.5" fill="#FFFFFF" opacity="0.8" '
                 f'text-anchor="end" dominant-baseline="central">InnoDB · utf8mb4</text>')

        # 列头
        cy0 = y + HEAD_H + COL_H / 2
        s.append(f'<rect x="{x+1}" y="{y+HEAD_H}" width="{CARD_W-2}" height="{COL_H}" fill="{light}"/>')
        for tx, label in ((14, "字段名"), (176, "类型"), (310, "空"), (352, "键"), (400, "默认"), (500, "说明")):
            s.append(f'<text x="{x+tx}" y="{cy0}" font-size="10" fill="#8A8780" '
                     f'dominant-baseline="central">{label}</text>')

        for ri, (name, typ, nul, key, dflt, cmt) in enumerate(t["cols"]):
            cy = y + HEAD_H + COL_H + ROW_H * ri + ROW_H / 2
            if ri % 2 == 1:
                s.append(f'<rect x="{x+1}" y="{y+HEAD_H+COL_H+ROW_H*ri}" width="{CARD_W-2}" '
                         f'height="{ROW_H}" fill="#FBFAF7"/>')
            s.append(f'<text x="{x+14}" y="{cy}" font-size="11.5" fill="#2C2C2A" '
                     f'dominant-baseline="central">{esc(name)}</text>')
            s.append(f'<text x="{x+176}" y="{cy}" font-size="10.5" fill="#5F5E5A" '
                     f'font-family=\'Consolas, monospace\' dominant-baseline="central">{esc(typ)}</text>')
            s.append(f'<text x="{x+310}" y="{cy}" font-size="10" fill="{ "#A32D2D" if nul == "NO" else "#8A8780" }" '
                     f'dominant-baseline="central">{nul}</text>')
            if key:
                kc = {"PK": "#A32D2D", "FK": "#185FA5", "UK": "#854F0B"}[key]
                s.append(f'<rect x="{x+352}" y="{cy-7.5}" width="24" height="15" rx="3" '
                         f'fill="none" stroke="{kc}" stroke-width="0.9"/>')
                s.append(f'<text x="{x+364}" y="{cy}" font-size="9" fill="{kc}" text-anchor="middle" '
                         f'dominant-baseline="central">{key}</text>')
            s.append(f'<text x="{x+400}" y="{cy}" font-size="10" fill="#7C7A73" '
                     f'font-family=\'Consolas, monospace\' dominant-baseline="central">{esc(dflt)}</text>')
            s.append(f'<text x="{x+500}" y="{cy}" font-size="10" fill="#7C7A73" '
                     f'dominant-baseline="central">{esc(cmt)}</text>')

        # 索引区
        iy = y + HEAD_H + COL_H + ROW_H * len(t["cols"]) + 12
        s.append(f'<line x1="{x+10}" y1="{iy-6}" x2="{x+CARD_W-10}" y2="{iy-6}" '
                 f'stroke="{border}" stroke-width="0.7" stroke-dasharray="3 3"/>')
        for k, line in enumerate(t["idx"]):
            s.append(f'<text x="{x+14}" y="{iy + 13 * k + 2}" font-size="9.5" fill="#8A8780" '
                     f'dominant-baseline="central">{"索引" if k == 0 else "　　 "} {esc(line)}</text>')

    # 底部约束与说明
    s.append(f'<line x1="40" y1="914" x2="{W-40}" y2="914" stroke="#E6E4DC"/>')
    notes = [
        ("#993C1D", "关键约束：uk_survey_user 保证「一人一卷」，是并发重复提交的最后一道防线；"),
        ("#993C1D", "　　　　　uk_sheet_q_opt 防止同一答卷同一题重复记录同一选项（填空时 option_id 为 NULL，MySQL 唯一索引允许多个 NULL）。"),
        ("#5F5E5A", "字段类型：BIGINT 自增主键保证扩展性；TINYINT 承载状态与布尔；VARCHAR 按实际取值定长；DATETIME 由数据库默认值兜底，避免应用层时区错乱。"),
    ]
    for i, (col, txt) in enumerate(notes):
        s.append(f'<text x="40" y="{938 + i * 20}" font-size="10.5" fill="{col}" '
                 f'dominant-baseline="central">{txt}</text>')
    s.append('</svg>')
    p = os.path.join(OUT_DIR, "源文件", "fig_物理结构图.svg")
    open(p, "w", encoding="utf-8").write("\n".join(s))
    return p


if __name__ == "__main__":
    for f in (build_function_tree(), build_physical()):
        print("written:", f)
