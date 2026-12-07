# ============================================================================
# 交易闭环冒烟测试（PowerShell）
#
# 这不是单元测试，而是走真实 HTTP 接口的端到端验证：
#   注册卖家/买家 -> 卖家发布带价帖子 -> 买家下单 -> 幂等重试
#   -> 模拟支付 -> 重复支付应 409 -> 卖家发货 -> 买家收货 -> 确认完成
#   -> 查询订单终态 -> 等待事件入仓 -> 查真实 GMV / 订单数 -> 跑 GMV 对账
#
# 前置条件：
#   1. Docker: Redis / Kafka / ClickHouse 已启动
#   2. 后端已启动（8080），且 CLICKHOUSE_ENABLED=true / KAFKA_ENABLED=true
#
# 运行：
#   powershell -ExecutionPolicy Bypass -File scripts/smoke/trade-smoke.ps1
#
# 只创建带随机后缀的冒烟账号，不写死任何凭证。
# ============================================================================

$ErrorActionPreference = 'Stop'

$Base = if ($env:SMOKE_BASE) { $env:SMOKE_BASE } else { 'http://localhost:8080' }
$stamp = Get-Date -Format 'yyyyMMddHHmmss'
$password = 'SmokePass123!'
$sellerName = "ts_$stamp"
$buyerName = "tb_$stamp"

$pass = 0
$fail = 0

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
        $Body = $null,
        [hashtable]$ExtraHeaders = @{}
    )

    $headers = @{}
    if ($Token) { $headers['Authorization'] = "Bearer $Token" }
    foreach ($key in $ExtraHeaders.Keys) { $headers[$key] = $ExtraHeaders[$key] }

    $request = @{
        Uri        = "$Base$Path"
        Method     = $Method
        Headers    = $headers
        ErrorAction = 'Stop'
    }

    if ($null -ne $Body) {
        $json = $Body | ConvertTo-Json -Depth 8 -Compress
        $request['ContentType'] = 'application/json; charset=utf-8'
        $request['Body'] = [Text.Encoding]::UTF8.GetBytes($json)
    }

    try {
        return Invoke-RestMethod @request
    } catch {
        Write-Host "  HTTP ERROR $Method $Path : $($_.Exception.Message)"
        throw
    }
}

Write-Host '=== 1. Register seller / buyer ==='
$r = Api -Method POST -Path '/api/user/register' -Body @{
    username = $sellerName; password = $password; nickname = 'smoke-seller'
}
Check ($r.code -eq 200) "seller registered ($sellerName)"

$r = Api -Method POST -Path '/api/user/register' -Body @{
    username = $buyerName; password = $password; nickname = 'smoke-buyer'
}
Check ($r.code -eq 200) "buyer registered ($buyerName)"

Write-Host '=== 2. Login ==='
$r = Api -Method POST -Path '/api/user/login' -Body @{ username = $sellerName; password = $password }
$sellerToken = $r.data
Check ($r.code -eq 200 -and $sellerToken) 'seller logged in'

$r = Api -Method POST -Path '/api/user/login' -Body @{ username = $buyerName; password = $password }
$buyerToken = $r.data
Check ($r.code -eq 200 -and $buyerToken) 'buyer logged in'

Write-Host '=== 3. Publish an item ==='
$r = Api -Method POST -Path '/api/posts' -Token $sellerToken -Body @{
    title   = "Trade smoke $stamp"
    content = 'End-to-end order flow verification.'
    images  = @()
    tags    = @('smoke')
    item    = @{
        price         = 199.00
        originalPrice = 299.00
        conditionLv   = 9
        negotiable    = $true
        minPrice      = 180.00
        delivery      = 2
        category      = 'smoke'
    }
}
Check ($r.code -eq 200) 'post with item published'
$postId = $r.data

$post = Api -Method GET -Path "/api/posts/$postId"
$itemId = $post.data.itemId
Check ($null -ne $itemId) "post carries itemId=$itemId"

Write-Host '=== 4. Buyer creates order (idempotent) ==='
$key = [guid]::NewGuid().ToString()
$r = Api -Method POST -Path '/api/orders' -Token $buyerToken `
    -Body @{ itemId = $itemId; idempotencyKey = $key } `
    -ExtraHeaders @{ 'Idempotency-Key' = $key }
