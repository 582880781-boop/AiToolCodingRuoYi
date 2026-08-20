# AiToolCodingRuoYi

> 基于 RuoYi 的 Spring Boot AI 对话助手 —— 在 RuoYi 后台框架上集成多会话 AI 对话 + 系统数据便捷查询。

## 项目简介

AiToolCodingRuoYi 是在 [RuoYi](https://gitee.com/y_project/RuoYi) v4.8.3（Spring Boot 4.x 分支）基础上衍生的项目，核心增量是一套 **AI 对话功能**：多会话管理（类 ChatGPT）、关键词路由 + 结构化查询（问“通知公告”时 AI 查库返回概述）、聊天历史 Redis 持久化 + 用户隔离。

**解决的痛点**：把“查系统里有哪些通知公告”“写一份日报/小结”这类高频杂事，从翻菜单/手写变成直接问 AI —— 后台数据（通知公告）由 AI 自动查库概述，通用问题由大模型作答，会话下次进入还能接着聊。

继承自 RuoYi 的全套后台能力：用户 / 部门 / 岗位 / 角色 / 菜单 / 字典 / 参数 / 通知公告 / 操作日志 / 登录日志 / 在线用户 / 定时任务 / 代码生成 / 服务监控 / 缓存监控等。

## 技术栈

| 类别 | 选型 |
|------|------|
| 基础框架 | Spring Boot 4.1.0 / JDK 17 |
| 模板引擎 | Thymeleaf 3.1+（Spring Boot BOM 管理） |
| 持久层 | MyBatis（mybatis-spring-boot-starter 4.1.0）+ PageHelper 分页 |
| 安全框架 | Apache Shiro 3.0.0 + thymeleaf-extras-shiro 2.1.0 |
| 数据库 | MySQL 8 + Druid 1.2.28 连接池 |
| 缓存 / 会话存储 | Redis（spring-boot-starter-data-redis，存 AI 对话历史） |
| AI 模型 | 智谱 GLM（glm-5.2），经 OpenAI 兼容端点（JDK HttpClient 直连，可换 base-url/model 接 DeepSeek 等） |
| JSON | fastjson 1.2.84 |
| 接口文档 | springdoc-openapi 3.1.0 |
| 代码生成 | velocity 2.3 |
| 测试 | JUnit 6 + Mockito 5（Spring Boot 4.1.0 BOM 管理） |

## 目录结构

```text
AiToolCodingRuoYi/
├── ai-tool-coding-ruoyi-admin/        # 【Web 入口层】Controller + 模板 + 启动类
│   └── src/main/
│       ├── java/com/ruoyi/web/controller/      # Controller（含 ai/AiChatController）
│       └── resources/templates/                 # Thymeleaf 模板（含 ai/chat.html）
├── ai-tool-coding-ruoyi-system/       # 【核心业务层】Service + Mapper + Domain
│   └── src/main/
│       ├── java/com/ruoyi/system/{service,mapper,domain}  # 业务逻辑（含 ai/ 子包）
│       └── resources/mapper/                              # MyBatis XML
├── ai-tool-coding-ruoyi-framework/    # 【框架层】Shiro / 配置 / AiConfig 装配
├── ai-tool-coding-ruoyi-common/       # 【通用层】常量 / 异常 / 核心域（AjaxResult 等）
├── ai-tool-coding-ruoyi-quartz/        # 定时任务
├── ai-tool-coding-ruoyi-generator/     # 代码生成
├── sql/
│   ├── ry_20260319.sql                 # RuoYi 基础建表 + 种子数据
│   ├── quartz.sql                      # Quartz 调度表
│   └── ai_chat_menu.sql                # AI 对话菜单（本项目新增，需执行）
├── docs/                               # 设计 spec / 实施计划
├── .claude/                            # Claude CLI 配置根目录（CC 能力沉淀，见下文）
│   ├── agents/                          # 子代理（async-doc-writer / code-annotator / ruoyi-code-reviewer）
│   ├── commands/                        # 斜杠命令 SOP（/gen-ruoyi-api / /wrap-up）
│   ├── hooks/                           # 硬拦截脚本（check_secrets / check_thymeleaf / scan_project_tree）
│   ├── memory/                          # 踩坑经验库 lessons_learned.md（CC 开工自动读取）
│   ├── skills/                          # 项目约定规则（被动注入，见下文）
│   └── settings.local.json              # CC 本地配置（权限白名单 / Hook 注册）
├── JOURNAL.md                           # 开发日志（踩坑与决策留痕）
├── pom.xml                             # 根 POM（6 模块聚合）
└── ry.bat / ry.sh                      # 启动脚本
```

> **模块依赖方向（单向，不可反向）**：`admin → framework → system → common`（admin 另直依赖 quartz/generator）。Controller 在 admin，它依赖的 Service 在 system —— 这条单向依赖是本项目分层的核心，详见 `.claude/skills/project-conventions.md`。

## 本地部署

### 1. 前置环境

- JDK 17+
- Maven 3.6+
- MySQL 8.x
- Redis 5.x+

### 2. 数据库初始化

创建数据库（如 `ry`，字符集 `utf8mb4`），按顺序执行：

```sql
-- 1. RuoYi 基础表 + 种子数据
source sql/ry_20260319.sql;
-- 2. Quartz 调度表
source sql/quartz.sql;
-- 3. AI 对话菜单（本项目新增）
source sql/ai_chat_menu.sql;
```

数据源连接信息见 `application-druid.yml`（由 `application.yml` 的 `spring.profiles.active: druid` 激活），按本机 MySQL 修改 URL / 账号。

### 3. 环境变量配置（密钥注入，重点）

项目**不硬编码密钥**：`application.yml` 中为 `api-key: ${ZHIPU_API_KEY:}`。启动前需注入 `ZHIPU_API_KEY`，二选一。

**方式 A —— IDEA Run Configurations（推荐）：**

`Run` → `Edit Configurations...` → 选择 `RuoYiApplication` → 在 `Environment variables` 填入：

```bash
ZHIPU_API_KEY=你的智谱API Key
```

**方式 B —— 终端 export：**

```bash
export ZHIPU_API_KEY=你的智谱API Key
```

> 未配置 Key 时，`AiConfig` 会自动降级为 `MockChatClient`（本地无 AI 回复，便于无 Key 启动）。Redis 连接同样支持环境变量：`REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` / `REDIS_DB`（默认 127.0.0.1:6379）。
>
> **安全提示**：密钥请勿写入 `application.yml`（已入库，改动会被提交）。如需本地固定，放到 `application-local.yml`（已被 `.gitignore` 忽略）。

### 4. 启动命令

先预下载依赖并构建（在 AI 编码助手沙箱环境里尤其推荐先跑这步，避免运行期网络拦截）：

```bash
mvn clean install -DskipTests
```

然后启动 `RuoYiApplication`（admin 模块入口）—— IDE 里直接运行主类，或用脚本：

```bash
./ry.sh          # Linux / macOS
# 或 Windows: ry.bat / bin/run.bat
```

启动后访问 `http://localhost:8080`（默认账号 `admin / admin123`），在菜单进入「AI 对话」。

## CC（Claude CLI）能力运用

本项目用 [Claude Code](https://claude.com/claude-code) 辅助开发，并在仓库内 `.claude/` 沉淀了一整套约束与编排能力，让 AI 严格按本项目约定生成代码。布局如下：

| 子目录 / 文件 | 角色 | 触发方式 |
|---------------|------|----------|
| `skills/` | 项目约定"宪法"（版本兼容 / 多模块分层） | 被动注入，写代码前自动触发 |
| `agents/` | 子代理（async-doc-writer / code-annotator / ruoyi-code-reviewer） | 任务派发，独立上下文 |
| `commands/` | 斜杠命令 SOP（`/gen-ruoyi-api` / `/wrap-up`） | 主动触发，编排流程 |
| `hooks/` | 硬拦截脚本（敏感信息 / Thymeleaf 3.1 / 目录树感知） | 工具调用前自动执行 |
| `memory/` | 踩坑经验库 `lessons_learned.md` | CC 开工自动读取 |
| `settings.local.json` | 权限白名单 / Hook 注册 | CC 启动加载 |

### `.claude/skills/project-conventions.md`

合并自 `framework-version-guard` 与 `ruoyi-architect` 两条规则的精炼执行版，在 AI 写模板 / 配置 / 新代码前自动触发，约束两件事：

1. **RuoYi 多模块分层**：Controller 必须落 `admin`、Service / Mapper / Domain 必须落 `system`、共享类型落 `common`，依赖只能向下。防止“Controller 落对了、Service 落错模块”导致 `ClassNotFoundException` 启动失败。
2. **框架版本兼容**：Thymeleaf 3.1+ 已移除 `#httpServletRequest` / `#session` / `#request` 等表达式对象，严禁使用；上下文路径必须用 Link 表达式 `[[@{/}]]`；写任何注解 / API 前先查 `pom.xml` 实际版本，不凭记忆猜。

配套的 `JOURNAL.md` 记录了开发过程中的踩坑（沙箱网络拦截、Thymeleaf 3.1 移除表达式、`target/classes` 滞后、多模块包路径幻觉）与决策，是这套规则的来源。

## 已知限制与未来规划

**当前边界**：

- AI 查数据库仅支持**通知公告**关键词路由（含“通知 / 公告” → 查 `sys_notice` 返回概述），非语义理解，复杂问句可能误判意图。
- 非流式返回（一次性出完整回复，无打字机效果）；历史窗口最近 20 条，超过截断。
- 单会话单轮同步等待，无并发 / 排队。

**未来可优化**：

- 扩展意图路由到更多业务表（用户 / 角色 / 字典等），或引入语义检索。
- 加 SSE 流式输出，提升交互体验。
- 历史窗口改为按 token 长度动态截断。

## License

继承自 RuoYi，MIT License。
