import type { ReactNode } from 'react'

const styles = {
  error: 'border-rose-200 bg-rose-50 text-rose-800',
  warning: 'border-amber-200 bg-amber-50 text-amber-800',
  info: 'border-indigo-200 bg-indigo-50 text-indigo-800',
} as const

export function Alert({ tone = 'error', children, action }: { tone?: keyof typeof styles; children: ReactNode; action?: ReactNode }) {
  return (
    <div role={tone === 'error' ? 'alert' : 'status'} className={`flex items-start justify-between gap-3 rounded-lg border px-3 py-2 text-sm ${styles[tone]}`}>
      <div>{children}</div>
      {action}
    </div>
  )
}
