import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { BarChart3, RefreshCw, ShieldAlert } from 'lucide-react'
import { Link } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { Badge, EmptyState } from '@/components/ui/misc'
import { api } from '@/lib/api'
import { formatCount, formatPrice } from '@/lib/utils'
import { useAuth } from '@/store/auth'
import type { DqResultVO, MetricPoint } from '@/types'

const DATE_MS = 24 * 60 * 60 * 1000
const isoDate = (date: Date) => date.toISOString().slice(0, 10)

const sum = (points: MetricPoint[] = []) =>
  points.reduce((total, point) => total + Number(point.value ?? 0), 0)

const avg = (points: MetricPoint[] = []) =>
  points.length === 0 ? 0 : sum(points) / points.length

const DQ_TONE: Record<string, string> = {
  PASS: 'border-emerald-200 bg-emerald-50 text-emerald-700',
  WARN: 'border-amber-200 bg-amber-50 text-amber-700',
  FAIL: 'border-rose-200 bg-rose-50 text-rose-700',
}

function TrendChart({ points }: { points: MetricPoint[] }) {
  if (points.length === 0) {
    return <p className="py-10 text-center text-[13px] text-muted">暂无趋势数据</p>
  }
  const width = 720
  const height = 200
  const pad = 28
  const values = points.map((point) => Number(point.value ?? 0))
  const max = Math.max(1, ...values)
  const step = (width - pad * 2) / Math.max(1, values.length - 1)
  const coords = values.map((value, index) => [
    pad + index * step,
    height - pad - (value / max) * (height - pad * 2),
  ])
  const polyline = coords.map(([x = 0, y = 0]) => `${x},${y}`).join(' ')

  return (
    <svg viewBox={`0 0 ${width} ${height}`} className="w-full">
      <line x1={pad} y1={height - pad} x2={width - pad} y2={height - pad} stroke="currentColor" opacity="0.15" />
      <polyline
        points={polyline}
        fill="none"
        stroke="oklch(0.55 0.09 195)"
        strokeWidth="3"
        strokeLinejoin="round"
        strokeLinecap="round"
      />
      {coords.map(([x = 0, y = 0], index) => (
        <circle key={index} cx={x} cy={y} r="3.5" fill="oklch(0.55 0.09 195)" />
      ))}
      <text x={pad} y={height - 8} fontSize="11" fill="currentColor" opacity="0.55">
        {points[0]?.dt}
      </text>
      <text x={width - pad} y={height - 8} textAnchor="end" fontSize="11" fill="currentColor" opacity="0.55">
        {points[points.length - 1]?.dt}
      </text>
    </svg>
  )
}

