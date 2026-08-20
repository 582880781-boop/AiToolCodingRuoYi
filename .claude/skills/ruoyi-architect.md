---
name: ruoyi-architect
description: Use when generating or scaffolding new code (Controller, Service, Mapper, Domain/Entity, Thymeleaf template) for a feature in this RuoYi multi-module Maven project. Also when moving/renaming a class across modules, or diagnosing ClassNotFoundException / BeanNotFound / cross-module compile errors. Enforces the module-layer→package mapping and the one-way dependency direction (admin→framework→system→common). Invoke BEFORE creating any new class or template.
---

# RuoYi Architect(多模块代码生成规范)

> 本规则由"Service 写错包路径 → ClassNotFoundException"事故提炼,自动适用于本项目所有代码生成/脚手架任务。

## 背景:事故回顾

一次性生成 AI 对话功能(Controller + Service + Mapper 多文件)时,对多模块目录结构产生幻觉:

- `AiChatController` 正确落在 **admin** 模块,`import com.ruoyi.system.service.ai.ChatService;` 也写对了;
- 但生成 `ChatService.java` 时**物理位置放错**(落到了 admin 的目录、或包名写错),**system 模块编译产物里根本没有这个类**。

启动时:admin 的 Spring Boot 实例化 `AiChatController`,去 system 编译好的 jar 找其依赖的 `ChatService` → 找不到 → **`java.lang.ClassNotFoundException: com.ruoyi.system.service.ai.ChatService`** → 整个应用启动失败。

**根因**:RuoYi 是**单向依赖**的多模块工程(admin → framework → system → common);admin 启动时去 system 的 jar 里找 Service。Controller 与它依赖的 Service **必须分居两个模块**。一次性生成多文件时若不逐个核对落点,极易把 Service 放错模块/包 → system 没这个类 → admin 反向去找时 `ClassNotFoundException`。这就是规则 1(分层落点)与规则 3(生成前确认目录)要防的坑。

## 项目模块结构(6 个模块)

```
ai-tool-coding-ruoyi        (根 pom,packaging=pom)
├── ai-tool-coding-ruoyi-common    基础工具/常量/异常/核心域
├── ai-tool-coding-ruoyi-system    业务:Service/Mapper/Domain(sys 业务 + ai)
├── ai-tool-coding-ruoyi-framework 框架:Shiro/Config/AiConfig 装配
├── ai-tool-coding-ruoyi-quartz    定时任务
├── ai-tool-coding-ruoyi-generator 代码生成
└── ai-tool-coding-ruoyi-admin     入口:Controller + 模板 + 启动类
```

**依赖方向(单向,不可反向)**:

```
admin → framework → system → common
admin → quartz
admin → generator
```

含义:`common` 是地基;`system` 可用 `common`;`framework` 可用 `system`+`common`;`admin` 可用 `framework`+`system`+`common`+`quartz`+`generator`(经 framework 传递拿到 system/common)。**`system` 的代码绝不能依赖 `framework`/`admin`;`common` 不能依赖任何上游模块。** 违反 = 循环依赖 = 编译期/运行期类找不到。

## 规则(强制,不可绕过)

### 规则 1:分层 → 模块 → 包路径映射(核心)

生成代码前,按下表确定类落点,**不要混淆模块**:

| 层 | 模块 | 包/路径(以 feature=ai 为例) | 既有实证 |
|----|------|------------------------------|----------|
| Controller | `ai-tool-coding-ruoyi-admin` | `com.ruoyi.web.controller.<feature>.XxxController` | `com.ruoyi.web.controller.ai.AiChatController` |
| Service 接口 | `ai-tool-coding-ruoyi-system` | `com.ruoyi.system.service.IXxxService` | `com.ruoyi.system.service.ISysNoticeService` |
| Service 实现 | `ai-tool-coding-ruoyi-system` | `com.ruoyi.system.service.impl.XxxServiceImpl` | `com.ruoyi.system.service.impl.SysNoticeServiceImpl` |
| Mapper(Java) | `ai-tool-coding-ruoyi-system` | `com.ruoyi.system.mapper.XxxMapper` | `com.ruoyi.system.mapper.SysNoticeMapper` |
| Mapper(XML) | `ai-tool-coding-ruoyi-system` | `src/main/resources/mapper/<feature>/XxxMapper.xml` | `mapper/system/SysNoticeMapper.xml` |
| Domain/Entity | `ai-tool-coding-ruoyi-system` | `com.ruoyi.system.domain.<feature>.Xxx` | `com.ruoyi.system.domain.ai.ChatMessage` |
| 前端模板 | `ai-tool-coding-ruoyi-admin` | `src/main/resources/templates/<feature>/xxx.html` | `templates/ai/chat.html` |
| 启动类/装配 | `ai-tool-coding-ruoyi-admin` | `com.ruoyi.RuoYiApplication` + 框架 `@Configuration` | `RuoYiApplication`、`framework.config.AiConfig` |

