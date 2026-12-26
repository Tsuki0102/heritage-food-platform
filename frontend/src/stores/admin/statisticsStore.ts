import { defineStore } from 'pinia'
import { logger, LogCategory } from '../../utils/logger'
import api from '../../api'

interface Overview {
  totalUsers: number
  totalFoods: number
  totalStores: number
  totalPosts: number
  totalComments: number
  totalCollections: number
  userCount: number
  foodCount: number
  storeCount: number
  postCount: number
  commentCount: number
  collectionCount: number
  userGrowthRate: number
  foodGrowthRate: number
  storeGrowthRate: number
  postGrowthRate: number
  commentGrowthRate: number
  collectionGrowthRate: number
}

interface GrowthRates {
  userGrowthRate: number
  foodGrowthRate: number
  storeGrowthRate: number
  postGrowthRate: number
  commentGrowthRate: number
  collectionGrowthRate: number
}

interface StatisticsState {
  overview: Overview
  growthRates: GrowthRates
  userTrend: Array<{ date: string; count: number; month?: string }>
  foodCategory: Array<{ category: string; count: number }>
  userRegion: Array<{ region: string; count: number }>
  activityData: Array<{ hour: number; count: number }>
  topFoods: Array<{
    rank: number
    name: string
    category: string
    likes: number
    comments: number
    collections: number
    views?: number
  }>
  loading: boolean
  error: string
  dateRange: [Date, Date]
}

const emptyGrowthRates = (): GrowthRates => ({
  userGrowthRate: 0,
  foodGrowthRate: 0,
  storeGrowthRate: 0,
  postGrowthRate: 0,
  commentGrowthRate: 0,
  collectionGrowthRate: 0
})

const emptyOverview = (): Overview => ({
  totalUsers: 0,
  totalFoods: 0,
  totalStores: 0,
  totalPosts: 0,
  totalComments: 0,
  totalCollections: 0,
  userCount: 0,
  foodCount: 0,
  storeCount: 0,
  postCount: 0,
  commentCount: 0,
  collectionCount: 0,
  ...emptyGrowthRates()
})

function readList<T>(response: unknown): T[] {
  if (Array.isArray(response)) return response as T[]
  if (response && typeof response === 'object' && Array.isArray((response as { data?: unknown }).data)) {
    return (response as { data: T[] }).data
  }
  throw new Error('统计接口返回格式不正确')
}

function readOverview(response: unknown): { overview: Partial<Overview>; growthRates: Partial<GrowthRates> } {
  if (!response || typeof response !== 'object') throw new Error('统计概览返回格式不正确')
  const data = response as { overview?: Partial<Overview>; growthRates?: Partial<GrowthRates> }
  if (!data.overview) throw new Error('统计概览缺少 overview')
  return { overview: data.overview, growthRates: data.growthRates || {} }
}

