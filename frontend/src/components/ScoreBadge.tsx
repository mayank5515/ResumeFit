import { formatScore, scoreTone, toneClasses } from '../lib/format'

export function ScoreBadge({ score }: { score: number }) {
  const tone = toneClasses[scoreTone(score)]
  return (
    <span className={`inline-flex min-w-10 justify-center rounded-md px-2 py-0.5 text-sm font-semibold ${tone.bg} ${tone.text}`} title={`${tone.label}: ${formatScore(score)} / 100`}>
      {formatScore(score)}
    </span>
  )
}
