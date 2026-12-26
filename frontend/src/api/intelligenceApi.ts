import api from './index'

export interface KnowledgeSource {
  sourceId: string
  foodId: number
  foodName: string
  section: string
  snippet: string
  url: string
  coverImage: string
  relevance: number
}

export interface KnowledgeAnswer {
  question: string
  answer: string
  generationMode: string
  retrievalMode: string
  grounded: boolean
  traceId: string
  latencyMs: number
  answeredAt: string
  sources: KnowledgeSource[]
}

export interface GraphNode {
  id: string
  label: string
  type: 'food' | 'region' | 'taste' | 'heritage' | 'ingredient' | 'process'
  description: string
  foodId?: number
  weight: number
}

export interface GraphEdge {
  source: string
  target: string
  relation: string
  label: string
}

export interface KnowledgeGraph {
  nodes: GraphNode[]
  edges: GraphEdge[]
  foodCount: number
  focusedFoodId?: number
}

export interface KnowledgeStats {
  foodCount: number
  documentCount: number
  indexedAt: string
  retrievalStrategy: string
}

export interface RecommendationItem {
  id: number
  name: string
  region: string
  taste: string
  heritageLevel: string
  coverImage: string
  averageScore: number
  matchScore: number
  reasons: string[]
  signals: Record<string, number>
}

export interface RecommendationResponse {
  strategy: string
  profileSummary: string
  items: RecommendationItem[]
}

export const intelligenceApi = {
  async ask(question: string): Promise<KnowledgeAnswer> {
    return await api.post('/api/v2/knowledge/ask', { question }) as KnowledgeAnswer
  },
  async graph(foodId?: number): Promise<KnowledgeGraph> {
    return await api.get('/api/v2/knowledge/graph', { params: { foodId } }) as KnowledgeGraph
  },
  async stats(): Promise<KnowledgeStats> {
    return await api.get('/api/v2/knowledge/stats') as KnowledgeStats
  },
  async recommend(payload: { userId?: number; region?: string; tastes: string[]; favoriteFoodIds?: number[]; limit: number }): Promise<RecommendationResponse> {
    return await api.post('/api/v2/recommendations', payload) as RecommendationResponse
  }
}
