import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { PackageCheck, ReceiptText, Truck } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { EmptyState, Skeleton } from '@/components/ui/misc'
import { api, ApiError } from '@/lib/api'
import { cn, formatPrice, relativeTime } from '@/lib/utils'
import { useAuth } from '@/store/auth'
import { ORDER_STATUS_LABEL, type TradeOrderVO } from '@/types'

type Role = 'buyer' | 'seller'

const STATUS_STYLE: Record<number, string> = {
  10: 'border-amber-200 bg-amber-50 text-amber-700',
  20: 'border-sky-200 bg-sky-50 text-sky-700',
  30: 'border-indigo-200 bg-indigo-50 text-indigo-700',
  40: 'border-violet-200 bg-violet-50 text-violet-700',
  50: 'border-emerald-200 bg-emerald-50 text-emerald-700',
  90: 'border-border bg-surface-hover text-muted',
  91: 'border-rose-200 bg-rose-50 text-rose-700',
  92: 'border-rose-200 bg-rose-50 text-rose-700',
}

const timeText = (value: string | null) =>
  value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : null

function OrderCard({
  order,
  role,
  busy,
  onAction,
  onPay,
}: {
  order: TradeOrderVO
  role: Role
  busy: boolean
  onAction: (order: TradeOrderVO, action: 'cancel' | 'ship' | 'receive' | 'confirm') => void
  onPay: (order: TradeOrderVO) => void
}) {
  const counterpart = role === 'buyer' ? order.sellerNickname : order.buyerNickname
  const timeline = [
    ['下单', order.createTime],
    ['付款', order.payTime],
    ['发货', order.shipTime],
    ['收货', order.receiveTime],
    ['完成', order.finishTime],
  ].filter(([, value]) => value) as Array<[string, string]>

  return (
    <div className="rounded-[var(--radius-lg)] border border-border bg-surface p-4">
      <div className="flex items-start gap-3">
        <div className="size-16 shrink-0 overflow-hidden rounded-[var(--radius-md)] border border-border bg-surface-hover">
          {order.itemCover ? (
            <img src={order.itemCover} alt="" className="size-full object-cover" />
          ) : (
            <div className="flex size-full items-center justify-center text-muted">
              <ReceiptText className="size-5" strokeWidth={1.6} />
            </div>
          )}
        </div>

        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2">
            <span
              className={cn(
                'rounded-[var(--radius-sm)] border px-1.5 py-0.5 text-[11px] font-medium',
                STATUS_STYLE[order.orderStatus] ?? STATUS_STYLE[90],
              )}
            >
              {ORDER_STATUS_LABEL[order.orderStatus] ?? `状态 ${order.orderStatus}`}
            </span>
            <span className="text-[11px] text-muted">订单号 {order.orderNo}</span>
          </div>

          <div className="mt-1.5 flex items-start justify-between gap-3">
            <div className="min-w-0">
              {order.postId ? (
                <Link
                  to={`/p/${order.postId}`}
                  className="line-clamp-1 text-[14px] font-medium text-fg hover:text-primary"
                >
                  {order.itemTitle ?? '查看原帖'}
                </Link>
              ) : (
                <p className="line-clamp-1 text-[14px] font-medium text-fg">
                  {order.itemTitle ?? '商品已删除'}
                </p>
              )}
              <p className="mt-1 text-[12px] text-muted">
                {role === 'buyer' ? '卖家' : '买家'}：{counterpart ?? '未知'}
                <span className="mx-1.5">·</span>
                {relativeTime(order.createTime)}
              </p>
            </div>
            <p className="shrink-0 text-[18px] font-semibold text-accent tabular">
              ¥{formatPrice(order.amount)}
            </p>
          </div>
        </div>
      </div>

      <div className="mt-3 flex flex-wrap items-center gap-x-3 gap-y-1 border-t border-border pt-2.5 text-[11px] text-muted">
        {timeline.map(([label, value]) => (
          <span key={label}>
            {label} {timeText(value)}
          </span>
        ))}
      </div>

      <div className="mt-3 flex flex-wrap items-center justify-end gap-2">
        {role === 'buyer' && order.orderStatus === 10 && (
          <>
            <Button
              variant="outline"
              size="sm"
              disabled={busy}
              onClick={() => onAction(order, 'cancel')}
            >
              取消订单
            </Button>
            <Button variant="trade" size="sm" disabled={busy} onClick={() => onPay(order)}>
              模拟支付
            </Button>
          </>
        )}
        {role === 'seller' && order.orderStatus === 20 && (
          <Button
            variant="trade"
            size="sm"
            disabled={busy}
            onClick={() => onAction(order, 'ship')}
          >
            <Truck className="size-3.5" />
            确认发货
          </Button>
        )}
        {role === 'buyer' && order.orderStatus === 30 && (
          <Button
            variant="primary"
            size="sm"
            disabled={busy}
            onClick={() => onAction(order, 'receive')}
          >
            <PackageCheck className="size-3.5" />
            确认收货
          </Button>
        )}
        {role === 'buyer' && order.orderStatus === 40 && (
          <Button
            variant="trade"
            size="sm"
            disabled={busy}
            onClick={() => onAction(order, 'confirm')}
          >
            确认完成并放款
          </Button>
        )}
        {role === 'seller' && order.orderStatus === 10 && (
          <span className="text-[12px] text-muted">等待买家付款</span>
        )}
      </div>
    </div>
  )
}

