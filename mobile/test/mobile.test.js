import { parseMeasures } from '../src/measurements.js'
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { group, video, duration } from '../src/workouts.js'
import { createApi } from '../src/api.js'

test('active, today, upcoming, remaining and history', () => {
  const rows = [
    'ASSIGNED',
    'ASSIGNED',
    'ASSIGNED',
    'IN_PROGRESS',
    'STOPPED',
    'COMPLETED',
    'CANCELLED',
  ].map((status, id) => ({ id, status, scheduledAt: new Date(2026, 4, id + 1, 12) }))
  const data = group(rows, new Date(2026, 4, 2))
  assert.deepEqual(
    data.open.map((w) => w.id),
    [3, 1, 2, 0],
  )
  assert.deepEqual(
    data.history.map((w) => w.id),
    [6, 5, 4],
  )
})
test('duration uses actual timestamps, not elapsed render ticks', () => {
  assert.equal(duration('2026-05-01T12:00:00Z', '2026-05-01T13:02:03Z'), '01:02:03')
  assert.equal(duration(10000, 0), '00:00:00')
})
test('reject non-HTTPS video links', () => {
  assert.equal(video('javascript:alert(1)'), null)
  assert.equal(video(null), null)
  assert.equal(video('https://example.com/video'), 'https://example.com/video')
})
const pair = { accessToken: 'old', refreshToken: 'refresh' }
const denied = () => new Response(null, { status: 401 })
test('concurrent requests share a single refresh and retry with the new token', async () => {
  let count = 0
  const api = createApi(async (url, o) => {
    if (url.endsWith('/login')) return Response.json(pair)
    if (url.endsWith('/refresh')) {
      count++
      return Response.json({ ...pair, accessToken: 'new' })
    }
    return o.headers.Authorization === 'Bearer new' ? Response.json([]) : denied()
  })
  await api.login('a', 'b')
  assert.deepEqual(await Promise.all([api.list(), api.list()]), [[], []])
  assert.equal(count, 1)
})
test('blocked account loses its local session', async () => {
  let count = 0
  const api = createApi(async (url) => {
    count++
    return url.endsWith('/login') ? Response.json(pair) : denied()
  })
  await api.login('a', 'b')
  await assert.rejects(api.me(), { status: 401 })
  await assert.rejects(api.list(), { status: 401 })
  assert.equal(count, 3)
})
test('409 does not resubmit a status change', async () => {
  let count = 0
  const api = createApi(async (url) => {
    count++
    return url.endsWith('/login') ? Response.json(pair) : new Response(null, { status: 409 })
  })
  await api.login('a', 'b')
  await assert.rejects(api.change(5, 'stop'), { status: 409 })
  assert.equal(count, 2)
})

test('logout clears credentials even on network failure', async () => {
  const api = createApi(async (url) => {
    if (url.endsWith('/login')) return Response.json(pair)
    throw Error('offline')
  })
  await api.login('a', 'b')
  await assert.rejects(api.logout(), { status: 0 })
  await assert.rejects(api.me(), { status: 401 })
})

test('activation keeps the password out of the request step and creates no session', async () => {
  const requests = []
  const api = createApi(async (url, options) => {
    requests.push({ url, options })
    return requests.length === 1
      ? Response.json({ status: 'sent' }, { status: 202 })
      : new Response(null, { status: 204 })
  })
  const code = 'invite',
    email = 'test@example.com',
    pin = '123456ABCDEF',
    password = 'example password'
  await api.requestActivation(code, email)
  await api.confirmActivation(code, email, pin, password)
  assert.deepEqual(
    requests.map((r) => r.url),
    ['/api/v1/auth/activation/request', '/api/v1/auth/activation/confirm'],
  )
  assert.deepEqual(
    requests.map((r) => JSON.parse(r.options.body)),
    [
      { code, email },
      { code, email, pin, password },
    ],
  )
  for (const { options } of requests) {
    assert.equal(options.method, 'POST')
    assert.equal(options.headers.Authorization, undefined)
    assert.equal(options.credentials, 'omit')
  }
  await assert.rejects(api.me(), { status: 401 })
})

test('activation errors never trigger refresh or retry', async () => {
  for (const status of [400, 409, 429, 503]) {
    let calls = 0
    const api = createApi(async () => {
      calls++
      return new Response(null, { status })
    })
    await assert.rejects(api.requestActivation('invite', 'user@example.com'), { status })
    assert.equal(calls, 1)
  }
})

