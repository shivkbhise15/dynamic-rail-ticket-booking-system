import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { api, type Train } from '../api'
import { ErrorNotice, formatDuration, PageHeading, PrimaryButton } from '../components/Ui'

const today = new Date()
const dateValue = (date: Date) => `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`

export function SearchPage() {
  const navigate = useNavigate()
  const [origin, setOrigin] = useState('HYB')
  const [destination, setDestination] = useState('MAS')
  const [date, setDate] = useState(dateValue(new Date(today.getFullYear(), today.getMonth(), today.getDate() + 1)))
  const [trains, setTrains] = useState<Train[]>([])
  const [searched, setSearched] = useState(false)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')

  async function search(event?: FormEvent) {
    event?.preventDefault(); setError(''); setLoading(true); setSearched(true)
    try {
      const query = new URLSearchParams({ origin: origin.trim().toUpperCase(), destination: destination.trim().toUpperCase(), date })
      setTrains(await api<Train[]>(`/trains?${query}`))
    } catch (reason) { setError(reason instanceof Error ? reason.message : 'Search failed') }
    finally { setLoading(false) }
  }

  return <>
    <PageHeading eyebrow="Plan the way there" title="Find your next train" detail="Choose a route and date to explore live seat inventory across simulated services." />
    <form onSubmit={search} className="panel grid gap-3 p-4 md:grid-cols-[1fr_1fr_1fr_auto] md:items-end md:p-5">
      <label className="text-xs font-bold uppercase tracking-wider text-ink/50">From station code<input className="field mt-1.5 text-sm font-semibold normal-case tracking-normal" value={origin} onChange={event => setOrigin(event.target.value)} placeholder="HYB" maxLength={10} required /></label>
      <label className="text-xs font-bold uppercase tracking-wider text-ink/50">To station code<input className="field mt-1.5 text-sm font-semibold normal-case tracking-normal" value={destination} onChange={event => setDestination(event.target.value)} placeholder="MAS" maxLength={10} required /></label>
      <label className="text-xs font-bold uppercase tracking-wider text-ink/50">Journey date<input className="field mt-1.5 text-sm font-semibold normal-case tracking-normal" type="date" value={date} min={dateValue(today)} onChange={event => setDate(event.target.value)} required /></label>
      <PrimaryButton disabled={loading} className="h-[46px] min-w-32">{loading ? 'Searching…' : 'Search trains'}</PrimaryButton>
    </form>
    <div className="mt-4 flex flex-wrap gap-2 text-xs text-ink/55"><span className="rounded-full bg-white px-3 py-1.5">HYB · Hyderabad</span><span className="rounded-full bg-white px-3 py-1.5">MAS · Chennai</span><span className="rounded-full bg-white px-3 py-1.5">BZA · Vijayawada</span><span className="rounded-full bg-white px-3 py-1.5">GNT · Guntur</span></div>
    {error && <div className="mt-6"><ErrorNotice>{error}</ErrorNotice></div>}
    {loading && <div className="py-12 text-center text-sm text-ink/50">Finding simulated services…</div>}
    {!loading && searched && trains.length === 0 && !error && <div className="panel mt-8 p-8 text-center"><h2 className="display text-xl font-bold">No services found</h2><p className="mt-2 text-sm text-ink/55">Try another station pair or date.</p></div>}
    {!loading && trains.length > 0 && <div className="mt-8">
      <div className="mb-4 flex items-center justify-between"><h2 className="display text-xl font-extrabold">{trains.length} services</h2><span className="text-xs text-ink/45">Times are local</span></div>
      <div className="space-y-3">{trains.map(train => <article key={`${train.trainId}-${train.originStopOrder}-${train.destinationStopOrder}`} className="panel grid gap-5 p-5 md:grid-cols-[1fr_1.5fr_auto] md:items-center md:p-6">
        <div><div className="text-xs font-bold text-moss">{train.trainNumber} · SIMULATED</div><h3 className="mt-1 text-base font-extrabold">{train.trainName}</h3><div className="mt-1 text-xs text-ink/50">{train.travelClasses.join(' · ')}</div></div>
        <div className="flex items-center gap-4"><div><div className="display text-xl font-extrabold">{train.departureTime.slice(0, 5)}</div><div className="mt-1 text-xs font-semibold">{train.originCode}</div></div><div className="min-w-20 flex-1"><div className="text-center text-[11px] font-semibold text-ink/45">{formatDuration(train.journeyDurationMinutes)}</div><div className="relative mt-2 h-px bg-ink/20"><span className="absolute -top-1 left-0 h-2 w-2 rounded-full bg-moss"/><span className="absolute -top-1 right-0 h-2 w-2 rounded-full bg-amber"/></div><div className="mt-2 text-center text-[10px] text-ink/40">{train.destinationStopOrder - train.originStopOrder} stops</div></div><div><div className="display text-xl font-extrabold">{train.arrivalTime.slice(0, 5)}</div><div className="mt-1 text-xs font-semibold">{train.destinationCode}</div></div></div>
        <PrimaryButton onClick={() => navigate(`/trains/${train.trainId}/seats`, { state: { train, date } })}>Choose seats <span className="ml-2">→</span></PrimaryButton>
      </article>)}</div>
    </div>}
  </>
}
