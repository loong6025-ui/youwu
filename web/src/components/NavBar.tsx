import { BarChart3, Bot, Compass, Home, LogIn, LogOut, PawPrint, PlusSquare, ReceiptText, User } from 'lucide-react'
import { Link, useLocation } from 'react-router-dom'
import { Avatar } from '@/components/ui/misc'
import { cn } from '@/lib/utils'
import { useAuth } from '@/store/auth'

/**
 * 左侧固定导航。
 *
 * 采用桌面版 Instagram / 抖音网页版的图标栏形态，而不是顶部导航条 ——
 * 顶部横条 + 下拉菜单是典型的后台管理系统长相，与目标调性冲突。
 *
 * 宽度 72px：足够放下图标，又不挤占内容区。
 * 小屏（< md）改为底部 tab 栏。
 */

const NAV_ITEMS: Array<{
  to: string
  icon: typeof Home
  label: string
  adminOnly?: boolean
}> = [
  { to: '/', icon: Home, label: '发现' },
  { to: '/following', icon: Compass, label: '关注' },
  { to: '/publish', icon: PlusSquare, label: '发布' },
  { to: '/orders', icon: ReceiptText, label: '订单' },
  { to: '/agent', icon: Bot, label: '数据助手', adminOnly: true },
  { to: '/pet', icon: PawPrint, label: '物灵' },
  { to: '/dashboard', icon: BarChart3, label: '数据看板', adminOnly: true },
]

export function NavBar() {
  const { pathname } = useLocation()
  const { user, logout } = useAuth()
  const items = NAV_ITEMS.filter((item) => !item.adminOnly || user?.role === 'ADMIN')

  return (
    <>
      {/* 桌面端：左侧竖栏 */}
      <nav className="fixed top-0 left-0 z-40 hidden h-screen w-[72px] flex-col items-center border-r border-border bg-surface py-6 md:flex">
        <Link
          to="/"
          className="mb-8 text-lg font-semibold tracking-tight text-primary"
          aria-label="有物"
        >
          物
        </Link>

        <div className="flex flex-1 flex-col items-center gap-2">
          {items.map(({ to, icon: Icon, label }) => {
            const active = pathname === to
            return (
              <Link
                key={to}
                to={to}
                title={label}
                aria-label={label}
                className={cn(
                  'flex size-11 items-center justify-center rounded-[var(--radius-md)] transition-colors duration-150',
                  active
                    ? 'bg-primary-subtle text-primary'
                    : 'text-muted hover:bg-surface-hover hover:text-fg',
                )}
              >
                <Icon className="size-5" strokeWidth={active ? 2.2 : 1.8} />
              </Link>
            )
          })}
        </div>

        <div className="flex flex-col items-center gap-3">
          {user ? (
            <>
              <Link to="/me" title="我的" aria-label="我的">
                <Avatar src={user.avatarUrl} name={user.nickname} size={32} />
              </Link>
              <button
                type="button"
                onClick={logout}
                title="退出登录"
                aria-label="退出登录"
                className="flex size-11 items-center justify-center rounded-[var(--radius-md)] text-muted transition-colors hover:bg-surface-hover hover:text-fg"
              >
                <LogOut className="size-5" strokeWidth={1.8} />
              </button>
            </>
          ) : (
            <Link
              to="/login"
              title="登录"
              aria-label="登录"
              className="flex size-11 items-center justify-center rounded-[var(--radius-md)] text-muted transition-colors hover:bg-surface-hover hover:text-fg"
            >
              <LogIn className="size-5" strokeWidth={1.8} />
            </Link>
          )}
        </div>
      </nav>

      {/* 移动端：底部 tab */}
      <nav className="fixed bottom-0 left-0 z-40 flex w-full items-center justify-around border-t border-border bg-surface py-2 md:hidden">
        {NAV_ITEMS.map(({ to, icon: Icon, label }) => {
          const active = pathname === to
          return (
            <Link
              key={to}
              to={to}
              aria-label={label}
              className={cn(
                'flex flex-col items-center gap-0.5 px-2.5 py-1',
                active ? 'text-primary' : 'text-muted',
              )}
            >
              <Icon className="size-5" strokeWidth={active ? 2.2 : 1.8} />
            </Link>
          )
        })}
        <Link
          to={user ? '/me' : '/login'}
          aria-label="我的"
          className={cn(
            'flex flex-col items-center gap-0.5 px-4 py-1',
            pathname === '/me' ? 'text-primary' : 'text-muted',
          )}
        >
          {user ? (
            <Avatar src={user.avatarUrl} name={user.nickname} size={20} />
          ) : (
            <User className="size-5" strokeWidth={1.8} />
          )}
        </Link>
      </nav>
    </>
  )
}
