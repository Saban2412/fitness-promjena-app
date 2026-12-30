import React, { useState, useEffect } from 'react'
import { ArrowLeft, Plus, RefreshCw, Activity, Check, CalendarDays } from 'lucide-react'
import { parseMeasures } from './measurements'
import './progress.css'

const dateText = (d) => d.split('-').reverse().join('.') + '.'
const number = (n) => String(n).replace('.', ',')
const sources = { CLIENT: 'Moj unos', TRAINER: 'Trener', QUESTIONNAIRE: 'Upitnik' }

function Trend({ metric }) {
  const points = metric.points.slice(0, 12).reverse()
  if (points.length < 2) return <p>Za grafikon su potrebna mjerenja na dva različita datuma.</p>
  const low = Math.min(...points.map((p) => p.value)),
    high = Math.max(...points.map((p) => p.value))
  const start = Date.parse(points[0].date),
    end = Date.parse(points.at(-1).date)
  const coords = points.map((p) => [
    8 + (252 * (Date.parse(p.date) - start)) / (end - start),
    high === low ? 60 : 105 - (90 * (p.value - low)) / (high - low),
  ])
  const line = coords.map((pair) => pair.join(',')).join(' ')
  return (
    <>
      <svg
        viewBox="0 0 320 126"
        role="img"
        aria-label={
          metric.label +
          ' · ' +
          points.map((p) => dateText(p.date) + ' ' + number(p.value) + ' ' + metric.unit).join(', ')
        }
      >
        <defs>
          <linearGradient id="trendFill" x1="0" y1="0" x2="0" y2="1">
            <stop stopColor="var(--lime)" stopOpacity=".25" />
            <stop offset="1" stopColor="var(--lime)" stopOpacity="0" />
          </linearGradient>
        </defs>
        {[15, 60, 105].map((y) => (
          <path key={y} d={'M8 ' + y + ' H260'} stroke="#393d40" strokeDasharray="4 4" />
        ))}
        <polygon points={'8,125 ' + line + ' 260,125'} fill="url(#trendFill)" />
        <polyline
          points={line}
          stroke="var(--lime)"
          strokeWidth="2.5"
          strokeLinejoin="round"
          fill="none"
        />
        {coords.map(([x, y], i) => (
          <circle
            key={i}
            cx={x}
            cy={y}
            r={i === coords.length - 1 ? 5 : 3.5}
            fill="var(--lime)"
            stroke="#18191e"
            strokeWidth="1.5"
          />
        ))}
        {(high === low
          ? [[60, high]]
          : [
              [15, high],
              [105, low],
            ]
        ).map(([y, val]) => (
          <text key={y} x="319" y={y + 4} textAnchor="end" fill="#c1c6cc" fontSize="12">
            {number(val)}
          </text>
        ))}
      </svg>
      <div className="mSpread">
        <small>{dateText(points[0].date)}</small>
        <small>{dateText(points.at(-1).date)}</small>
      </div>
    </>
  )
}

