const dateFmt = new Intl.DateTimeFormat(undefined, { day: 'numeric', month: 'short', year: 'numeric' })

export function formatDate(iso: string): string {
  return dateFmt.format(new Date(iso))
}

export function formatScore(score: number): string {
  return Math.round(score).toString()
}

export type ScoreTone = 'good' | 'fair' | 'poor'

/** Score colors from the design doc: >= 75 emerald, 50-74 amber, < 50 rose. */
export function scoreTone(score: number): ScoreTone {
  if (score >= 75) return 'good'
  if (score >= 50) return 'fair'
  return 'poor'
}

export const toneClasses: Record<ScoreTone, { text: string; bg: string; hex: string; label: string }> = {
  good: { text: 'text-emerald-700', bg: 'bg-emerald-50', hex: '#10b981', label: 'Strong fit' },
  fair: { text: 'text-amber-700', bg: 'bg-amber-50', hex: '#f59e0b', label: 'Partial fit' },
  poor: { text: 'text-rose-700', bg: 'bg-rose-50', hex: '#f43f5e', label: 'Weak fit' },
}

export function seniorityLabel(s: string): string {
  return s === 'UNSPECIFIED' ? '' : s.charAt(0) + s.slice(1).toLowerCase()
}
