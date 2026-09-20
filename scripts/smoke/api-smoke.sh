#!/usr/bin/env bash
# 有物 · API 冒烟测试
# 用 python 从 payloads.json 里取请求体，避免 shell 传递中文时的编码问题。

BASE="http://localhost:8080"
DIR="$(cd "$(dirname "$0")" && pwd)"
# 必须转成 Windows 能识别的路径：git-bash 的 /c/... 形式传给 Windows 版 Python
# 会直接 FileNotFoundError。cygpath -m 输出正斜杠形式（C:/...），两边都能用。
P="$(cygpath -m "$DIR/payloads.json")"

# 注意 ensure_ascii 保持默认的 True：
# Windows 上 Python 的 stdout 默认按控制台代码页（GBK）编码，
# 直接输出中文会让 curl 发出 GBK 字节，后端按 UTF-8 解析即报"请求体格式错误"。
# 用 \uXXXX 转义输出纯 ASCII，服务端解码后仍是正确的中文。
body() {
  python -c "import json,sys; print(json.dumps(json.load(open(sys.argv[1],encoding='utf-8'))[sys.argv[2]]))" "$P" "$1"
}

pass=0; fail=0
check() { # 描述 期望片段 实际
  if echo "$3" | grep -q "$2"; then echo "  ✓ $1"; pass=$((pass+1));
  else echo "  ✗ $1"; echo "      期望包含: $2"; echo "      实际: $(echo "$3" | head -c 200)"; fail=$((fail+1)); fi
}
check_absent() { # 描述 不应出现的片段 实际
  if echo "$3" | grep -q "$2"; then
    echo "  ✗ $1"; echo "      不应出现: $2"; echo "      实际: $(echo "$3" | head -c 200)"; fail=$((fail+1));
  else echo "  ✓ $1"; pass=$((pass+1)); fi
}

echo "════════════ 1. 注册 ════════════"
R=$(curl -s -X POST "$BASE/api/user/register" -H "Content-Type: application/json" -d "$(body register)")
# 脚本要可重复执行：首次是 200，之后再跑是 409（用户名已占用）。
# 两者都说明注册逻辑正常，409 反而是唯一性约束生效的证据。
check_repeated() {
  if echo "$3" | grep -q "$2"; then echo "  ✓ $1"; pass=$((pass+1));
  else echo "  ✗ $1"; echo "      期望 $2 或 409"; echo "      实际: $(echo "$3" | head -c 200)"; fail=$((fail+1)); fi
}
check_repeated "注册成功（或已存在，脚本可重复运行）" '"code":200\|"code":409' "$R"

echo "════════════ 2. 登录 ════════════"
R=$(curl -s -X POST "$BASE/api/user/login" -H "Content-Type: application/json" -d "$(body login)")
check "登录返回 200" '"code":200' "$R"
TOKEN=$(echo "$R" | python -c "import json,sys; print(json.load(sys.stdin).get('data') or '')")
echo "  token 长度: ${#TOKEN}"

echo "════════════ 3. 鉴权失败方向 ════════════"
check "无 token 访问 /api/user/me 应 401" '"code":401' "$(curl -s "$BASE/api/user/me")"
check "伪造 token 应 401" '"code":401' "$(curl -s "$BASE/api/user/me" -H "Authorization: Bearer fake.token.here")"
ME=$(curl -s "$BASE/api/user/me" -H "Authorization: Bearer $TOKEN")
check    "带 token 能拿到自己的信息"   'smokeuser' "$ME"
check_absent "响应中不含 password 字段（VO 层生效）" '"password"' "$ME"

echo "════════════ 4. 发布：纯分享 vs 在卖 ════════════"
R1=$(curl -s -X POST "$BASE/api/posts" -H "Content-Type: application/json" -H "Authorization: Bearer $TOKEN" -d "$(body postShare)")
check "纯分享帖发布成功" '"code":200' "$R1"

R2=$(curl -s -X POST "$BASE/api/posts" -H "Content-Type: application/json" -H "Authorization: Bearer $TOKEN" -d "$(body postWithItem)")
check "带宝贝的帖子发布成功" '"code":200' "$R2"

echo "════════════ 5. 信息流（公开访问，无需 token）════════════"
FEED=$(curl -s "$BASE/api/feed?offset=0&size=20")
check "信息流可匿名访问" '"code":200' "$FEED"
check "信息流含纯分享帖（forSale=false）" '"forSale":false' "$FEED"
check "信息流含在卖的（forSale=true）" '"forSale":true' "$FEED"
check "在卖的带价格 450" '"price":450' "$FEED"
check "中文标题正确返回" '胶片机' "$FEED"

echo "════════════ 6. 帖子详情 ════════════"
PID=$(echo "$FEED" | python -c "
import json,sys
d=json.load(sys.stdin)['data']
print(next(p['id'] for p in d if p['forSale']))")
DETAIL=$(curl -s "$BASE/api/posts/$PID")
check "详情可匿名访问" '"code":200' "$DETAIL"
check "详情返回商品状态" '"itemStatus"' "$DETAIL"

echo "════════════ 7. 内容安全 ════════════"
R=$(curl -s -X POST "$BASE/api/posts" -H "Content-Type: application/json" -H "Authorization: Bearer $TOKEN" -d "$(body postBlocked)")
check "含微信号的内容被拦截" '"code":400' "$R"
check "拦截原因指明是联系方式" '联系方式' "$R"

echo "════════════ 8. 越权 ════════════"
check "删除不存在的帖子应 404" '"code":404' "$(curl -s -X DELETE "$BASE/api/posts/999999" -H "Authorization: Bearer $TOKEN")"

echo ""
echo "════════════════════════════════════"
echo "  通过 $pass 项，失败 $fail 项"
echo "════════════════════════════════════"
[ "$fail" -eq 0 ]
