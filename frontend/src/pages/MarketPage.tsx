import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useId, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { Bar, BarChart, CartesianGrid, Cell, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { jdsApi } from '../api/jds'
import { MAX_JDS, MIN_JDS, marketApi, type MarketReportDetail, type SkillFrequency } from '../api/market'
import { resumesApi } from '../api/resumes'
import { Alert } from '../components/Alert'
import { Button } from '../components/Button'
import { EmptyState } from '../components/EmptyState'
import { ErrorState } from '../components/ErrorState'
import { PageHeader } from '../components/PageHeader'
import { CardSkeleton, Skeleton } from '../components/Skeleton'
import { SkillChip } from '../components/SkillChip'
import { errorMessage } from '../lib/errors'
import { formatDate, seniorityLabel } from '../lib/format'

const COVERED = '#10b981'
const GAP = '#f43f5e'
const CHART_ROWS = 15

export default function MarketPage() {
  const [params, setParams] = useSearchParams()
  const reportId = Number(params.get('report')) || null
  const reports = useQuery({ queryKey: ['market-reports'], queryFn: marketApi.list })
  const activeId = reportId ?? reports.data?.[0]?.id ?? null

  return (
    <>
      <PageHeader
        title="Market view"
        subtitle="Pick 3–10 job descriptions to see which skills the market asks for most, and which ones your resume covers."
      />
      <div className="grid gap-6 xl:grid-cols-[minmax(0,20rem)_minmax(0,1fr)]">
        <div className="space-y-6">
          <NewReportForm onCreated={(id) => setParams({ report: String(id) })} />
          <PastReports
            reports={reports.data}
            loading={reports.isPending}
            error={reports.error}
            activeId={activeId}
            onSelect={(id) => setParams({ report: String(id) })}
          />
        </div>
        <section aria-label="Report" className="min-w-0">
          {activeId ? (
            <ReportView id={activeId} onDeleted={() => setParams({})} />
          ) : (
            !reports.isPending && (
              <EmptyState
                title="Your first market report"
                body="Choose a resume and at least 3 saved job descriptions on the left. It's instant and uses no AI quota."
              />
            )
          )}
        </section>
      </div>
    </>
  )
}

function NewReportForm({ onCreated }: { onCreated: (id: number) => void }) {
  const queryClient = useQueryClient()
  const resumeSelectId = useId()
  const resumes = useQuery({ queryKey: ['resumes'], queryFn: resumesApi.list })
  const jds = useQuery({ queryKey: ['jds'], queryFn: jdsApi.list })
  const [resumeId, setResumeId] = useState<number | null>(null)
  const [selected, setSelected] = useState<number[]>([])

  const create = useMutation({
    mutationFn: marketApi.create,
    onSuccess: (report) => {
      queryClient.setQueryData(['market-report', report.id], report)
      queryClient.invalidateQueries({ queryKey: ['market-reports'] })
      onCreated(report.id)
    },
  })

  if (resumes.isPending || jds.isPending) return <CardSkeleton lines={4} />
  if (resumes.isError) return <ErrorState error={resumes.error} onRetry={() => resumes.refetch()} />
  if (jds.isError) return <ErrorState error={jds.error} onRetry={() => jds.refetch()} />

  if (resumes.data.length === 0 || jds.data.length < MIN_JDS) {
    return (
      <div className="rounded-xl border border-dashed border-slate-300 bg-white p-5 text-sm text-slate-600">
        <p className="font-medium text-slate-900">You need a resume and at least {MIN_JDS} job descriptions</p>
        <p className="mt-1">
          You have {resumes.data.length} {resumes.data.length === 1 ? 'resume' : 'resumes'} and {jds.data.length} saved{' '}
          {jds.data.length === 1 ? 'job description' : 'job descriptions'}. Every JD you paste in a new analysis is saved
          automatically.
        </p>
        <Link
          to={resumes.data.length === 0 ? '/resumes' : '/analyses/new'}
          className="mt-3 inline-block font-medium text-indigo-600 hover:underline"
        >
          {resumes.data.length === 0 ? 'Upload a resume' : 'Add a job description'}
        </Link>
      </div>
    )
  }

  const effectiveResume = resumeId ?? resumes.data[0].id
  const count = selected.length
  const valid = count >= MIN_JDS && count <= MAX_JDS
  const toggle = (id: number) =>
    setSelected((s) => (s.includes(id) ? s.filter((x) => x !== id) : s.length >= MAX_JDS ? s : [...s, id]))

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault()
        if (valid) create.mutate({ resumeId: effectiveResume, jdIds: selected })
      }}
      className="space-y-4 rounded-xl border border-slate-200 bg-white p-4"
    >
      <h2 className="text-sm font-semibold text-slate-900">New report</h2>
      {create.isError && <Alert>{errorMessage(create.error)}</Alert>}
      <div>
        <label htmlFor={resumeSelectId} className="block text-xs font-medium text-slate-600">
          Compare against
        </label>
        <select
          id={resumeSelectId}
          value={effectiveResume}
          onChange={(e) => setResumeId(Number(e.target.value))}
          className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:outline-none"
        >
          {resumes.data.map((r) => (
            <option key={r.id} value={r.id}>
              {r.fileName}
            </option>
          ))}
        </select>
      </div>
      <fieldset>
        <legend className="flex w-full justify-between text-xs font-medium text-slate-600">
          <span>Job descriptions</span>
          <span className={valid ? 'text-emerald-700' : 'text-slate-500'} aria-live="polite">
            {count} selected · pick {MIN_JDS}–{MAX_JDS}
          </span>
        </legend>
        <ul className="mt-2 max-h-72 space-y-1 overflow-y-auto pr-1">
          {jds.data.map((j) => {
            const checked = selected.includes(j.id)
            const disabled = !checked && count >= MAX_JDS
            return (
              <li key={j.id}>
                <label
                  className={`flex cursor-pointer items-start gap-2 rounded-lg px-2 py-1.5 text-sm hover:bg-slate-50 ${
                    disabled ? 'cursor-not-allowed opacity-50' : ''
                  }`}
                >
                  <input
                    type="checkbox"
                    checked={checked}
                    disabled={disabled}
                    onChange={() => toggle(j.id)}
                    className="mt-0.5 accent-indigo-600"
                  />
                  <span className="min-w-0">
                    <span className="block truncate text-slate-900">
                      {j.role} · {j.company}
                    </span>
                    <span className="text-xs text-slate-500">
                      {[seniorityLabel(j.seniority), `${j.mustHaveCount} must-have`, formatDate(j.createdAt)]
                        .filter(Boolean)
                        .join(' · ')}
                    </span>
                  </span>
                </label>
              </li>
            )
          })}
        </ul>
      </fieldset>
      <Button type="submit" variant="primary" className="w-full" loading={create.isPending} disabled={!valid}>
        Generate report
      </Button>
      {!valid && count > 0 && <p className="text-center text-xs text-slate-500">Select {MIN_JDS - count} more</p>}
    </form>
  )
}

