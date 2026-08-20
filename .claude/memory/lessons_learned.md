# Lessons Learned（踩坑经验库）

> 本文件由开发复盘工作流追加维护，记录耗时 >20 分钟的卡点与终极解法。CC 开工时自动读取，避免重蹈覆辙。

## 1. Maven 沙箱网络拦截（Day 1.1，耗时 ~2h）

- **问题现象**：让 CC 跑 `mvn test`，报"测试通过，但沙箱拦截了 mvn 网络"，流程卡死，CC 陷入"改代码→跑测试→被拦截→以为代码错→再改"死循环。
- **根因分析**：CC 的 execute_command 工具默认开启安全沙箱，限制网络访问。而 Maven 运行时默认连接 Maven Central 校验/下载依赖，触碰沙箱红线。问题在环境层面，非代码层面——CC 缺乏自我诊断环境的能力。
- **终极解决方案**：三选一，推荐方案三。① 退出 CC，在原生终端 `mvn clean install -DskipTests` 预下载依赖，回 CC 加 `-o`（offline）参数再跑。② 在 `.claude/settings.json` 配 `permissions.allow` 把 `Bash(mvn test)` 加白名单。③（⭐️ 推荐）在 CC 交互框用 `!` 前缀手动接管：`!mvn -pl ai-tool-coding-ruoyi-system test -Dtest=SmokeTest -am`，直接在系统终端执行，绕过 Agent 工具层与沙箱。

## 2. Thymeleaf 3.1 移除 #httpServletRequest（Day 1.2）

- **问题现象**：网页点"AI 对话"菜单一直转圈，IDEA 报 `org.thymeleaf.exceptions.TemplateInputException`、`EL1011E`。模板 `templates/ai/chat.html` 用了 `${#httpServletRequest.getContextPath()}`。
- **根因分析**：Spring Boot 4.1.0 + Thymeleaf 3.1+。`#httpServletRequest`/`#session`/`#request`/`#httpSession` 这些表达式对象在 Thymeleaf 3.1 中因 CVE 修复被**彻底移除**，渲染期解析为 null 抛错。AI 训练数据混杂 2.x/3.0 写法，产生"版本幻觉"。单测只覆盖 Java 层，碰不到模板运行时渲染（沙箱无浏览器）。
- **终极解决方案**：用 Link 表达式 + 正则去尾斜杠等价复刻 `getContextPath()` 语义：`var ctx = [[@{/}]].replace(/\/$/, '');`。HTML 属性用 `th:href="@{/path}"`。写框架注解/表达式前先查 `pom.xml` 实际版本。已固化为 `.claude/skills/project-conventions.md` A 节 + `check_thymeleaf.sh` hook 拦截。

## 3. 415 Content-Type 错配 + target/classes 滞后（Day 1.3）

- **问题现象**：修好 Thymeleaf 后页面能开，但发"你好"报 415：`Content-Type 'application/x-www-form-urlencoded' is not supported`。改了 src 硬刷新，415 仍在——DevTools 看请求 content-type 还是旧版。
- **根因分析**：两层。① 前端 `newSession()` 用 `$.post` 默认发 `form-urlencoded`，后端 `@RequestBody` 要 `application/json`，错配→415。② `spring-boot:run` 读模板走 classpath，优先 `target/classes`（编译副本）而非 src。改了 src 没重编译，`<addResources>true</addResources>` 同步时灵时不灵，应用读的还是旧 `$.post` 版 JS。
- **终极解决方案**：① `newSession` 改 `$.ajax + contentType:'application/json'`。② 不走 `mvn install`（慢），直接 `cp src/.../chat.html target/classes/.../chat.html` 同步编译副本，`grep target/classes/...` 校验内容到位，再硬刷新。铁律：改 `src/main/resources` 下任何资源后，立即 `mvn compile` 或手动 `cp` 到 `target/classes`，别信 addResources 自动同步。DevTools Network 看 Content-Type 是快速判 JS 新旧的利器。

## 4. 多模块 ClassNotFoundException（Service 落错模块）

- **问题现象**：启动报 `java.lang.ClassNotFoundException: com.ruoyi.system.service.ai.ChatService`，整个应用启动失败。Controller 落对了 admin 模块，import 也对，但找不到 Service。
- **根因分析**：RuoYi 是单向依赖多模块工程（admin→framework→system→common）。admin 启动时去 system 的 jar 找 Service。一次性生成多文件时把 `ChatService.java` 物理位置放错（落到了 admin 目录或包名写错），system 编译产物里没这个类。根因是 CC 处理多模块物理目录时缺乏全局空间感。
- **终极解决方案**：落点表——Controller→admin(`com.ruoyi.web.controller.<f>`)，Service/Mapper/Domain→system(`com.ruoyi.system.{service,mapper,domain}`)，共享类型→common。生成前用 Glob 确认目标包/目录存在，不存在先建。跨模块移动类同步改所有 import，`mvn compile -am` 全量编译验证。已固化为 `.claude/skills/project-conventions.md` B 节 + `/gen-ruoyi-api` 命令 SOP。

## 5. CC Hooks JSON Schema 版本升级（Day 2.4）

- **问题现象**：配置 Thymeleaf 拦截 Hook，写好 `settings.local.json` 重启 CC，报 `Settings Error: Expected array, but received undefined`，CC 拒绝加载任何配置。
- **根因分析**：CC 处于快速迭代中，Hook 的 JSON Schema 升级了——要求 `matcher` 与 `hooks` 数组同级，具体命令需包在 `{"type":"command","command":"xxx"}` 结构体中。旧格式 `{"matcher":"...","command":"..."}` 已不被接受。
- **终极解决方案**：按 CC 报错里给出的 Example 调整嵌套层级：`{"matcher":"...","hooks":[{"type":"command","command":"..."}]}`。教训：CC 的错误提示机制完善（精准定位行+缺字段+给官方示例），驾驭 AI 工具不仅要靠经验，更要善用错误反馈敏捷修正——先看报错给的 Example 再改，别盲改。

## 6. Git 暂存空文件陷阱（本会话复发两次）

- **问题现象**：提交后历史里出现 0 字节文件（如 `project-conventions.md` 空版本被卷入"README"提交），或 `git status` 显示同一文件既 `new file`（暂存）又 `modified`（未暂存）。
- **根因分析**：文件在空内容时被 `git add`，索引里登记了空 blob（hash `e69de29b`）。之后往工作树写真实内容，于是索引版本（空）与工作树版本（有内容）分裂——直接 `git commit` 只提交空版本，真实内容留在工作树。这正是"Controller 落对、Service 落错"类问题的暂存层翻版。
- **终极解决方案**：提交前必看 `git diff --cached --stat`，确认每个暂存文件有合理的 +/- 行数（空文件只显示 `create mode` 无 +/-）。若发现 `new file` + `modified` 同现，先 `git add <file>` 把工作树内容更新进索引再 commit。三步自检：`git status` 看有无同文件双状态 → `git diff --cached --stat` 验内容非空 → 提交后 `git show --stat HEAD` 复核。
