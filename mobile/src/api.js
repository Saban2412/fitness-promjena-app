// Each tab owns a single in-memory session. Never persist credentials in browser storage.
export class ApiError extends Error {
  constructor(status) {
    super(
      {
        401: 'Sesija je istekla ili je pristup ograničen. Prijavi se ponovo.',
        404: 'Trening više nije dostupan.',
        409: 'Status se promijenio. Provjeri trenutno stanje.',
        503: 'Server trenutno nije dostupan.',
      }[status] || 'Veza sa serverom nije uspjela. Provjeri vezu i osvježi podatke.',
    )
    this.status = status
  }
}

export function createApi(send = fetch) {
  let tokens, rotating
  async function request(path, method, data, access, binary = false) {
    try {
      const response = await send('/api/v1' + path, {
        method,
        credentials: 'omit',
        cache: 'no-store',
        signal: AbortSignal.timeout(15000),
        headers: {
          ...(access && { Authorization: 'Bearer ' + access }),
          ...(data && { 'Content-Type': 'application/json' }),
        },
        body: data ? JSON.stringify(data) : undefined,
      })
      if (!response.ok) throw new ApiError(response.status)
      if (binary) {
        if (response.headers.get('content-type')?.split(';')[0] !== 'application/pdf')
          throw new ApiError(503)
        return response.blob()
      }
      return response.status === 204 ? null : await response.json()
    } catch (error) {
      throw error instanceof ApiError ? error : new ApiError(0)
    }
  }

  async function call(path, method = 'GET', data = null, binary = false) {
    const original = tokens
    if (!original) throw new ApiError(401)
    try {
      return await request(path, method, data, original.accessToken, binary)
    } catch (error) {
      if (error.status !== 401) throw error
      if (tokens === original) {
        rotating ??= request('/auth/refresh', 'POST', { refreshToken: original.refreshToken })
          .then((pair) => {
            if (tokens === original) tokens = pair
          })
          .catch((e) => {
            if (e.status === 401) tokens = null
            throw e
          })
          .finally(() => {
            rotating = null
          })
        await rotating
      }
      if (!tokens) throw new ApiError(401)
      return request(path, method, data, tokens.accessToken, binary)
    }
  }

  return {
    requestReset: (email) => request("/auth/password-reset/request", "POST", { email }),
    confirmReset: (email, pin, password) =>
      request("/auth/password-reset/confirm", "POST", { email, pin, password }),
    requestActivation: (code, email) => request('/auth/activation/request', 'POST', { code, email }),
    confirmActivation: (code, email, pin, password) =>
      request('/auth/activation/confirm', 'POST', { code, email, pin, password }),
    async login(email, password) {
      tokens = await request('/auth/login', 'POST', { email: email.trim(), password })
    },
    async logout() {
      try {
        if (tokens) await call('/auth/logout', 'POST')
      } finally {
        tokens = null
      }
    },
    clear() {
      tokens = null
    },
    nutrition: () => call('/nutrition-plans/current'),
    nutritionPdf: (id) => call('/nutrition-plans/' + id + '/pdf', 'GET', null, true),
    measurements: () => call('/measurements'),
    recordMeasurement: (data) => call('/measurements', 'POST', data),
    questionnaire: () => call('/questionnaire'),
    submitQuestionnaire: (version, answers) => call('/questionnaire', 'POST', { version, answers }),
    me: () => call('/auth/me'),
    list: () => call('/workouts'),
    details: (id) => call('/workouts/' + id),
    change: (id, action) => call('/workouts/' + id + '/' + action, 'POST'),
  }
}
