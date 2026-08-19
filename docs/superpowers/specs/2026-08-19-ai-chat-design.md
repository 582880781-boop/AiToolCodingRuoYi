# AI 对话功能设计

> 日期:2026-08-19
> 模式:TDD(测试驱动开发)
> 状态:待审阅

## 1. 概述

在 RuoYi 4.8.3 单体系统中新增 AI 对话功能。用户可通过聊天页面向 AI 提问,AI 既能回答普通问题,也能在用户询问"通知公告"类问题时,自动查询系统数据库中的 `sys_notice` 数据并生成概述返回。聊天记录按用户隔离,支持多会话,用户重新进入可继续历史会话。

## 2. 目标与非目标

### 目标
- 多会话聊天(类 ChatGPT):每用户可创建多个独立会话,左侧列表切换
- 普通问答:AI 回答与系统数据无关的通用问题
- 数据感知问答:用户提到"公告/通知"时,后端关键词路由触发查询 `sys_notice`,生成概述拼入 prompt,AI 基于概述回答
- 聊天记录保存于 Redis,按 userId 隔离,重新进入可恢复
- 非流式一次性返回(功能稳定后再演进流式)
- API Key 通过环境变量注入,不进入代码仓库

### 非目标(本期不做)
- 流式 SSE 输出(后续演进)
- RAG 向量检索
- Function Calling / Tool Use(本期用关键词路由,后续可升级)
- 聊天记录迁移到 MySQL(本期只用 Redis,后续如需可加)
- 多语言模型同时接入(本期只接智谱 GLM,但接口预留扩展)
- 公告以外的业务数据查询(架构预留,本期只做公告)

## 3. 架构总览

### 调用链

```
AiChatController.sendMessage(sessionId, text)
  └─ ChatService.sendMessage(sessionId, text, userId)
       ├─ 1. ChatSessionStore.appendMessage(sessionId, "user", text)   // 先存用户消息
       ├─ 2. IntentRouter.route(text)                                   // 关键词路由
       │      → Intent.QUERY_NOTICE 或 Intent.NORMAL_CHAT
       ├─ 3. 若 QUERY_NOTICE → NoticeFetcher.fetchOverview()            // 查 MySQL sys_notice
       │                              → 概述文本(可能为空)
       ├─ 4. ChatContextBuilder.build(历史消息, 概述)                    // 组装 prompt
       │      → 历史从 Redis 读取(含步骤1刚存的当前用户消息),截断到最近 N 轮
       │      → 系统提示 + (数据概述,若有) + 历史(末条为当前用户输入)
       ├─ 5. AiChatClient.call(messages)                               // 无状态调用,每次显式带历史
       │      → AI 回复文本
       ├─ 6. ChatSessionStore.appendMessage(sessionId, "assistant", reply) // 存 AI 消息
       └─ 7. 返回 reply
```

### Maven 模块归属

| 代码 | 模块 |
|------|------|
| domain (ChatSession/ChatMessage POJO) | ai-tool-coding-ruoyi-system |
| service.ai.* (ChatService/IntentRouter/NoticeFetcher/ChatContextBuilder/ChatSessionStore/AiChatClient) | ai-tool-coding-ruoyi-system |
| NoticeFetcher 依赖的 SysNoticeMapper | 已存在于 ai-tool-coding-ruoyi-system |
| config (RedisTemplate/AiConfig) | ai-tool-coding-ruoyi-framework |
| controller (AiChatController) | ai-tool-coding-ruoyi-admin |
| 前端模板 (templates/ai/chat.html) | ai-tool-coding-ruoyi-admin |
| 测试代码 | ai-tool-coding-ruoyi-system/src/test |

## 4. 模块设计

### 4.1 会话存储 — ChatSessionStore(Redis)

**职责**:会话与消息的 CRUD,按 userId 隔离。做成接口便于测试 mock 与后续替换实现。

