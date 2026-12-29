import React, { useEffect, useState } from 'react'
import { ArrowLeft, ArrowRight, KeyRound, Mail, MailCheck, ShieldCheck } from 'lucide-react'
import { Password } from './Activation'
import { Brand } from './Brand'

export function PasswordReset({ api, back, success }) {
  const [email, setEmail] = useState('')
  const [verify, setVerify] = useState(false)
  const [pin, setPin] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [seconds, setSeconds] = useState(0)

  useEffect(() => {
    if (!seconds) return
    const timer = setTimeout(() => setSeconds(seconds - 1), 1000)
    return () => clearTimeout(timer)
  }, [seconds])

  async function submit(event) {
    event.preventDefault()
    if (busy) return
    const confirm = verify && event.currentTarget.tagName === 'FORM'
    const data = confirm ? new FormData(event.currentTarget) : null
    setBusy(true)
    setError('')
    try {
      if (!confirm) {
        await api.requestReset(email.trim())
        setPin('')
        setSeconds(60)
        setVerify(true)
        return
      }
      const password = data.get('password')
      const length = Array.from(password).length
      if (length < 15 || length > 128 || !password.trim())
        return setError('Lozinka mora imati između 15 i 128 znakova.')
      if (password !== data.get('repeat')) return setError('Lozinke se ne podudaraju.')
      await api.confirmReset(email.trim(), pin, password)
      success(email.trim())
    } catch (e) {
      if (e.status === 429) setError('Previše pokušaja. Pokušaj ponovo za minutu.')
      else if (e.status === 400)
        setError(confirm ? 'Provjeri posljednji kod i unesi lozinku različitu od stare.' : 'Provjeri e-mail adresu.')
      else setError(e.message)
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
      <h1>{verify ? 'Nova lozinka' : 'Obnova lozinke'}</h1>
      <p role="status">
        {verify ? (
          <>Ako postoji aktivan nalog za <strong>{email.trim()}</strong>, kod će stići e-mailom.
            Vrijedi 10 minuta. Odaberi lozinku različitu od stare. Promjena će te odjaviti sa svih uređaja.</>
        ) : 'Unesi e-mail adresu koju koristiš za prijavu. Poslat ćemo ti jednokratni kod.'}
      </p>
      <form key={String(verify)} onSubmit={submit}>
        {verify ? (
          <>
            <label htmlFor="pin">Kod iz e-maila</label>
            <div className="input">
              <KeyRound />
              <input id="pin" type="text" inputMode="numeric" autoComplete="one-time-code"
                pattern="[0-9]{6}" placeholder="6 cifara" required readOnly={busy}
                value={pin} onChange={(e) => setPin(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))} />
            </div>
            <button className="resend" type="button" onClick={submit} disabled={busy || seconds > 0}>
              Pošalji ponovo{seconds > 0 ? ' za ' + seconds + ' s' : ''}
            </button>
            <Password id="password" title="Nova lozinka" />
            <Password id="repeat" title="Potvrda lozinke" />
          </>
        ) : (
          <>
            <label htmlFor="resetEmail">E-mail adresa</label>
            <div className="input">
              <Mail />
              <input id="resetEmail" type="email" autoComplete="email" placeholder="ime@primjer.ba"
                maxLength={255} required value={email} readOnly={busy} onChange={(e) => setEmail(e.target.value)} />
            </div>
          </>
        )}
        {error && <div role="alert">{error}</div>}
        <button className="primary" disabled={busy}>
          {busy ? 'Obrada…' : verify ? 'Sačuvaj lozinku' : 'Pošalji kod'} <ArrowRight size={20} />
        </button>
      </form>
      <button className="activateLink" disabled={busy} onClick={() => {
        if (!verify) return back()
        setError('')
        setPin('')
        setVerify(false)
      }}>
        <ArrowLeft size={17} /> {verify ? 'Promijeni adresu' : 'Nazad na prijavu'}
      </button>
    </main>
  )
}
