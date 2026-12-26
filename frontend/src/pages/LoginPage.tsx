import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../auth'
import { ErrorNotice, PrimaryButton } from '../components/Ui'

export function LoginPage() {
  const { signIn, signUp } = useAuth()
  const navigate = useNavigate()
  const [registering, setRegistering] = useState(false)
  const [email, setEmail] = useState('demo@railsync.local')
  const [password, setPassword] = useState('railsync-demo')
  const [fullName, setFullName] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault(); setError(''); setBusy(true)
    try {
      if (registering) await signUp(email, password, fullName)
      else await signIn(email, password)
      navigate('/', { replace: true })
    } catch (reason) { setError(reason instanceof Error ? reason.message : 'Could not sign in') }
    finally { setBusy(false) }
  }

  return <div className="grid min-h-screen bg-cream lg:grid-cols-[1.1fr_.9fr]">
    <section className="relative hidden overflow-hidden bg-moss p-12 text-white lg:flex lg:flex-col lg:justify-between">
      <div className="absolute -right-24 top-24 h-[32rem] w-[32rem] rounded-full border border-white/15" />
      <div className="absolute -right-8 top-40 h-[24rem] w-[24rem] rounded-full border border-white/15" />
      <div className="relative flex items-center gap-3 font-extrabold"><span className="grid h-10 w-10 place-items-center rounded-xl bg-white text-moss">R</span><span className="display text-xl">RailSync</span></div>
      <div className="relative max-w-xl pb-12"><p className="mb-5 text-xs font-bold uppercase tracking-[.22em] text-mint/80">A seat for every story</p><h1 className="display text-5xl font-extrabold leading-[1.08]">The journey starts with a better plan.</h1><p className="mt-6 max-w-md text-base leading-7 text-white/70">Explore simulated routes, choose a berth that fits, and keep your booking moving with confidence.</p><div className="mt-10 flex gap-2"><span className="h-1.5 w-10 rounded-full bg-amber"/><span className="h-1.5 w-5 rounded-full bg-white/30"/><span className="h-1.5 w-5 rounded-full bg-white/30"/></div></div>
      <p className="relative text-xs text-white/45">Prototype environment · No real railway reservations</p>
    </section>
    <section className="flex items-center justify-center px-5 py-12">
      <form onSubmit={submit} className="w-full max-w-md">
        <div className="mb-10 flex items-center gap-3 font-extrabold text-ink lg:hidden"><span className="grid h-10 w-10 place-items-center rounded-xl bg-moss text-white">R</span><span className="display text-xl">RailSync</span></div>
        <div className="mb-2 text-xs font-extrabold uppercase tracking-[.18em] text-moss">Welcome aboard</div>
        <h2 className="display text-3xl font-extrabold">{registering ? 'Create your account' : 'Sign in to RailSync'}</h2>
        <p className="mt-2 mb-7 text-sm text-ink/55">{registering ? 'Your trips and passenger details, together.' : 'Pick up where your next journey begins.'}</p>
        <ErrorNotice>{error}</ErrorNotice>
        <div className="mt-5 space-y-4">
          {registering && <label className="block text-sm font-semibold">Full name<input className="field mt-1.5" value={fullName} onChange={event => setFullName(event.target.value)} autoComplete="name" required /></label>}
          <label className="block text-sm font-semibold">Email<input className="field mt-1.5" type="email" value={email} onChange={event => setEmail(event.target.value)} autoComplete="email" required /></label>
          <label className="block text-sm font-semibold">Password<input className="field mt-1.5" type="password" value={password} onChange={event => setPassword(event.target.value)} autoComplete={registering ? 'new-password' : 'current-password'} required minLength={registering ? 12 : 1} /></label>
          {registering && <p className="-mt-2 text-xs text-ink/50">Use at least 12 characters.</p>}
          <PrimaryButton disabled={busy} className="w-full">{busy ? 'Please wait…' : registering ? 'Create account' : 'Sign in'}</PrimaryButton>
        </div>
        <button type="button" onClick={() => { setRegistering(!registering); setError('') }} className="mt-5 w-full text-sm font-semibold text-moss hover:underline">{registering ? 'Already have an account? Sign in' : 'New to RailSync? Create an account'}</button>
        {!registering && <div className="mt-7 rounded-xl border border-moss/10 bg-mint/50 p-4 text-xs leading-5 text-ink/65"><b className="text-ink">Demo login</b><br />demo@railsync.local · railsync-demo</div>}
      </form>
    </section>
  </div>
}
