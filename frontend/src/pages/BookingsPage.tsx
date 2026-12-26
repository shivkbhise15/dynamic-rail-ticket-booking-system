import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api, type Booking } from '../api'
import { ErrorNotice, Loading, PageHeading } from '../components/Ui'

export function BookingsPage() {
  const [bookings, setBookings] = useState<Booking[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  useEffect(() => { api<Booking[]>('/bookings').then(setBookings).catch(reason => setError(reason.message)).finally(() => setLoading(false)) }, [])

  return <>
    <PageHeading eyebrow="Your trips" title="My bookings" detail="Track holds, payments, and confirmed simulated reservations." action={<Link to="/" className="rounded-xl bg-moss px-4 py-3 text-sm font-bold text-white">Find a train +</Link>} />
    {error && <ErrorNotice>{error}</ErrorNotice>}
    {loading ? <Loading label="Loading your bookings…"/> : bookings.length === 0 ? <div className="panel p-10 text-center"><h2 className="display text-xl font-extrabold">No bookings yet</h2><p className="mt-2 text-sm text-ink/55">Your selected trips will show up here.</p><Link className="mt-5 inline-block text-sm font-bold text-moss" to="/">Search trains →</Link></div> : <div className="space-y-3">{bookings.map(booking => <article key={booking.bookingId} className="panel grid gap-4 p-5 md:grid-cols-[1fr_auto] md:items-center"><div><div className="flex flex-wrap items-center gap-2"><h2 className="display font-extrabold">Booking {booking.bookingId.slice(0, 8).toUpperCase()}</h2><Status status={booking.status}/></div><p className="mt-2 text-sm text-ink/55">{booking.journeyDate} · stops {booking.fromStopOrder} → {booking.toStopOrder} · {booking.seats.length} passenger(s)</p><div className="mt-3 flex flex-wrap gap-2">{booking.seats.map(seat => <span key={seat.seatId} className="rounded-full bg-cream px-3 py-1.5 text-xs font-semibold">Seat {seat.seatNumber} · {seat.passengerName}</span>)}</div></div><Link to={`/booking/confirmation/${booking.bookingId}`} state={{ booking }} className="rounded-xl border border-ink/15 px-4 py-2.5 text-center text-sm font-bold hover:bg-cream">View booking</Link></article>)}</div>}
  </>
}

export function Status({ status }: { status: string }) {
  const tone = status === 'CONFIRMED' ? 'bg-emerald-100 text-emerald-800' : status === 'HELD' || status === 'PENDING_PAYMENT' ? 'bg-amber/20 text-amber-900' : status === 'PAYMENT_FAILED' || status === 'EXPIRED' ? 'bg-rose-100 text-rose-700' : 'bg-stone-100 text-stone-700'
  return <span className={`rounded-full px-2.5 py-1 text-[10px] font-extrabold uppercase tracking-wider ${tone}`}>{status.replace('_', ' ')}</span>
}
