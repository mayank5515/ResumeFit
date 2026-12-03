import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { FullPageSpinner } from '../components/Spinner'
import { useAuth } from './useAuth'

/** Only for signed-in users; remembers where they were going. */
export function ProtectedRoute() {
  const { status } = useAuth()
  const location = useLocation()
  if (status === 'loading') return <FullPageSpinner label="Loading your account" />
  if (status === 'anonymous') return <Navigate to="/login" replace state={{ from: location.pathname }} />
  return <Outlet />
}

/** Login/register: signed-in users go straight to the app. */
export function PublicOnlyRoute() {
  const { status } = useAuth()
  if (status === 'loading') return <FullPageSpinner label="Loading" />
  if (status === 'authenticated') return <Navigate to="/" replace />
  return <Outlet />
}
