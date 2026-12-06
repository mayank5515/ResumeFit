import { useMutation, useQuery, useQueryClient, type UseQueryResult } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router-dom'
import { resumesApi, type ResumeDetail, type ResumeSummary } from '../api/resumes'
import { Alert } from '../components/Alert'
import { Button } from '../components/Button'
import { DownloadButtons } from '../components/DownloadButtons'
import { EmptyState } from '../components/EmptyState'
import { ErrorState } from '../components/ErrorState'
import { FileDropzone } from '../components/FileDropzone'
import { PageHeader } from '../components/PageHeader'
import { CardSkeleton, Skeleton } from '../components/Skeleton'
import { SkillChip } from '../components/SkillChip'
import { errorMessage } from '../lib/errors'
import { formatDate } from '../lib/format'
import { useStagedMessage } from '../lib/useStagedMessage'

const UPLOAD_STAGES = ['Uploading…', 'Reading your resume…', 'Extracting skills and experience…', 'Almost done…']

export default function ResumesPage() {
  const queryClient = useQueryClient()
  const [params, setParams] = useSearchParams()
  const selectedId = Number(params.get('id')) || null

  const list = useQuery({ queryKey: ['resumes'], queryFn: resumesApi.list })

  const upload = useMutation({
    mutationFn: resumesApi.upload,
    onSuccess: (detail) => {
      queryClient.setQueryData(['resume', detail.id], detail)
      queryClient.invalidateQueries({ queryKey: ['resumes'] })
      setParams({ id: String(detail.id) })
    },
  })
  const stage = useStagedMessage(upload.isPending, UPLOAD_STAGES)

  // Show the selected resume, or the newest one by default.
  const activeId = selectedId ?? list.data?.[0]?.id ?? null

  return (
    <>
      <PageHeader title="Resumes" subtitle="Upload a PDF or DOCX. We extract your skills, experience and projects." />
      <div className="grid gap-6 lg:grid-cols-[minmax(0,22rem)_minmax(0,1fr)]">
        <section className="space-y-4" aria-label="Upload and list">
          <FileDropzone
            onFile={(f) => upload.mutate(f)}
            disabled={upload.isPending}
            busyLabel={upload.isPending ? stage : undefined}
          />
          {upload.isError && <Alert>{errorMessage(upload.error)}</Alert>}
          <ResumeList list={list} activeId={activeId} onSelect={(id) => setParams({ id: String(id) })} />
        </section>
        <section aria-label="Parsed preview">
          {activeId ? (
            <ResumePreview id={activeId} />
          ) : (
            !list.isPending && (
              <EmptyState title="Upload your first resume" body="Your parsed skills, experience and projects will show up here." />
            )
          )}
        </section>
      </div>
    </>
  )
}

function ResumeList({
  list,
  activeId,
  onSelect,
}: {
  list: UseQueryResult<ResumeSummary[]>
  activeId: number | null
  onSelect: (id: number) => void
}) {
  if (list.isPending) return <CardSkeleton lines={2} />
  if (list.isError) return <ErrorState error={list.error} onRetry={() => list.refetch()} />
  if (list.data.length === 0) return null
  return (
    <ul className="divide-y divide-slate-100 overflow-hidden rounded-xl border border-slate-200 bg-white">
      {list.data.map((r) => (
        <li key={r.id}>
          <button
            type="button"
            onClick={() => onSelect(r.id)}
            aria-current={r.id === activeId ? 'true' : undefined}
            className={`flex w-full items-center justify-between gap-3 px-4 py-3 text-left text-sm hover:bg-slate-50 ${
              r.id === activeId ? 'bg-indigo-50' : ''
            }`}
          >
            <span className="min-w-0">
              <span className="block truncate font-medium text-slate-900">{r.fileName}</span>
              <span className="text-xs text-slate-500">
                {r.skillCount} skills · {r.experienceCount} jobs · {r.projectCount} projects
              </span>
            </span>
            <span className="shrink-0 text-xs text-slate-400">{formatDate(r.createdAt)}</span>
          </button>
        </li>
      ))}
    </ul>
  )
}

