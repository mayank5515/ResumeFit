import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useId, useState, useSyncExternalStore } from 'react'
import ReactDiffViewer, { DiffMethod } from 'react-diff-viewer-continued'
import { Link, useSearchParams } from 'react-router-dom'
import { resumesApi } from '../api/resumes'
import { originalRef, versionsApi, type VersionSummary } from '../api/versions'
import { Alert } from '../components/Alert'
import { Button } from '../components/Button'
import { DownloadButtons } from '../components/DownloadButtons'
import { EmptyState } from '../components/EmptyState'
import { ErrorState } from '../components/ErrorState'
import { PageHeader } from '../components/PageHeader'
import { CardSkeleton, Skeleton } from '../components/Skeleton'
import { errorMessage } from '../lib/errors'
import { formatDate } from '../lib/format'

const selectClass =
  'mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:outline-none'

/** True on narrow screens, where a split diff doesn't fit. */
function useIsNarrow() {
  return useSyncExternalStore(
    (cb) => {
      const mq = window.matchMedia('(max-width: 767px)')
      mq.addEventListener('change', cb)
      return () => mq.removeEventListener('change', cb)
    },
    () => window.matchMedia('(max-width: 767px)').matches,
  )
}

function groupByJob(versions: VersionSummary[]) {
  const groups = new Map<string, VersionSummary[]>()
  for (const v of versions) {
    const key = v.company ? `${v.company} · ${v.role}` : 'Not tied to a job'
    groups.set(key, [...(groups.get(key) ?? []), v])
  }
  return [...groups.entries()]
}

export default function VersionsPage() {
  const queryClient = useQueryClient()
  const [params, setParams] = useSearchParams()
  const versions = useQuery({ queryKey: ['versions'], queryFn: () => versionsApi.list() })
  const resumes = useQuery({ queryKey: ['resumes'], queryFn: resumesApi.list })

  const remove = useMutation({
    mutationFn: versionsApi.remove,
    onSuccess: (_, id) => {
      queryClient.invalidateQueries({ queryKey: ['versions'] })
      if (params.get('from') === String(id) || params.get('to') === String(id)) setParams({})
    },
  })

  if (versions.isPending) {
    return (
      <>
        <PageHeader title="Versions" />
        <CardSkeleton lines={4} />
      </>
    )
  }
  if (versions.isError) {
    return (
      <>
        <PageHeader title="Versions" />
        <ErrorState error={versions.error} onRetry={() => versions.refetch()} />
      </>
    )
  }
  if (versions.data.length === 0) {
    return (
      <>
        <PageHeader title="Versions" subtitle="Tailored copies of your resume, one or more per job." />
        <EmptyState
          title="Save your first tailored version"
          body="Open an analysis, rewrite your bullets, accept the ones you like and save them as a version."
          action={
            <Link to="/" className="text-sm font-medium text-indigo-600 hover:underline">
              Go to your analyses
            </Link>
          }
        />
      </>
    )
  }

  const latest = versions.data[0]
  const from = params.get('from') ?? (latest.parentVersionId ? String(latest.parentVersionId) : originalRef(latest.resumeId))
  const to = params.get('to') ?? String(latest.id)

  const options = [
    ...(resumes.data ?? []).map((r) => ({ value: originalRef(r.id), label: `Original · ${r.fileName}` })),
    ...versions.data.map((v) => ({ value: String(v.id), label: v.label })),
  ]

  function onDelete(v: VersionSummary) {
    if (window.confirm(`Delete "${v.label}"? Versions built on it are kept.`)) remove.mutate(v.id)
  }

  return (
    <>
      <PageHeader title="Versions" subtitle="Tailored copies of your resume. Compare any two side by side." />
      <div className="grid gap-6 xl:grid-cols-[minmax(0,17rem)_minmax(0,1fr)]">
        <section aria-label="Saved versions" className="space-y-4">
          {remove.isError && <Alert>{errorMessage(remove.error)}</Alert>}
          {groupByJob(versions.data).map(([job, items]) => (
            <div key={job} className="overflow-hidden rounded-xl border border-slate-200 bg-white">
              <h2 className="border-b border-slate-100 bg-slate-50 px-4 py-2 text-xs font-semibold tracking-wide text-slate-500 uppercase">
                {job}
              </h2>
              <ul className="divide-y divide-slate-100">
                {items.map((v) => {
                  const active = to === String(v.id)
                  return (
                    <li key={v.id} className={`px-4 py-3 text-sm ${active ? 'bg-indigo-50' : ''}`}>
                      <div className="flex items-start justify-between gap-2">
                        <button
                          type="button"
                          onClick={() =>
                            setParams({ from: v.parentVersionId ? String(v.parentVersionId) : originalRef(v.resumeId), to: String(v.id) })
                          }
                          className="min-w-0 text-left"
                          aria-current={active ? 'true' : undefined}
                        >
                          <span className="block truncate font-medium text-slate-900 hover:text-indigo-700">{v.label}</span>
                          <span className="block text-xs text-slate-500">
                            {v.changedBullets} {v.changedBullets === 1 ? 'bullet' : 'bullets'} changed · {formatDate(v.createdAt)}
                          </span>
                          <span className="block text-xs text-slate-400">
                            from {v.parentLabel ?? `original ${v.resumeFileName}`}
                          </span>
                        </button>
                        <button
                          type="button"
                          onClick={() => onDelete(v)}
                          aria-label={`Delete ${v.label}`}
                          className="shrink-0 rounded px-1.5 text-slate-400 hover:bg-rose-50 hover:text-rose-600"
                        >
                          ✕
                        </button>
                      </div>
                      <div className="mt-2">
                        <DownloadButtons path={`/versions/${v.id}/export`} what={v.label} size="sm" />
                      </div>
                    </li>
                  )
                })}
              </ul>
            </div>
          ))}
        </section>

        <section aria-label="Compare" className="min-w-0">
          <CompareControls
            from={from}
            to={to}
            options={options}
            onChange={(f, t) => setParams({ from: f, to: t })}
          />
          <DiffView from={from} to={to} />
        </section>
      </div>
    </>
  )
}

