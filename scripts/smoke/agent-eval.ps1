# ============================================================================
# 数据 Agent 评估集（真实 HTTP，可选真实模型）
#
# 20 个固定问题，检查：
#   · 接口返回 200
#   · 回答非空
#   · 回答包含预期指标/关键词
#   · 打印本次是 spring-ai 还是 rule-based
#
# 用法：
#   1. 后端已启动
#   2. 无 Key 模式：AI_CHAT_MODEL=none 启动后端
#   3. 有 Key 模式：AI_CHAT_MODEL=openai + AI_API_KEY 启动后端
#   4. powershell -ExecutionPolicy Bypass -File scripts/smoke/agent-eval.ps1
#
# 说明：真实模型的措辞会有波动，所以关键词是宽松匹配；
#       CI 里跑 src/test/.../DataAgentEvalTest.java 的确定性规则模式。
# ============================================================================

$ErrorActionPreference = 'Stop'

$Base = if ($env:SMOKE_BASE) { $env:SMOKE_BASE } else { 'http://localhost:8080' }
$stamp = Get-Date -Format 'yyyyMMddHHmmss'
$username = "ae_$stamp"
$password = 'SmokePass123!'

$pass = 0
$fail = 0
$springAi = 0
$ruleBased = 0

function Check($condition, $description) {
    if ($condition) {
        Write-Host "  OK   $description"
        $script:pass++
    } else {
        Write-Host "  FAIL $description"
        $script:fail++
    }
}

function Api {
    param(
        [string]$Method,
        [string]$Path,
        [string]$Token,
        $Body = $null
    )
    $headers = @{}
    if ($Token) { $headers['Authorization'] = "Bearer $Token" }
    $request = @{
        Uri = "$Base$Path"
        Method = $Method
        Headers = $headers
        ErrorAction = 'Stop'
    }
    if ($null -ne $Body) {
        $json = $Body | ConvertTo-Json -Depth 6 -Compress
        $request['ContentType'] = 'application/json; charset=utf-8'
        $request['Body'] = [Text.Encoding]::UTF8.GetBytes($json)
    }
    return Invoke-RestMethod @request
}

# 20 个固定问题 + 预期关键词（宽松匹配，任一命中即可）
$cases = @(
    @{ q = '最近七天 GMV 怎么样'; expect = @('GMV', '成交', '销售额') },
    @{ q = 'gmv 是多少'; expect = @('GMV', '成交', '销售额') },
    @{ q = '成交额最近怎么样'; expect = @('成交', 'GMV') },
    @{ q = '销售额怎么样'; expect = @('销售额', 'GMV', '成交') },
    @{ q = '最近 DAU'; expect = @('DAU', '日活') },
    @{ q = '日活多少'; expect = @('日活', 'DAU') },
    @{ q = '订单数'; expect = @('订单') },
    @{ q = '最近订单怎么样'; expect = @('订单') },
    @{ q = '发帖数'; expect = @('发帖', '帖子') },
    @{ q = '最近发帖量'; expect = @('发帖', '帖子') },
    @{ q = '点击率'; expect = @('点击率', 'CTR') },
    @{ q = 'CTR 怎么样'; expect = @('CTR', '点击率') },
    @{ q = '数据质量'; expect = @('质量', '对账', '新鲜度') },
    @{ q = '质量有没有问题'; expect = @('质量', '对账', '新鲜度') },
    @{ q = 'dq 怎么样'; expect = @('质量', '对账', 'DQ') },
    @{ q = '对账差额'; expect = @('对账', '差额', 'GMV') },
    @{ q = '帮我生成周报'; expect = @('周报', '数据', 'GMV') },
    @{ q = 'weekly report'; expect = @('周报', 'weekly', 'GMV') },
    @{ q = '有哪些指标'; expect = @('指标', 'GMV', 'DAU') },
    @{ q = '最近 DAU 和 GMV'; expect = @('DAU', '日活', 'GMV', '成交') }
)

Write-Host '=== Register / login eval user ==='
$r = Api -Method POST -Path '/api/user/register' -Body @{
    username = $username; password = $password; nickname = 'agent-eval'
}
Check ($r.code -eq 200) "register $username"

$r = Api -Method POST -Path '/api/user/login' -Body @{
    username = $username; password = $password
}
$token = $r.data
Check ($r.code -eq 200 -and $token) 'login'
if (-not $token) { exit 1 }

Write-Host '=== Run 20 questions ==='
$index = 0
foreach ($case in $cases) {
    $index++
    try {
        $r = Api -Method POST -Path '/api/agent/chat' -Token $token -Body @{
            question = $case.q
        }
        $answer = [string]$r.data.answer
        $mode = [string]$r.data.mode
        if ($mode -eq 'spring-ai') { $script:springAi++ }
        if ($mode -eq 'rule-based') { $script:ruleBased++ }

        $matched = $false
        foreach ($word in $case.expect) {
            if ($answer -match [regex]::Escape($word)) {
                $matched = $true
                break
            }
        }
        Check ($r.code -eq 200 -and $answer.Trim().Length -gt 0 -and $matched) `
            "[$index] $($case.q) -> mode=$mode"
        if (-not $matched) {
            Write-Host "       expect one of: $($case.expect -join ', ')"
            Write-Host "       answer: $($answer.Substring(0, [Math]::Min(160, $answer.Length)))"
        }
    } catch {
        Check $false "[$index] $($case.q) -> request failed: $($_.Exception.Message)"
    }
}

Write-Host ''
Write-Host "=== Modes: spring-ai=$springAi, rule-based=$ruleBased ==="
if ($springAi -eq 0) {
    Write-Host '当前是无 Key 规则模式。配置 AI_CHAT_MODEL=openai + AI_API_KEY 重启后端，可再跑一遍真实模型。'
}
Write-Host "=== Result: $pass passed, $fail failed ==="
if ($fail -gt 0) { exit 1 }
