import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { dashboardApi } from '../api/dashboard'
import { originalRef } from '../api/versions'
import { useAuth } from '../auth/useAuth'
import { EmptyState } from '../components/EmptyState'
import { ErrorState } from '../components/ErrorState'
import { PageHeader } from '../components/PageHeader'
import { ScoreBadge } from '../components/ScoreBadge'
import { CardSkeleton, Skeleton } from '../components/Skeleton'
import { formatDate, formatScore } from '../lib/format'

export default function DashboardPage() {
  const { user } = useAuth()
  const dashboard = useQuery({ queryKey: ['dashboard'], queryFn: dashboardApi.get, staleTime: 0 })
  const d = dashboard.data

  const metrics = [
    { label: 'Analyses', value: d && String(d.counts.analyses) },
    { label: 'Average fit', value: d && (d.counts.averageScore == null ? '—' : formatScore(d.counts.averageScore)) },
    { label: 'Saved versions', value: d && String(d.counts.versions) },
    { label: 'AI requests left', value: d && `${d.aiQuota.remaining} / ${d.aiQuota.limit}` },
  ]

  return (
    <>
      <PageHeader
        title={`Welcome back, ${user?.displayName ?? 'there'}`}
        subtitle="Your analyses, tailored versions and market reports."
        actions={
          <Link to="/analyses/new" className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700">
            New analysis
          </Link>
        }
      />
      <div className="mb-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {metrics.map((m) => (
          <div key={m.label} className="rounded-xl border border-slate-200 bg-white p-4">
            <div className="text-sm text-slate-500">{m.label}</div>
            {m.value == null ? (
              <Skeleton className="mt-2 h-7 w-12" />
            ) : (
              <div className="text-2xl font-semibold text-slate-900">{m.value}</div>
            )}
          </div>
        ))}
      </div>

      {dashboard.isPending ? (
        <CardSkeleton lines={3} />
      ) : dashboard.isError ? (
        <ErrorState error={dashboard.error} onRetry={() => dashboard.refetch()} />
      ) : d!.counts.analyses === 0 ? (
        <EmptyState
          title="Run your first analysis"
          body="Upload your resume, paste a job description and see what matches, what's missing and how to close the gap."
          action={
            <Link to={d!.counts.resumes === 0 ? '/resumes' : '/analyses/new'} className="text-sm font-medium text-indigo-600 hover:underline">
              {d!.counts.resumes === 0 ? 'Upload a resume' : 'Start an analysis'}
            </Link>
          }
        />
      ) : (
        <div className="grid gap-6 lg:grid-cols-2">
          <Card title="Recent analyses" more={null}>
            {d!.recentAnalyses.map((a) => (
              <Row key={a.id} to={`/analyses/${a.id}`} title={`${a.role} · ${a.company}`} meta={`${a.resumeFileName} · ${formatDate(a.createdAt)}`}>
                <ScoreBadge score={a.score} />
              </Row>
            ))}
          </Card>

          <Card title="Latest versions" more={d!.recentVersions.length ? '/versions' : null}>
            {d!.recentVersions.length === 0 ? (
              <p className="px-4 py-3 text-sm text-slate-500">Accept rewrites on an analysis and save them as a version.</p>
            ) : (
              d!.recentVersions.map((v) => (
                <Row
                  key={v.id}
                  to={`/versions?from=${encodeURIComponent(v.parentVersionId ? String(v.parentVersionId) : originalRef(v.resumeId))}&to=${v.id}`}
                  title={v.label}
                  meta={`${v.company ? `${v.role} · ${v.company}` : v.resumeFileName} · ${formatDate(v.createdAt)}`}
                >
                  <span className="text-xs text-slate-500">
                    {v.changedBullets} {v.changedBullets === 1 ? 'change' : 'changes'}
                  </span>
                </Row>
              ))
            )}
          </Card>

          <Card title="Market reports" more={d!.recentMarketReports.length ? '/market' : null}>
            {d!.recentMarketReports.length === 0 ? (
              <p className="px-4 py-3 text-sm text-slate-500">
                With {Math.max(0, 3 - d!.counts.jobDescriptions) || 'no'} more job descriptions you can see which skills the market
                wants most. <Link to="/market" className="font-medium text-indigo-600 hover:underline">Open market view</Link>
              </p>
            ) : (
              d!.recentMarketReports.map((r) => (
                <Row key={r.id} to={`/market?report=${r.id}`} title={`${r.jdCount} JDs · ${r.topSkills.join(', ')}`} meta={formatDate(r.createdAt)}>
                  <span className="text-xs text-slate-500">
                    covers {r.topSkillsCovered}/{r.topSkillsTotal}
                  </span>
                </Row>
              ))
            )}
          </Card>
        </div>
      )}
    </>
  )
}

function Card({ title, more, children }: { title: string; more: string | null; children: ReactNode }) {
  return (
    <section className="rounded-xl border border-slate-200 bg-white">
      <h2 className="flex items-center justify-between border-b border-slate-100 px-4 py-3 text-sm font-semibold text-slate-900">
        {title}
        {more && (
          <Link to={more} className="text-xs font-medium text-indigo-600 hover:underline">
            See all
          </Link>
        )}
      </h2>
      <ul className="divide-y divide-slate-100">{children}</ul>
    </section>
  )
}

function Row({ to, title, meta, children }: { to: string; title: string; meta: string; children: ReactNode }) {
  return (
    <li>
      <Link to={to} className="flex items-center justify-between gap-3 px-4 py-3 text-sm hover:bg-slate-50">
        <span className="min-w-0">
          <span className="block truncate font-medium text-slate-900">{title}</span>
          <span className="block truncate text-xs text-slate-500">{meta}</span>
        </span>
        <span className="shrink-0">{children}</span>
      </Link>
    </li>
  )
}