function CompareControls({
  from,
  to,
  options,
  onChange,
}: {
  from: string
  to: string
  options: { value: string; label: string }[]
  onChange: (from: string, to: string) => void
}) {
  const fromId = useId()
  const toId = useId()
  return (
    <div className="mb-4 grid items-end gap-3 rounded-xl border border-slate-200 bg-white p-4 sm:grid-cols-[1fr_auto_1fr]">
      <div>
        <label htmlFor={fromId} className="block text-xs font-medium text-slate-600">
          Compare
        </label>
        <select id={fromId} value={from} onChange={(e) => onChange(e.target.value, to)} className={selectClass}>
          {options.map((o) => (
            <option key={o.value} value={o.value}>
              {o.label}
            </option>
          ))}
        </select>
      </div>
      <Button variant="ghost" onClick={() => onChange(to, from)} aria-label="Swap sides" className="justify-self-center">
        ⇄
      </Button>
      <div>
        <label htmlFor={toId} className="block text-xs font-medium text-slate-600">
          With
        </label>
        <select id={toId} value={to} onChange={(e) => onChange(from, e.target.value)} className={selectClass}>
          {options.map((o) => (
            <option key={o.value} value={o.value}>
              {o.label}
            </option>
          ))}
        </select>
      </div>
    </div>
  )
}

function DiffView({ from, to }: { from: string; to: string }) {
  const narrow = useIsNarrow()
  const [split, setSplit] = useState<boolean | null>(null)
  const splitView = split ?? !narrow
  const diff = useQuery({
    queryKey: ['diff', from, to],
    queryFn: () => versionsApi.diff(from, to),
    enabled: from !== to,
  })

  if (from === to) {
    return <p className="rounded-xl border border-slate-200 bg-white p-5 text-sm text-slate-500">Pick two different versions to compare.</p>
  }
  if (diff.isPending) {
    return (
      <div className="space-y-2 rounded-xl border border-slate-200 bg-white p-4" role="status" aria-label="Loading comparison">
        <Skeleton className="h-5 w-1/3" />
        <Skeleton className="h-40 w-full" />
      </div>
    )
  }
  if (diff.isError) return <ErrorState error={diff.error} onRetry={() => diff.refetch()} />

  const { stats } = diff.data
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="text-sm text-slate-600" role="status">
          <span className="font-medium text-slate-900">{stats.changed}</span> changed
          {stats.added > 0 && <> · <span className="font-medium text-emerald-700">{stats.added}</span> added</>}
          {stats.removed > 0 && <> · <span className="font-medium text-rose-700">{stats.removed}</span> removed</>}
          {' · '}
          {stats.unchanged} unchanged
        </p>
        <div className="inline-flex rounded-lg border border-slate-300 p-0.5 text-xs" role="group" aria-label="Diff layout">
          {[
            { label: 'Side by side', value: true },
            { label: 'Inline', value: false },
          ].map((o) => (
            <button
              key={o.label}
              type="button"
              aria-pressed={splitView === o.value}
              onClick={() => setSplit(o.value)}
              className={`rounded-md px-2.5 py-1 ${splitView === o.value ? 'bg-indigo-600 text-white' : 'text-slate-600 hover:bg-slate-50'}`}
            >
              {o.label}
            </button>
          ))}
        </div>
      </div>
      <div className="overflow-x-auto rounded-xl border border-slate-200 bg-white text-sm">
        <ReactDiffViewer
          oldValue={diff.data.leftText}
          newValue={diff.data.rightText}
          splitView={splitView}
          compareMethod={DiffMethod.WORDS}
          leftTitle={diff.data.from.label}
          rightTitle={diff.data.to.label}
          hideLineNumbers={narrow}
          // The library forces min-width: 1000px on the table; let it fit the column instead.
          styles={{ diffContainer: { minWidth: 0 }, contentText: { fontFamily: 'inherit', lineHeight: '1.5' } }}
        />
      </div>
    </div>
  )
}
