import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { useEffect } from 'react'
import { BrowserRouter, Navigate, Route, Routes, useNavigate } from 'react-router-dom'
import { NavBar } from '@/components/NavBar'
import { setUnauthorizedHandler } from '@/lib/api'
import { FeedPage } from '@/pages/FeedPage'
import { LoginPage } from '@/pages/LoginPage'
import { PostDetailPage } from '@/pages/PostDetailPage'
import { PublishPage } from '@/pages/PublishPage'
import { AgentPage } from '@/pages/AgentPage'
import { PetPage } from '@/pages/PetPage'
import { FollowingPage } from '@/pages/FollowingPage'
import { DashboardPage } from '@/pages/DashboardPage'
import { OrdersPage } from '@/pages/OrdersPage'
import { useAuth } from '@/store/auth'

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      // 内容类数据变化不快，1 分钟内不重复请求
      staleTime: 60_000,
      retry: 1,
      refetchOnWindowFocus: false,
    },
  },
})

/** 把 api.ts 的 401 回调接到路由上。必须在 Router 内部才能用 useNavigate */
function AuthBridge() {
  const navigate = useNavigate()
  const fetchMe = useAuth((s) => s.fetchMe)

  useEffect(() => {
    setUnauthorizedHandler(() => navigate('/login'))
  }, [navigate])

  useEffect(() => {
    void fetchMe()
  }, [fetchMe])

  return null
}

function Layout() {
  return (
    <div className="min-h-screen">
      <NavBar />
      {/* 左侧导航占 72px，内容区让开；小屏时给底部 tab 留空间 */}
      <main className="px-4 pt-6 pb-24 md:ml-[72px] md:px-8 md:pb-12">
        <div className="mx-auto max-w-[1200px]">
          <Routes>
            <Route path="/" element={<FeedPage />} />
            <Route path="/following" element={<FollowingPage />} />
            <Route path="/p/:postId" element={<PostDetailPage />} />
            <Route path="/publish" element={<PublishPage />} />
            <Route path="/orders" element={<OrdersPage />} />
            <Route path="/agent" element={<AgentPage />} />
            <Route path="/pet" element={<PetPage />} />
            <Route path="/dashboard" element={<DashboardPage />} />
            <Route path="/login" element={<LoginPage />} />
            {/* 尚未实现的页面显式重定向，避免出现白屏 */}
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </div>
      </main>
    </div>
  )
}

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <BrowserRouter>
        <AuthBridge />
        <Layout />
      </BrowserRouter>
    </QueryClientProvider>
  )
}
