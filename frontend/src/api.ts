import axios from 'axios'

export const api = axios.create({ baseURL: '/api' })
export const signIn = (token: string) => { api.defaults.headers.common.Authorization = `Bearer ${token}` }
const refresh = () => api.post('/auth/refresh').then(r => signIn(r.data.accessToken))
// restore the session once per page load (refresh tokens are single use)
export const session = refresh().catch(() => {})
let pending: Promise<void> | null = null
api.interceptors.response.use(undefined, async error => {
  const request = error.config
  if (error.response?.status !== 401 || request.retried || request.url.startsWith('/auth/')) throw error
  request.retried = true
  pending ??= refresh().finally(() => { pending = null })
  await pending
  request.headers.Authorization = api.defaults.headers.common.Authorization
  return api(request)
})
export const message = (e: unknown) => (axios.isAxiosError(e) && e.response?.data?.detail) || 'Something went wrong. Try again.'
