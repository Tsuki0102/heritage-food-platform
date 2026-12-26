<template>
  <div class="agent-page">
    <Header />
    <main class="agent-main">
      <section class="agent-hero">
        <div class="hero-grid" />
        <div class="hero-copy">
          <p class="eyebrow"><span /> HERITAGE AGENT · V3.0</p>
          <h1>从回答问题，<br><em>进化为完成任务</em></h1>
          <p class="hero-description">一个目标，自动完成规划、检索、推荐、证据审校与报告。每一步工具调用都可观察，每一项事实都有来源。</p>
          <div class="hero-tags">
            <span>LangGraph 状态图</span><span>MCP 工具服务</span><span>SQLite 检查点</span><span>只读安全边界</span>
          </div>
        </div>
        <div class="runtime-orbit" aria-label="Agent 节点示意">
          <div class="orbit orbit-one" /><div class="orbit orbit-two" />
          <div class="core-node"><small>SUPERVISOR</small><strong>智研</strong><i :class="{ online: capabilities }" /></div>
          <span class="satellite node-research">检索<small>RESEARCH</small></span>
          <span class="satellite node-recommend">推荐<small>RECOMMEND</small></span>
          <span class="satellite node-verify">审校<small>VERIFY</small></span>
        </div>
      </section>

      <section class="runtime-strip">
        <div><i :class="{ online: capabilities }" /><span>Agent Runtime</span><strong>{{ capabilities ? '已连接' : '未连接' }}</strong></div>
        <div><span>规划模式</span><strong>{{ plannerModeLabel(capabilities?.plannerMode || 'PENDING') }}</strong></div>
        <div><span>持久化</span><strong>{{ capabilities?.checkpointStore || 'SQLite' }} Checkpoint</strong></div>
        <div><span>工具边界</span><strong>READ ONLY · {{ capabilities?.tools.length ?? 4 }} TOOLS</strong></div>
      </section>

      <p v-if="serviceError" class="service-error">{{ serviceError }} <button @click="loadCapabilities">重新连接</button></p>

      <section class="console-grid">
        <aside class="composer-column">
          <article class="panel composer-panel">
            <header class="panel-heading">
              <div><span class="section-number">01</span><div><h2>提交一个研究目标</h2><p>Goal-oriented Agent Execution</p></div></div>
            </header>
            <form @submit.prevent="createRun">
              <label class="field-label" for="agent-goal">你希望 Agent 完成什么？</label>
              <textarea id="agent-goal" v-model="goal" rows="5" maxlength="500"
                        placeholder="例如：我喜欢麻辣，请推荐四川非遗美食，并介绍北京烤鸭工艺" />
              <div class="field-meta"><span>复杂目标会自动拆分为可观察节点</span><span>{{ goal.length }}/500</span></div>

              <div class="example-list">
                <button v-for="example in examples" :key="example.goal" type="button" @click="useExample(example)">
                  {{ example.label }} <span>↗</span>
                </button>
              </div>

              <details class="context-editor" :open="Boolean(region || selectedTastes.length)">
                <summary>偏好上下文 <span>可选，供规划器与推荐工具使用</span></summary>
                <label class="field-label" for="agent-region">偏好地域</label>
                <input id="agent-region" v-model="region" maxlength="30" placeholder="例如：四川；留空则不限">
                <label class="field-label">风味偏好</label>
                <div class="taste-options">
                  <button v-for="taste in tasteOptions" :key="taste" type="button"
                          :class="{ selected: selectedTastes.includes(taste) }" @click="toggleTaste(taste)">{{ taste }}</button>
                </div>
                <label class="field-label" for="agent-limit">推荐数量</label>
                <select id="agent-limit" v-model.number="limit"><option v-for="n in 5" :key="n" :value="n">{{ n }} 项</option></select>
              </details>

              <button class="run-button" type="submit" :disabled="creating || goal.trim().length < 3">
                <span>{{ creating ? '正在创建任务…' : '启动 Agent 任务' }}</span><b>→</b>
              </button>
            </form>
            <p class="safety-note"><span>✓</span> 当前工具均为只读，不会自动修改知识库或用户数据。</p>
          </article>

          <article class="panel history-panel">
            <header><h3>最近任务</h3><button :disabled="loadingHistory" @click="loadHistory">刷新</button></header>
            <div v-if="history.length" class="history-list">
              <button v-for="item in history" :key="item.runId" :class="{ active: activeRun?.runId === item.runId }"
                      @click="selectRun(item)">
                <span class="history-status" :class="statusClass(item.status)" />
                <span><strong>{{ item.goal }}</strong><small>{{ agentStatusLabel(item.status) }} · {{ formatTime(item.createdAt) }}</small></span>
                <b>›</b>
              </button>
            </div>
            <p v-else class="empty-history">暂无历史任务，提交一个目标开始。</p>
          </article>
        </aside>

        <article class="panel execution-panel">
          <div v-if="!activeRun" class="empty-execution">
            <div class="empty-graphic"><span>PLAN</span><i /><span>ACT</span><i /><span>VERIFY</span></div>
            <p class="section-index">02 / AGENT EXECUTION CENTER</p>
            <h2>看见 AI 如何完成一项任务</h2>
            <p>这里不会只显示一段最终文本。你可以核对规划模式、节点状态、工具输入输出、实际引用与证据缺口。</p>
            <ul><li>任务状态持久化，页面刷新后仍可读取</li><li>支持运行取消与失败、取消后的检查点恢复</li><li>没有来源时明确降级，不补写“看起来合理”的事实</li></ul>
          </div>

          <template v-else>
            <header class="run-header">
              <div>
                <p class="section-index">02 / AGENT EXECUTION CENTER</p>
                <div class="run-title"><h2>{{ agentStatusLabel(activeRun.status) }}</h2><span class="status-pill" :class="statusClass(activeRun.status)">{{ activeRun.status }}</span></div>
                <p class="run-id">RUN {{ activeRun.runId.slice(0, 12) }} · {{ plannerModeLabel(activeRun.plannerMode) }}</p>
              </div>
              <div class="run-actions">
                <button v-if="canCancel" :disabled="actionPending" class="cancel-button" @click="cancelRun">取消任务</button>
                <button v-if="canResume" :disabled="actionPending" class="resume-button" @click="resumeRun">从检查点恢复</button>
                <button class="icon-button" title="刷新任务" @click="refreshRun">↻</button>
              </div>
            </header>

            <div class="goal-card"><span>目标</span><p>{{ activeRun.goal }}</p></div>
            <p v-if="activeRun.plannerWarning" class="run-warning">{{ activeRun.plannerWarning }}</p>
            <p v-if="activeRun.error" class="run-error">{{ activeRun.error }}</p>

            <div class="execution-layout">
              <section class="plan-section">
                <header><h3>执行计划</h3><span>{{ completedSteps }}/{{ activeRun.plan.length }} 节点</span></header>
                <ol class="plan-list">
                  <li v-for="(step, index) in activeRun.plan" :key="step.id" :class="step.status">
                    <div class="step-marker"><span>{{ stepIcon(step.status, index) }}</span><i /></div>
                    <div><strong>{{ step.title }}</strong><small>{{ agentToolLabel(step.tool) }}</small></div>
                    <b>{{ stepStatusLabel(step.status) }}</b>
                  </li>
                </ol>
              </section>

              <section class="metrics-section">
                <div><span>工具成功率</span><strong>{{ asPercent(activeRun.metrics.toolSuccessRate) }}</strong><small>{{ activeRun.metrics.toolCallCount ?? 0 }} 次真实调用</small></div>
                <div><span>证据覆盖率</span><strong>{{ asPercent(activeRun.metrics.evidenceCoverage) }}</strong><small>按计划所需证据计算</small></div>
                <div><span>引用来源</span><strong>{{ activeRun.metrics.citationCount ?? activeRun.citations.length }}</strong><small>来自 Java 知识引擎</small></div>
              </section>
            </div>

            <nav class="detail-tabs">
              <button :class="{ active: activeTab === 'report' }" @click="activeTab = 'report'">执行报告</button>
              <button :class="{ active: activeTab === 'traces' }" @click="activeTab = 'traces'">工具轨迹 <span>{{ activeRun.traces.length }}</span></button>
              <button :class="{ active: activeTab === 'events' }" @click="activeTab = 'events'">事件日志 <span>{{ activeRun.events.length }}</span></button>
            </nav>

            <section v-if="activeTab === 'report'" class="report-section">
              <template v-if="activeRun.report.summary">
                <div class="report-meta"><span>{{ activeRun.report.generationMode }}</span><span>{{ activeRun.verification.policy }}</span></div>
                <p class="report-summary">{{ activeRun.report.summary }}</p>
                <div v-if="activeRun.report.limitations?.length" class="limitations">
                  <strong>证据与执行限制</strong><ul><li v-for="item in activeRun.report.limitations" :key="item">{{ item }}</li></ul>
                </div>
                <div v-if="activeRun.citations.length" class="citation-section">
                  <h3>实际引用 <span>仅来自工具返回</span></h3>
                  <button v-for="(source, index) in activeRun.citations" :key="source.sourceId" @click="openFood(source.foodId)">
                    <span>S{{ index + 1 }}</span><span><strong>{{ citationTitle(source.foodName, source.section) }}</strong><small>{{ source.snippet }}</small></span><b>↗</b>
                  </button>
                </div>
                <div v-if="activeRun.recommendation.items?.length" class="recommendation-section">
                  <h3>推荐结果 <span>{{ activeRun.recommendation.strategy }}</span></h3>
                  <article v-for="item in activeRun.recommendation.items" :key="item.id">
                    <div><strong>{{ item.name }}</strong><span>{{ item.region }} · {{ item.taste }}</span></div>
                    <ul><li v-for="reason in item.reasons" :key="reason">{{ reason }}</li></ul>
                  </article>
                </div>
              </template>
              <div v-else class="waiting-report"><span class="loading-dot" /><span class="loading-dot" /><span class="loading-dot" /><p>Agent 正在执行，报告将在审校后生成。</p></div>
            </section>

            <section v-else-if="activeTab === 'traces'" class="trace-section">
              <article v-for="trace in activeRun.traces" :key="`${trace.tool}-${trace.timestamp}`">
                <button class="trace-heading" @click="toggleTrace(trace)">
                  <span :class="trace.status">{{ trace.status === 'success' ? '✓' : '!' }}</span>
                  <span><strong>{{ agentToolLabel(trace.tool) }}</strong><small>{{ trace.tool }}</small></span>
                  <b>{{ trace.latencyMs }} ms</b><i>{{ isTraceExpanded(trace) ? '−' : '+' }}</i>
                </button>
                <div v-if="isTraceExpanded(trace)" class="trace-body">
                  <div><h4>结构化输入</h4><pre>{{ prettyJson(trace.input) }}</pre></div>
                  <div><h4>工具实际输出</h4><pre>{{ prettyJson(trace.output) }}</pre></div>
                  <p v-if="trace.error" class="run-error">{{ trace.error }}</p>
                </div>
              </article>
              <p v-if="!activeRun.traces.length" class="empty-detail">工具调用后将在这里显示真实输入与输出。</p>
            </section>

            <section v-else class="event-section">
              <ol><li v-for="item in [...activeRun.events].reverse()" :key="`${item.name}-${item.timestamp}`">
                <span :class="item.level" /><div><strong>{{ item.message }}</strong><small>{{ item.name }} · {{ formatTime(item.timestamp) }}</small></div>
              </li></ol>
              <p v-if="!activeRun.events.length" class="empty-detail">等待 Agent 事件。</p>
            </section>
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
import Header from '../components/Header.vue'
import Footer from '../components/Footer.vue'
import { agentApi, type AgentCapabilities, type AgentRun, type AgentRunStatus, type AgentTrace } from '../api/agentApi'
import { agentStatusLabel, agentToolLabel, asPercent, isTerminalAgentStatus, plannerModeLabel } from '../utils/agent'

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
.agent-page { min-height: 100vh; background: #f5f2ec; }
.agent-main { max-width: 1480px; margin: 0 auto; padding: 28px 28px 64px; }
.agent-hero { min-height: 360px; position: relative; overflow: hidden; display: grid; grid-template-columns: 1.35fr 1fr; align-items: center; padding: 54px 68px; color: #fff; border-radius: 28px; background: radial-gradient(circle at 82% 20%, rgba(41, 151, 137, .22), transparent 32%), radial-gradient(circle at 12% 90%, rgba(200, 22, 29, .25), transparent 35%), linear-gradient(130deg, #111c1d, #172526 55%, #101718); box-shadow: 0 24px 70px rgba(25, 36, 35, .18); }
.hero-grid { position: absolute; inset: 0; opacity: .08; background-image: linear-gradient(rgba(255,255,255,.4) 1px, transparent 1px), linear-gradient(90deg, rgba(255,255,255,.4) 1px, transparent 1px); background-size: 44px 44px; mask-image: linear-gradient(90deg, #000, transparent 85%); }
.hero-copy { position: relative; z-index: 2; }
.eyebrow { display: flex; align-items: center; gap: 10px; color: #9db7b0; font-size: 11px; letter-spacing: 3px; font-weight: 700; }
.eyebrow span { width: 26px; height: 1px; background: #d4af37; }
.agent-hero h1 { margin: 18px 0; font-size: clamp(36px, 4vw, 58px); line-height: 1.16; letter-spacing: 2px; font-weight: 700; }
.agent-hero h1 em { color: #e3c873; font-style: normal; }
.hero-description { max-width: 620px; color: #b9c8c4; font-size: 16px; line-height: 1.9; }
.hero-tags { display: flex; flex-wrap: wrap; gap: 9px; margin-top: 28px; }
.hero-tags span { padding: 7px 12px; border: 1px solid rgba(184, 211, 203, .18); border-radius: 30px; color: #c5d6d1; background: rgba(255,255,255,.04); font-size: 12px; }
.runtime-orbit { width: 280px; height: 280px; position: relative; justify-self: center; }
.orbit { position: absolute; border: 1px solid rgba(139, 185, 174, .2); border-radius: 50%; inset: 30px; }
.orbit-two { inset: 0; border-style: dashed; animation: spin 35s linear infinite; }
.core-node { position: absolute; inset: 90px; display: flex; flex-direction: column; align-items: center; justify-content: center; border-radius: 50%; background: linear-gradient(145deg, #263b3a, #172725); border: 1px solid rgba(212,175,55,.45); box-shadow: 0 0 50px rgba(73, 155, 140, .18); }
.core-node small { font-size: 8px; letter-spacing: 1.5px; color: #8aa49d; }
.core-node strong { font-size: 30px; color: #e7d9a5; }
.core-node i { width: 7px; height: 7px; border-radius: 50%; background: #7b8582; margin-top: 7px; }
.core-node i.online { background: #57c6a4; box-shadow: 0 0 12px #57c6a4; }
.satellite { position: absolute; width: 86px; height: 62px; display: flex; flex-direction: column; align-items: center; justify-content: center; border-radius: 14px; background: rgba(27, 47, 45, .96); border: 1px solid rgba(128, 171, 160, .28); color: #d8e4df; font-weight: 600; box-shadow: 0 8px 20px rgba(0,0,0,.18); }
.satellite small { color: #7f9c94; font-size: 7px; letter-spacing: 1px; }
.node-research { left: 0; top: 34px; }.node-recommend { right: -4px; top: 68px; }.node-verify { bottom: 0; left: 96px; }
@keyframes spin { to { transform: rotate(360deg); } }
.runtime-strip { display: grid; grid-template-columns: repeat(4, 1fr); gap: 1px; margin: 18px 0 26px; padding: 0 16px; }
.runtime-strip > div { min-height: 70px; display: flex; flex-direction: column; justify-content: center; position: relative; padding: 10px 20px; border-right: 1px solid #ddd6ca; }
.runtime-strip > div:last-child { border: 0; }
.runtime-strip span { color: #8a8a80; font-size: 11px; letter-spacing: .6px; }
.runtime-strip strong { color: #283733; font-size: 13px; margin-top: 4px; }
.runtime-strip i { position: absolute; left: 2px; top: 24px; width: 7px; height: 7px; border-radius: 50%; background: #a2a49e; }
.runtime-strip i.online { background: #2b9c79; box-shadow: 0 0 0 4px rgba(43,156,121,.1); }
.service-error { padding: 13px 18px; margin-bottom: 18px; border-radius: 10px; background: #fff0e8; color: #a44225; }
.service-error button { margin-left: 12px; border: 0; background: none; color: inherit; text-decoration: underline; cursor: pointer; }
.console-grid { display: grid; grid-template-columns: 370px minmax(0, 1fr); gap: 22px; align-items: start; }
.composer-column { display: grid; gap: 18px; }
.panel { background: rgba(255,255,255,.94); border: 1px solid #e2ddd3; border-radius: 20px; box-shadow: 0 10px 36px rgba(52,45,34,.055); }
.composer-panel { padding: 26px; }
.panel-heading > div { display: flex; gap: 14px; align-items: center; }
.section-number { width: 38px; height: 38px; display: grid; place-items: center; color: #ae822b; border: 1px solid #d9c693; border-radius: 50%; font-family: Georgia, serif; }
.panel-heading h2 { font-size: 19px; color: #23322e; }.panel-heading p { color: #9b9a91; font-size: 10px; letter-spacing: 1px; }
.field-label { display: block; margin: 24px 0 8px; color: #4c5752; font-size: 12px; font-weight: 600; }
textarea, input, select { width: 100%; border: 1px solid #dcd8ce; border-radius: 11px; background: #faf9f6; color: #27332f; outline: none; transition: .2s; }
textarea { resize: vertical; min-height: 118px; padding: 14px; line-height: 1.75; }
input, select { padding: 11px 12px; }
textarea:focus, input:focus, select:focus { border-color: #609b8b; box-shadow: 0 0 0 3px rgba(74,139,123,.09); background: #fff; }
.field-meta { display: flex; justify-content: space-between; color: #a4a39a; font-size: 10px; margin-top: 6px; }
.example-list { display: grid; gap: 6px; margin-top: 16px; }
.example-list button { display: flex; justify-content: space-between; padding: 8px 10px; color: #63716b; background: none; border: 0; border-radius: 8px; text-align: left; font-size: 12px; cursor: pointer; }
.example-list button:hover { background: #f0f5f2; color: #24705f; }
.context-editor { margin-top: 16px; padding: 0 12px 12px; border: 1px solid #e6e1d8; border-radius: 11px; }
.context-editor summary { padding: 12px 0; cursor: pointer; color: #4b5c55; font-size: 12px; font-weight: 600; }
.context-editor summary span { color: #a09e95; font-size: 10px; font-weight: 400; margin-left: 5px; }
.context-editor .field-label { margin-top: 12px; }
.taste-options { display: flex; flex-wrap: wrap; gap: 6px; }
.taste-options button { padding: 6px 11px; border: 1px solid #ddd8cd; border-radius: 20px; background: #fff; color: #6a736e; font-size: 11px; cursor: pointer; }
.taste-options button.selected { border-color: #4b8d7b; background: #eaf4ef; color: #256a56; }
.run-button { width: 100%; display: flex; justify-content: space-between; align-items: center; margin-top: 22px; padding: 14px 18px; border: 0; border-radius: 11px; background: linear-gradient(120deg, #173d35, #276b5b); color: #fff; cursor: pointer; font-weight: 600; box-shadow: 0 8px 18px rgba(30,91,75,.18); }
.run-button:disabled { opacity: .45; cursor: not-allowed; }.run-button b { font-size: 20px; }
.safety-note { margin-top: 14px; color: #8a918c; font-size: 10px; line-height: 1.7; }.safety-note span { color: #31846a; margin-right: 5px; }
.history-panel { padding: 18px; }
.history-panel > header { display: flex; justify-content: space-between; align-items: center; padding: 0 4px 12px; }
.history-panel h3 { font-size: 14px; }.history-panel header button { border: 0; background: none; color: #548475; cursor: pointer; font-size: 11px; }
.history-list { display: grid; gap: 4px; max-height: 320px; overflow: auto; }
.history-list > button { display: grid; grid-template-columns: 8px minmax(0,1fr) 10px; gap: 9px; align-items: center; width: 100%; padding: 10px 8px; border: 0; border-radius: 9px; background: transparent; text-align: left; cursor: pointer; }
.history-list > button:hover, .history-list > button.active { background: #f0f4f1; }
.history-list strong { display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: #47534e; font-size: 11px; font-weight: 500; }
.history-list small { color: #a0a39e; font-size: 9px; }.history-list b { color: #9ca59f; }
.history-status { width: 6px; height: 6px; border-radius: 50%; background: #b0b1ac; }.history-status.completed { background: #3d9b77; }.history-status.completed-with-gaps { background: #d79d35; }.history-status.failed { background: #c4574b; }.history-status.running { background: #488fb0; }
.empty-history { padding: 20px 5px; color: #a4a59f; font-size: 11px; text-align: center; }
.execution-panel { min-height: 720px; padding: 28px 30px; }
.empty-execution { min-height: 650px; display: flex; flex-direction: column; align-items: center; justify-content: center; text-align: center; max-width: 650px; margin: auto; }
.empty-graphic { display: flex; align-items: center; margin-bottom: 44px; }.empty-graphic span { width: 74px; height: 74px; display: grid; place-items: center; border: 1px solid #b9ccc4; border-radius: 50%; color: #497a6a; font-size: 10px; letter-spacing: 1px; background: #f4f8f6; }.empty-graphic i { width: 52px; height: 1px; background: #b9ccc4; position: relative; }.empty-graphic i::after { content: ''; position: absolute; right: 0; top: -3px; border-left: 6px solid #b9ccc4; border-top: 3px solid transparent; border-bottom: 3px solid transparent; }
.section-index { color: #9a864f; font-size: 10px; letter-spacing: 2px; font-weight: 600; }
.empty-execution h2 { margin: 12px 0; color: #27352f; font-size: 26px; }.empty-execution > p:not(.section-index) { color: #87908b; line-height: 1.9; }.empty-execution ul { margin-top: 24px; color: #6c7a74; text-align: left; font-size: 12px; line-height: 2.2; }
.run-header { display: flex; justify-content: space-between; gap: 20px; align-items: flex-start; }
.run-title { display: flex; align-items: center; gap: 12px; margin: 8px 0 4px; }.run-title h2 { font-size: 25px; color: #263a33; }.run-id { color: #969c97; font-size: 10px; letter-spacing: .5px; }
.status-pill { padding: 4px 9px; border-radius: 20px; background: #edf1ef; color: #6b7771; font-size: 9px; letter-spacing: .5px; }.status-pill.completed { background: #e4f3eb; color: #2b7c5b; }.status-pill.completed-with-gaps { background: #fff2d9; color: #9a6d20; }.status-pill.failed { background: #fde9e6; color: #a74439; }.status-pill.running { background: #e7f1f6; color: #36748f; }
.run-actions { display: flex; gap: 7px; }.run-actions button { padding: 8px 12px; border-radius: 8px; cursor: pointer; font-size: 11px; }.cancel-button { border: 1px solid #e4c5bd; background: #fff8f5; color: #a55441; }.resume-button { border: 1px solid #9ec4b6; background: #eff8f3; color: #28735a; }.icon-button { border: 1px solid #dedbd3; background: #fff; color: #64726b; font-size: 17px !important; }
.goal-card { display: grid; grid-template-columns: 42px 1fr; gap: 12px; margin: 22px 0 18px; padding: 14px 16px; border-left: 3px solid #6d9d8d; background: #f5f7f4; border-radius: 0 10px 10px 0; }.goal-card span { color: #87928c; font-size: 11px; }.goal-card p { color: #40504a; font-size: 13px; }
.run-warning, .run-error { padding: 10px 14px; border-radius: 8px; margin: 8px 0; font-size: 11px; }.run-warning { background: #fff4db; color: #8d6b24; }.run-error { background: #fff0ed; color: #a44a3c; word-break: break-word; }
.execution-layout { display: grid; grid-template-columns: minmax(0,1.35fr) minmax(210px,.8fr); gap: 22px; margin: 24px 0; }
.plan-section > header { display: flex; justify-content: space-between; }.plan-section h3 { font-size: 14px; }.plan-section header span { color: #9b9f9b; font-size: 10px; }
.plan-list { margin-top: 12px; list-style: none; }.plan-list li { display: grid; grid-template-columns: 30px minmax(0,1fr) auto; gap: 10px; min-height: 65px; align-items: start; }.step-marker { position: relative; display: flex; justify-content: center; }.step-marker span { width: 25px; height: 25px; display: grid; place-items: center; z-index: 1; border-radius: 50%; border: 1px solid #d8dcd8; background: #fff; color: #929b95; font-size: 10px; }.step-marker i { position: absolute; width: 1px; background: #dfe3df; top: 25px; bottom: -2px; }.plan-list li:last-child .step-marker i { display: none; }.plan-list li.completed .step-marker span { background: #e5f3eb; border-color: #77ae94; color: #307b5b; }.plan-list li.running .step-marker span { border-color: #609bb0; color: #397e96; animation: pulse 1.2s infinite; }.plan-list li.error .step-marker span { border-color: #d78576; color: #b45242; }
.plan-list strong { display: block; color: #45534c; font-size: 12px; }.plan-list small { color: #9ca39e; font-size: 10px; }.plan-list li > b { color: #a2a8a3; font-size: 9px; font-weight: 400; margin-top: 5px; }
@keyframes pulse { 50% { box-shadow: 0 0 0 6px rgba(73,139,160,.1); } }
.metrics-section { display: grid; gap: 9px; }.metrics-section > div { padding: 13px 15px; border: 1px solid #e4e5df; border-radius: 11px; background: #fafbf8; }.metrics-section span { display: block; color: #8b958f; font-size: 10px; }.metrics-section strong { display: block; color: #2d6252; font-size: 23px; font-family: Georgia, serif; }.metrics-section small { color: #a7aca8; font-size: 9px; }
.detail-tabs { display: flex; gap: 22px; border-bottom: 1px solid #e5e2da; margin-top: 8px; }.detail-tabs button { padding: 12px 0; border: 0; border-bottom: 2px solid transparent; background: none; color: #8a918c; cursor: pointer; font-size: 12px; }.detail-tabs button.active { border-color: #3d806b; color: #2c6654; font-weight: 600; }.detail-tabs button span { display: inline-grid; place-items: center; min-width: 17px; height: 17px; margin-left: 3px; border-radius: 10px; background: #eef0ec; font-size: 9px; }
.report-section, .trace-section, .event-section { padding-top: 20px; min-height: 250px; }.report-meta { display: flex; flex-wrap: wrap; gap: 6px; }.report-meta span { padding: 4px 8px; border-radius: 4px; background: #edf3ef; color: #5b7b6e; font-size: 8px; letter-spacing: .4px; }.report-summary { margin: 17px 0; white-space: pre-wrap; color: #3e4b45; font-size: 13px; line-height: 1.95; }
.limitations { padding: 12px 15px; border-radius: 9px; background: #fff7e7; color: #856d37; font-size: 11px; }.limitations ul { margin: 5px 0 0 17px; }
.citation-section, .recommendation-section { margin-top: 22px; }.citation-section h3, .recommendation-section h3 { margin-bottom: 10px; font-size: 13px; }.citation-section h3 span, .recommendation-section h3 span { color: #9a9f9a; font-size: 9px; font-weight: 400; margin-left: 7px; }
.citation-section > button { display: grid; grid-template-columns: 30px minmax(0,1fr) 15px; gap: 10px; align-items: center; width: 100%; margin: 7px 0; padding: 11px; border: 1px solid #e3e5df; border-radius: 9px; background: #fbfcf9; text-align: left; cursor: pointer; }.citation-section > button > span:first-child { width: 27px; height: 27px; display: grid; place-items: center; border-radius: 6px; background: #e7f0ea; color: #487561; font-size: 10px; }.citation-section strong { display: block; color: #4d5e55; font-size: 11px; }.citation-section small { display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: #969e99; font-size: 10px; }.citation-section b { color: #7b9388; }
.recommendation-section article { padding: 12px 14px; margin: 8px 0; border: 1px solid #e5e4dd; border-radius: 9px; }.recommendation-section article > div { display: flex; justify-content: space-between; }.recommendation-section article strong { color: #365a4c; }.recommendation-section article span { color: #959b96; font-size: 10px; }.recommendation-section ul { display: flex; flex-wrap: wrap; gap: 5px 16px; margin: 7px 0 0 16px; color: #6f7b75; font-size: 10px; }
.waiting-report { min-height: 240px; display: flex; align-items: center; justify-content: center; color: #939b96; }.waiting-report p { margin-left: 12px; }.loading-dot { width: 7px; height: 7px; margin: 2px; border-radius: 50%; background: #609581; animation: blink 1s infinite alternate; }.loading-dot:nth-child(2) { animation-delay: .2s; }.loading-dot:nth-child(3) { animation-delay: .4s; }@keyframes blink { to { opacity: .2; transform: translateY(-3px); } }
.trace-section > article { margin-bottom: 8px; border: 1px solid #e4e5df; border-radius: 10px; overflow: hidden; }.trace-heading { width: 100%; display: grid; grid-template-columns: 25px minmax(0,1fr) auto 20px; gap: 10px; align-items: center; padding: 12px; border: 0; background: #fafbf8; text-align: left; cursor: pointer; }.trace-heading > span:first-child { width: 22px; height: 22px; display: grid; place-items: center; border-radius: 50%; background: #e4f2e9; color: #337c5c; }.trace-heading > span:first-child.error { background: #fde8e4; color: #b04d3e; }.trace-heading strong { display: block; font-size: 11px; }.trace-heading small { display: block; color: #9ba29d; font-size: 9px; }.trace-heading b { color: #7c8a83; font-size: 10px; font-weight: 400; }.trace-heading i { color: #769084; font-style: normal; font-size: 17px; }.trace-body { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; padding: 14px; }.trace-body h4 { color: #7c8982; font-size: 10px; margin-bottom: 6px; }.trace-body pre { max-height: 350px; overflow: auto; padding: 12px; border-radius: 8px; background: #17211f; color: #c6d9d1; font: 10px/1.6 ui-monospace, SFMono-Regular, Consolas, monospace; white-space: pre-wrap; word-break: break-word; }
.event-section ol { list-style: none; }.event-section li { display: flex; gap: 12px; padding: 10px 4px; border-bottom: 1px solid #efeee9; }.event-section li > span { width: 7px; height: 7px; margin-top: 6px; border-radius: 50%; background: #6a9c89; }.event-section li > span.error { background: #c35c4d; }.event-section li > span.warning { background: #d39e36; }.event-section strong { display: block; color: #53615a; font-size: 11px; }.event-section small { color: #a0a59f; font-size: 9px; }.empty-detail { padding: 50px 0; text-align: center; color: #9da39e; }
@media (max-width: 1100px) { .agent-hero { padding: 42px; grid-template-columns: 1fr .65fr; }.runtime-orbit { transform: scale(.8); }.console-grid { grid-template-columns: 320px minmax(0,1fr); }.execution-layout { grid-template-columns: 1fr; }.metrics-section { grid-template-columns: repeat(3,1fr); }.runtime-strip { grid-template-columns: repeat(2,1fr); } }
@media (max-width: 800px) { .agent-main { padding: 16px 14px 40px; }.agent-hero { grid-template-columns: 1fr; padding: 34px 26px; }.runtime-orbit { display: none; }.agent-hero h1 { font-size: 36px; }.console-grid { grid-template-columns: 1fr; }.composer-column { grid-template-columns: 1fr; }.execution-panel { padding: 22px 18px; }.run-header { flex-direction: column; }.trace-body { grid-template-columns: 1fr; }.runtime-strip { padding: 0; }.runtime-strip > div { padding: 10px; }.runtime-strip i { display: none; } }
@media (max-width: 500px) { .hero-tags span { font-size: 10px; }.runtime-strip { grid-template-columns: 1fr; }.runtime-strip > div { border-right: 0; border-bottom: 1px solid #ddd6ca; }.metrics-section { grid-template-columns: 1fr; }.detail-tabs { gap: 12px; }.empty-graphic { transform: scale(.75); }.run-title { align-items: flex-start; flex-direction: column; } }
</style>
