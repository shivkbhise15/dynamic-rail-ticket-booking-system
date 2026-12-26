import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { api, type AssistantReply, type Train } from '../api'
import { ErrorNotice, PageHeading, PrimaryButton } from '../components/Ui'

const example = 'Travel from Hyderabad to Chennai tomorrow with two other passengers. Prefer lower berths and seats together.'

export function AssistantPage() {
  const navigate = useNavigate()
  const [message, setMessage] = useState(example)
  const [reply, setReply] = useState<AssistantReply | null>(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault(); setBusy(true); setError('')
    try { setReply(await api<AssistantReply>('/assistant/recommendations', { method: 'POST', body: JSON.stringify({ message }) })) }
    catch (reason) { setError(reason instanceof Error ? reason.message : 'Assistant request failed') }
    finally { setBusy(false) }
  }

  async function choose(trainId: string, date: string, travelClass: string) {
    const parsed = reply?.parsedRequest
    if (!parsed) return
    const query = new URLSearchParams({ origin: parsed.originCode, destination: parsed.destinationCode, date })
    const matches = await api<Train[]>(`/trains?${query}`)
    const train = matches.find(item => item.trainId === trainId)
    if (train) navigate(`/trains/${train.trainId}/seats`, { state: { train, date, preferredClass: travelClass } })
  }

  return <>
    <PageHeading eyebrow="RailSync assistant" title="Tell us how you want to travel" detail="The assistant searches real RailSync inventory and suggests options. It never places a hold or confirms a booking." />
    <div className="grid gap-5 xl:grid-cols-[.85fr_1.15fr]">
      <form onSubmit={submit} className="panel h-fit p-5 md:p-6"><label className="text-sm font-bold">Your travel request<textarea className="field mt-2 min-h-40 resize-y leading-6" value={message} onChange={event => setMessage(event.target.value)} maxLength={2000}/></label><div className="mt-3 text-xs text-ink/45">Include stations, date, passenger count, and berth preference.</div><ErrorNotice>{error}</ErrorNotice><PrimaryButton disabled={busy || !message.trim()} className="mt-4 w-full">{busy ? 'Finding options…' : 'Get recommendations'}</PrimaryButton><button type="button" onClick={() => setMessage(example)} className="mt-3 w-full text-xs font-bold text-moss">Use an example request</button></form>
      <section>
        {reply ? <><div className="panel p-5 md:p-6"><div className="flex items-center justify-between"><span className="rounded-full bg-mint px-3 py-1 text-[10px] font-extrabold uppercase tracking-wider text-moss">{reply.provider} provider</span>{reply.parsedRequest && <span className="text-xs text-ink/45">{reply.parsedRequest.originCode} → {reply.parsedRequest.destinationCode} · {reply.parsedRequest.journeyDate}</span>}</div><p className="mt-4 text-sm leading-6 text-ink/75">{reply.explanation}</p></div><div className="mt-4 space-y-3">{reply.recommendations.map((item, index) => <article key={`${item.trainId}-${item.travelClass}`} className="panel p-5"><div className="flex items-start justify-between gap-3"><div><span className="text-[10px] font-extrabold uppercase tracking-wider text-moss">Option {index + 1} · {item.travelClass.replace('_', ' ')}</span><h2 className="display mt-1 text-lg font-extrabold">{item.trainName}</h2><p className="mt-1 text-xs text-ink/50">{item.trainNumber} · {item.departureTime.slice(0, 5)} to {item.arrivalTime.slice(0, 5)} · {Math.floor(item.durationMinutes / 60)}h {item.durationMinutes % 60}m</p></div><span className="rounded-xl bg-cream px-3 py-2 text-xs font-bold">{item.seatSuggestions.length} seat(s)</span></div><div className="mt-3 flex flex-wrap gap-2">{item.seatSuggestions.map(seat => <span key={seat.seatId} className="rounded-full bg-mint/60 px-3 py-1.5 text-xs font-semibold">{seat.coachCode} · {seat.seatNumber} · {seat.berthType.toLowerCase().replace('_', ' ')}</span>)}</div><div className="mt-3 flex items-center justify-between gap-3"><p className="text-xs text-ink/50">{item.reason}</p><button onClick={() => void choose(item.trainId, reply.parsedRequest!.journeyDate, item.travelClass)} className="shrink-0 text-xs font-extrabold text-moss">Review seats →</button></div></article>)}</div></> : <div className="panel flex min-h-64 flex-col items-center justify-center p-8 text-center"><span className="grid h-12 w-12 place-items-center rounded-2xl bg-mint text-xl">✦</span><h2 className="display mt-4 text-lg font-extrabold">Recommendations will appear here</h2><p className="mt-2 max-w-sm text-sm leading-6 text-ink/50">Describe your route and preferences. We’ll search current seat inventory and explain the options.</p></div>}
      </section>
    </div>
  </>
}
