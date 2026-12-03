import { api } from './client'

export interface User {
  id: number
  email: string
  displayName: string
  createdAt: string
}

export interface AuthResponse {
  token: string
  expiresAt: string
  user: User
}

export interface RegisterInput {
  email: string
  password: string
  displayName: string
}

export interface LoginInput {
  email: string
  password: string
}

export const authApi = {
  register: (input: RegisterInput) => api<AuthResponse>('/auth/register', { method: 'POST', body: { ...input } }),
  login: (input: LoginInput) => api<AuthResponse>('/auth/login', { method: 'POST', body: { ...input } }),
  me: (signal?: AbortSignal) => api<User>('/auth/me', { signal }),
}
