import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { Avatar, EmptyState } from '@/components/ui/misc'
import { api } from '@/lib/api'
import { relativeTime } from '@/lib/utils'
import { useAuth } from '@/store/auth'
import type { CommentVO } from '@/types'

/**
 * 评论区。评论独立存 comment 表，列表公开、发布需要登录。
 */
export function CommentsSection({ postId }: { postId: number }) {
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const [content, setContent] = useState('')
  const [error, setError] = useState('')

  const { data: comments, isLoading } = useQuery({
    queryKey: ['comments', postId],
    queryFn: () => api.get<CommentVO[]>(`/api/posts/${postId}/comments`),
  })

  const refresh = () => {
    queryClient.invalidateQueries({ queryKey: ['comments', postId] })
    queryClient.invalidateQueries({ queryKey: ['post'] })
  }

  const add = useMutation({
    mutationFn: (text: string) =>
      api.post<number>(`/api/posts/${postId}/comments`, { content: text }),
    onSuccess: () => {
      setContent('')
      setError('')
      refresh()
    },
    onError: (e) => setError(e instanceof Error ? e.message : '评论失败'),
  })

  const remove = useMutation({
    mutationFn: (commentId: number) => api.del<void>(`/api/comments/${commentId}`),
    onSuccess: refresh,
    onError: (e) => setError(e instanceof Error ? e.message : '删除失败'),
  })

  return (
    <section className="mt-8 border-t border-border pt-6">
      <div className="flex items-center justify-between">
        <h2 className="text-[15px] font-semibold text-fg">
          评论 {comments && comments.length > 0 ? `(${comments.length})` : ''}
        </h2>
      </div>

      {user ? (
        <div className="mt-3">
          <textarea
            value={content}
            onChange={(e) => setContent(e.target.value)}
            rows={2}
            maxLength={500}
            placeholder="说点什么…"
            className="w-full resize-none rounded-[var(--radius-md)] border border-border bg-transparent px-3 py-2 text-[13px] text-fg outline-none focus:border-primary focus:ring-2 focus:ring-primary/15"
          />
          <div className="mt-2 flex justify-end">
            <Button
              size="sm"
              loading={add.isPending}
              disabled={!content.trim()}
              onClick={() => add.mutate(content)}
            >
              发表评论
            </Button>
          </div>
        </div>
      ) : (
        <p className="mt-3 text-[12px] text-muted">
          <Link to="/login" className="text-primary hover:underline">登录</Link>
          后参与评论
        </p>
      )}

      {error && <p className="mt-2 text-[12px] text-danger">{error}</p>}

      <div className="mt-4 space-y-3">
        {isLoading && <p className="text-[12px] text-muted">加载评论…</p>}
        {!isLoading && (!comments || comments.length === 0) && (
          <EmptyState title="还没有评论" description="来做第一个说话的人。" />
        )}
        {comments?.map((comment) => (
          <div key={comment.id} className="flex gap-2.5">
            <Avatar src={comment.authorAvatar} name={comment.authorNickname} size={30} />
            <div className="min-w-0 flex-1">
              <div className="flex items-center gap-2">
                <span className="text-[12px] font-medium text-fg">
                  {comment.authorNickname}
                </span>
                <span className="text-[11px] text-muted">
                  {relativeTime(comment.createTime)}
                </span>
                {user?.id === comment.userId && (
                  <button
                    type="button"
                    disabled={remove.isPending}
                    onClick={() => remove.mutate(comment.id)}
                    className="ml-auto text-[11px] text-muted transition-colors hover:text-danger"
                  >
                    删除
                  </button>
                )}
              </div>
              <p className="mt-1 text-[13px] leading-[1.7] whitespace-pre-wrap text-fg/90">
                {comment.content}
              </p>
            </div>
          </div>
        ))}
      </div>
    </section>
  )
}
