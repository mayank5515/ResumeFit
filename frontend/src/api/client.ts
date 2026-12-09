/**
 * Thin fetch wrapper: adds the JWT, parses JSON, and turns every non-2xx response into an
 * ApiError carrying the backend's consistent error body.
 */

export const API_BASE = import.meta.env.VITE_API_BASE_URL ?? '/api'

export interface FieldError {
  field: string
  message: string
}

export interface ApiErrorBody {
  timestamp?: string
  status: number
  error?: string
  message: string
  path?: string
  fieldErrors?: FieldError[]
}

export class ApiError extends Error {
  readonly status: number
  readonly fieldErrors: FieldError[]
  readonly retryAfterSeconds?: number

  constructor(body: ApiErrorBody, retryAfterSeconds?: number) {
    super(body.message)
    this.name = 'ApiError'
    this.status = body.status
    this.fieldErrors = body.fieldErrors ?? []
    this.retryAfterSeconds = retryAfterSeconds
  }

  /** Field-level messages keyed by field name, for forms. */
  fieldMap(): Record<string, string> {
    return Object.fromEntries(this.fieldErrors.map((f) => [f.field, f.message]))
  }
}

const TOKEN_KEY = 'resumefit.token'
const EXPIRES_KEY = 'resumefit.expiresAt'

export const tokenStore = {
  get(): string | null {
    const token = localStorage.getItem(TOKEN_KEY)
    const expiresAt = localStorage.getItem(EXPIRES_KEY)
    if (!token) return null
    if (expiresAt && Date.parse(expiresAt) <= Date.now()) {
      tokenStore.clear()
      return null
    }
    return token
  },
  set(token: string, expiresAt: string) {
    localStorage.setItem(TOKEN_KEY, token)
    localStorage.setItem(EXPIRES_KEY, expiresAt)
  },
  clear() {
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(EXPIRES_KEY)
  },
}

/** Fired when an authenticated call gets 401, so AuthContext can sign the user out. */
export const UNAUTHORIZED_EVENT = 'resumefit:unauthorized'

type Body = Record<string, unknown> | unknown[] | FormData | undefined

export async function api<T>(path: string, options: { method?: string; body?: Body; signal?: AbortSignal } = {}): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  const token = tokenStore.get()
  if (token) headers.Authorization = `Bearer ${token}`

  let body: BodyInit | undefined
  if (options.body instanceof FormData) {
    body = options.body
  } else if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json'
    body = JSON.stringify(options.body)
  }

  let res: Response
  try {
    res = await fetch(`${API_BASE}${path}`, { method: options.method ?? 'GET', headers, body, signal: options.signal })
  } catch (e) {
    if (e instanceof DOMException && e.name === 'AbortError') throw e
    throw new ApiError({ status: 0, message: "Couldn't reach the server. Check your connection and try again." })
  }

  if (res.status === 204) return undefined as T

  const text = await res.text()
  const data: unknown = text ? safeJson(text) : undefined

  if (!res.ok) {
    if (res.status === 401 && token) window.dispatchEvent(new Event(UNAUTHORIZED_EVENT))
    const errorBody = isErrorBody(data) ? data : { status: res.status, message: defaultMessage(res.status) }
    const retryAfter = Number(res.headers.get('Retry-After')) || undefined
    throw new ApiError(errorBody, retryAfter)
  }
  return data as T
}

/**
 * Downloads a file from an authenticated endpoint. A plain <a href> can't send the JWT header,
 * so the file is fetched, turned into a blob URL and saved under the server's file name.
 */
export async function downloadFile(path: string, fallbackName = 'download'): Promise<void> {
  const headers: Record<string, string> = {}
  const token = tokenStore.get()
  if (token) headers.Authorization = `Bearer ${token}`

  let res: Response
  try {
    res = await fetch(`${API_BASE}${path}`, { headers })
  } catch {
    throw new ApiError({ status: 0, message: "Couldn't reach the server. Check your connection and try again." })
  }
  if (!res.ok) {
    if (res.status === 401 && token) window.dispatchEvent(new Event(UNAUTHORIZED_EVENT))
    const data = safeJson(await res.text())
    throw new ApiError(isErrorBody(data) ? data : { status: res.status, message: defaultMessage(res.status) })
  }

  const name = fileNameFrom(res.headers.get('Content-Disposition')) ?? fallbackName
  const url = URL.createObjectURL(await res.blob())
  const a = document.createElement('a')
  a.href = url
  a.download = name
  document.body.appendChild(a)
  a.click()
  a.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

/** `attachment; filename="a.pdf"` → `a.pdf` (also without quotes); null when absent. */
export function fileNameFrom(disposition: string | null): string | null {
  return /filename="?([^";]+)"?/i.exec(disposition ?? '')?.[1] ?? null
}

function safeJson(text: string): unknown {
  try {
    return JSON.parse(text)
  } catch {
    return undefined
  }
}

function isErrorBody(v: unknown): v is ApiErrorBody {
  return typeof v === 'object' && v !== null && 'message' in v && 'status' in v
}

function defaultMessage(status: number): string {
  if (status === 429) return 'Hourly AI limit reached. Try again later.'
  if (status >= 500) return 'Something went wrong on our side. Try again.'
  return 'Request failed.'
}
