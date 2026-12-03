import { useEffect, useState } from 'react'
import { NavLink, Outlet } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { Logo } from './Logo'

const NAV = [
  { to: '/', label: 'Dashboard', end: true },
  { to: '/resumes', label: 'Resumes' },
  { to: '/analyses/new', label: 'New analysis' },
  { to: '/versions', label: 'Versions' },
  { to: '/market', label: 'Market view' },
]

function NavItems({ onNavigate }: { onNavigate?: () => void }) {
  return (
    <ul className="space-y-1">
      {NAV.map((item) => (
        <li key={item.to}>
          <NavLink
            to={item.to}
            end={item.end}
            onClick={onNavigate}
            className={({ isActive }) =>
              `block rounded-lg px-3 py-2 text-sm transition-colors ${
                isActive ? 'bg-indigo-500/20 text-white' : 'text-slate-300 hover:bg-slate-800 hover:text-white'
              }`
            }
          >
            {item.label}
          </NavLink>
        </li>
      ))}
    </ul>
  )
}

function SidebarFooter() {
  const { user, signOut } = useAuth()
  return (
    <div className="space-y-3 border-t border-slate-700 pt-4 text-xs text-slate-400">
      {/* Filled with live numbers once rate limiting lands in Phase 4. */}
      <div>
        <div className="flex justify-between"><span>AI quota</span><span>20 / hour</span></div>
        <div className="mt-1 h-1.5 rounded bg-slate-700" aria-hidden="true" />
      </div>
      <div className="flex items-center justify-between gap-2">
        <span className="truncate" title={user?.email}>{user?.displayName ?? user?.email}</span>
        <button type="button" onClick={signOut} className="rounded px-2 py-1 text-slate-300 hover:bg-slate-800 hover:text-white">
          Log out
        </button>
      </div>
    </div>
  )
}

export function AppShell() {
  const [drawerOpen, setDrawerOpen] = useState(false)

  // Nav links close the drawer themselves (onNavigate); Escape closes it too.
  useEffect(() => {
    if (!drawerOpen) return
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && setDrawerOpen(false)
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [drawerOpen])

  return (
    <div className="min-h-screen md:grid md:grid-cols-[15rem_1fr]">
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-2 focus:top-2 focus:z-50 focus:rounded focus:bg-white focus:px-3 focus:py-2">
        Skip to content
      </a>

      {/* Desktop sidebar */}
      <aside className="hidden bg-slate-900 p-4 md:sticky md:top-0 md:flex md:h-screen md:flex-col md:gap-6">
        <Logo className="px-2 text-lg text-white" />
        <nav aria-label="Main" className="flex-1">
          <NavItems />
        </nav>
        <SidebarFooter />
      </aside>

      {/* Mobile top bar + drawer */}
      <header className="flex items-center justify-between bg-slate-900 px-4 py-3 md:hidden">
        <Logo className="text-white" />
        <button
          type="button"
          onClick={() => setDrawerOpen(true)}
          aria-label="Open menu"
          aria-expanded={drawerOpen}
          aria-controls="mobile-nav"
          className="rounded p-2 text-slate-200 hover:bg-slate-800"
        >
          <svg viewBox="0 0 24 24" className="h-5 w-5" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
            <path d="M4 6h16M4 12h16M4 18h16" strokeLinecap="round" />
          </svg>
        </button>
      </header>
      {drawerOpen && (
        <div className="fixed inset-0 z-40 md:hidden">
          <div className="absolute inset-0 bg-slate-900/50" onClick={() => setDrawerOpen(false)} aria-hidden="true" />
          <div id="mobile-nav" role="dialog" aria-modal="true" aria-label="Menu" className="absolute inset-y-0 left-0 flex w-64 flex-col gap-6 bg-slate-900 p-4">
            <div className="flex items-center justify-between">
              <Logo className="text-white" />
              <button type="button" onClick={() => setDrawerOpen(false)} aria-label="Close menu" className="rounded p-1 text-slate-300 hover:bg-slate-800">
                ✕
              </button>
            </div>
            <nav aria-label="Main" className="flex-1">
              <NavItems onNavigate={() => setDrawerOpen(false)} />
            </nav>
            <SidebarFooter />
          </div>
        </div>
      )}

      <main id="main" className="min-w-0 p-4 sm:p-6">
        <div className="mx-auto max-w-6xl">
          <Outlet />
        </div>
      </main>
    </div>
  )
}
