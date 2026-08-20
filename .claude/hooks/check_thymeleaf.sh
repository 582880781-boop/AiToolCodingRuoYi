#!/bin/bash

# 获取 CC 传入的文件路径
FILE_PATH="$1"

# 如果没有传文件路径，或者文件不是 .html 结尾，直接放行
if [ -z "$FILE_PATH" ] || [[ "$FILE_PATH" != *.html ]]; then
    exit 0
fi

# 检查文件是否存在
if [ ! -f "$FILE_PATH" ]; then
    exit 0
fi

# 定义 Thymeleaf 3.1 已移除的危险关键字列表
PATTERNS="#httpServletRequest|#session|#request|#httpSession"

# 使用 grep 检查文件是否包含危险关键字
if grep -qE "$PATTERNS" "$FILE_PATH"; then
    echo "ERROR: Thymeleaf 3.1+ 兼容性拦截！文件 $FILE_PATH 中包含了已被移除的表达式对象。" >&2
    echo "拦截详情：禁止使用 ${PATTERNS} 。请使用 [[@{/}]] 等 3.1 兼容语法重写。" >&2
    exit 1
fi

exit 0