function PastReports({
  reports,
  loading,
  error,
  activeId,
  onSelect,
}: {
  reports?: { id: number; jdCount: number; topSkills: string[]; topSkillsCovered: number; topSkillsTotal: number; resumeFileName?: string; createdAt: string }[]
  loading: boolean
  error: unknown
  activeId: number | null
  onSelect: (id: number) => void
}) {
  if (loading) return <Skeleton className="h-24 w-full" />
  if (error) return <ErrorState error={error} />
  if (!reports || reports.length === 0) return null
  return (
    <section className="overflow-hidden rounded-xl border border-slate-200 bg-white" aria-label="Past reports">
      <h2 className="border-b border-slate-100 px-4 py-2 text-xs font-semibold tracking-wide text-slate-500 uppercase">
        Past reports
      </h2>
      <ul className="divide-y divide-slate-100">
        {reports.map((r) => (
          <li key={r.id}>
            <button
              type="button"
              onClick={() => onSelect(r.id)}
              aria-current={r.id === activeId ? 'true' : undefined}
              className={`w-full px-4 py-3 text-left text-sm hover:bg-slate-50 ${r.id === activeId ? 'bg-indigo-50' : ''}`}
            >
              <span className="block font-medium text-slate-900">
                {r.jdCount} JDs · you cover {r.topSkillsCovered}/{r.topSkillsTotal} top skills
              </span>
              <span className="block truncate text-xs text-slate-500">
                {r.topSkills.join(', ')} · {formatDate(r.createdAt)}
              </span>
            </button>
          </li>
        ))}
      </ul>
    </section>
  )
}

