import type { InputHTMLAttributes, TextareaHTMLAttributes } from 'react'
import { cn } from '@/lib/utils'

const fieldBase =
  'w-full rounded-[var(--radius-md)] border border-border bg-surface px-3.5 py-2.5 text-sm text-fg placeholder:text-muted/70 transition-colors outline-none focus:border-primary focus:ring-2 focus:ring-primary/15 disabled:opacity-50'

export function Input({ className, ...props }: InputHTMLAttributes<HTMLInputElement>) {
  return <input className={cn(fieldBase, className)} {...props} />
}

export function Textarea({
  className,
  ...props
}: TextareaHTMLAttributes<HTMLTextAreaElement>) {
  return (
    <textarea
      className={cn(fieldBase, 'resize-none leading-[1.7]', className)}
      {...props}
    />
  )
}
