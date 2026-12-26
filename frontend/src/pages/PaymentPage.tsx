import { useRef, useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { api, type Booking, type Payment } from '../api'
import { ErrorNotice, PageHeading, PrimaryButton } from '../components/Ui'

interface State { booking?: Booking }
const outcomes = [
  { value: 'SUCCESS', title: 'Approve payment', copy: 'Completes the simulated payment and confirms the booking.' },
  { value: 'PENDING', title: 'Leave pending', copy: 'Wait for a callback or send one below.' },
  { value: 'FAILURE', title: 'Decline payment', copy: 'Marks payment failed and releases the seats.' },
  { value: 'TIMEOUT', title: 'Simulate timeout', copy: 'Ends the attempt and releases the seats.' },
]

export function PaymentPage() {
  const { bookingId = '' } = useParams()
  const initial = useLocation().state as State | null
  const navigate = useNavigate()
  const [booking, setBooking] = useState<Booking | null>(initial?.booking || null)
  const [payment, setPayment] = useState<Payment | null>(null)
  const [outcome, setOutcome] = useState('SUCCESS')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const key = useRef(crypto.randomUUID())

  async function submit(event: FormEvent) {
    event.preventDefault(); setBusy(true); setError('')
    try {
      const result = await api<Payment>(`/bookings/${bookingId}/payments`, { method: 'POST', headers: { 'Idempotency-Key': key.current }, body: JSON.stringify({ outcome }) })
      setPayment(result)
      const fresh = await api<Booking>(`/bookings/${bookingId}`); setBooking(fresh)
      if (result.status === 'SUCCEEDED' || result.status === 'FAILED' || result.status === 'TIMED_OUT') navigate(`/booking/confirmation/${bookingId}`, { state: { booking: fresh, payment: result } })
    } catch (reason) { setError(reason instanceof Error ? reason.message : 'Payment simulation failed') }
    finally { setBusy(false) }
  }

  async function callback(status: 'SUCCEEDED' | 'FAILED') {
    if (!payment) return
    setBusy(true); setError('')
    try {
      const result = await api<Payment>(`/payments/${payment.paymentId}/callbacks`, { method: 'POST', body: JSON.stringify({ callbackKey: crypto.randomUUID(), status }) })
      const fresh = await api<Booking>(`/bookings/${bookingId}`)
      navigate(`/booking/confirmation/${bookingId}`, { state: { booking: fresh, payment: result } })
    } catch (reason) { setError(reason instanceof Error ? reason.message : 'Callback failed') }
    finally { setBusy(false) }
  }

  return <>
    <PageHeading eyebrow="Payment simulation" title="Review and pay" detail="No real payment method or railway account is involved." />
    <div className="grid gap-5 lg:grid-cols-[1fr_350px]">
      <section className="panel p-5 md:p-7">
        <ErrorNotice>{error}</ErrorNotice>
        {payment?.status === 'PENDING' ? <div className="mt-3"><div className="rounded-xl bg-amber/15 p-4 text-sm"><b>Payment is pending.</b><p className="mt-1 text-ink/60">The seats remain held for a short payment window. Send a simulated callback to finish.</p></div><div className="mt-5 flex flex-wrap gap-3"><PrimaryButton disabled={busy} onClick={() => void callback('SUCCEEDED')}>Send successful callback</PrimaryButton><button disabled={busy} onClick={() => void callback('FAILED')} className="rounded-xl border border-ink/15 px-4 py-3 text-sm font-bold">Send failed callback</button></div></div> : <form onSubmit={submit}>
          <h2 className="display mb-4 text-lg font-extrabold">Choose a simulated outcome</h2>
          <div className="space-y-2">{outcomes.map(item => <label key={item.value} className={`flex cursor-pointer gap-3 rounded-xl border p-4 transition ${outcome === item.value ? 'border-moss bg-mint/40' : 'border-ink/10 hover:bg-cream'}`}><input type="radio" name="outcome" value={item.value} checked={outcome === item.value} onChange={() => setOutcome(item.value)} className="mt-1 accent-moss"/><span><b className="text-sm">{item.title}</b><span className="mt-1 block text-xs leading-5 text-ink/55">{item.copy}</span></span></label>)}</div>
          <PrimaryButton disabled={busy} className="mt-5 w-full">{busy ? 'Processing…' : outcome === 'SUCCESS' ? 'Pay ₹' + (booking?.seats.length ? booking.seats.length * 100 : 100) : 'Run simulation'}</PrimaryButton>
        </form>}
        <Link to="/" className="mt-4 block text-center text-xs font-semibold text-ink/50 hover:text-moss">Cancel and return to search</Link>
      </section>
      <aside className="panel h-fit p-5"><div className="text-xs font-extrabold uppercase tracking-[.18em] text-moss">Payment summary</div><div className="mt-4 flex justify-between text-sm"><span className="text-ink/55">Booking reference</span><b>{bookingId.slice(0, 8).toUpperCase()}</b></div><div className="mt-3 flex justify-between text-sm"><span className="text-ink/55">Passengers</span><b>{booking?.seats.length ?? '—'}</b></div><div className="mt-4 border-t border-ink/10 pt-4"><div className="flex justify-between text-sm"><span>Total</span><b>₹{(booking?.seats.length ?? 1) * 100}</b></div></div></aside>
    </div>
  </>
}
