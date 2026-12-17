import { createFileRoute, Link, Navigate, Outlet, redirect, useNavigate } from '@tanstack/react-router'
import { useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useAuth } from '../lib/auth/AuthContext'
import { getSession } from '../lib/auth/store'
import { FullPageLoader } from '../components/ui/Spinner'
import { LanguageSwitcher } from '../components/LanguageSwitcher'
import { useRestoreStoredLocale } from '../lib/i18n/preference'

export const Route = createFileRoute('/_app')({
  beforeLoad: ({ location }) => {
    // getSession() reads localStorage, which is unavailable during SSR. Only
    // guard on the client so a full page refresh doesn't flash the login screen.
    // The client-side guard in AppLayout still redirects when not authenticated.
    if (typeof window !== 'undefined' && getSession()?.role !== 'MANAGER') {
      throw redirect({ to: '/login', search: { redirect: location.href } })
    }
  },
  component: AppLayout,
})

function AppLayout() {
  const { t } = useTranslation()
  const { ready, session, logout } = useAuth()
  const navigate = useNavigate()
  const [menuOpen, setMenuOpen] = useState(false)
  const closeRef = useRef<HTMLButtonElement>(null)
  const menuButtonRef = useRef<HTMLButtonElement>(null)
  const drawerRef = useRef<HTMLElement>(null)
  const wasOpen = useRef(false)
  const closedByResize = useRef(false)
  // The drawer exists only on phones: widening the window to desktop closes it, so its
  // keyboard handler cannot keep catching Tab while CSS hides it.
  useEffect(() => {
    if (!menuOpen) return
    const desktop = window.matchMedia('(min-width: 768px)')
    const onChange = () => {
      if (!desktop.matches) return
      closedByResize.current = true
      setMenuOpen(false)
    }
    onChange()
    desktop.addEventListener('change', onChange)
    return () => desktop.removeEventListener('change', onChange)
  }, [menuOpen])
  useEffect(() => {
    if (!menuOpen) {
      // Focus goes back to the Menu button when the drawer closes on a phone. After a resize
      // to desktop that button is hidden; the drawer is unmounted, so focus returns to the page.
      if (wasOpen.current && !closedByResize.current) menuButtonRef.current?.focus()
      wasOpen.current = false
      closedByResize.current = false
      return
    }
    wasOpen.current = true
    closeRef.current?.focus()
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.preventDefault()
        setMenuOpen(false)
        return
      }
      if (event.key !== 'Tab' || !drawerRef.current) return
      // Keep keyboard focus inside the open drawer.
      const focusable = Array.from(
        drawerRef.current.querySelectorAll<HTMLElement>('a[href], button:not([disabled]), [tabindex]:not([tabindex="-1"])'),
      )
      if (focusable.length === 0) return
      const first = focusable[0]
      const last = focusable[focusable.length - 1]
      const active = document.activeElement
      if (event.shiftKey && (active === first || !drawerRef.current.contains(active))) {
        event.preventDefault()
        last.focus()
      } else if (!event.shiftKey && (active === last || !drawerRef.current.contains(active))) {
        event.preventDefault()
        first.focus()
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [menuOpen])
  useRestoreStoredLocale()

  if (!ready) return <FullPageLoader />
  if (!session) return <Navigate to="/login" search={{ redirect: '/' }} />

  const navItems: Array<{
    to:
      | '/'
      | '/apartments'
      | '/reservations'
      | '/employees'
      | '/catalog'
      | '/tasks'
      | '/books'
      | '/analytics'
      | '/audit'
      | '/settings'
      | '/notifications'
    label: string
  }> = [
    { to: '/', label: t('nav.dashboard') },
    { to: '/apartments', label: t('nav.apartments') },
    { to: '/reservations', label: t('nav.reservations') },
    { to: '/catalog', label: t('nav.catalog') },
    { to: '/employees', label: t('nav.employees') },
    { to: '/tasks', label: t('nav.tasks') },
    { to: '/books', label: t('nav.books') },
    { to: '/analytics', label: t('nav.analytics') },
    { to: '/audit', label: t('nav.audit') },
    { to: '/settings', label: t('nav.settings') },
    { to: '/notifications', label: t('nav.notifications') },
  ]

  const nav = (onNavigate?: () => void) => (
    <nav aria-label={t('nav.menu')} className="flex-1 space-y-1 overflow-y-auto p-2">
      {navItems.map((item) => (
        <Link
          key={item.to}
          to={item.to}
          onClick={onNavigate}
          activeOptions={{ exact: item.to === '/' }}
          activeProps={{ className: 'bg-blue-50 font-medium text-blue-700', 'aria-current': 'page' }}
          inactiveProps={{ className: 'text-gray-700 hover:bg-gray-100' }}
          className="block rounded-md px-3 py-2.5 text-sm"
        >
          {item.label}
        </Link>
      ))}
    </nav>
  )

  return (
    <div className="flex min-h-screen bg-gray-50">
      <aside className="hidden w-60 shrink-0 flex-col border-r border-gray-200 bg-white md:flex">
        <div className="border-b border-gray-100 px-4 py-4 text-sm font-semibold text-gray-900">
          {t('common.appName')}
        </div>
        {nav()}
      </aside>
      {menuOpen ? (
        <div className="fixed inset-0 z-40 md:hidden">
          <div aria-hidden="true" className="absolute inset-0 bg-gray-900/40" onClick={() => setMenuOpen(false)} />
          <aside
            ref={drawerRef}
            id="mobile-menu"
            role="dialog"
            aria-modal="true"
            aria-label={t('nav.menu')}
            className="relative flex h-full w-72 max-w-[85%] flex-col bg-white shadow-xl"
          >
            <div className="flex items-center justify-between border-b border-gray-100 px-4 py-3">
              <span className="text-sm font-semibold text-gray-900">{t('common.appName')}</span>
              <button
                ref={closeRef}
                type="button"
                onClick={() => setMenuOpen(false)}
                className="rounded-md px-2 py-1 text-sm text-gray-600 hover:bg-gray-100"
              >
                {t('nav.closeMenu')}
              </button>
            </div>
            {nav(() => setMenuOpen(false))}
            <div className="border-t border-gray-100 px-4 py-3 text-sm text-gray-600">{session.email}</div>
          </aside>
        </div>
      ) : null}
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex items-center justify-between gap-2 border-b border-gray-200 bg-white px-4 py-3 md:px-6">
          <div className="flex items-center gap-2">
            <button
              ref={menuButtonRef}
              type="button"
              aria-expanded={menuOpen}
              aria-controls="mobile-menu"
              onClick={() => setMenuOpen(true)}
              className="inline-flex items-center gap-2 rounded-md border border-gray-300 px-3 py-2 text-sm font-medium text-gray-700 hover:bg-gray-100 md:hidden"
            >
              <svg aria-hidden="true" viewBox="0 0 20 20" className="h-4 w-4" fill="currentColor">
                <path d="M3 5h14v2H3zM3 9h14v2H3zM3 13h14v2H3z" />
              </svg>
              {t('nav.menu')}
            </button>
            <span className="hidden text-sm text-gray-500 md:inline">{t('common.appName')}</span>
          </div>
          <div className="flex items-center gap-2 md:gap-3">
            <LanguageSwitcher />
            <span className="hidden text-sm text-gray-700 sm:inline">{session.email}</span>
            <button
              type="button"
              onClick={() => {
                logout()
                void navigate({ to: '/login', search: { redirect: '/' } })
              }}
              className="rounded-md px-3 py-1.5 text-sm text-gray-600 hover:bg-gray-100"
            >
              {t('common.logout')}
            </button>
          </div>
        </header>
        <main className="min-w-0 flex-1 p-4 md:p-6">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
