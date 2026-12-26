<template>
  <div class="agent-page">
    <Header />
    <main class="agent-main">
      <section class="agent-hero">
        <div class="hero-grid" />
        <div class="hero-glow" />
        <span class="hero-watermark" aria-hidden="true">研</span>
        <div class="hero-copy">
          <div class="hero-overline">
            <p class="eyebrow"><span /> HERITAGE INTELLIGENCE</p>
            <span class="hero-version">AGENT · V3.0</span>
          </div>
          <h1>从提出问题，<br><em>到见证任务完成</em></h1>
          <p class="hero-description">让规划、检索、推荐与证据审校成为一条清晰的工作流。每一步都有迹可循，每一项事实都有来源。</p>
          <div class="hero-tags">
            <span><i />LangGraph 状态图</span><span><i />MCP 工具服务</span><span><i />SQLite 检查点</span><span><i />只读安全边界</span>
          </div>
          <div class="hero-proof">
            <span><CircleCheck />真实工具调用</span><span><CircleCheck />证据驱动报告</span><span><CircleCheck />任务可恢复</span>
          </div>
        </div>

        <div class="hero-blueprint" aria-label="Agent 执行图谱示意">
          <header><span>EXECUTION TOPOLOGY</span><strong><i :class="{ online: capabilities }" />{{ capabilities ? 'RUNTIME ONLINE' : 'CONNECTING' }}</strong></header>
          <div class="blueprint-canvas">
            <div class="blueprint-core">
              <span class="core-icon"><SetUp /></span>
              <div><small>SUPERVISOR</small><strong>智研 Agent</strong></div>
              <span class="core-badge">GOAL</span>
            </div>
            <div class="blueprint-connector"><i /><span>ORCHESTRATE</span><i /></div>
            <div class="blueprint-nodes">
              <div><span>01</span><Search /><strong>证据检索</strong><small>RESEARCH</small></div>
              <div><span>02</span><MagicStick /><strong>偏好推荐</strong><small>RECOMMEND</small></div>
              <div><span>03</span><CircleCheck /><strong>证据审校</strong><small>VERIFY</small></div>
            </div>
          </div>
          <footer><span><b>04</b> GRAPH NODES</span><span><b>04</b> READ-ONLY TOOLS</span><span><b>01</b> AUDITABLE REPORT</span></footer>
        </div>

        <div class="hero-mobile-flow" aria-label="Agent 执行流程">
          <span><Search />检索</span><i /><span><MagicStick />推荐</span><i /><span><CircleCheck />审校</span><i /><span><Document />报告</span>
        </div>
      </section>

      <section class="runtime-strip">
        <div><span class="runtime-icon"><Connection /></span><div><span>Agent Runtime</span><strong>{{ capabilities ? '服务已连接' : '等待连接' }}</strong></div><i class="runtime-state" :class="{ online: capabilities }" /></div>
        <div><span class="runtime-icon"><Cpu /></span><div><span>规划模式</span><strong>{{ plannerModeLabel(capabilities?.plannerMode || 'PENDING') }}</strong></div></div>
        <div><span class="runtime-icon"><Collection /></span><div><span>持久化</span><strong>{{ capabilities?.checkpointStore || 'SQLite' }} Checkpoint</strong></div></div>
        <div><span class="runtime-icon"><Lock /></span><div><span>工具边界</span><strong>READ ONLY · {{ capabilities?.tools.length ?? 4 }} TOOLS</strong></div></div>
      </section>

      <p v-if="serviceError" class="service-error"><Warning />{{ serviceError }} <button @click="loadCapabilities">重新连接</button></p>

      <section class="console-grid">
        <aside class="composer-column">
          <article class="panel composer-panel">
            <header class="panel-heading">
              <span class="section-icon"><Aim /></span>
              <div><p>01 / RESEARCH GOAL</p><h2>定义研究目标</h2></div>
            </header>
            <form @submit.prevent="createRun">
              <label class="field-label" for="agent-goal">你希望 Agent 完成什么？</label>
              <div class="goal-input">
                <textarea id="agent-goal" v-model="goal" rows="5" maxlength="500"
                          placeholder="例如：我喜欢麻辣，请推荐四川非遗美食，并介绍北京烤鸭工艺" />
                <div class="field-meta"><span>复杂目标将自动拆分为可观察节点</span><span>{{ goal.length }} / 500</span></div>
              </div>

              <div class="example-heading"><span>快速开始</span><i /></div>
              <div class="example-list">
                <button v-for="(example, index) in examples" :key="example.goal" type="button" @click="useExample(example)">
                  <span class="example-index">0{{ index + 1 }}</span><span>{{ example.label }}</span><ArrowRight />
                </button>
              </div>

              <details class="context-editor" :open="Boolean(region || selectedTastes.length)">
                <summary><span><SetUp />偏好上下文</span><small>可选</small></summary>
                <p class="context-description">为规划器与推荐工具补充偏好信息</p>
                <label class="field-label" for="agent-region">偏好地域</label>
                <input id="agent-region" v-model="region" maxlength="30" placeholder="例如：四川；留空则不限">
                <label class="field-label">风味偏好</label>
                <div class="taste-options">
                  <button v-for="taste in tasteOptions" :key="taste" type="button"
                          :class="{ selected: selectedTastes.includes(taste) }" @click="toggleTaste(taste)">{{ taste }}</button>
                </div>
                <label class="field-label" for="agent-limit">推荐数量</label>
                <select id="agent-limit" v-model.number="limit"><option v-for="n in 5" :key="n" :value="n">{{ n }} 项推荐结果</option></select>
              </details>

              <button class="run-button" type="submit" :disabled="creating || goal.trim().length < 3">
                <span class="run-button-icon"><Promotion /></span>
                <span><strong>{{ creating ? '正在创建任务' : '启动 Agent 任务' }}</strong><small>START ORCHESTRATION</small></span>
                <ArrowRight />
              </button>
            </form>
            <p class="safety-note"><Lock />当前工具均为只读，不会自动修改知识库或用户数据。</p>
          </article>

          <article class="panel history-panel">
            <header><div><p>RUN ARCHIVE</p><h3>最近任务 <span>{{ history.length }}</span></h3></div><button :disabled="loadingHistory" title="刷新历史任务" @click="loadHistory"><Refresh :class="{ spinning: loadingHistory }" /></button></header>
            <div v-if="history.length" class="history-list">
              <button v-for="item in history" :key="item.runId" :class="{ active: activeRun?.runId === item.runId }"
                      @click="selectRun(item)">
                <span class="history-status" :class="statusClass(item.status)" />
                <span class="history-content"><strong>{{ item.goal }}</strong><small>{{ agentStatusLabel(item.status) }}<i />{{ formatTime(item.createdAt) }}</small></span>
                <ArrowRight />
              </button>
            </div>
            <p v-else class="empty-history"><Clock />暂无历史任务，提交一个目标开始。</p>
          </article>
        </aside>

        <article class="panel execution-panel">
          <div v-if="!activeRun" class="empty-execution">
            <div class="empty-graphic"><span><Aim />PLAN</span><i /><span><SetUp />ACT</span><i /><span><CircleCheck />VERIFY</span></div>
            <p class="section-index">02 / AGENT EXECUTION CENTER</p>
            <h2>看见 AI 如何完成一项任务</h2>
            <p>这里不会只显示一段最终文本。你可以核对规划模式、节点状态、工具输入输出、实际引用与证据缺口。</p>
            <div class="empty-features"><span><Collection />任务持久化</span><span><Refresh />检查点恢复</span><span><Document />证据化报告</span></div>
          </div>

          <template v-else>
            <div class="run-overview">
              <header class="run-header">
                <div>
                  <p class="section-index">02 / AGENT EXECUTION CENTER</p>
                  <div class="run-title"><h2>{{ agentStatusLabel(activeRun.status) }}</h2><span class="status-pill" :class="statusClass(activeRun.status)"><i />{{ activeRun.status }}</span></div>
                  <div class="run-meta"><span>RUN {{ activeRun.runId.slice(0, 12) }}</span><i /><span>{{ plannerModeLabel(activeRun.plannerMode) }}</span></div>
                </div>
                <div class="run-actions">
                  <button v-if="canCancel" :disabled="actionPending" class="cancel-button" @click="cancelRun">取消任务</button>
                  <button v-if="canResume" :disabled="actionPending" class="resume-button" @click="resumeRun"><Refresh />从检查点恢复</button>
                  <button class="icon-button" title="刷新任务" @click="refreshRun"><Refresh /></button>
                </div>
              </header>

              <div class="goal-card">
                <div class="goal-card-label"><Aim /><span>RESEARCH GOAL</span></div>
                <p>{{ activeRun.goal }}</p>
                <div v-if="activeRun.decision?.region || activeRun.decision?.tastes?.length" class="context-chips">
                  <span v-if="activeRun.decision.region">地域 · {{ activeRun.decision.region }}</span>
                  <span v-for="taste in activeRun.decision.tastes" :key="taste">风味 · {{ taste }}</span>
                </div>
              </div>
              <p v-if="activeRun.plannerWarning" class="run-warning"><Warning />{{ activeRun.plannerWarning }}</p>
              <p v-if="activeRun.error" class="run-error"><Warning />{{ activeRun.error }}</p>
            </div>

            <div class="execution-body">
              <div class="execution-layout">
                <section class="plan-section">
                  <header><div><p>WORKFLOW</p><h3>执行计划</h3></div><span><b>{{ completedSteps }}</b> / {{ activeRun.plan.length }} 节点</span></header>
                  <ol class="plan-list">
                    <li v-for="(step, index) in activeRun.plan" :key="step.id" :class="step.status">
                      <div class="step-marker"><span>{{ stepIcon(step.status, index) }}</span><i /></div>
                      <div class="step-copy"><strong>{{ step.title }}</strong><small>{{ agentToolLabel(step.tool) }}</small></div>
                      <b class="step-status">{{ stepStatusLabel(step.status) }}</b>
                    </li>
                  </ol>
                  <div v-if="!activeRun.plan.length" class="plan-placeholder"><SetUp /><span>规划器正在生成执行节点</span></div>
                </section>

                <section class="metrics-section">
                  <div class="metric-card">
                    <span class="metric-label">工具成功率 <DataAnalysis /></span><strong>{{ asPercent(activeRun.metrics.toolSuccessRate) }}</strong>
                    <div class="metric-track"><i :style="{ width: asPercent(activeRun.metrics.toolSuccessRate) }" /></div><small>{{ activeRun.metrics.toolCallCount ?? 0 }} 次真实调用</small>
                  </div>
                  <div class="metric-card">
                    <span class="metric-label">证据覆盖率 <CircleCheck /></span><strong>{{ asPercent(activeRun.metrics.evidenceCoverage) }}</strong>
                    <div class="metric-track"><i :style="{ width: asPercent(activeRun.metrics.evidenceCoverage) }" /></div><small>按计划所需证据计算</small>
                  </div>
                  <div class="metric-card citation-metric">
                    <span class="metric-label">引用来源 <Document /></span><strong>{{ activeRun.metrics.citationCount ?? activeRun.citations.length }}<em>条</em></strong><small>来自 Java 知识引擎</small>
                  </div>
                </section>
              </div>

              <nav class="detail-tabs">
                <button :class="{ active: activeTab === 'report' }" @click="activeTab = 'report'"><Document />执行报告</button>
                <button :class="{ active: activeTab === 'traces' }" @click="activeTab = 'traces'"><SetUp />工具轨迹 <span>{{ activeRun.traces.length }}</span></button>
                <button :class="{ active: activeTab === 'events' }" @click="activeTab = 'events'"><List />事件日志 <span>{{ activeRun.events.length }}</span></button>
              </nav>

              <section v-if="activeTab === 'report'" class="report-section">
                <template v-if="activeRun.report.summary">
                  <div class="report-document">
                    <header><span><Document /></span><div><small>GROUNDED RESEARCH OUTPUT</small><h3>研究结论</h3></div></header>
                    <div class="report-meta"><span>{{ activeRun.report.generationMode }}</span><span>{{ activeRun.verification.policy }}</span></div>
                    <p class="report-summary">{{ activeRun.report.summary }}</p>
                  </div>
                  <div v-if="activeRun.report.limitations?.length" class="limitations">
                    <strong><Warning />证据与执行限制</strong><ul><li v-for="item in activeRun.report.limitations" :key="item">{{ item }}</li></ul>
                  </div>
                  <div v-if="activeRun.citations.length" class="citation-section">
                    <h3><span class="section-title-icon"><Files /></span>实际引用 <small>仅来自工具返回 · {{ activeRun.citations.length }} 条</small></h3>
                    <div class="citation-grid">
                      <button v-for="(source, index) in activeRun.citations" :key="source.sourceId" @click="openFood(source.foodId)">
                        <span class="citation-index">S{{ index + 1 }}</span><span class="citation-copy"><strong>{{ citationTitle(source.foodName, source.section) }}</strong><small>{{ source.snippet }}</small></span><ArrowRight />
                      </button>
                    </div>
                  </div>
                  <div v-if="activeRun.recommendation.items?.length" class="recommendation-section">
                    <h3><span class="section-title-icon"><MagicStick /></span>推荐结果 <small>{{ activeRun.recommendation.strategy }}</small></h3>
                    <div class="recommendation-grid">
                      <article v-for="(item, index) in activeRun.recommendation.items" :key="item.id">
                        <header><span class="recommend-rank">0{{ index + 1 }}</span><div><strong>{{ item.name }}</strong><span>{{ item.region }} · {{ item.taste }}</span></div><b>{{ asMatchPercent(item.matchScore) }}<small>MATCH</small></b></header>
                        <ul><li v-for="reason in item.reasons" :key="reason">{{ reason }}</li></ul>
                      </article>
                    </div>
                  </div>
                </template>
                <div v-else class="waiting-report"><div><span class="loading-dot" /><span class="loading-dot" /><span class="loading-dot" /></div><p>Agent 正在执行，报告将在审校后生成。</p><small>你仍可以查看执行计划与实时事件</small></div>
              </section>

              <section v-else-if="activeTab === 'traces'" class="trace-section">
                <article v-for="trace in activeRun.traces" :key="`${trace.tool}-${trace.timestamp}`">
                  <button class="trace-heading" @click="toggleTrace(trace)">
                    <span class="trace-status" :class="trace.status">{{ trace.status === 'success' ? '✓' : '!' }}</span>
                    <span class="trace-name"><strong>{{ agentToolLabel(trace.tool) }}</strong><small>{{ trace.tool }}</small></span>
                    <span class="trace-method">READ</span><b>{{ trace.latencyMs }} ms</b><i>{{ isTraceExpanded(trace) ? '−' : '+' }}</i>
                  </button>
                  <div v-if="isTraceExpanded(trace)" class="trace-body">
                    <div><h4><span>01</span>结构化输入</h4><pre>{{ prettyJson(trace.input) }}</pre></div>
                    <div><h4><span>02</span>工具实际输出</h4><pre>{{ prettyJson(trace.output) }}</pre></div>
                    <p v-if="trace.error" class="run-error"><Warning />{{ trace.error }}</p>
                  </div>
                </article>
                <p v-if="!activeRun.traces.length" class="empty-detail"><SetUp />工具调用后将在这里显示真实输入与输出。</p>
              </section>

              <section v-else class="event-section">
                <ol><li v-for="item in [...activeRun.events].reverse()" :key="`${item.name}-${item.timestamp}`">
                  <span :class="item.level"><i /></span><div><strong>{{ item.message }}</strong><small>{{ item.name }} · {{ formatTime(item.timestamp) }}</small></div>
                </li></ol>
                <p v-if="!activeRun.events.length" class="empty-detail"><Clock />等待 Agent 事件。</p>
              </section>
            </div>
          </template>
        </article>
      </section>
    </main>
    <Footer />
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  Aim, ArrowRight, CircleCheck, Clock, Collection, Connection, Cpu, DataAnalysis,
  Document, Files, List, Lock, MagicStick, Promotion, Refresh, Search, SetUp, Warning
} from '@element-plus/icons-vue'
import Header from '../components/Header.vue'
import Footer from '../components/Footer.vue'
import { agentApi, type AgentCapabilities, type AgentRun, type AgentRunStatus, type AgentTrace } from '../api/agentApi'
import { agentStatusLabel, agentToolLabel, asMatchPercent, asPercent, isTerminalAgentStatus, plannerModeLabel } from '../utils/agent'

