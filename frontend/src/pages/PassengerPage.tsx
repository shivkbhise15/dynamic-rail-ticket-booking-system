import { useRef, useState, type FormEvent } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { api, type Booking, type Seat, type Train } from '../api'
import { ErrorNotice, PageHeading, PrimaryButton } from '../components/Ui'

interface State { train: Train; date: string; seats: Seat[] }

export function PassengerPage() {
  const state = useLocation().state as State | null
  const navigate = useNavigate()
  const [names, setNames] = useState<string[]>(() => state?.seats.map(() => '') || [])
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const key = useRef(crypto.randomUUID())

  if (!state?.train || !state.seats?.length) return <div className="panel p-8"><p>Seat selection expired.</p><PrimaryButton className="mt-4" onClick={() => navigate('/')}>Search trains</PrimaryButton></div>
  const { train, date, seats } = state

  async function submit(event: FormEvent) {
    event.preventDefault(); setBusy(true); setError('')
    try {
      const booking = await api<Booking>('/bookings/holds', {
        method: 'POST', headers: { 'Idempotency-Key': key.current },
        body: JSON.stringify({ trainId: train.trainId, journeyDate: date, fromStopOrder: train.originStopOrder, toStopOrder: train.destinationStopOrder, passengers: seats.map((seat, index) => ({ fullName: names[index].trim(), seatId: seat.seatId })) }),
      })
      navigate(`/booking/payment/${booking.bookingId}`, { state: { booking } })
    } catch (reason) { setError(reason instanceof Error ? reason.message : 'Could not hold those seats') }
    finally { setBusy(false) }
  }

  return <>
    <PageHeading eyebrow="Passenger details" title="Who is travelling?" detail={`${train.trainNumber} · ${train.originCode} to ${train.destinationCode} · ${date}`} />
    <div className="grid gap-5 lg:grid-cols-[1fr_330px]">
      <form onSubmit={submit} className="panel p-5 md:p-7">
        <ErrorNotice>{error}</ErrorNotice>
        <div className="mt-1 space-y-4">{seats.map((seat, index) => <label key={seat.seatId} className="block"><span className="mb-1.5 flex items-center justify-between text-sm font-bold"><span>Passenger {index + 1}</span><span className="text-xs font-semibold text-moss">Seat {seat.seatNumber} · {seat.berthType.replace('_', ' ').toLowerCase()}</span></span><input className="field" value={names[index]} onChange={event => setNames(current => current.map((name, i) => i === index ? event.target.value : name))} placeholder="Full name as on ID" required maxLength={160} /></label>)}</div>
        <div className="mt-6 rounded-xl bg-mint/55 p-4 text-xs leading-5 text-ink/65">Seats are held for a short time after you continue. Payment here is simulated and does not charge money.</div>
        <PrimaryButton disabled={busy || names.some(name => !name.trim())} className="mt-5 w-full">{busy ? 'Holding seats…' : 'Hold seats & continue'}</PrimaryButton>
      </form>
      <div className="panel h-fit p-5"><div className="text-xs font-extrabold uppercase tracking-[.18em] text-moss">Journey</div><h2 className="display mt-2 text-lg font-extrabold">{train.trainName}</h2><p className="mt-1 text-xs text-ink/50">{train.originName} → {train.destinationName}</p><div className="mt-5 space-y-2">{seats.map(seat => <div key={seat.seatId} className="flex justify-between rounded-xl bg-cream px-3 py-2.5 text-xs"><span className="font-bold">Coach {seat.seatNumber}</span><span className="text-ink/55">{seat.berthType.replace('_', ' ')}</span></div>)}</div><div className="mt-5 border-t border-ink/10 pt-4"><div className="flex justify-between text-sm"><span className="text-ink/55">Simulated fare</span><strong>₹{seats.length * 100}</strong></div><p className="mt-1 text-[10px] text-ink/40">₹100 per passenger in this prototype</p></div></div>
    </div>
  </>
}
