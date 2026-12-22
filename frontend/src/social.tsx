import { useEffect, useState, type FormEvent, type ReactNode } from 'react'
import { NavLink, Navigate, useNavigate } from 'react-router-dom'
import { api, session, message } from './api'
import Feed from './feed'

function Shell({ children }: { children: ReactNode }) {
  const go = useNavigate()
  const [ok, setOk] = useState<boolean>()
  useEffect(() => { session.then(() => api.get('/users/me')).then(() => setOk(true)).catch(() => setOk(false)) }, [])
  if (ok === undefined) return <p className="p-6">Loading…</p>
  if (!ok) return <Navigate to="/login" />
  return <main className="mx-auto max-w-xl space-y-4 p-4">
    <nav className="flex gap-4 font-semibold text-brand">
      <NavLink to="/home">Home</NavLink>
      <NavLink to="/discover">Discover</NavLink>
      <NavLink to="/profile">My profile</NavLink>
      <button className="ml-auto text-muted" onClick={async () => { await api.post('/auth/logout'); location.href = '/'; go('/') }}>Log out</button>
    </nav>
    {children}
  </main>
}

type Person = { id: string; name: string; username: string; department: string | null; college: string }

function People() {
  const [people, setPeople] = useState<Person[]>()
  const [error, setError] = useState('')
  const load = () => api.get('/recommendations').then(r => setPeople(r.data)).catch(e => setError(message(e)))
  useEffect(() => { load() }, [])
  // reloading the first page after each action brings in the next people without skipping any
  const act = (path: string) => api.post(path).then(load).catch(e => setError(message(e)))
  return <>
    <h1 className="text-2xl font-bold">People you may know</h1>
    {error && <p role="alert" className="text-red-600">{error}</p>}
    {!people && !error && <p>Loading…</p>}
    {people?.length === 0 && <p className="text-muted">No suggestions yet. Ask classmates to join and complete their profiles.</p>}
    {people?.map(p => <article key={p.id} className="flex items-center gap-3 rounded-2xl border border-line bg-white p-4">
      <div className="grid size-12 shrink-0 place-items-center rounded-full bg-soft text-xl font-bold text-brand">{p.name[0]}</div>
      <div className="min-w-0 flex-1"><b>{p.name}</b><p className="truncate text-sm text-muted">@{p.username}, {p.department || p.college}</p></div>
      <button className="rounded-lg bg-brand px-3 py-1.5 text-white" onClick={() => act(`/users/${p.id}/follow`)}>Follow</button>
      <button className="text-sm text-muted" onClick={() => act(`/recommendations/${p.id}/dismiss`)}>Dismiss</button>
    </article>)}
  </>
}

function ProfileForm() {
  const [me, setMe] = useState<any>()
  const [status, setStatus] = useState('')
  const load = () => api.get('/users/me').then(r => setMe(r.data)).catch(e => setStatus(message(e)))
  useEffect(() => { load() }, [])
  async function save(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const data = new FormData(e.currentTarget)
    const body = { ...Object.fromEntries(data), semester: Number(data.get('semester')) || null, discoverable: data.has('discoverable') }
    try { await api.put('/users/me', body); setStatus('Profile saved') } catch (err) { setStatus(message(err)) }
  }
  if (!me) return <p>{status || 'Loading…'}</p>
  return <form onSubmit={save} className="space-y-3">
    <h1 className="text-2xl font-bold">{me.name}</h1>
    <p className="text-muted">{me.college}. Followers: {me.followers}. Following: {me.following}.</p>
    <input name="username" placeholder="Username" defaultValue={me.username ?? ''} pattern="[a-z0-9_]{3,20}" title="3-20 lowercase letters, digits or _" required />
    <input name="department" placeholder="Department, e.g. CSE" maxLength={60} defaultValue={me.department ?? ''} />
    <input name="semester" type="number" min={1} max={10} placeholder="Semester" defaultValue={me.semester ?? ''} />
    <input name="interests" placeholder="Interests, separated by commas" maxLength={200} defaultValue={me.interests ?? ''} />
    <input name="bio" placeholder="Short bio" maxLength={300} defaultValue={me.bio ?? ''} />
    <label className="flex gap-2"><input className="!w-auto" type="checkbox" name="discoverable" defaultChecked={me.discoverable} /> Show me in suggestions</label>
    {status && <p role="status">{status}</p>}
    <button className="btn">Save profile</button>
  </form>
}

export const Home = () => <Shell><Feed /></Shell>
export const Discover = () => <Shell><People /></Shell>
export const MyProfile = () => <Shell><ProfileForm /></Shell>
