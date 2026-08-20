#!/bin/bash

# 获取项目根目录 (CC 默认在项目根目录执行)
PROJECT_ROOT=$(pwd)

# 使用 find 命令扫描物理目录树
# 1. 排除 target (编译后), node_modules, .git, .idea 等无用目录
# 2. 只保留包含 java, yml, html 的核心目录结构
# 3. 限制深度，避免输出过长消耗 Token
DIR_TREE=$(find "$PROJECT_ROOT" -type d \
  -not -path '*/target/*' \
  -not -path '*/.git/*' \
  -not -path '*/.idea/*' \
  -not -path '*/node_modules/*' \
  -not -path '*/dist/*' \
  -maxdepth 6 | sed "s|$PROJECT_ROOT|\.|g")

# 将结果输出到标准输出，CC 会将其作为前置上下文读取
echo "【当前项目真实物理目录结构 (动态感知)】:"
echo "$DIR_TREE"
echo "请在生成代码时，严格基于以上真实路径进行文件创建，禁止臆造不存在的包路径。"