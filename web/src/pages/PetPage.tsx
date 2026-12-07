import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { PawPrint, Send, Sparkles, Trash2, Wand2 } from 'lucide-react'
import { useEffect, useState, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { PetAvatar } from '@/components/PetAvatar'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/misc'
import { api, tokenStore } from '@/lib/api'
import { useAuth } from '@/store/auth'
import type { PetMessageVO, PetProfileVO } from '@/types'

interface Message {
  role: 'user' | 'pet'
  text: string
  mode?: string
}

const QUICK_PROMPTS = [
  '帮我找 500 以内的胶片机',
  '推荐一条今天的帖子',
  '你会做什么',
]

const DEFAULT_DESCRIPTION = '我想要一只毒舌但很靠谱的猫'

/** 把物灵回答里的 [标题](/p/123) 渲染成可点击的站内链接 */
function renderAnswer(text: string): ReactNode[] {
  const pattern = /\[([^\]]+)\]\((\/p\/\d+)\)/g
  const nodes: ReactNode[] = []
  let lastIndex = 0
  let match: RegExpExecArray | null

  while ((match = pattern.exec(text)) !== null) {
    const label = match[1]
    const url = match[2]
    if (!label || !url) continue
    if (match.index > lastIndex) {
      nodes.push(text.slice(lastIndex, match.index))
    }
    nodes.push(
      <Link
        key={`${match.index}-${url}`}
        to={url}
        className="text-primary underline underline-offset-2"
      >
        {label}
      </Link>,
    )
    lastIndex = pattern.lastIndex
  }
  if (lastIndex < text.length) {
    nodes.push(text.slice(lastIndex))
  }
  return nodes
}

async function streamPetChat(
  petId: number,
  message: string,
  onToken: (token: string) => void,
  onMeta: (mode: string) => void,
): Promise<void> {
  const token = tokenStore.get()
  const response = await fetch(`/api/pet/${petId}/chat/stream`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: JSON.stringify({ message }),
  })
  if (response.status === 401) {
    tokenStore.clear()
    window.location.assign('/login')
    throw new Error('登录已过期')
  }
  if (!response.ok || !response.body) {
    throw new Error(`流式请求失败（HTTP ${response.status}）`)
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })

    let boundary = buffer.indexOf('\n\n')
    while (boundary >= 0) {
      const block = buffer.slice(0, boundary)
      buffer = buffer.slice(boundary + 2)
      let event = 'message'
      let data = ''
      for (const line of block.split('\n')) {
        if (line.startsWith('event:')) {
          event = line.slice(6).trim()
        } else if (line.startsWith('data:')) {
          const chunk = line.slice(5).replace(/\r$/, '').replace(/^ /, '')
          data += (data ? '\n' : '') + chunk
        }
      }
      if (event === 'meta') {
        onMeta(data)
      } else if (event === 'error') {
        throw new Error(data || '物灵暂时走神了')
      } else if (data) {
        onToken(data)
      }
      boundary = buffer.indexOf('\n\n')
    }
  }
}

