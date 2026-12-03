import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { Link, useParams } from 'react-router-dom'
import { analysesApi, type AnalysisDetail, type Rubric } from '../api/analyses'
import { ApiError } from '../api/client'
import { EmptyState } from '../components/EmptyState'
import { ErrorState } from '../components/ErrorState'
import { PageHeader } from '../components/PageHeader'
import { ScoreGauge } from '../components/ScoreGauge'
import { Skeleton } from '../components/Skeleton'
import { SkillChip } from '../components/SkillChip'
import { formatDate, formatScore, seniorityLabel } from '../lib/format'

const RUBRIC_LABELS: Record<keyof Rubric, string> = {
  mustHaveCoverage: 'Must-have coverage',
  evidenceStrength: 'Evidence in bullets',
  seniorityFit: 'Seniority fit',
  responsibilitiesFit: 'Responsibilities fit',
}

export default function AnalysisResultPage() {
  const id = Number(useParams().id)
  const query = useQuery({
    queryKey: ['analysis', id],
    queryFn: () => analysesApi.get(id),
    enabled: Number.isFinite(id),
  })

  if (query.isPending) return <ResultSkeleton />
  if (query.isError) {
    if (query.error instanceof ApiError && query.error.status === 404) {
      return (
        <EmptyState
          title="Analysis not found"
          body="It may have been deleted, or it belongs to another account."
          action={
            <Link to="/" className="text-sm font-medium text-indigo-600 hover:underline">
              Go to dashboard
            </Link>
          }
        />
      )
    }
    return <ErrorState error={query.error} onRetry={() => query.refetch()} />
  }
  return <Result a={query.data} />
}

function Result({ a }: { a: AnalysisDetail }) {
  const seniority = seniorityLabel(a.jd.seniority)
  const mustMissing = a.missing.filter((m) => m.priority === 'MUST').length
  const rubric = a.rubric

  return (
    <>
      <PageHeader
        title={`${a.jd.role} · ${a.jd.company}`}
        subtitle={[seniority, a.resume.fileName, formatDate(a.createdAt)].filter(Boolean).join(' · ')}
        actions={
          <Link
            to={`/analyses/new?resumeId=${a.resume.id}`}
            className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            New analysis
          </Link>
        }
      />

      <section
        className="mb-6 grid gap-6 rounded-xl border border-slate-200 bg-white p-5 md:grid-cols-[16rem_minmax(0,1fr)]"
        aria-label="Score"
      >
        <div>
          <ScoreGauge score={a.score} />
          <p className="mt-2 text-center text-xs text-slate-500">
            Similarity {formatScore(a.embeddingScore)} × 0.4 + AI rubric {formatScore(a.llmScore)} × 0.6
          </p>
        </div>
        <div className="space-y-4">
          {a.summary && <p className="text-sm leading-relaxed text-slate-700">{a.summary}</p>}
          {rubric && (
            <dl className="grid gap-3 sm:grid-cols-2">
              {(Object.keys(RUBRIC_LABELS) as (keyof Rubric)[]).map((k) => (
                <div key={k}>
                  <div className="flex justify-between text-xs">
                    <dt className="text-slate-600">{RUBRIC_LABELS[k]}</dt>
                    <dd className="font-medium text-slate-900">{rubric[k]}</dd>
                  </div>
                  <div className="mt-1 h-1.5 rounded bg-slate-100" aria-hidden="true">
                    <div
                      className="h-1.5 rounded bg-indigo-500"
                      style={{ width: `${Math.max(0, Math.min(100, rubric[k]))}%` }}
                    />
                  </div>
                </div>
              ))}
            </dl>
          )}
        </div>
      </section>

      <div className="grid gap-4 lg:grid-cols-3">
        <SkillGroup title="Matched" count={a.matched.length} empty="No JD skills matched yet.">
          {a.matched.map((s) => (
            <SkillChip key={s} kind="matched">
              {s}
            </SkillChip>
          ))}
        </SkillGroup>
        <SkillGroup
          title="Missing"
          count={a.missing.length}
          hint={mustMissing ? `${mustMissing} must-have` : undefined}
          empty="Nothing missing. Nice."
        >
          {a.missing.map((m) => (
            <SkillChip
              key={m.skill}
              kind="missing"
              tag={m.priority === 'MUST' ? 'must' : 'nice'}
              title={m.priority === 'MUST' ? 'Required by the job' : 'Nice to have'}
            >
              {m.skill}
            </SkillChip>
          ))}
        </SkillGroup>
        <SkillGroup title="Weak evidence" count={a.weak.length} empty="Every listed skill is backed by a bullet.">
          {a.weak.map((w) => (
            <div key={w.skill} className="w-full">
              <SkillChip kind="weak">{w.skill}</SkillChip>
              <p className="mt-1 text-xs text-slate-500">{w.reason}</p>
            </div>
          ))}
        </SkillGroup>
      </div>

      <section className="mt-6 rounded-xl border border-dashed border-slate-300 bg-white p-5 text-sm text-slate-500">
        <h2 className="font-semibold text-slate-700">Next: close the gaps</h2>
        <p className="mt-1">Honest bullet rewrites and proof-of-skill project ideas for these gaps are coming soon.</p>
      </section>
    </>
  )
}

function SkillGroup({
  title,
  count,
  hint,
  empty,
  children,
}: {
  title: string
  count: number
  hint?: string
  empty: string
  children: ReactNode
}) {
  return (
    <section className="rounded-xl border border-slate-200 bg-white p-4" aria-label={title}>
      <h2 className="mb-3 flex items-baseline justify-between text-sm font-semibold text-slate-900">
        <span>
          {title} <span className="font-normal text-slate-400">({count})</span>
        </span>
        {hint && <span className="text-xs font-medium text-rose-600">{hint}</span>}
      </h2>
      {count ? <div className="flex flex-wrap gap-2">{children}</div> : <p className="text-sm text-slate-500">{empty}</p>}
    </section>
  )
}

function ResultSkeleton() {
  return (
    <div className="space-y-6" role="status" aria-label="Loading analysis">
      <Skeleton className="h-8 w-2/3" />
      <div className="grid gap-6 rounded-xl border border-slate-200 bg-white p-5 md:grid-cols-[16rem_1fr]">
        <Skeleton className="h-32 w-full" />
        <div className="space-y-3">
          <Skeleton />
          <Skeleton className="h-4 w-5/6" />
          <Skeleton className="h-4 w-2/3" />
        </div>
      </div>
      <div className="grid gap-4 lg:grid-cols-3">
        {[0, 1, 2].map((i) => (
          <Skeleton key={i} className="h-28 w-full" />
        ))}
      </div>
    </div>
  )
}
