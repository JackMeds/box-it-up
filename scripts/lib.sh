#!/usr/bin/env bash
# 公共库：REPO_ROOT 可由环境变量覆盖（selftest 在 /tmp 隔离仓库中运行）。
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="${REPO_ROOT:-$(cd "$SCRIPT_DIR/.." && pwd)}"
export REPO_ROOT
cd "$REPO_ROOT" || exit 2
FF_PKG="dev/jackmeds/freezefactory"
FF_PKG_DOT="dev.jackmeds.freezefactory"
ANCHORS="docs/API_ANCHORS.md"
LOCK_FILE="${FF_LOCK_FILE:-/tmp/ff-heavy.lock}"
PROTECTED_PATHS=(scripts/ docs/PLAN.md AGENTS.md "src/main/java/$FF_PKG/api/" src/main/resources/assets/freezefactory/lang/ src/gametest/)