const router = useRouter()
const goal = ref('')
const region = ref('')
const selectedTastes = ref<string[]>([])
const limit = ref(3)
const tasteOptions = ['麻辣', '鲜香', '咸香', '清淡', '酸甜', '酸辣']
const examples = [
  { label: '研究北京烤鸭传统工艺', goal: '北京烤鸭怎么制作？', region: '', tastes: [] as string[] },
  { label: '麻辣偏好 + 双工具研究', goal: '我喜欢麻辣，请推荐四川非遗美食，并介绍北京烤鸭工艺', region: '四川', tastes: ['麻辣'] },
  { label: '考证东坡肉起源与食材', goal: '东坡肉的起源与食材是什么？', region: '', tastes: [] as string[] }
]
const capabilities = ref<AgentCapabilities>()
const activeRun = ref<AgentRun>()
const history = ref<AgentRun[]>([])
const activeTab = ref<'report' | 'traces' | 'events'>('report')
const creating = ref(false)
const actionPending = ref(false)
const loadingHistory = ref(false)
const serviceError = ref('')
const expandedTraces = ref<string[]>([])
let pollHandle: ReturnType<typeof setInterval> | undefined
let pollInFlight = false

const canCancel = computed(() => activeRun.value && ['QUEUED', 'RUNNING', 'CANCELLING'].includes(activeRun.value.status))
const canResume = computed(() => activeRun.value && ['CANCELLED', 'FAILED'].includes(activeRun.value.status))
const completedSteps = computed(() => activeRun.value?.plan.filter(step => step.status === 'completed').length ?? 0)

