# 在线问卷平台（survey-system）

数据库原理课程大作业。技术选型与分期以 [`docs/技术方案.md`](docs/技术方案.md)（V1.3，已合并）为准，本 README 聚焦**运行方式**、**测试命令**与**非功能验收步骤**。

当前进度：**§9 第 1~8 步已全部完成**——全功能交付（第 1~7 步）与非功能验收（第 8 步：`scripts/seed_perf.sql`、DM-18 性能、DM-19 安全、DM-20 Chrome/Edge 双浏览器及 CSV BOM Excel 实测）均已通过，详见 [`docs/验收报告.md`](docs/验收报告.md)。

## 一、前置条件（均为本机实测结论）

| 项 | 要求 | 备注 |
|---|---|---|
| JDK | 11 | 本机在 `C:\Users\wang\Desktop\jdk-11.0.2`（`java -version` = 11.0.2）。Spring Boot 2.7.18 是最后支持 JDK 11 的主线，**不要升 3.x** |
| Maven | 3.x | **不在 PATH**。本机可用 `C:\Users\wang\.trae-cn\tools\maven\latest\bin\mvn.cmd`；下文记作 `mvn` |
| Maven 镜像 | 沿用本机 `~/.m2/settings.xml` 的 aliyun-public 即可 | 方案 §1.1 记录「阿里云镜像 404」，本轮实测**未复现**：`mvn -B test` 与 `spring-boot:run` 均从该镜像正常拉包构建成功。不带任何 mirror 直连 Maven Central 也实测可达 |
| MySQL | 8.0，Docker 容器 `mysql-survey`，宿主端口 **3307** | 需要先启动 Docker Desktop，再 `docker start mysql-survey` |
| Node / npm | Node 22+、npm 10+ | 实测 Node 22.23.5 / npm 10.5.0；`package.json` engines 已约束 |

## 二、数据库准备

建表脚本来自需求分析包（**只读使用，不修改、不入库**，解压目录 `.req/` 已在 `.gitignore` 中）：
`数据库/survey_system_建表脚本_MySQL8.sql`，含 6 张表与演示数据。

```bash
docker start mysql-survey

# 口令见需求包 文档/README.md 第三节，只从环境变量注入，不写进仓库
$env:MYSQL_ROOT_PASSWORD = "<需求包里的 root 口令>"

docker exec -i mysql-survey mysql -uroot -p"$MYSQL_ROOT_PASSWORD" --default-character-set=utf8mb4 \
  survey_system < "<需求包解压路径>/数据库/survey_system_建表脚本_MySQL8.sql"
```

演示账号：原脚本里 `admin` 的 BCrypt 哈希不匹配任何常见口令（实测 22 个候选全 false），无法直接登录。
执行 `scripts/init-demo-user.sql` 把它改成方案 §8.8 已验证的哈希（明文口令见 §8.8，不入库）：

```bash
docker exec -i mysql-survey mysql -uroot -p"$MYSQL_ROOT_PASSWORD" --default-character-set=utf8mb4 \
  survey_system < scripts/init-demo-user.sql
```

注册新用户走接口即可（见下），新用户 `can_publish` 固定写 0（方案 §4.2，绕开 DDL 里 `DEFAULT 1` 的偏差）。

## 三、跑起来（两条路径）

### A. 开发（日常用，前端 5173）

```bash
# 终端 1：后端 → 8080
mvn spring-boot:run

# 终端 2：前端 → 5173（/api 由 Vite 代理到 8080，同源无 CORS）
cd frontend && npm install && npm run dev
```

浏览器打开 <http://127.0.0.1:5173/>。

### B. 交付 / 演示（单端口 8080）

```bash
cd frontend && npm run build     # 产物写入 ../src/main/resources/static（emptyOutDir: true）
cd .. && mvn spring-boot:run     # 8080 同源托管
```

浏览器打开 <http://127.0.0.1:8080/>。**`static/` 是构建产物、不入库**，换机器后必须先 build，否则 8080 打开是空白（方案 §8.10）。

## 四、第 1 步接口自测（登录注册，DM-01）

```bash
$jar = "$env:TEMP\qwen-cookie.txt"

# 注册（用户名 3~50 位唯一，密码 8~32 位）
curl.exe -s -c $jar -X POST http://127.0.0.1:8080/api/auth/register `
  -H "Content-Type: application/json" -d '{\"username\":\"qa_step1\",\"password\":\"<8~32 位测试密码>\"}'

# 登录 → {uid,role,canPublish}，绝不含 password
curl.exe -s -b $jar -c $jar -X POST http://127.0.0.1:8080/api/auth/login `
  -H "Content-Type: application/json" -d '{\"username\":\"qa_step1\",\"password\":\"<8~32 位测试密码>\"}'