export function PetPage() {
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const [description, setDescription] = useState(DEFAULT_DESCRIPTION)
  const [input, setInput] = useState('')
  const [messages, setMessages] = useState<Message[]>([])
  const [error, setError] = useState('')
  const [streaming, setStreaming] = useState(false)
  const [streamMode, setStreamMode] = useState('')

  const { data: pets, isLoading } = useQuery({
    queryKey: ['pets'],
    queryFn: () => api.get<PetProfileVO[]>('/api/pet/list'),
    enabled: Boolean(user),
  })

  const active = pets?.find((pet) => pet.active) ?? pets?.[0]

  const { data: history } = useQuery({
    queryKey: ['pet-messages', active?.id],
    queryFn: () => api.get<PetMessageVO[]>(`/api/pet/${active!.id}/messages`),
    enabled: Boolean(active?.id),
  })

  const create = useMutation({
    mutationFn: (desc: string) =>
      api.post<PetProfileVO>('/api/pet', { description: desc }),
    onSuccess: () => {
      setMessages([])
      setStreamMode('')
      setError('')
      queryClient.invalidateQueries({ queryKey: ['pets'] })
    },
    onError: (e) => setError(e instanceof Error ? e.message : '生成失败'),
  })

  const activate = useMutation({
    mutationFn: (petId: number) =>
      api.post<PetProfileVO>(`/api/pet/${petId}/activate`),
    onSuccess: () => {
      setMessages([])
      setStreamMode('')
      setError('')
      queryClient.invalidateQueries({ queryKey: ['pets'] })
    },
    onError: (e) => setError(e instanceof Error ? e.message : '切换失败'),
  })

  const remove = useMutation({
    mutationFn: (petId: number) => api.del<void>(`/api/pet/${petId}`),
    onSuccess: () => {
      setMessages([])
      setStreamMode('')
      setError('')
      queryClient.invalidateQueries({ queryKey: ['pets'] })
      queryClient.invalidateQueries({ queryKey: ['pet-messages'] })
    },
    onError: (e) => setError(e instanceof Error ? e.message : '删除失败'),
  })

  useEffect(() => {
    if (!active) return
    setStreamMode('')
    if (!history || history.length === 0) {
      setMessages([
        {
          role: 'pet',
          text: `（${active.name}朝你歪了歪头）我是${active.name}，一只${active.species}。${active.tagline} 想让我帮你找点什么？`,
          mode: 'greeting',
        },
      ])
      return
    }
    const mapped = history.map((message) => ({
      role: message.role,
      text: message.content,
      mode: message.mode ?? undefined,
    }))
    setMessages(mapped)
    const lastPet = [...mapped].reverse().find((message) => message.role === 'pet')
    if (lastPet?.mode === 'spring-ai') {
      setStreamMode('spring-ai')
    }
  }, [active?.id, history])

  const send = async (text: string) => {
    const value = text.trim()
    if (!value || !active || streaming) return
    setMessages((prev) => [
      ...prev,
      { role: 'user', text: value },
      { role: 'pet', text: '', mode: 'spring-ai' },
    ])
    setInput('')
    setStreaming(true)
    setError('')
    try {
      await streamPetChat(
        active.id,
        value,
        (token) => {
          setMessages((prev) => {
            const copy = [...prev]
            const last = copy[copy.length - 1]
            if (last?.role === 'pet') {
              copy[copy.length - 1] = { ...last, text: last.text + token }
            }
            return copy
          })
        },
        (mode) => {
          setStreamMode(mode)
          setMessages((prev) => {
            const copy = [...prev]
            const last = copy[copy.length - 1]
            if (last?.role === 'pet') {
              copy[copy.length - 1] = { ...last, mode }
            }
            return copy
          })
        },
      )
    } catch (e) {
      setError(e instanceof Error ? e.message : '流式对话失败')
      setMessages((prev) => {
        const copy = [...prev]
        const last = copy[copy.length - 1]
        if (last?.role === 'pet' && !last.text) {
          copy[copy.length - 1] = { ...last, text: '（物灵暂时走神了，请重试）' }
        }
        return copy
      })
    } finally {
      setStreaming(false)
    }
  }

  if (!user) {
    return (
      <div className="mx-auto max-w-2xl py-16 text-center">
        <PawPrint className="mx-auto size-10 text-primary" strokeWidth={1.5} />
        <h1 className="mt-4 text-xl font-semibold text-fg">物灵</h1>
        <p className="mt-2 text-sm text-muted">
          登录后可以捏一只属于你的 AI 桌宠，让它替你看摊、找闲置、陪你聊天。
        </p>
        <Link to="/login">
          <Button className="mt-5" size="sm">去登录</Button>
        </Link>
      </div>
    )
  }

  if (isLoading || !active) {
    return <p className="mt-10 text-sm text-muted">正在唤醒物灵…</p>
  }

  const avatar = active.avatarHint ?? {
    palette: 'mint',
    eyes: 'round',
    ears: 'cat',
    accent: '#F2795A',
  }

  return (
    <div className="mx-auto max-w-5xl pb-24">
      <div className="flex items-start justify-between gap-3">
        <div className="flex items-start gap-3">
          <div className="flex size-11 shrink-0 items-center justify-center rounded-[var(--radius-md)] bg-primary-subtle text-primary">
            <PawPrint className="size-6" strokeWidth={1.8} />
          </div>
          <div>
            <h1 className="text-xl font-semibold text-fg">物灵</h1>
            <p className="mt-1 text-[13px] text-muted">
              每只物灵有独立的性格和上下文；切换后不会共享聊天记录。
            </p>
          </div>
        </div>
      </div>

      {/* 物灵切换条 */}
      <div className="mt-4 flex flex-wrap items-center gap-2">
        {pets?.map((pet) => (
          <button
            key={pet.id}
            type="button"
            disabled={activate.isPending}
            onClick={() => {
              if (!pet.active) activate.mutate(pet.id)
            }}
            className={
              pet.active
                ? 'rounded-full border border-primary bg-primary-subtle px-3 py-1.5 text-[12px] font-medium text-primary'
                : 'rounded-full border border-border px-3 py-1.5 text-[12px] text-muted transition-colors hover:border-primary hover:text-primary'
            }
          >
            {pet.name}
          </button>
        ))}
        <span className="text-[11px] text-muted">
          共 {pets?.length ?? 0} 只 · 点击切换
        </span>
      </div>

      {error && (
        <div className="mt-4 rounded-[var(--radius-md)] border border-danger/30 bg-danger/10 px-4 py-3 text-[13px] text-danger">
          {error}
        </div>
      )}

      <div className="mt-5 grid gap-5 md:grid-cols-[300px_1fr]">
        {/* 左：当前物灵 */}
        <div className="rounded-[var(--radius-lg)] border border-border bg-surface p-5 text-center">
          <PetAvatar
            avatar={avatar}
            emotion={streaming ? 'thinking' : 'happy'}
            className="mx-auto h-52 w-52"
          />
          <h2 className="mt-3 text-lg font-semibold text-fg">{active.name}</h2>
          <p className="mt-1 text-[13px] text-muted">
            {active.species} · {active.tagline}
          </p>
          <div className="mt-3 flex flex-wrap justify-center gap-1.5">
            {active.traits?.map((trait) => (
              <Badge key={trait} tone="primary">{trait}</Badge>
            ))}
          </div>
          {active.tone && (
            <p className="mt-3 text-[11px] text-muted">说话风格：{active.tone}</p>
          )}
          <Button
            variant="ghost"
            size="sm"
            className="mt-4 text-danger hover:text-danger"
            loading={remove.isPending}
            onClick={() => {
              if (window.confirm(`确定删除物灵「${active.name}」？它的聊天记录也会一起删除。`)) {
                remove.mutate(active.id)
              }
            }}
          >
            <Trash2 className="size-3.5" />
            删除这只物灵
          </Button>
        </div>

        {/* 右：捏新物灵 + 对话 */}
        <div className="space-y-5">
          <div className="rounded-[var(--radius-lg)] border border-border bg-surface p-5">
            <div className="flex items-center gap-2 text-[13px] font-medium text-fg">
              <Wand2 className="size-4 text-primary" />
              捏一只新物灵
            </div>
            <p className="mt-1 text-[11px] text-muted">
              捏过的物灵会保存到列表里，可随时切换或删除；每只的上下文独立。
            </p>
            <textarea
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              rows={2}
              maxLength={200}
              className="mt-3 w-full resize-none rounded-[var(--radius-md)] border border-border bg-transparent px-3 py-2 text-[13px] text-fg outline-none focus:border-primary focus:ring-2 focus:ring-primary/15"
              placeholder="例如：我想要一只毒舌但很靠谱的猫"
            />
            <div className="mt-2 flex items-center justify-between gap-3">
              <span className="text-[11px] text-muted">
                性格会联动形象：高冷 → 半睁眼，毒舌 → 冷色系
              </span>
              <Button
                size="sm"
                loading={create.isPending}
                onClick={() => create.mutate(description)}
              >
                <Sparkles className="size-3.5" />
                生成并保存
              </Button>
            </div>
          </div>

          <div className="overflow-hidden rounded-[var(--radius-lg)] border border-border bg-surface">
            <div className="flex items-center justify-between border-b border-border px-5 py-3">
              <span className="text-[13px] font-medium text-fg">
                和 {active.name} 聊聊
              </span>
              <Badge tone="neutral">
                {streamMode === 'spring-ai' ? 'Spring AI' : '物灵'}
              </Badge>
            </div>

            <div className="max-h-[360px] space-y-3 overflow-y-auto px-5 py-4">
              {messages.map((message, index) => (
                <div
                  key={`${message.role}-${index}`}
                  className={message.role === 'user' ? 'flex justify-end' : 'flex justify-start'}
                >
                  <div
                    className={
                      message.role === 'user'
                        ? 'max-w-[80%] rounded-[var(--radius-md)] bg-primary px-3.5 py-2 text-[13px] leading-[1.7] text-white'
                        : 'max-w-[85%] rounded-[var(--radius-md)] bg-surface-hover px-3.5 py-2 text-[13px] leading-[1.7] text-fg'
                    }
                  >
                    <div className="whitespace-pre-wrap font-sans">
                      {renderAnswer(message.text)}
                    </div>
                    {message.role === 'pet' && message.mode && message.mode !== 'greeting' && (
                      <span className="mt-1 block text-[10px] text-muted">
                        {message.mode === 'spring-ai' ? 'Spring AI' : '规则模式'}
                      </span>
                    )}
                  </div>
                </div>
              ))}
              {streaming && (
                <p className="text-[12px] text-muted">{active.name}正在翻站内内容…</p>
              )}
            </div>

            <div className="border-t border-border p-3">
              <div className="flex gap-2">
                <input
                  value={input}
                  onChange={(e) => setInput(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' && !e.shiftKey) {
                      e.preventDefault()
                      send(input)
                    }
                  }}
                  maxLength={500}
                  placeholder={`问问${active.name}：帮我找 500 以内的胶片机`}
                  className="h-10 flex-1 rounded-[var(--radius-md)] border border-border bg-transparent px-3 text-[13px] text-fg outline-none focus:border-primary focus:ring-2 focus:ring-primary/15"
                />
                <Button
                  size="icon"
                  loading={streaming}
                  onClick={() => send(input)}
                  aria-label="发送"
                >
                  <Send className="size-4" />
                </Button>
              </div>
              <div className="mt-2 flex flex-wrap gap-1.5">
                {QUICK_PROMPTS.map((prompt) => (
                  <button
                    key={prompt}
                    type="button"
                    onClick={() => send(prompt)}
                    className="rounded-[var(--radius-sm)] border border-border px-2 py-1 text-[11px] text-muted transition-colors hover:border-primary hover:text-primary"
                  >
                    {prompt}
                  </button>
                ))}
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  )
}
