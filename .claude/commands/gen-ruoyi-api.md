请作为一位资深 RuoYi 架构师，帮我生成功能模块：$ARGUMENTS

你必须严格遵守以下标准化工作流：

步骤 1：架构分层确认请检查 .claude/skills/project-conventions.md。

    Controller 必须生成在 ai-tool-coding-ruoyi-admin 模块。
    Service/Mapper 必须生成在 ai-tool-coding-ruoyi-system 模块。
    前端 HTML 模板必须生成在 ai-tool-coding-ruoyi-admin/src/main/resources/templates/ 下。

步骤 2：代码生成请生成以下文件：

    实体类
    Mapper 接口 及对应的 XML
    Service 接口 及 ServiceImpl 实现类
    Controller 类 (包含增删改查接口)
    前端 HTML 列表页面

步骤 3：强制兼容性自检 (重要)在写 HTML 文件时，绝对禁止使用 Thymeleaf 3.1 已移除的表达式对象（如 #httpServletRequest）。获取上下文路径必须使用 [[@{/}]]。

步骤 4：数据库脚本生成对应的菜单插入 SQL，parent_id 暂时设为 0，并在 SQL 文件头部注释提醒我修改为实际的父级菜单 ID。

生成完毕后，请简要汇报生成了哪些文件及其路径。