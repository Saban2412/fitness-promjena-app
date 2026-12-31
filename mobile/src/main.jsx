import React, { useState, useRef, useEffect } from 'react'
import { createRoot } from 'react-dom/client'
import {
  House,
  Dumbbell,
  History,
  UserRound,
  Eye,
  EyeOff,
  ArrowRight,
  ChevronRight,
  RefreshCw,
  LogOut,
  Mail,
  LockKeyhole,
  Clock3,
  CircleCheck,
  CalendarDays,
  Check,
  X,
  Activity,
} from 'lucide-react'
import '@fontsource-variable/inter'
import '@fontsource/barlow-condensed/latin-800-italic.css'
import '@fontsource/barlow-condensed/latin-ext-800-italic.css'
import './style.css'
import { createApi } from './api'
import { group, labels, time, day, dateText, dayKey } from './workouts'
import { Brand, Equipment } from './Brand'
import { Nutrition } from './Nutrition'
import { Progress } from './Progress'
import { Questionnaire } from './Questionnaire'
import { PasswordReset } from './PasswordReset'
import { Activation } from './Activation'
import { Workout } from './Workout'

const api = createApi()
const tabs = [
  ['Početna', House],
  ['Treninzi', Dumbbell],
  ['Historija', History],
  ['Profil', UserRound],
]

function Login({ login, busy, message }) {
  const [visible, setVisible] = useState(false)
  const [activating, setActivating] = useState(false)
  const [activated, setActivated] = useState('')
  const [submitted, setSubmitted] = useState(false)
  const [resetting, setResetting] = useState(false)
  const [changed, setChanged] = useState(false)
  if (resetting)
    return (
      <PasswordReset
        api={api}
        back={() => setResetting(false)}
        success={(email) => {
          setActivated(email)
          setChanged(true)
          setSubmitted(false)
          setResetting(false)
        }}
      />
    )
  if (activating)
    return (
      <Activation
        api={api}
        back={() => setActivating(false)}
        success={(email) => {
          setActivated(email)
          setSubmitted(false)
          setChanged(false)
          setActivating(false)
        }}
      />
    )
  return (
    <main className="login">
      <Brand />
      <div className="poster">
        <Equipment />
      </div>
      <h1>Dobro došli</h1>
      {activated && !submitted ? (
        <p className="confirmed" role="status">
          {changed ? 'Lozinka je promijenjena.' : 'Nalog je aktiviran.'} Prijavi se novom lozinkom.
        </p>
      ) : (
        <p>Prijavi se za pregled svojih treninga.</p>
      )}
      <form
        onSubmit={(e) => {
          e.preventDefault()
          const f = new FormData(e.currentTarget)
          setSubmitted(true)
          login(f.get('email'), f.get('password'))
        }}
      >
        <label htmlFor="mail">E-mail adresa</label>
        <div className="input">
          <Mail />
          <input
            id="mail"
            defaultValue={activated}
            name="email"
            type="email"
            autoComplete="username"
            placeholder="ime@primjer.ba"
            required
          />
        </div>
        <label htmlFor="pass">Lozinka</label>
        <div className="input">
          <LockKeyhole />
          <input
            id="pass"
            name="password"
            type={visible ? 'text' : 'password'}
            autoComplete="current-password"
            required
            placeholder="Unesi lozinku"
          />
          <button
            type="button"
            aria-label={visible ? 'Sakrij lozinku' : 'Prikaži lozinku'}
            onClick={() => setVisible(!visible)}
          >
            {visible ? <EyeOff /> : <Eye />}
          </button>
        </div>
        <button
          className="resend forgot"
          type="button"
          disabled={busy}
          onClick={() => {
            setVisible(false)
            setResetting(true)
          }}
        >
          Zaboravljena lozinka?
        </button>
        {message && (!activated || submitted) && <div role="alert">{message}</div>}
        <button disabled={busy} className="primary">
          {busy ? 'Prijava…' : 'Prijavi se'} <ArrowRight size={20} />
        </button>
      </form>
      <button
        className="activateLink"
        disabled={busy}
        onClick={() => {
          setVisible(false)
          setActivating(true)
        }}
      >
        Aktiviraj nalog <ChevronRight size={17} />
      </button>
    </main>
  )
}