function PayDialog({
  order,
  busy,
  onClose,
  onConfirm,
}: {
  order: TradeOrderVO
  busy: boolean
  onClose: () => void
  onConfirm: () => void
}) {
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/35 p-4">
      <div className="w-full max-w-sm rounded-[var(--radius-lg)] border border-border bg-surface p-5">
        <h2 className="text-[16px] font-semibold text-fg">模拟支付</h2>
        <p className="mt-1 text-[12px] leading-5 text-muted">
          本项目的支付是模拟的，不接真实资金。确认后订单变为「已付款」，资金进入托管，
          同时产生一条 <code className="text-primary">order_paid</code> 事件，经
          Outbox → Kafka → ClickHouse 进入交易指标。
        </p>

        <div className="mt-4 rounded-[var(--radius-md)] border border-border bg-surface-hover px-3 py-2.5">
          <p className="line-clamp-1 text-[13px] font-medium text-fg">
            {order.itemTitle ?? '订单商品'}
          </p>
          <p className="mt-1 text-[20px] font-semibold text-accent tabular">
            ¥{formatPrice(order.amount)}
          </p>
        </div>

        <div className="mt-4 flex justify-end gap-2">
          <Button variant="ghost" size="sm" disabled={busy} onClick={onClose}>
            先不付
          </Button>
          <Button variant="trade" size="sm" loading={busy} onClick={onConfirm}>
            确认模拟支付
          </Button>
        </div>
      </div>
    </div>
  )
}

