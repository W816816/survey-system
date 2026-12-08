# 在线问卷平台 —— 需求分析交付包

生成日期：2026-11-29　｜　数据库：MySQL 8.0（库 `survey_system`）

## 一、目录结构

```
需求分析_20261129/
├── 文档/
│   ├── 在线问卷平台_需求分析说明书.docx    ← 主交付物，直接打印/提交
│   ├── 在线问卷平台_需求分析说明书.html    ← 网页版，图片走 ../图表/ 相对路径
│   └── README.md
├── 图表/                                    12 张，文件名即图号
│   ├── 图3-1_系统功能结构图.png
│   ├── 图4-1_系统业务流程图.png
│   ├── 图5-1_系统用例图.png
│   ├── 图7-1_数据库E-R图.png
│   ├── 图7-2_Navicat表清单.png
│   ├── 图7-3_survey表结构.png
│   ├── 图7-4_sys_user表结构.png
│   ├── 图7-5_question表结构.png
│   ├── 图7-6_question_option表结构.png
│   ├── 图7-7_answer_sheet表结构.png
│   ├── 图7-8_answer_detail表结构.png
│   └── 图7-9_逆向生成ER图.png
├── 数据库/
│   └── survey_system_建表脚本_MySQL8.sql   6 表 + 索引 + 外键 + 演示数据
└── 源文件/
    ├── 图3-1_系统功能结构图.svg
    ├── 图4-1_系统业务流程图.svg
    ├── 图5-1_系统用例图.svg
    ├── 图7-1_数据库E-R图.svg
    ├── 备用_物理结构示意图（未采用）.svg
    └── gen_*.py                            图片生成脚本
```

## 二、图号与文件对照

| 图号 | 图题 | 来源 |
|---|---|---|
| 图 3-1 | 系统功能结构图 | 绘制（SVG） |
| 图 4-1 | 系统业务流程图（三泳道） | 绘制（SVG） |
| 图 5-1 | 系统用例图 | 绘制（SVG） |
| 图 7-1 | 数据库 E-R 图 | 绘制（SVG） |
| 图 7-2 | Navicat 表清单 | **实机截图** |
| 图 7-3 ~ 7-8 | 6 张表的表结构 | **Navicat 表设计器截图** |
| 图 7-9 | 逆向生成的 ER 图 | **SchemaSpy 直连库生成**（按真实外键元数据，含行数） |

## 三、数据库环境

| 项 | 值 |
|---|---|
| 容器 | `mysql-survey`（mysql:8.0） |
| 宿主端口 | 3307 |
| 库 / 账号 | survey_system / root，密码 `Survey@2026` |
| Navicat 连接名 | Survey System |
| 字符集 | utf8mb4 / utf8mb4_general_ci |

重新初始化：

```bash
docker exec -i mysql-survey mysql -uroot -pSurvey@2026 --default-character-set=utf8mb4 survey_system \
  < 数据库/survey_system_建表脚本_MySQL8.sql
```

## 四、图表重新生成

```bash
cd 源文件
python gen_flow.py               # 业务流程图
python gen_usecase.py            # 用例图
python gen_er.py                 # E-R 图
python gen_功能与物理结构图.py      # 功能结构图（物理结构示意图已停用）
```

SVG → PNG 用 Chrome 无头模式（Windows 下 sharp/librsvg 渲染会丢中文字体，不要用）：

```bash
chrome.exe --headless=new --disable-gpu --no-sandbox --hide-scrollbars \
  --force-device-scale-factor=2 --window-size=宽,高 \
  --screenshot="输出绝对路径.png" "file:///输入绝对路径.svg"
```

## 五、备注

- 图 7-1 的 E-R 图是概念设计图，只画主结构；物理实现另含 `is_deleted`、`update_time`、`max_choice`、`duration_sec` 四个字段，已在图 7-3 ~ 7-8 的实机截图中体现。
- 图 7-9 由 SchemaSpy 7.0.2 连 3307 库生成。命令要点：镜像源 `docker.1ms.run/schemaspy/schemaspy:latest`，MySQL 必须显式传 `-s survey_system`，驱动用 `mysql-connector-j-8.0.33.jar`。
- Navicat Premium 17 安装包（微信「Web」群）需要管理员授权，UAC 授权框在安全桌面、程序无法点击；若之后想改用 Navicat 建模，需人工点一次「是」。