const statusClass = (status: AgentRunStatus) => status.toLowerCase().replaceAll('_', '-')
const stepStatusLabel = (status: string) => ({ pending: '等待', running: '执行中', completed: '完成', error: '异常' }[status] ?? status)
const stepIcon = (status: string, index: number) => ({ pending: index + 1, running: '◌', completed: '✓', error: '!' }[status] ?? index + 1)
const formatTime = (value: string) => new Date(value).toLocaleString('zh-CN', { hour12: false, month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit' })
const prettyJson = (value: unknown) => JSON.stringify(value, null, 2)
const traceKey = (trace: AgentTrace) => `${trace.tool}-${trace.timestamp}`
const isTraceExpanded = (trace: AgentTrace) => expandedTraces.value.includes(traceKey(trace))
const toggleTrace = (trace: AgentTrace) => {
  const key = traceKey(trace)
  expandedTraces.value = isTraceExpanded(trace) ? expandedTraces.value.filter(item => item !== key) : [...expandedTraces.value, key]
}

const useExample = (example: typeof examples[number]) => {
  goal.value = example.goal
  region.value = example.region
  selectedTastes.value = [...example.tastes]
}
const toggleTaste = (taste: string) => {
  selectedTastes.value = selectedTastes.value.includes(taste)
    ? selectedTastes.value.filter(item => item !== taste)
    : [...selectedTastes.value, taste].slice(-3)
}

const stopPolling = () => {
  if (pollHandle) clearInterval(pollHandle)
  pollHandle = undefined
}
const refreshRun = async () => {
  if (!activeRun.value || pollInFlight) return
  pollInFlight = true
  try {
    const latest = await agentApi.getRun(activeRun.value.runId)
    activeRun.value = latest
    if (isTerminalAgentStatus(latest.status)) {
      stopPolling()
      void loadHistory()
    }
  } catch (error) {
    serviceError.value = error instanceof Error ? error.message : '任务状态读取失败'
    stopPolling()
  } finally {
    pollInFlight = false
  }
}
const startPolling = () => {
  stopPolling()
  if (activeRun.value && !isTerminalAgentStatus(activeRun.value.status)) {
    pollHandle = setInterval(() => void refreshRun(), 700)
  }
}
const selectRun = (run: AgentRun) => {
  activeRun.value = run
  activeTab.value = 'report'
  localStorage.setItem('heritage-agent-active-run', run.runId)
  startPolling()
}
const createRun = async () => {
  if (creating.value || goal.value.trim().length < 3) return
  creating.value = true
  serviceError.value = ''
  try {
    const run = await agentApi.createRun({
      goal: goal.value.trim(),
      context: { region: region.value.trim(), tastes: selectedTastes.value, favoriteFoodIds: [], limit: limit.value }
    })
    selectRun(run)
  } catch (error) {
    serviceError.value = error instanceof Error ? error.message : '任务创建失败'
  } finally {
    creating.value = false
  }
}
const cancelRun = async () => {
  if (!activeRun.value) return
  actionPending.value = true
  try {
    activeRun.value = await agentApi.cancelRun(activeRun.value.runId)
    startPolling()
  } finally {
    actionPending.value = false
  }
}
const resumeRun = async () => {
  if (!activeRun.value) return
  actionPending.value = true
  try {
    activeRun.value = await agentApi.resumeRun(activeRun.value.runId)
    startPolling()
  } finally {
    actionPending.value = false
  }
}
const loadHistory = async () => {
  loadingHistory.value = true
  try {
    history.value = await agentApi.listRuns()
  } catch {
    history.value = []
  } finally {
    loadingHistory.value = false
  }
}
const loadCapabilities = async () => {
  try {
    capabilities.value = await agentApi.capabilities()
    serviceError.value = ''
  } catch (error) {
    capabilities.value = undefined
    serviceError.value = error instanceof Error ? error.message : 'Agent 服务未连接'
  }
}
const citationTitle = (foodName: string, section: string) => section.includes(foodName) ? section : `${foodName} · ${section}`
const openFood = (foodId: number) => void router.push(`/food/${foodId}`)

onMounted(async () => {
  await Promise.all([loadCapabilities(), loadHistory()])
  const savedRunId = localStorage.getItem('heritage-agent-active-run')
  if (savedRunId) {
    try {
      selectRun(await agentApi.getRun(savedRunId))
    } catch {
      localStorage.removeItem('heritage-agent-active-run')
    }
  }
})
onBeforeUnmount(stopPolling)
</script>

<style scoped>
.agent-page {
  --agent-bg: #f3f1eb;
  --agent-surface: #ffffff;
  --agent-soft: #f7f9f6;
  --agent-text: #20322b;
  --agent-muted: #7f8b85;
  --agent-faint: #a4aca7;
  --agent-border: #e1e5df;
  --agent-green: #285f4e;
  --agent-green-deep: #173e34;
  --agent-green-soft: #eaf3ed;
  --agent-gold: #ad8641;
  min-height: 100vh;
  color: var(--agent-text);
  background:
    radial-gradient(circle at 8% 12%, rgba(177, 134, 65, .06), transparent 24%),
    radial-gradient(circle at 94% 32%, rgba(40, 95, 78, .055), transparent 27%),
    var(--agent-bg);
}
:global([data-theme='dark'] .agent-page) {
  --agent-bg: #101613;
  --agent-surface: #18211d;
  --agent-soft: #1d2924;
  --agent-text: #e2ebe6;
  --agent-muted: #9baba3;
  --agent-faint: #778a80;
  --agent-border: #2d3b34;
  --agent-green: #78b49c;
  --agent-green-soft: #20382f;
}
:global([data-theme='eye-care'] .agent-page) { --agent-bg: #eef1e5; --agent-soft: #f3f6ed; }
.agent-page button, .agent-page input, .agent-page textarea, .agent-page select { font: inherit; }
.agent-page button { -webkit-tap-highlight-color: transparent; }
.agent-page button:focus-visible, .agent-page summary:focus-visible { outline: 2px solid #76a997; outline-offset: 3px; }
.agent-page svg { width: 1em; height: 1em; }
.agent-main { max-width: 1500px; margin: 0 auto; padding: 30px 30px 72px; }

/* Hero: cultural archive meets an observable execution graph. */
.agent-hero {
  position: relative;
  isolation: isolate;
  overflow: hidden;
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(350px, .85fr);
  gap: 48px;
  align-items: center;
  min-height: 405px;
  padding: 52px 58px 64px;
  border: 1px solid rgba(255, 255, 255, .07);
  border-radius: 26px;
  color: #f5f5ed;
  background:
    radial-gradient(circle at 78% 14%, rgba(78, 149, 126, .23), transparent 30%),
    radial-gradient(circle at 7% 100%, rgba(157, 44, 38, .24), transparent 36%),
    linear-gradient(125deg, #101b19 0%, #142824 48%, #0f1b19 100%);
  box-shadow: 0 28px 70px rgba(20, 38, 32, .16);
}
.hero-grid { position: absolute; inset: 0; z-index: -1; opacity: .11; background-image: linear-gradient(rgba(181, 208, 197, .28) 1px, transparent 1px), linear-gradient(90deg, rgba(181, 208, 197, .28) 1px, transparent 1px); background-size: 48px 48px; mask-image: linear-gradient(90deg, #000, transparent 92%); }
.hero-glow { position: absolute; z-index: -1; width: 280px; height: 280px; right: 22%; bottom: -210px; border-radius: 50%; background: #b38b48; filter: blur(90px); opacity: .16; }
.hero-watermark { position: absolute; z-index: -1; right: 2%; bottom: -24%; color: rgba(230, 219, 183, .035); font: 240px/1 "Songti SC", "STSong", serif; pointer-events: none; }
.hero-copy { position: relative; z-index: 2; }
.hero-overline { display: flex; align-items: center; flex-wrap: wrap; gap: 14px; }
.eyebrow { display: flex; align-items: center; gap: 10px; color: #a9bdb4; font-size: 10px; letter-spacing: 2.6px; font-weight: 650; }
.eyebrow > span { width: 28px; height: 1px; background: #c7a65e; }
.hero-version { padding: 5px 9px; border: 1px solid rgba(199, 166, 94, .28); border-radius: 5px; color: #d8c28a; background: rgba(199, 166, 94, .06); font: 9px/1.2 ui-monospace, SFMono-Regular, Consolas, monospace; letter-spacing: 1px; }
.agent-hero h1 { margin: 22px 0 18px; color: #f4f3eb; font-family: "Noto Serif SC", "Songti SC", "STSong", serif; font-size: clamp(38px, 3.8vw, 58px); font-weight: 650; line-height: 1.24; letter-spacing: 2px; }
.agent-hero h1 em { color: #e0c781; font-style: normal; }
.hero-description { max-width: 600px; color: #b7c7c0; font-size: 14px; line-height: 1.95; }
.hero-tags { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 26px; }
.hero-tags > span { display: inline-flex; align-items: center; gap: 7px; padding: 7px 11px; border: 1px solid rgba(178, 207, 194, .15); border-radius: 6px; color: #c8d6d0; background: rgba(255, 255, 255, .025); font-size: 10px; }
.hero-tags i { width: 4px; height: 4px; border-radius: 50%; background: #bda463; box-shadow: 0 0 8px rgba(189, 164, 99, .35); }
.hero-proof { display: flex; flex-wrap: wrap; gap: 18px; margin-top: 22px; color: #819d90; font-size: 10px; }
.hero-proof > span { display: inline-flex; align-items: center; gap: 5px; }
.hero-proof svg { color: #6fa58e; font-size: 13px; }

.hero-blueprint { position: relative; z-index: 2; overflow: hidden; width: 100%; max-width: 420px; justify-self: end; border: 1px solid rgba(158, 192, 177, .17); border-radius: 18px; background: linear-gradient(145deg, rgba(35, 61, 53, .78), rgba(14, 29, 25, .86)); box-shadow: 0 22px 50px rgba(0, 0, 0, .18), inset 0 1px rgba(255, 255, 255, .03); backdrop-filter: blur(12px); }
.hero-blueprint > header { display: flex; align-items: center; justify-content: space-between; padding: 14px 17px; border-bottom: 1px solid rgba(158, 192, 177, .12); color: #8da79b; font: 8px/1.2 ui-monospace, SFMono-Regular, Consolas, monospace; letter-spacing: 1.2px; }
.hero-blueprint > header strong { display: flex; align-items: center; gap: 6px; color: #9eaea7; font-size: 7px; font-weight: 500; letter-spacing: .6px; }
.hero-blueprint > header i { width: 5px; height: 5px; border-radius: 50%; background: #77837d; }
.hero-blueprint > header i.online { background: #65c49e; box-shadow: 0 0 9px rgba(101, 196, 158, .65); }
.blueprint-canvas { padding: 22px 20px 20px; }
.blueprint-core { display: flex; align-items: center; width: 82%; margin: 0 auto; padding: 13px 14px; border: 1px solid rgba(204, 177, 107, .26); border-radius: 12px; background: linear-gradient(110deg, rgba(190, 158, 84, .08), rgba(63, 103, 87, .1)); }
.core-icon { display: grid; place-items: center; flex: 0 0 38px; width: 38px; height: 38px; margin-right: 11px; border-radius: 10px; color: #e1ca8b; background: rgba(202, 172, 99, .1); font-size: 20px; }
.blueprint-core small { display: block; margin-bottom: 3px; color: #809b8e; font: 7px/1 ui-monospace, SFMono-Regular, Consolas, monospace; letter-spacing: 1.4px; }
.blueprint-core strong { color: #e8e8dd; font-size: 14px; font-weight: 600; letter-spacing: .5px; }
.core-badge { margin-left: auto; padding: 3px 5px; border-radius: 3px; color: #bca76f; background: rgba(190, 158, 84, .08); font: 7px/1 ui-monospace, SFMono-Regular, Consolas, monospace; }
.blueprint-connector { display: flex; align-items: center; gap: 7px; width: 70%; margin: 8px auto; color: #5f7a6d; font: 6px/1 ui-monospace, SFMono-Regular, Consolas, monospace; letter-spacing: 1px; }
.blueprint-connector i { flex: 1; height: 1px; background: linear-gradient(90deg, transparent, #466255, transparent); }
.blueprint-nodes { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; }
.blueprint-nodes > div { position: relative; display: flex; flex-direction: column; align-items: center; min-width: 0; padding: 13px 5px 11px; border: 1px solid rgba(141, 176, 160, .13); border-radius: 10px; background: rgba(108, 146, 129, .035); }
.blueprint-nodes > div > span { position: absolute; top: 6px; left: 7px; color: #59796a; font: 7px/1 ui-monospace, SFMono-Regular, Consolas, monospace; }
.blueprint-nodes svg { margin: 5px 0 8px; color: #9fb9ac; font-size: 18px; }
.blueprint-nodes strong { color: #c6d4cd; font-size: 10px; font-weight: 500; }
.blueprint-nodes small { margin-top: 4px; color: #607d6f; font: 6px/1 ui-monospace, SFMono-Regular, Consolas, monospace; letter-spacing: .5px; }
.hero-blueprint > footer { display: grid; grid-template-columns: repeat(3, 1fr); border-top: 1px solid rgba(158, 192, 177, .1); }
.hero-blueprint > footer > span { padding: 11px 4px; color: #637f72; text-align: center; font: 6px/1.2 ui-monospace, SFMono-Regular, Consolas, monospace; letter-spacing: .3px; }
.hero-blueprint > footer b { margin-right: 3px; color: #a5b9af; font-size: 9px; font-weight: 500; }
.hero-mobile-flow { display: none; }

/* Runtime status floats between the hero and workbench. */
.runtime-strip { position: relative; z-index: 3; display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); margin: -27px 24px 30px; border: 1px solid var(--agent-border); border-radius: 15px; background: color-mix(in srgb, var(--agent-surface) 96%, transparent); box-shadow: 0 14px 35px rgba(31, 49, 42, .08); backdrop-filter: blur(16px); }
.runtime-strip > div { position: relative; display: flex; align-items: center; gap: 12px; min-width: 0; min-height: 78px; padding: 15px 20px; }
.runtime-strip > div:not(:last-child)::after { content: ''; position: absolute; top: 19px; right: 0; bottom: 19px; width: 1px; background: var(--agent-border); }
.runtime-icon { display: grid; place-items: center; flex: 0 0 34px; width: 34px; height: 34px; border: 1px solid color-mix(in srgb, var(--agent-green) 14%, var(--agent-border)); border-radius: 9px; color: var(--agent-green); background: var(--agent-green-soft); font-size: 16px; }
.runtime-strip > div > div { min-width: 0; }
.runtime-strip span:not(.runtime-icon) { display: block; color: var(--agent-muted); font-size: 9px; letter-spacing: .4px; }
.runtime-strip strong { display: block; overflow: hidden; margin-top: 5px; color: var(--agent-text); font-size: 11px; font-weight: 600; text-overflow: ellipsis; white-space: nowrap; }
.runtime-state { position: absolute; top: 13px; right: 13px; width: 5px; height: 5px; border-radius: 50%; background: #a1aaa5; }
.runtime-state.online { background: #42a37d; box-shadow: 0 0 0 4px rgba(66, 163, 125, .09); }
.service-error { display: flex; align-items: center; gap: 8px; margin: 0 0 20px; padding: 13px 16px; border: 1px solid #ecd2c6; border-radius: 11px; color: #a14f3e; background: #fff3ed; font-size: 12px; }
.service-error button { margin-left: auto; border: 0; color: inherit; background: none; text-decoration: underline; cursor: pointer; }

/* Workbench */
.console-grid { display: grid; grid-template-columns: 370px minmax(0, 1fr); gap: 24px; align-items: start; }
.composer-column { display: grid; gap: 18px; }
.panel { border: 1px solid var(--agent-border); border-radius: 18px; background: var(--agent-surface); box-shadow: 0 12px 35px rgba(43, 52, 45, .045); }
.composer-panel { position: relative; overflow: hidden; padding: 26px; }
.composer-panel::before { content: ''; position: absolute; top: 0; left: 26px; width: 42px; height: 2px; background: linear-gradient(90deg, #b4914e, transparent); }
.panel-heading { display: flex; align-items: center; gap: 13px; margin-bottom: 24px; }
.section-icon { display: grid; place-items: center; flex: 0 0 40px; width: 40px; height: 40px; border: 1px solid color-mix(in srgb, var(--agent-green) 15%, var(--agent-border)); border-radius: 11px; color: var(--agent-green); background: var(--agent-green-soft); font-size: 19px; }
.panel-heading p, .history-panel > header p, .plan-section > header p { margin-bottom: 4px; color: var(--agent-gold); font: 8px/1.2 ui-monospace, SFMono-Regular, Consolas, monospace; letter-spacing: 1.3px; }
.panel-heading h2 { color: var(--agent-text); font-size: 18px; font-weight: 650; letter-spacing: .4px; }
.field-label { display: block; margin: 20px 0 8px; color: var(--agent-text); font-size: 11px; font-weight: 600; }
.goal-input { overflow: hidden; border: 1px solid var(--agent-border); border-radius: 12px; background: var(--agent-soft); transition: border-color .2s, box-shadow .2s, background .2s; }
.goal-input:focus-within { border-color: #76a997; background: var(--agent-surface); box-shadow: 0 0 0 4px rgba(77, 137, 115, .08); }
textarea, input, select { width: 100%; border: 1px solid var(--agent-border); border-radius: 10px; outline: none; color: var(--agent-text); background: var(--agent-soft); transition: .2s; }
textarea { display: block; min-height: 128px; padding: 14px 15px 8px; border: 0; border-radius: 0; background: transparent; resize: vertical; font-size: 12px; line-height: 1.8; }
textarea:focus { box-shadow: none; }
input, select { padding: 11px 12px; font-size: 11px; }
input:focus, select:focus { border-color: #76a997; background: var(--agent-surface); box-shadow: 0 0 0 3px rgba(77, 137, 115, .08); }
textarea::placeholder, input::placeholder { color: var(--agent-faint); }
.field-meta { display: flex; justify-content: space-between; gap: 12px; padding: 7px 12px 9px; color: var(--agent-faint); font-size: 8px; }
.field-meta > span:last-child { flex-shrink: 0; font-variant-numeric: tabular-nums; }
.example-heading { display: flex; align-items: center; gap: 10px; margin: 17px 0 7px; color: var(--agent-muted); font-size: 9px; }
.example-heading i { flex: 1; height: 1px; background: var(--agent-border); }
.example-list { display: grid; gap: 4px; }
.example-list button { display: grid; grid-template-columns: 24px minmax(0, 1fr) 14px; gap: 8px; align-items: center; width: 100%; padding: 8px 7px; border: 0; border-radius: 8px; color: var(--agent-muted); background: transparent; text-align: left; font-size: 10px; cursor: pointer; transition: .18s; }
.example-index { color: var(--agent-faint); font: 8px/1 ui-monospace, SFMono-Regular, Consolas, monospace; }
.example-list svg { color: var(--agent-faint); font-size: 12px; transition: transform .18s; }
.example-list button:hover { color: var(--agent-green); background: var(--agent-green-soft); }
.example-list button:hover svg { transform: translateX(3px); color: var(--agent-green); }
.context-editor { margin-top: 17px; padding: 0 13px 13px; border: 1px solid var(--agent-border); border-radius: 11px; background: color-mix(in srgb, var(--agent-soft) 60%, transparent); }
.context-editor summary { display: flex; align-items: center; justify-content: space-between; padding: 12px 0; color: var(--agent-text); cursor: pointer; list-style: none; font-size: 11px; font-weight: 600; }
.context-editor summary::-webkit-details-marker { display: none; }
.context-editor summary > span { display: flex; align-items: center; gap: 7px; }
.context-editor summary svg { color: var(--agent-green); font-size: 14px; }
.context-editor summary small { color: var(--agent-faint); font-size: 8px; font-weight: 400; }
.context-description { margin: -4px 0 3px; color: var(--agent-faint); font-size: 9px; }
.context-editor .field-label { margin-top: 13px; }
.taste-options { display: flex; flex-wrap: wrap; gap: 6px; }
.taste-options button { padding: 5px 11px; border: 1px solid var(--agent-border); border-radius: 20px; color: var(--agent-muted); background: var(--agent-surface); font-size: 10px; cursor: pointer; transition: .18s; }
.taste-options button.selected { border-color: color-mix(in srgb, var(--agent-green) 45%, var(--agent-border)); color: var(--agent-green); background: var(--agent-green-soft); box-shadow: inset 0 0 0 1px color-mix(in srgb, var(--agent-green) 8%, transparent); }
.run-button { position: relative; overflow: hidden; display: grid; grid-template-columns: 34px minmax(0, 1fr) 18px; gap: 11px; align-items: center; width: 100%; margin-top: 22px; padding: 13px 15px; border: 0; border-radius: 12px; color: #f4f7f3; background: linear-gradient(115deg, #173e34, #286c58); text-align: left; cursor: pointer; box-shadow: 0 10px 24px rgba(28, 83, 65, .17); transition: transform .2s, box-shadow .2s, opacity .2s; }
.run-button::after { content: ''; position: absolute; inset: 0; background: linear-gradient(105deg, transparent 30%, rgba(255, 255, 255, .08), transparent 70%); transform: translateX(-100%); transition: transform .5s; }
.run-button:hover:not(:disabled) { transform: translateY(-2px); box-shadow: 0 14px 28px rgba(28, 83, 65, .22); }
.run-button:hover:not(:disabled)::after { transform: translateX(100%); }
.run-button:disabled { opacity: .42; cursor: not-allowed; box-shadow: none; }
.run-button-icon { display: grid; place-items: center; width: 34px; height: 34px; border-radius: 9px; color: #e3cd8f; background: rgba(255, 255, 255, .08); font-size: 16px; }
.run-button strong { display: block; font-size: 12px; font-weight: 600; }
.run-button small { display: block; margin-top: 3px; color: #91b5a6; font: 7px/1 ui-monospace, SFMono-Regular, Consolas, monospace; letter-spacing: 1px; }
.run-button > svg { color: #bdd2c7; }
.safety-note { display: flex; align-items: flex-start; gap: 6px; margin-top: 13px; color: var(--agent-faint); font-size: 8px; line-height: 1.6; }
.safety-note svg { flex-shrink: 0; margin-top: 1px; color: var(--agent-green); font-size: 11px; }

.history-panel { padding: 19px 16px 14px; }
.history-panel > header { display: flex; align-items: center; justify-content: space-between; padding: 0 5px 12px; }
.history-panel h3 { color: var(--agent-text); font-size: 13px; font-weight: 650; }
.history-panel h3 span { display: inline-grid; place-items: center; min-width: 18px; height: 18px; margin-left: 5px; border-radius: 9px; color: var(--agent-muted); background: var(--agent-soft); font-size: 8px; font-weight: 500; }
.history-panel > header button { display: grid; place-items: center; width: 28px; height: 28px; border: 1px solid var(--agent-border); border-radius: 8px; color: var(--agent-muted); background: var(--agent-surface); cursor: pointer; }
.history-list { display: grid; gap: 3px; max-height: 300px; overflow: auto; scrollbar-width: thin; }
.history-list > button { display: grid; grid-template-columns: 7px minmax(0, 1fr) 13px; gap: 10px; align-items: center; width: 100%; padding: 11px 9px; border: 1px solid transparent; border-radius: 10px; background: transparent; text-align: left; cursor: pointer; transition: .18s; }
.history-list > button:hover { background: var(--agent-soft); }
.history-list > button.active { border-color: color-mix(in srgb, var(--agent-green) 14%, var(--agent-border)); background: var(--agent-green-soft); }
.history-list > button > svg { color: var(--agent-faint); font-size: 12px; }
.history-list > button.active > svg { color: var(--agent-green); }
.history-status { width: 6px; height: 6px; border-radius: 50%; background: #b0b6b1; }
.history-status.completed { background: #439876; box-shadow: 0 0 0 3px rgba(67, 152, 118, .08); }
.history-status.completed-with-gaps { background: #cf9a3f; }
.history-status.failed { background: #c55d4e; }
.history-status.running, .history-status.queued { background: #4b91ae; }
.history-status.cancelling, .history-status.cancelled { background: #a09789; }
.history-content { min-width: 0; }
.history-content strong { display: block; overflow: hidden; color: var(--agent-text); font-size: 10px; font-weight: 500; text-overflow: ellipsis; white-space: nowrap; }
.history-content small { display: flex; align-items: center; gap: 5px; margin-top: 5px; color: var(--agent-faint); font-size: 8px; }
.history-content small i { width: 2px; height: 2px; border-radius: 50%; background: currentColor; }
.empty-history { display: flex; align-items: center; justify-content: center; gap: 7px; padding: 28px 5px; color: var(--agent-faint); font-size: 10px; }

/* Execution summary and workflow */
.execution-panel { overflow: hidden; min-height: 720px; }
.empty-execution { display: flex; flex-direction: column; align-items: center; justify-content: center; max-width: 680px; min-height: 720px; margin: auto; padding: 45px; text-align: center; }
.empty-graphic { display: flex; align-items: center; margin-bottom: 42px; }
.empty-graphic > span { display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 7px; width: 82px; height: 82px; border: 1px solid color-mix(in srgb, var(--agent-green) 22%, var(--agent-border)); border-radius: 20px; color: var(--agent-green); background: var(--agent-green-soft); font: 8px/1 ui-monospace, SFMono-Regular, Consolas, monospace; letter-spacing: 1px; }
.empty-graphic svg { font-size: 22px; }
.empty-graphic > i { position: relative; width: 48px; height: 1px; background: var(--agent-border); }
.empty-graphic > i::after { content: ''; position: absolute; right: 0; top: -2px; width: 5px; height: 5px; border-top: 1px solid var(--agent-muted); border-right: 1px solid var(--agent-muted); transform: rotate(45deg); }
.section-index { color: var(--agent-gold); font: 8px/1.3 ui-monospace, SFMono-Regular, Consolas, monospace; letter-spacing: 1.6px; font-weight: 600; }
.empty-execution h2 { margin: 13px 0; color: var(--agent-text); font-family: "Noto Serif SC", "Songti SC", "STSong", serif; font-size: 26px; font-weight: 650; }
.empty-execution > p:not(.section-index) { max-width: 530px; color: var(--agent-muted); font-size: 12px; line-height: 1.9; }
.empty-features { display: flex; flex-wrap: wrap; justify-content: center; gap: 10px; margin-top: 26px; }
.empty-features > span { display: flex; align-items: center; gap: 6px; padding: 8px 11px; border: 1px solid var(--agent-border); border-radius: 8px; color: var(--agent-muted); background: var(--agent-soft); font-size: 9px; }
.empty-features svg { color: var(--agent-green); }
.run-overview { padding: 27px 29px 0; background: linear-gradient(135deg, color-mix(in srgb, var(--agent-green-soft) 62%, var(--agent-surface)), var(--agent-surface) 64%); }
.run-header { display: flex; align-items: flex-start; justify-content: space-between; gap: 18px; }
.run-title { display: flex; align-items: center; flex-wrap: wrap; gap: 11px; margin: 9px 0 7px; }
.run-title h2 { color: var(--agent-text); font-size: 23px; font-weight: 650; letter-spacing: .3px; }
.status-pill { display: inline-flex; align-items: center; gap: 5px; padding: 4px 8px; border: 1px solid var(--agent-border); border-radius: 5px; color: var(--agent-muted); background: var(--agent-soft); font: 7px/1.2 ui-monospace, SFMono-Regular, Consolas, monospace; letter-spacing: .4px; }
.status-pill i { width: 4px; height: 4px; border-radius: 50%; background: currentColor; }
.status-pill.completed { border-color: #cce3d6; color: #337b5b; background: #e9f4ed; }
.status-pill.completed-with-gaps { border-color: #ead8ad; color: #936d27; background: #fff5df; }
.status-pill.failed { border-color: #edccc5; color: #a54b3e; background: #fff0ec; }
.status-pill.running, .status-pill.queued { border-color: #c7dce5; color: #35748e; background: #edf5f8; }
.run-meta { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; color: var(--agent-faint); font: 8px/1.4 ui-monospace, SFMono-Regular, Consolas, monospace; letter-spacing: .3px; }
.run-meta i { width: 2px; height: 2px; border-radius: 50%; background: currentColor; }
.run-actions { display: flex; gap: 7px; }
.run-actions button { display: inline-flex; align-items: center; justify-content: center; gap: 5px; min-height: 32px; padding: 7px 10px; border-radius: 8px; cursor: pointer; font-size: 9px; transition: .18s; }
.cancel-button { border: 1px solid #e4c8bf; color: #a55544; background: #fff8f5; }
.resume-button { border: 1px solid #b9d4c6; color: #2d7258; background: #f0f8f3; }
.icon-button { width: 32px; padding: 0 !important; border: 1px solid var(--agent-border); color: var(--agent-muted); background: var(--agent-surface); }
.run-actions svg { font-size: 12px; }
.goal-card { position: relative; margin: 21px 0 22px; padding: 16px 18px; border: 1px solid color-mix(in srgb, var(--agent-green) 12%, var(--agent-border)); border-left: 3px solid var(--agent-green); border-radius: 0 11px 11px 0; background: color-mix(in srgb, var(--agent-surface) 86%, var(--agent-green-soft)); }
.goal-card-label { display: flex; align-items: center; gap: 6px; margin-bottom: 8px; color: var(--agent-green); font: 7px/1 ui-monospace, SFMono-Regular, Consolas, monospace; letter-spacing: 1.2px; }
.goal-card-label svg { font-size: 12px; }
.goal-card > p { color: var(--agent-text); font-size: 12px; font-weight: 500; line-height: 1.8; }
.context-chips { display: flex; flex-wrap: wrap; gap: 5px; margin-top: 10px; }
.context-chips > span { padding: 3px 7px; border-radius: 4px; color: var(--agent-green); background: var(--agent-green-soft); font-size: 8px; }
.run-warning, .run-error { display: flex; align-items: flex-start; gap: 7px; margin: 0 0 15px; padding: 10px 13px; border-radius: 8px; font-size: 10px; line-height: 1.6; }
.run-warning { color: #8d6b24; background: #fff4db; }
.run-error { color: #a44a3c; background: #fff0ed; word-break: break-word; }
.run-warning svg, .run-error svg { flex-shrink: 0; margin-top: 2px; }
.execution-body { padding: 0 29px 29px; }
.execution-layout { display: grid; grid-template-columns: minmax(0, 1.25fr) minmax(210px, .75fr); gap: 22px; padding: 23px 0 25px; }
.plan-section { min-width: 0; }
.plan-section > header { display: flex; align-items: center; justify-content: space-between; margin-bottom: 15px; }
.plan-section h3 { color: var(--agent-text); font-size: 13px; font-weight: 650; }
.plan-section > header > span { color: var(--agent-faint); font-size: 8px; }
.plan-section > header > span b { color: var(--agent-green); font-size: 12px; font-weight: 600; }
.plan-list { list-style: none; }
.plan-list li { display: grid; grid-template-columns: 30px minmax(0, 1fr) auto; gap: 11px; min-height: 65px; align-items: start; }
.step-marker { position: relative; display: flex; justify-content: center; }
.step-marker > span { z-index: 1; display: grid; place-items: center; width: 27px; height: 27px; border: 1px solid var(--agent-border); border-radius: 8px; color: var(--agent-faint); background: var(--agent-surface); font: 9px/1 ui-monospace, SFMono-Regular, Consolas, monospace; transition: .2s; }
.step-marker > i { position: absolute; top: 27px; bottom: 0; width: 1px; background: var(--agent-border); }
.plan-list li:last-child .step-marker > i { display: none; }
.plan-list li.completed .step-marker > span { border-color: #9fc5b1; color: #2e7b59; background: #eaf4ed; }
.plan-list li.completed .step-marker > i { background: #c8ded1; }
.plan-list li.running .step-marker > span { border-color: #6c9fb2; color: #397e96; animation: pulse 1.3s infinite; }
.plan-list li.error .step-marker > span { border-color: #d78576; color: #b45242; }
.step-copy { padding-top: 2px; }
.step-copy strong { display: block; color: var(--agent-text); font-size: 11px; font-weight: 600; }
.step-copy small { display: block; margin-top: 5px; color: var(--agent-faint); font-size: 9px; }
.step-status { margin-top: 6px; color: var(--agent-faint); font-size: 8px; font-weight: 400; }
.plan-list li.completed .step-status { color: #4a8b6d; }
.plan-list li.running .step-status { color: #397e96; }
.plan-placeholder { display: flex; align-items: center; gap: 9px; min-height: 130px; color: var(--agent-faint); font-size: 10px; }
.metrics-section { display: grid; gap: 9px; }
.metric-card { position: relative; overflow: hidden; min-height: 94px; padding: 13px 15px; border: 1px solid var(--agent-border); border-radius: 11px; background: var(--agent-soft); }
.metric-card::after { content: ''; position: absolute; top: -20px; right: -20px; width: 60px; height: 60px; border-radius: 50%; background: color-mix(in srgb, var(--agent-green) 4%, transparent); }
.metric-label { display: flex; align-items: center; justify-content: space-between; color: var(--agent-muted); font-size: 9px; }
.metric-label svg { color: var(--agent-green); font-size: 13px; }
.metric-card > strong { display: block; margin: 5px 0 6px; color: var(--agent-green-deep); font-family: Georgia, "Times New Roman", serif; font-size: 25px; font-weight: 500; line-height: 1; font-variant-numeric: tabular-nums; }
:global([data-theme='dark'] .metric-card > strong) { color: #b6d7c7; }
.metric-card > strong em { margin-left: 4px; color: var(--agent-muted); font-family: inherit; font-size: 9px; font-style: normal; }
.metric-card > small { display: block; margin-top: 7px; color: var(--agent-faint); font-size: 8px; }
.metric-track { overflow: hidden; width: 100%; height: 3px; border-radius: 3px; background: var(--agent-border); }
.metric-track > i { display: block; height: 100%; border-radius: inherit; background: linear-gradient(90deg, #4c8a70, #85b49e); transition: width .5s ease; }
.citation-metric { display: flex; flex-direction: column; justify-content: center; }

/* Report, citations and recommendations */
.detail-tabs { display: inline-flex; gap: 4px; padding: 4px; border: 1px solid var(--agent-border); border-radius: 11px; background: var(--agent-soft); }
.detail-tabs button { display: inline-flex; align-items: center; justify-content: center; gap: 6px; min-height: 34px; padding: 7px 12px; border: 0; border-radius: 8px; color: var(--agent-muted); background: transparent; cursor: pointer; font-size: 10px; transition: .18s; }
.detail-tabs button > svg { font-size: 13px; }
.detail-tabs button.active { color: var(--agent-green); background: var(--agent-surface); box-shadow: 0 2px 8px rgba(38, 57, 48, .07); font-weight: 600; }
.detail-tabs button > span { display: inline-grid; place-items: center; min-width: 16px; height: 16px; border-radius: 8px; color: var(--agent-muted); background: var(--agent-border); font-size: 8px; }
.report-section, .trace-section, .event-section { min-height: 265px; padding-top: 20px; }
.report-document { position: relative; overflow: hidden; padding: 19px 20px; border: 1px solid var(--agent-border); border-radius: 12px; background: linear-gradient(135deg, var(--agent-soft), var(--agent-surface)); }
.report-document::after { content: '证'; position: absolute; right: 12px; bottom: -26px; color: color-mix(in srgb, var(--agent-green) 3.5%, transparent); font: 100px/1 "Songti SC", "STSong", serif; pointer-events: none; }
.report-document > header { position: relative; z-index: 1; display: flex; align-items: center; gap: 10px; }
.report-document > header > span { display: grid; place-items: center; width: 34px; height: 34px; border-radius: 9px; color: var(--agent-green); background: var(--agent-green-soft); font-size: 16px; }
.report-document > header small { display: block; color: var(--agent-gold); font: 7px/1 ui-monospace, SFMono-Regular, Consolas, monospace; letter-spacing: 1px; }
.report-document > header h3 { margin-top: 4px; color: var(--agent-text); font-size: 13px; font-weight: 650; }
.report-meta { position: relative; z-index: 1; display: flex; flex-wrap: wrap; gap: 5px; margin: 15px 0 11px; }
.report-meta > span { padding: 4px 6px; border: 1px solid color-mix(in srgb, var(--agent-green) 10%, var(--agent-border)); border-radius: 4px; color: var(--agent-green); background: var(--agent-green-soft); font: 7px/1 ui-monospace, SFMono-Regular, Consolas, monospace; letter-spacing: .2px; }
.report-summary { position: relative; z-index: 1; color: var(--agent-text); font-size: 11px; line-height: 2; white-space: pre-wrap; }
.limitations { margin-top: 12px; padding: 12px 15px; border: 1px solid #ecdfbd; border-radius: 9px; color: #856d37; background: #fff8e9; font-size: 10px; }
.limitations > strong { display: flex; align-items: center; gap: 6px; }
.limitations ul { margin: 6px 0 0 17px; }
.citation-section, .recommendation-section { margin-top: 23px; }
.citation-section > h3, .recommendation-section > h3 { display: flex; align-items: center; gap: 7px; margin-bottom: 11px; color: var(--agent-text); font-size: 12px; font-weight: 650; }
.section-title-icon { display: grid; place-items: center; width: 25px; height: 25px; border-radius: 7px; color: var(--agent-green); background: var(--agent-green-soft); font-size: 13px; }
.citation-section > h3 > small, .recommendation-section > h3 > small { overflow: hidden; margin-left: 2px; color: var(--agent-faint); font-size: 8px; font-weight: 400; text-overflow: ellipsis; white-space: nowrap; }
.citation-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
.citation-grid > button { display: grid; grid-template-columns: 29px minmax(0, 1fr) 13px; gap: 9px; align-items: center; min-width: 0; padding: 12px; border: 1px solid var(--agent-border); border-radius: 10px; background: var(--agent-surface); text-align: left; cursor: pointer; transition: .18s; }
.citation-grid > button:hover { border-color: #a9c8b8; background: var(--agent-green-soft); transform: translateY(-1px); }
.citation-index { display: grid; place-items: center; width: 29px; height: 29px; border: 1px solid color-mix(in srgb, var(--agent-green) 12%, var(--agent-border)); border-radius: 7px; color: var(--agent-green); background: var(--agent-green-soft); font: 8px/1 ui-monospace, SFMono-Regular, Consolas, monospace; }
.citation-copy { min-width: 0; }
.citation-copy strong { display: block; overflow: hidden; color: var(--agent-text); font-size: 10px; font-weight: 600; text-overflow: ellipsis; white-space: nowrap; }
.citation-copy small { display: -webkit-box; overflow: hidden; margin-top: 5px; color: var(--agent-muted); font-size: 8px; line-height: 1.5; -webkit-line-clamp: 2; -webkit-box-orient: vertical; }
.citation-grid > button > svg { color: var(--agent-faint); font-size: 12px; }
.recommendation-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 9px; }
.recommendation-grid > article { min-width: 0; padding: 14px; border: 1px solid var(--agent-border); border-radius: 11px; background: var(--agent-soft); }
.recommendation-grid article > header { display: grid; grid-template-columns: 26px minmax(0, 1fr) auto; gap: 9px; align-items: center; }
.recommend-rank { color: var(--agent-gold); font: 10px/1 Georgia, serif; }
.recommendation-grid article > header > div { min-width: 0; }
.recommendation-grid article > header strong { display: block; overflow: hidden; color: var(--agent-text); font-size: 11px; font-weight: 650; text-overflow: ellipsis; white-space: nowrap; }
.recommendation-grid article > header div > span { display: block; margin-top: 4px; color: var(--agent-muted); font-size: 8px; }
.recommendation-grid article > header > b { color: var(--agent-green); font: 13px/1 Georgia, serif; text-align: right; }
.recommendation-grid article > header > b small { display: block; margin-top: 4px; color: var(--agent-faint); font: 6px/1 ui-monospace, SFMono-Regular, Consolas, monospace; letter-spacing: .5px; }
.recommendation-grid ul { display: flex; flex-wrap: wrap; gap: 5px 13px; margin: 12px 0 0 16px; color: var(--agent-muted); font-size: 8px; line-height: 1.6; }
.waiting-report { display: flex; flex-direction: column; align-items: center; justify-content: center; min-height: 260px; color: var(--agent-muted); text-align: center; }
.waiting-report > div { display: flex; margin-bottom: 14px; }
.waiting-report p { font-size: 11px; }
.waiting-report small { margin-top: 7px; color: var(--agent-faint); font-size: 8px; }
.loading-dot { width: 6px; height: 6px; margin: 3px; border-radius: 50%; background: #609581; animation: blink 1s infinite alternate; }
.loading-dot:nth-child(2) { animation-delay: .2s; }
.loading-dot:nth-child(3) { animation-delay: .4s; }

/* Tool traces and event timeline */
.trace-section > article { overflow: hidden; margin-bottom: 9px; border: 1px solid var(--agent-border); border-radius: 11px; }
.trace-heading { display: grid; grid-template-columns: 27px minmax(0, 1fr) auto auto 18px; gap: 10px; align-items: center; width: 100%; padding: 13px; border: 0; background: var(--agent-soft); text-align: left; cursor: pointer; }
.trace-status { display: grid; place-items: center; width: 25px; height: 25px; border-radius: 7px; color: #337c5c; background: #e4f2e9; font-size: 10px; }
.trace-status.error { color: #b04d3e; background: #fde8e4; }
.trace-name { min-width: 0; }
.trace-name strong { display: block; color: var(--agent-text); font-size: 10px; font-weight: 600; }
.trace-name small { display: block; overflow: hidden; margin-top: 4px; color: var(--agent-faint); font: 8px/1.2 ui-monospace, SFMono-Regular, Consolas, monospace; text-overflow: ellipsis; white-space: nowrap; }
.trace-method { padding: 3px 5px; border-radius: 4px; color: var(--agent-green); background: var(--agent-green-soft); font: 7px/1 ui-monospace, SFMono-Regular, Consolas, monospace; }
.trace-heading > b { color: var(--agent-muted); font: 8px/1 ui-monospace, SFMono-Regular, Consolas, monospace; font-weight: 400; white-space: nowrap; }
.trace-heading > i { color: var(--agent-muted); font-style: normal; font-size: 15px; text-align: center; }
.trace-body { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 11px; padding: 14px; border-top: 1px solid var(--agent-border); }
.trace-body h4 { display: flex; align-items: center; gap: 6px; margin-bottom: 7px; color: var(--agent-muted); font-size: 9px; font-weight: 500; }
.trace-body h4 > span { color: var(--agent-gold); font: 7px/1 ui-monospace, SFMono-Regular, Consolas, monospace; }
.trace-body pre { max-height: 360px; overflow: auto; margin: 0; padding: 14px; border: 1px solid #2a3d35; border-radius: 9px; color: #bed4c9; background: #14201c; font: 9px/1.7 ui-monospace, SFMono-Regular, Consolas, monospace; white-space: pre-wrap; word-break: break-word; scrollbar-width: thin; }
.trace-body > .run-error { grid-column: 1 / -1; margin: 0; }
.event-section ol { list-style: none; }
.event-section li { display: grid; grid-template-columns: 16px minmax(0, 1fr); gap: 10px; min-height: 58px; }
.event-section li > span { position: relative; display: flex; justify-content: center; }
.event-section li > span::after { content: ''; position: absolute; top: 15px; bottom: 0; width: 1px; background: var(--agent-border); }
.event-section li:last-child > span::after { display: none; }
.event-section li > span i { z-index: 1; width: 7px; height: 7px; margin-top: 5px; border: 2px solid var(--agent-surface); border-radius: 50%; background: #6a9c89; box-shadow: 0 0 0 1px #6a9c89; }
.event-section li > span.error i { background: #c35c4d; box-shadow: 0 0 0 1px #c35c4d; }
.event-section li > span.warning i { background: #d39e36; box-shadow: 0 0 0 1px #d39e36; }
.event-section strong { display: block; color: var(--agent-text); font-size: 10px; font-weight: 550; }
.event-section small { display: block; margin-top: 5px; color: var(--agent-faint); font: 8px/1.3 ui-monospace, SFMono-Regular, Consolas, monospace; }
.empty-detail { display: flex; align-items: center; justify-content: center; gap: 8px; min-height: 180px; color: var(--agent-faint); font-size: 10px; }
.spinning { animation: spin 1s linear infinite; }

@keyframes spin { to { transform: rotate(360deg); } }
@keyframes pulse { 50% { box-shadow: 0 0 0 6px rgba(73, 139, 160, .1); } }
@keyframes blink { to { opacity: .2; transform: translateY(-3px); } }

@media (max-width: 1180px) {
  .agent-hero { grid-template-columns: minmax(0, 1fr) 340px; gap: 28px; padding: 44px 40px 58px; }
  .console-grid { grid-template-columns: 330px minmax(0, 1fr); gap: 18px; }
  .composer-panel { padding: 22px; }
  .execution-layout { grid-template-columns: 1fr; }
  .metrics-section { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .metric-card { min-height: 105px; }
  .runtime-strip { margin-right: 16px; margin-left: 16px; }
  .runtime-strip > div { padding: 14px; }
  .runtime-icon { display: none; }
}
@media (max-width: 900px) {
  .agent-main { padding: 20px 18px 50px; }
  .agent-hero { grid-template-columns: 1fr; min-height: 0; padding: 35px 32px 42px; }
  .hero-blueprint { display: none; }
  .hero-copy { max-width: 660px; }
  .agent-hero h1 { font-size: 42px; }
  .hero-mobile-flow { display: flex; align-items: center; margin-top: 25px; }
  .hero-mobile-flow > span { display: inline-flex; align-items: center; gap: 5px; color: #a8bdb2; font-size: 9px; white-space: nowrap; }
  .hero-mobile-flow > span svg { color: #c4ae71; font-size: 13px; }
  .hero-mobile-flow > i { flex: 1; min-width: 10px; height: 1px; margin: 0 8px; background: linear-gradient(90deg, #3e5d50, #6f887b, #3e5d50); }
  .runtime-strip { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .runtime-strip > div:nth-child(2)::after { display: none; }
  .runtime-strip > div:nth-child(-n+2) { border-bottom: 1px solid var(--agent-border); }
  .runtime-icon { display: grid; }
  .console-grid { grid-template-columns: 1fr; }
  .composer-column { grid-template-columns: minmax(0, 1.15fr) minmax(270px, .85fr); align-items: start; }
  .history-list { max-height: 350px; }
  .execution-panel { min-height: 620px; }
  .citation-grid, .recommendation-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 680px) {
  .agent-main { padding: 15px 13px 40px; }
  .agent-hero { padding: 28px 24px 34px; border-radius: 20px; }
  .agent-hero h1 { margin: 18px 0 14px; font-size: 34px; line-height: 1.28; }
  .hero-description { font-size: 12px; line-height: 1.85; }
  .hero-proof { display: none; }
  .hero-tags { margin-top: 20px; }
  .hero-tags > span { padding: 6px 9px; font-size: 9px; }
  .hero-mobile-flow { margin-top: 22px; }
  .hero-mobile-flow > span { flex-direction: column; gap: 4px; font-size: 8px; }
  .hero-mobile-flow > i { margin: 0 5px 14px; }
  .runtime-strip { margin: -18px 10px 20px; }
  .runtime-strip > div { min-height: 68px; padding: 12px; }
  .runtime-icon { flex-basis: 30px; width: 30px; height: 30px; font-size: 14px; }
  .runtime-strip strong { font-size: 9px; }
  .composer-column { grid-template-columns: 1fr; }
  .composer-panel { padding: 23px; }
  .run-overview { padding: 22px 20px 0; }
  .execution-body { padding: 0 20px 22px; }
  .run-header { flex-direction: column; }
  .run-actions { align-self: flex-end; margin-top: -38px; }
  .run-title { padding-right: 70px; }
  .execution-layout { gap: 16px; }
  .citation-grid, .recommendation-grid { grid-template-columns: 1fr; }
  .trace-body { grid-template-columns: 1fr; }
}
@media (max-width: 470px) {
  .hero-overline { gap: 9px; }
  .eyebrow { font-size: 8px; letter-spacing: 1.8px; }
  .agent-hero h1 { font-size: 29px; letter-spacing: 1px; }
  .hero-version { font-size: 7px; }
  .runtime-icon { display: none; }
  .runtime-strip > div { padding: 12px 14px; }
  .metrics-section { grid-template-columns: 1fr; }
  .metric-card { min-height: 94px; }
  .run-title { flex-direction: column; align-items: flex-start; padding-right: 60px; }
  .detail-tabs { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); width: 100%; }
  .detail-tabs button { gap: 4px; padding: 7px 5px; font-size: 9px; }
  .detail-tabs button > svg { display: none; }
  .empty-graphic { transform: scale(.78); }
  .empty-execution { padding: 26px 18px; }
  .empty-execution h2 { font-size: 22px; }
  .trace-heading { grid-template-columns: 25px minmax(0, 1fr) auto 16px; }
  .trace-method { display: none; }
}
@media (prefers-reduced-motion: reduce) {
  .agent-page *, .agent-page *::before, .agent-page *::after { scroll-behavior: auto !important; animation-duration: .01ms !important; animation-iteration-count: 1 !important; transition-duration: .01ms !important; }
}
</style>