# 当前登录态（未登录返回 401 / code 40101）
curl.exe -s -b $jar http://127.0.0.1:8080/api/auth/me

# 未登录访问受保护接口 → 401；已登录非 ADMIN 访问 /admin/** → 403（方案 §1.3 唯一口径）
curl.exe -s -i http://127.0.0.1:8080/api/auth/me

# 登出
curl.exe -s -b $jar -X POST http://127.0.0.1:8080/api/auth/logout
```

返回体统一 `{"code":0,"msg":"ok","data":...}`，错误码见方案 §6.3。

## 五、测试与构建

```powershell
$env:MYSQL_ROOT_PASSWORD = "<需求包里的 root 口令>"

# 集成测试用独立库 survey_system_test，不碰主库（方案 §10）
docker exec mysql-survey mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "CREATE DATABASE IF NOT EXISTS survey_system_test DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;"
# 建表脚本第 8 行是 USE survey_system;，导入测试库时替换成测试库名（不改原文件）
(Get-Content "<需求包解压路径>/数据库/survey_system_建表脚本_MySQL8.sql" -Raw -Encoding UTF8
  ) -replace 'USE\s+survey_system\s*;', 'USE survey_system_test;' |
  docker exec -i mysql-survey mysql -uroot -p"$MYSQL_ROOT_PASSWORD" --default-character-set=utf8mb4

# 后端全量集成测试（连真实 MySQL 库 survey_system_test）
mvn test

# 前端生产构建（验证编译与静态产物输出到 src/main/resources/static，不入库）
cd frontend && npm ci && npm run build
```

`mvn test` 当前覆盖 7 个后端集成测试类（共 **87** 个测试用例，均在 `survey_system_test` 自造数据并 `@AfterEach` 清理，不污染演示基线）：

- `AuthIntegrationTest`（第 1 步，DM-01）：注册→登录→重复用户名→弱密码→`can_publish=0` 断言。
- `SurveyBrowseIntegrationTest`（第 2 步，DM-02/DM-03）：BR-03 列表过滤、分页、游客浏览、「已完成」标记、题目/选项排序、草稿/关闭 40401 与时区定案断言。
- `AdminSurveyIntegrationTest`（第 3 步，DM-08~DM-12/DM-17）：问卷 CRUD、发布校验、状态机、批量加题/排序、有答卷锁题型与逻辑删除、`/admin` 与 `/my-admin` 权限隔离。
- `AnswerSubmitIntegrationTest`（第 4 步，DM-04~DM-07 + M3）：必填/选项归属/多选上限/填空长度校验、一人一卷防重、事务原子性、我的答卷倒序只读与单份回看归属校验。
- `AdminSheetAndExportIntegrationTest`（第 5 步，DM-13/DM-14/DM-20 CSV）：答卷列表筛选分页、真实日历日期校验、单份详情文案还原、CSV UTF-8 BOM + RFC 4180 转义 + RFC 5987 文件名断言。
- `StatIntegrationTest`（第 6 步，DM-15）：单选/多选按答卷数算占比（可超 100%）、填空原文过滤空白、逻辑删除题目/选项历史还原标注。
- `AdminUserAndAuthIntegrationTest`（第 7 步，DM-16/DM-17）：用户新增/筛选分页/启用禁用/重置密码/授予收回 `can_publish`、密码绝不回传、`/my-admin` 越权隔离。

## 六、时区口径（评审项 Z1 定案）

**结论：全系统时间基准 = `Asia/Shanghai`（东八区），落库字面量即北京墙钟时间。**

定案依据（均为本机实测，2026-12-04）：

1. 需求包的建表脚本与演示数据里，`answer_sheet.submit_time` 是**手写的北京墙钟时间**（如 `2026-11-20 14:23:11`），
   答辩时看的是这些字面量。
2. 容器里的 MySQL 实际 `@@global.time_zone = SYSTEM`、`@@system_time_zone = UTC`，即服务端默认按 UTC 解释
   `CURRENT_TIMESTAMP`。第 1 步的 JDBC URL 却写 `serverTimezone=Asia/Tokyo`（UTC+9），三者互不一致——
   这是质检官复审 PR #2 提的 **Z1**。
3. 本机时区是 **Asia/Tokyo（UTC+9）**，不是东八区。所以「按本机时间」和「按演示数据时间」本来就差一小时，
   不能拿本机当基准。

**改法**（`src/main/resources/application.yml` 与 `src/test/resources/application-test.yml` 各一行）：

```
connectionTimeZone=Asia/Shanghai&forceConnectionTimeZoneToSession=true
```

- `serverTimezone` 自驱动 8.0.23 起已废弃，改用 `connectionTimeZone`（本项目锁 8.0.33，满足）。
- `forceConnectionTimeZoneToSession=true` 会把 JDBC 会话的 `time_zone` 也设成 +08:00，
  于是 `DEFAULT CURRENT_TIMESTAMP` 写入的 `create_time` / `submit_time` 直接是北京墙钟字面量，
  与演示数据同基准。第 4/5 步的提交时间展示与 CSV 导出因此无需再做换算。
- 表结构是 `DATETIME`（不做时区换算、字面量直存），本定案只统一「写入与读取的基准」，不改 DDL。

**实测验证**（`SurveyBrowseIntegrationTest#timezone_sessionIsShanghai_andCreatedRowsStoreBeijingWallClock`）：

