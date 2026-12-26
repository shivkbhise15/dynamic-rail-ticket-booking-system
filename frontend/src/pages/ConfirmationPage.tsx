import { useEffect, useState } from 'react'
import { Link, useLocation, useParams } from 'react-router-dom'
import { api, type Booking, type Payment } from '../api'
import { Status } from './BookingsPage'
import { ErrorNotice, Loading } from '../components/Ui'

interface State { booking?: Booking; payment?: Payment }

export function ConfirmationPage() {
  const { bookingId = '' } = useParams()
  const initial = useLocation().state as State | null
  const [booking, setBooking] = useState<Booking | null>(initial?.booking || null)
  const payment: Payment | null = initial?.payment || null
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(!initial?.booking)
  useEffect(() => {
    if (initial?.booking) return
    api<Booking>(`/bookings/${bookingId}`).then(setBooking).catch(reason => setError(reason.message)).finally(() => setLoading(false))
  }, [bookingId, initial?.booking])
  if (loading) return <Loading label="Loading booking…"/>
  if (error || !booking) return <ErrorNotice>{error || 'Booking not found'}</ErrorNotice>
  const success = booking.status === 'CONFIRMED'
  return <div className="mx-auto max-w-3xl">
    <section className="panel overflow-hidden">
      <div className={`${success ? 'bg-moss' : 'bg-ink'} p-7 text-white md:p-10`}><div className="grid h-12 w-12 place-items-center rounded-2xl bg-white/15 text-xl">{success ? '✓' : '•'}</div><div className="mt-5 text-xs font-extrabold uppercase tracking-[.18em] text-white/60">{success ? 'Journey booked' : 'Booking update'}</div><h1 className="display mt-2 text-3xl font-extrabold">{success ? 'You’re all set.' : `Booking ${booking.status.toLowerCase().replace('_', ' ')}`}</h1><p className="mt-2 text-sm text-white/70">Reference {booking.bookingId.toUpperCase()}</p></div>
      <div className="p-6 md:p-9"><div className="flex flex-wrap items-center justify-between gap-3"><h2 className="display text-lg font-extrabold">Booking details</h2><Status status={booking.status}/></div><div className="mt-5 grid gap-4 rounded-2xl bg-cream p-5 sm:grid-cols-3"><div><div className="text-[10px] font-bold uppercase tracking-wider text-ink/40">Journey date</div><div className="mt-1 text-sm font-bold">{booking.journeyDate}</div></div><div><div className="text-[10px] font-bold uppercase tracking-wider text-ink/40">Stop interval</div><div className="mt-1 text-sm font-bold">{booking.fromStopOrder} → {booking.toStopOrder}</div></div><div><div className="text-[10px] font-bold uppercase tracking-wider text-ink/40">Payment</div><div className="mt-1 text-sm font-bold">{payment?.status || (success ? 'SUCCEEDED' : booking.status)}</div></div></div><div className="mt-5 space-y-2">{booking.seats.map(seat => <div key={seat.seatId} className="flex items-center justify-between rounded-xl border border-ink/10 p-3 text-sm"><span><b>{seat.passengerName}</b><span className="ml-2 text-ink/45">Seat {seat.seatNumber}</span></span><Status status={seat.state}/></div>)}</div><div className="mt-7 flex flex-wrap gap-3"><Link to="/bookings" className="rounded-xl bg-moss px-5 py-3 text-sm font-bold text-white">My bookings</Link><Link to="/" className="rounded-xl border border-ink/15 px-5 py-3 text-sm font-bold">Find another train</Link></div></div>
    </section>
  </div>
}
