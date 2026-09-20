import { clsx, type ClassValue } from 'clsx'
import { twMerge } from 'tailwind-merge'

/**
 * 合并 className。
 * clsx 负责条件拼接，tailwind-merge 负责去掉冲突的 Tailwind 类
 * （例如同时传 'p-2' 和 'p-4' 时保留后者），否则组件库的样式覆盖会失效。
 */
export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs))
}

/** 相对时间：刚刚 / 5分钟前 / 3小时前 / 2天前 / 具体日期 */
export function relativeTime(iso: string): string {
  const then = new Date(iso).getTime()
  if (Number.isNaN(then)) return ''

  const diffSec = Math.floor((Date.now() - then) / 1000)
  if (diffSec < 60) return '刚刚'
  if (diffSec < 3600) return `${Math.floor(diffSec / 60)} 分钟前`
  if (diffSec < 86400) return `${Math.floor(diffSec / 3600)} 小时前`
  if (diffSec < 86400 * 7) return `${Math.floor(diffSec / 86400)} 天前`

  const d = new Date(then)
  return `${d.getMonth() + 1} 月 ${d.getDate()} 日`
}

/** 价格展示：整数不显示小数位，有小数才显示两位 */
export function formatPrice(value: number | null | undefined): string {
  if (value === null || value === undefined) return ''
  return Number.isInteger(value) ? String(value) : value.toFixed(2)
}

/** 大数缩写：1234 → 1.2k */
export function formatCount(n: number | null | undefined): string {
  const v = n ?? 0
  if (v < 1000) return String(v)
  if (v < 10000) return `${(v / 1000).toFixed(1)}k`
  return `${(v / 10000).toFixed(1)}w`
}

export const CONDITION_LABEL: Record<number, string> = {
  10: '全新',
  9: '几乎全新',
  8: '轻微使用痕迹',
  7: '明显使用痕迹',
  6: '成色一般',
  5: '成色较差',
}
