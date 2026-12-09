import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState, type ReactNode } from 'react'
import { Link, useParams } from 'react-router-dom'
import { analysesApi, type AnalysisDetail, type Rubric } from '../api/analyses'
import { ApiError } from '../api/client'
import { Alert } from '../components/Alert'
import { Button } from '../components/Button'
import { EmptyState } from '../components/EmptyState'
import { ErrorState } from '../components/ErrorState'
import { PageHeader } from '../components/PageHeader'
import { ScoreGauge } from '../components/ScoreGauge'
import { Skeleton } from '../components/Skeleton'
import { ProofCard } from '../components/ProofCard'
import { RewriteCard, type Decision } from '../components/RewriteCard'
import { SaveVersionDialog } from '../components/SaveVersionDialog'
import { SkillChip } from '../components/SkillChip'
import { errorMessage } from '../lib/errors'
import { formatDate, formatScore, seniorityLabel } from '../lib/format'
import { useStagedMessage } from '../lib/useStagedMessage'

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
  const [decisions, setDecisions] = useState<Record<string, Decision>>({})
  const [saveOpen, setSaveOpen] = useState(false)
  const accepted = (a.rewrites ?? [])
    .filter((r) => decisions[r.sourceBulletId] === 'accepted')
    .map((r) => ({ sourceBulletId: r.sourceBulletId, rewritten: r.rewritten }))

  return (
    <>
      <PageHeader
        title={`${a.jd.role} · ${a.jd.company}`}
        subtitle={[seniority, a.resume.fileName, formatDate(a.createdAt)].filter(Boolean).join(' · ')}
        actions={
          <div className="flex flex-wrap gap-2">
            <Link
              to={`/analyses/new?resumeId=${a.resume.id}`}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              New analysis
            </Link>
            {accepted.length > 0 && (
              <Button variant="primary" onClick={() => setSaveOpen(true)}>
                Save tailored version ({accepted.length})
              </Button>
            )}
          </div>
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

      <RewritesSection
        a={a}
        decisions={decisions}
        onDecide={(id, d) => setDecisions((prev) => ({ ...prev, [id]: d }))}
        onRegenerated={() => setDecisions({})}
        onSave={() => setSaveOpen(true)}
        acceptedCount={accepted.length}
      />
      <ProofSection a={a} />

      <SaveVersionDialog
        open={saveOpen}
        onClose={() => setSaveOpen(false)}
        resumeId={a.resume.id}
        resumeFileName={a.resume.fileName}
        jdId={a.jd.id}
        company={a.jd.company}
        accepted={accepted}
      />
    </>
  )
}

const REWRITE_STAGES = ['Reading your bullets…', 'Matching them to the job…', 'Checking every claim…']
const PROOF_STAGES = ['Looking at your gaps…', 'Sketching small projects…', 'Estimating effort…']

/** Writes a freshly generated list back into the cached analysis, so it survives navigation. */
function useAnalysisPatch(id: number) {
  const queryClient = useQueryClient()
  return (patch: Partial<AnalysisDetail>) =>
    queryClient.setQueryData<AnalysisDetail>(['analysis', id], (old) => (old ? { ...old, ...patch } : old))
}

