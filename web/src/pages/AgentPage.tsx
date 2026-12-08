import { useMutation } from '@tanstack/react-query'
import { Bot, Send, Sparkles, BarChart3, ShieldAlert, ShieldCheck, FileText } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/misc'
import { api } from '@/lib/api'
import { useAuth } from '@/store/auth'
import type { AgentChatResponse } from '@/types'

const QUICK_ASKS = [
  { label: '最近 7 天 GMV', question: '最近七天 GMV 怎么样', icon: BarChart3 },
  { label: '数据质量', question: '数据质量怎么样', icon: ShieldCheck },
  { label: '生成周报', question: '帮我生成周报', icon: FileText },
  { label: '有哪些指标', question: '有哪些指标', icon: Sparkles },
]

export function AgentPage() {
  const { user } = useAuth()
  const isAdmin = user?.role === 'ADMIN'
  const [question, setQuestion] = useState('')
  const [answer, setAnswer] = useState('')
  const [mode, setMode] = useState('')
  const [error, setError] = useState('')

  const chat = useMutation({
    mutationFn: (q: string) =>
      api.post<AgentChatResponse>('/api/agent/chat', { question: q }),
    onSuccess: (data) => {
      setAnswer(data.answer)
      setMode(data.mode)
      setError('')
    },
    onError: (e) => setError(e instanceof Error ? e.message : '请求失败'),
  })

  const weekly = useMutation({
    mutationFn: () => api.get<string>('/api/agent/weekly-report'),
    onSuccess: (report) => {
      setAnswer(report)
      setMode('weekly-report')
      setError('')
    },
    onError: (e) => setError(e instanceof Error ? e.message : '请求失败'),
  })

  const ask = (text: string) => {
    const q = text.trim()
    if (!q) return
    setQuestion(q)
    chat.mutate(q)
  }

  const loading = chat.isPending || weekly.isPending

  if (!user) {
    return (
      <div className="mx-auto max-w-2xl py-16 text-center">
        <Bot className="mx-auto size-10 text-primary" strokeWidth={1.6} />
        <h1 className="mt-4 text-xl font-semibold text-fg">数据助手</h1>
        <p className="mt-2 text-sm text-muted">
          登录后可以问我：最近 7 天 GMV、DAU、数据质量，或者让我生成周报。
        </p>
        <Link to="/login">
          <Button className="mt-5" size="sm">去登录</Button>
        </Link>
      </div>
    )
  }

  if (!isAdmin) {
    return (
      <div className="mx-auto max-w-2xl py-16 text-center">
        <ShieldAlert className="mx-auto size-10 text-muted" strokeWidth={1.5} />
        <h1 className="mt-4 text-xl font-semibold text-fg">仅数据管理员可见</h1>
        <p className="mt-2 text-sm text-muted">
          数据助手能查询 GMV、订单数和数据质量，不对普通账户开放。
        </p>
        <Link to="/">
          <Button variant="outline" className="mt-5" size="sm">返回发现页</Button>
        </Link>
      </div>
    )
  }

  return (
    <div className="mx-auto max-w-3xl pb-24">
      <div className="flex items-start gap-3">
        <div className="flex size-11 shrink-0 items-center justify-center rounded-[var(--radius-md)] bg-primary-subtle text-primary">
          <Bot className="size-6" strokeWidth={1.8} />
        </div>
        <div>
          <h1 className="text-xl font-semibold text-fg">数据助手</h1>
          <p className="mt-1 text-[13px] text-muted">
            只读查询指标与数据质量；所有数字来自工具，不自由写 SQL。
          </p>
        </div>
      </div>

      <div className="mt-5 flex flex-wrap gap-2">
        {QUICK_ASKS.map(({ label, question: q, icon: Icon }) => (
          <Button
            key={label}
            variant="outline"
            size="sm"
            disabled={loading}
            onClick={() => ask(q)}
          >
            <Icon className="size-3.5" />
            {label}
          </Button>
        ))}
        <Button
          variant="outline"
          size="sm"
          disabled={loading}
          onClick={() => weekly.mutate()}
        >
          <FileText className="size-3.5" />
          生成本周周报
        </Button>
      </div>

      <div className="mt-5 rounded-[var(--radius-lg)] border border-border bg-surface p-4">
        <textarea
          value={question}
          onChange={(e) => setQuestion(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter' && !e.shiftKey) {
              e.preventDefault()
              ask(question)
            }
          }}
          rows={3}
          placeholder="例如：最近七天 GMV 怎么样？数据质量有没有问题？"
          className="w-full resize-none bg-transparent text-sm leading-[1.7] text-fg outline-none placeholder:text-muted/60"
        />
        <div className="mt-3 flex items-center justify-between gap-3">
          <span className="text-[11px] text-muted">
            Enter 发送，Shift + Enter 换行
          </span>
          <Button size="sm" disabled={loading} onClick={() => ask(question)}>
            <Send className="size-3.5" />
            发送
          </Button>
        </div>
      </div>

      {error && (
        <div className="mt-4 rounded-[var(--radius-md)] border border-danger/30 bg-danger/10 px-4 py-3 text-[13px] text-danger">
          {error}
        </div>
      )}

      {answer && (
        <div className="mt-5 rounded-[var(--radius-lg)] border border-border bg-surface p-5">
          <div className="mb-3 flex items-center gap-2">
            <Badge tone={mode === 'spring-ai' ? 'primary' : 'neutral'}>
              {mode === 'spring-ai'
                ? 'Spring AI'
                : mode === 'weekly-report'
                  ? '周报草稿'
                  : '规则模式'}
            </Badge>
            <span className="text-[11px] text-muted">
              数字来自 ClickHouse / MySQL 指标查询
            </span>
          </div>
          <pre className="overflow-x-auto whitespace-pre-wrap font-sans text-[13px] leading-[1.8] text-fg">
            {answer}
          </pre>
        </div>
      )}
    </div>
  )
}
