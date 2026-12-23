import React, { useEffect, useRef, useState } from 'react'
import {
  CalendarDays,
  Clock3,
  ChevronDown,
  Play,
  Check,
  Square,
  Timer,
  ArrowLeft,
  Video,
  RefreshCw,
} from 'lucide-react'
import { day, time, labels, duration, video } from './workouts'

function Clock({ start, end }) {
  const [now, setNow] = useState(Date.now)
  useEffect(() => {
    if (end) return
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [end])
  return (
    <span className="timer">
      <Timer size={18} />
      {duration(start, end || now)}
    </span>
  )
}

function Movement({ exercise: e, index }) {
  const url = video(e.videoUrl)
  return (
    <details className="exercise" open={index === 0}>
      <summary>
        <b>{String(index + 1).padStart(2, '0')}</b>
        <div>
          <strong>{e.name}</strong>
          <small>
            {e.sets.length} ser. <i /> <Clock3 size={13} /> {e.restSeconds} s odmora
          </small>
        </div>
        <ChevronDown size={19} />
      </summary>
      {e.description && <p>{e.description}</p>}
      {url && (
        <a href={url} target="_blank" rel="noopener noreferrer">
          <Video size={17} /> Pogledaj demonstraciju
        </a>
      )}
      <table>
        <thead>
          <tr>
            <th>Serija</th>
            <th>Ponavljanja</th>
            <th>Težina</th>
          </tr>
        </thead>
        <tbody>
          {e.sets.map((s) => (
            <tr key={s.number}>
              <td>{s.number}</td>
              <td>{s.reps}</td>
              <td>{s.weightKg == null ? '—' : String(s.weightKg).replace('.', ',') + ' kg'}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </details>
  )
}

export function Workout({ data, back, busy, refresh, change, uncertain }) {
  const { workout: w, description, exercises, startedAt, finishedAt } = data
  const dialog = useRef()
  const live = w.status === 'IN_PROGRESS'
  return (
    <>
      <div className="top">
        <button disabled={busy} onClick={back}>
          <ArrowLeft size={20} /> Nazad
        </button>
        <button aria-label="Osvježi" disabled={busy} onClick={refresh}>
          <RefreshCw size={19} />
        </button>
      </div>
      <section className="intro">
        <span className={'badge ' + w.status}>{labels[w.status]}</span>
        <h1>{w.name}</h1>
        <div className="meta">
          <CalendarDays size={16} />
          {day(w.scheduledAt)} · {time(w.scheduledAt)}
          {startedAt && <Clock start={startedAt} end={finishedAt} />}
        </div>
        {description && <p>{description}</p>}
      </section>
      <div className="section">
        <h2>Vježbe</h2>
        <small>
          {exercises.length} vj. · {exercises.reduce((sum, e) => sum + e.sets.length, 0)} ser.
        </small>
      </div>
      {exercises.map((e, i) => (
        <Movement index={i} key={e.position} exercise={e} />
      ))}
      <div className="bottom actions">
        {uncertain ? (
          <button className="primary" onClick={refresh} disabled={busy}>
            Provjeri status
          </button>
        ) : w.status === 'ASSIGNED' ? (
          <button className="primary" disabled={busy} onClick={() => change('start')}>
            <Play size={18} fill="currentColor" /> Započni trening
          </button>
        ) : live ? (
          <>
            <button className="stop" disabled={busy} onClick={() => dialog.current.showModal()}>
              <Square size={15} fill="currentColor" /> Prekini
            </button>
            <button className="primary" disabled={busy} onClick={() => change('complete')}>
              <Check size={20} /> Završi
            </button>
          </>
        ) : (
          <button className="primary" disabled={busy} onClick={back}>
            Nazad na pregled
          </button>
        )}
      </div>
      <dialog ref={dialog} aria-labelledby="stop-title">
        <h2 id="stop-title">Prekinuti trening?</h2>
        <p>Ovaj trening će ostati u historiji kao prekinut i nećeš ga moći nastaviti.</p>
        <button className="primary" onClick={() => dialog.current.close()}>
          Nastavi trening
        </button>
        <button
          className="stop"
          onClick={() => {
            dialog.current.close()
            change('stop')
          }}
        >
          Prekini trening
        </button>
      </dialog>
    </>
  )
}