function RewritesSection({
  a,
  decisions,
  onDecide,
  onRegenerated,
  onSave,
  acceptedCount,
}: {
  a: AnalysisDetail
  decisions: Record<string, Decision>
  onDecide: (bulletId: string, d: Decision) => void
  onRegenerated: () => void
  onSave: () => void
  acceptedCount: number
}) {
  const patch = useAnalysisPatch(a.id)
  const generate = useMutation({
    mutationFn: (regenerate: boolean) => analysesApi.generateRewrites(a.id, { regenerate }),
    onSuccess: (res) => {
      patch({ rewrites: res.rewrites })
      onRegenerated()
    },
  })
  const stage = useStagedMessage(generate.isPending, REWRITE_STAGES)
  const rewrites = a.rewrites
  const flagged = rewrites?.filter((r) => r.unsupportedClaims.length > 0).length ?? 0

  return (
    <section className="mt-8" aria-labelledby="rewrites-title">
      <div className="mb-3 flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 id="rewrites-title" className="text-lg font-semibold text-slate-900">
            Bullet rewrites
          </h2>
          <p className="text-sm text-slate-500">
            Your bullets reworded for this job. Nothing is invented: anything that isn't in your original is flagged with ⚠.
          </p>
        </div>
        {rewrites && (
          <div className="flex gap-2">
            <Button variant="ghost" onClick={() => generate.mutate(true)} loading={generate.isPending}>
              Regenerate
            </Button>
            {acceptedCount > 0 && (
              <Button variant="primary" onClick={onSave}>
                Save version ({acceptedCount})
              </Button>
            )}
          </div>
        )}
      </div>

      {generate.isError && (
        <div className="mb-3">
          <Alert>{errorMessage(generate.error)}</Alert>
        </div>
      )}

      {!rewrites ? (
        <div className="rounded-xl border border-dashed border-slate-300 bg-white p-6 text-center">
          <p className="text-sm text-slate-600">Get honest rewrites of your bullets for this job, then accept the ones you like.</p>
          <div className="mt-3 flex items-center justify-center gap-3">
            <Button variant="primary" onClick={() => generate.mutate(false)} loading={generate.isPending}>
              Rewrite my bullets
            </Button>
            {generate.isPending && (
              <span className="text-sm text-slate-500" role="status">
                {stage}
              </span>
            )}
          </div>
        </div>
      ) : (
        <>
          <p className="mb-3 text-xs text-slate-500" role="status">
            {rewrites.length} bullets · {acceptedCount} accepted
            {flagged > 0 && <span className="text-amber-700"> · {flagged} with ⚠ unsupported claims</span>}
            {generate.isPending && <span> · {stage}</span>}
          </p>
          <div className="space-y-3">
            {rewrites.map((r) => (
              <RewriteCard
                key={r.sourceBulletId}
                rewrite={r}
                decision={decisions[r.sourceBulletId]}
                onDecide={(d) => onDecide(r.sourceBulletId, d)}
              />
            ))}
          </div>
        </>
      )}
    </section>
  )
}

function ProofSection({ a }: { a: AnalysisDetail }) {
  const patch = useAnalysisPatch(a.id)
  const generate = useMutation({
    mutationFn: (regenerate: boolean) => analysesApi.generateProof(a.id, { regenerate }),
    onSuccess: (res) => patch({ proofOfSkill: res.items }),
  })
  const stage = useStagedMessage(generate.isPending, PROOF_STAGES)
  const gaps = a.missing.length + a.weak.length
  const priorityOf = (skill: string): 'MUST' | 'NICE' | 'WEAK' | undefined => {
    const m = a.missing.find((x) => x.skill.toLowerCase() === skill.toLowerCase())
    if (m) return m.priority
    return a.weak.some((w) => w.skill.toLowerCase() === skill.toLowerCase()) ? 'WEAK' : undefined
  }

  return (
    <section className="mt-8" aria-labelledby="proof-title">
      <div className="mb-3 flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 id="proof-title" className="text-lg font-semibold text-slate-900">
            Proof-of-skill projects
          </h2>
          <p className="text-sm text-slate-500">Small projects that would give you real evidence for each gap.</p>
        </div>
        {a.proofOfSkill && gaps > 0 && (
          <Button variant="ghost" onClick={() => generate.mutate(true)} loading={generate.isPending}>
            Regenerate
          </Button>
        )}
      </div>

      {generate.isError && (
        <div className="mb-3">
          <Alert>{errorMessage(generate.error)}</Alert>
        </div>
      )}

      {gaps === 0 ? (
        <p className="rounded-xl border border-slate-200 bg-white p-5 text-sm text-slate-500">
          No missing or weak skills for this job, so there's nothing to prove.
        </p>
      ) : !a.proofOfSkill ? (
        <div className="rounded-xl border border-dashed border-slate-300 bg-white p-6 text-center">
          <p className="text-sm text-slate-600">
            {gaps} {gaps === 1 ? 'skill needs' : 'skills need'} evidence. Get one concrete project idea for each.
          </p>
          <div className="mt-3 flex items-center justify-center gap-3">
            <Button variant="primary" onClick={() => generate.mutate(false)} loading={generate.isPending}>
              Suggest projects
            </Button>
            {generate.isPending && (
              <span className="text-sm text-slate-500" role="status">
                {stage}
              </span>
            )}
          </div>
        </div>
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {a.proofOfSkill.map((p) => (
            <ProofCard key={p.skill} item={p} priority={priorityOf(p.skill)} />
          ))}
        </div>
      )}
    </section>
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
