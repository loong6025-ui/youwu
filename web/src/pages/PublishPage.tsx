import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ImagePlus, X } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input, Textarea } from '@/components/ui/input'
import { Switch } from '@/components/ui/switch'
import { api, ApiError } from '@/lib/api'
import { cn, formatPrice } from '@/lib/utils'
import { useAuth } from '@/store/auth'
import type { ItemSpec } from '@/types'

/**
 * 发布页 —— 整个产品的设计主张都压在这个页面上。
 *
 * ★ 顶部只有一个开关：「要卖吗？」
 *   关 → 一条纯分享，和普通社区没有区别
 *   开 → 展开价格表单，这条内容就成了一件在卖的闲置
 *
 *   两者共用同一个编辑器、同一个提交接口。用户心智里只有一个动作：
 *   "我要发点东西"，不需要先决定"去集市还是去广场"。
 *
 *   如果做成两个入口（发闲置 / 发笔记），就会走向闲鱼鱼塘的老路：
 *   两套内容、两套审核、两套推荐、两套治理，成本翻倍且互相拖累。
 */
export function PublishPage() {
  const navigate = useNavigate()
  const { user } = useAuth()

  const [title, setTitle] = useState('')
  const [content, setContent] = useState('')
  const [images, setImages] = useState<string[]>([])
  const [tagInput, setTagInput] = useState('')
  const [tags, setTags] = useState<string[]>([])

  const [forSale, setForSale] = useState(false)
  const [price, setPrice] = useState('')
  const [originalPrice, setOriginalPrice] = useState('')
  const [conditionLv, setConditionLv] = useState(9)
  const [negotiable, setNegotiable] = useState(true)
  const [minPrice, setMinPrice] = useState('')
  const [category, setCategory] = useState('')

  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)

  if (!user) {
    return (
      <div className="py-20 text-center">
        <p className="text-[15px] text-fg">发布前需要先登录</p>
        <Button className="mt-4" onClick={() => navigate('/login')}>
          去登录
        </Button>
      </div>
    )
  }

  const canSubmit = title.trim().length > 0 && (!forSale || Number(price) > 0)

  function addTag() {
    const t = tagInput.trim().replace(/^#/, '')
    if (!t || tags.includes(t) || tags.length >= 5) return
    setTags([...tags, t])
    setTagInput('')
  }

  async function submit() {
    setError(null)
    setSubmitting(true)
    try {
      const item: ItemSpec | null = forSale
        ? {
            price: Number(price),
            originalPrice: originalPrice ? Number(originalPrice) : null,
            conditionLv,
            negotiable,
            minPrice: minPrice ? Number(minPrice) : null,
            delivery: 2,
            category: category.trim() || null,
          }
        : null

      const postId = await api.post<number>('/api/posts', {
        title: title.trim(),
        content: content.trim() || undefined,
        images,
        tags,
        item,
      })
      navigate(`/p/${postId}`)
    } catch (e) {
      setError(e instanceof ApiError ? e.message : '发布失败，请重试')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="mx-auto max-w-2xl pb-16">
      <h1 className="mb-6 text-[22px] font-semibold text-fg">发布</h1>

      {/* ══════════ 核心开关 ══════════ */}
      <div
        className={cn(
          'mb-6 flex items-center justify-between rounded-[var(--radius-lg)] border px-5 py-4 transition-colors duration-200',
          forSale ? 'border-accent/40 bg-accent-subtle' : 'border-border bg-surface',
        )}
      >
        <div>
          <p className="text-[15px] font-medium text-fg">
            {forSale ? '这件东西在卖' : '要卖吗？'}
          </p>
          <p className="mt-0.5 text-[12.5px] text-muted">
            {forSale
              ? '发布后会显示价格和「想要」按钮'
              : '打开开关，把它变成一件在卖的闲置'}
          </p>
        </div>
        <Switch
          checked={forSale}
          onCheckedChange={setForSale}
          aria-label="是否出售"
        />
      </div>

      {/* ══════════ 图片 ══════════ */}
      <div className="mb-6">
        <div className="flex gap-3 overflow-x-auto pb-1">
          {images.map((src, i) => (
            <div
              key={src}
              className="relative size-24 shrink-0 overflow-hidden rounded-[var(--radius-md)] border border-border"
            >
              <img src={src} alt="" className="size-full object-cover" />
              <button
                type="button"
                aria-label="移除图片"
                onClick={() => setImages(images.filter((_, idx) => idx !== i))}
                className="absolute top-1 right-1 flex size-5 items-center justify-center rounded-full bg-black/50 text-white backdrop-blur-sm"
              >
                <X className="size-3" />
              </button>
            </div>
          ))}

          {images.length < 9 && (
            <button
              type="button"
              onClick={() => {
                // M1 先占位。图片上传走 StorageService（M3 接 MinIO），
                // 这里不接真实文件选择，避免留下假的上传路径误导后续开发。
                setError('图片上传将在接入对象存储后开放，当前可先发布纯文字内容')
              }}
              className="flex size-24 shrink-0 flex-col items-center justify-center gap-1 rounded-[var(--radius-md)] border border-dashed border-border-strong text-muted transition-colors hover:border-primary hover:text-primary"
            >
              <ImagePlus className="size-5" strokeWidth={1.6} />
              <span className="text-[11px]">添加图片</span>
            </button>
          )}
        </div>
      </div>

      {/* ══════════ 正文 ══════════ */}
      <Input
        value={title}
        onChange={(e) => setTitle(e.target.value)}
        placeholder="起个标题（必填，最多 100 字）"
        maxLength={100}
        className="mb-3"
      />
      <Textarea
        value={content}
        onChange={(e) => setContent(e.target.value)}
        placeholder={
          forSale
            ? '说说它的来历、为什么出、有什么瑕疵 —— 坦诚的描述更容易成交'
            : '分享点什么…'
        }
        rows={5}
        maxLength={2000}
        className="mb-3"
      />

      {/* 标签 */}
      <div className="mb-6">
        <div className="flex flex-wrap gap-2">
          {tags.map((t) => (
            <button
              key={t}
              type="button"
              onClick={() => setTags(tags.filter((x) => x !== t))}
              className="inline-flex items-center gap-1 rounded-[var(--radius-sm)] bg-primary-subtle px-2 py-1 text-[12px] text-primary"
            >
              #{t}
              <X className="size-3" />
            </button>
          ))}
        </div>
        {tags.length < 5 && (
          <Input
            value={tagInput}
            onChange={(e) => setTagInput(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' || e.key === ',') {
                e.preventDefault()
                addTag()
              }
            }}
            placeholder="输入标签后回车，最多 5 个"
            className="mt-2"
          />
        )}
      </div>

      {/* ══════════ 价格表单（仅当开关打开时展开）══════════ */}
      {forSale && (
        <div className="rise-in mb-6 space-y-4 rounded-[var(--radius-lg)] border border-border bg-surface p-5">
          <div className="grid grid-cols-2 gap-4">
            <label className="block">
              <span className="mb-1.5 block text-[13px] font-medium text-fg">
                售价 <span className="text-accent">*</span>
              </span>
              <Input
                type="number"
                inputMode="decimal"
                value={price}
                onChange={(e) => setPrice(e.target.value)}
                placeholder="0.00"
                min="0.01"
                step="0.01"
              />
            </label>
            <label className="block">
              <span className="mb-1.5 block text-[13px] text-muted">原价（选填）</span>
              <Input
                type="number"
                inputMode="decimal"
                value={originalPrice}
                onChange={(e) => setOriginalPrice(e.target.value)}
                placeholder="用于展示折扣"
                min="0"
                step="0.01"
              />
            </label>
          </div>

          <div>
            <span className="mb-1.5 block text-[13px] font-medium text-fg">
              成色
              <span className="ml-2 font-normal text-muted">
                {conditionLv} 成新
              </span>
            </span>
            <input
              type="range"
              min={1}
              max={10}
              value={conditionLv}
              onChange={(e) => setConditionLv(Number(e.target.value))}
              className="w-full accent-[var(--color-primary)]"
            />
            <p className="mt-1 text-[11.5px] text-muted">
              二手没有统一质检标准，如实描述能减少后续纠纷
            </p>
          </div>

          <label className="block">
            <span className="mb-1.5 block text-[13px] text-muted">分类（选填）</span>
            <Input
              value={category}
              onChange={(e) => setCategory(e.target.value)}
              placeholder="数码 / 服饰 / 书籍 …"
              maxLength={20}
            />
          </label>

          {/* 小刀 —— 借鉴闲鱼：把无限议价收敛成卖家预设的有限博弈 */}
          <div className="flex items-center justify-between rounded-[var(--radius-md)] bg-surface-hover px-4 py-3">
            <div>
              <p className="text-[13px] font-medium text-fg">可小刀</p>
              <p className="mt-0.5 text-[11.5px] text-muted">
                设定可接受的最低价，避免被无限砍价
              </p>
            </div>
            <Switch
              checked={negotiable}
              onCheckedChange={setNegotiable}
              aria-label="是否可议价"
            />
          </div>

          {negotiable && (
            <label className="block">
              <span className="mb-1.5 block text-[13px] text-muted">
                可接受的最低价（选填）
              </span>
              <Input
                type="number"
                inputMode="decimal"
                value={minPrice}
                onChange={(e) => setMinPrice(e.target.value)}
                placeholder={
                  price
                    ? `例如 ${formatPrice(Number(price) * 0.9)}`
                    : '低于此价不成交'
                }
                min="0"
                step="0.01"
              />
            </label>
          )}
        </div>
      )}

      {error && (
        <p className="mb-4 rounded-[var(--radius-md)] bg-danger/8 px-4 py-3 text-[13px] text-danger">
          {error}
        </p>
      )}

      <div className="flex items-center gap-3">
        <Button onClick={submit} loading={submitting} disabled={!canSubmit} size="lg">
          {forSale ? '发布并上架' : '发布'}
        </Button>
        <Button variant="ghost" onClick={() => navigate(-1)}>
          取消
        </Button>
      </div>

      <p className="mt-4 text-[12px] leading-relaxed text-muted">
        发布即表示同意社区规范。含联系方式、外部链接或引导站外交易的内容会被自动拦截。
      </p>
    </div>
  )
}
