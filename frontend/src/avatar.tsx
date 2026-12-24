export default function Avatar({ name, url }: { name: string; url?: string | null }) {
  return url ? <img src={url} alt="" className="size-12 shrink-0 rounded-full object-cover" />
    : <div className="grid size-12 shrink-0 place-items-center rounded-full bg-soft text-xl font-bold text-brand">{name[0]}</div>
}
