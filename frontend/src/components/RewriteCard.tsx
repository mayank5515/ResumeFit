import type { BulletRewrite } from '../api/analyses'

export type Decision = 'accepted' | 'rejected' | undefined

interface Props {
  rewrite: BulletRewrite
  decision: Decision
  onDecide: (d: Decision) => void
}

/**
 * Original (struck through) → rewritten, the keywords worked in, and a ⚠ badge listing every
 * unsupported claim. Flagged rewrites get an amber border and a reminder once accepted, so they're
 * never accepted without being seen.
 */
export function RewriteCard({ rewrite, decision, onDecide }: Props) {
  const flagged = rewrite.unsupportedClaims.length > 0
  const unchanged = rewrite.rewritten.trim() === rewrite.original.trim()
  const border = decision === 'accepted' ? 'border-emerald-400' : flagged ? 'border-amber-300' : 'border-slate-200'

  return (
    <article className={`rounded-xl border bg-white p-4 ${border} ${decision === 'rejected' ? 'opacity-60' : ''}`}>
      <p className="text-sm text-slate-400 line-through decoration-slate-300">
        <span className="sr-only">Original: </span>
        {rewrite.original}
      </p>
      <p className="mt-1 text-sm text-slate-900">
        <span className="sr-only">Rewritten: </span>
        {unchanged ? <span className="text-slate-500 italic">No honest improvement found; kept as is.</span> : rewrite.rewritten}
      </p>

      {flagged && (
        <div className="mt-3 rounded-lg bg-amber-50 px-3 py-2 text-xs text-amber-900" role="note">
          <p className="font-semibold">
            <span aria-hidden="true">⚠ </span>
            {rewrite.unsupportedClaims.length === 1 ? 'Unsupported claim' : `${rewrite.unsupportedClaims.length} unsupported claims`}
            : check before accepting
          </p>
          <ul className="mt-1 list-disc pl-4">
            {rewrite.unsupportedClaims.map((c) => (
              <li key={c}>{c}</li>
            ))}
          </ul>
        </div>
      )}

      <div className="mt-3 flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap gap-1">
          {rewrite.keywordsAdded.map((k) => (
            <span key={k} className="rounded bg-indigo-50 px-1.5 py-0.5 text-xs text-indigo-700">
              + {k}
            </span>
          ))}
        </div>
        <div className="flex gap-2" role="group" aria-label="Decision for this rewrite">
          <button
            type="button"
            aria-pressed={decision === 'rejected'}
            onClick={() => onDecide(decision === 'rejected' ? undefined : 'rejected')}
            className={`rounded-lg border px-3 py-1 text-xs font-medium ${
              decision === 'rejected' ? 'border-slate-500 bg-slate-100 text-slate-800' : 'border-slate-300 text-slate-600 hover:bg-slate-50'
            }`}
          >
            {decision === 'rejected' ? 'Rejected' : 'Reject'}
          </button>
          <button
            type="button"
            aria-pressed={decision === 'accepted'}
            disabled={unchanged}
            onClick={() => onDecide(decision === 'accepted' ? undefined : 'accepted')}
            className={`rounded-lg border px-3 py-1 text-xs font-medium disabled:cursor-not-allowed disabled:opacity-40 ${
              decision === 'accepted'
                ? 'border-emerald-500 bg-emerald-50 text-emerald-700'
                : 'border-slate-300 text-slate-600 hover:bg-slate-50'
            }`}
          >
            {decision === 'accepted' ? '✓ Accepted' : 'Accept'}
          </button>
        </div>
      </div>
      {decision === 'accepted' && flagged && (
        <p className="mt-2 text-xs text-amber-800">Accepted with flagged details. Keep it only if every one of them is true.</p>
      )}
    </article>
  )
}
