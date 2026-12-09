import type { AnalysisSummary } from './analyses'
import { api } from './client'
import type { MarketReportSummary } from './market'
import type { Quota } from './quota'
import type { VersionSummary } from './versions'

export interface Dashboard {
  counts: {
    resumes: number
    jobDescriptions: number
    analyses: number
    versions: number
    marketReports: number
    averageScore?: number
  }
  recentAnalyses: AnalysisSummary[]
  recentVersions: VersionSummary[]
  recentMarketReports: MarketReportSummary[]
  aiQuota: Quota
}

export const dashboardApi = {
  get: () => api<Dashboard>('/dashboard'),
}