function ReportView({ id, onDeleted }: { id: number; onDeleted: () => void }) {
  const queryClient = useQueryClient()
  const report = useQuery({ queryKey: ['market-report', id], queryFn: () => marketApi.get(id) })
  const remove = useMutation({
    mutationFn: () => marketApi.remove(id),
    onSuccess: () => {
      queryClient.removeQueries({ queryKey: ['market-report', id] })
      queryClient.invalidateQueries({ queryKey: ['market-reports'] })
      onDeleted()
    },
  })

  if (report.isPending) {
    return (
      <div className="space-y-3 rounded-xl border border-slate-200 bg-white p-5" role="status" aria-label="Loading report">
        <Skeleton className="h-6 w-1/2" />
        <Skeleton className="h-64 w-full" />
      </div>
    )
  }
  if (report.isError) return <ErrorState error={report.error} onRetry={() => report.refetch()} />
  const r = report.data

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-start justify-between gap-3 rounded-xl border border-slate-200 bg-white p-5">
        <div>
          <p className="text-lg font-semibold text-slate-900">
            You cover {r.summary.topSkillsCovered} of the {r.summary.topSkillsTotal} most-asked skills
          </p>
          <p className="mt-1 text-sm text-slate-500">
            Across {r.totalJds} job descriptions
            {r.resume && <> · compared with {r.resume.fileName}</>} · {formatDate(r.createdAt)}
          </p>
          {r.summary.topMissing.length > 0 && (
            <div className="mt-3 flex flex-wrap items-center gap-2">
              <span className="text-xs font-medium text-slate-600">Biggest gaps:</span>
              {r.summary.topMissing.map((s) => (
                <SkillChip key={s} kind="missing">
                  {s}
                </SkillChip>
              ))}
            </div>
          )}
        </div>
        <Button
          variant="ghost"
          onClick={() => window.confirm('Delete this report?') && remove.mutate()}
          loading={remove.isPending}
        >
          Delete
        </Button>
      </div>
      {remove.isError && <Alert>{errorMessage(remove.error)}</Alert>}
      <SkillChart report={r} />
      <SkillTable skills={r.skills} totalJds={r.totalJds} />
      <p className="text-xs text-slate-500">
        Based on: {r.jds.map((j) => `${j.role} · ${j.company}`).join('; ')}
        {r.jds.length < r.totalJds && ` (+${r.totalJds - r.jds.length} deleted since)`}
      </p>
    </div>
  )
}

function SkillChart({ report }: { report: MarketReportDetail }) {
  const data = report.skills.slice(0, CHART_ROWS)
  return (
    <section className="rounded-xl border border-slate-200 bg-white p-4" aria-labelledby="chart-title">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <h2 id="chart-title" className="text-sm font-semibold text-slate-900">
          Top {data.length} skills by demand
        </h2>
        <div className="flex gap-3 text-xs text-slate-600" aria-hidden="true">
          <span className="flex items-center gap-1">
            <span className="h-2.5 w-2.5 rounded-sm" style={{ background: COVERED }} /> on your resume
          </span>
          <span className="flex items-center gap-1">
            <span className="h-2.5 w-2.5 rounded-sm" style={{ background: GAP }} /> gap
          </span>
        </div>
      </div>
      {/* The table below has the same data for screen readers. */}
      <div aria-hidden="true" style={{ height: data.length * 30 + 40 }}>
        <ResponsiveContainer width="100%" height="100%">
          <BarChart data={data} layout="vertical" margin={{ left: 8, right: 24, top: 4, bottom: 4 }}>
            <CartesianGrid horizontal={false} stroke="#e2e8f0" />
            <XAxis type="number" domain={[0, 100]} tickFormatter={(v) => `${v}%`} tick={{ fontSize: 12, fill: '#64748b' }} />
            <YAxis type="category" dataKey="skill" width={120} tick={{ fontSize: 12, fill: '#334155' }} />
            <Tooltip
              cursor={{ fill: '#f1f5f9' }}
              formatter={(v, _name, item) => {
                const s = item.payload as SkillFrequency
                return [`${v}% of JDs (${s.count}/${report.totalJds}) · ${s.covered ? 'on your resume' : 'gap'}`, 'Demand']
              }}
            />
            <Bar dataKey="frequency" radius={[0, 4, 4, 0]} isAnimationActive={false}>
              {data.map((s) => (
                <Cell key={s.skill} fill={s.covered ? COVERED : GAP} />
              ))}
            </Bar>
          </BarChart>
        </ResponsiveContainer>
      </div>
    </section>
  )
}

function SkillTable({ skills, totalJds }: { skills: SkillFrequency[]; totalJds: number }) {
  return (
    <section className="overflow-x-auto rounded-xl border border-slate-200 bg-white" aria-labelledby="table-title">
      <h2 id="table-title" className="px-4 pt-4 text-sm font-semibold text-slate-900">
        All {skills.length} skills
      </h2>
      <table className="mt-2 w-full text-left text-sm">
        <thead className="border-b border-slate-200 text-xs text-slate-500">
          <tr>
            <th scope="col" className="px-4 py-2 font-medium">Skill</th>
            <th scope="col" className="px-4 py-2 font-medium">In JDs</th>
            <th scope="col" className="px-4 py-2 font-medium">As must-have</th>
            <th scope="col" className="px-4 py-2 font-medium">Your resume</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100">
          {skills.map((s) => (
            <tr key={s.skill}>
              <td className="px-4 py-2 text-slate-900">{s.skill}</td>
              <td className="px-4 py-2 text-slate-700">
                {s.frequency}% <span className="text-slate-400">({s.count}/{totalJds})</span>
              </td>
              <td className="px-4 py-2 text-slate-700">{s.mustHaveCount}</td>
              <td className="px-4 py-2">
                {s.covered ? (
                  <span className="text-emerald-700">✓ Covered</span>
                ) : (
                  <span className="text-rose-700">✗ Gap</span>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  )
}
