Day 1: 与 CC 沙箱机制的搏斗与 REPL 的觉醒
1. 问题描述与卡点

今天在让 CC (glm 模型) 跑 Spring Boot 的单元测试时，流程突然卡死。CC 报出了一个让我摸不着头脑的错误：“测试通过，但沙箱拦截了 mvn 网络”。

一开始我以为是自己的 pom.xml 配错了，或者是测试代码本身有 Bug，反反复复让 CC 修改代码，但每次都在运行测试这一步卡住，整整卡了快两个小时。CC 陷入了“改代码 -> 跑测试 -> 被拦截 -> 以为代码有错 -> 再改代码”的死循环。glm 在这个循环中显得有些盲目，它并没有意识到问题出在环境层面，而不是代码层面。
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
Day 1.1: 消失的 HttpServletRequest 与 Thymeleaf 的版本暗坑
1. 问题描述与卡点

本地 Spring Boot 项目启动成功了，但在网页端点击“AI 对话”菜单时，页面一直转圈无反应。IDEA 控制台爆出长长的报错栈，核心错误为：
org.thymeleaf.exceptions.TemplateInputException: An error happened during template parsing (template: "class path resource [templates/ai/chat.html]")
我当时有点生气地质问 CC：“你不是做测试了吗？为什么出现这么明显的问题？”
2. 根因分析与 CC 的自我诊断