export const useStatisticsStore = defineStore('statistics', {
  state: (): StatisticsState => ({
    overview: emptyOverview(),
    growthRates: emptyGrowthRates(),
    userTrend: [],
    foodCategory: [],
    userRegion: [],
    activityData: [],
    topFoods: [],
    loading: false,
    error: '',
    dateRange: [new Date(Date.now() - 30 * 24 * 60 * 60 * 1000), new Date()]
  }),

  getters: {
    getTotalData: (state) => state.overview.totalUsers + state.overview.totalFoods
      + state.overview.totalStores + state.overview.totalPosts
      + state.overview.totalComments + state.overview.totalCollections
  },

  actions: {
    validateData() {
      for (const [key, value] of Object.entries(this.overview)) {
        if (typeof value !== 'number' || !Number.isFinite(value)) {
          logger.warn(LogCategory.ADMIN, '统计数据格式异常', { key, value })
        }
      }
    },

    applyOverview(response: unknown) {
      const data = readOverview(response)
      this.growthRates = { ...emptyGrowthRates(), ...data.growthRates }
      this.overview = { ...emptyOverview(), ...data.overview, ...this.growthRates }
      this.validateData()
    },

    clearLists() {
      this.userTrend = []
      this.foodCategory = []
      this.userRegion = []
      this.activityData = []
      this.topFoods = []
    },

    async fetchOverview() {
      this.loading = true
      this.error = ''
      try {
        const response = await api.get('/api/admin/statistics/overview', {
          params: {
            startDate: this.dateRange[0].toISOString(),
            endDate: this.dateRange[1].toISOString()
          }
        })
        this.applyOverview(response)
        logger.info(LogCategory.ADMIN, 'Statistics overview fetched')
      } catch (error) {
        this.overview = emptyOverview()
        this.growthRates = emptyGrowthRates()
        this.error = '获取统计概览失败，请稍后重试'
        logger.error(LogCategory.ADMIN, 'Failed to fetch statistics overview', error instanceof Error ? error.stack : undefined)
      } finally {
        this.loading = false
      }
    },

    async fetchUserTrend() {
      this.loading = true
      this.error = ''
      try {
        const response = await api.get('/api/admin/statistics/user-trend', {
          params: {
            startDate: this.dateRange[0].toISOString(),
            endDate: this.dateRange[1].toISOString()
          }
        })
        this.userTrend = readList(response)
      } catch (error) {
        this.userTrend = []
        this.error = '获取用户趋势失败，请稍后重试'
        logger.error(LogCategory.ADMIN, 'Failed to fetch user trend', error instanceof Error ? error.stack : undefined)
      } finally {
        this.loading = false
      }
    },

    async fetchFoodCategory() {
      this.loading = true
      this.error = ''
      try {
        this.foodCategory = readList(await api.get('/api/admin/statistics/food-category'))
      } catch (error) {
        this.foodCategory = []
        this.error = '获取美食分类失败，请稍后重试'
        logger.error(LogCategory.ADMIN, 'Failed to fetch food category', error instanceof Error ? error.stack : undefined)
      } finally {
        this.loading = false
      }
    },

    async fetchUserRegion() {
      this.loading = true
      this.error = ''
      try {
        this.userRegion = readList(await api.get('/api/admin/statistics/user-region'))
      } catch (error) {
        this.userRegion = []
        this.error = '获取用户地域分布失败，请稍后重试'
        logger.error(LogCategory.ADMIN, 'Failed to fetch user region', error instanceof Error ? error.stack : undefined)
      } finally {
        this.loading = false
      }
    },

    async fetchActivityData() {
      this.loading = true
      this.error = ''
      try {
        this.activityData = readList(await api.get('/api/admin/statistics/activity'))
      } catch (error) {
        this.activityData = []
        this.error = '获取活跃度数据失败，请稍后重试'
        logger.error(LogCategory.ADMIN, 'Failed to fetch activity data', error instanceof Error ? error.stack : undefined)
      } finally {
        this.loading = false
      }
    },

    async fetchTopFoods() {
      this.loading = true
      this.error = ''
      try {
        const foods = readList<Omit<StatisticsState['topFoods'][number], 'rank'>>(await api.get('/api/admin/statistics/top-foods'))
        this.topFoods = foods.map((food, index) => ({ ...food, rank: index + 1 }))
      } catch (error) {
        this.topFoods = []
        this.error = '获取热门美食失败，请稍后重试'
        logger.error(LogCategory.ADMIN, 'Failed to fetch top foods', error instanceof Error ? error.stack : undefined)
      } finally {
        this.loading = false
      }
    },

    async exportData(startDate?: string, endDate?: string) {
      this.loading = true
      this.error = ''
      try {
        const response = await api.get('/api/admin/statistics/export', {
          params: {
            startDate: startDate ?? this.dateRange[0].toISOString(),
            endDate: endDate ?? this.dateRange[1].toISOString()
          },
          responseType: 'blob'
        })
        const url = window.URL.createObjectURL(new Blob([response], { type: 'text/csv;charset=utf-8' }))
        const link = document.createElement('a')
        link.href = url
        link.setAttribute('download', `statistics_${new Date().toISOString().split('T')[0]}.csv`)
        document.body.appendChild(link)
        link.click()
        document.body.removeChild(link)
        window.URL.revokeObjectURL(url)
        return true
      } catch (error) {
        this.error = '导出数据失败，请稍后重试'
        logger.error(LogCategory.ADMIN, 'Failed to export data', error instanceof Error ? error.stack : undefined)
        return false
      } finally {
        this.loading = false
      }
    },

    setDateRange(range: [Date, Date]) {
      this.dateRange = range
      void this.fetchOverview()
      void this.fetchUserTrend()
    },

    async fetchStatisticsByDateRange(startDate: string, endDate: string) {
      this.loading = true
      this.error = ''
      try {
        const [overview, trend, category, region, activity, topFoods] = await Promise.all([
          api.get('/api/admin/statistics/overview', { params: { startDate, endDate } }),
          api.get('/api/admin/statistics/user-trend', { params: { startDate, endDate } }),
          api.get('/api/admin/statistics/food-category'),
          api.get('/api/admin/statistics/user-region'),
          api.get('/api/admin/statistics/activity'),
          api.get('/api/admin/statistics/top-foods')
        ])
        this.applyOverview(overview)
        this.userTrend = readList(trend)
        this.foodCategory = readList(category)
        this.userRegion = readList(region)
        this.activityData = readList(activity)
        const foods = readList<Omit<StatisticsState['topFoods'][number], 'rank'>>(topFoods)
        this.topFoods = foods.map((food, index) => ({ ...food, rank: index + 1 }))
      } catch (error) {
        this.overview = emptyOverview()
        this.growthRates = emptyGrowthRates()
        this.clearLists()
        this.error = '获取统计数据失败，请稍后重试'
        logger.error(LogCategory.ADMIN, 'Failed to fetch statistics by date range', error instanceof Error ? error.stack : undefined)
      } finally {
        this.loading = false
      }
    },

    startAutoRefresh(interval = 30000) {
      return setInterval(() => {
        void this.fetchOverview()
      }, interval)
    },

    clearError() {
      this.error = ''
    }
  }
})
