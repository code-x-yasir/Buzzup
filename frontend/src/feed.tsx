import { useEffect, useState, type FormEvent } from 'react'
import { api, message } from './api'
import Avatar from './avatar'

type Post = { id: string; body: string; created_at: string; author: string; avatar_url: string | null; media_url: string | null; media_type: string | null; mine: boolean; likes: number; liked: boolean; comments: number }
type Comment = { id: string; body: string; author: string }

function Card({ post, reload, onError }: { post: Post; reload: () => Promise<void>; onError: (e: unknown) => void }) {
  const [comments, setComments] = useState<Comment[]>()
  const [text, setText] = useState('')
  const [busy, setBusy] = useState(false)
  const path = `/posts/${post.id}`
  const loadComments = async () => setComments((await api.get(`${path}/comments`)).data)
  async function run(task: () => Promise<unknown>) {
    setBusy(true)
    try { await task() } catch (e) { onError(e) } finally { setBusy(false) }
  }
  function send(e: FormEvent) {
    e.preventDefault()
    run(async () => { await api.post(`${path}/comments`, { body: text }); setText(''); await loadComments(); await reload() })
  }
  return <article className="space-y-3 rounded-2xl border border-line bg-white p-4">
    <header className="flex justify-between gap-2">
      <Avatar name={post.author} url={post.avatar_url} />
      <div className="flex-1"><b>{post.author}</b><p className="text-sm text-muted">{new Date(post.created_at).toLocaleString()}</p></div>
      {post.mine && <button className="text-sm text-muted" disabled={busy}
        onClick={() => confirm('Delete this post?') && run(async () => { await api.delete(path); await reload() })}>Delete</button>}
    </header>
    <p className="whitespace-pre-wrap break-words">{post.body}</p>
    {post.media_url && (post.media_type === 'video'
      ? <video className="max-h-96 w-full rounded-xl" src={post.media_url} controls preload="metadata" />
      : <img className="max-h-96 w-full rounded-xl object-contain" src={post.media_url} alt={`Photo posted by ${post.author}`} loading="lazy" />)}
    <div className="flex gap-4 text-sm font-semibold text-brand">
      <button disabled={busy} aria-pressed={post.liked} onClick={() => run(async () => { await api[post.liked ? 'delete' : 'post'](`${path}/like`); await reload() })}>
        {post.liked ? '♥ Liked' : '♡ Like'} ({post.likes})</button>
      <button onClick={() => comments ? setComments(undefined) : run(loadComments)}>Comments ({post.comments})</button>
    </div>
    {comments && <div className="space-y-2">
      {comments.map(c => <p key={c.id} className="rounded-xl bg-soft px-3 py-2 break-words"><b>{c.author}</b> {c.body}</p>)}
      <form onSubmit={send} className="flex gap-2">
        <input aria-label="Comment" placeholder="Write a comment" maxLength={500} value={text} onChange={e => setText(e.target.value)} required />
        <button className="font-semibold text-brand" disabled={busy || !text.trim()}>Send</button>
      </form>
    </div>}
  </article>
}

export default function Feed() {
  const [posts, setPosts] = useState<Post[]>()
  const [pages, setPages] = useState(1)
  const [more, setMore] = useState(false)
  const [text, setText] = useState('')
  const [file, setFile] = useState<File | null>(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const fail = (e: unknown) => setError(message(e))
  // reload every page shown, so likes and deletes stay in step
  async function load(count = pages) {
    try {
      const results = await Promise.all(Array.from({ length: count }, (_, page) => api.get('/posts/feed', { params: { page } })))
      const all: Post[] = results.flatMap(r => r.data)
      setPosts([...new Map(all.map(p => [p.id, p])).values()])
      setMore(results[count - 1].data.length === 20); setPages(count); setError('')
    } catch (e) { fail(e) }
  }
  useEffect(() => { load() }, [])
  async function publish(e: FormEvent) {
    e.preventDefault(); setBusy(true)
    const form = e.currentTarget as HTMLFormElement
    const data = new FormData()
    data.append('body', text)
    if (file) data.append('file', file)
    try { await api.post('/posts', data); setText(''); setFile(null); form.reset(); await load() } catch (err) { fail(err) } finally { setBusy(false) }
  }
  return <>
    <form onSubmit={publish} className="space-y-2 rounded-2xl border border-line bg-white p-4">
      <textarea aria-label="New post" className="w-full rounded-xl border border-line p-3" rows={3} maxLength={2000}
        placeholder="What’s the buzz on campus?" value={text} onChange={e => setText(e.target.value)} />
      <input aria-label="Photo or video" type="file" accept="image/jpeg,image/png,image/webp,video/mp4" onChange={e => setFile(e.target.files?.[0] ?? null)} />
      <button className="btn" disabled={busy || (!text.trim() && !file)}>{busy ? 'Posting…' : 'Post'}</button>
    </form>
    {error && <p role="alert" className="text-red-600">{error}</p>}
    {!posts && !error && <p>Loading…</p>}
    {posts?.length === 0 && <p className="text-muted">No posts yet. Be the first on your campus.</p>}
    {posts?.map(p => <Card key={p.id} post={p} reload={() => load()} onError={fail} />)}
    {more && <button className="btn" onClick={() => load(pages + 1)}>Load more</button>}
  </>
}