CC 的回答让我非常惊喜，它没有狡辩，而是给出了极其精准的工程级诊断：

     直接原因：CC 在生成 chat.html 时，使用了 ${#httpServletRequest.getContextPath()} 来获取项目上下文路径。但在 Thymeleaf 3.1+（Spring Boot 3/4.x 使用）中，出于安全原因（CVE 漏洞修复），#httpServletRequest 这个表达式对象已经被彻底移除了。渲染期解析到 null，导致抛出 EL1011E 错误。
     为什么自动化测试没抓到？（绝妙的反思）：CC 诚实回答了它的 Task 设计缺陷。它说明之前的单测只覆盖了 Java 层的编译和逻辑，而模板的运行时渲染只有在浏览器发起真实 HTTP 请求时才会触发。CC 的沙箱环境跑不了应用，也没有浏览器，所以无论单测怎么跑都碰不到 Thymeleaf 的渲染问题。这部分注定只能靠端到端的手动测试来抓。

3. 解决过程（原来还能这样）

我原本以为直接把 #httpServletRequest 换成硬编码的 / 就行了，但 CC 的修复策略远比我想的严谨：

    参考现有规范：CC 没有瞎猜，它主动去检索了 RuoYi 项目中现有的模板文件，发现 RuoYi 所有页面都统一使用 [[@{/}]]（Thymeleaf Link 表达式，3.1 兼容）来获取路径。
    等价复刻语义：CC 发现 [[@{/}]] 返回的是带尾斜杠的 /，而原代码中后续的 URL 拼接是 ctx + '/ai/chat/sessions'（自带前导斜杠）。如果直接替换，会拼成 //ai/chat/...，导致浏览器解析到错误的 host。
    精准修复：CC 将 chat.html 中的 var ctx = [[${#httpServletRequest.getContextPath()}]] 修改为 var ctx = [[@{/}]].replace(/\/$/, '')。通过正则去除尾斜杠，完美等价复刻了 getContextPath() 的语义，原有的 URL 拼接代码一行都不用改。

4. 学到的东西与注意事项

   AI 生成代码存在“版本幻觉”：DeepSeek 虽然能力强，但它的训练数据里混杂了各种版本的框架代码。它很容易在新版本项目中，写出老版本甚至已废弃的 API 调用（如 Thymeleaf 2.x 的写法）。
   运行时与编译时的边界：单测能挡住逻辑错误，但挡不住视图渲染、配置加载等运行时问题。必须重视端到端的手动验证。
   引导 AI 参考现有规范：当遇到框架不兼容时，最好的 Prompt 策略是让 AI 去找“项目里其他能跑通的代码是怎么写的”。这比让 AI 凭空猜测修复方案靠谱得多，能有效保证项目代码风格的一致性。

Day 1.2: 挥之不去的 415 与 target/classes 的滞后陷阱

1. 现象与卡点

Day 1.1 的 Thymeleaf 报错修好后，页面能正常打开了。但输入“你好”点发送，又炸了——IDEA 控制台报：
org.springframework.web.HttpMediaTypeNotSupportedException: Content-Type 'application/x-www-form-urlencoded;charset=UTF-8' is not supported
浏览器响应 {"msg":"Content-Type 'application/x-www-form-urlencoded;charset=UTF-8' is not supported","code":500}，页面一直转圈无回复。

2. 根因第一层：$.post 与 @RequestBody 的 Content-Type 错配

诊断很直接：后端 createSession 用 @RequestBody Map<String,String>，只接受 application/json；前端 newSession() 用的是 jQuery 的 $.post，它默认 Content-Type 是 application/x-www-form-urlencoded（即便 data 传的是 JSON 字符串，jQuery 也不会改 content-type）。错配 → 415。

对比 sendMsg() 用的是 $.ajax 且显式设了 contentType:'application/json'（正确）。newSession 漏了。这是 Task 11 brief 的缺陷——写 brief 时 newSession 直接用了 $.post，没设 json content-type。

修复：把 newSession 的 $.post 改成 $.ajax + contentType:'application/json'，与 sendMsg 风格一致。源码层面，这版新 JS 不可能再发 form-urlencoded。

3. 转折：改了 src，硬刷新，415 还在

改完 src 的 chat.html，硬刷新（Cmd+Shift+R）。打开 DevTools 看 Network——那条 /ai/chat/session 请求的 Content-Type 居然还是 application/x-www-form-urlencoded！按理新 JS（$.ajax + contentType:'application/json'）绝不可能产生这个 content-type。说明浏览器加载的还是旧的 $.post 版 JS。

此时立刻意识到：问题不在浏览器缓存，而在**应用根本没在读 src 里的新模板**。

4. 根因第二层（真正的“为什么”）：target/classes 滞后于 src

直接 grep 了 target/classes/templates/ai/chat.html（编译副本），行 60 还是 $.post——旧内容。真相大白：

- 之前跑 mvn install -DskipTests 时，src 的 chat.html 还是 Task 11 原始 brief 内容（含 $.post），被拷贝进了 target/classes。
- 之后在 src 改了三处（Thymeleaf 的 @{/}、newSession 的 $.ajax、补删除 UI），但只动了 src，**没有重新编译**。
- spring-boot:run 启动的应用，读模板走 classpath，优先 target/classes（编译副本）而非 src。pom 里虽有 <addResources>true</addResources>，但它没把后续编辑同步过去（监听未触发或时序问题）。
- 结果：Thymeleaf cache:false 每次请求重读模板，读到的却是 target/classes 里那份旧的 $.post 版 → 无论怎么刷浏览器，跑的都是旧 JS → 415 挥之不去。

（顺带解释了 Day 1.1 为何 Thymeleaf 修复“刷新就生效”：那次恰好 addResources 同步了 ctx 那一处到 target/classes；但 newSession 的改动它没同步。同一机制时好时坏，更说明 addResources 不可靠。）

5. 解决：直接同步编译副本

没走 mvn install（慢），而是直接把 src 的修复版拷到 target/classes：
cp ai-tool-coding-ruoyi-admin/src/main/resources/templates/ai/chat.html ai-tool-coding-ruoyi-admin/target/classes/templates/ai/chat.html

拷完 grep target/classes 校验：行 79 是 $.ajax、行 63 是 deleteSession、无 $.post、无 #httpServletRequest——三处修复全到位。

再硬刷新浏览器，点“+ 新会话”成功创建（无 415），发“你好”也正常走 AI 回复。问题彻底解决。

6. 教训与注意事项

- **target/classes 是“编译副本”，不是 src 的实时镜像**：改了 src/main/resources 下的资源（模板、配置），若没重编译或重启，应用读的还是旧的 target/classes。这是 Spring Boot 开发的一个隐蔽陷阱。
- **addResources / devtools 不可迷信**：pom 配的 <addResources>true</addResources> 本应监听 src 变更并同步，但实际时灵时不灵。改了资源后，要么 mvn compile 重新拷贝，要么手动 cp 同步，要么重启应用——别指望它一定生效。
- **DevTools Network 看 Content-Type 是快速判 JS 新旧的利器**：新 JS 必发 application/json，旧 JS 才发 form-urlencoded。一看 Content-Type 就知道浏览器加载的是哪版 JS，不用猜。
- **同一调试会话连撞三个 brief 缺陷**：Thymeleaf 3.1 移除 #httpServletRequest、newSession 漏设 json content-type、删除会话 UI 压根没写。这些都是运行时/前端问题，沙箱单测碰不到，只能靠端到端手动验证抓。说明 Task 11 这种“无单测无编译”的前端任务，brief 评审时应额外审前端 API 契约（content-type、HTTP 方法）与测试清单的覆盖度。
- **规避复发**：改 src/main/resources 下任何资源后，立即 mvn compile 或手动 cp 到 target/classes，再刷新浏览器；别依赖 addResources 自动同步。

---

## Day 2: superpowers vibeCoding 的成本与适用边界（8 月 20 日，开发第二天）

### 1. 直观感受

用 superpowers 做 vibeCoding 这两天，最直接的感受是：**它考虑得很周到**。从 brainstorm → 写 plan → SDD 逐任务派 implementer / reviewer → 端到端验证，流程环环相扣；brief / report / progress 账本全程留痕，每个决策都有据可查。对于复杂业务、大规模重构、或者进入陌生领域（我对 RuoYi 不熟、对 Thymeleaf 3.1 的 breaking change 也不熟），这套流程能逼着我把需求和边界想清楚，而不是一头扎进代码里瞎写。

### 2. token 成本（真实账单）

但代价是 **token 烧得飞快**。仅 8 月 18 日半天，按量付费的 GLM-5.2 就耗费超过 100 元。SDD 每个任务要派 implementer subagent + reviewer subagent，加上 controller 自己读 brief / report / diff、跑沙箱变通方案（反复 mvn、grep、Read），一轮 task 动辄几万 token。12 个 task 跑下来，加上中间的沙箱搏斗和端到端验证修复，总开销相当可观。

### 3. 适用边界

因此 superpowers 不是万能锤，要分场景用：

- **适合**：复杂业务逻辑（如这次的 AI 对话：多会话 + 关键词路由 + 结构化查询 + Redis 持久化 + 用户隔离，牵涉多个模块协作）、大规模重构、陌生领域探路、需要可审计的决策留痕。
- **不适合**：简单 CRUD、写文档、时间紧迫的任务、token 预算有限的活。

### 4. 后续策略

以后开发里我会分层用：

- **复杂业务 / 重构 / 新领域** → 上 superpowers，享受它的周到与留痕。
- **简单 CRUD / 文档 / 赶时间 / 预算紧** → 直接写，不走 superpowers 流程，省 token。

工具是放大镜，不是万能药。判断清楚任务的复杂度和预算，再决定要不要启动这套重流程。

## 认知迭代：从“堆砌规则”到“管理 AI 注意力”

Day 2 碰撞与反思：
今天我让 CC 生成了 framework-version-guard 和 ruoyi-architect 两个 Skill 文件，为的是因为防止出现之前 Thymeleaf 版本幻觉和多模块包路径错误的问题。在写skill的过程中我意识到一个新问题：如果以后把所有踩过的坑都写成单独的 Skill 文件，会导致文件数量爆炸。CC 每次启动时，系统提示词会被大量碎片化文件填满，这不仅无谓地消耗 Token 预算，更危险的是会导致  模型在长上下文下“注意力分散”。

我查阅了 LLM 的注意力机制原理，发现 AI 在处理零散的长上下文时，极易出现“迷失在中间”效应，导致核心规则被忽略。

认知转变与工程实践：
我明白了驾驭 AI 就像管理团队，规矩不是越多越好，而是要抓大放小。为此，我确立了以下 AI 工作流编排规范：

    合并同类项（单一事实来源）：我果断将零散的约束合并为一个 project-conventions.md，作为项目的“单一事实来源宪法”。剔除 AI 本来就懂的废话常识，只保留容易踩坑的“反直觉”规则。这种结构化的单文档让 AI 能一次性看到完整的约束全景，不仅规则遵循率大幅提升，也降低了后续的维护成本。
    我将核心架构约束放 .claude/skills/ 作为“被动记忆”自动注入

总结：
这种从“堆砌规则”到“精细化管理上下文空间”的认知转变，让我真正理解了如何低成本、高效率地编排 AI 工作流。设计 AI 工作流不仅是写好 Prompt，更是对 AI 注意力的调度与分配。