function Week({ rows }) {
  const now = new Date()
  return (
    <section className="week" aria-label="Treninzi ove sedmice">
      {['P', 'U', 'S', 'Č', 'P', 'S', 'N'].map((d, i) => {
        const dt = new Date(now)
        dt.setDate(now.getDate() - ((now.getDay() + 6) % 7) + i)
        const list = rows.filter((w) => dayKey(w.scheduledAt) === dayKey(dt))
        const done = list.some((w) => w.status === 'COMPLETED')
        return (
          <div
            key={i}
            aria-label={dateText(dt) + ', dodjela: ' + list.length}
            className={dayKey(dt) === dayKey(now) ? 'today' : ''}
          >
            {d}
            <b>{dt.getDate()}</b>
            {done ? <Check size={12} /> : <i className={list.length ? 'dot' : ''} />}
          </div>
        )
      })}
    </section>
  )
}

function Rows({ items, open, busy }) {
  return items.map((w) => (
    <button className="row" key={w.id} disabled={busy} onClick={() => open(w.id)}>
      <span className={'tile ' + w.status}>
        {w.status === 'COMPLETED' ? (
          <CircleCheck />
        ) : w.status === 'IN_PROGRESS' ? (
          <Activity />
        ) : (
          <Dumbbell />
        )}
      </span>
      <div>
        <strong>{w.name}</strong>
        <small>
          {day(w.scheduledAt)} · {time(w.scheduledAt)}
        </small>
      </div>
      {w.status !== 'ASSIGNED' && <small className={w.status}>{labels[w.status]}</small>}
      <ChevronRight size={18} />
    </button>
  ))
}

