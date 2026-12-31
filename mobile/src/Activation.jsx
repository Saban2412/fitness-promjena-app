import React, { useEffect, useState } from 'react'
import {
  ArrowLeft,
  ArrowRight,
  Eye,
  EyeOff,
  KeyRound,
  LockKeyhole,
  Mail,
  MailCheck,
  ShieldCheck,
} from 'lucide-react'
import { Brand } from './Brand'

export function Password({ id, title }) {
  const [visible, show] = useState(false)
  return (
    <>
      <label htmlFor={id}>{title}</label>
      <div className="input">
        <LockKeyhole />
        <input
          id={id}
          name={id}
          type={visible ? 'text' : 'password'}
          autoComplete="new-password"
          placeholder={id === 'password' ? '15 do 128 znakova' : 'Ponovi lozinku'}
          required
        />
        <button
          type="button"
          aria-label={(visible ? 'Sakrij' : 'Prikaži') + ' – ' + title}
          onClick={() => show(!visible)}
        >
          {visible ? <EyeOff /> : <Eye />}
        </button>
      </div>
    </>
  )
}

export function Activation({ api, back, success }) {
  const [email, setEmail] = useState('')
  const [code, setCode] = useState('')
  const [verify, setVerify] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [limited, setLimited] = useState(false)
  const [seconds, setSeconds] = useState(0)
  const [pin, setPin] = useState('')
  useEffect(() => {
    if (!seconds) return
    const timer = setTimeout(() => setSeconds(seconds - 1), 1000)
    return () => clearTimeout(timer)
  }, [seconds])
  async function send() {
    if (busy) return
    setBusy(true)
    setError('')
    setNotice('')
    try {
      await api.requestActivation(code.trim(), email.trim())
      setLimited(false)
      setPin('')
      setVerify(true)
      setSeconds(60)
      if (verify) setNotice('Novi kod je poslan. Koristi posljednju poruku.')
    } catch (e) {
      if (e.status === 429) {
        setLimited(true)
        setVerify(true)
        setSeconds(60)
        setNotice('Kod je već zatražen. Ako si promijenio adresu, sačekaj pa zatraži novi kod.')
      } else
        setError(
          e.status === 400
            ? 'Provjeri adresu i kod trenera. Za novi poziv se obrati treneru.'
            : 'Slanje nije uspjelo. Pokušaj ponovo.',
        )
    } finally {
      setBusy(false)
    }
  }
  async function submit(e) {
    e.preventDefault()
    if (busy) return
    if (!verify) return send()
    setError('')
    setNotice('')
    const data = new FormData(e.currentTarget)
    const password = data.get('password')
    if (!/^[A-F0-9]{12}$/.test(pin)) return setError('Unesi svih 12 znakova iz poruke.')
    if (!password.trim() || [...password].length < 15 || [...password].length > 128)
      return setError('Lozinka mora imati 15 do 128 znakova.')
    if (password !== data.get('repeat')) return setError('Lozinke se ne podudaraju.')
    setBusy(true)
    try {
      await api.confirmActivation(code.trim(), email.trim(), pin, password)
      success(email.trim())
    } catch (e) {
      setError(
        e.status === 409
          ? 'Adresa je zauzeta. Vrati se i unesi drugu adresu.'
          : e.status === 400
            ? 'Provjeri kod iz poruke i poziv trenera. Nakon pet grešaka zatraži novi kod.'
            : 'Potvrda nije uspjela. Provjeri vezu i pokušaj ponovo.',
      )
    } finally {
      setBusy(false)
    }
  }
  return (
    <main className="login activation">
      <Brand />
      <div className="activationSteps" aria-hidden="true">
        <span />
        <span className={verify ? 'filled' : ''} />
      </div>
      <div className="activationStage">
        {verify ? <MailCheck /> : <ShieldCheck />} KORAK {verify ? '02' : '01'} / 02
      </div>
      <h1>{verify ? 'Provjeri e-mail' : 'Aktiviraj nalog'}</h1>
      <p>
        {verify ? (
          <>
            {limited ? 'Provjeri adresu' : 'Kod smo poslali na'} <strong>{email.trim()}</strong>. Vrijedi
            10 minuta.
          </>
        ) : (
          'Unesi kod koji ti je dao trener i e-mail adresu koju ćeš koristiti za prijavu.'
        )}
      </p>
      <form key={String(verify)} onSubmit={submit}>
        {verify ? (
          <>
            <label htmlFor="pin">Kod iz e-maila</label>
            <div className="input">
              <KeyRound />
              <input
                id="pin"
                placeholder="12 znakova"
                autoComplete="one-time-code"
                spellCheck={false}
                required
                value={pin}
                onChange={(e) => setPin(e.target.value.replace(/\s/g, '').toUpperCase())}
                readOnly={busy}
              />
            </div>
            <button className="resend" type="button" disabled={busy || seconds > 0} onClick={send}>
              Pošalji ponovo{seconds > 0 ? ' za ' + seconds + ' s' : ''}
            </button>
            <Password id="password" title="Nova lozinka" />
            <Password id="repeat" title="Potvrda lozinke" />
          </>
        ) : (
          <>
            <label htmlFor="invite">Aktivacijski kod trenera</label>
            <div className="input">
              <KeyRound />
              <input
                id="invite"
                value={code}
                onChange={(e) => setCode(e.target.value)}
                autoCapitalize="none"
                autoComplete="off"
                spellCheck={false}
                placeholder="Zalijepi kod trenera"
                maxLength={54}
                readOnly={busy}
                required
              />
            </div>
            <label htmlFor="address">E-mail adresa</label>
            <div className="input">
              <Mail />
              <input
                id="address"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                type="email"
                autoComplete="email"
                placeholder="ime@primjer.ba"
                maxLength={255}
                readOnly={busy}
                required
              />
            </div>
          </>
        )}
        {notice && <p role="status">{notice}</p>}
        {error && <div role="alert">{error}</div>}
        <button disabled={busy} className="primary">
          {busy ? 'Obrada…' : verify ? 'Aktiviraj nalog' : 'Pošalji kod'} <ArrowRight size={20} />
        </button>
      </form>
      <button
        className="activateLink"
        disabled={busy}
        onClick={() => {
          if (!verify) return back()
          setVerify(false)
          setNotice('')
          setError('')
          setPin('')
        }}
      >
        <ArrowLeft size={17} />
        {verify ? 'Promijeni podatke' : 'Nazad na prijavu'}
      </button>
    </main>
  )
}