- 连接会话 `TIMESTAMPDIFF(SECOND, UTC_TIMESTAMP(), NOW())` = **28800**（+8 小时）✓
- 注册新用户后直查库：`create_time` = `2026-12-04 12:13:22`，与当时的北京墙钟一致，
  而**不是** UTC 的 `04:13`、也不是本机（UTC+9）的 `13:13` ✓
- 落库字面量按 +08 解释后的 epoch 与真实 epoch 相差 ≤ 2 秒（只换表示、不换瞬间）✓

**已知偏差（不在本步修）**：演示数据 4 个账号的 `create_time` 全是 `2026-11-29 05:53:47`，
那是定案前按 UTC 落库所留。它只是「导入演示数据的时刻」，不参与任何 FR/DM 判定，
且需求包脚本重导一次即可复原，故保留原值不动建表脚本。答辩若被问到，答：
「答卷时间以 `submit_time` 为准，`sys_user.create_time` 未参与业务展示。」

## 七、第 2 步接口自测（前台浏览，游客可访问）

```powershell
# 已发布列表（BR-03：只出 status=1 且 is_deleted=0；游客不带 Cookie 也是 200）
curl.exe -s "http://127.0.0.1:8080/api/surveys?page=1&size=10"

# 问卷详情：题目与选项按 sort_order 升序，type 为 DDL 的 1/2/3
curl.exe -s "http://127.0.0.1:8080/api/surveys/1"

# 草稿（演示库 id=3）→ 404 / code 40401，不用 403（避免泄露「该问卷存在」）
curl.exe -s -i "http://127.0.0.1:8080/api/surveys/3"

# 非法分页参数 → 400 / code 40001（不是 500）
curl.exe -s "http://127.0.0.1:8080/api/surveys?page=abc"
```

登录用户对已提交过的问卷会拿到 `submitted=true` + `sheetId`，前端据此显示「已完成」并跳 `/result/:sheetId`。
**本步不含提交作答**（第 4 步），`Answer.vue` 的提交按钮只做前端预校验并提示「提交接口在第 4 步交付」。

## 八、第 3 步接口自测（问卷管理与题目编辑，DM-08~DM-12 + DM-17）

管理端接口分两组同构前缀（方案 §4.1）：`/api/admin/**` 仅 ADMIN（全量问卷），
`/api/my-admin/**` 给 `can_publish=1` 的用户，且服务端强制 `creator_id = 当前用户`
——访问别人的问卷一律 **404 / code 40401**，不用 403（避免泄露「该问卷存在」，与第 2 步草稿口径一致）。

```powershell
# 先登录拿 Cookie：curl.exe -s -c ck.txt -X POST http://127.0.0.1:8080/api/auth/login ...

# 1) 新建草稿（DM-08：标题 trim 后必填且 ≤100，超长 → 400 / code 40001；status 恒为 0）
curl.exe -s -b ck.txt -X POST "http://127.0.0.1:8080/api/admin/surveys" \
  -H "Content-Type: application/json" -d '{"title":"接口自测问卷","description":"demo"}'

# 2) 批量加题（DM-11：单事务，sort_order 由服务端分配为 1..N；options 是字符串数组，不是对象）
curl.exe -s -b ck.txt -X POST "http://127.0.0.1:8080/api/admin/surveys/7/questions/batch" \
  -H "Content-Type: application/json" \
  -d '[{"type":1,"title":"单选题","required":true,"options":["A","B"]},{"type":3,"title":"开放题","required":false}]'

# 3) 发布校验（DM-09：0 题 / 选择题 <2 选项 / 题干空 → 409 / code 40902，状态保持草稿不动）
curl.exe -s -b ck.txt -X POST "http://127.0.0.1:8080/api/admin/surveys/7/publish"

# 4) 状态机（DM-10：只允许 0→1、1→2、2→1；非法转移 → 409 / code 40903）
curl.exe -s -b ck.txt -X POST "http://127.0.0.1:8080/api/admin/surveys/7/close"
curl.exe -s -b ck.txt -X POST "http://127.0.0.1:8080/api/admin/surveys/7/reopen"

# 5) 权限三层（DM-17）：未登录 401/40101；已登录 USER 访 /api/admin 403/40301；无 can_publish 访 /api/my-admin 403
curl.exe -s -i "http://127.0.0.1:8080/api/admin/surveys?page=1"

# 6) 删除（FR-09 / §4.3）：问卷恒为逻辑删除；题目/选项已有答卷时逻辑删除、无答卷时物理删除
curl.exe -s -b ck.txt -X DELETE "http://127.0.0.1:8080/api/admin/surveys/7"
```

