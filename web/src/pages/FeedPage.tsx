import { useInfiniteQuery } from '@tanstack/react-query'
import { Search, X } from 'lucide-react'
import { useEffect, useState } from 'react'
import { WaterfallGrid } from '@/components/WaterfallGrid'
import { EmptyState } from '@/components/ui/misc'
import { Button } from '@/components/ui/button'
import { Link } from 'react-router-dom'
import { api } from '@/lib/api'
import type { PostVO } from '@/types'

const PAGE_SIZE = 20

export function FeedPage() {
  const [input, setInput] = useState('')
  const [keyword, setKeyword] = useState('')

  // 输入防抖：300ms 内不再变化才发请求，避免每敲一个字打一次后端
  useEffect(() => {
    const timer = setTimeout(() => setKeyword(input.trim()), 300)
    return () => clearTimeout(timer)
  }, [input])

  const { data, isLoading, isFetchingNextPage, hasNextPage, fetchNextPage, isError, error } =
    useInfiniteQuery({
      queryKey: ['feed', keyword],
      initialPageParam: 0,
      queryFn: ({ pageParam }) => {
        const params = new URLSearchParams({
          offset: String(pageParam),
          size: String(PAGE_SIZE),
        })
        if (keyword) params.set('keyword', keyword)
        return api.get<PostVO[]>(`/api/feed?${params.toString()}`)
      },
      getNextPageParam: (lastPage, allPages) =>
        // 返回不满一页说明到底了
        lastPage.length < PAGE_SIZE ? undefined : allPages.length * PAGE_SIZE,
    })

  const posts = data?.pages.flat() ?? []
  const searching = keyword.length > 0

  const clearSearch = () => {
    setInput('')
    setKeyword('')
  }

  return (
    <div>
      {/* 搜索框始终在顶部：加载中也能输入，不会因为瀑布流刷新而消失 */}
      <div className="mb-5 flex items-center gap-2 rounded-[var(--radius-md)] border border-border bg-surface px-3.5 py-2.5 transition-colors focus-within:border-primary">
        <Search className="size-4 shrink-0 text-muted" strokeWidth={1.8} />
        <input
          value={input}
          onChange={(e) => setInput(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter') setKeyword(input.trim())
          }}
          placeholder="搜索帖子、商品、标签…"
          aria-label="搜索内容"
          className="min-w-0 flex-1 bg-transparent text-sm text-fg outline-none placeholder:text-muted/60"
        />
        {input && (
          <button
            type="button"
            onClick={clearSearch}
            aria-label="清空搜索"
            className="flex size-6 shrink-0 items-center justify-center rounded-full text-muted transition-colors hover:bg-surface-hover hover:text-fg"
          >
            <X className="size-3.5" strokeWidth={1.8} />
          </button>
        )}
      </div>

      {searching && (
        <p className="mb-4 text-[12px] text-muted">
          搜索「{keyword}」的结果
        </p>
      )}

      {isLoading ? (
        <WaterfallGrid posts={[]} loading />
      ) : isError ? (
        <EmptyState
          title="加载失败"
          description={error instanceof Error ? error.message : '请稍后重试'}
        />
      ) : posts.length === 0 ? (
        <EmptyState
          title={searching ? '没有找到相关内容' : '还没有内容'}
          description={
            searching
              ? '换个关键词试试，或者发一条相关内容。'
              : '这里会同时出现大家的分享和在卖的闲置 —— 发一条试试？'
          }
          action={
            searching ? (
              <Button variant="outline" size="sm" onClick={clearSearch}>
                清除搜索
              </Button>
            ) : (
              <Link to="/publish">
                <Button size="sm">去发布</Button>
              </Link>
            )
          }
        />
      ) : (
        <WaterfallGrid
          posts={posts}
          loading={isFetchingNextPage}
          hasMore={hasNextPage}
          onLoadMore={() => {
            if (hasNextPage && !isFetchingNextPage) void fetchNextPage()
          }}
        />
      )}
    </div>
  )
}
