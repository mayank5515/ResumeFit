import { useState } from 'react'
import { downloadFile } from '../api/client'
import { errorMessage } from '../lib/errors'

type Format = 'docx' | 'pdf'

interface Props {
  /** API path without the query, e.g. "/versions/12/export". */
  path: string
  /** Used for the accessible name, e.g. "Stripe v1". */
  what: string
  size?: 'sm' | 'md'
}

/** "Download DOCX / PDF" pair with its own loading and error state. */
export function DownloadButtons({ path, what, size = 'md' }: Props) {
  const [busy, setBusy] = useState<Format | null>(null)
  const [error, setError] = useState<string | null>(null)

  async function download(format: Format) {
    setBusy(format)
    setError(null)
    try {
      await downloadFile(`${path}?format=${format}`, `resume.${format}`)
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setBusy(null)
    }
  }

  const btn =
    size === 'sm'
      ? 'rounded border border-slate-300 px-2 py-0.5 text-xs text-slate-600 hover:bg-slate-50'
      : 'rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50'

  return (
    <div>
      <div className="flex items-center gap-1.5" role="group" aria-label={`Download ${what}`}>
        {size === 'sm' && <span className="text-xs text-slate-500">Download</span>}
        {(['docx', 'pdf'] as const).map((f) => (
          <button
            key={f}
            type="button"
            onClick={() => download(f)}
            disabled={busy !== null}
            aria-busy={busy === f || undefined}
            aria-label={`Download ${what} as ${f.toUpperCase()}`}
            className={`${btn} disabled:cursor-wait disabled:opacity-60`}
          >
            {busy === f ? '…' : size === 'sm' ? f.toUpperCase() : `↓ ${f.toUpperCase()}`}
          </button>
        ))}
      </div>
      {error && (
        <p className="mt-1 text-xs text-rose-600" role="alert">
          {error}
        </p>
      )}
    </div>
  )
}
