import { useEffect, useState } from 'react'
import { api, type AdminSummary } from '../api'
import { ErrorNotice, Loading, PageHeading } from '../components/Ui'
import { Status } from './BookingsPage'

export function AdminPage() {
  const [summary, setSummary] = useState<AdminSummary | null>(null)
  const [error, setError] = useState('')
  useEffect(() => { api<AdminSummary>('/admin/summary').then(setSummary).catch(reason => setError(reason.message)) }, [])
  return <>
    <PageHeading eyebrow="Operations" title="Admin dashboard" detail="Prototype booking, inventory, and payment overview." />
    {error && <ErrorNotice>{error}</ErrorNotice>}
    {!summary ? <Loading label="Loading operations summary…"/> : <><div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">{[['Passengers', summary.registeredUsers], ['Active trains', summary.trains], ['Physical seats', summary.seats], ['Payments', summary.payments], ['Bookings', summary.bookings], ['Held / pending', summary.heldBookings], ['Confirmed', summary.confirmedBookings]].map(([label, value]) => <div key={String(label)} className="panel p-5"><div className="text-xs font-bold uppercase tracking-wider text-ink/45">{label}</div><div className="display mt-2 text-3xl font-extrabold">{value}</div></div>)}</div><section className="panel mt-6 overflow-hidden"><div className="border-b border-ink/10 px-5 py-4"><h2 className="display font-extrabold">Recent bookings</h2></div><div className="overflow-x-auto"><table className="w-full min-w-[650px] text-left text-sm"><thead className="bg-cream text-[10px] uppercase tracking-wider text-ink/45"><tr><th className="px-5 py-3">Train</th><th className="px-5 py-3">Date</th><th className="px-5 py-3">Passenger</th><th className="px-5 py-3">Status</th><th className="px-5 py-3">Created</th></tr></thead><tbody>{summary.recentBookings.map((booking, index) => <tr key={`${booking.createdAt}-${index}`} className="border-t border-ink/5"><td className="px-5 py-3 font-bold">{booking.trainNumber}</td><td className="px-5 py-3">{booking.journeyDate}</td><td className="px-5 py-3">{booking.passengerEmail}</td><td className="px-5 py-3"><Status status={booking.status}/></td><td className="px-5 py-3 text-xs text-ink/55">{new Date(booking.createdAt).toLocaleString()}</td></tr>)}</tbody></table>{summary.recentBookings.length === 0 && <p className="p-6 text-sm text-ink/50">No bookings recorded yet.</p>}</div></section></>}
  </>
}
