import api from './index'
import type { User } from '../types'

export interface AuthResponse {
  accessToken: string
  refreshToken: string
  tokenType: string
  expiresIn: number
  user: User & { roles: string[] }
}

export interface SendCodeResponse {
  expiresInSeconds: number
  devCode?: string
}

export const authApi = {
  async sendCode(phone: string): Promise<SendCodeResponse> {
    return await api.post('/api/auth/code', { phone }) as SendCodeResponse
  },
  async login(phone: string, code: string): Promise<AuthResponse> {
    return await api.post('/api/auth/login', { phone, code }) as AuthResponse
  },
  logout(refreshToken: string): void {
    void api.post('/api/auth/logout', { refreshToken }).catch(() => undefined)
  }
}
