import axios, { type AxiosRequestConfig, type InternalAxiosRequestConfig } from 'axios'
import { Storage } from '../utils/storage'
import { STORAGE_KEYS } from '../constants'

const http = axios.create({
  baseURL: '',
  timeout: 40000,
  headers: { 'Content-Type': 'application/json' }
})

http.interceptors.request.use(config => {
  const token = Storage.get<string>(STORAGE_KEYS.TOKEN, '')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

let refreshPromise: Promise<string> | null = null

async function refreshAccessToken(): Promise<string> {
  const refreshToken = Storage.get<string>(STORAGE_KEYS.REFRESH_TOKEN, '')
  if (!refreshToken) throw new Error('No refresh token')
  const response = await axios.post('/api/auth/refresh', { refreshToken }, { timeout: 15000 })
  const session = response.data
  Storage.set(STORAGE_KEYS.TOKEN, session.accessToken)
  Storage.set(STORAGE_KEYS.REFRESH_TOKEN, session.refreshToken)
  Storage.set(STORAGE_KEYS.USER, session.user)
  return session.accessToken
}

http.interceptors.response.use(
  response => response.data,
  async error => {
    const originalRequest = error.config as (InternalAxiosRequestConfig & { _retry?: boolean }) | undefined
    const isAuthRequest = originalRequest?.url?.startsWith('/api/auth/')
    if (error.response?.status === 401 && originalRequest && !originalRequest._retry && !isAuthRequest) {
      originalRequest._retry = true
      try {
        refreshPromise ??= refreshAccessToken().finally(() => { refreshPromise = null })
        const token = await refreshPromise
        originalRequest.headers.Authorization = `Bearer ${token}`
        return api(originalRequest)
      } catch (refreshError) {
        Storage.remove(STORAGE_KEYS.TOKEN)
        Storage.remove(STORAGE_KEYS.REFRESH_TOKEN)
        Storage.remove(STORAGE_KEYS.USER)
        return Promise.reject(refreshError)
      }
    }
    if (import.meta.env.DEV) {
      console.warn(`[API] ${originalRequest?.method?.toUpperCase()} ${originalRequest?.url}`, error.response?.data ?? error.message)
    }
    return Promise.reject(error)
  }
)

interface ApiClient {
  <T = unknown>(config: AxiosRequestConfig): Promise<T>
  get<T = any>(url: string, config?: AxiosRequestConfig): Promise<T>
  delete<T = any>(url: string, config?: AxiosRequestConfig): Promise<T>
  post<T = any>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T>
  put<T = any>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T>
  patch<T = any>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T>
}

const api = http as unknown as ApiClient
export default api
