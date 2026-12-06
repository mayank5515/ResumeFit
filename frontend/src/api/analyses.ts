import { api } from './client'
import type { CreateJdInput, Seniority } from './jds'

export type Priority = 'MUST' | 'NICE'

export interface Rubric {
  mustHaveCoverage: number
  evidenceStrength: number
  seniorityFit: number
  responsibilitiesFit: number
}

export interface BulletRewrite {
  sourceBulletId: string
  original: string
  rewritten: string
  keywordsAdded: string[]
  unsupportedClaims: string[]
}

export interface ProofOfSkill {
  skill: string
  miniProject: string
  estimatedHours: number
  whatItProves: string
}

export interface AnalysisDetail {
  id: number
  resume: { id: number; fileName: string }
  jd: { id: number; company: string; role: string; seniority: Seniority }
  score: number
  embeddingScore: number
  llmScore: number
  rubric?: Rubric
  matched: string[]
  missing: { skill: string; priority: Priority }[]
  weak: { skill: string; reason: string }[]
  summary?: string
  /** Absent until generated. */
  rewrites?: BulletRewrite[]
  proofOfSkill?: ProofOfSkill[]
  createdAt: string
}

export interface AnalysisSummary {
  id: number
  resumeId: number
  resumeFileName: string
  jdId: number
  company: string
  role: string
  score: number
  createdAt: string
}

export type CreateAnalysisInput = { resumeId: number } & ({ jdId: number } | { jd: CreateJdInput })

export const analysesApi = {
  list: () => api<AnalysisSummary[]>('/analyses'),
  get: (id: number) => api<AnalysisDetail>(`/analyses/${id}`),
  create: (input: CreateAnalysisInput) => api<AnalysisDetail>('/analyses', { method: 'POST', body: { ...input } }),
  generateRewrites: (id: number, bulletIds?: string[]) =>
    api<{ analysisId: number; rewrites: BulletRewrite[] }>(`/analyses/${id}/rewrites`, {
      method: 'POST',
      body: bulletIds ? { bulletIds } : {},
    }),
  generateProof: (id: number) =>
    api<{ analysisId: number; items: ProofOfSkill[] }>(`/analyses/${id}/proof`, { method: 'POST' }),
}
