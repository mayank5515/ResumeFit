import type { ProofOfSkill } from '../api/analyses'

export function ProofCard({ item, priority }: { item: ProofOfSkill; priority?: 'MUST' | 'NICE' | 'WEAK' }) {
  const tag =
    priority === 'MUST'
      ? 'bg-rose-50 text-rose-700'
      : priority === 'WEAK'
        ? 'bg-amber-50 text-amber-800'
        : 'bg-slate-100 text-slate-600'
  return (
    <article className="flex flex-col rounded-xl border border-slate-200 bg-white p-4">
      <header className="flex items-start justify-between gap-2">
        <h3 className="font-semibold text-slate-900">{item.skill}</h3>
        <span className="shrink-0 text-xs text-slate-500" title="Estimated focused hours">
          ⏱ {item.estimatedHours} h
        </span>
      </header>
      {priority && (
        <span className={`mt-1 self-start rounded px-1.5 py-0.5 text-[10px] font-semibold tracking-wide uppercase ${tag}`}>
          {priority === 'MUST' ? 'must-have gap' : priority === 'WEAK' ? 'weak evidence' : 'nice to have'}
        </span>
      )}
      <p className="mt-2 text-sm text-slate-700">{item.miniProject}</p>
      <p className="mt-2 text-xs text-slate-500">
        <span className="font-medium text-slate-600">Proves: </span>
        {item.whatItProves}
      </p>
    </article>
  )
}
