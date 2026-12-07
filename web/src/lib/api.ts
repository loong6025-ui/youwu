import { ErrorCode, type ApiResult } from '@/types'

/* ============================================================================
   令牌存储 —— 一个需要说明的权衡

   当前把 JWT 放在 localStorage。这个选择的代价是：
   一旦页面存在 XSS，令牌可被脚本读取。

   更安全的方案是 httpOnly + Secure + SameSite 的 Cookie，脚本读不到。
   但那需要后端配套 CSRF 防护（SameSite=Lax 能挡掉大部分，POST 仍需 token），
   是一整套额外机制。本项目当前选择 localStorage，并配合两条缓解措施：
     1. React 默认转义插值，未使用 dangerouslySetInnerHTML
     2. 令牌有 24 小时有效期，泄露窗口有限

   这是一个【已知的、有意识的取舍】，不是疏忽。要迁移到 Cookie 方案时，
   改动集中在后端 JwtInterceptor 与本文件。
   ========================================================================= */

const TOKEN_KEY = 'youwu_token'

export const tokenStore = {
  get: () => localStorage.getItem(TOKEN_KEY),
  set: (token: string) => localStorage.setItem(TOKEN_KEY, token),
  clear: () => localStorage.removeItem(TOKEN_KEY),
}

/** 业务异常。后端返回非 200 业务码时抛出，调用方按 code 区分处理 */
export class ApiError extends Error {
  // 显式声明字段而非构造函数参数属性 —— tsconfig 开了 erasableSyntaxOnly，
  // 要求所有 TS 语法都能被直接擦除，参数属性不满足这个条件。
  readonly code: number

  constructor(code: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.code = code
  }

  get isUnauthorized() {
    return this.code === ErrorCode.UNAUTHORIZED
  }
}

/** 令牌失效时的回调，由 App 注入，用于跳转登录页 */
let onUnauthorized: (() => void) | null = null
export function setUnauthorizedHandler(fn: () => void) {
  onUnauthorized = fn
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE'
  body?: unknown
  /** 公开接口不需要令牌，显式声明可避免无谓的 header */
  auth?: boolean
  /** 额外请求头，例如下单的 Idempotency-Key */
  headers?: Record<string, string>
}

async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, auth = true, headers: extraHeaders } = options

  const headers: Record<string, string> = { ...extraHeaders }
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }
  if (auth) {
    const token = tokenStore.get()
    if (token) {
      headers['Authorization'] = `Bearer ${token}`
    }
  }

  let res: Response
  try {
    res = await fetch(path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    // 网络层失败（断网、后端没起）走这里，与业务错误区分开
    throw new ApiError(-1, '网络连接失败，请检查后端服务是否已启动')
  }

  if (!res.ok) {
    throw new ApiError(res.status, `请求失败（HTTP ${res.status}）`)
  }

  const payload = (await res.json()) as ApiResult<T>

  if (payload.code !== ErrorCode.SUCCESS) {
    if (payload.code === ErrorCode.UNAUTHORIZED) {
      tokenStore.clear()
      onUnauthorized?.()
    }
    throw new ApiError(payload.code, payload.message)
  }

  return payload.data
}

export const api = {
  get: <T,>(path: string, auth = true) => request<T>(path, { method: 'GET', auth }),
  post: <T,>(
    path: string,
    body?: unknown,
    auth = true,
    headers?: Record<string, string>,
  ) => request<T>(path, { method: 'POST', body, auth, headers }),
  del: <T,>(path: string) => request<T>(path, { method: 'DELETE' }),
}
