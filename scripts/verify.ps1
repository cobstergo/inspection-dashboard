#!/usr/bin/env pwsh
<#
.SYNOPSIS
    巡检统计项目 —— 三端代码规范与测试的统一校验入口。

.DESCRIPTION
    依次执行后端、前端、CLI 的规范闸门与测试，最后打印汇总表。
    任一端失败即以非 0 退出，可直接用于提交前自检或 CI。

    各端实际执行的内容：
      后端 inspect-stats-cloud
        mvn verify        测试 + Spotless 格式 + Checkstyle + SpotBugs
      前端 inspect-dashboard
        npm run verify    tsc 类型检查 + ESLint + Prettier + 生产构建
      CLI  inspect-cli
        ruff check / ruff format --check / pytest

.PARAMETER Target
    只跑某一端：all（默认）/ backend / frontend / cli

.PARAMETER SkipTests
    跳过测试，只跑规范检查（提交前快速自检用）。

.EXAMPLE
    pwsh scripts/verify.ps1
    跑完整校验。

.EXAMPLE
    pwsh scripts/verify.ps1 -Target cli
    只校验 CLI。

.NOTES
    依赖：JDK 17 + Maven、Node 18+、uv（Python 环境由 uv 自动创建到 inspect-cli/.venv）。
#>
[CmdletBinding()]
param(
    [ValidateSet('all', 'backend', 'frontend', 'cli')]
    [string]$Target = 'all',

    [switch]$SkipTests
)

# 刻意 **不** 设 $ErrorActionPreference = 'Stop'：
# Windows PowerShell 5.1 会把原生命令（mvn/npm/uv）写到 stderr 的普通告警
# 当成终止性错误（例如 JVM 的 "Sharing is only supported for ..."），
# 导致明明成功的构建被判失败。成败一律只看 $LASTEXITCODE。
$ErrorActionPreference = 'Continue'
$root = Split-Path -Parent $PSScriptRoot
$results = [System.Collections.Generic.List[object]]::new()

function Invoke-Stage {
    <#
    .SYNOPSIS
        在指定目录执行一段命令，并记录耗时与结果。
    .PARAMETER Name
        阶段名称，用于汇总表。
    .PARAMETER WorkDir
        执行目录（相对仓库根）。
    .PARAMETER Action
        要执行的命令块。
    #>
    param(
        [Parameter(Mandatory)][string]$Name,
        [Parameter(Mandatory)][string]$WorkDir,
        [Parameter(Mandatory)][scriptblock]$Action
    )

    Write-Host "`n=== $Name ===" -ForegroundColor Cyan
    $watch = [System.Diagnostics.Stopwatch]::StartNew()
    Push-Location (Join-Path $root $WorkDir)
    try {
        & $Action
        $exitCode = $LASTEXITCODE
    }
    finally {
        Pop-Location
        $watch.Stop()
    }

    $ok = ($exitCode -eq 0)
    $results.Add([pscustomobject]@{
            Stage   = $Name
            Ok      = $ok
            Seconds = [math]::Round($watch.Elapsed.TotalSeconds, 1)
        })
    if (-not $ok) {
        Write-Host "FAILED: $Name (exit=$exitCode)" -ForegroundColor Red
    }
}

Write-Host "仓库根：$root" -ForegroundColor DarkGray

if ($Target -in @('all', 'backend')) {
    Invoke-Stage -Name '后端：mvn verify（测试 + Spotless + Checkstyle + SpotBugs）' -WorkDir 'inspect-stats-cloud' -Action {
        if ($SkipTests) { mvn -B -q spotless:check checkstyle:check spotbugs:check }
        else { mvn -B verify }
    }
}

if ($Target -in @('all', 'frontend')) {
    Invoke-Stage -Name '前端：typecheck + ESLint + Prettier + build' -WorkDir 'inspect-dashboard' -Action {
        if ($SkipTests) {
            npm run typecheck
            npm run lint
            npm run format:check
        }
        else { npm run verify }
    }
}

if ($Target -in @('all', 'cli')) {
    Invoke-Stage -Name 'CLI：ruff check + ruff format + pytest' -WorkDir 'inspect-cli' -Action {
        uv run --extra dev ruff check .
        if ($LASTEXITCODE -ne 0) { return }
        uv run --extra dev ruff format --check .
    }
    if (-not $SkipTests) {
        Invoke-Stage -Name 'CLI：pytest' -WorkDir 'inspect-cli' -Action {
            uv run --extra dev pytest
        }
    }
}

Write-Host "`n================ 汇总 ================" -ForegroundColor Cyan
$results | Format-Table -AutoSize
$failed = @($results | Where-Object { -not $_.Ok })
if ($failed.Count -gt 0) {
    Write-Host "$($failed.Count) 个阶段失败" -ForegroundColor Red
    exit 1
}
Write-Host "全部通过" -ForegroundColor Green
exit 0
