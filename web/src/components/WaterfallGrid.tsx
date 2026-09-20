import { useEffect, useRef } from 'react'
import { PostCard, PostCardSkeleton } from '@/components/PostCard'
import type { PostVO } from '@/types'

interface Props {
  posts: PostVO[]
  loading?: boolean
  hasMore?: boolean
  onLoadMore?: () => void
}

/**
 * 双列瀑布流。
 *
 * 用 CSS 多列布局（columns-2）实现，而不是 JS 计算位置：
 *   · 纯 CSS，无布局抖动，无 ResizeObserver
 *   · break-inside-avoid 保证卡片不被拦腰截断
 *
 * 代价：多列布局是【纵向填充】的，视觉阅读顺序是"先左列到底、再右列"，
 * 与数据顺序不完全一致。对瀑布流而言这是通行做法，可接受。
 *
 * 为什么是双列而不是抖音式单列（蓝图 §3.2.2）：
 *   双列"先选后看"，用户点击是主动的，点进去后耐心更高，适合需要阅读的图文；
 *   且对腰尾部创作者友好，不会让头部越来越头部。
 *   单列的容错率低，需要极强的算法做支撑 —— 我们没有，也不该假装有。
 */
export function WaterfallGrid({ posts, loading, hasMore, onLoadMore }: Props) {
  const sentinel = useRef<HTMLDivElement>(null)

  // 触底加载。用 IntersectionObserver 而不是监听 scroll 事件 ——
  // 后者在滚动时需要频繁触发主线程计算，移动端尤其卡。
  useEffect(() => {
    const el = sentinel.current
    if (!el || !onLoadMore || !hasMore) return

    const observer = new IntersectionObserver(
      (entries) => {
        if (entries[0]?.isIntersecting) onLoadMore()
      },
      { rootMargin: '400px' }, // 提前 400px 触发，滚动体验更连贯
    )
    observer.observe(el)
    return () => observer.disconnect()
  }, [onLoadMore, hasMore])

  return (
    <>
      <div className="columns-2 gap-4 md:columns-3 xl:columns-4">
        {posts.map((post) => (
          <PostCard key={post.id} post={post} />
        ))}
        {loading && (
          <>
            <PostCardSkeleton />
            <PostCardSkeleton tall />
            <PostCardSkeleton />
          </>
        )}
      </div>

      {/* 触底哨兵 */}
      <div ref={sentinel} className="h-4" />

      {!hasMore && posts.length > 0 && (
        <p className="py-8 text-center text-[13px] text-muted">已经到底啦</p>
      )}
    </>
  )
}
