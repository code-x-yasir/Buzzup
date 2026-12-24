import { useEffect, useState, type FormEvent, type ReactNode } from 'react'
import { NavLink, Navigate, useNavigate } from 'react-router-dom'
import { api, session, message } from './api'
import Feed from './feed'
import { House, Compass, MessageCircle, User, LogOut } from 'lucide-react'
import Chat from './chat'
import Avatar from './avatar'

function Shell({ children }: { children: ReactNode }) {
  const go = useNavigate()
  const [ok, setOk] = useState<boolean>()
  useEffect(() => { session.then(() => api.get('/users/me')).then(() => setOk(true)).catch(() => setOk(false)) }, [])
  if (ok === undefined) return <p className="p-6">Loading…</p>
  if (!ok) return <Navigate to="/login" />
  const links = [['/home', 'Home', House], ['/discover', 'Discover', Compass], ['/messages', 'Messages', MessageCircle], ['/profile', 'Profile', User]] as const
  const logout = async () => { await api.post('/auth/logout'); location.href = '/'; go('/') }
  return <div className="mx-auto max-w-5xl md:grid md:grid-cols-[13rem_1fr] md:gap-6 md:px-4">
    <header className="flex items-center justify-between px-4 pt-4 md:hidden">
      <b className="display flex items-center gap-2 text-2xl"><img src="/logo.svg" alt="" className="size-10" />BuzzUp</b><button aria-label="Log out" onClick={logout}><LogOut /></button>
    </header>
    <nav className="fixed inset-x-0 bottom-0 z-10 flex justify-around border-t border-line bg-white p-2 md:sticky md:top-0 md:h-screen md:flex-col md:justify-start md:gap-2 md:border-0 md:bg-transparent md:pt-6">
      <b className="display mb-4 hidden items-center gap-2 px-3 text-2xl md:flex"><img src="/logo.svg" alt="" className="size-10" />BuzzUp</b>
      {links.map(([to, label, Icon]) => <NavLink key={to} to={to} className="side max-md:flex-col max-md:gap-0 max-md:px-3 max-md:py-1 max-md:text-xs"><Icon size={22} />{label}</NavLink>)}
      <button className="side mt-auto hidden text-muted md:mb-6 md:flex" onClick={logout}><LogOut size={22} />Log out</button>
    </nav>
    <main className="mx-auto w-full max-w-xl space-y-4 p-4 pb-24 md:pt-6">{children}</main>
  </div>
}

type Person = { id: string; name: string; username: string; department: string | null; college: string; avatar_url: string | null }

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
      <Avatar name={p.name} url={p.avatar_url} />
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
  async function photo(file?: File) {
    if (!file) return
    const data = new FormData()
    data.append('file', file)
    setStatus('Uploading…')
    try { await api.post('/users/me/avatar', data); const r = await api.get('/users/me'); setMe({ ...me, avatar_url: r.data.avatar_url }); setStatus('Photo updated') }
    catch (err) { setStatus(message(err)) }
  }
  if (!me) return <p>{status || 'Loading…'}</p>
  return <form onSubmit={save} className="space-y-3">
    <div className="flex items-center gap-3"><Avatar name={me.name} url={me.avatar_url} /><h1 className="text-2xl font-bold">{me.name}</h1></div>
    <label className="block text-sm text-muted">Profile photo<input type="file" accept="image/jpeg,image/png,image/webp" onChange={e => photo(e.target.files?.[0])} /></label>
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
export const Messages = () => <Shell><Chat /></Shell>
export const Discover = () => <Shell><People /></Shell>
export const MyProfile = () => <Shell><ProfileForm /></Shell>
