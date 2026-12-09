import { api } from './client'

export interface SkillFrequency {
  skill: string
  count: number
  frequency: number
  mustHaveCount: number
  covered: boolean
}

export interface MarketReportDetail {
  id: number
  resume?: { id: number; fileName: string }
  jds: { id: number; company: string; role: string }[]
  totalJds: number
  skills: SkillFrequency[]
  summary: { topSkillsCovered: number; topSkillsTotal: number; topMissing: string[] }
  createdAt: string
}

export interface MarketReportSummary {
  id: number
  resumeId?: number
  resumeFileName?: string
  jdCount: number
  topSkills: string[]
  topSkillsCovered: number
  topSkillsTotal: number
  createdAt: string
}

export const MIN_JDS = 3
export const MAX_JDS = 10

export const marketApi = {
  list: () => api<MarketReportSummary[]>('/market-reports'),
  get: (id: number) => api<MarketReportDetail>(`/market-reports/${id}`),
  create: (input: { resumeId: number; jdIds: number[] }) =>
    api<MarketReportDetail>('/market-reports', { method: 'POST', body: { ...input } }),
  remove: (id: number) => api<void>(`/market-reports/${id}`, { method: 'DELETE' }),
}
