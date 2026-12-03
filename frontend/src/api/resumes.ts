import { api } from './client'

export interface Bullet {
  id: string
  text: string
}

export interface ParsedResume {
  skills: string[]
  experience: { company: string; role: string; period: string; bullets: Bullet[] }[]
  projects: { name: string; bullets: Bullet[]; tech: string[] }[]
  education: { institution: string; degree: string; year: string }[]
}

export interface ResumeSummary {
  id: number
  fileName: string
  skillCount: number
  experienceCount: number
  projectCount: number
  createdAt: string
}

export interface ResumeDetail {
  id: number
  fileName: string
  textLength: number
  parsed: ParsedResume
  createdAt: string
}

export const MAX_UPLOAD_BYTES = 5 * 1024 * 1024
export const ACCEPTED_EXTENSIONS = ['.pdf', '.docx']

export const resumesApi = {
  list: () => api<ResumeSummary[]>('/resumes'),
  get: (id: number) => api<ResumeDetail>(`/resumes/${id}`),
  upload: (file: File) => {
    const form = new FormData()
    form.append('file', file)
    return api<ResumeDetail>('/resumes', { method: 'POST', body: form })
  },
  remove: (id: number) => api<void>(`/resumes/${id}`, { method: 'DELETE' }),
}
