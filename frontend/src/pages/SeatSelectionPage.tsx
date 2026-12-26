import { useCallback, useEffect, useMemo, useState } from 'react'
import { useLocation, useNavigate, useParams } from 'react-router-dom'
import { API_BASE, api, type Coach, type RouteStop, type Seat, type Train } from '../api'
import { ErrorNotice, PageHeading, PrimaryButton } from '../components/Ui'

interface PageState { train: Train; date: string; preferredClass?: string }

export function SeatSelectionPage() {
  const { trainId = '' } = useParams()
  const location = useLocation()
  const navigate = useNavigate()
  const state = location.state as PageState | null
  const train = state?.train
  const date = state?.date || train?.journeyDate || ''
  const [route, setRoute] = useState<RouteStop[]>([])
  const [classes, setClasses] = useState<string[]>(train?.travelClasses || [])
  const [travelClass, setTravelClass] = useState(state?.preferredClass || (classes.includes('SLEEPER') ? 'SLEEPER' : classes[0] || ''))
  const [coaches, setCoaches] = useState<Coach[]>([])
  const [selected, setSelected] = useState<Seat[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const fromOrder = train?.originStopOrder ?? 0
  const toOrder = train?.destinationStopOrder ?? 0

  const refresh = useCallback(async () => {
    if (!train || !date || !travelClass) return
    try {
      const query = new URLSearchParams({ date, fromStopOrder: String(fromOrder), toStopOrder: String(toOrder), travelClass })
      setCoaches(await api<Coach[]>(`/trains/${trainId}/coaches?${query}`))
      setError('')
    } catch (reason) { setError(reason instanceof Error ? reason.message : 'Seat inventory unavailable') }
    finally { setLoading(false) }
  }, [date, fromOrder, toOrder, train, trainId, travelClass])

  useEffect(() => {
    if (!train) return
    setClasses(train.travelClasses)
    if (!travelClass) setTravelClass(train.travelClasses.includes('SLEEPER') ? 'SLEEPER' : train.travelClasses[0] || '')
    api<RouteStop[]>(`/trains/${train.trainId}/route`).then(setRoute).catch(() => setRoute([]))
  }, [train])

  useEffect(() => { void refresh() }, [refresh])

  useEffect(() => {
    if (!train || !date) return
    const query = new URLSearchParams({ date, fromStopOrder: String(fromOrder), toStopOrder: String(toOrder) })
    const stream = new EventSource(`${API_BASE}/trains/${trainId}/availability/stream?${query}`)
    stream.addEventListener('seat-availability-changed', () => { void refresh() })
    return () => stream.close()
  }, [date, fromOrder, refresh, toOrder, train, trainId])

  const selectedCount = selected.length
  const chosenRoute = useMemo(() => route.filter(stop => stop.stopOrder >= fromOrder && stop.stopOrder <= toOrder), [route, fromOrder, toOrder])

  if (!train) return <div className="panel p-8"><p className="text-sm">Journey details expired. Search again to choose seats.</p><PrimaryButton className="mt-4" onClick={() => navigate('/')}>Back to search</PrimaryButton></div>

  function toggle(seat: Seat) {
    if (seat.status !== 'AVAILABLE') return
    setSelected(current => current.some(item => item.seatId === seat.seatId)
      ? current.filter(item => item.seatId !== seat.seatId)
      : current.length < 6 ? [...current, seat] : current)
  }

  return <>
    <PageHeading eyebrow="Choose your place" title="Select seats & berths" detail={`${train.trainNumber} · ${train.originName} to ${train.destinationName} · ${date}`} action={<div className="rounded-xl bg-white px-4 py-3 text-sm font-bold">{selectedCount} / 6 selected</div>} />
    <div className="panel mb-6 flex flex-wrap items-center gap-2 p-4">
      {chosenRoute.map((stop, index) => <div key={stop.stopOrder} className="flex items-center gap-2 text-xs"><span className="grid h-7 w-7 place-items-center rounded-full bg-mint font-bold text-moss">{stop.stopOrder + 1}</span><span className="font-semibold">{stop.stationCode}</span>{index < chosenRoute.length - 1 && <span className="mx-2 h-px w-8 bg-ink/20"/>}</div>)}
      <span className="ml-auto hidden text-xs text-ink/40 sm:block">Choose seats for this journey segment</span>
    </div>
    <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
      <div className="flex gap-2">{classes.map(item => <button key={item} onClick={() => { setTravelClass(item); setSelected([]) }} className={`rounded-full px-4 py-2 text-xs font-bold ${item === travelClass ? 'bg-moss text-white' : 'bg-white text-ink/60 hover:text-ink'}`}>{item.replace('_', ' ')}</button>)}</div>
      <div className="flex flex-wrap gap-3 text-[11px] font-semibold text-ink/55"><Legend status="available">Available</Legend><Legend status="selected">Selected</Legend><Legend status="held">Held</Legend><Legend status="booked">Booked</Legend></div>
    </div>
    {error && <ErrorNotice>{error}</ErrorNotice>}
    {loading && <div className="py-12 text-center text-sm text-ink/50">Loading coach layouts…</div>}
    {!loading && coaches.length === 0 && !error && <div className="panel p-8 text-sm text-ink/55">No coaches are configured for this class.</div>}
    <div className="grid gap-5 xl:grid-cols-[1fr_320px]">
      <div className="space-y-4">{coaches.map(coach => <section key={coach.coachId} className="panel overflow-hidden">
        <div className="flex items-center justify-between border-b border-ink/5 bg-white/70 px-5 py-4"><div><h2 className="display font-extrabold">Coach {coach.coachCode}</h2><p className="mt-0.5 text-xs text-ink/45">{coach.travelClass.replace('_', ' ')} · {coach.seats.length} berths</p></div><span className="rounded-full bg-cream px-3 py-1 text-[10px] font-bold uppercase tracking-wider text-ink/50">Loco →</span></div>
        <div className="overflow-x-auto p-5"><div className="min-w-max rounded-[2rem] border-2 border-ink/10 bg-[#fbfcf9] p-5"><div className="grid auto-rows-min grid-cols-4 gap-x-5 gap-y-3">{coach.seats.map(seat => <SeatButton key={seat.seatId} seat={seat} selected={selected.some(item => item.seatId === seat.seatId)} onClick={() => toggle(seat)} />)}</div><div className="mt-5 border-t border-dashed border-ink/15 pt-3 text-center text-[10px] font-semibold uppercase tracking-[.2em] text-ink/35">Aisle · windows along coach walls</div></div></div>
      </section>)}</div>
      <aside className="panel h-fit p-5 xl:sticky xl:top-24">
        <div className="text-xs font-extrabold uppercase tracking-[.18em] text-moss">Your selection</div>
        <h2 className="display mt-2 text-xl font-extrabold">{selectedCount ? `${selectedCount} berth${selectedCount > 1 ? 's' : ''}` : 'Pick a seat'}</h2>
        <div className="my-4 space-y-2">{selected.map(seat => <div key={seat.seatId} className="flex items-center justify-between rounded-xl bg-cream px-3 py-2.5 text-xs"><span className="font-bold">Seat {seat.seatNumber}</span><span className="text-ink/55">{seat.berthType.replace('_', ' ').toLowerCase()}</span></div>)}{!selectedCount && <p className="text-sm leading-6 text-ink/50">Select available berths from a coach layout. Up to six seats per hold.</p>}</div>
        <PrimaryButton disabled={!selectedCount} className="w-full" onClick={() => navigate('/booking/passengers', { state: { train, date, seats: selected } })}>Add passengers <span className="ml-2">→</span></PrimaryButton>
        <p className="mt-3 text-center text-[11px] text-ink/40">Inventory updates live when another hold changes this segment.</p>
      </aside>
    </div>
  </>
}

function Legend({ status, children }: { status: string; children: string }) {
  return <span className="flex items-center gap-1.5"><i className={`h-2.5 w-2.5 rounded-full ${status === 'available' ? 'bg-[#9bcba6]' : status === 'selected' ? 'bg-moss' : status === 'held' ? 'bg-amber' : 'bg-stone-300'}`} />{children}</span>
}

function SeatButton({ seat, selected, onClick }: { seat: Seat; selected: boolean; onClick: () => void }) {
  const state = selected ? 'selected' : seat.status.toLowerCase()
  const symbol = seat.berthType === 'SIDE_LOWER' ? 'SL' : seat.berthType === 'SIDE_UPPER' ? 'SU' : seat.berthType === 'CHAIR' ? 'S' : seat.berthType.slice(0, 1)
  return <button title={`${seat.seatNumber} · ${seat.berthType.replace('_', ' ')} · ${seat.status}`} aria-label={`Seat ${seat.seatNumber}, ${seat.berthType}, ${selected ? 'selected' : seat.status.toLowerCase()}`} aria-pressed={selected} disabled={seat.status !== 'AVAILABLE'} onClick={onClick} className={`seat ${state}`}><span>{seat.seatNumber}</span><span className="text-[9px] opacity-70">{symbol}</span></button>
}
