import { describe, expect, it } from 'vitest'
import { generationModeLabel, signalLabel } from './intelligence'

describe('intelligence presentation', () => {
  it('clearly distinguishes model generation from extractive fallback', () => {
    expect(generationModeLabel('LLM_RAG')).toContain('大模型生成')
    expect(generationModeLabel('EXTRACTIVE_RAG')).toContain('未调用大模型')
    expect(generationModeLabel('EXTRACTIVE_RAG_FALLBACK')).toContain('降级')
  })

  it('provides human-readable recommendation signals', () => {
    expect(signalLabel('favoriteSimilarity')).toBe('收藏相似度')
    expect(signalLabel('unknown')).toBe('unknown')
  })
})