test('questionnaire is scoped to the session and preserves answers on token refresh', async () => {
  const calls = []
  const api = createApi(async (url, options) => {
    if (url.endsWith('/login')) return Response.json(pair)
    if (url.endsWith('/refresh')) return Response.json({ ...pair, accessToken: 'new' })
    assert.equal(url, '/api/v1/questionnaire')
    assert.equal(options.cache, 'no-store')
    if (options.method === 'GET') return Response.json({ version: 0 })
    calls.push(JSON.parse(options.body))
    return options.headers.Authorization === 'Bearer new' ? Response.json({ version: 7 }) : denied()
  })
  await assert.rejects(api.questionnaire(), { status: 401 })
  await api.login('a', 'b')
  const { version } = await api.questionnaire()
  const answers = { consent: true, heart: false }
  assert.deepEqual(await api.submitQuestionnaire(version, answers), { version: 7 })
  assert.deepEqual(calls, [
    { version, answers },
    { version, answers },
  ])
})

test('an outdated questionnaire cannot silently replace the current submission', async () => {
  let calls = 0
  const api = createApi(async (url) => {
    if (url.endsWith('/login')) return Response.json(pair)
    calls++
    return new Response(null, { status: 409 })
  })
  await api.login('a', 'b')
  await assert.rejects(api.submitQuestionnaire(1, {}), { status: 409 })
  assert.equal(calls, 1)
})

const measures = [
  { key: 'weightKg', unit: 'kg', label: 'Težina' },
  { key: 'armCm', unit: 'cm', label: 'Nadlaktica' },
]
const today = '2026-12-30'
test('measurements accept decimal commas and omit blank fields', () => {
  assert.deepEqual(parseMeasures(today, today, measures, { weightKg: '82,25', armCm: '' }), {
    date: today,
    weightKg: 82.25,
  })
  assert.deepEqual(parseMeasures(today, today, measures, { armCm: '35.8' }), {
    date: today,
    armCm: 35.8,
  })
})
test('invalid dates, empty entries and excess precision are rejected', () => {
  for (const input of [
    {},
    { weightKg: '19' },
    { weightKg: '80.123' },
    { armCm: '33.56' },
    { armCm: '0' },
    { armCm: '-2' },
    { armCm: '3e1' },
  ])
    assert.throws(() => parseMeasures(today, today, measures, input))
  assert.throws(() => parseMeasures('2027-01-01', today, measures, { weightKg: '82' }))
})
test('measurement requests require an active session and use no client id', async () => {
  const calls = []
  const api = createApi(async (url, opt) => {
    if (url.endsWith('/login')) return Response.json(pair)
    calls.push([url, opt.method, opt.headers.Authorization, opt.body])
    return Response.json({ history: [] })
  })
  await assert.rejects(api.measurements(), { status: 401 })
  await api.login('a', 'b')
  await api.measurements()
  const entry = { date: today, waistCm: 85 }
  await api.recordMeasurement(entry)
  assert.deepEqual(calls, [
    ['/api/v1/measurements', 'GET', 'Bearer old', undefined],
    ['/api/v1/measurements', 'POST', 'Bearer old', JSON.stringify(entry)],
  ])
})

test('nutrition PDF keeps its bytes and authorization after a token refresh', async () => {
  const bytes = new Uint8Array([37, 80, 68, 70, 45, 255])
  const api = createApi(async (url, options) => {
    if (url.endsWith('/login')) return Response.json(pair)
    if (url.endsWith('/refresh')) return Response.json({ ...pair, accessToken: 'new' })
    if (url.endsWith('/current')) return new Response(null, { status: 204 })
    assert.equal(url, '/api/v1/nutrition-plans/45/pdf')
    assert.equal(options.cache, 'no-store')
    if (options.headers.Authorization !== 'Bearer new') return denied()
    return new Response(bytes, { headers: { 'Content-Type': 'application/pdf' } })
  })
  await assert.rejects(api.nutrition(), { status: 401 })
  await api.login('a', 'b')
  assert.equal(await api.nutrition(), null)
  const file = await api.nutritionPdf(45)
  assert.deepEqual(new Uint8Array(await file.arrayBuffer()), bytes)
})
test('nutrition PDF rejects missing files and unexpected content', async () => {
  const api = createApi(async (url) =>
    url.endsWith('/login')
      ? Response.json(pair)
      : url.endsWith('1/pdf')
        ? new Response(null, { status: 404 })
        : Response.json({}),
  )
  await api.login('a', 'b')
  await assert.rejects(api.nutritionPdf(1), { status: 404 })
  await assert.rejects(api.nutritionPdf(2), { status: 503 })
})

test('password reset sends PIN as text and keeps credentials out of URLs', async () => {
  const calls = []
  const api = createApi(async (url, options) => {
    calls.push([url, options])
    return new Response(null, { status: 204 })
  })
  await api.requestReset('client@example.com')
  await api.confirmReset('client@example.com', '001234', 'A new password for testing')
  assert.deepEqual(calls.map(([url]) => url), [
    '/api/v1/auth/password-reset/request',
    '/api/v1/auth/password-reset/confirm',
  ])
  assert.equal(JSON.parse(calls[1][1].body).pin, '001234')
  for (const [, options] of calls) {
    assert.equal(options.method, 'POST')
    assert.equal(options.headers.Authorization, undefined)
  }
})
