---
name: project-conventions
description: Use when writing/editing Thymeleaf templates, Spring @Configuration classes, or generating any new code (Controller/Service/Mapper/Domain/Template) in this RuoYi multi-module project. Also for diagnosing ClassNotFoundException/BeanNotFound or cross-module compile errors. Consolidates version-compatibility (Thymeleaf 3.1+ / Spring Boot 4.1.0) and multi-module layering (admin→framework→system→common) rules. Invoke BEFORE creating classes/templates or using framework annotations.
---

# Project Conventions(本项目代码生成单一入口)

> 精炼合并 `framework-version-guard` 与 `ruoyi-architect` 两条规则。两源文件保留作详参,本文件为执行版——优先加载本文件,避免长上下文下分散加载两条 skill 导致的遗漏/冲突/成本。

## 基线(以 pom.xml 为准,非记忆)

- **Spring Boot 4.1.0 / Thymeleaf 3.1+ / JDK 17+ / RuoYi v4.8.3**
- **6 模块单向依赖**:`admin → framework → system → common`(admin 另直依赖 quartz/generator)。**依赖只能向下,不能向上。**

## A. 版本兼容(防 Thymeleaf 3.1 移除陷阱)

1. **表达式对象黑名单(3.1 已移除,严禁)**:`${#httpServletRequest...}` / `${#session...}` / `${#request...}` / `${#httpSession...}`。替代:Controller 方法注入对应参数。
2. **上下文路径用 Link 表达式**:`var ctx = [[@{/}]].replace(/\/$/, '');`(去尾斜杠等价复刻 `getContextPath()`);HTML 属性用 `th:href="@{/path}"`。实证:`templates/register.html:71`、`templates/ai/chat.html:40`。
3. **写框架注解/表达式前先查 pom.xml 实际版本**,不凭记忆猜;确认 API 在该版本存在且未 `@Deprecated`。

## B. 多模块分层(防 ClassNotFoundException)

1. **落点表**(Controller→admin,Service/Mapper/Domain→system,共享类型→common):

| 层 | 模块 | 包/路径 | 实证 |
|----|------|---------|------|
| Controller | admin | `com.ruoyi.web.controller.<f>.XxxController` | `...controller.ai.AiChatController` |
| Service 接口/实现 | system | `com.ruoyi.system.service.IXxx` + `impl.XxxServiceImpl` | `ISysNoticeService`/`SysNoticeServiceImpl` |
| Mapper(Java/XML) | system | `com.ruoyi.system.mapper.XxxMapper` / `mapper/<f>/XxxMapper.xml` | `SysNoticeMapper` / `mapper/system/SysNoticeMapper.xml` |
| Domain | system | `com.ruoyi.system.domain.<f>.Xxx` | `...domain.ai.ChatMessage` |
| 模板 | admin | `templates/<f>/xxx.html` | `templates/ai/chat.html` |

2. **依赖只能向下**:Service(system)不可引用 Controller(admin)/framework 类;需跨层共享的类型放 `common`。
3. **生成前先确认目标包/目录存在**,不存在先创建(Glob 确认 → 建目录 → 再写类)。切勿把 system 层代码写到 admin 的包(如 `com.ruoyi.web.service`)——事故根因即"Controller 落对了、Service 落错模块,system jar 里没这个类"。
4. **跨模块移动类**:同步改所有引用方 `import`,`mvn compile -am` 全量编译验证。

## C. 通用补充要求(跨两条主线,防遗漏/冲突)

1. **动手前"三查"**:查 pom.xml 版本号(A3)→ 查模块依赖方向(B2)→ 查现有同类能跑通的写法(A2/B1 实证)。三者都查过再写,不要凭记忆。
2. **一次性生成多文件时逐个核对落点**:这是两次事故的共同触发点(Thymeleaf 旧语法幻觉、Service 放错模块)。每写一个类,默念它属于哪层哪个模块,确认物理路径正确再写下一个。
3. **运行时问题必须端到端验证**:视图渲染/配置加载/Bean 装配单测碰不到——改完 `mvn compile` 或手动 `cp` 同步 `target/classes`(别迷信 `<addResources>` 自动同步,时灵时不灵),再浏览器真实请求验证;DevTools Network 看 Content-Type 快速判 JS/接口新旧。
4. **参考现有规范优先于凭空创造**:框架不兼容或落点拿不准时,先检索项目里能跑通的模板/类怎么写,复刻其风格,不要自己另起一处。

## 自检清单(生成任何类/模板前过一遍)

- [ ] 用了 3.1 已移除的表达式对象?(→ A1 替换)
- [ ] 上下文路径用 `[[@{/}]]`?HTML 属性用 `th:href="@{...}"`?(→ A2)
- [ ] 注解/API 在 pom.xml 实际版本里存在、未废弃?查的版本:____(→ A3)
- [ ] 类落对模块了?(Controller→admin,Service/Mapper/Domain→system,共享→common)(→ B1)
- [ ] 有反向依赖?(system 引用 admin/framework)(→ B2,有则改)
- [ ] 目标包/目录已存在?不存在已先建?(→ B3)
- [ ] 参考了同类既有功能的落点与命名?(→ C4)
- [ ] 改完是否同步 `target/classes` + 浏览器端到端验证渲染?(→ C3)
