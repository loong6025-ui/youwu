import { useInfiniteQuery } from '@tanstack/react-query'
import { WaterfallGrid } from '@/components/WaterfallGrid'
import { EmptyState } from '@/components/ui/misc'
import { Button } from '@/components/ui/button'
import { Link } from 'react-router-dom'
import { api } from '@/lib/api'
import type { PostVO } from '@/types'

const PAGE_SIZE = 20

export function FeedPage() {
  const { data, isLoading, isFetchingNextPage, hasNextPage, fetchNextPage, isError, error } =
    useInfiniteQuery({
      queryKey: ['feed'],
      initialPageParam: 0,
      queryFn: ({ pageParam }) =>
        api.get<PostVO[]>(`/api/feed?offset=${pageParam}&size=${PAGE_SIZE}`, false),
      getNextPageParam: (lastPage, allPages) =>
        // 返回不满一页说明到底了
        lastPage.length < PAGE_SIZE ? undefined : allPages.length * PAGE_SIZE,
    })

  const posts = data?.pages.flat() ?? []

  if (isLoading) {
    return <WaterfallGrid posts={[]} loading />
  }

  if (isError) {
    return (
      <EmptyState
        title="加载失败"
        description={error instanceof Error ? error.message : '请稍后重试'}
      />
    )
  }

  if (posts.length === 0) {
    return (
      <EmptyState
        title="还没有内容"
        description="这里会同时出现大家的分享和在卖的闲置 —— 发一条试试？"
        action={
          <Link to="/publish">
            <Button size="sm">去发布</Button>
          </Link>
        }
      />
    )
  }

  return (
    <WaterfallGrid
      posts={posts}
      loading={isFetchingNextPage}
      hasMore={hasNextPage}
      onLoadMore={() => {
        if (hasNextPage && !isFetchingNextPage) void fetchNextPage()
      }}
    />
  )
}
