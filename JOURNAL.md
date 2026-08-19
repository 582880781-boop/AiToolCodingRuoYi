Day 1: 与 CC 沙箱机制的搏斗与 REPL 的觉醒
1. 问题描述与卡点（卡了两小时）

今天在让 CC (DeepSeek-v4-pro 模型) 跑 Spring Boot 的单元测试时，流程突然卡死。CC 报出了一个让我摸不着头脑的错误：“测试通过，但沙箱拦截了 mvn 网络”。

一开始我以为是自己的 pom.xml 配错了，或者是测试代码本身有 Bug，反反复复让 CC 修改代码，但每次都在运行测试这一步卡住，整整卡了快两个小时。CC 陷入了“改代码 -> 跑测试 -> 被拦截 -> 以为代码有错 -> 再改代码”的死循环。DeepSeek 在这个循环中显得有些盲目，它并没有意识到问题出在环境层面，而不是代码层面。
2. 排查与思考

我意识到不能再让 AI 盲人摸象了，于是停下来查阅了 Claude CLI 的官方文档。这才恍然大悟：CC 在执行终端命令（通过其内部的 execute_command 工具）时，默认会开启一个安全沙箱环境，严格限制该命令的网络访问权限。

而 Maven 在运行时，默认会去尝试连接 Maven Central 校验或下载依赖。这就触碰了 CC 沙箱的安全红线，导致网络被拦截。虽然测试的逻辑本身是对的，但构建过程被强制阻断了。
3. 解决过程

找到根因后，我总结了三种破局方案，并最终选择了最适合当前阶段的解法：

     方案一（预下载离线）：我先退出 CC，在 Mac 原生终端手动执行了 mvn clean install -DskipTests 把所有依赖全下到本地。然后回到 CC，告诉它加上 -o (offline) 离线参数再跑测试，顺利通过。
     方案二（配置权限白名单）：在项目的 .claude/settings.json 文件中配置 permissions.allow，将 Bash(mvn test) 等命令加入白名单，允许其绕过部分限制。
     方案三（! 前缀手动接管）⭐️：这是最让我惊喜的发现。在 CC 的交互界面 (REPL) 中，如果输入以 ! (英文感叹号) 开头的命令，CC 不会将其发送给 AI 模型去理解，而是直接在系统终端层面执行该命令。
    我直接在对话框输入：!mvn -pl ai-tool-coding-ruoyi-system test -Dtest=SmokeTest -am。这相当于我作为人类强行接管了控制权，绕过了 CC Agent 的自动化工具层和沙箱限制，手动触发了一次测试。

4. 认知变化（原来还能这样）

这是本次笔试让我感觉“原来还能这样”的高光时刻。

但今天遇到沙箱拦截后，我学会了使用 ! 前缀语法。我突然意识到，CC 是一个支持人类随时接管控制权的混合工作流系统。AI 并不是完全的黑盒，当它的自动化工具链（尤其是安全限制）成为阻碍时，开发者可以通过 REPL 语法直接切入系统底层进行干预。
5. 反思与总结

这次踩坑让我深刻认识到：驾驭 AI 工具，不仅仅是学会写 Prompt，更要理解它的底层安全边界和工具机制。DeepSeek 模型在 CC 框架下，遇到环境级别的报错时，缺乏自我诊断环境的能力（它只会在代码里找原因）。这时候，工程师的判断力和对工具底层机制的掌握，才是打破僵局的关键。

---

## AI 对话功能实现记录(Day 2, feature/ai-chat 分支)

### 功能概述
为 RuoYi 衍生项目 AiToolCodingRuoYi 增加 AI 对话功能:多会话管理(类 ChatGPT)、关键词路由 + 结构化查询(用户问"通知公告"时 AI 查库返回概述)、非流式一次性返回。模型用智谱 GLM glm-5.2,通过 OpenAI 兼容端点调用。

### 关键决策
1. **Redis 存储问答历史**:三 key 设计(meta Hash / msgs List / sessions ZSet),按 userId 隔离会话。TTL 7 天自动清理。
2. **Spring AI fallback → JDK HttpClient**:原计划用 Spring AI,但兼容性风险高,改用 JDK HttpClient 直接调智谱 OpenAI 兼容端点(/chat/completions, Bearer api-key)。AiChatClient 接口 + HttpAiChatClient(生产)/ MockChatClient(测试替身)。
3. **无状态调用**:每次请求显式接收历史消息列表,不在服务端实例缓存上下文。ChatContextBuilder.build(history, overview) 每次重建。
4. **AiConfig 装配决策**:api-key 空 → MockChatClient(本地无 key 可启动);非空 → HttpAiChatClient(智谱 GLM)。密钥用 ${ZHIPU_API_KEY:} 环境变量,不入库(.gitignore 保护 application-local.yml/.env)。
5. **可测试性**:ChatService 显式接收 userId 参数(非内部调 ShiroUtils),Controller 层调 ShiroUtils.getUserId() 传入。
6. **意图路由**:IntentRouter 关键词匹配(含"通知"/"公告" → QUERY_NOTICE),NoticeFetcher 查 sys_notice 表返回概述拼入上下文。
7. **前端 XSS 防御**:Thymeleaf + jQuery,所有文本经 escapeHtml($('<div>').text(s).html()) 转义,无 innerHTML 直接注入。

### 验证结果
- 单元测试:system 模块全绿(Tests run: 30, Failures: 0, Errors: 0, Skipped: 0),覆盖 IntentRouter(4)/NoticeFetcher(3)/ChatContextBuilder(5)/RedisChatSessionStore(6)/MockChatClient(1)/ChatService(8)/HttpAiChatClient(2)/SmokeTest(1)。共 12 个 task,TDD 红灯→绿灯节奏。
- admin 模块 Task 8(AiChatController)3 测试因沙箱 mockStatic 限制 ERROR(Tests run: 3, Failures: 0, Errors: 3),非沙箱环境应通过,已记为已知限制。
- 编译:7 模块全部 BUILD SUCCESS(reactor 顺序:ruoyi/common/system/framework/quartz/generator/admin,仅 admin 测试阶段因 mockStatic 失败)。
- 端到端手动验证(Redis 启动/API Key/菜单 SQL/spring-boot:run/浏览器测试清单):需在非沙箱环境完成,详见 task-12-brief.md Step 1-5。

### 已知限制
1. **非流式**:一次性返回完整响应,无打字机效果。后续可扩展 SSE 流式。
2. **关键词路由**:IntentRouter 基于关键词匹配,非语义理解。复杂问句可能误判意图。
3. **历史窗口**:ChatContextBuilder.MAX_HISTORY=20,超过截断最近 20 条。
4. **单会话单轮**:sendMsg 同步等待 AI 返回,无并发/排队。
5. **菜单 parent_id**:ai_chat_menu.sql 的 parent_id=0(顶级),需按 RuoYi 实际菜单树调整(挂"系统工具"下)。
6. **Task 8 测试沙箱限制**:mockStatic 需 inline mock maker self-attach,沙箱拦截(Could not self-attach to current VM)。非沙箱环境应通过。

### 任务清单(12 个 task)
Task 1 测试基础设施 → Task 2 IntentRouter → Task 3 NoticeFetcher → Task 4 ChatContextBuilder → Task 5 RedisChatSessionStore → Task 6 AiChatClient+Mock → Task 7 ChatService 编排 → Task 8 AiChatController → Task 9 HttpAiChatClient → Task 10 配置外部化+AiConfig → Task 11 前端聊天页+菜单SQL → Task 12 端到端验证(本记录)。