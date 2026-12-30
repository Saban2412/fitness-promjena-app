export function parseMeasures(date, today, metrics, values) {
  if (!date || date > today || date < '1900-01-01') throw new Error('Odaberi današnji ili raniji datum.')
  const data = { date }
  for (const { key, label, unit } of metrics) {
    const raw = (values[key] ?? '').trim().replace(',', '.')
    if (!raw) continue
    const kg = unit === 'kg'
    if (
      !(kg ? /^\d{1,3}(\.\d{1,2})?$/ : /^\d{1,3}(\.\d)?$/).test(raw) ||
      Number(raw) > 400 ||
      Number(raw) <= 0 ||
      (kg && Number(raw) < 20)
    )
      throw new Error(
        kg
          ? 'Težina mora biti od 20 do 400 kg, s najviše dvije decimale.'
          : label + ' — unesi vrijednost veću od 0 do 400 cm, s najviše jednom decimalom.',
      )
    data[key] = Number(raw)
  }
  if (Object.keys(data).length === 1) throw new Error('Unesi barem jednu mjeru.')
  return data
}
