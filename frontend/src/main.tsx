import { useState, type FormEvent } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Routes, Route, Link, useNavigate } from 'react-router-dom'
import { api, signIn, message } from './api'
import { Home, Discover, MyProfile, Messages } from './social'
import './index.css'

function Landing() {
  return <main className="mx-auto grid min-h-screen max-w-5xl items-center gap-10 p-6 md:grid-cols-2">
    <section className="space-y-5">
      <p className="text-2xl font-bold text-brand">BuzzUp</p>
      <h1 className="text-5xl font-bold leading-tight">Your Campus. Your People. Your Buzz.</h1>
      <p className="text-muted">Join with your college email and find people from your own campus.</p>
      <Link className="btn" to="/register">Create account</Link>
      <Link className="block text-center text-brand" to="/login">Log in</Link>
    </section>
    <figure className="mx-auto w-72 rotate-3 rounded-3xl border border-line bg-white p-6 shadow-xl">
      <div className="mx-auto mb-6 h-3 w-16 rounded-full bg-soft" />
      <div className="grid h-40 place-items-center rounded-2xl bg-soft text-6xl font-bold text-brand">You</div>
      <figcaption className="mt-4"><b>Your campus ID, online</b><br /><span className="text-muted">Verified by college email</span></figcaption>
    </figure>
  </main>
}

function Auth({ mode }: { mode: 'register' | 'login' }) {
  const go = useNavigate()
  const [id, setId] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  async function run(task: () => Promise<void>) {
    setBusy(true); setError('')
    try { await task() } catch (e) { setError(message(e)) } finally { setBusy(false) }
  }
  function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const f = Object.fromEntries(new FormData(e.currentTarget)) as Record<string, string>
    run(async () => {
      if (mode === 'register' && !id) {
        if (f.password !== f.confirm) { setError('Passwords do not match'); return }
        setId((await api.post('/auth/register', f)).data.id)
      } else {
        const r = id ? await api.post('/auth/verify-otp', { id, code: f.code }) : await api.post('/auth/login', f)
        signIn(r.data.accessToken); go(id ? '/profile' : '/home')
      }
    })
  }
  return <main className="grid min-h-screen place-items-center p-4">
    <form key={id} onSubmit={submit} className="w-full max-w-sm space-y-3 rounded-3xl border border-line bg-white p-6">
      <h1 className="text-2xl font-bold">{id ? 'Enter your code' : mode === 'login' ? 'Log in' : 'Create account'}</h1>
      {id ? <input name="code" aria-label="6-digit code" placeholder="6-digit code" inputMode="numeric" autoComplete="one-time-code" pattern="\d{6}" required />
        : <>
          {mode === 'register' && <input name="fullName" placeholder="Full name" required />}
          <input name="email" type="email" placeholder="College email" required />
          <input name="password" type="password" placeholder="Password" minLength={8} maxLength={72} required />
          {mode === 'register' && <input name="confirm" type="password" placeholder="Confirm password" required />}
        </>}
      {error && <p role="alert" className="text-red-600">{error}</p>}
      <button className="btn" disabled={busy}>{busy ? 'Please wait…' : id ? 'Verify email' : mode === 'login' ? 'Log in' : 'Send code'}</button>
      {id && <button type="button" className="w-full text-brand" onClick={() => run(async () => { await api.post('/auth/resend-otp', { id }) })}>Resend code</button>}
      <Link className="block text-center text-muted" to={mode === 'login' ? '/register' : '/login'}>{mode === 'login' ? 'Create account' : 'I have an account'}</Link>
    </form>
  </main>
}

createRoot(document.getElementById('root')!).render(<BrowserRouter><Routes>
  <Route path="/" element={<Landing />} />
  <Route path="/register" element={<Auth key="r" mode="register" />} />
  <Route path="/login" element={<Auth key="l" mode="login" />} />
  <Route path="/home" element={<Home />} />
  <Route path="/discover" element={<Discover />} />
  <Route path="/messages" element={<Messages />} />
  <Route path="/profile" element={<MyProfile />} />
</Routes></BrowserRouter>)
