import { api } from './client'

export interface Quota {
  limit: number
  remaining: number
  secondsUntilNext: number
}

export const quotaApi = {
  get: () => api<Quota>('/quota'),
}
