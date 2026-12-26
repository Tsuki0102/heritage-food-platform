export const generationModeLabel = (mode: string): string => {
  const labels: Record<string, string> = {
    LLM_RAG: '大模型生成 · 已检索站内资料',
    EXTRACTIVE_RAG: '站内检索归纳 · 未调用大模型',
    EXTRACTIVE_RAG_FALLBACK: '模型暂不可用 · 已降级为检索归纳',
    NO_MATCH: '未找到足够相关资料'
  }
  return labels[mode] ?? '站内知识检索'
}

export const signalLabel = (signal: string): string => {
  const labels: Record<string, string> = {
    taste: '口味匹配',
    region: '地域匹配',
    favoriteSimilarity: '收藏相似度',
    quality: '口碑质量',
    popularity: '站内热度',
    exploration: '探索价值'
  }
  return labels[signal] ?? signal
}
