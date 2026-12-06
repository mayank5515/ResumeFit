import { api } from './client'
import type { ParsedResume } from './resumes'

export interface VersionSummary {
  id: number
  label: string
  resumeId: number
  resumeFileName: string
  jdId?: number
  company?: string
  role?: string
  parentVersionId?: number
  parentLabel?: string
  changedBullets: number
  createdAt: string
}

export interface VersionDetail {
  id: number
  label: string
  resumeId: number
  resumeFileName: string
  jdId?: number
  company?: string
  role?: string
  parentVersionId?: number
  content: ParsedResume
  createdAt: string
}

export interface CreateVersionInput {
  resumeId: number
  jdId?: number
  label: string
  parentVersionId?: number
  acceptedRewrites: { sourceBulletId: string; rewritten: string }[]
}

export type ChangeType = 'SAME' | 'CHANGED' | 'ADDED' | 'REMOVED'

export interface DiffResponse {
  from: { kind: 'ORIGINAL' | 'VERSION'; id: number; label: string }
  to: { kind: 'ORIGINAL' | 'VERSION'; id: number; label: string }
  leftText: string
  rightText: string
  changes: { bulletId: string; section: string; type: ChangeType; before?: string; after?: string }[]
  stats: { changed: number; added: number; removed: number; unchanged: number }
}

/** A diff side: a version id ("12") or the original resume ("original:5"). */
export const originalRef = (resumeId: number) => `original:${resumeId}`

export const versionsApi = {
  list: (filter: { resumeId?: number; jdId?: number } = {}) => {
    const q = new URLSearchParams()
    if (filter.resumeId) q.set('resumeId', String(filter.resumeId))
    if (filter.jdId) q.set('jdId', String(filter.jdId))
    const qs = q.toString()
    return api<VersionSummary[]>(`/versions${qs ? `?${qs}` : ''}`)
  },
  create: (input: CreateVersionInput) => api<VersionDetail>('/versions', { method: 'POST', body: { ...input } }),
  remove: (id: number) => api<void>(`/versions/${id}`, { method: 'DELETE' }),
  diff: (from: string, to: string) =>
    api<DiffResponse>(`/versions/diff?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`),
}
