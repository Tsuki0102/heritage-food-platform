export const plannerModeLabel = (mode: string): string => {
  const labels: Record<string, string> = {
    LLM_SUPERVISOR: 'LLM 任务规划',
    RULE_BASED_SUPERVISOR: '规则规划 · 未调用规划模型',
    RULE_BASED_FALLBACK: '模型异常 · 已降级规则规划',
    PENDING: '等待规划'
  }
  return labels[mode] ?? mode
}

export const agentStatusLabel = (status: string): string => {
  const labels: Record<string, string> = {
    QUEUED: '等待执行',
    RUNNING: '正在执行',
    CANCELLING: '正在取消',
    CANCELLED: '已取消',
    COMPLETED: '执行完成',
    COMPLETED_WITH_GAPS: '完成 · 证据有缺口',
    FAILED: '执行失败'
  }
  return labels[status] ?? status
}

export const agentToolLabel = (tool: string | null): string => {
  const labels: Record<string, string> = {
    search_heritage_knowledge: '混合检索 RAG',
    recommend_heritage_food: '六维推荐 + MMR',
    get_knowledge_graph: '知识图谱查询',
    get_knowledge_stats: '知识指标查询'
  }
  return tool ? labels[tool] ?? tool : '确定性内部节点'
}

export const asPercent = (value: number | undefined): string => `${Math.round((value ?? 0) * 100)}%`

// Recommendation providers may return either a 0–1 ratio or an already scaled 0–100 score.
export const asMatchPercent = (value: number | undefined): string => {
  const score = value ?? 0
  const percent = score > 1 ? score : score * 100
  return `${Math.round(Math.min(100, Math.max(0, percent)))}%`
}

export const isTerminalAgentStatus = (status: string): boolean =>
  ['COMPLETED', 'COMPLETED_WITH_GAPS', 'FAILED', 'CANCELLED'].includes(status)