export function OrdersPage() {
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const [role, setRole] = useState<Role>('buyer')
  const [paying, setPaying] = useState<TradeOrderVO | null>(null)
  const [message, setMessage] = useState<string | null>(null)

  const orders = useQuery({
    queryKey: ['orders', role],
    queryFn: () => api.get<TradeOrderVO[]>(`/api/orders?role=${role}`),
    enabled: Boolean(user),
  })

  const action = useMutation({
    mutationFn: ({ id, name }: { id: number; name: string }) =>
      api.post<void>(`/api/orders/${id}/${name}`),
    onSuccess: (_data, variables) => {
      setPaying(null)
      setMessage(variables.name === 'pay' ? '支付成功，已生成 order_paid 事件' : '操作成功')
      void queryClient.invalidateQueries({ queryKey: ['orders'] })
      void queryClient.invalidateQueries({ queryKey: ['post'] })
      void queryClient.invalidateQueries({ queryKey: ['dashboard-overview'] })
      void queryClient.invalidateQueries({ queryKey: ['dq-results'] })
    },
    onError: (error) => {
      setPaying(null)
      setMessage(error instanceof ApiError ? error.message : '操作失败，请重试')
    },
  })

  if (!user) {
    return (
      <div className="mx-auto max-w-2xl py-16 text-center">
        <ReceiptText className="mx-auto size-10 text-primary" strokeWidth={1.5} />
        <h1 className="mt-4 text-xl font-semibold text-fg">我的订单</h1>
        <p className="mt-2 text-sm text-muted">登录后查看买入和卖出的订单。</p>
        <Link to="/login">
          <Button className="mt-5" size="sm">去登录</Button>
        </Link>
      </div>
    )
  }

  const list = orders.data ?? []

  return (
    <div className="mx-auto max-w-3xl pb-24">
      <div className="flex items-start gap-3">
        <div className="flex size-11 shrink-0 items-center justify-center rounded-[var(--radius-md)] bg-primary-subtle text-primary">
          <ReceiptText className="size-6" strokeWidth={1.8} />
        </div>
        <div>
          <h1 className="text-xl font-semibold text-fg">我的订单</h1>
          <p className="mt-1 text-[13px] text-muted">
            待付款 → 已付款 → 已发货 → 已签收 → 已完成，每一步都是一次条件更新。
          </p>
        </div>
      </div>

      <div className="mt-5 inline-flex rounded-[var(--radius-md)] border border-border bg-surface p-1">
        {(['buyer', 'seller'] as const).map((value) => (
          <button
            key={value}
            type="button"
            onClick={() => {
              setRole(value)
              setMessage(null)
            }}
            className={cn(
              'rounded-[var(--radius-sm)] px-3 py-1.5 text-[13px] transition-colors',
              role === value
                ? 'bg-primary text-white'
                : 'text-muted hover:bg-surface-hover hover:text-fg',
            )}
          >
            {value === 'buyer' ? '我买到的' : '我卖出的'}
          </button>
        ))}
      </div>

      {message && (
        <p className="mt-4 rounded-[var(--radius-md)] border border-border bg-surface px-3.5 py-2.5 text-[13px] text-fg">
          {message}
        </p>
      )}

      {orders.isError && (
        <p className="mt-4 rounded-[var(--radius-md)] border border-amber-200 bg-amber-50 px-3.5 py-2.5 text-[13px] text-amber-800">
          订单加载失败，请确认后端已启动。
        </p>
      )}

      <div className="mt-4 space-y-3">
        {orders.isLoading && (
          <>
            <Skeleton className="h-36 w-full rounded-[var(--radius-lg)]" />
            <Skeleton className="h-36 w-full rounded-[var(--radius-lg)]" />
          </>
        )}

        {!orders.isLoading && list.length === 0 && (
          <EmptyState
            title={role === 'buyer' ? '还没有买到的订单' : '还没有卖出的订单'}
            description={
              role === 'buyer'
                ? '去信息流里找一件在卖的宝贝，点「想要」就能下单。'
                : '发布一条带价格的帖子，等买家下单后这里会出现订单。'
            }
            action={
              <Link to="/">
                <Button variant="outline" size="sm">去逛逛</Button>
              </Link>
            }
          />
        )}

        {list.map((order) => (
          <OrderCard
            key={order.id}
            order={order}
            role={role}
            busy={action.isPending}
            onPay={setPaying}
            onAction={(target, name) => action.mutate({ id: target.id, name })}
          />
        ))}
      </div>

      {paying && (
        <PayDialog
          order={paying}
          busy={action.isPending}
          onClose={() => setPaying(null)}
          onConfirm={() => action.mutate({ id: paying.id, name: 'pay' })}
        />
      )}

      <p className="mt-6 text-[11px] leading-5 text-muted">
        支付为模拟：不接入真实资金通道。订单状态机、资金托管状态、幂等与并发控制是真实实现的。
      </p>
    </div>
  )
}
