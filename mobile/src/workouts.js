export const labels = {
  ASSIGNED: 'Dodijeljen',
  IN_PROGRESS: 'U toku',
  COMPLETED: 'Završen',
  STOPPED: 'Prekinut',
  CANCELLED: 'Otkazan',
  SKIPPED: 'Preskočen',
  MISSED: 'Propušten',
}
export function active(w) {
  return ['ASSIGNED', 'IN_PROGRESS'].includes(w.status)
}
export const dayKey = (d) => new Date(d).toDateString()
const weekdays = ['Nedjelja', 'Ponedjeljak', 'Utorak', 'Srijeda', 'Četvrtak', 'Petak', 'Subota']
const months = [
  'januar',
  'februar',
  'mart',
  'april',
  'maj',
  'juni',
  'juli',
  'august',
  'septembar',
  'oktobar',
  'novembar',
  'decembar',
]
export function dateText(value, options = {}) {
  const d = new Date(value)
  const month = months[d.getMonth()]
  return (
    (options.weekday ? weekdays[d.getDay()] + ', ' : '') +
    d.getDate() +
    '. ' +
    (options.month === 'short' ? month.slice(0, 3) + '.' : month) +
    (options.year ? ' ' + d.getFullYear() + '.' : '')
  )
}
export function time(value) {
  const d = new Date(value)
  return [d.getHours(), d.getMinutes()].map((n) => String(n).padStart(2, '0')).join(':')
}
export function day(d) {
  const tomorrow = new Date()
  tomorrow.setDate(tomorrow.getDate() + 1)
  if (dayKey(d) === dayKey(new Date())) return 'Danas'
  if (dayKey(d) === dayKey(tomorrow)) return 'Sutra'
  return dateText(d, {
    day: 'numeric',
    month: 'short',
    year: new Date(d).getFullYear() === new Date().getFullYear() ? undefined : 'numeric',
  })
}
export function group(rows, now = new Date()) {
  const live = [],
    today = [],
    upcoming = [],
    earlier = [],
    past = []
  for (const w of rows) {
    if (!active(w)) past.push(w)
    else if (w.status === 'IN_PROGRESS') live.push(w)
    else if (dayKey(w.scheduledAt) === dayKey(now)) today.push(w)
    else if (new Date(w.scheduledAt) > now) upcoming.push(w)
    else earlier.push(w)
  }
  const byDate = (a, b) => Date.parse(a.scheduledAt) - Date.parse(b.scheduledAt)
  const recent = (a, b) => byDate(b, a)
  return {
    open: [
      ...live.sort(recent),
      ...today.sort(byDate),
      ...upcoming.sort(byDate),
      ...earlier.sort(recent),
    ],
    history: past.sort(recent),
  }
}
export function duration(start, end) {
  const seconds = Math.max(0, Math.floor((new Date(end) - new Date(start)) / 1000))
  return [Math.floor(seconds / 3600), Math.floor(seconds / 60) % 60, seconds % 60]
    .map((x) => String(x).padStart(2, '0'))
    .join(':')
}
export function video(url) {
  try {
    const u = new URL(url)
    return u.protocol === 'https:' ? u.href : null
  } catch {
    return null
  }
}