export function Progress({ report, busy, reload, save, exit }) {
  const { today, history, metrics } = report
  const [selected, pick] = useState(metrics.find((m) => m.points.length)?.key ?? metrics[0].key)
  const [draft, edit] = useState(null)
  const [error, fail] = useState('')
  const [count, more] = useState(5)
  const [saved, success] = useState(false)
  const metric = metrics.find((m) => m.key === selected)
  const [latest, previous] = metric.points
  useEffect(() => {
    window.scrollTo(0, 0)
  }, [!!draft])
  useEffect(() => {
    if (draft) {
      edit(null)
      success(true)
      more(5)
    }
  }, [report])
  function send(e) {
    e.preventDefault()
    try {
      const data = parseMeasures(draft.date, today, metrics, draft)
      if (!(selected in data)) pick(Object.keys(data)[1])
      fail('')
      save(data)
    } catch (e) {
      fail(e.message)
    }
  }
  return (
    <section className="measure">
      <header>
        <button disabled={busy} onClick={() => (draft ? edit(null) : exit())}>
          <ArrowLeft size={18} />
          {draft ? 'Nazad' : 'Profil'}
        </button>
        {!draft && (
          <button
            className="icon"
            disabled={busy}
            onClick={() => {
              success(false)
              reload()
            }}
            aria-label="Osvježi mjerenja"
          >
            <RefreshCw size={18} />
          </button>
        )}
      </header>
      <div className="eyebrow">Mjerenja</div>
      <h1>{draft ? 'Novi unos' : 'Moj napredak'}</h1>
      {draft ? (
        <form onSubmit={send} autoComplete="off">
          <p>Unesi barem jednu mjeru. Ostala polja možeš ostaviti prazna.</p>
          <label>
            Datum mjerenja
            <input
              type="date"
              id="measured"
              value={draft.date}
              min="1900-01-01"
              max={today}
              required
              disabled={busy}
              onChange={(e) => edit({ ...draft, date: e.target.value })}
            />
          </label>
          <div className="mFields">
            {metrics.map(({ key, label, unit }) => (
              <label key={key}>
                {label}
                <span>
                  <input
                    id={key}
                    inputMode="decimal"
                    maxLength={6}
                    disabled={busy}
                    value={draft[key] ?? ''}
                    placeholder="—"
                    onChange={(e) => {
                      edit({ ...draft, [key]: e.target.value })
                      fail('')
                    }}
                  />
                  {unit}
                </span>
              </label>
            ))}
          </div>
          {error && <div role="alert">{error}</div>}
          <button disabled={busy} className="primary">
            <Check size={19} />
            {busy ? 'Čuvanje…' : 'Sačuvaj mjerenje'}
          </button>
        </form>
      ) : (
        <>
          {saved && <p role="status">Mjerenje je sačuvano.</p>}
          {history.length ? (
            <>
              <div className="mTabs">
                {metrics.map((m) => (
                  <button key={m.key} aria-pressed={m.key === selected} onClick={() => pick(m.key)}>
                    {m.label}
                  </button>
                ))}
              </div>
              <article className="mCard">
                {latest ? (
                  <>
                    <div className="mSpread">
                      <strong>
                        {number(latest.value)} <em>{metric.unit}</em>
                      </strong>
                      <small>{dateText(latest.date)}</small>
                    </div>
                    {previous ? (
                      <p>
                        <b>
                          {metric.change > 0 ? '+' : ''}
                          {number(metric.change)} {metric.unit}
                        </b>{' '}
                        od {dateText(previous.date)} ({number(previous.value)} {metric.unit})
                      </p>
                    ) : (
                      <p>Prvo mjerenje</p>
                    )}
                    <Trend metric={metric} />
                  </>
                ) : (
                  <p>Još nema podataka za odabranu mjeru.</p>
                )}
              </article>
            </>
          ) : (
            <div className="mCard">
              <Activity size={30} />
              <h2>Prvo mjerenje</h2>
              <p>Unesi težinu ili obime da započneš praćenje napretka.</p>
            </div>
          )}
          <button
            className="primary"
            disabled={busy}
            onClick={() => {
              edit({ date: today })
              fail('')
              success(false)
            }}
          >
            <Plus size={20} />
            Dodaj mjerenje
          </button>
          {history.length > 0 && (
            <>
              <h2>Historija mjerenja</h2>
              {history.slice(0, count).map(({ data, source }, i) => (
                <article key={i} className="mRow">
                  <div className="mSpread">
                    <strong>
                      <CalendarDays size={16} />
                      {dateText(data.date)}
                    </strong>
                    <small>{sources[source]}</small>
                  </div>
                  <div className="mValues">
                    {metrics
                      .filter((m) => data[m.key] != null)
                      .map((m) => (
                        <span key={m.key}>
                          {m.label}{' '}
                          <b>
                            {number(data[m.key])} {m.unit}
                          </b>
                        </span>
                      ))}
                  </div>
                </article>
              ))}
            </>
          )}
          {history.length > count && (
            <button className="progressLink" onClick={() => more(count + 5)}>
              Prikaži još
            </button>
          )}
        </>
      )}
    </section>
  )
}
