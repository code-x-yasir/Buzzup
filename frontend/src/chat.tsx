import { useEffect, useRef, useState, type FormEvent } from 'react'
import { api, message } from './api'
import Avatar from './avatar'

type Contact = { id: string; name: string; avatar_url: string | null; unread: number }
type Msg = { id: string; body: string; created_at: string; mine: boolean; seen: boolean }

// refresh when the server pings, and every 10 seconds in case the socket drops
function useLive(load: () => void) {
  useEffect(() => {
    load()
    const socket = new WebSocket(`${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws`)
    socket.onopen = () => socket.send(String(api.defaults.headers.common.Authorization).slice(7))
    socket.onmessage = () => load()
    const timer = setInterval(load, 10000)
    return () => { socket.close(); clearInterval(timer) }
  }, [])
}

function Thread({ contact, back }: { contact: Contact; back: () => void }) {
  const [messages, setMessages] = useState<Msg[]>([])
  const [text, setText] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const end = useRef<HTMLDivElement>(null)
  const path = `/chats/${contact.id}/messages`
  const load = () => api.get(path).then(r => setMessages(r.data)).catch(e => setError(message(e)))
  useLive(load)
  useEffect(() => { end.current?.scrollIntoView({ block: 'nearest' }) }, [messages.length])
  async function send(e: FormEvent) {
    e.preventDefault(); setBusy(true)
    try { await api.post(path, { body: text }); setText(''); setError(''); await load() } catch (err) { setError(message(err)) } finally { setBusy(false) }
  }
  return <section className="space-y-3">
    <header className="flex items-center gap-3"><button className="text-brand" onClick={back}>← Back</button><Avatar name={contact.name} url={contact.avatar_url} /><b>{contact.name}</b></header>
    <div className="h-[55vh] space-y-2 overflow-y-auto rounded-2xl border border-line bg-white p-3">
      {messages.map(m => <div key={m.id} className={`w-fit max-w-[80%] rounded-2xl px-3 py-2 ${m.mine ? 'ml-auto bg-brand text-white' : 'bg-soft'}`}>
        <p className="whitespace-pre-wrap break-words">{m.body}</p>
        <small className="opacity-70">{new Date(m.created_at).toLocaleString()}{m.mine && m.seen ? ', seen' : ''}</small>
      </div>)}
      <div ref={end} />
    </div>
    {error && <p role="alert" className="text-red-600">{error}</p>}
    <form onSubmit={send} className="flex gap-2">
      <input aria-label="Message" placeholder="Message" maxLength={2000} value={text} onChange={e => setText(e.target.value)} />
      <button className="font-semibold text-brand" disabled={busy || !text.trim()}>Send</button>
    </form>
  </section>
}

function Contacts({ open }: { open: (c: Contact) => void }) {
  const [contacts, setContacts] = useState<Contact[]>()
  const [error, setError] = useState('')
  useLive(() => { api.get('/chats').then(r => setContacts(r.data)).catch(e => setError(message(e))) })
  return <section className="space-y-2">
    <h1 className="text-2xl font-bold">Messages</h1>
    {error && <p role="alert" className="text-red-600">{error}</p>}
    {contacts?.length === 0 && <p className="text-muted">Follow someone to start a chat.</p>}
    {contacts?.map(c => <button key={c.id} onClick={() => open(c)} className="flex w-full items-center gap-3 rounded-2xl border border-line bg-white p-3 text-left">
      <Avatar name={c.name} url={c.avatar_url} /><b className="flex-1">{c.name}</b>
      {c.unread > 0 && <span className="rounded-full bg-brand px-2 text-sm text-white">{c.unread} new</span>}
    </button>)}
  </section>
}

export default function Chat() {
  const [contact, setContact] = useState<Contact>()
  return contact ? <Thread key={contact.id} contact={contact} back={() => setContact(undefined)} /> : <Contacts open={setContact} />
}
