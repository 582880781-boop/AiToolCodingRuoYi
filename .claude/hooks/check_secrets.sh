#!/bin/bash

FILE_PATH="$1"

# 1. 只检查 .yml, .yaml, .properties 配置文件
if [ -z "$FILE_PATH" ]; then
    exit 0
fi

if [[ "$FILE_PATH" != *.yml ]] && [[ "$FILE_PATH" != *.yaml ]] && [[ "$FILE_PATH" != *.properties ]]; then
    exit 0
fi

if [ ! -f "$FILE_PATH" ]; then
    exit 0
fi

# 2. 定义敏感关键字正则 (匹配 api-key, secret, password, token 等常见词)
SENSITIVE_PATTERN="(api[-_]?key|secret|password|passwd|token)"

# 3. 核心逻辑：
# 找到包含敏感关键字的行，且等号/冒号后面紧跟的不是 ${ 开头的环境变量占位符，也不是空值。
# grep -iE: 忽略大小写并支持扩展正则
# grep -vE '^\s*#': 排除掉注释行
MATCHED_LINES=$(grep -inE "$SENSITIVE_PATTERN\s*[:=]\s*[^[:space:]\$]" "$FILE_PATH" | grep -vE '^\s*#')

if [ ! -z "$MATCHED_LINES" ]; then
    echo "ERROR: 敏感信息硬编码拦截！检测到文件 $FILE_PATH 中包含明文的 API Key 或密码。" >&2
    echo "拦截详情（请使用 \${ENV_VAR} 环境变量占位符替换）：" >&2
    echo "$MATCHED_LINES" >&2
    exit 1
fi

exit 0