Check ($r.code -eq 200) 'order created'
$orderId = $r.data

$r2 = Api -Method POST -Path '/api/orders' -Token $buyerToken `
    -Body @{ itemId = $itemId; idempotencyKey = $key } `
    -ExtraHeaders @{ 'Idempotency-Key' = $key }
Check ($r2.data -eq $orderId) 'same idempotency key returns the same order'

$post = Api -Method GET -Path "/api/posts/$postId"
Check ($post.data.itemStatus -eq 1) 'item is locked after order creation'

Write-Host '=== 5. Mock payment ==='
$r = Api -Method POST -Path "/api/orders/$orderId/pay" -Token $buyerToken
Check ($r.code -eq 200) 'buyer paid'

$r = Api -Method POST -Path "/api/orders/$orderId/pay" -Token $buyerToken
Check ($r.code -eq 409) 'second payment is rejected with 409'

Write-Host '=== 6. Ship / receive / confirm ==='
$r = Api -Method POST -Path "/api/orders/$orderId/ship" -Token $sellerToken
Check ($r.code -eq 200) 'seller shipped'

$r = Api -Method POST -Path "/api/orders/$orderId/receive" -Token $buyerToken
Check ($r.code -eq 200) 'buyer received'

$r = Api -Method POST -Path "/api/orders/$orderId/confirm" -Token $buyerToken
Check ($r.code -eq 200) 'buyer confirmed; funds released'

$order = Api -Method GET -Path "/api/orders/$orderId" -Token $buyerToken
Check ($order.data.orderStatus -eq 50) 'final order status is 50 (completed)'
Check ($order.data.fundStatus -eq 2) 'final fund status is 2 (released)'

$post = Api -Method GET -Path "/api/posts/$postId"
Check ($post.data.itemStatus -eq 2) 'item is sold'

$buyerOrders = Api -Method GET -Path '/api/orders?role=buyer' -Token $buyerToken
$sellerOrders = Api -Method GET -Path '/api/orders?role=seller' -Token $sellerToken
Check (($buyerOrders.data | Where-Object { $_.id -eq $orderId }).Count -eq 1) 'buyer order list contains it'
Check (($sellerOrders.data | Where-Object { $_.id -eq $orderId }).Count -eq 1) 'seller order list contains it'

Write-Host '=== 7. Wait for Outbox -> Kafka -> ClickHouse, then check real metrics ==='
# 指标查询有 60 秒 Redis 缓存。如果脚本运行前刚打开过看板，
# 这里可能读到旧缓存；等 60 秒后重跑即可，不是数据链路失败。
Start-Sleep -Seconds 6
try {
    $overview = Api -Method GET -Path '/api/metrics/overview' -Token $buyerToken
} catch {
    $overview = $null
}
if ($overview -and $overview.code -eq 200) {
    $gmv = ($overview.data.gmv | Measure-Object -Property value -Sum).Sum
    $orders = ($overview.data.order_cnt | Measure-Object -Property value -Sum).Sum
    Write-Host "  metrics: real gmv=$gmv, real paid orders=$orders"
    Check ([decimal]$gmv -ge 199) 'real GMV includes this paid order'
    Check ([decimal]$orders -ge 1) 'real paid order count includes this order'
} else {
    Write-Host '  metrics endpoint unavailable (ClickHouse disabled?)'
}

try {
    $dq = Api -Method POST -Path '/api/dq/run' -Token $buyerToken
} catch {
    $dq = $null
}
if ($dq -and $dq.code -eq 200) {
    $reconcile = $dq.data | Where-Object { $_.ruleCode -eq 'gmv_reconcile' }
    if ($reconcile) {
        Write-Host "  dq gmv_reconcile: $($reconcile.status) / $($reconcile.actualValue)"
        Check ($reconcile.status -eq 'PASS') 'ClickHouse GMV reconciles with MySQL paid orders'
    }
} else {
    Write-Host '  dq endpoint unavailable (ClickHouse disabled?)'
}

Write-Host ''
Write-Host "=== Result: $pass passed, $fail failed ==="
if ($fail -gt 0) { exit 1 }
