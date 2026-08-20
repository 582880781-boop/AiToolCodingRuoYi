---
name: framework-version-guard
description: Use when writing or editing Thymeleaf templates (*.html under src/main/resources/templates), Spring @Configuration/@Bean classes, or any code using framework annotations/expressions in this RuoYi project. Guards against version-incompatibility bugs — Thymeleaf 3.1+ removed #httpServletRequest/#session/#request, Spring Boot 4.x deprecated legacy APIs. CHECK pom.xml versions before writing framework code. Invoke BEFORE writing template or config code.
---

# Framework Version Guard

> 本规则由 Day 1(2026-08-19)AI 对话页事故提炼,自动适用于本项目所有视图模板与配置类编写任务。

## 背景:事故回顾

为 AI 对话页(`templates/ai/chat.html`)写前端时,用了 `${#httpServletRequest.getContextPath()}` 取上下文路径。但本项目是 **Spring Boot 4.1.0 + Thymeleaf 3.1+** —— `#httpServletRequest` 这个表达式对象在 Thymeleaf 3.1 中出于 CVE 修复已被**彻底移除**。渲染期解析到 null,抛 `EL1011E`,页面一直转圈,IDEA 控制台爆 `TemplateInputException`。

**根因(三层,必须都记住)**:

1. **版本幻觉**:AI 训练数据混杂了 Thymeleaf 2.x / 3.0 的写法,在新版本项目里会写出已废弃或已移除的 API 调用。模型不会主动声明"这是旧写法"。
2. **凭空猜测版本**:写模板前没有先读 `pom.xml` 的实际版本号,默认套用旧记忆里的 API。这是本事故的直接触发点。
3. **单测碰不到运行时**:Java 层单测能挡逻辑错,但视图渲染、配置加载、Bean 装配这类**运行时**行为只有真实 HTTP 请求才触发;沙箱单测和 `mvn compile` 都抓不到。必须靠端到端手动验证兜底。

当时的修复:`var ctx = [[@{/}]].replace(/\/$/, '')` —— Link 表达式(3.1 兼容)+ 正则去尾斜杠等价复刻 `getContextPath()` 语义,后续 URL 拼接一行都不用改。

## 规则(强制,不可绕过)

本项目基线:**Spring Boot 4.1.0 / Thymeleaf 3.1+ / JDK 17+ / RuoYi v4.8.3**(以根 `pom.xml` 为准,不是记忆)。

### 规则 1:Thymeleaf 表达式对象黑名单(3.1 已移除,严禁使用)

| 禁用表达式 | 原因 | 替代方案 |
|------------|------|----------|
| `${#httpServletRequest...}` | Thymeleaf 3.1 移除(CVE 修复) | `[[@{/}]]` 取上下文路径 |
| `${#session...}` | 3.1 移除 | Controller 方法注入 `HttpSession` 参数 |
| `${#request...}` | 3.1 移除 | Controller 方法参数注入 `HttpServletRequest` |
| `${#httpSession...}` | 3.1 移除 | Controller 注入 `HttpSession` |

### 规则 2:上下文路径必须用 Link 表达式

```html
<!-- 禁用(Thymeleaf 3.1 已移除,渲染报 EL1011E) -->
var ctx = [[${#httpServletRequest.getContextPath()}]];

<!-- 正确(3.1 兼容) -->
var ctx = [[@{/}]];                    // 带尾斜杠
var ctx = [[@{/}]].replace(/\/$/, ''); // 去尾斜杠,等价复刻 getContextPath() 语义
```

HTML 属性里用 `th:href="@{/path}"` / `th:src="@{/path}"`,不要硬编码相对路径。

### 规则 3:参考现有能跑通的写法,而非凭空猜测

遇到框架不兼容或不确定 API 时,先检索项目里**其他能跑通的模板/配置**怎么写的,复刻其风格。本项目参考点:

- `templates/register.html` 第 71 行:`var ctx = [[@{/}]];` —— 标准 JS 取上下文路径写法
- `templates/ai/chat.html` 第 40 行:`var ctx = [[@{/}]].replace(/\/$/, '');` —— 去尾斜杠变体
- `templates/register.html` 多处:`th:href="@{/css/bootstrap.min.css}"` —— HTML 属性 Link 表达式

### 规则 4:写任何框架注解/表达式前,先查 pom.xml 实际版本

不要凭记忆猜版本。动手前按顺序:

1. 读根 `pom.xml` 的 `<spring-boot.version>`(当前 `4.1.0`)、`<thymeleaf.extras.shiro.version>` 等 properties
2. 读各模块 `pom.xml`(如 `ai-tool-coding-ruoyi-admin/pom.xml`)确认依赖与版本
3. 用到新注解/API 时,确认它在当前版本里**存在且未被 `@Deprecated` 标注**

### 规则 5:运行时问题必须端到端验证

视图渲染、配置加载、Bean 装配这类运行时行为,单测与编译都碰不到。改动模板/配置后:

1. **重新编译并同步 `target/classes`**:`mvn compile` 或手动 `cp src/.../资源 target/classes/.../资源`。别迷信 `<addResources>true</addResources>` 自动同步——Day 1.2 已踩坑,它时灵时不灵,导致读了旧编译副本,415 错误挥之不去。
2. **浏览器真实请求验证渲染**:看页面是否正常加载、接口 Content-Type 与响应体是否符合预期。
3. **DevTools Network 快速判新旧**:例如新 JS 必发 `application/json`,旧 JS 才发 `form-urlencoded` —— 一看 Content-Type 就知道浏览器加载的是哪版。

## 自检清单(写模板/配置类前过一遍)

- [ ] 是否用了 `${#httpServletRequest}` / `${#session}` / `${#request}` / `${#httpSession}` 等 3.1 已移除的对象?(是 → 按规则 1 替换)
- [ ] 上下文路径是否用 `[[@{/}]]`?HTML 属性是否用 `th:href="@{...}"`?
- [ ] 用到的注解/API,在 `pom.xml` 的实际版本里是否存在、是否已废弃?(查了哪个版本?____)
- [ ] 是否参考了项目里其他能跑通的模板/配置写法?(参考文件:____)
- [ ] 改完后是否重新编译 + 同步 `target/classes` + 浏览器端到端验证渲染?
