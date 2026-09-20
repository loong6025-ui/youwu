import type { ReactNode } from 'react'
import { cn } from '@/lib/utils'

/* ---------------------------------------------------------------- 标签 */

export function Badge({
  children,
  tone = 'neutral',
  className,
}: {
  children: ReactNode
  tone?: 'neutral' | 'primary' | 'trade' | 'warning'
  className?: string
}) {
  const tones = {
    neutral: 'bg-surface-hover text-muted border-border',
    primary: 'bg-primary-subtle text-primary border-transparent',
    trade: 'bg-accent-subtle text-accent border-transparent',
    warning: 'bg-warning/10 text-warning border-transparent',
  }
  return (
    <span
      className={cn(
        'inline-flex items-center rounded-[var(--radius-sm)] border px-1.5 py-0.5 text-[11px] leading-4 font-medium',
        tones[tone],
        className,
      )}
    >
      {children}
    </span>
  )
}

/* ---------------------------------------------------------------- 头像 */

export function Avatar({
  src,
  name,
  size = 32,
  className,
}: {
  src?: string | null
  name: string
  size?: number
  className?: string
}) {
  const initial = name?.trim().charAt(0) ?? '?'
  return (
    <div
      className={cn(
        'flex shrink-0 items-center justify-center overflow-hidden rounded-full bg-primary-subtle text-xs font-medium text-primary select-none',
        className,
      )}
      style={{ width: size, height: size }}
    >
      {src ? (
        <img
          src={src}
          alt={name}
          className="size-full object-cover"
          loading="lazy"
        />
      ) : (
        initial
      )}
    </div>
  )
}

/* ---------------------------------------------------------------- 骨架屏 */

export function Skeleton({ className }: { className?: string }) {
  return <div className={cn('skeleton rounded-[var(--radius-md)]', className)} />
}

/* ---------------------------------------------------------------- 空状态 */

export function EmptyState({
  title,
  description,
  action,
}: {
  title: string
  description?: string
  action?: ReactNode
}) {
  return (
    <div className="flex flex-col items-center justify-center gap-3 py-20 text-center">
      <p className="text-[15px] font-medium text-fg">{title}</p>
      {description && <p className="max-w-xs text-[13px] text-muted">{description}</p>}
      {action}
    </div>
  )
}
