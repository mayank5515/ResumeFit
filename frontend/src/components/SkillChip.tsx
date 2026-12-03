type Kind = 'matched' | 'missing' | 'weak' | 'neutral'

const styles: Record<Kind, { cls: string; icon: string; sr: string }> = {
  matched: { cls: 'bg-emerald-50 text-emerald-700 ring-emerald-200', icon: '✓', sr: 'Matched' },
  missing: { cls: 'bg-rose-50 text-rose-700 ring-rose-200', icon: '✗', sr: 'Missing' },
  weak: { cls: 'bg-amber-50 text-amber-800 ring-amber-200', icon: '⚠', sr: 'Weak' },
  neutral: { cls: 'bg-slate-100 text-slate-700 ring-slate-200', icon: '', sr: '' },
}

/** Color is always paired with an icon/word, never color alone (accessibility). */
export function SkillChip({ kind, children, tag, title }: { kind: Kind; children: string; tag?: string; title?: string }) {
  const s = styles[kind]
  return (
    <span title={title} className={`inline-flex items-center gap-1 rounded-md px-2 py-0.5 text-sm ring-1 ring-inset ${s.cls}`}>
      {s.icon && <span aria-hidden="true">{s.icon}</span>}
      {s.sr && <span className="sr-only">{s.sr}:</span>}
      {children}
      {tag && <span className="ml-0.5 text-[10px] font-semibold tracking-wide uppercase opacity-80">{tag}</span>}
    </span>
  )
}
