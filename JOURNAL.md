# Day-by-day 流水账

## Day 1.1: 与 CC 沙箱机制的搏斗与 REPL 的觉醒
### 1. 问题描述与卡点

今天在让 CC (glm 模型) 跑 Spring Boot 的单元测试时，流程突然卡死。CC 报出了一个让我摸不着头脑的错误：“测试通过，但沙箱拦截了 mvn 网络”。

一开始我以为是自己的 pom.xml 配错了，或者是测试代码本身有 Bug，反反复复让 CC 修改代码，但每次都在运行测试这一步卡住，整整卡了快两个小时。CC 陷入了“改代码 -> 跑测试 -> 被拦截 -> 以为代码有错 -> 再改代码”的死循环。glm 在这个循环中显得有些盲目，它并没有意识到问题出在环境层面，而不是代码层面。

### 2. 排查与思考

我意识到不能再让 AI 盲人摸象了，于是停下来查阅了 Claude CLI 的官方文档。这才恍然大悟：CC 在执行终端命令（通过其内部的 execute_command 工具）时，默认会开启一个安全沙箱环境，严格限制该命令的网络访问权限。

而 Maven 在运行时，默认会去尝试连接 Maven Central 校验或下载依赖。这就触碰了 CC 沙箱的安全红线，导致网络被拦截。虽然测试的逻辑本身是对的，但构建过程被强制阻断了。

### 3. 解决过程

找到根因后，我总结了三种破局方案，并最终选择了最适合当前阶段的解法：

- 方案一（预下载离线）：我先退出 CC，在 Mac 原生终端手动执行了 mvn clean install -DskipTests 把所有依赖全下到本地。然后回到 CC，告诉它加上 -o (offline) 离线参数再跑测试，顺利通过。
- 方案二（配置权限白名单）：在项目的 .claude/settings.json 文件中配置 permissions.allow，将 Bash(mvn test) 等命令加入白名单，允许其绕过部分限制。
- 方案三（! 前缀手动接管）⭐️：这是最让我惊喜的发现。在 CC 的交互界面 (REPL) 中，如果输入以 ! (英文感叹号) 开头的命令，CC 不会将其发送给 AI 模型去理解，而是直接在系统终端层面执行该命令。
  - 我直接在对话框输入：`!mvn -pl ai-tool-coding-ruoyi-system test -Dtest=SmokeTest -am`。这相当于我作为人类强行接管了控制权，绕过了 CC Agent 的自动化工具层和沙箱限制，手动触发了一次测试。

### 4. 认知变化（原来还能这样）

这是本次笔试让我感觉“原来还能这样”的高光时刻。

但今天遇到沙箱拦截后，我学会了使用 ! 前缀语法。我突然意识到，CC 是一个支持人类随时接管控制权的混合工作流系统。AI 并不是完全的黑盒，当它的自动化工具链（尤其是安全限制）成为阻碍时，开发者可以通过 REPL 语法直接切入系统底层进行干预。

### 5. 反思与总结

这次踩坑让我深刻认识到：驾驭 AI 工具，不仅仅是学会写 Prompt，更要理解它的底层安全边界和工具机制。glm 模型在 CC 框架下，遇到环境级别的报错时，缺乏自我诊断环境的能力（它只会在代码里找原因）。这时候，工程师的判断力和对工具底层机制的掌握，才是打破僵局的关键。

---

## Day 1.2: 消失的 HttpServletRequest 与 Thymeleaf 的版本暗坑
### 1. 问题描述与卡点

本地 Spring Boot 项目启动成功了，但在网页端点击“AI 对话”菜单时，页面一直转圈无反应。IDEA 控制台爆出长长的报错栈，核心错误为：

```
org.thymeleaf.exceptions.TemplateInputException: An error happened during template parsing (template: "class path resource [templates/ai/chat.html]")
```

我当时有点生气地质问 CC：“你不是做测试了吗？为什么出现这么明显的问题？”

### 2. 根因分析与 CC 的自我诊断

CC 的回答让我非常惊喜，它没有狡辩，而是给出了极其精准的工程级诊断：

