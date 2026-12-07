import { Heart, Star } from 'lucide-react'
import { useState, type MouseEvent } from 'react'
import { Link } from 'react-router-dom'
import { Avatar, Badge, Skeleton } from '@/components/ui/misc'
import { api } from '@/lib/api'
import { CONDITION_LABEL, cn, formatCount, formatPrice, relativeTime } from '@/lib/utils'
import type { InteractionVO, PostVO } from '@/types'

/**
 * 信息流卡片。
 *
 * ★ 本组件是整个产品的门面，要在一张卡片上同时表达两件事：
 *     "这是一条内容" 与 "这件东西在卖"。
 *
 *   两种形态共享完全相同的骨架（封面 / 标题 / 作者 / 互动），
 *   差异只有一处：在卖的内容多一行价格胶囊。
 *   这个克制是刻意的 —— 如果卖货的卡片长得和分享卡片完全不同，
 *   信息流就会割裂成两个世界，那正是我们想避免的"双引擎"。
 */
export function PostCard({ post }: { post: PostVO }) {
  const cover = post.images?.[0]
  const [liked, setLiked] = useState(post.liked)
  const [collected, setCollected] = useState(post.collected)
  const [likeCount, setLikeCount] = useState(post.likeCount)
  const [collectCount, setCollectCount] = useState(post.collectCount)
  const [busy, setBusy] = useState(false)

  const toggle = async (e: MouseEvent<HTMLButtonElement>, kind: 'like' | 'collect') => {
    e.preventDefault()
    e.stopPropagation()
    if (busy) return
    setBusy(true)
    try {
      const result = await api.post<InteractionVO>(`/api/posts/${post.id}/${kind}`)
      setLiked(result.liked)
      setCollected(result.collected)
      setLikeCount(result.likeCount)
      setCollectCount(result.collectCount)
    } catch {
      // 401 由 api.ts 统一跳登录；其他错误静默，不打断浏览
    } finally {
      setBusy(false)
    }
  }

  return (
    <Link
      to={`/p/${post.id}`}
      className={cn(
        'group mb-4 block break-inside-avoid overflow-hidden rounded-[var(--radius-lg)]',
        // 用边框而非阴影分隔 —— 这是「简洁」的关键
        'border border-border bg-surface transition-colors duration-200',
        'hover:border-border-strong',
      )}
    >
      {/* 封面。固定 3:4 —— 小红书的封面事实标准，双列下节奏最稳 */}
      <div className="relative aspect-[3/4] w-full overflow-hidden bg-surface-hover">
        {cover ? (
          <img
            src={cover}
            alt={post.title}
            loading="lazy"
            className="size-full object-cover transition-transform duration-300 group-hover:scale-[1.02]"
          />
        ) : (
          <div className="flex size-full items-center justify-center px-4 text-center text-[13px] leading-relaxed text-muted">
            {post.title}
          </div>
        )}

        {/* 在卖标记：贴在封面右下角，不抢内容 */}
        {post.forSale && (
          <div className="absolute right-2 bottom-2 flex items-center gap-1 rounded-[var(--radius-sm)] bg-black/55 px-2 py-1 backdrop-blur-sm">
            <span className="text-[15px] leading-none font-semibold text-white tabular">
              ¥{formatPrice(post.price)}
            </span>
          </div>
        )}
      </div>

      {/* 正文区 */}
      <div className="p-3">
        <h3 className="line-clamp-2 text-sm leading-[1.5] font-medium text-fg">
          {post.title}
        </h3>

        {/* 交易信息：颜色克制，不用大色块 */}
        {post.forSale && (
          <div className="mt-2 flex flex-wrap items-center gap-1.5">
            {post.conditionLv != null && (
              <Badge tone="neutral">
                {CONDITION_LABEL[post.conditionLv] ?? `${post.conditionLv} 成新`}
              </Badge>
            )}
            {post.negotiable === 1 && <Badge tone="trade">可小刀</Badge>}
          </div>
        )}

        {/* 标签 */}
        {post.tags && post.tags.length > 0 && (
          <div className="mt-2 flex flex-wrap gap-1 text-[11px] text-muted">
            {post.tags.slice(0, 3).map((tag) => (
              <span key={tag}>#{tag}</span>
            ))}
          </div>
        )}

        {/* 作者与互动 */}
        <div className="mt-3 flex items-center justify-between gap-2">
          <div className="flex min-w-0 items-center gap-1.5">
            <Avatar src={post.authorAvatar} name={post.authorNickname} size={20} />
            <span className="truncate text-[12px] text-muted">
              {post.authorNickname}
            </span>
          </div>

          <div className="flex shrink-0 items-center gap-2 text-[12px] text-muted">
            <button
              type="button"
              disabled={busy}
              onClick={(e) => toggle(e, 'like')}
              className="inline-flex items-center gap-0.5 transition-colors hover:text-red-500 disabled:opacity-60"
              aria-label={liked ? '取消点赞' : '点赞'}
            >
              <Heart
                className={cn(
                  'size-3.5 transition-colors',
                  liked ? 'fill-red-500 text-red-500' : 'text-muted',
                )}
                strokeWidth={1.8}
              />
              <span className="tabular">{formatCount(likeCount)}</span>
            </button>
            <button
              type="button"
              disabled={busy}
              onClick={(e) => toggle(e, 'collect')}
              className="inline-flex items-center gap-0.5 transition-colors hover:text-amber-500 disabled:opacity-60"
              aria-label={collected ? '取消收藏' : '收藏'}
            >
              <Star
                className={cn(
                  'size-3.5 transition-colors',
                  collected ? 'fill-amber-400 text-amber-500' : 'text-muted',
                )}
                strokeWidth={1.8}
              />
              <span className="tabular">{formatCount(collectCount)}</span>
            </button>
            <span className="tabular">{relativeTime(post.createTime)}</span>
          </div>
        </div>
      </div>
    </Link>
  )
}

/** 加载态卡片。尺寸与真实卡片对齐，避免加载完成时的布局跳动 */
export function PostCardSkeleton({ tall }: { tall?: boolean }) {
  return (
    <div className="mb-4 break-inside-avoid overflow-hidden rounded-[var(--radius-lg)] border border-border bg-surface">
      <Skeleton className={cn('w-full rounded-none', tall ? 'aspect-[3/5]' : 'aspect-[3/4]')} />
      <div className="space-y-2 p-3">
        <Skeleton className="h-4 w-4/5" />
        <Skeleton className="h-4 w-3/5" />
        <div className="flex items-center gap-2 pt-1">
          <Skeleton className="size-5 rounded-full" />
          <Skeleton className="h-3 w-16" />
        </div>
      </div>
    </div>
  )
}
