import type { AvatarHint } from '@/types'

const PALETTES: Record<string, { body: string; dark: string; light: string; blush: string }> = {
  mint: { body: '#A7E8D8', dark: '#3F8F82', light: '#E3FBF4', blush: '#F4A7A0' },
  peach: { body: '#F8C9A8', dark: '#C97C58', light: '#FDF0E4', blush: '#F19A8E' },
  slate: { body: '#B9C6DA', dark: '#5E6F8C', light: '#E8EEF7', blush: '#D9A0A8' },
  lavender: { body: '#CDBDF2', dark: '#7A62B8', light: '#F0EAFB', blush: '#E7A6B5' },
}

interface Props {
  avatar?: AvatarHint | null
  emotion?: 'happy' | 'thinking' | 'excited'
  className?: string
}

/**
 * 参数化卡通物灵。
 *
 * 参考 Codex Pet 这类卡通宠物的形态，但用内联 SVG 重绘：
 * 不引入外部图片/模型，避免许可证问题，也能按 palette/eyes/ears 参数变化。
 */
export function PetAvatar({ avatar, emotion = 'happy', className }: Props) {
  const p = PALETTES[avatar?.palette ?? 'mint'] ?? PALETTES.mint!
  const eyes = avatar?.eyes ?? 'round'
  const ears = avatar?.ears ?? 'cat'
  const accent = avatar?.accent ?? '#F2795A'
  const excited = emotion === 'excited'
  const thinking = emotion === 'thinking'

  return (
    <svg
      viewBox="0 0 200 220"
      className={className}
      role="img"
      aria-label="物灵"
    >
      <g className="pet-breathe">
        {/* 尾巴 */}
        <path
          d="M154 166 Q196 176 180 128"
          fill="none"
          stroke={p.dark}
          strokeWidth="13"
          strokeLinecap="round"
        />

        {/* 耳朵 */}
        {ears === 'cat' && (
          <>
            <path d="M60 102 L48 56 L94 82 Z" fill={p.body} stroke={p.dark} strokeWidth="4" strokeLinejoin="round" />
            <path d="M140 102 L152 56 L106 82 Z" fill={p.body} stroke={p.dark} strokeWidth="4" strokeLinejoin="round" />
            <path d="M62 92 L56 68 L82 82 Z" fill={p.blush} opacity="0.7" />
            <path d="M138 92 L144 68 L118 82 Z" fill={p.blush} opacity="0.7" />
          </>
        )}
        {ears === 'dog' && (
          <>
            <ellipse cx="57" cy="98" rx="19" ry="34" fill={p.dark} opacity="0.9" transform="rotate(-18 57 98)" />
            <ellipse cx="143" cy="98" rx="19" ry="34" fill={p.dark} opacity="0.9" transform="rotate(18 143 98)" />
          </>
        )}
        {ears === 'bunny' && (
          <>
            <ellipse cx="72" cy="66" rx="15" ry="43" fill={p.body} stroke={p.dark} strokeWidth="4" />
            <ellipse cx="128" cy="66" rx="15" ry="43" fill={p.body} stroke={p.dark} strokeWidth="4" />
            <ellipse cx="72" cy="70" rx="7" ry="30" fill={p.blush} opacity="0.65" />
            <ellipse cx="128" cy="70" rx="7" ry="30" fill={p.blush} opacity="0.65" />
          </>
        )}

        {/* 身体 */}
        <ellipse cx="100" cy="142" rx="64" ry="59" fill={p.body} stroke={p.dark} strokeWidth="4" />
        <ellipse cx="100" cy="158" rx="37" ry="34" fill={p.light} opacity="0.85" />

        {/* 眼睛 */}
        <g className="pet-blink">
          {eyes === 'sleepy' ? (
            <>
              <path d="M66 128 Q76 120 86 128" fill="none" stroke={p.dark} strokeWidth="5" strokeLinecap="round" />
              <path d="M114 128 Q124 120 134 128" fill="none" stroke={p.dark} strokeWidth="5" strokeLinecap="round" />
            </>
          ) : eyes === 'smug' ? (
            <>
              <path d="M66 128 Q76 122 86 128" fill="none" stroke={p.dark} strokeWidth="5" strokeLinecap="round" />
              <ellipse cx="124" cy="128" rx="7" ry="9" fill={p.dark} />
              <circle cx="127" cy="125" r="2.5" fill="#fff" />
            </>
          ) : eyes === 'star' ? (
            <>
              <path d="M76 117 L79 124 L86 127 L79 130 L76 137 L73 130 L66 127 L73 124 Z" fill={p.dark} />
              <path d="M124 117 L127 124 L134 127 L127 130 L124 137 L121 130 L114 127 L121 124 Z" fill={p.dark} />
            </>
          ) : (
            <>
              <ellipse cx="76" cy="128" rx="8" ry="10" fill={p.dark} />
              <ellipse cx="124" cy="128" rx="8" ry="10" fill={p.dark} />
              <circle cx="79" cy="125" r="2.8" fill="#fff" />
              <circle cx="127" cy="125" r="2.8" fill="#fff" />
            </>
          )}
        </g>

        {/* 腮红 */}
        <circle cx="62" cy="147" r="8" fill={p.blush} opacity="0.75" />
        <circle cx="138" cy="147" r="8" fill={p.blush} opacity="0.75" />

        {/* 嘴 */}
        {excited ? (
          <ellipse cx="100" cy="150" rx="9" ry="12" fill={p.dark} />
        ) : thinking ? (
          <circle cx="100" cy="151" r="4" fill={p.dark} />
        ) : (
          <path d="M91 148 Q100 158 109 148" fill="none" stroke={p.dark} strokeWidth="4" strokeLinecap="round" />
        )}

        {/* 项圈 */}
        <path d="M72 177 Q100 191 128 177" fill="none" stroke={accent} strokeWidth="8" strokeLinecap="round" />
        <circle cx="100" cy="188" r="6" fill="#FCD34D" stroke={p.dark} strokeWidth="2" />
      </g>

      {/* 情绪装饰 */}
      {excited && <path d="M162 44 L166 55 L177 59 L166 63 L162 74 L158 63 L147 59 L158 55 Z" fill="#FCD34D" />}
      {thinking && (
        <>
          <circle cx="158" cy="48" r="5" fill={p.light} />
          <circle cx="170" cy="38" r="7" fill={p.light} />
        </>
      )}
    </svg>
  )
}
