import { api } from './client'

export type Seniority = 'INTERN' | 'JUNIOR' | 'MID' | 'SENIOR' | 'LEAD' | 'PRINCIPAL' | 'UNSPECIFIED'

export interface ParsedJd {
  role: string
  seniority: Seniority
  mustHave: string[]
  niceToHave: string[]
  responsibilities: string[]
}

export interface JdSummary {
  id: number
  company: string
  role: string
  seniority: Seniority
  mustHaveCount: number
  niceToHaveCount: number
  createdAt: string
}

export interface CreateJdInput {
  company: string
  role: string
  rawText: string
}

export const JD_MIN_CHARS = 50
export const JD_MAX_CHARS = 20_000

export const jdsApi = {
  list: () => api<JdSummary[]>('/jds'),
}
