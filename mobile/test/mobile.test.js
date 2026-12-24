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