function ResumePreview({ id }: { id: number }) {
  const queryClient = useQueryClient()
  const [, setParams] = useSearchParams()
  const detail = useQuery({ queryKey: ['resume', id], queryFn: () => resumesApi.get(id) })
  const remove = useMutation({
    mutationFn: () => resumesApi.remove(id),
    onSuccess: () => {
      queryClient.removeQueries({ queryKey: ['resume', id] })
      queryClient.invalidateQueries({ queryKey: ['resumes'] })
      queryClient.invalidateQueries({ queryKey: ['analyses'] })
      setParams({})
    },
  })

  if (detail.isPending) {
    return (
      <div className="space-y-4 rounded-xl border border-slate-200 bg-white p-5" role="status" aria-label="Loading resume">
        <Skeleton className="h-6 w-1/2" />
        <Skeleton className="h-4 w-full" />
        <Skeleton className="h-24 w-full" />
      </div>
    )
  }
  if (detail.isError) return <ErrorState error={detail.error} onRetry={() => detail.refetch()} />

  const data = detail.data
  function onDelete() {
    if (window.confirm(`Delete ${data.fileName}? Its analyses are deleted too.`)) remove.mutate()
  }

  return (
    <article className="space-y-5 rounded-xl border border-slate-200 bg-white p-5">
      <header className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold text-slate-900">{data.fileName}</h2>
          <p className="text-xs text-slate-500">Uploaded {formatDate(data.createdAt)}</p>
        </div>
        <div className="flex gap-2">
          <Button variant="ghost" onClick={onDelete} loading={remove.isPending}>
            Delete
          </Button>
          <Link
            to={`/analyses/new?resumeId=${id}`}
            className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700"
          >
            Analyze against a job
          </Link>
        </div>
      </header>
      {remove.isError && <Alert>{errorMessage(remove.error)}</Alert>}
      <div className="flex flex-wrap items-center gap-2 text-xs text-slate-500">
        <DownloadButtons path={`/resumes/${id}/export`} what={data.fileName} size="sm" />
        <span>in a clean, ATS-friendly template</span>
      </div>
      <ParsedResumeView detail={data} />
    </article>
  )
}

function SectionTitle({ children }: { children: string }) {
  return <h3 className="mb-2 text-xs font-semibold tracking-wide text-slate-500 uppercase">{children}</h3>
}

function ParsedResumeView({ detail }: { detail: ResumeDetail }) {
  const { contact, summary, skills, experience, projects, education } = detail.parsed
  const details = contact ? [contact.email, contact.phone, contact.location, ...contact.links].filter(Boolean) : []
  return (
    <div className="space-y-5 text-sm">
      {contact && (contact.name || details.length > 0) && (
        <section>
          {contact.name && <div className="text-base font-semibold text-slate-900">{contact.name}</div>}
          {details.length > 0 && <div className="text-xs text-slate-500">{details.join(' · ')}</div>}
        </section>
      )}
      {summary && (
        <section>
          <SectionTitle>Summary</SectionTitle>
          <p className="text-slate-700">{summary}</p>
        </section>
      )}
      <section>
        <SectionTitle>Skills</SectionTitle>
        {skills.length ? (
          <div className="flex flex-wrap gap-2">
            {skills.map((s) => (
              <SkillChip key={s} kind="neutral">
                {s}
              </SkillChip>
            ))}
          </div>
        ) : (
          <p className="text-slate-500">No skills section found.</p>
        )}
      </section>
      {experience.length > 0 && (
        <section>
          <SectionTitle>Experience</SectionTitle>
          <div className="space-y-3">
            {experience.map((e, i) => (
              <div key={i}>
                <div className="font-medium text-slate-900">
                  {[e.role, e.company].filter(Boolean).join(' · ')}
                  {e.period && <span className="font-normal text-slate-500"> — {e.period}</span>}
                </div>
                <ul className="mt-1 list-disc space-y-0.5 pl-5 text-slate-700">
                  {e.bullets.map((b) => (
                    <li key={b.id}>{b.text}</li>
                  ))}
                </ul>
              </div>
            ))}
          </div>
        </section>
      )}
      {projects.length > 0 && (
        <section>
          <SectionTitle>Projects</SectionTitle>
          <div className="space-y-3">
            {projects.map((p, i) => (
              <div key={i}>
                <div className="font-medium text-slate-900">
                  {p.name}
                  {p.tech.length > 0 && <span className="font-normal text-slate-500"> — {p.tech.join(', ')}</span>}
                </div>
                <ul className="mt-1 list-disc space-y-0.5 pl-5 text-slate-700">
                  {p.bullets.map((b) => (
                    <li key={b.id}>{b.text}</li>
                  ))}
                </ul>
              </div>
            ))}
          </div>
        </section>
      )}
      {education.length > 0 && (
        <section>
          <SectionTitle>Education</SectionTitle>
          <ul className="space-y-1 text-slate-700">
            {education.map((e, i) => (
              <li key={i}>{[e.degree, e.institution, e.year].filter(Boolean).join(' · ')}</li>
            ))}
          </ul>
        </section>
      )}
    </div>
  )
}
