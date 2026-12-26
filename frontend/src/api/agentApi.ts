import axios, { AxiosError } from 'axios'
import type { KnowledgeAnswer, KnowledgeSource, RecommendationResponse } from './intelligenceApi'

const agentHttp = axios.create({
  baseURL: import.meta.env.VITE_AGENT_API_BASE || '/agent-api',
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' }
})

agentHttp.interceptors.response.use(
  response => response.data,
  (error: AxiosError<{ detail?: string }>) => Promise.reject(new Error(error.response?.data?.detail || 'Agent 服务暂时不可用，请检查 8090 端口'))
)

export type AgentRunStatus = 'QUEUED' | 'RUNNING' | 'CANCELLING' | 'CANCELLED' | 'COMPLETED' | 'COMPLETED_WITH_GAPS' | 'FAILED'

export interface AgentRunContext {
  region: string
  tastes: string[]
  favoriteFoodIds?: number[]
  limit: number
}

export interface AgentPlanStep {
  id: string
  title: string
  tool: string | null
  status: 'pending' | 'running' | 'completed' | 'error'
}

export interface AgentDecision {
  research_question: string
  include_recommendation: boolean
  region: string
  tastes: string[]
  limit: number
  rationale: string
}

export interface AgentTrace {
  stepId: string
  tool: string
  input: Record<string, unknown>
  output: Record<string, unknown>
  status: 'success' | 'error'
  error?: string
  latencyMs: number
  timestamp: string
}

export interface AgentEvent {
  name: string
  message: string
  timestamp: string
  level?: string
  stepId?: string
  status?: string
  plannerMode?: string
  rationale?: string
}

export interface AgentReport {
  title: string
  summary: string
  plannerRationale: string
  generationMode: string
  retrievalMode: string
  knowledgeGenerationMode: string
  recommendationStrategy: string
  limitations: string[]
  citationPolicy: string
}

export interface AgentMetrics {
  toolSuccessRate: number
  evidenceCoverage: number
  citationCount: number
  recommendationCount: number
  toolCallCount: number
}

export interface AgentRun {
  runId: string
  goal: string
  status: AgentRunStatus
  plannerMode: string
  plannerWarning: string
  currentStep: string
  decision: Partial<AgentDecision>
  plan: AgentPlanStep[]
  research: Partial<KnowledgeAnswer> & { error?: string }
  recommendation: Partial<RecommendationResponse> & { error?: string }
  verification: {
    grounded?: boolean
    limitations?: string[]
    policy?: string
  }
  report: Partial<AgentReport>
  citations: KnowledgeSource[]
  metrics: Partial<AgentMetrics>
  events: AgentEvent[]
  traces: AgentTrace[]
  createdAt: string
  updatedAt: string
  completedAt?: string
  error: string
}

export interface AgentCapabilities {
  runtime: string
  plannerMode: string
  durableCheckpoint: boolean
  checkpointStore: string
  readOnlyTools: boolean
  humanApprovalForWrites: string
  supportedControls: string[]
  tools: string[]
  mcp: { enabled: boolean; transport: string; module: string }
}

export const agentApi = {
  async capabilities(): Promise<AgentCapabilities> {
    return await agentHttp.get('/v1/agent/capabilities') as AgentCapabilities
  },
  async createRun(payload: { goal: string; context: AgentRunContext }): Promise<AgentRun> {
    return await agentHttp.post('/v1/agent/runs', payload) as AgentRun
  },
  async listRuns(limit = 12): Promise<AgentRun[]> {
    const response = await agentHttp.get('/v1/agent/runs', { params: { limit } }) as { items: AgentRun[] }
    return response.items
  },
  async getRun(runId: string): Promise<AgentRun> {
    return await agentHttp.get(`/v1/agent/runs/${runId}`) as AgentRun
  },
  async cancelRun(runId: string): Promise<AgentRun> {
    return await agentHttp.post(`/v1/agent/runs/${runId}/cancel`) as AgentRun
  },
  async resumeRun(runId: string): Promise<AgentRun> {
    return await agentHttp.post(`/v1/agent/runs/${runId}/resume`) as AgentRun
  }
}