function Dashboard({
  tab,
  setTab,
  user,
  rows,
  open,
  busy,
  refresh,
  logout,
  openForm,
  openProgress,
  openNutrition,
}) {
  const { open: queue, history } = group(rows)
  const [first, ...rest] = queue
  const done = history.filter((w) => w.status === 'COMPLETED').length
  const items = tab === 1 ? queue : history
  const initials = (user.firstName[0] + user.lastName[0]).toUpperCase()
  return (
    <>
      <header>
        <Brand />
        <button className="icon" disabled={busy} aria-label="Osvježi" onClick={refresh}>
          <RefreshCw size={18} />
        </button>
        <button disabled={busy} className="avatar" aria-label="Moj profil" onClick={() => setTab(3)}>
          {initials}
        </button>
      </header>
      {!tab && (
        <>
          <div className="heading">
            <div className="eyebrow">
              {dateText(new Date(), { weekday: 'long', day: 'numeric', month: 'long' })}
            </div>
            <h1>
              Zdravo, {user.firstName}
              <em>!</em>
            </h1>
          </div>
          <Week rows={rows} />
          {first ? (
            <button className="hero" disabled={busy} onClick={() => open(first.id)}>
              <Equipment />
              <span className="eyebrow">
                <i className="dot" />
                {first.status === 'IN_PROGRESS'
                  ? 'U toku'
                  : day(first.scheduledAt) === 'Danas'
                    ? 'Današnji trening'
                    : 'Dodijeljeni trening'}
              </span>
              <strong>{first.name}</strong>
              <span className="meta">
                <Clock3 size={15} />
                {day(first.scheduledAt)} · {time(first.scheduledAt)}
              </span>
              <span className="primary">
                {first.status === 'IN_PROGRESS' ? 'Nastavi trening' : 'Otvori trening'}{' '}
                <ArrowRight size={18} />
              </span>
            </button>
          ) : (
            <p className="empty">Trenutno nemaš aktivnih treninga.</p>
          )}
          <div className="stats">
            <div>
              <CircleCheck />
              <strong>{done}</strong> Završeno
            </div>
            <div>
              <CalendarDays />
              <strong>{queue.length}</strong> Aktivno
            </div>
          </div>
          <div className="section">
            <h2>{rest.length ? 'Ostali treninzi' : 'Historija'}</h2>
            <button disabled={busy} onClick={() => setTab(rest.length ? 1 : 2)}>
              Vidi sve <ChevronRight size={14} />
            </button>
          </div>
          <Rows items={(rest.length ? rest : history).slice(0, 3)} {...{ open, busy }} />
          {!rest.length && !history.length && <p>Ovdje će se prikazati tvoji rezultati.</p>}
        </>
      )}
      {(tab === 1 || tab === 2) && (
        <>
          <div className="heading">
            <div className="eyebrow">{tab === 1 ? 'Dodijeljeni i u toku' : 'Prethodne dodjele'}</div>
            <h1>{tabs[tab][0]}</h1>
          </div>
          {items.length ? (
            <Rows {...{ items, open, busy }} />
          ) : (
            <p className="empty">Ovdje još nema treninga.</p>
          )}
        </>
      )}
      {tab === 3 && (
        <>
          <div className="heading">
            <h1>Moj profil</h1>
          </div>
          <section className="profile">
            <span className="avatar">{initials}</span>
            <h2>
              {user.firstName} {user.lastName}
            </h2>
            <p>{user.email}</p>
            <button className="primary" disabled={busy} onClick={openProgress}>
              Moj napredak <Activity size={18} />
            </button>
            <button className="progressLink" disabled={busy} onClick={openNutrition}>
              Plan ishrane <ChevronRight size={18} />
            </button>
            <button className="progressLink" disabled={busy} onClick={openForm}>
              Moj upitnik <ChevronRight size={18} />
            </button>
            <button className="stop" disabled={busy} onClick={logout}>
              <LogOut size={18} /> Odjavi se
            </button>
          </section>
        </>
      )}
      <nav className="bottom">
        {tabs.map(([label, Icon], i) => (
          <button
            disabled={busy}
            key={label}
            aria-current={tab === i ? 'page' : undefined}
            onClick={() => setTab(i)}
          >
            <Icon size={22} />
            {label}
          </button>
        ))}
      </nav>
    </>
  )
}