删除题目返回 `{softDeleted: true|false}`，前端据此提示「已下架（历史答卷仍保留）」或「已删除」。
题目上下移动用 `POST /api/admin/questions/{id}/move?dir=up|down`，整批重排后 `sort_order` 仍是 1..N 无空号（DM-11）。

## 九、第 8 步非功能验收与压测步骤（DM-18 / DM-19 / DM-20）

完整实测数据、SQL `EXPLAIN`、安全审查证据与双浏览器验证记录见 [`docs/验收报告.md`](docs/验收报告.md)。

### 1. 1000 份答卷性能造数与基线还原（DM-18）

> **注意**：严禁向演示主库 `survey_system` 直接造数，请在独立测试库 `survey_system_test`（或专用 `survey_perf`）执行。

```powershell
$env:MYSQL_ROOT_PASSWORD = "<需求包里的 root 口令>"

# 1) 执行幂等造数脚本：生成 1000 个压测用户 + 1 份压测问卷（4 题 11 选项）+ 1000 份答卷 + 4600 条明细
Get-Content scripts/seed_perf.sql -Raw -Encoding UTF8 |
  docker exec -i mysql-survey mysql -uroot -p"$MYSQL_ROOT_PASSWORD" --default-character-set=utf8mb4 survey_system_test

# 2) 使用测试库启动后端进行接口压测（20 次连续请求统计 P95，要求 ≤ 500ms）
mvn spring-boot:run "-Dspring-boot.run.arguments=--spring.datasource.url=jdbc:mysql://127.0.0.1:3307/survey_system_test?useUnicode=true&characterEncoding=UTF-8&useSSL=false&allowPublicKeyRetrieval=true&connectionTimeZone=Asia/Shanghai&forceConnectionTimeZoneToSession=true"

# 3) 压测完成后，务必执行 scripts/seed_perf.sql 末尾的「清理 SQL 段落」恢复测试库基线
```

### 2. 安全自测（DM-19）与双浏览器兼容实测（DM-20）

- **安全自测（DM-19）**：核查全部 `src/main/resources/mapper/*.sql` 与 `Mapper.java`（全参数化、无 `${}` 拼接）、构造 `<script>alert(1)</script>` 与 `<img src=x onerror=alert(1)>` 验证前端 Vue 模板转义无弹窗、核查响应 VO 与接口 JSON 零 `password` 泄露及数据库 100% BCrypt 密文、复核未登录 `401/40101` 与普通用户越权 `403/40301`、`404/40401`。
- **兼容实测（DM-20）**：分别在 **Chrome** 与 **Edge** 最新版下验证两条运行路径（① `npm run dev` 5173 代理；② `npm run build` + 8080 单端口托管），覆盖前台浏览、答题提交、我的答卷回看、管理端问卷管理、答卷列表/详情、CSV UTF-8 BOM（`0xEF 0xBB 0xBF`）Excel 打开、统计与用户管理全链路。

## 十、目录

```
pom.xml                     后端构建（Spring Boot 2.7.18 + JdbcTemplate，无 ORM/Lombok/Swagger）
frontend/                   前端 npm 工程（Vue 3 + Vite 8 + Element Plus，见 frontend/README.md）
src/main/java/com/survey/   web / service / mapper / model / common
src/main/resources/         application.yml、mapper/*.sql（参数化 SQL）、static/（构建产物，不入库）
scripts/                    演示账号脚本（init-demo-user.sql）与性能造数脚本（seed_perf.sql）
docs/技术方案.md             选型、矛盾口径、DM-01~20 对应、分期计划
docs/验收报告.md             第 8 步非功能验收记录（DM-18/19/20）与 DM-01~20 汇总表
```

## 十一、已知限制

- 登录失败锁定是**进程内计数**（5 次/账号 → 锁 10 分钟），重启清零，单实例课程作业可接受（§8.7）。
- 方案 V1.3 新增的 §4.10 产品口径（「已发布问卷至少保留 1 道可见题」在发布后逻辑删除时的兜底拦截）属于后续增强项，尚未合入主线。
- 问卷本身的删除**只有逻辑删除**（FR-09 原文），列表/详情已按 `is_deleted=0` 过滤。
- 刷新既不在 SPA 转发白名单、也不匹配后端路由的任意路径（如 `/xyz`）会看到 Spring 默认 404；站内导航由 `/404` 与 `/:pathMatch(.*)*` 兜底。
