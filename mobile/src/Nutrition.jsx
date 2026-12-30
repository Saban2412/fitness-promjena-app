import React, { useEffect, useRef, useState } from 'react'
import {
  ArrowLeft,
  ArrowRight,
  RefreshCw,
  FileText,
  Download,
  ChevronLeft,
  ChevronRight,
  ZoomIn,
  ZoomOut,
  Utensils,
} from 'lucide-react'
import './nutrition.css'

function Viewer({ blob }) {
  const [doc, setDoc] = useState(null)
  const [url, setUrl] = useState('')
  const [number, turn] = useState(1)
  const [zoom, resize] = useState(1)
  const [failed, fail] = useState(false)
  const [loading, load] = useState(true)
  const canvas = useRef(null)
  const view = useRef(null)
  useEffect(() => {
    let active = true,
      task
    const object = URL.createObjectURL(blob)
    setUrl(object)
    async function init() {
      try {
        const [pdf, worker, bytes] = await Promise.all([
          import('pdfjs-dist'),
          import('pdfjs-dist/build/pdf.worker.min.mjs?url'),
          blob.arrayBuffer(),
        ])
        if (!active) return
        pdf.GlobalWorkerOptions.workerSrc = worker.default
        task = pdf.getDocument({ data: new Uint8Array(bytes), useSystemFonts: true })
        const file = await task.promise
        if (active) setDoc(file)
      } catch {
        if (active) fail(true)
      }
    }
    init()
    return () => {
      active = false
      task?.destroy()
      URL.revokeObjectURL(object)
    }
  }, [blob])
  useEffect(() => {
    if (!doc) return
    let active = true,
      job
    async function show() {
      load(true)
      try {
        const page = await doc.getPage(number)
        if (!active) return
        const base = page.getViewport({ scale: 1 })
        const width = Math.max(view.current.clientWidth, 300) * zoom
        const scale = Math.min((width * 2) / base.width, 3000 / Math.max(base.width, base.height))
        const box = page.getViewport({ scale })
        const node = canvas.current
        node.width = Math.ceil(box.width)
        node.height = Math.ceil(box.height)
        node.style.width = zoom * 100 + '%'
        view.current.scrollTo(0, 0)
        job = page.render({ canvasContext: node.getContext('2d'), viewport: box })
        await job.promise
        if (active) load(false)
      } catch {
        if (active) fail(true)
      }
    }
    show()
    return () => {
      active = false
      job?.cancel()
    }
  }, [doc, number, zoom])
  return (
    <>
      {!failed && (
        <>
          <div className="planTools">
            <button
              aria-label="Prethodna stranica"
              disabled={!doc || number <= 1}
              onClick={() => turn(number - 1)}
            >
              <ChevronLeft />
            </button>
            <span>
              {number} / {doc?.numPages ?? '…'}
            </span>
            <button
              aria-label="Sljedeća stranica"
              disabled={!doc || number >= doc.numPages}
              onClick={() => turn(number + 1)}
            >
              <ChevronRight />
            </button>
            <button aria-label="Umanji" disabled={zoom <= 1} onClick={() => resize(zoom - 0.5)}>
              <ZoomOut />
            </button>
            <button aria-label="Uvećaj" disabled={zoom >= 3} onClick={() => resize(zoom + 0.5)}>
              <ZoomIn />
            </button>
          </div>
          {loading && <p role="status">Otvaranje dokumenta…</p>}
          <div className="planPaper" ref={view}>
            <canvas ref={canvas} aria-label={'Plan ishrane, stranica ' + number} />
          </div>
        </>
      )}
      {failed && (
        <p role="alert">Pregled nije dostupan u ovom pregledniku. Preuzmi PDF i otvori ga na uređaju.</p>
      )}
      {url && (
        <a href={url} download="plan-ishrane.pdf" className="progressLink">
          <Download size={18} /> Preuzmi PDF
        </a>
      )}
    </>
  )
}

export function Nutrition({ plan, blob, busy, open, refresh, exit }) {
  useEffect(() => {
    window.scrollTo(0, 0)
  }, [])
  const date = plan && new Date(plan.uploadedAt)
  return (
    <section className="plan">
      <header>
        <button disabled={busy} onClick={exit}>
          <ArrowLeft size={18} />
          Profil
        </button>
        <button className="icon" aria-label="Osvježi plan" disabled={busy} onClick={refresh}>
          <RefreshCw size={18} />
        </button>
      </header>
      <div className="eyebrow">Prehrana</div>
      <h1>Plan ishrane</h1>
      {plan ? (
        <>
          <div className="planInfo">
            <FileText size={26} />
            <div>
              <strong>{plan.name}</strong>
              <small>
                PDF · {Math.ceil(plan.sizeBytes / 1024)} KB · {date.getDate()}.{date.getMonth() + 1}.
                {date.getFullYear()}.
              </small>
            </div>
          </div>
          {blob ? (
            <Viewer blob={blob} />
          ) : (
            <button className="primary" disabled={busy} onClick={open}>
              Otvori plan <ArrowRight size={19} />
            </button>
          )}
        </>
      ) : (
        <div className="noPlan">
          <Utensils size={34} />
          <h2>Još nema plana</h2>
          <p>Ovdje ćeš pronaći PDF kada ti trener dodijeli plan ishrane.</p>
        </div>
      )}
    </section>
  )
}
