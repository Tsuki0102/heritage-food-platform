import { describe, expect, it } from 'vitest'
import { agentStatusLabel, agentToolLabel, asPercent, isTerminalAgentStatus, plannerModeLabel } from './agent'

describe('agent presentation', () => {
  it('does not disguise deterministic planning as LLM autonomy', () => {
    expect(plannerModeLabel('RULE_BASED_SUPERVISOR')).toContain('未调用规划模型')
    expect(plannerModeLabel('LLM_SUPERVISOR')).toContain('LLM')
    expect(plannerModeLabel('RULE_BASED_FALLBACK')).toContain('降级')
  })

  it('presents execution status and metrics consistently', () => {
    expect(agentStatusLabel('COMPLETED_WITH_GAPS')).toContain('证据有缺口')
    expect(agentToolLabel('recommend_heritage_food')).toContain('MMR')
    expect(asPercent(0.875)).toBe('88%')
    expect(isTerminalAgentStatus('CANCELLED')).toBe(true)
    expect(isTerminalAgentStatus('RUNNING')).toBe(false)
  })
})