function App() {
  const [user, setUser] = useState(null),
    [rows, setRows] = useState([]),
    [detail, setDetail] = useState(null)
  const [tab, setTab] = useState(0),
    [error, setError] = useState(''),
    [busy, setBusy] = useState(false)
  const [uncertain, setUncertain] = useState(false),
    lock = useRef(false)
  const [nutrition, setNutrition] = useState(null)
  const openNutrition = () =>
    run(async () => {
      const plan = await api.nutrition()
      setNutrition({ plan })
    })
  const openPdf = () =>
    run(async () => {
      try {
        const blob = await api.nutritionPdf(nutrition.plan.id)
        setNutrition({ ...nutrition, blob })
      } catch (e) {
        if (e.status === 404) {
          setNutrition({ plan: await api.nutrition() })
          throw new Error('Plan se promijenio. Provjeri posljednju verziju.')
        }
        if (e.status === 401) throw e
        throw new Error('PDF nije dostupan. Pokušaj ponovo ili se obrati treneru.')
      }
    })
  const [progress, setProgress] = useState(null)
  const openProgress = () => run(async () => setProgress(await api.measurements()))
  const saveProgress = (data) =>
    run(async () => {
      try {
        setProgress(await api.recordMeasurement(data))
      } catch (e) {
        if (e.status === 401) throw e
        throw new Error(
          e.status === 400
            ? 'Provjeri datum i mjere.'
            : 'Unos nije potvrđen. Osvježi historiju prije ponovnog slanja.',
        )
      }
    })
  const [form, setForm] = useState(null)
  const openForm = () => run(async () => setForm(await api.questionnaire()))
  const submitForm = (answers) =>
    run(async () => {
      try {
        setForm(await api.submitQuestionnaire(form.version, answers))
      } catch (e) {
        if (e.status === 409) {
          setForm(await api.questionnaire())
          throw new Error('Upitnik je već ažuriran. Provjeri posljednju predaju.')
        }
        if (e.status === 400) throw new Error('Provjeri unesene podatke i saglasnost.')
        throw e
      }
    })
  function reset() {
    setNutrition(null)
    setProgress(null)
    setForm(null)
    api.clear()
    setUser(null)
    setRows([])
    setDetail(null)
    setTab(0)
    setUncertain(false)
  }
  async function run(task) {
    if (lock.current) return
    lock.current = true
    setBusy(true)
    setError('')
    try {
      await task()
    } catch (e) {
      if (e.status === 401) reset()
      setError(e.message)
    } finally {
      lock.current = false
      setBusy(false)
    }
  }
  const login = (email, password) =>
    run(async () => {
      try {
        await api.login(email, password)
      } catch (e) {
        if (e.status === 401) throw Error('Provjeri e-mail, lozinku i status naloga.')
        throw e
      }
      const profile = await api.me()
      setUser(profile)
      setRows(await api.list())
    })
  const logout = () =>
    run(async () => {
      try {
        await api.logout()
      } catch {
        setError('Lokalna sesija je zatvorena. Server nije potvrdio odjavu.')
      } finally {
        reset()
      }
    })
  async function load(id) {
    const data = await api.details(id)
    setDetail(data)
    setUncertain(false)
    setRows((old) => old.map((w) => (w.id === id ? data.workout : w)))
  }
  const open = (id) => run(() => load(id))
  const refresh = () =>
    run(async () => {
      if (detail) await load(detail.workout.id)
      else setRows(await api.list())
    })
  const back = () =>
    run(async () => {
      setDetail(null)
      setUncertain(false)
      setRows(await api.list())
    })
  const change = (cmd) =>
    run(async () => {
      const id = detail.workout.id
      setUncertain(true)
      try {
        await api.change(id, cmd)
      } catch (e) {
        if (e.status !== 401 && e.status !== 404) await load(id)
        throw e
      }
      await load(id)
      window.scrollTo(0, 0)
    })
  useEffect(() => {
    window.scrollTo(0, 0)
  }, [tab, detail?.workout.id, user])
  useEffect(() => {
    if (!user || form || progress || nutrition) return
    function resume() {
      if (!document.hidden) refresh()
    }
    document.addEventListener('visibilitychange', resume)
    return () => document.removeEventListener('visibilitychange', resume)
  }, [user, detail, form, progress, nutrition])
  if (!user) return <Login {...{ login, busy }} message={error} />
  return (
    <main aria-busy={busy}>
      {busy && <div className="loading" role="status" aria-label="Učitavanje" />}
      {error && (
        <div className="error" role="alert">
          {error}
          <button aria-label="Zatvori" onClick={() => setError('')}>
            <X />
          </button>
        </div>
      )}
      {nutrition ? (
        <Nutrition
          {...nutrition}
          busy={busy}
          open={openPdf}
          refresh={openNutrition}
          exit={() => {
            setError('')
            setNutrition(null)
          }}
        />
      ) : progress ? (
        <Progress
          report={progress}
          busy={busy}
          reload={openProgress}
          save={saveProgress}
          exit={() => {
            setProgress(null)
            setError('')
          }}
        />
      ) : form ? (
        <Questionnaire
          key={form.version}
          status={form}
          busy={busy}
          submit={submitForm}
          exit={() => {
            setError('')
            setForm(null)
          }}
        />
      ) : detail ? (
        <Workout data={detail} {...{ back, refresh, busy, change, uncertain }} />
      ) : (
        <Dashboard
          {...{
            tab,
            setTab,
            user,
            rows,
            open,
            busy,
            refresh,
            logout,
            openForm,
            openProgress,
            openNutrition,
          }}
        />
      )}
    </main>
  )
}
createRoot(document.getElementById('root')).render(<App />)
