import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { analysesApi } from '../api/analyses'
import { originalRef, versionsApi } from '../api/versions'
import { useAuth } from '../auth/useAuth'
import { EmptyState } from '../components/EmptyState'
import { ErrorState } from '../components/ErrorState'
import { PageHeader } from '../components/PageHeader'
import { ScoreBadge } from '../components/ScoreBadge'
import { CardSkeleton, Skeleton } from '../components/Skeleton'
import { formatDate, formatScore } from '../lib/format'

export default function DashboardPage() {
  const { user } = useAuth()
  const analyses = useQuery({ queryKey: ['analyses'], queryFn: analysesApi.list })
  const versions = useQuery({ queryKey: ['versions'], queryFn: () => versionsApi.list() })

  const items = analyses.data ?? []
  const average = items.length ? items.reduce((sum, a) => sum + a.score, 0) / items.length : null
  const metrics = [
    { label: 'Analyses', value: analyses.isPending ? null : String(items.length) },
    { label: 'Average fit', value: analyses.isPending ? null : average === null ? '—' : formatScore(average) },
    { label: 'Saved versions', value: versions.isPending ? null : versions.isError ? '—' : String(versions.data.length) },
  ]

  return (
    <>
      <PageHeader
        title={`Welcome back, ${user?.displayName ?? 'there'}`}
        subtitle="Your analyses, tailored versions and market reports."
        actions={
          <Link
            to="/analyses/new"
            className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700"
          >
            New analysis
          </Link>
        }
      />
      <div className="mb-6 grid gap-4 sm:grid-cols-3">
        {metrics.map((m) => (
          <div key={m.label} className="rounded-xl border border-slate-200 bg-white p-4">
            <div className="text-sm text-slate-500">{m.label}</div>
            {m.value === null ? (
              <Skeleton className="mt-2 h-7 w-12" />
            ) : (
              <div className="text-2xl font-semibold text-slate-900">{m.value}</div>
            )}
          </div>
        ))}
      </div>

      {analyses.isPending ? (
        <CardSkeleton lines={3} />
      ) : analyses.isError ? (
        <ErrorState error={analyses.error} onRetry={() => analyses.refetch()} />
      ) : items.length === 0 ? (
        <EmptyState
          title="Run your first analysis"
          body="Upload your resume, paste a job description and see what matches, what's missing and how to close the gap."
          action={
            <Link to="/resumes" className="text-sm font-medium text-indigo-600 hover:underline">
              Upload a resume
            </Link>
          }
        />
      ) : (
        <section className="rounded-xl border border-slate-200 bg-white">
          <h2 className="border-b border-slate-100 px-4 py-3 text-sm font-semibold text-slate-900">Recent analyses</h2>
          <ul className="divide-y divide-slate-100">
            {items.slice(0, 8).map((a) => (
              <li key={a.id}>
                <Link
                  to={`/analyses/${a.id}`}
                  className="flex items-center justify-between gap-3 px-4 py-3 text-sm hover:bg-slate-50"
                >
                  <span className="min-w-0">
                    <span className="block truncate font-medium text-slate-900">
                      {a.role} · {a.company}
                    </span>
                    <span className="text-xs text-slate-500">
                      {a.resumeFileName} · {formatDate(a.createdAt)}
                    </span>
                  </span>
                  <ScoreBadge score={a.score} />
                </Link>
              </li>
            ))}
          </ul>
        </section>
      )}

      {versions.data && versions.data.length > 0 && (
        <section className="mt-6 rounded-xl border border-slate-200 bg-white">
          <h2 className="flex items-center justify-between border-b border-slate-100 px-4 py-3 text-sm font-semibold text-slate-900">
            Latest versions
            <Link to="/versions" className="text-xs font-medium text-indigo-600 hover:underline">
              See all
            </Link>
          </h2>
          <ul className="divide-y divide-slate-100">
            {versions.data.slice(0, 4).map((v) => (
              <li key={v.id}>
                <Link
                  to={`/versions?from=${encodeURIComponent(v.parentVersionId ? String(v.parentVersionId) : originalRef(v.resumeId))}&to=${v.id}`}
                  className="flex items-center justify-between gap-3 px-4 py-3 text-sm hover:bg-slate-50"
                >
                  <span className="min-w-0">
                    <span className="block truncate font-medium text-slate-900">{v.label}</span>
                    <span className="text-xs text-slate-500">
                      {v.company ? `${v.role} · ${v.company}` : v.resumeFileName} · {formatDate(v.createdAt)}
                    </span>
                  </span>
                  <span className="shrink-0 text-xs text-slate-500">
                    {v.changedBullets} {v.changedBullets === 1 ? 'change' : 'changes'}
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        </section>
      )}
    </>
  )
}
