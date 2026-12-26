import { defineStore } from 'pinia'
import { Storage, resolveAvatarUrl } from '../utils'
import { logger, LogCategory } from '../utils/logger'
import { STORAGE_KEYS, DEFAULT_AVATAR } from '../constants'
import type { User } from '../types'
import { authApi, type SendCodeResponse } from '../api/authApi'
import { useCommunityStore } from './communityStore'

interface UserState {
  user: User | null
  token: string
  refreshToken: string
  isLoading: boolean
  error: string
  isLoaded: boolean
}

const errorMessage = (error: unknown, fallback: string) => {
  if (typeof error === 'object' && error && 'response' in error) {
    const response = (error as { response?: { data?: { message?: string } } }).response
    if (response?.data?.message) return response.data.message
  }
  return fallback
}

export const useUserStore = defineStore('user', {
  state: (): UserState => ({
    user: Storage.get<User>(STORAGE_KEYS.USER),
    token: Storage.get<string>(STORAGE_KEYS.TOKEN, '') ?? '',
    refreshToken: Storage.get<string>(STORAGE_KEYS.REFRESH_TOKEN, '') ?? '',
    isLoading: false,
    error: '',
    isLoaded: false
  }),

  getters: {
    isLoggedIn: state => Boolean(state.token && state.user),
    userInfo: state => state.user,
    userId: state => state.user?.id,
    userAvatar: state => state.user?.avatar ? resolveAvatarUrl(state.user.avatar) : DEFAULT_AVATAR,
    hasMerchantRole: state => Boolean(state.user?.roles?.some(role => ['merchant', 'admin', 'super_admin'].includes(role)))
  },

  actions: {
    async requestCode(phone: string): Promise<SendCodeResponse> {
      this.error = ''
      try {
        return await authApi.sendCode(phone)
      } catch (error) {
        this.error = errorMessage(error, '验证码发送失败，请稍后重试')
        throw error
      }
    },

    async login(phone: string, code: string): Promise<boolean> {
      this.isLoading = true
      this.error = ''
      try {
        const session = await authApi.login(phone, code)
        this.persistSession(session.accessToken, session.refreshToken, session.user)
        this.isLoaded = true
        logger.info(LogCategory.USER, 'User authenticated', { userId: session.user.id, roles: session.user.roles })
        return true
      } catch (error) {
        this.error = errorMessage(error, '登录失败，请检查验证码')
        logger.warn(LogCategory.USER, 'Authentication failed', { message: this.error })
        this.isLoaded = true
        return false
      } finally {
        this.isLoading = false
      }
    },

    logout(): void {
      if (this.refreshToken) authApi.logout(this.refreshToken)
      this.clearUserInfo()
      logger.info(LogCategory.USER, 'User logged out')
    },

    loadUser(): void {
      const token = Storage.get<string>(STORAGE_KEYS.TOKEN, '') ?? ''
      const user = Storage.get<User>(STORAGE_KEYS.USER)
      // v1 的前端伪造 token 不再接受，强制通过后端重新登录。
      if (token.startsWith('test-token-')) {
        this.clearUserInfo()
      } else if (token && user) {
        this.token = token
        this.refreshToken = Storage.get<string>(STORAGE_KEYS.REFRESH_TOKEN, '') ?? ''
        this.user = user
      }
      this.isLoaded = true
    },

    clearUserInfo(): void {
      this.user = null
      this.token = ''
      this.refreshToken = ''
      Storage.remove(STORAGE_KEYS.USER)
      Storage.remove(STORAGE_KEYS.TOKEN)
      Storage.remove(STORAGE_KEYS.REFRESH_TOKEN)
    },

    persistSession(accessToken: string, refreshToken: string, user: User): void {
      this.user = user
      this.token = accessToken
      this.refreshToken = refreshToken
      Storage.set(STORAGE_KEYS.USER, user)
      Storage.set(STORAGE_KEYS.TOKEN, accessToken)
      Storage.set(STORAGE_KEYS.REFRESH_TOKEN, refreshToken)
    },

    updateUserInfo(updates: Partial<User>): boolean {
      if (!this.user) return false
      this.user = { ...this.user, ...updates }
      Storage.set(STORAGE_KEYS.USER, this.user)
      if (updates.nickname || updates.avatar) {
        const communityStore = useCommunityStore()
        if (this.user.id) {
          communityStore.posts = communityStore.posts.map(post => {
            if (post.userId === this.user!.id) {
              return {
                ...post,
                nickname: updates.nickname ?? post.nickname,
                avatar: updates.avatar ?? post.avatar,
                comments: post.comments?.map(comment => comment.userId === this.user!.id
                  ? { ...comment, nickname: updates.nickname ?? comment.nickname, avatar: updates.avatar ?? comment.avatar }
                  : comment)
              }
            }
            return post
          })
          communityStore.saveData()
        }
      }
      return true
    },

    uploadAvatar(avatarUrl: string): boolean {
      if (!avatarUrl) return false
      const separator = avatarUrl.includes('?') ? '&' : '?'
      return this.updateUserInfo({ avatar: `${avatarUrl}${separator}t=${Date.now()}` })
    },

    updateNickname(nickname: string): boolean {
      return this.updateUserInfo({ nickname })
    },

    clearError(): void {
      this.error = ''
    }
  }
})
