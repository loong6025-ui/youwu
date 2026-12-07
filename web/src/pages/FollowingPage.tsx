import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { WaterfallGrid } from '@/components/WaterfallGrid'
import { Button } from '@/components/ui/button'
import { EmptyState } from '@/components/ui/misc'
import { api } from '@/lib/api'
import { useAuth } from '@/store/auth'
import type { PostVO } from '@/types'

/**
 * 关注流：只看当前用户关注的人的帖子。
 * 与发现流的区别只在数据源，渲染复用同一套瀑布流。
 */
export function FollowingPage() {
  const { user } = useAuth()
  const { data, isLoading, isError, error } = useQuery({
    queryKey: ['following'],
    queryFn: () => api.get<PostVO[]>('/api/feed/following'),
    enabled: Boolean(user),
  })

  if (!user) {
    return (
      <EmptyState
        title="登录后查看关注流"
        description="关注喜欢的作者，他们的新内容会出现在这里。"
        action={
          <Link to="/login">
            <Button size="sm">去登录</Button>
          </Link>
        }
      />
    )
  }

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

  if (!data || data.length === 0) {
    return (
      <EmptyState
        title="还没有关注的人"
        description="去发现页看看，点进帖子详情关注作者，他们的内容就会出现在这里。"
        action={
          <Link to="/">
            <Button size="sm">去发现</Button>
          </Link>
        }
      />
    )
  }

  return <WaterfallGrid posts={data} />
}
