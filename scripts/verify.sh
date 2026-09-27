#!/usr/bin/env bash
# ============================================================
# 巡检统计项目 —— 三端代码规范与测试的统一校验入口（Linux / macOS / Git Bash）
# 与 scripts/verify.ps1 等价，供 CI 与类 Unix 环境使用。
#
#   ./scripts/verify.sh            # 跑全部
#   ./scripts/verify.sh backend    # 只跑后端
#   SKIP_TESTS=1 ./scripts/verify.sh
#
# 依赖：JDK 17 + Maven、Node 18+、uv
# ============================================================
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TARGET="${1:-all}"
SKIP_TESTS="${SKIP_TESTS:-0}"

failed=0

run_stage() {
    local name="$1" dir="$2"
    shift 2
    echo ""
    echo "=== ${name} ==="
    if (cd "${ROOT}/${dir}" && "$@"); then
        echo "PASS: ${name}"
    else
        echo "FAILED: ${name}"
        failed=$((failed + 1))
    fi
}

if [[ "${TARGET}" == "all" || "${TARGET}" == "backend" ]]; then
    if [[ "${SKIP_TESTS}" == "1" ]]; then
        run_stage "后端：Spotless + Checkstyle + SpotBugs" inspect-stats-cloud \
            mvn -B -q spotless:check checkstyle:check spotbugs:check
    else
        run_stage "后端：mvn verify（测试 + 三道规范闸门）" inspect-stats-cloud mvn -B verify
    fi
fi

if [[ "${TARGET}" == "all" || "${TARGET}" == "frontend" ]]; then
    if [[ "${SKIP_TESTS}" == "1" ]]; then
        run_stage "前端：typecheck + ESLint + Prettier" inspect-dashboard npm run typecheck
        run_stage "前端：ESLint" inspect-dashboard npm run lint
        run_stage "前端：Prettier" inspect-dashboard npm run format:check
    else
        run_stage "前端：typecheck + ESLint + Prettier + build" inspect-dashboard npm run verify
    fi
fi

if [[ "${TARGET}" == "all" || "${TARGET}" == "cli" ]]; then
    run_stage "CLI：ruff check" inspect-cli uv run --extra dev ruff check .
    run_stage "CLI：ruff format --check" inspect-cli uv run --extra dev ruff format --check .
    if [[ "${SKIP_TESTS}" != "1" ]]; then
        run_stage "CLI：pytest" inspect-cli uv run --extra dev pytest
    fi
fi

echo ""
echo "================ 汇总 ================"
if [[ "${failed}" -gt 0 ]]; then
    echo "${failed} 个阶段失败"
    exit 1
fi
echo "全部通过"
exit 0
