import { Link, NavLink, Outlet } from 'react-router-dom'
import { useAuth } from '../auth'

export function Shell() {
  const { user, signOut } = useAuth()
  return <div className="min-h-screen">
    <header className="sticky top-0 z-30 border-b border-ink/10 bg-cream/90 backdrop-blur-xl">
      <div className="mx-auto flex max-w-7xl items-center justify-between px-4 py-3 md:px-8">
        <Link to="/" className="flex items-center gap-2.5 font-extrabold tracking-tight text-ink">
          <span className="grid h-9 w-9 place-items-center rounded-xl bg-moss text-sm text-white">R</span>
          <span className="display text-lg">RailSync</span>
        </Link>
        <nav className="hidden items-center gap-1 md:flex">
          <NavLink className={navClass} to="/">Find trains</NavLink>
          <NavLink className={navClass} to="/bookings">My bookings</NavLink>
          <NavLink className={navClass} to="/assistant">Trip assistant</NavLink>
          {user?.role === 'ADMIN' && <NavLink className={navClass} to="/admin">Admin</NavLink>}
        </nav>
        <div className="flex items-center gap-3">
          <span className="hidden text-sm text-ink/65 sm:block">{user?.fullName || user?.email}</span>
          <button onClick={signOut} className="rounded-full border border-ink/15 px-3.5 py-2 text-xs font-bold hover:bg-white">Sign out</button>
        </div>
      </div>
    </header>
    <main className="mx-auto max-w-7xl px-4 pb-16 pt-8 md:px-8"><Outlet /></main>
    <footer className="mx-auto max-w-7xl px-4 pb-8 text-xs text-ink/45 md:px-8">Simulated train data · RailSync prototype</footer>
  </div>
}

function navClass({ isActive }: { isActive: boolean }) {
  return `rounded-full px-3.5 py-2 text-sm font-semibold transition ${isActive ? 'bg-white text-moss shadow-sm' : 'text-ink/60 hover:bg-white/70 hover:text-ink'}`
}