**接口方法**:
- `String createSession(Long userId, String title)` — 创建会话,返回 sessionId(UUID)
- `List<ChatSession> listSessions(Long userId)` — 用户会话列表(按 updateTime 降序)
- `ChatSessionDetail getDetail(Long userId, String sessionId)` — 会话元信息 + 全部消息(校验 userId 归属,不属于则抛异常)
- `void deleteSession(Long userId, String sessionId)` — 删除会话(校验 userId)
- `void appendMessage(Long userId, String sessionId, ChatMessage msg)` — 追加消息(校验 userId,更新会话 updateTime)
- `List<ChatMessage> getRecentMessages(Long userId, String sessionId, int limit)` — 最近 N 条消息(用于上下文构建)

**实现**:`RedisChatSessionStore`,用 `StringRedisTemplate` + JSON 序列化(fastjson,项目已有)。

**POJO**:
- `ChatSession`:sessionId, userId, title, createTime, updateTime
- `ChatMessage`:messageId, role("user"/"assistant"), content, intent(可选,记录路由结果用于调试), createTime
- `ChatSessionDetail`:ChatSession + List<ChatMessage>

**用户隔离**:所有 key 含 userId;所有读/写/删操作都校验 key 中的 userId 与当前用户匹配。

### 4.2 意图路由 — IntentRouter

**职责**:纯逻辑,根据用户文本判断是否需要查公告。

**接口**:`Intent route(String text)`,返回枚举 `Intent.QUERY_NOTICE` / `Intent.NORMAL_CHAT`。

**实现**:关键词包含匹配。触发词集合:`公告、通知、通告、notice、announcement`。文本(小写化)包含任一即 `QUERY_NOTICE`,否则 `NORMAL_CHAT`。空字符串/纯空白返回 `NORMAL_CHAT`。

**说明**:本期用简单关键词,后续可替换为正则或小模型分类(接口稳定,替换不影响上层)。

### 4.3 数据获取与概述 — NoticeFetcher

**职责**:查询 `sys_notice` 并生成概述文本。

**接口**:`String fetchOverview()`(无参,查 status=0 的全部;如需按用户/部门过滤后续扩展)。

**实现**:
- 调 `SysNoticeMapper.selectNoticeList(new SysNotice() {{ setStatus("0"); }})`(复用现有 Mapper,不加新 SQL)
- 按 createTime 降序,取最近 20 条
- 生成概述格式:
  ```
  当前系统共有 N 条通知公告,最近 20 条概述如下:
  1. [通知] 标题 - 内容前80字...
  2. [公告] 标题 - 内容前80字...
  ```
  (noticeType 1=通知 2=公告;noticeContent 截断到 80 字,去除 HTML 标签)
- 空结果返回:`当前系统暂无通知公告。`

**依赖**:`SysNoticeMapper`(已存在,MyBatis)。

### 4.4 上下文构建 — ChatContextBuilder

**职责**:组装发给 AI 的消息列表。

**原则(无状态调用)**:每次请求都显式携带历史消息发给模型,不依赖模型服务端的会话记忆——模型侧不保存任何会话状态,上下文完全由本系统从 Redis 读取后组装。ChatService 调用本构建器时,传入的历史已包含当前用户刚输入的那条(因为调用链步骤 1 已先 append 到 Redis),因此发给模型的消息列表末条即当前用户输入,模型据此理解上下文并回复。

**接口**:`List<ChatMessage> build(List<ChatMessage> history, String dataOverview)`。

**实现**:
- 系统提示(固定):`你是 RuoYi 系统的智能助手。当用户提供"数据概述"时,请基于概述内容回答关于通知公告的问题,不要编造概述中不存在的内容。`
- 历史消息:截断到最近 10 轮(20 条),超出截断
- 数据概述:若 `dataOverview` 非空,作为一条 role=system 的附加消息拼在系统提示后
- 返回:系统提示 + (数据概述,若有) + 历史消息

### 4.5 AI 客户端 — AiChatClient

**职责**:调用大模型,输入消息列表,输出回复文本。做成接口便于扩展和测试 mock。

**接口**:`String call(List<ChatMessage> messages)`。

**实现**:`SpringAiChatClient`,用 Spring AI 的 `OpenAiChatModel`,base-url 指向智谱 OpenAI 兼容端点(`https://open.bigmodel.cn/api/paas/v4/`),model=`glm-5.2`。

