import { lazy, Suspense } from 'react'
import { Route, Routes } from 'react-router-dom'
import { ProtectedRoute, PublicOnlyRoute } from './auth/RouteGuards'
import { AppShell } from './components/AppShell'
import { CardSkeleton } from './components/Skeleton'
import DashboardPage from './pages/DashboardPage'
import LoginPage from './pages/LoginPage'
import NewAnalysisPage from './pages/NewAnalysisPage'
import NotFoundPage from './pages/NotFoundPage'
import RegisterPage from './pages/RegisterPage'
import ResumesPage from './pages/ResumesPage'

// The result page pulls in Recharts; load it on demand to keep the first bundle small.
const AnalysisResultPage = lazy(() => import('./pages/AnalysisResultPage'))
// The diff viewer is heavy too; only the Versions page needs it.
const VersionsPage = lazy(() => import('./pages/VersionsPage'))
const MarketPage = lazy(() => import('./pages/MarketPage'))

export default function App() {
  return (
    <Routes>
      <Route element={<PublicOnlyRoute />}>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
      </Route>
      <Route element={<ProtectedRoute />}>
        <Route element={<AppShell />}>
          <Route index element={<DashboardPage />} />
          <Route path="resumes" element={<ResumesPage />} />
          <Route path="analyses/new" element={<NewAnalysisPage />} />
          <Route
            path="analyses/:id"
            element={
              <Suspense fallback={<CardSkeleton lines={4} />}>
                <AnalysisResultPage />
              </Suspense>
            }
          />
          <Route
            path="versions"
            element={
              <Suspense fallback={<CardSkeleton lines={4} />}>
                <VersionsPage />
              </Suspense>
            }
          />
          <Route
            path="market"
            element={
              <Suspense fallback={<CardSkeleton lines={4} />}>
                <MarketPage />
              </Suspense>
            }
          />
        </Route>
      </Route>
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  )
}