> 说明:AI 对话功能的 Service 采用了简化版(具体类 `@Service ChatService`,未拆接口/实现),这是叶子服务的可接受变体;但**默认仍应遵循 RuoYi 的 `IXxxService` + `XxxServiceImpl` 拆分惯例**(如 SysNotice)。无论是否拆分,**模块与包路径必须落在 system**,不能因"简化"而搬到 admin。

### 规则 2:依赖只能向下,不能向上

- Controller(admin)可 `@Autowired` Service(system) —— 向下,允许。
- Service(system)**不可**引用 Controller(admin)的任何类 —— 向上,禁止(会循环依赖)。
- 需要跨层共享的类型放 `common`(如 `AjaxResult`、`BaseController`、`ShiroUtils` 都在 common)。
- 拿不准某类在哪个模块时:用 `Grep`/`Glob` 搜类名,看它实际定义在哪个模块,**以现有落点为准**,不要自己另起一处。

### 规则 3:生成代码前,先确认目标包/目录存在;不存在先创建

动手写类前,按顺序:

1. 用 `Glob`(如 `ai-tool-coding-ruoyi-system/src/main/java/com/ruoyi/system/service/<feature>/*.java`)确认目标包是否已有文件 → 判断包路径是否存在。
2. 包路径不存在 → 先创建目录(或先放一个占位类让 IDE 识别包),再写目标类。
3. Mapper XML 不存在 → 先建 `src/main/resources/mapper/<feature>/` 目录再放 XML。
4. 前端模板 → 先建 `templates/<feature>/` 目录再放 html。

**切勿**:在没确认落点的情况下,凭"包名看起来对"就把类写到错误模块(典型错误:把 Service 写到 `com.ruoyi.web.service` 这种 admin 侧包,或把 Controller 写到 `com.ruoyi.system` 下)。

### 规则 4:参考现有能跑通的写法,而非凭空猜测

新功能与既有功能(feature)对齐。落点/命名拿不准时,先看同类既有功能怎么放:

- 通知公告(feature=system):`SysNoticeController` / `ISysNoticeService` + `SysNoticeServiceImpl` / `SysNoticeMapper` + `SysNoticeMapper.xml` / `SysNotice` —— 完整一套在 system,Controller 在 admin。
- AI 对话(feature=ai):`AiChatController`(admin)/ `ChatService` 等(system,简化未拆接口)/ `ChatMessage` 等 domain(system)/ `chat.html`(admin 模板)。

### 规则 5:跨模块移动/重命名类,先更新引用方

把类从一个模块挪到另一个模块时,所有引用它的模块的 `import` 都要同步改;`mvn compile -am` 全量编译验证,别只编译单模块。

## 自检清单(生成任何新类/模板前过一遍)

- [ ] 该类属于哪一层?按下表对应模块(规则 1):Controller→admin,Service/Mapper/Domain→system,共享类型→common。
- [ ] 目标包路径是否已存在?不存在是否已先创建目录?(规则 3)
- [ ] 是否存在反向依赖?Service(system)是否引用了 Controller(admin)/framework 的类?(规则 2,有则改)
- [ ] 是否参考了同类既有功能(如 system/ai)的落点与命名?(规则 4)
- [ ] 多模块改动后是否 `mvn compile -am` 全量编译通过,没有 ClassNotFoundException?(规则 5)