**测试实现**:`MockChatClient`,返回固定/可配置文本,用于打通链路。

**配置类**:`AiConfig`(`@Configuration`),从 `application.yml` 的 `ai.chat.*` 读 base-url/api-key/model,构建 `AiChatClient` Bean。

### 4.6 编排 — ChatService

**职责**:串联上述模块,实现"发消息"完整流程(见第 3 节调用链)。

**方法**:
- `String sendMessage(String sessionId, String text)` — 用 `ShiroUtils.getUserId()` 取当前用户,执行调用链
- `String createSession(String title)` — 创建会话,返回 sessionId
- `List<ChatSession> listSessions()` — 当前用户会话列表
- `ChatSessionDetail getDetail(String sessionId)` — 会话详情(校验归属)
- `void deleteSession(String sessionId)` — 删除会话(校验归属)

**错误处理**:
- 会话不属于当前用户:抛 `ServiceException("无权访问该会话")`
- AI 调用失败:捕获异常,存一条 role=assistant 的错误提示消息("AI 服务暂时不可用,请稍后重试"),返回该提示(保证历史连续)
- 概述查询失败:catch 后概述置空,继续走普通问答(不阻断)

### 4.7 Controller — AiChatController

**路径前缀**:`/ai/chat`

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/ai/chat` | 聊天页面(Thymeleaf) |
| POST | `/ai/chat/session` | 新建会话,body: {title?},返回 {sessionId} |
| GET | `/ai/chat/sessions` | 会话列表 |
| GET | `/ai/chat/session/{sessionId}` | 会话详情(含历史消息) |
| DELETE | `/ai/chat/session/{sessionId}` | 删除会话 |
| POST | `/ai/chat/session/{sessionId}/message` | 发送消息,body: {text},返回 {reply} |

**安全**:所有接口需登录(走 Shiro 现有过滤器配置,在 `ShiroConfig` 的 filterChainDefinitionMap 中加 `/ai/chat/**=user`)。

**返回结构**:复用 `AjaxResult`。

### 4.8 前端 — templates/ai/chat.html

Thymeleaf + Bootstrap + jQuery + Layui(与系统其他页面一致)。

布局:
- 左侧:会话列表(可新建/切换/删除)
- 右侧:消息区(用户消息右对齐,AI 消息左对齐)+ 底部输入框 + 发送按钮
- 发送:POST `/ai/chat/session/{sessionId}/message`,等待返回后追加消息到界面(非流式)
- 切换会话:GET `/ai/chat/session/{sessionId}`,渲染历史消息
- 安全渲染:用 jQuery `.text()` 而非 `.html()`,避免 XSS

## 5. 数据结构(Redis)

| Key 模式 | 类型 | 说明 |
|----------|------|------|
| `ai:chat:session:{sessionId}:meta` | Hash | userId, title, createTime, updateTime |
| `ai:chat:session:{sessionId}:msgs` | List | JSON 字符串数组,每项为 ChatMessage |
| `ai:chat:sessions:{userId}` | ZSet | member=sessionId,score=updateTime,用于列表排序 |

**持久化**:依赖 Redis 的 RDB/AOF(部署时配置)。本期不实现"过期清理",后续可加 TTL 或定时任务。

## 6. 配置与密钥管理

### application.yml 新增
```yaml
# Redis(新增)
spring:
  data:
    redis:
      host: ${REDIS_HOST:127.0.0.1}
      port: ${REDIS_PORT:6379}
      password: ${REDIS_PASSWORD:}
      database: ${REDIS_DB:0}

# AI 对话(新增)
ai:
  chat:
    base-url: https://open.bigmodel.cn/api/paas/v4/
    api-key: ${ZHIPU_API_KEY:}
    model: glm-5.2
    history-rounds: 10
```

### 密钥不入库策略
- `api-key` 用 `${ZHIPU_API_KEY:}` 占位,真实值通过环境变量注入
- 新增 `application-local.yml`(可选,本地开发用,放真实 key)→ 加入 `.gitignore`
- `.gitignore` 新增:`application-local.yml`、`*.local.yml`、`.env`
- README/JOURNAL 说明:启动前 `export ZHIPU_API_KEY=xxx`

## 7. 测试策略(TDD 顺序)

### 测试基础设施
- 在 `ai-tool-coding-ruoyi-system` 的 pom 引入 `spring-boot-starter-test`(test scope,含 JUnit 5 + Mockito + AssertJ)
- 建包 `src/test/java/com/ruoyi/system/service/ai/`

### TDD 顺序(红-绿-重构)

| 步骤 | 测试类 | 被测目标 | Mock 依赖 | 说明 |
|------|--------|----------|-----------|------|
| 1 | `IntentRouterTest` | IntentRouter | 无 | 纯逻辑起点,验证关键词路由 |
| 2 | `NoticeFetcherTest` | NoticeFetcher | SysNoticeMapper | 验证概述格式、空结果、截断 |
| 3 | `ChatContextBuilderTest` | ChatContextBuilder | 无 | 验证历史截断、概述拼接位置 |
| 4 | `RedisChatSessionStoreTest` | RedisChatSessionStore | StringRedisTemplate(含 opsForHash/opsForList/opsForZSet) | 验证 key 设计、用户隔离校验、CRUD |
| 5 | `ChatServiceTest` | ChatService | ChatSessionStore, IntentRouter, NoticeFetcher, ChatContextBuilder, AiChatClient | 验证编排、用户隔离、AI 失败兜底、概述失败兜底 |
| 6 | `AiChatControllerTest` | AiChatController | ChatService | MockMvc 验证接口契约 |
| 7 | (手动) | SpringAiChatClient | 真实智谱 API | 集成验证,需真实 key,不在自动化测试中 |

### 第一个测试( IntentRouterTest )用例
```
输入"有哪些通知公告?"      → QUERY_NOTICE
输入"帮我看看最近的公告"    → QUERY_NOTICE
输入"系统里有没有通知?"     → QUERY_NOTICE
输入"notice 列表"          → QUERY_NOTICE
输入"今天天气怎么样?"      → NORMAL_CHAT
输入"帮我写段 Java 代码"    → NORMAL_CHAT
输入""(空)                → NORMAL_CHAT
输入"   "(纯空白)         → NORMAL_CHAT
```

## 8. 风险与缓解

| 风险 | 影响 | 缓解 |
|------|------|------|
| **Spring AI 与 Spring Boot 4.1.0 不兼容** | 阻断 | 实施首日第一步验证。若不兼容,fallback:自写 `AiChatClient` 接口 + JDK HttpClient 直接调智谱 OpenAI 兼容 REST API(接口标准,不依赖 Spring AI)。可扩展性通过接口保证 |
| Redis 未持久化导致重启丢历史 | 数据丢失 | 部署文档说明配置 RDB/AOF;spec 标注本期 Redis 为"主存储",后续可迁 MySQL |
| 关键词路由误判 | 体验 | 本期接受;接口稳定后可升级正则/小模型分类 |
| 公告 content 含 HTML 导致概述混乱 | 显示 | NoticeFetcher 去除 HTML 标签后再截断 |
| API Key 误提交 | 安全 | .gitignore + 环境变量;实施时检查 git diff 不含 key |
| AI 响应慢/超时 | 体验 | AiChatClient 设超时(如 30s);ChatService 捕获异常返回友好提示 |
| XSS(用户输入/AI 输出渲染) | 安全 | 前端 `.text()` 渲染;后端不主动转义(保持原文存储) |

## 9. 实施顺序概览

(详细步骤由 writing-plans skill 生成,此处仅概览)

1. **验证 Spring AI 兼容性**(spike):最小 demo 确认 Spring AI 能在 Spring Boot 4.1.0 下调用智谱;不行则走 fallback
2. **搭测试基础设施**:引入 spring-boot-starter-test,跑通空测试
3. **TDD 步骤 1-7**(按第 7 节顺序):每个模块先写测试再写实现
4. **引入 Redis 依赖与配置**:spring-boot-starter-data-redis + RedisTemplate 配置
5. **Controller + 前端**:串联界面
6. **手动集成验证**:真实 key 跑通端到端
7. **收尾**:.gitignore、配置文档、JOURNAL 记录
