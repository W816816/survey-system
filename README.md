# 在线问卷平台（survey-system）

数据库原理课程大作业。技术选型与分期以 [`docs/技术方案.md`](docs/技术方案.md)（V1.2，已合并）为准，本 README 只写**怎么跑起来**和**怎么测**。

当前进度：**§9 第 1 步**——后端骨架 + 前端工程化 + 登录注册（DM-01）。其余页面是占位组件，按第 2~8 步补齐。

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

## 四、第 1 步接口自测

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

## 五、测试

```powershell
$env:MYSQL_ROOT_PASSWORD = "<需求包里的 root 口令>"

# 集成测试用独立库 survey_system_test，不碰主库（方案 §10）
docker exec mysql-survey mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "CREATE DATABASE IF NOT EXISTS survey_system_test DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;"
# 建表脚本第 8 行是 USE survey_system;，导入测试库时替换成测试库名（不改原文件）
(Get-Content "<需求包解压路径>/数据库/survey_system_建表脚本_MySQL8.sql" -Raw -Encoding UTF8
  ) -replace 'USE\s+survey_system\s*;', 'USE survey_system_test;' |
  docker exec -i mysql-survey mysql -uroot -p"$MYSQL_ROOT_PASSWORD" --default-character-set=utf8mb4

mvn test
```

`mvn test` 跑 `AuthIntegrationTest`：注册→登录→重复用户名→弱密码→`can_publish=0` 断言，连真实 MySQL。

## 六、目录

```
pom.xml                     后端构建（Spring Boot 2.7.18 + JdbcTemplate，无 ORM/Lombok/Swagger）
frontend/                   前端 npm 工程（Vue 3 + Vite 8 + Element Plus，见 frontend/README.md）
src/main/java/com/survey/   web / service / mapper / model / common
src/main/resources/         application.yml、mapper/*.sql（参数化 SQL）、static/（构建产物）
scripts/                    演示账号等数据脚本
docs/技术方案.md             选型、9 条矛盾口径、DM-01~20 对应、分期计划
```

## 七、已知限制（第 1 步）

- 登录失败锁定是**进程内计数**（5 次/账号 → 锁 10 分钟），重启清零，单实例课程作业可接受（§8.7）。
- 除 `/login` 外的页面均为占位组件，功能在第 2~8 步交付。
- 刷新一个既不在转发白名单、也不匹配后端路由的任意路径（如 `/xyz`）会看到 Spring 默认 404 而非 SPA 404 页；`/404` 与 `/:pathMatch(.*)*` 已覆盖站内导航，观感问题，实现期可加兜底转发（质检官 nit 1）。
