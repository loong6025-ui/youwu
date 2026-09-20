/** 与后端 Result<T> 对应 */
export interface ApiResult<T> {
  code: number
  message: string
  data: T
}

/** 与后端 ErrorCode 对应 */
export const ErrorCode = {
  SUCCESS: 200,
  BAD_REQUEST: 400,
  UNAUTHORIZED: 401,
  FORBIDDEN: 403,
  NOT_FOUND: 404,
  CONFLICT: 409,
  TOO_MANY_REQUESTS: 429,
  INTERNAL_ERROR: 500,
} as const

/**
 * 帖子视图。与后端 PostVO 一一对应。
 *
 * ★ itemId 为 null 表示这是一条纯分享帖 —— 前端据此决定渲染
 *   "价格胶囊 + 想要按钮"还是纯内容卡片。整个产品最核心的一个字段。
 */
export interface PostVO {
  id: number
  title: string
  content: string | null
  images: string[] | null
  tags: string[] | null

  userId: number
  authorNickname: string
  authorAvatar: string | null

  itemId: number | null
  price: number | null
  originalPrice: number | null
  conditionLv: number | null
  negotiable: number | null
  itemStatus: number | null

  viewCount: number
  likeCount: number
  collectCount: number
  commentCount: number
  createTime: string

  /** 后端 isForSale() 的序列化结果，等价于 itemId != null */
  forSale: boolean
}

/** 发布请求。item 为 null 即纯分享 —— 一个字段表达整个产品的分叉 */
export interface CreatePostRequest {
  title: string
  content?: string
  images?: string[]
  tags?: string[]
  item?: ItemSpec | null
}

export interface ItemSpec {
  price: number
  originalPrice?: number | null
  conditionLv?: number | null
  negotiable?: boolean
  minPrice?: number | null
  delivery?: number
  category?: string | null
}

export interface UserVO {
  id: number
  username: string
  nickname: string
  avatarUrl: string | null
  bio: string | null
  creditScore: number
  createTime: string
}
