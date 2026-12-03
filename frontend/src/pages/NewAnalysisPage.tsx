import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useId, useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { analysesApi, type CreateAnalysisInput } from '../api/analyses'
import { ApiError } from '../api/client'
import { JD_MAX_CHARS, JD_MIN_CHARS, jdsApi } from '../api/jds'
import { resumesApi } from '../api/resumes'
import { Alert } from '../components/Alert'
import { Button } from '../components/Button'
import { EmptyState } from '../components/EmptyState'
import { ErrorState } from '../components/ErrorState'
import { PageHeader } from '../components/PageHeader'
import { CardSkeleton } from '../components/Skeleton'
import { TextField } from '../components/TextField'
import { errorMessage } from '../lib/errors'
import { seniorityLabel } from '../lib/format'
import { useStagedMessage } from '../lib/useStagedMessage'

const STAGES = [
  'Reading the job description…',
  'Comparing your resume with the role…',
  'Scoring the fit…',
  'Writing up the gaps…',
]

type Mode = 'new' | 'saved'

const selectClass =
  'mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:outline-none'

export default function NewAnalysisPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [params] = useSearchParams()
  const resumeSelectId = useId()
  const jdSelectId = useId()
  const textId = useId()
  const textHelpId = useId()

  const resumes = useQuery({ queryKey: ['resumes'], queryFn: resumesApi.list })
  const jds = useQuery({ queryKey: ['jds'], queryFn: jdsApi.list })

  const [resumeId, setResumeId] = useState<number | null>(Number(params.get('resumeId')) || null)
  const [mode, setMode] = useState<Mode>('new')
  const [jdId, setJdId] = useState<number | null>(null)
  const [form, setForm] = useState({ company: '', role: '', rawText: '' })
  const [errors, setErrors] = useState<Record<string, string>>({})

  const create = useMutation({
    mutationFn: analysesApi.create,
    onSuccess: (analysis) => {
      queryClient.setQueryData(['analysis', analysis.id], analysis)
      queryClient.invalidateQueries({ queryKey: ['analyses'] })
      queryClient.invalidateQueries({ queryKey: ['jds'] })
      navigate(`/analyses/${analysis.id}`)
    },
  })
  const stage = useStagedMessage(create.isPending, STAGES)

  if (resumes.isPending) {
    return (
      <>
        <PageHeader title="New analysis" />
        <CardSkeleton lines={5} />
      </>
    )
  }
  if (resumes.isError) {
    return (
      <>
        <PageHeader title="New analysis" />
        <ErrorState error={resumes.error} onRetry={() => resumes.refetch()} />
      </>
    )
  }
  if (resumes.data.length === 0) {
    return (
      <>
        <PageHeader title="New analysis" />
        <EmptyState
          title="Upload a resume first"
          body="An analysis compares one of your resumes with a job description."
          action={
            <Link to="/resumes" className="text-sm font-medium text-indigo-600 hover:underline">
              Upload a resume
            </Link>
          }
        />
      </>
    )
  }

  const effectiveResumeId =
    resumeId && resumes.data.some((r) => r.id === resumeId) ? resumeId : resumes.data[0].id
  const savedJds = jds.data ?? []
  const effectiveJdId = jdId ?? savedJds[0]?.id ?? null
  const serverErrors = create.error instanceof ApiError ? create.error.fieldMap() : {}
  const fieldError = (name: string) => errors[name] || serverErrors[`jd.${name}`] || undefined
  const formError = create.error && Object.keys(serverErrors).length === 0 ? errorMessage(create.error) : null
  const textError = fieldError('rawText')

  function update(field: keyof typeof form, value: string) {
    setForm((f) => ({ ...f, [field]: value }))
    setErrors((e) => ({ ...e, [field]: '' }))
  }

  function onSubmit(e: FormEvent) {
    e.preventDefault()
    let input: CreateAnalysisInput
    if (mode === 'saved') {
      if (!effectiveJdId) {
        setErrors({ jd: 'Pick a saved job description' })
        return
      }
      input = { resumeId: effectiveResumeId, jdId: effectiveJdId }
    } else {
      const next: Record<string, string> = {}
      if (!form.company.trim()) next.company = 'Enter the company'
      if (!form.role.trim()) next.role = 'Enter the role'
      const len = form.rawText.trim().length
      if (len < JD_MIN_CHARS) next.rawText = `Paste the full job description (at least ${JD_MIN_CHARS} characters)`
      if (len > JD_MAX_CHARS) next.rawText = `Keep it under ${JD_MAX_CHARS.toLocaleString()} characters`
      setErrors(next)
      if (Object.values(next).some(Boolean)) return
      input = {
        resumeId: effectiveResumeId,
        jd: { company: form.company.trim(), role: form.role.trim(), rawText: form.rawText.trim() },
      }
    }
    create.mutate(input)
  }

  return (
    <>
      <PageHeader title="New analysis" subtitle="Pick a resume and a job description. It takes about 20–40 seconds." />
      <form
        onSubmit={onSubmit}
        noValidate
        className="max-w-3xl space-y-5 rounded-xl border border-slate-200 bg-white p-5 sm:p-6"
      >
        {formError && <Alert>{formError}</Alert>}

        <div>
          <label htmlFor={resumeSelectId} className="block text-sm font-medium text-slate-700">
            Resume
          </label>
          <select
            id={resumeSelectId}
            value={effectiveResumeId}
            onChange={(e) => setResumeId(Number(e.target.value))}
            className={selectClass}
          >
            {resumes.data.map((r) => (
              <option key={r.id} value={r.id}>
                {r.fileName}
              </option>
            ))}
          </select>
        </div>

        <fieldset>
          <legend className="text-sm font-medium text-slate-700">Job description</legend>
          <div className="mt-2 inline-flex rounded-lg border border-slate-300 p-0.5 text-sm">
            {(['new', 'saved'] as const).map((m) => (
              <label
                key={m}
                className={`cursor-pointer rounded-md px-3 py-1.5 has-focus-visible:ring-2 has-focus-visible:ring-indigo-500 ${
                  mode === m ? 'bg-indigo-600 text-white' : 'text-slate-600 hover:bg-slate-50'
                }`}
              >
                <input
                  type="radio"
                  name="jd-mode"
                  value={m}
                  checked={mode === m}
                  onChange={() => setMode(m)}
                  className="sr-only"
                />
                {m === 'new' ? 'Paste a new one' : `Use a saved one${savedJds.length ? ` (${savedJds.length})` : ''}`}
              </label>
            ))}
          </div>
        </fieldset>

        {mode === 'new' ? (
          <div className="space-y-4">
            <div className="grid gap-4 sm:grid-cols-2">
              <TextField
                label="Company"
                value={form.company}
                onChange={(e) => update('company', e.target.value)}
                error={fieldError('company')}
                placeholder="Stripe"
              />
              <TextField
                label="Role"
                value={form.role}
                onChange={(e) => update('role', e.target.value)}
                error={fieldError('role')}
                placeholder="Backend Engineer"
              />
            </div>
            <div>
              <label htmlFor={textId} className="block text-sm font-medium text-slate-700">
                Job description text
              </label>
              <textarea
                id={textId}
                rows={12}
                value={form.rawText}
                onChange={(e) => update('rawText', e.target.value)}
                aria-invalid={textError ? true : undefined}
                aria-describedby={textHelpId}
                placeholder="Paste the full job posting: requirements, nice-to-haves and responsibilities."
                className={`mt-1 block w-full rounded-lg border px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:outline-none ${
                  textError ? 'border-rose-400' : 'border-slate-300'
                }`}
              />
              <div id={textHelpId} className="mt-1 flex justify-between gap-3 text-xs">
                <span className="text-rose-600">{textError}</span>
                <span className={form.rawText.length > JD_MAX_CHARS ? 'text-rose-600' : 'text-slate-400'}>
                  {form.rawText.length.toLocaleString()} / {JD_MAX_CHARS.toLocaleString()}
                </span>
              </div>
            </div>
          </div>
        ) : jds.isPending ? (
          <CardSkeleton lines={1} />
        ) : jds.isError ? (
          <ErrorState error={jds.error} onRetry={() => jds.refetch()} />
        ) : savedJds.length === 0 ? (
          <p className="text-sm text-slate-500">
            No saved job descriptions yet. Paste a new one; it's saved automatically.
          </p>
        ) : (
          <div>
            <label htmlFor={jdSelectId} className="block text-sm font-medium text-slate-700">
              Saved job description
            </label>
            <select
              id={jdSelectId}
              value={effectiveJdId ?? ''}
              onChange={(e) => setJdId(Number(e.target.value))}
              className={selectClass}
            >
              {savedJds.map((j) => (
                <option key={j.id} value={j.id}>
                  {j.role} · {j.company}
                  {seniorityLabel(j.seniority) ? ` (${seniorityLabel(j.seniority)})` : ''}
                </option>
              ))}
            </select>
            {errors.jd && <p className="mt-1 text-xs text-rose-600">{errors.jd}</p>}
          </div>
        )}

        <div className="flex flex-wrap items-center gap-3">
          <Button type="submit" variant="primary" loading={create.isPending}>
            Analyze
          </Button>
          {create.isPending && (
            <span className="text-sm text-slate-500" role="status">
              {stage}
            </span>
          )}
        </div>
      </form>
    </>
  )
}
