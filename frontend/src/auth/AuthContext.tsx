import { useQuery, useQueryClient } from '@tanstack/react-query'
import { createContext, useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { authApi, type AuthResponse, type User } from '../api/auth'
import { tokenStore, UNAUTHORIZED_EVENT } from '../api/client'

type AuthStatus = 'loading' | 'authenticated' | 'anonymous'

export interface AuthContextValue {
  status: AuthStatus
  user: User | null
  signIn: (res: AuthResponse) => void
  signOut: () => void
}

// eslint-disable-next-line react-refresh/only-export-components
export const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
  const [token, setToken] = useState<string | null>(() => tokenStore.get())

  // Re-validates a stored token on page load; a 401 here clears it.
  const me = useQuery({
    queryKey: ['me', token],
    queryFn: ({ signal }) => authApi.me(signal),
    enabled: token !== null,
    staleTime: Infinity,
    retry: false,
  })

  const signOut = useCallback(() => {
    tokenStore.clear()
    setToken(null)
    queryClient.clear()
  }, [queryClient])

  const signIn = useCallback(
    (res: AuthResponse) => {
      tokenStore.set(res.token, res.expiresAt)
      queryClient.setQueryData(['me', res.token], res.user)
      setToken(res.token)
    },
    [queryClient],
  )

  useEffect(() => {
    window.addEventListener(UNAUTHORIZED_EVENT, signOut)
    return () => window.removeEventListener(UNAUTHORIZED_EVENT, signOut)
  }, [signOut])

  const value = useMemo<AuthContextValue>(() => {
    let status: AuthStatus
    if (token === null) status = 'anonymous'
    else if (me.data) status = 'authenticated'
    else if (me.isError) status = 'anonymous'
    else status = 'loading'
    return { status, user: me.data ?? null, signIn, signOut }
  }, [token, me.data, me.isError, signIn, signOut])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
