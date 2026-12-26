import type { ReactNode } from 'react'

export function PageHeading({ eyebrow, title, detail, action }: { eyebrow?: string; title: string; detail?: string; action?: ReactNode }) {
  return <div className="mb-7 flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
    <div>{eyebrow && <div className="mb-2 text-xs font-extrabold uppercase tracking-[.18em] text-moss">{eyebrow}</div>}<h1 className="display text-3xl font-extrabold tracking-tight sm:text-4xl">{title}</h1>{detail && <p className="mt-2 max-w-2xl text-sm leading-6 text-ink/60">{detail}</p>}</div>{action}
  </div>
}

export function PrimaryButton({ children, ...props }: React.ButtonHTMLAttributes<HTMLButtonElement>) {
  return <button {...props} className={`inline-flex items-center justify-center rounded-xl bg-moss px-5 py-3 text-sm font-bold text-white shadow-sm transition hover:bg-ink disabled:cursor-not-allowed disabled:opacity-50 ${props.className || ''}`}>{children}</button>
}

export function ErrorNotice({ children }: { children: ReactNode }) {
  if (!children) return null
  return <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">{children}</div>
}

export function Loading({ label = 'Loading…' }: { label?: string }) {
  return <div className="flex items-center gap-3 py-12 text-sm text-ink/55"><span className="h-5 w-5 animate-spin rounded-full border-2 border-moss/20 border-t-moss" />{label}</div>
}

export function formatDuration(minutes: number) {
  return `${Math.floor(minutes / 60)}h ${minutes % 60}m`
}
