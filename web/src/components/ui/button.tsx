import { cva, type VariantProps } from 'class-variance-authority'
import type { ButtonHTMLAttributes } from 'react'
import { cn } from '@/lib/utils'

const buttonVariants = cva(
  'inline-flex items-center justify-center gap-2 whitespace-nowrap font-medium transition-colors duration-150 disabled:pointer-events-none disabled:opacity-45 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary/40 focus-visible:ring-offset-1',
  {
    variants: {
      variant: {
        /** 主操作 */
        primary: 'bg-primary text-white hover:bg-primary-hover',
        /** ★ 交易专用（想要 / 下单 / 付款）。
            全站只有这一处用珊瑚色 —— 它是"要花钱了"的视觉信号 */
        trade: 'bg-accent text-white hover:bg-accent-hover',
        /** 次要操作：用边框而非阴影，这是「简洁」的关键 */
        outline:
          'border border-border-strong bg-surface text-fg hover:bg-surface-hover',
        ghost: 'text-muted hover:bg-surface-hover hover:text-fg',
        danger: 'bg-danger text-white hover:opacity-90',
      },
      size: {
        sm: 'h-8 rounded-[var(--radius-sm)] px-3 text-[13px]',
        md: 'h-10 rounded-[var(--radius-md)] px-4 text-sm',
        lg: 'h-12 rounded-[var(--radius-md)] px-6 text-[15px]',
        icon: 'h-10 w-10 rounded-full',
      },
    },
    defaultVariants: { variant: 'primary', size: 'md' },
  },
)

interface ButtonProps
  extends ButtonHTMLAttributes<HTMLButtonElement>,
    VariantProps<typeof buttonVariants> {
  loading?: boolean
}

export function Button({
  className,
  variant,
  size,
  loading,
  disabled,
  children,
  ...props
}: ButtonProps) {
  return (
    <button
      className={cn(buttonVariants({ variant, size }), className)}
      disabled={disabled || loading}
      {...props}
    >
      {loading && (
        <span
          className="size-3.5 animate-spin rounded-full border-2 border-current border-t-transparent"
          aria-hidden
        />
      )}
      {children}
    </button>
  )
}
