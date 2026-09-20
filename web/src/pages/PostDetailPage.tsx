import { useQuery } from '@tanstack/react-query'
import { ArrowLeft, Heart, MessageCircle, Star } from 'lucide-react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { Avatar, Badge, EmptyState, Skeleton } from '@/components/ui/misc'
import { api } from '@/lib/api'
import { CONDITION_LABEL, formatCount, formatPrice, relativeTime } from '@/lib/utils'
import { useAuth } from '@/store/auth'
import type { PostVO } from '@/types'

export function PostDetailPage() {
  const { postId } = useParams<{ postId: string }>()
  const navigate = useNavigate()
  const { user } = useAuth()

  const { data: post, isLoading, isError } = useQuery({
    queryKey: ['post', postId],
    queryFn: () => api.get<PostVO>(`/api/posts/${postId}`, false),
    enabled: Boolean(postId),
  })

  if (isLoading) {
    return (
      <div className="mx-auto max-w-2xl space-y-4">
        <Skeleton className="aspect-[4/3] w-full rounded-[var(--radius-lg)]" />
        <Skeleton className="h-6 w-2/3" />
        <Skeleton className="h-20 w-full" />
      </div>
    )
  }

  if (isError || !post) {
    return (
      <EmptyState
        title="内容不存在"
        description="它可能已被作者删除"
        action={
          <Button variant="outline" size="sm" onClick={() => navigate('/')}>
            返回首页
          </Button>
        }
      />
    )
  }

  const isOwner = user?.id === post.userId

  return (
    <div className="mx-auto max-w-2xl pb-24">
      <button
        type="button"
        onClick={() => navigate(-1)}
        className="mb-4 inline-flex items-center gap-1 text-[13px] text-muted transition-colors hover:text-fg"
      >
        <ArrowLeft className="size-4" />
        返回
      </button>

      {/* 图片 */}
      {post.images && post.images.length > 0 && (
        <div className="mb-5 space-y-3">
          {post.images.map((src) => (
            <img
              key={src}
              src={src}
              alt=""
              className="w-full rounded-[var(--radius-lg)] border border-border object-cover"
            />
          ))}
        </div>
      )}

      {/* 作者 */}
      <div className="mb-4 flex items-center gap-2.5">
        <Avatar src={post.authorAvatar} name={post.authorNickname} size={36} />
        <div className="min-w-0 flex-1">
          <p className="truncate text-[14px] font-medium text-fg">
            {post.authorNickname}
          </p>
          <p className="text-[12px] text-muted">{relativeTime(post.createTime)}</p>
        </div>
      </div>

      {/* 标题与正文 */}
      <h1 className="text-[20px] leading-snug font-semibold text-fg">{post.title}</h1>
      {post.content && (
        <p className="mt-3 text-[14.5px] leading-[1.75] whitespace-pre-wrap text-fg/90">
          {post.content}
        </p>
      )}

      {post.tags && post.tags.length > 0 && (
        <div className="mt-3 flex flex-wrap gap-2 text-[13px] text-primary">
          {post.tags.map((t) => (
            <span key={t}>#{t}</span>
          ))}
        </div>
      )}

      {/* ★ 交易区块：只有挂着宝贝的帖子才出现 */}
      {post.forSale && (
        <div className="mt-6 rounded-[var(--radius-lg)] border border-border bg-surface p-5">
          <div className="flex items-end justify-between gap-4">
            <div>
              <div className="flex items-baseline gap-2">
                <span className="text-[28px] leading-none font-semibold text-accent tabular">
                  ¥{formatPrice(post.price)}
                </span>
                {post.originalPrice != null && post.originalPrice > (post.price ?? 0) && (
                  <span className="text-[13px] text-muted line-through tabular">
                    ¥{formatPrice(post.originalPrice)}
                  </span>
                )}
              </div>

              <div className="mt-2.5 flex flex-wrap items-center gap-1.5">
                {post.conditionLv != null && (
                  <Badge tone="neutral">
                    {CONDITION_LABEL[post.conditionLv] ?? `${post.conditionLv} 成新`}
                  </Badge>
                )}
                {post.negotiable === 1 && <Badge tone="trade">可小刀</Badge>}
                {post.itemStatus === 2 && <Badge tone="warning">已售出</Badge>}
              </div>
            </div>

            {/* 珊瑚色只出现在这里 —— 它是"要花钱了"的视觉信号 */}
            {post.itemStatus === 2 ? (
              <Button variant="outline" size="lg" disabled>
                已售出
              </Button>
            ) : isOwner ? (
              <Button variant="outline" size="lg" disabled>
                这是你的宝贝
              </Button>
            ) : (
              <Button
                variant="trade"
                size="lg"
                onClick={() =>
                  alert('下单流程属于 M3 交易闭环，当前阶段尚未实现')
                }
              >
                想要
              </Button>
            )}
          </div>

          {post.negotiable === 1 && (
            <p className="mt-3 text-[12px] text-muted">
              卖家接受议价。交易全程在平台内完成，不要脱离平台私下转账。
            </p>
          )}
        </div>
      )}

      {/* 互动栏 */}
      <div className="mt-6 flex items-center gap-6 border-t border-border pt-4 text-muted">
        <span className="inline-flex items-center gap-1.5 text-[13px]">
          <Heart className="size-4" strokeWidth={1.8} />
          <span className="tabular">{formatCount(post.likeCount)}</span>
        </span>
        <span className="inline-flex items-center gap-1.5 text-[13px]">
          <Star className="size-4" strokeWidth={1.8} />
          <span className="tabular">{formatCount(post.collectCount)}</span>
        </span>
        <span className="inline-flex items-center gap-1.5 text-[13px]">
          <MessageCircle className="size-4" strokeWidth={1.8} />
          <span className="tabular">{formatCount(post.commentCount)}</span>
        </span>
        <span className="ml-auto text-[12px]">
          {formatCount(post.viewCount)} 次浏览
        </span>
      </div>

      {isOwner && (
        <p className="mt-6 text-[12px] text-muted">
          这是你发布的内容。
          <Link to="/me" className="ml-1 text-primary hover:underline">
            去我的主页
          </Link>
        </p>
      )}
    </div>
  )
}
