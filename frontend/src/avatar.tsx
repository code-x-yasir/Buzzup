export default function Avatar({ name, url }: { name: string; url?: string | null }) {
  return url ? <img src={url} alt="" className="size-12 shrink-0 rounded-2xl object-cover" />
    : <div className="grid size-12 shrink-0 place-items-center rounded-2xl bg-[var(--honey)] display text-xl ">{name[0]}</div>
}