export function DashboardPage() {
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const isAdmin = user?.role === 'ADMIN'
  const end = new Date()
  const start = new Date(end.getTime() - 6 * DATE_MS)
  const startDate = isoDate(start)
  const endDate = isoDate(end)

  const overview = useQuery({
    queryKey: ['dashboard-overview', startDate, endDate],
    queryFn: () =>
      api.get<Record<string, MetricPoint[]>>(
        `/api/metrics/overview?start=${startDate}&end=${endDate}`,
      ),
    enabled: isAdmin,
  })

  const dq = useQuery({
    queryKey: ['dq-results'],
    queryFn: () => api.get<DqResultVO[]>('/api/dq/results'),
    enabled: isAdmin,
  })

  const runDq = useMutation({
    mutationFn: () => api.post<DqResultVO[]>('/api/dq/run'),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['dq-results'] }),
  })

  if (!user) {
    return (
      <div className="mx-auto max-w-2xl py-16 text-center">
        <BarChart3 className="mx-auto size-10 text-primary" strokeWidth={1.5} />
        <h1 className="mt-4 text-xl font-semibold text-fg">数据看板</h1>
        <p className="mt-2 text-sm text-muted">登录后查看 GMV、DAU、内容指标与数据质量。</p>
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
          GMV、订单数、数据质量属于经营数据，不对普通账户开放。
        </p>
        <Link to="/">
          <Button variant="outline" className="mt-5" size="sm">返回发现页</Button>
        </Link>
      </div>
    )
  }

  const metrics = overview.data ?? {}
  const gmv = sum(metrics.gmv)
  const orderCount = sum(metrics.order_cnt)
  const postCount = sum(metrics.post_cnt)
  const pv = sum(metrics.pv)
  const dau = Math.round(avg(metrics.dau))
  const ctr = avg(metrics.feed_ctr) * 100
  const aiCalls = sum(metrics.ai_call_cnt)

  const cards = [
    { label: '7 日真实 GMV', value: `¥${formatPrice(gmv)}` },
    { label: '真实支付订单', value: formatCount(orderCount) },
    { label: '发帖数', value: formatCount(postCount) },
    { label: '浏览量', value: formatCount(pv) },
    { label: '日均 DAU', value: formatCount(dau) },
    { label: '信息流 CTR', value: `${ctr.toFixed(1)}%` },
    { label: 'AI 调用', value: formatCount(aiCalls) },
  ]

  return (
    <div className="mx-auto max-w-5xl pb-24">
      <div className="flex items-start justify-between gap-3">
        <div className="flex items-start gap-3">
          <div className="flex size-11 shrink-0 items-center justify-center rounded-[var(--radius-md)] bg-primary-subtle text-primary">
            <BarChart3 className="size-6" strokeWidth={1.8} />
          </div>
          <div>
            <h1 className="text-xl font-semibold text-fg">数据看板</h1>
            <p className="mt-1 text-[13px] text-muted">
              {startDate} ~ {endDate} · 交易指标只统计真实订单事件
            </p>
          </div>
        </div>
        <Button
          variant="outline"
          size="sm"
          loading={runDq.isPending}
          onClick={() => runDq.mutate()}
        >
          <RefreshCw className="size-3.5" />
          运行质量检查
        </Button>
      </div>

      <div className="mt-4 rounded-[var(--radius-md)] border border-border bg-surface px-3.5 py-2.5 text-[12px] leading-5 text-muted">
        <span className="font-medium text-fg">口径说明：</span>
        GMV、支付订单、支付转化率只统计真实下单/支付产生的 <code className="text-primary">order_paid</code>{' '}
        事件，已排除 <code className="text-primary">trace_id = seed-*</code> 的压测数据；
        PV / DAU / CTR 仍使用 100 万条合成事件做性能演示。两边口径不会混在一起。
      </div>

      {overview.isError && (
        <div className="mt-5 rounded-[var(--radius-md)] border border-amber-200 bg-amber-50 px-4 py-3 text-[13px] text-amber-800">
          指标加载失败。数据平台可能未启动，先执行 `docker compose up -d` 再刷新。
        </div>
      )}

      <div className="mt-5 grid grid-cols-2 gap-3 md:grid-cols-3">
        {cards.map((card) => (
          <div key={card.label} className="rounded-[var(--radius-lg)] border border-border bg-surface p-4">
            <p className="text-[11px] text-muted">{card.label}</p>
            <p className="mt-1 text-[20px] font-semibold tabular text-fg">{card.value}</p>
          </div>
        ))}
      </div>

      <div className="mt-5 rounded-[var(--radius-lg)] border border-border bg-surface p-5">
        <div className="flex items-center justify-between">
          <h2 className="text-[14px] font-semibold text-fg">GMV 趋势</h2>
          <Badge tone="primary">7 天</Badge>
        </div>
        <div className="mt-4 text-fg">
          <TrendChart points={metrics.gmv ?? []} />
        </div>
      </div>

      <div className="mt-5 rounded-[var(--radius-lg)] border border-border bg-surface p-5">
        <div className="flex items-center justify-between">
          <h2 className="text-[14px] font-semibold text-fg">数据质量</h2>
          <span className="text-[11px] text-muted">最近 20 条结果</span>
        </div>

        {dq.isLoading && <p className="mt-4 text-[13px] text-muted">加载中…</p>}
        {!dq.isLoading && (!dq.data || dq.data.length === 0) && (
          <EmptyState
            title="还没有质量结果"
            description="点右上角「运行质量检查」生成新鲜度、量级、重复率和 GMV 对账结果。"
          />
        )}

        <div className="mt-3 space-y-2">
          {dq.data?.map((result) => (
            <div
              key={result.id}
              className="flex flex-wrap items-center gap-2 rounded-[var(--radius-md)] border border-border px-3 py-2 text-[12px]"
            >
              <span
                className={`rounded-[var(--radius-sm)] border px-1.5 py-0.5 font-medium ${DQ_TONE[result.status] ?? DQ_TONE.WARN}`}
              >
                {result.status}
              </span>
              <span className="font-medium text-fg">{result.ruleCode}</span>
              <span className="text-muted">实际：{result.actualValue ?? '-'}</span>
              <span className="text-muted">期望：{result.expectedValue ?? '-'}</span>
              <span className="ml-auto text-[11px] text-muted">
                {result.checkedAt ? new Date(result.checkedAt).toLocaleString() : '-'}
              </span>
              {result.detail && (
                <p className="w-full text-[11px] text-muted">{result.detail}</p>
              )}
            </div>
          ))}
        </div>
      </div>
    </div>
  )
}
