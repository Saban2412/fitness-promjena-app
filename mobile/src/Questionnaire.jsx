import React, { useEffect, useState } from 'react'
import { ArrowLeft, ArrowRight, ClipboardCheck, ShieldCheck, Send } from 'lucide-react'
import './questionnaire.css'

const goals = {
  FAT_LOSS: 'Smanjenje masnog tkiva',
  MUSCLE_GAIN: 'Mišićna masa',
  BODY_RECOMPOSITION: 'Rekompozicija tijela',
  STRENGTH: 'Snaga',
  CONDITIONING: 'Kondicija',
  HEALTH_MOBILITY: 'Zdravlje i mobilnost',
  MAINTENANCE: 'Održavanje',
  OTHER: 'Drugo',
}
const screening = [
  ['heart', 'Imaš li srčano oboljenje?'],
  ['chest', 'Osjećaš li bol u prsima?'],
  ['dizziness', 'Imaš li vrtoglavice ili gubitke svijesti?'],
  ['joints', 'Imaš li problema s kostima ili zglobovima?'],
  ['medication', 'Uzimaš li lijekove?'],
  ['other', 'Postoji li drugi razlog za ograničenje fizičke aktivnosti?'],
]
const titles = ['O tebi', 'Tvoj trening', 'Zdravlje']
function when(value) {
  const d = new Date(value)
  const pad = (n) => String(n).padStart(2, '0')
  return `${pad(d.getDate())}.${pad(d.getMonth() + 1)}.${d.getFullYear()}. ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

export function Questionnaire({ status, busy, submit, exit }) {
  const [step, go] = useState(status.version ? 3 : 0)
  const [a, set] = useState({ days: [], equipment: [], consent: false })
  const [error, fail] = useState('')
  const update = (k, v) => {
    set((old) => ({ ...old, [k]: v }))
    fail('')
  }
  useEffect(() => {
    window.scrollTo(0, 0)
    fail('')
  }, [step])
  const input = (k) => ({ id: k, value: a[k] ?? '', onChange: (e) => update(k, e.target.value) })
  const select = (k, title, opts) => (
    <label>
      {title}
      <select {...input(k)} required>
        <option value="">Odaberi</option>
        {Object.entries(opts).map(([v, label]) => (
          <option key={v} value={v}>
            {label}
          </option>
        ))}
      </select>
    </label>
  )
  const chips = (k, title, opts) => (
    <fieldset>
      <legend>{title}</legend>
      <div className={k === 'days' ? 'qChips qDays' : 'qChips'}>
        {Object.entries(opts).map(([v, label]) => {
          const on = a[k].includes(v)
          return (
            <button
              key={v}
              type="button"
              aria-pressed={on}
              onClick={() => update(k, on ? a[k].filter((x) => x !== v) : [...a[k], v])}
            >
              {label}
            </button>
          )
        })}
      </div>
    </fieldset>
  )
  const notes = (k, title) => (
    <label>
      {title}
      <textarea {...input(k)} rows={2} maxLength={2000} placeholder="Neobavezno" />
    </label>
  )
  function next(e) {
    e.preventDefault()
    if (busy) return
    if (step === 0 && a.goal === 'OTHER' && !a.goalOther?.trim()) return fail('Opiši svoj cilj.')
    if (step < 2) return go(step + 1)
    if (screening.some(([key]) => typeof a[key] !== 'boolean'))
      return fail('Odgovori na svih šest pitanja.')
    if (!a.consent) return fail('Za slanje upitnika potrebna je saglasnost.')
    submit({
      ...a,
      goalOther: a.goal === 'OTHER' ? a.goalOther : null,
      heightCm: Number(a.heightCm),
      weightKg: a.weightKg ? Number(a.weightKg) : null,
      daysPerWeek: Number(a.daysPerWeek),
      minutes: Number(a.minutes),
    })
  }
  function back() {
    if (step === 3) return exit()
    if (step > 0) return go(step - 1)
    if (Object.keys(a).length > 3 && !window.confirm('Napustiti upitnik? Unos neće biti sačuvan.'))
      return
    exit()
  }
  const yesterday = new Date(Date.now() - 86400000).toISOString().slice(0, 10)
  return (
    <section className="qForm">
      <header>
        <button disabled={busy} onClick={back}>
          <ArrowLeft size={18} />
          {step === 0 || step === 3 ? 'Profil' : 'Nazad'}
        </button>
        <span className="eyebrow">Moj upitnik</span>
      </header>
      {step === 3 ? (
        <div className="qDone">
          <ClipboardCheck size={54} />
          <h1>Upitnik je poslan</h1>
          <p>Posljednja predaja · {when(status.submittedAt)}</p>
          <div role="status">
            {status.reviewedAt
              ? 'Trener je pregledao upitnik · ' + when(status.reviewedAt)
              : 'Čeka se pregled trenera'}
          </div>
          <button className="primary" onClick={exit}>
            Nazad na profil
          </button>
          <button onClick={() => go(0)}>Popuni novi upitnik</button>
          <p>Nova predaja čuva ranije odgovore i ponovo čeka pregled.</p>
        </div>
      ) : (
        <>
          <div className="qProgress">
            {titles.map((t, i) => (
              <span key={t} className={i <= step ? 'on' : ''} />
            ))}
          </div>
          <span className="eyebrow">Korak 0{step + 1} / 03</span>
          <h1>{titles[step]}</h1>
          <form key={step} onSubmit={next} autoComplete="off">
            <fieldset disabled={busy}>
              {step === 0 && (
                <>
                  <p>Podijeli svoj cilj i iskustvo kako bi trener mogao prilagoditi plan.</p>
                  <label>
                    Datum rođenja
                    <input
                      {...input('birthDate')}
                      type="date"
                      min="1900-01-01"
                      max={yesterday}
                      required
                    />
                  </label>
                  <div className="qPair">
                    <label>
                      Visina (cm)
                      <input
                        {...input('heightCm')}
                        type="number"
                        inputMode="numeric"
                        min="100"
                        max="250"
                        required
                        placeholder="100 – 250"
                      />
                    </label>
                    <label>
                      Težina (kg)
                      <input
                        {...input('weightKg')}
                        type="number"
                        inputMode="decimal"
                        min="20"
                        max="400"
                        step="0.01"
                        placeholder="Neobavezno"
                      />
                    </label>
                  </div>
                  {select('goal', 'Glavni cilj', goals)}
                  {a.goal === 'OTHER' && (
                    <label>
                      Opiši cilj
                      <input {...input('goalOther')} maxLength={255} required />
                    </label>
                  )}
                  {select('experience', 'Iskustvo s treningom', {
                    BEGINNER: 'Početni nivo',
                    INTERMEDIATE: 'Srednji nivo',
                    ADVANCED: 'Napredni nivo',
                  })}
                </>
              )}
              {step === 1 && (
                <>
                  <div className="qPair">
                    {select(
                      'daysPerWeek',
                      'Dana sedmično',
                      [1, 2, 3, 4, 5, 6, 7].reduce((o, v) => ({ ...o, [v]: v }), {}),
                    )}
                    {select('minutes', 'Trajanje', {
                      30: '30 min',
                      45: '45 min',
                      60: '60 min',
                      90: '90+ min',
                    })}
                  </div>
                  {chips('days', 'Poželjni dani · neobavezno', {
                    MON: 'Pon',
                    TUE: 'Uto',
                    WED: 'Sri',
                    THU: 'Čet',
                    FRI: 'Pet',
                    SAT: 'Sub',
                    SUN: 'Ned',
                  })}
                  {select('location', 'Mjesto treninga', {
                    HOME: 'Kod kuće',
                    GYM: 'Teretana',
                    OUTDOOR: 'Na otvorenom',
                    MIXED: 'Kombinovano',
                  })}
                  {chips('equipment', 'Dostupna oprema · neobavezno', {
                    DUMBBELLS: 'Bučice',
                    BARBELL: 'Šipka',
                    BENCH: 'Klupa',
                    BANDS: 'Trake',
                    MACHINES: 'Sprave',
                    PULLUP: 'Vratilo',
                  })}
                  <label>
                    Druga oprema
                    <input {...input('equipmentOther')} placeholder="Neobavezno" maxLength={255} />
                  </label>
                  {notes('allergies', 'Alergije i hrana koju izbjegavaš')}
                  {notes('notes', 'Napomena za trenera')}
                </>
              )}
              {step === 2 && (
                <>
                  <p>Odgovori na svih šest pitanja. Odgovore može pregledati tvoj trener.</p>
                  {screening.map(([k, title]) => (
                    <div key={k} role="group" aria-label={title} className="qHealth">
                      <span>{title}</span>
                      <div>
                        {[true, false].map((v) => (
                          <button
                            key={String(v)}
                            type="button"
                            aria-pressed={a[k] === v}
                            onClick={() => update(k, v)}
                          >
                            {v ? 'Da' : 'Ne'}
                          </button>
                        ))}
                      </div>
                    </div>
                  ))}
                  {notes('limitations', 'Ograničenja i dodatne informacije')}
                  <label className="qConsent">
                    <input
                      type="checkbox"
                      checked={a.consent}
                      onChange={(e) => update('consent', e.target.checked)}
                    />
                    <ShieldCheck size={20} />
                    Dajem saglasnost da se odgovori sačuvaju i da ih moj trener pregleda radi planiranja
                    treninga.
                  </label>
                </>
              )}
              {error && <div role="alert">{error}</div>}
              <button className="primary">
                {busy ? 'Slanje…' : step === 2 ? 'Pošalji upitnik' : 'Nastavi'}{' '}
                {step === 2 ? <Send size={18} /> : <ArrowRight size={18} />}
              </button>
            </fieldset>
          </form>
        </>
      )}
    </section>
  )
}