- **直接原因**：CC 在生成 chat.html 时，使用了 ${#httpServletRequest.getContextPath()} 来获取项目上下文路径。但在 Thymeleaf 3.1+（Spring Boot 3/4.x 使用）中，出于安全原因（CVE 漏洞修复），#httpServletRequest 这个表达式对象已经被彻底移除了。渲染期解析到 null，导致抛出 EL1011E 错误。
- **为什么自动化测试没抓到？（绝妙的反思）**：CC 诚实回答了它的 Task 设计缺陷。它说明之前的单测只覆盖了 Java 层的编译和逻辑，而模板的运行时渲染只有在浏览器发起真实 HTTP 请求时才会触发。CC 的沙箱环境跑不了应用，也没有浏览器，所以无论单测怎么跑都碰不到 Thymeleaf 的渲染问题。这部分注定只能靠端到端的手动测试来抓。

### 3. 解决过程（原来还能这样）

我原本以为直接把 #httpServletRequest 换成硬编码的 / 就行了，但 CC 的修复策略远比我想的严谨：

- **参考现有规范**：CC 没有瞎猜，它主动去检索了 RuoYi 项目中现有的模板文件，发现 RuoYi 所有页面都统一使用 [[@{/}]]（Thymeleaf Link 表达式，3.1 兼容）来获取路径。
- **等价复刻语义**：CC 发现 [[@{/}]] 返回的是带尾斜杠的 /，而原代码中后续的 URL 拼接是 ctx + '/ai/chat/sessions'（自带前导斜杠）。如果直接替换，会拼成 //ai/chat/...，导致浏览器解析到错误的 host。
- **精准修复**：CC 将 chat.html 中的 var ctx = [[${#httpServletRequest.getContextPath()}]] 修改为 var ctx = [[@{/}]].replace(/\/$/, '')。通过正则去除尾斜杠，完美等价复刻了 getContextPath() 的语义，原有的 URL 拼接代码一行都不用改。

### 4. 学到的东西与注意事项

- **AI 生成代码存在“版本幻觉”**：glm 虽然能力强，但它的训练数据里混杂了各种版本的框架代码。它很容易在新版本项目中，写出老版本甚至已废弃的 API 调用（如 Thymeleaf 2.x 的写法）。
- **运行时与编译时的边界**：单测能挡住逻辑错误，但挡不住视图渲染、配置加载等运行时问题。必须重视端到端的手动验证。
- **引导 AI 参考现有规范**：当遇到框架不兼容时，最好的 Prompt 策略是让 AI 去找“项目里其他能跑通的代码是怎么写的”。这比让 AI 凭空猜测修复方案靠谱得多，能有效保证项目代码风格的一致性。
## Day 1.3: 挥之不去的 415 与 target/classes 的滞后陷阱

### 1. 现象与卡点

Day 1.1 的 Thymeleaf 报错修好后，页面能正常打开了。但输入“你好”点发送，又炸了——IDEA 控制台报：

```
org.springframework.web.HttpMediaTypeNotSupportedException: Content-Type 'application/x-www-form-urlencoded;charset=UTF-8' is not supported
```

浏览器响应 {"msg":"Content-Type 'application/x-www-form-urlencoded;charset=UTF-8' is not supported","code":500}，页面一直转圈无回复。

### 2. 根因第一层：$.post 与 @RequestBody 的 Content-Type 错配

诊断很直接：后端 createSession 用 @RequestBody Map<String,String>，只接受 application/json；前端 newSession() 用的是 jQuery 的 $.post，它默认 Content-Type 是 application/x-www-form-urlencoded（即便 data 传的是 JSON 字符串，jQuery 也不会改 content-type）。错配 → 415。

对比 sendMsg() 用的是 $.ajax 且显式设了 contentType:'application/json'（正确）。newSession 漏了。这是 Task 11 brief 的缺陷——写 brief 时 newSession 直接用了 $.post，没设 json content-type。

修复：把 newSession 的 $.post 改成 $.ajax + contentType:'application/json'，与 sendMsg 风格一致。源码层面，这版新 JS 不可能再发 form-urlencoded。

### 3. 转折：改了 src，硬刷新，415 还在

改完 src 的 chat.html，硬刷新（Cmd+Shift+R）。打开 DevTools 看 Network——那条 /ai/chat/session 请求的 Content-Type 居然还是 application/x-www-form-urlencoded！按理新 JS（$.ajax + contentType:'application/json'）绝不可能产生这个 content-type。说明浏览器加载的还是旧的 $.post 版 JS。

此时立刻意识到：问题不在浏览器缓存，而在**应用根本没在读 src 里的新模板**。

### 4. 根因第二层（真正的“为什么”）：target/classes 滞后于 src

直接 grep 了 target/classes/templates/ai/chat.html（编译副本），行 60 还是 $.post——旧内容。真相大白：

- 之前跑 mvn install -DskipTests 时，src 的 chat.html 还是 Task 11 原始 brief 内容（含 $.post），被拷贝进了 target/classes。
- 之后在 src 改了三处（Thymeleaf 的 @{/}、newSession 的 $.ajax、补删除 UI），但只动了 src，**没有重新编译**。
- spring-boot:run 启动的应用，读模板走 classpath，优先 target/classes（编译副本）而非 src。pom 里虽有 <addResources>true</addResources>，但它没把后续编辑同步过去（监听未触发或时序问题）。
- 结果：Thymeleaf cache:false 每次请求重读模板，读到的却是 target/classes 里那份旧的 $.post 版 → 无论怎么刷浏览器，跑的都是旧 JS → 415 挥之不去。

（顺带解释了 Day 1.1 为何 Thymeleaf 修复“刷新就生效”：那次恰好 addResources 同步了 ctx 那一处到 target/classes；但 newSession 的改动它没同步。同一机制时好时坏，更说明 addResources 不可靠。）

### 5. 解决：直接同步编译副本

没走 mvn install（慢），而是直接把 src 的修复版拷到 target/classes：

```bash
cp ai-tool-coding-ruoyi-admin/src/main/resources/templates/ai/chat.html ai-tool-coding-ruoyi-admin/target/classes/templates/ai/chat.html
```

拷完 grep target/classes 校验：行 79 是 $.ajax、行 63 是 deleteSession、无 $.post、无 #httpServletRequest——三处修复全到位。

再硬刷新浏览器，点“+ 新会话”成功创建（无 415），发“你好”也正常走 AI 回复。问题彻底解决。

### 6. 教训与注意事项

- **target/classes 是“编译副本”，不是 src 的实时镜像**：改了 src/main/resources 下的资源（模板、配置），若没重编译或重启，应用读的还是旧的 target/classes。这是 Spring Boot 开发的一个隐蔽陷阱。
- **addResources / devtools 不可迷信**：pom 配的 <addResources>true</addResources> 本应监听 src 变更并同步，但实际时灵时不灵。改了资源后，要么 mvn compile 重新拷贝，要么手动 cp 同步，要么重启应用——别指望它一定生效。
- **DevTools Network 看 Content-Type 是快速判 JS 新旧的利器**：新 JS 必发 application/json，旧 JS 才发 form-urlencoded。一看 Content-Type 就知道浏览器加载的是哪版 JS，不用猜。
- **同一调试会话连撞三个 brief 缺陷**：Thymeleaf 3.1 移除 #httpServletRequest、newSession 漏设 json content-type、删除会话 UI 压根没写。这些都是运行时/前端问题，沙箱单测碰不到，只能靠端到端手动验证抓。说明 Task 11 这种“无单测无编译”的前端任务，brief 评审时应额外审前端 API 契约（content-type、HTTP 方法）与测试清单的覆盖度。
- **规避复发**：改 src/main/resources 下任何资源后，立即 mvn compile 或手动 cp 到 target/classes，再刷新浏览器；别依赖 addResources 自动同步。

---

## Day 2.1: superpowers vibeCoding 的成本与适用边界（8 月 20 日，开发第二天）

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

## Day 2.2 碰撞与反思：

今天我让 CC 生成了 framework-version-guard 和 ruoyi-architect 两个 Skill 文件，为的是因为防止出现之前 Thymeleaf 版本幻觉和多模块包路径错误的问题。在写skill的过程中我意识到一个新问题：如果以后把所有踩过的坑都写成单独的 Skill 文件，会导致文件数量爆炸。CC 每次启动时，系统提示词会被大量碎片化文件填满，这不仅无谓地消耗 Token 预算，更危险的是会导致  模型在长上下文下“注意力分散”。

我查阅了 LLM 的注意力机制原理，发现 AI 在处理零散的长上下文时，极易出现“迷失在中间”效应，导致核心规则被忽略。

### 认知转变与工程实践

我明白了驾驭 AI 就像管理团队，规矩不是越多越好，而是要抓大放小。为此，我确立了以下 AI 工作流编排规范：

- **合并同类项（单一事实来源）**：我果断将零散的约束合并为一个 project-conventions.md，作为项目的“单一事实来源宪法”。剔除 AI 本来就懂的废话常识，只保留容易踩坑的“反直觉”规则。这种结构化的单文档让 AI 能一次性看到完整的约束全景，不仅规则遵循率大幅提升，也降低了后续的维护成本。
- 我将核心架构约束放 .claude/skills/ 作为“被动记忆”自动注入

### 总结

这种从“堆砌规则”到“精细化管理上下文空间”的认知转变，让我真正理解了如何低成本、高效率地编排 AI 工作流。设计 AI 工作流不仅是写好 Prompt，更是对 AI 注意力的调度与分配。

## Day 2.3
在前几天的开发中，我发现每次让 CC 生成新功能，都需要我在对话框里反复啰嗦：“记得分模块放”、“别用老版本 Thymeleaf 语法”。这不仅低效，而且一旦我忘了提醒，glm 就会故态复萌引发 ClassNotFoundException。
为了解决这个问题，我利用 CC 的 .claude/commands/ 特性，编写了 /gen-ruoyi-api 宏命令。

### 设计思路

我将 RuoYi 多模块代码生成的标准作业流程（SOP）固化为一个 Markdown 模板。在这个模板中，我强制要求 CC 在动手前必须先去读取 .claude/skills/project-conventions.md（被动记忆），并明确指出各层代码的物理落点。

### 认知变化

这让我明白了 Skill 和 Command 的本质区别与协同效应：

- **Skill** 是项目的“宪法”，被动注入，起约束作用。
- **Command** 是“行动指南”，主动触发，起编排作用。

现在我只需要输入 /gen-ruoyi-api 通知公告，CC 就会像流水线一样精准产出符合架构规范的代码。通过把重复的架构约束固化为 SOP，我彻底解放了双手，真正实现了用工程化的方式驾驭 AI。

## Day 2.4【踩坑与升级：CC Hooks 配置的版本兼容性】

### 卡点

今天在配置 Thymeleaf 拦截 Hook 时，我按照最初的设想写好了 settings.local.json 并重启 CC，结果直接爆出了 Settings Error: Expected array, but received undefined，导致 CC 拒绝加载任何配置。

### 排查与解决

一开始我以为是 JSON 语法写错了，但仔细看 CC 的报错日志，发现它非常贴心地给出了最新的官方结构示例。原来当前版本的 CC 对 Hook 结构做了升级，要求 matcher 必须和 hooks 数组同级，且具体的命令需要包在 {"type": "command", "command": "xxx"} 结构体中。

我立刻按照错误提示中的 Example 格式，调整了 JSON 的嵌套层级：

```jsonc
// 旧格式（报错）
{"matcher": "...", "command": "..."}
// 新格式（通过）
{"matcher": "...", "hooks": [{"type": "command", "command": "..."}]}
```

### 认知变化

这次报错让我对 CC 有了新的认识——它是一个处于快速迭代中的工具，其底层配置规范（如 Hooks 的 JSON Schema）随时可能变动。但好在 CC 的错误提示机制非常完善，能够精准定位到哪一行、缺了什么字段，甚至直接给出官方示例。这让我明白，驾驭 AI 工具不仅要靠经验，更要善于利用它给出的错误反馈进行敏捷修正。
## Day 2.5
## 【CC 能力运用：赋予 AI“长期记忆”，实现跨会话自我进化】

在几天的开发中，我发现 glm 模型存在“金鱼记忆”问题：每次重启 CC 或开启新会话，它又会忘记之前踩过的坑（比如 Thymeleaf 3.1 的废弃语法），导致重复报错。虽然 skills 可以做静态约束，但我希望 AI 能像人类一样主动总结经验。

为此，我在 .claude/memory/ 目录下建立了记忆库，并编写了 /wrap-up 宏命令。每天开发结束前，我会触发该命令，让 CC 自己复盘今天遇到的耗时 Bug，并将“问题现象+解决方案”主动写入 lessons_learned.md。

认知变化：
这让我彻底领悟了 AI Agent 的核心架构：Context（上下文）决定智商，Memory（记忆）决定经验。

     Skills 是被动注入的“宪法”。
     Hooks 是强制执行的“护栏”。
     Memory 是 AI 主动读写的“经验库”。

通过这套机制，这个 AI 助手从第一天的“每次都犯同样的错”，进化到了第七天的“吃一堑长一智”，真正实现了工具的沉淀与自我成长。



# 你对 CC 的认知变化：第 1 天 vs 第 7 天，举具体例子
这个项目基于ruoyi，实际开发时间从8月19号下午开始，我简要说明这一两天使用claude进行vibeCoding的心理路程
第一天：由于之前公司有让使用claude进行辅助工作，所以有一定的底子，对claude中的技术点有些了解，对claude的信任程度还是很大的，此时我在试图“使用 AI 写代码”
第二天：这两天的下午在深入的使用claude，总之感觉，过程很爽，国内由于deepseek token价格升高，此项目claude 配合glm模型，效率还是很高的，在这比较短暂的时间，我学习到的事情还是较多的
1. CC 本质上是一个工作流编排引擎，受制于训练数据的影响，在基于真正的开发时，需要通过配置 .claude/ 目录，为 AI 构建物理世界的护栏和记忆
2. 此时我的心态变为了“设计系统让 AI 自动写好代码”
3. 到了此刻，基于我对于.claude/目录下的文件进行的配置，此时要再新增一个“系统公告”接口时，我不再手打长篇 Prompt。而是直接输入 /gen-ruoyi-api 系统公告（自定义 Command），claude会进行如下的流程：
    1. 首先读取 project-conventions.md（Skill 记忆），把 Controller 放进 admin 模块，Service 放进 system 模块
   2. 当它试图生成 HTML 时，我配置的 check_thymeleaf.sh（Hook 护栏）在后台默默扫描，一旦发现废弃语法立刻拦截报错，CC 只能自我纠正改用 [[@{/}]]。
   3. 写完代码后，主控 CC 将接口信息丢给 async-doc-writer（Subagent）去后台更新文档，自己继续帮我写前端，实现了异步多线程协作。
   4. 下班前，我敲下 /wrap-up，CC 自动复盘今天的坑，追加写入 memory/lessons_learned.md，实现了跨会话的经验沉淀。
4. 基于前面的回答，此时开发人员更像是AI 团队的管理者，此时重点关注上下文是否被污染、它的约束边界是否清晰
5. skills中的信息属于被动记忆，有时需要开发人员主动调用，AI 依然有概率忽略，我编写了 Shell 脚本配置在 PostToolUse 钩子中，每当 CC 试图修改 .yml 或 .html 文件，脚本会自动在后台用 grep 扫描危险关键字。一旦发现明文密码或废弃语法，脚本以非 0 状态码退出，CC 会立刻捕获到错误并自动重写修复，增强AI 代码安全性的掌控感
# 至少两件让你"原来还能这样"的事

1. 碰到沙箱拦截时，可以在跟claude交互时使用！，开发者可以通过 REPL 语法直接切入系统底层进行干预
2. 参考DAY1.2解决过程
3. 基于 Hook 的 DevSecOps 实践,虽然可以通过README，但无法从代码层面防止 AI 或开发者不小心把真实的 API Key 硬编码到 application.yml 中提交到 Git。此处可以通过hook机制，编写了 check_secrets.sh，在 CC 每次修改配置文件时自动触发，通过正则表达式扫描 api-key、password 等敏感字段。如果发现明文硬编码（未使用 ${} 占位符），脚本会以非 0 状态码退出并拦截 CC 的操作，这个实践让我把 DevSecOps 的安全防线左移到了 AI 编码阶段。通过 Thymeleaf 拦截 Hook 和敏感信息拦截 Hook 的组合，我真正为 AI 打造了一个“不合规代码绝对无法落盘”的安全开发环境。
4. Subagent 的异步解耦与上下文隔离
   在项目后期，代码写完后往往还需要生成 API 文档和 README。一开始我让主控 CC 一边写代码一边更新文档，结果发现 CC 的主上下文被大段的 Markdown 文本撑爆了，导致它后续写代码时频频断片，忘记了之前的业务逻辑。
    为了解决这个问题，我利用了 CC 的 Subagent 机制，创建了 async-doc-writer。这个子代理拥有完全独立的上下文空间。当主控 CC 完成代码编写后，只需把接口参数丢给这个 Subagent，并指示它“在后台更新文档”。
   认知变化： 这让我彻底明白了多 Agent 架构的精髓——异步解耦。主控 CC 是“前线指挥官”，负责核心业务逻辑的攻坚；而 Subagent 是“后勤部队”，在后台默默处理文档生成、日志分析等耗时且繁杂的任务。两者通过异步消息通信，既保护了主控的上下文不被污染，又大幅提升了并行开发效率。这种架构思维，完全颠覆了我对 AI 只能“一问一答”的单线程认知。
5. 以前在开发代码时，需要手动git diff 看一遍，然后写commit message，今天配置了/smart-commit 宏命令。我只需要输入这一个指令，CC 就会自动去分析代码的增删改查，理解我的业务意图，并自动生成符合 Conventional Commits 规范的中英双语 commit message，这种重复性高的流程固化为 Command，极大提升了工作速度
# 至少一件让你"这玩意还不行"的事
- **版本幻觉死板**：glm 模型在生成代码时，完全无视了项目 pom.xml 中明确的 Spring Boot 3.x 和 Thymeleaf 3.1 依赖，固执地使用了它训练数据中最常见、但早已过时的 2.x 语法（${#httpServletRequest}）。如果不加人为干预，它会每次都犯同样的错。
- **运行时测试缺失**：CC 的沙箱环境虽然能跑通 Java 单测，但根本无法验证视图层的运行时渲染。CC 在沙箱里把代码“跑通”了，就自信地认为任务完成，但实际上代码一旦到了真实浏览器请求阶段就彻底崩溃。
- **跨文件多模块的结构感知弱**：之前还发生过 ClassNotFoundException，CC 把 Controller 放在了 admin 模块，却把 Service 放错了包路径。这表明它在处理多模块物理目录时，缺乏人类工程师的全局空间感。

在使用 CC (配合 glm 模型) 的过程中，让我最头疼、也是让我觉得“这玩意还不行”的，是 AI 对运行时环境的完全盲区，以及严重的版本“幻觉”。

【事件回顾：转圈的 AI 对话页】
本地 Spring Boot 项目明明启动成功了，但当我在网页点击“AI 对话”菜单时，页面一直转圈死机，IDEA 控制台爆出长长的报错栈：

```
org.thymeleaf.exceptions.TemplateInputException: An error happened during template parsing (template: "class path resource [templates/ai/chat.html]")
Caused by: java.lang.IllegalStateException: Failed to introspect Class [com.ruoyi.web.controller.ai.AiChatController]...
```

我当时直接在 CLI 里质问 CC（Prompt 片段）：

> "本地启动成功后，我网页访问AI对话菜单，为什么idea报错... 网页AI对话菜单一直转圈，无反应，你不是做测试了吗，为什么出现这么明显的问题？"

CC 给我的回复承认了它的设计缺陷，它说：

> "诚实回答:这是我(controller)写 Task 11 brief 时的设计缺陷,叠加沙箱限制... #httpServletRequest 这个表达式对象在 Thymeleaf 3.1+ 里被移除了。我用的是老版 Thymeleaf 2.x 的写法,与本项目实际版本不符。"




【总结】
这件事让我彻底打破了对 AI 的盲目信任。CC + glm 的组合，在写业务逻辑时很快，但在跨文件架构约束、框架版本兼容、运行时环境验证方面“完全不行”。它只是一个没有“空间感”和“运行时直觉”的文本处理器，必须通过人类编写 Skills (规范约束) 和 Hooks (硬性拦截) 来为它建立物理世界的护栏。
# 再给一周你会怎么改进

1. 引入端到端 (E2E) 自动化验证
   - **痛点回顾**：CC 的沙箱只能跑 Java 单元测试，无法验证 Thymeleaf 模板的运行时渲染，导致页面转圈的 Bug 到了浏览器端才被发现。
   - **改进方案**：引入 Playwright 或 Selenium，编写简单的自动化 E2E 测试脚本。让 CC 在完成前后端代码编写后，自动调用脚本启动无头浏览器，访问目标页面并截图校验。这样可以将 CC 的验证能力从“编译级”提升到“运行时级”，彻底解决视图层幻觉问题。
2. 引入本地 RAG 与流式输出 (SSE)
   - **痛点回顾**：目前 AI 查询数据库公告的逻辑较为死板，且等待大模型响应时页面体验不佳，回答很慢，有时需要用户主动刷新页面才会显示回答内容
   - **改进方案**：
     1. 体验优化：将 HTTP 同步接口改为 SSE（Server-Sent Events）流式输出，让 AI 的回答像打字机一样逐字呈现，提升用户交互感知。
     2. 能力升级：引入简单的本地向量数据库（如 Chroma），将 RuoYi 系统的用户手册、API 文档切块向量化。当用户提问时，AI 先检索本地知识库，再结合数据库数据回答，让 AI 助手真正变成懂 RuoYi 业务的“专家”。
3. 完善沙箱环境的离线依赖闭环
   - **痛点回顾**：CC 沙箱拦截网络导致 mvn test 失败，需要手动干预。
   - **改进方案**：利用 Maven 的 mvn dependency:go-offline 命令，在项目初始化阶段编写一个预处理脚本，将所有依赖提前下载到本地仓库。并配置 CC 的环境变量，使其在沙箱内执行的所有 Maven 命令默认携带 -o (离线) 参数，打造一个完全断网也能顺畅跑测试的闭环开发环境。
4. 使得项目可以支撑多个大模型的调用，目前只支持glm-5.2，其他同学进行验收时，可能需要对相关文件和配置进行调整
# 可选项，「换个角色」思考（200~500 字）：让一个完全没碰过 CC 的同事（产品候选人 → 假设技术同事；技术候选人 → 假设产品/运营同事）开始用 CC做本职工作，你会给他配什么 skill / agent / hook？为什么？
## Agents & 「换个角色思考」

假设我是技术，让他做产品/运营

1. **Agent 配置：prd-challenger (产品需求找茬 Agent)**
   - 定位：产品经理用 CC 写完 PRD 后，呼叫这个 Agent。
   - 作用：扮演资深的开发负责人，专门挑产品文档里的逻辑漏洞。
   - Skill 配置：
     - 角色：资深技术架构师（PRD 审查模式）
     - 当被调用时，你需要对提供的 PRD 文档进行苛刻的技术审查：
       - 检查边界条件：如果用户断网怎么办？如果数据量达到 10 万级怎么办？
       - 检查数据闭环：这个按钮点击后的数据流向哪里？有没有埋点？
       - 检查逻辑冲突：是否与现有系统的权限体系冲突？输出格式：列出 3 个最致命的技术风险，并给出产品修改建议。

2. **Hook 配置：sensitive-word-guard (敏感词拦截 Hook)**
   - 定位：运营同事用 CC 写营销文案或发推文。
   - 作用：作为技术，你知道运营很容易写出违反广告法的词。
   - Hook 设计：配置一个 PreToolUse 或文件保存触发的 Hook。当 CC 试图保存 .md 或 .txt 文件时，自动调用一个简单的 Python/Node 脚本扫描文件内容。如果发现“最”、“第一”、“国家级”等绝对化用语，Hook 脚本返回非 0 退出码，阻断 CC 的保存操作，并提示 CC：“文案包含违禁词，请修改后重新生成”。

3. **Skill 配置：data-driven-copywriter (数据驱动文案生成器)**
   - 定位：运营写活动文案时没灵感。
   - Skill 设计：注入一段 Skill，让 CC 在生成文案前，必须先调用本地的 SQL 工具查询过去 7 天转化率最高的 3 款产品，然后基于真实数据来生成文案，而不是凭空捏造。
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
