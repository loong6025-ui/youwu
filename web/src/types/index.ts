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

  /** 当前登录用户是否已点赞/收藏/关注作者 */
  liked: boolean
  collected: boolean
  followed: boolean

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
  /** USER 普通用户 / ADMIN 数据管理员。经营数据入口只对 ADMIN 展示 */
  role: string
  createTime: string
}

/** 数据 Agent 回答。mode: spring-ai / rule-based / weekly-report */
export interface AgentChatResponse {
  answer: string
  mode: string
}

/** 物灵形象参数 */
export interface AvatarHint {
  palette: string
  eyes: string
  ears: string
  accent?: string
}

/** 物灵档案 */
export interface PetProfileVO {
  id: number
  name: string
  species: string
  tagline: string
  traits: string[]
  avatarHint: AvatarHint
  tone: string | null
  active: boolean
}

/** 物灵历史消息 */
export interface PetMessageVO {
  id: number
  role: 'user' | 'pet'
  content: string
  mode: string | null
  createTime: string
}

/** 物灵对话回答。mode: spring-ai / rule-based */
export interface PetChatResponse {
  answer: string
  mode: string
}

/** 点赞/收藏切换结果 */
export interface InteractionVO {
  liked: boolean
  collected: boolean
  likeCount: number
  collectCount: number
}

/** 评论 */
export interface CommentVO {
  id: number
  postId: number
  userId: number
  authorNickname: string
  authorAvatar: string | null
  content: string
  createTime: string
}

/**
 * 交易订单。状态码与后端 TradeOrder 常量一一对应。
 *
 * 订单状态与资金状态是独立字段：纠纷期间订单可能停在"已签收"，
 * 但资金仍在托管中，单一状态字段表达不了这个中间态。
 */
export interface TradeOrderVO {
  id: number
  orderNo: string
  itemId: number
  buyerId: number
  sellerId: number
  amount: number
  orderStatus: number
  fundStatus: number
  createTime: string
  payTime: string | null
  shipTime: string | null
  receiveTime: string | null
  finishTime: string | null
  /** 展示字段，由后端批量补齐 */
  postId: number | null
  itemTitle: string | null
  itemCover: string | null
  buyerNickname: string | null
  sellerNickname: string | null
}

export const ORDER_STATUS_LABEL: Record<number, string> = {
  10: '待付款',
  20: '待发货',
  30: '待收货',
  40: '待确认',
  50: '已完成',
  90: '已取消',
  91: '退款中',
  92: '已退款',
}

export const FUND_STATUS_LABEL: Record<number, string> = {
  0: '未托管',
  1: '资金托管中',
  2: '已放款',
  3: '已退回',
}

/** 指标时间点 */
export interface MetricPoint {
  dt: string
  value: number
}

/** 数据质量结果 */
export interface DqResultVO {
  id: number
  ruleCode: string
  checkDate: string
  status: 'PASS' | 'WARN' | 'FAIL'
  actualValue: string | null
  expectedValue: string | null
  detail: string | null
  checkedAt: string | null
}
