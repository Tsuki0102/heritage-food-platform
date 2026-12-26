<template>
  <div class="discover-page">
    <Header />

    <main>
      <section class="hero shell">
        <div class="hero-copy">
          <p class="eyebrow"><span /> HERITAGE INTELLIGENCE · V2.0</p>
          <h1>一味千年，<em>寻迹有方</em></h1>
          <p class="hero-description">让每一次提问有出处，让每一次推荐有理由。沿着地域、食材与工艺的关系，重新发现中华非遗美食。</p>
          <div class="hero-actions">
            <a href="#knowledge" class="primary-action">开始寻味 <span>↗</span></a>
            <a href="#recommendations" class="text-action">定制我的风味清单 →</a>
          </div>
        </div>
        <div class="hero-proof">
          <div class="proof-seal">知<br>味</div>
          <div class="proof-grid">
            <div><strong>{{ stats?.foodCount ?? '—' }}</strong><span>非遗美食档案</span></div>
            <div><strong>{{ stats?.documentCount ?? '—' }}</strong><span>可检索知识切片</span></div>
            <div><strong>100<small>%</small></strong><span>回答附站内来源</span></div>
            <div><strong>6<small>维</small></strong><span>推荐信号可解释</span></div>
          </div>
          <p><i class="status-dot" /> {{ stats ? '知识索引已就绪' : '正在连接知识索引' }}</p>
        </div>
      </section>

      <section class="trust-strip">
        <div class="shell">
          <span>混合检索</span><i>BM25 + 向量召回 + RRF</i>
          <span>来源可溯</span><i>回答绑定原始美食档案</i>
          <span>优雅降级</span><i>无模型密钥也可本地检索</i>
        </div>
      </section>

      <section id="knowledge" class="workspace shell">
        <div class="section-heading">
          <div><p class="section-index">01 / 可信知识问答</p><h2>问一道菜，也读懂一段文化</h2></div>
          <p>回答仅基于当前站内知识库；来源卡片可跳转完整档案。</p>
        </div>

        <div class="workspace-grid">
          <article class="panel chat-panel">
            <header class="panel-header">
              <div><span class="panel-icon">问</span><div><h3>非遗知识助手</h3><p>Hybrid Retrieval Grounded Answering</p></div></div>
              <span class="local-badge"><i /> 本地索引在线</span>
            </header>

            <div ref="conversationElement" class="conversation" aria-live="polite">
              <div v-for="message in messages" :key="message.id" class="message" :class="message.role">
                <div class="message-avatar">{{ message.role === 'assistant' ? '味' : '我' }}</div>
                <div class="message-body">
                  <div class="message-content">{{ message.content }}</div>
                  <template v-if="message.answer">
                    <div class="answer-meta">
                      <span>{{ generationModeLabel(message.answer.generationMode) }}</span>
                      <span>{{ message.answer.latencyMs }} ms</span>
                    </div>
                    <div v-if="message.answer.sources.length" class="sources">
                      <p>参考来源</p>
                      <button v-for="(source, index) in message.answer.sources" :key="source.sourceId"
                              class="source-card" @click="openFood(source.foodId)">
                        <span>S{{ index + 1 }}</span>
                        <span><strong>{{ source.section }}</strong><small>{{ source.snippet }}</small></span>
                        <b>↗</b>
                      </button>
                    </div>
                  </template>
                </div>
              </div>
              <div v-if="asking" class="message assistant">
                <div class="message-avatar">味</div>
                <div class="message-body"><div class="thinking"><i /><i /><i /><span>正在检索档案并融合排序</span></div></div>
              </div>
            </div>

            <div class="prompt-examples">
              <button v-for="example in examples" :key="example" @click="useExample(example)">{{ example }}</button>
            </div>
            <form class="ask-form" @submit.prevent="ask">
              <textarea v-model="question" rows="2" maxlength="200" placeholder="试试：北京烤鸭的传统制作工艺有哪些？"
                        aria-label="输入非遗美食问题" @keydown.ctrl.enter="ask" />
              <div class="ask-footer">
                <span>{{ question.length }}/200 · Ctrl + Enter</span>
                <button type="submit" :disabled="asking || !question.trim()">{{ asking ? '检索中' : '发送' }} <b>↑</b></button>
              </div>
            </form>
            <p v-if="askError" class="inline-error">{{ askError }}</p>
          </article>

          <article class="panel graph-panel">
            <header class="panel-header graph-title">
              <div><span class="panel-icon">谱</span><div><h3>文化风味图谱</h3><p>{{ graph.foodCount }} 道美食的关系网络</p></div></div>
              <button class="ghost-button" @click="resetGraph">全景</button>
            </header>
            <KnowledgeGraph :nodes="graph.nodes" :edges="graph.edges" @select-food="focusFood" />
            <div class="graph-insight">
              <span>当前探索</span>
              <strong>{{ selectedFoodName || '非遗美食全景' }}</strong>
              <button v-if="selectedFoodName" @click="askAboutSelected">询问这道美食 →</button>
              <small v-else>拖拽、缩放图谱，点击美食节点查看关联食材与工艺</small>
            </div>
          </article>
        </div>
      </section>

      <section id="recommendations" class="recommendation-section">
        <div class="shell">
          <div class="section-heading light">
            <div><p class="section-index">02 / 可解释个性化寻味</p><h2>不止“猜你喜欢”，更告诉你为什么</h2></div>
            <p>偏好、收藏相似度、口碑、热度与探索价值共同参与排序。</p>
          </div>

          <div class="preference-bar">
            <div class="preference-group region-group">
              <label for="region">偏好地域</label>
              <select id="region" v-model="selectedRegion" @change="getRecommendations">
                <option value="">不限地域</option>
                <option v-for="region in regions" :key="region" :value="region">{{ region }}</option>
              </select>
            </div>
            <div class="preference-group taste-group">
              <label>风味偏好 <small>最多选择 3 项</small></label>
              <div><button v-for="taste in tastes" :key="taste" :class="{ selected: selectedTastes.includes(taste) }"
                           @click="toggleTaste(taste)">{{ taste }}</button></div>
            </div>
            <button class="recommend-button" :disabled="recommending" @click="getRecommendations">
              {{ recommending ? '计算中…' : '生成寻味清单' }} <span>✦</span>
            </button>
          </div>

          <div class="recommendation-summary">
            <span>当前画像：<strong>{{ recommendationProfile || '开放风味探索' }}</strong></span>
            <span>MMR 多样性重排 · 减少同类扎堆</span>
          </div>
          <p v-if="recommendError" class="inline-error light-error">{{ recommendError }}</p>

          <div class="recommendation-grid">
            <article v-for="(item, index) in recommendations" :key="item.id" class="recommendation-card"
                     @click="openFood(item.id)">
              <div class="food-image">
                <img :src="getFoodImageUrl(item.coverImage)" :alt="item.name" loading="lazy">
                <span class="rank">0{{ index + 1 }}</span>
                <span class="match"><strong>{{ item.matchScore }}</strong>%<small>匹配</small></span>
              </div>
              <div class="food-copy">
                <div class="food-tags"><span>{{ item.region }}</span><span>{{ item.taste }}</span><span>{{ item.heritageLevel }}</span></div>
                <h3>{{ item.name }}</h3>
                <ul><li v-for="reason in item.reasons" :key="reason">{{ reason }}</li></ul>
                <details @click.stop>
                  <summary>查看推荐依据 <span>6 维信号</span></summary>
                  <div class="signal-list">
                    <div v-for="(value, key) in item.signals" :key="key">
                      <span>{{ signalLabel(key) }}</span><i><b :style="{ width: `${Math.round(value * 100)}%` }" /></i><em>{{ Math.round(value * 100) }}</em>
                    </div>
                  </div>
                </details>
              </div>
            </article>
          </div>
        </div>
      </section>
    </main>
    <Footer />
  </div>
</template>

<script setup lang="ts">
import { nextTick, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import Header from '../components/Header.vue'
import Footer from '../components/Footer.vue'
import KnowledgeGraph from '../components/KnowledgeGraph.vue'
import { generationModeLabel, signalLabel } from '../utils/intelligence'
import { getFoodImageUrl } from '../utils/imageHelper'
import { useUserStore } from '../stores/userStore'
import {
  intelligenceApi,
  type KnowledgeAnswer,
  type KnowledgeGraph as KnowledgeGraphData,
  type KnowledgeStats,
  type RecommendationItem
} from '../api/intelligenceApi'

interface Message {
  id: number
  role: 'assistant' | 'user'
  content: string
  answer?: KnowledgeAnswer
}

const router = useRouter()
const userStore = useUserStore()
const question = ref('')
const asking = ref(false)
const askError = ref('')
const messages = ref<Message[]>([{
  id: 1,
  role: 'assistant',
  content: '你好，我是非遗知识助手。你可以问我某道美食的起源、食材或传统工艺；我会同时给出来源，不把检索归纳伪装成大模型创作。'
}])
const conversationElement = ref<HTMLDivElement>()
const stats = ref<KnowledgeStats>()
const graph = ref<KnowledgeGraphData>({ nodes: [], edges: [], foodCount: 0 })
const selectedFoodName = ref('')
const examples = ['北京烤鸭怎么制作？', '河南有哪些鲜香美食？', '东坡肉的起源与食材']
const regions = ['河南', '北京', '上海', '广东', '四川', '浙江', '陕西', '江苏']
const tastes = ['鲜美', '鲜香', '咸香', '清淡', '麻辣', '酸甜', '酸辣']
const selectedRegion = ref('')
const selectedTastes = ref<string[]>([])
const recommendations = ref<RecommendationItem[]>([])
const recommendationProfile = ref('')
const recommending = ref(false)
const recommendError = ref('')
let messageId = 1

const scrollConversation = async () => {
  await nextTick()
  if (conversationElement.value) conversationElement.value.scrollTop = conversationElement.value.scrollHeight
}

const ask = async () => {
  const value = question.value.trim()
  if (!value || asking.value) return
  askError.value = ''
  messages.value.push({ id: ++messageId, role: 'user', content: value })
  question.value = ''
  asking.value = true
  await scrollConversation()
  try {
    const answer = await intelligenceApi.ask(value)
    messages.value.push({ id: ++messageId, role: 'assistant', content: answer.answer, answer })
    if (answer.sources[0]) await focusFood(answer.sources[0].foodId, answer.sources[0].foodName)
  } catch (error) {
    askError.value = '知识服务暂时不可用，请确认后端已启动后重试。'
    console.error(error)
  } finally {
    asking.value = false
    await scrollConversation()
  }
}

const useExample = (example: string) => {
  question.value = example
  void ask()
}

const focusFood = async (foodId: number, foodName: string) => {
  selectedFoodName.value = foodName
  graph.value = await intelligenceApi.graph(foodId)
}

const resetGraph = async () => {
  selectedFoodName.value = ''
  graph.value = await intelligenceApi.graph()
}

const askAboutSelected = () => {
  question.value = `请介绍${selectedFoodName.value}的起源和传统工艺`
  void ask()
}

const getRecommendations = async () => {
  recommending.value = true
  recommendError.value = ''
  try {
    const response = await intelligenceApi.recommend({
      userId: userStore.isLoggedIn ? userStore.userId : undefined,
      region: selectedRegion.value || undefined,
      tastes: selectedTastes.value,
      limit: 6
    })
    recommendations.value = response.items
    recommendationProfile.value = response.profileSummary
  } catch (error) {
    recommendError.value = '推荐服务暂时不可用，请稍后重试。'
    console.error(error)
  } finally {
    recommending.value = false
  }
}

const toggleTaste = (taste: string) => {
  if (selectedTastes.value.includes(taste)) {
    selectedTastes.value = selectedTastes.value.filter(item => item !== taste)
  } else if (selectedTastes.value.length < 3) {
    selectedTastes.value.push(taste)
  }
  void getRecommendations()
}

const openFood = (foodId: number) => {
  void router.push(`/food/${foodId}`)
}

onMounted(async () => {
  const [statsResult, graphResult] = await Promise.allSettled([intelligenceApi.stats(), intelligenceApi.graph()])
  if (statsResult.status === 'fulfilled') stats.value = statsResult.value
  if (graphResult.status === 'fulfilled') graph.value = graphResult.value
  await getRecommendations()
})
</script>

<style scoped>
.discover-page {
  --ink: #203a34;
  --muted: #71807a;
  --paper: #f5f1e8;
  --red: #9d4034;
  --gold: #b28a47;
  min-height: 100vh;
  color: var(--ink);
  background: var(--paper);
  font-family: Inter, "PingFang SC", "Microsoft YaHei", sans-serif;
}

.shell { width: min(1380px, calc(100% - 64px)); margin: 0 auto; }
.hero { display: grid; grid-template-columns: 1.45fr .85fr; gap: 72px; align-items: center; padding-top: 78px; padding-bottom: 72px; }
.eyebrow, .section-index { font-size: 11px; font-weight: 700; letter-spacing: 2.2px; color: var(--red); }
.eyebrow { display: flex; align-items: center; gap: 10px; }
.eyebrow span { width: 32px; height: 1px; background: var(--red); }
.hero h1 { margin: 22px 0; font-family: "Noto Serif SC", "Songti SC", SimSun, serif; font-size: clamp(46px, 5.4vw, 78px); font-weight: 600; letter-spacing: 2px; line-height: 1.18; }
.hero h1 em { color: var(--red); font-style: normal; }
.hero-description { max-width: 650px; color: var(--muted); font-size: 17px; line-height: 2; }
.hero-actions { display: flex; align-items: center; gap: 28px; margin-top: 34px; }
.primary-action { padding: 14px 22px; color: #fff; background: var(--ink); text-decoration: none; font-size: 14px; border-radius: 3px; }
.primary-action span { margin-left: 24px; color: #d9ba79; }
.text-action { color: var(--ink); font-size: 13px; text-decoration: none; border-bottom: 1px solid #aeb6af; padding-bottom: 5px; }
.hero-proof { position: relative; padding: 34px; border: 1px solid #d9d4c6; background: rgba(255,255,255,.42); }
.proof-seal { position: absolute; right: 24px; top: -30px; width: 58px; height: 66px; padding-top: 8px; text-align: center; color: #f8e8d0; background: var(--red); font-family: SimSun, serif; font-size: 19px; line-height: 1.25; box-shadow: 0 8px 24px rgba(119,48,38,.16); }
.proof-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 30px 18px; }
.proof-grid div { display: flex; flex-direction: column; gap: 5px; }
.proof-grid strong { font-family: Georgia, serif; font-size: 31px; font-weight: 500; }
.proof-grid small { font-size: 13px; margin-left: 2px; }
.proof-grid span { color: var(--muted); font-size: 12px; }
.hero-proof > p { margin: 28px 0 0; padding-top: 18px; border-top: 1px solid #ded8ca; color: var(--muted); font-size: 12px; }
.status-dot, .local-badge i { display: inline-block; width: 7px; height: 7px; margin-right: 7px; border-radius: 50%; background: #4e8b6a; box-shadow: 0 0 0 4px rgba(78,139,106,.1); }
.trust-strip { border-top: 1px solid #d8d3c6; border-bottom: 1px solid #d8d3c6; background: #ece7dc; }
.trust-strip .shell { display: flex; justify-content: space-between; gap: 24px; padding-top: 18px; padding-bottom: 18px; }
.trust-strip span { font-size: 12px; font-weight: 700; }
.trust-strip i { color: var(--muted); font-size: 12px; font-style: normal; }
.workspace { padding-top: 84px; padding-bottom: 92px; }
.section-heading { display: flex; justify-content: space-between; align-items: flex-end; gap: 40px; margin-bottom: 32px; }
.section-heading h2 { margin: 8px 0 0; font-family: "Noto Serif SC", SimSun, serif; font-size: 32px; font-weight: 600; }
.section-heading > p { max-width: 430px; color: var(--muted); font-size: 13px; line-height: 1.8; text-align: right; }
.workspace-grid { display: grid; grid-template-columns: minmax(0, .96fr) minmax(0, 1.04fr); gap: 20px; }
.panel { min-width: 0; border: 1px solid #dcd8cc; background: rgba(255,255,255,.75); }
.panel-header { height: 82px; display: flex; align-items: center; justify-content: space-between; padding: 0 24px; border-bottom: 1px solid #e1ded5; }
.panel-header > div { display: flex; align-items: center; gap: 13px; }
.panel-icon { width: 36px; height: 36px; display: grid; place-items: center; border: 1px solid #b6aa91; color: var(--red); font-family: SimSun, serif; }
.panel-header h3 { margin: 0; font-size: 15px; }
.panel-header p { margin: 4px 0 0; color: #8a948f; font-size: 10px; letter-spacing: .4px; }
.local-badge { color: #64816e; font-size: 11px; }
.conversation { height: 440px; overflow-y: auto; padding: 24px; scroll-behavior: smooth; }
.message { display: flex; gap: 12px; margin-bottom: 22px; }
.message.user { flex-direction: row-reverse; }
.message-avatar { flex: 0 0 30px; height: 30px; display: grid; place-items: center; border-radius: 50%; color: #fff; background: var(--ink); font-family: SimSun, serif; font-size: 12px; }
.message.user .message-avatar { background: var(--red); }
.message-body { max-width: 90%; }
.message-content { padding: 13px 16px; color: #3d4d47; background: #f1eee6; border-radius: 2px 12px 12px 12px; font-size: 13px; line-height: 1.85; white-space: pre-wrap; }
.message.user .message-content { color: #fff; background: var(--ink); border-radius: 12px 2px 12px 12px; }
.answer-meta { display: flex; justify-content: space-between; gap: 10px; margin: 8px 2px; color: #83908b; font-size: 10px; }
.sources { margin-top: 12px; }
.sources > p { margin: 0 0 8px; color: var(--muted); font-size: 11px; }
.source-card { width: 100%; display: grid; grid-template-columns: 28px 1fr 14px; gap: 9px; align-items: start; margin-bottom: 7px; padding: 10px; border: 1px solid #e0ddd3; color: var(--ink); background: #fff; text-align: left; cursor: pointer; }
.source-card > span:first-child { color: var(--red); font: 11px Georgia, serif; }
.source-card strong, .source-card small { display: block; }
.source-card strong { font-size: 11px; }
.source-card small { margin-top: 4px; overflow: hidden; color: var(--muted); font-size: 10px; line-height: 1.5; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; }
.source-card b { color: var(--red); font-weight: 400; }
.thinking { display: flex; align-items: center; gap: 5px; padding: 14px; color: var(--muted); background: #f1eee6; font-size: 11px; }
.thinking i { width: 5px; height: 5px; border-radius: 50%; background: var(--red); animation: pulse 1s infinite alternate; }
.thinking i:nth-child(2) { animation-delay: .2s; }.thinking i:nth-child(3) { animation-delay: .4s; }.thinking span { margin-left: 7px; }
@keyframes pulse { to { opacity: .2; transform: translateY(-3px); } }
.prompt-examples { display: flex; gap: 7px; overflow-x: auto; padding: 0 24px 12px; }
.prompt-examples button { flex: 0 0 auto; padding: 6px 9px; border: 1px solid #ddd8ca; color: #69766f; background: transparent; font-size: 10px; cursor: pointer; }
.ask-form { margin: 0 20px 20px; border: 1px solid #cfc9b9; background: #fff; }
.ask-form textarea { width: 100%; box-sizing: border-box; padding: 14px; resize: none; border: 0; outline: 0; color: var(--ink); background: transparent; font: 13px/1.7 inherit; }
.ask-footer { display: flex; justify-content: space-between; align-items: center; padding: 8px 10px 10px 14px; }
.ask-footer > span { color: #9aa29e; font-size: 10px; }
.ask-footer button { padding: 8px 14px; border: 0; color: #fff; background: var(--red); cursor: pointer; }
.ask-footer button:disabled { opacity: .45; cursor: not-allowed; }
.ask-footer b { margin-left: 12px; }
.ghost-button { padding: 6px 12px; border: 1px solid #d4d0c5; color: var(--muted); background: transparent; font-size: 11px; cursor: pointer; }
.graph-insight { min-height: 67px; display: flex; align-items: center; gap: 14px; padding: 14px 22px; border-top: 1px solid #e1ded5; }
.graph-insight > span { color: var(--muted); font-size: 11px; }.graph-insight strong { font-size: 13px; }.graph-insight button { margin-left: auto; border: 0; color: var(--red); background: none; font-size: 11px; cursor: pointer; }.graph-insight small { margin-left: auto; color: var(--muted); font-size: 10px; }
.inline-error { margin: 0 22px 16px; color: #b42318; font-size: 12px; }
.recommendation-section { padding: 84px 0 96px; color: #f4f0e5; background: #183a34; }
.section-heading.light .section-index { color: #d6b879; }.section-heading.light > p { color: #a9b8b1; }
.preference-bar { display: grid; grid-template-columns: 190px 1fr 170px; gap: 28px; align-items: end; padding: 24px; border: 1px solid #3d5a53; background: #20443d; }
.preference-group label { display: block; margin-bottom: 11px; color: #d8dfdb; font-size: 12px; }.preference-group label small { margin-left: 6px; color: #829a91; font-size: 10px; }
.region-group select { width: 100%; padding: 10px; border: 1px solid #587068; color: #fff; background: #183a34; outline: none; }
.taste-group > div { display: flex; flex-wrap: wrap; gap: 8px; }.taste-group button { padding: 8px 13px; border: 1px solid #587068; color: #b8c7c0; background: transparent; font-size: 11px; cursor: pointer; }.taste-group button.selected { border-color: #d6b879; color: #183a34; background: #d6b879; }
.recommend-button { padding: 12px 16px; border: 0; color: #183a34; background: #e5cf9f; font-weight: 700; font-size: 12px; cursor: pointer; }.recommend-button span { margin-left: 12px; }
.recommendation-summary { display: flex; justify-content: space-between; margin: 20px 0; color: #9fb2aa; font-size: 11px; }.recommendation-summary strong { color: #e1d4b8; font-weight: 500; }
.light-error { color: #ffc0ae; }
.recommendation-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 18px; }
.recommendation-card { overflow: hidden; border: 1px solid #3e5c54; background: #f4f0e6; color: var(--ink); cursor: pointer; transition: transform .2s, box-shadow .2s; }.recommendation-card:hover { transform: translateY(-4px); box-shadow: 0 16px 32px rgba(0,0,0,.18); }
.food-image { position: relative; height: 180px; overflow: hidden; }.food-image img { width: 100%; height: 100%; object-fit: cover; transition: transform .5s; }.recommendation-card:hover img { transform: scale(1.04); }.rank { position: absolute; left: 14px; top: 12px; color: #fff; font: 22px Georgia, serif; text-shadow: 0 2px 8px #000; }.match { position: absolute; right: 12px; bottom: 12px; display: flex; align-items: baseline; padding: 7px 10px; color: #fff; background: rgba(24,58,52,.92); font-size: 11px; }.match strong { color: #e5cf9f; font: 24px Georgia, serif; }.match small { margin-left: 4px; }
.food-copy { padding: 18px; }.food-tags { display: flex; gap: 6px; }.food-tags span { padding: 3px 6px; color: #6e7974; background: #e5e1d7; font-size: 9px; }.food-copy h3 { margin: 12px 0; font-family: SimSun, serif; font-size: 22px; }.food-copy ul { min-height: 58px; margin: 0; padding-left: 16px; color: #6e7a74; font-size: 11px; line-height: 1.8; }
.food-copy details { margin-top: 14px; border-top: 1px solid #ddd8ca; }.food-copy summary { display: flex; justify-content: space-between; padding-top: 12px; color: #8b5e4d; font-size: 10px; cursor: pointer; }.food-copy summary span { color: #909993; }
.signal-list { padding-top: 10px; }.signal-list > div { display: grid; grid-template-columns: 70px 1fr 25px; gap: 8px; align-items: center; margin: 7px 0; color: #77827d; font-size: 9px; }.signal-list i { height: 4px; background: #ddd8cc; }.signal-list b { display: block; height: 100%; background: #a34a3c; }.signal-list em { font-style: normal; text-align: right; }

@media (max-width: 1100px) {
  .hero { gap: 32px; }.workspace-grid { grid-template-columns: 1fr; }.conversation { height: 380px; }.recommendation-grid { grid-template-columns: repeat(2, 1fr); }.preference-bar { grid-template-columns: 160px 1fr; }.recommend-button { grid-column: 1 / -1; }
}
@media (max-width: 720px) {
  .shell { width: min(100% - 32px, 1380px); }.hero { grid-template-columns: 1fr; padding-top: 48px; }.hero h1 { font-size: 44px; }.hero-description { font-size: 14px; }.hero-actions { align-items: flex-start; flex-direction: column; gap: 18px; }.trust-strip .shell { flex-direction: column; gap: 8px; }.trust-strip i { margin-bottom: 8px; }.section-heading { align-items: flex-start; flex-direction: column; gap: 12px; }.section-heading > p { text-align: left; }.section-heading h2 { font-size: 26px; }.workspace { padding: 58px 0; }.panel-header { padding: 0 16px; }.local-badge { display: none; }.conversation { padding: 16px; }.message-body { max-width: 96%; }.preference-bar { grid-template-columns: 1fr; }.recommendation-grid { grid-template-columns: 1fr; }.recommendation-summary { flex-direction: column; gap: 8px; }.graph-insight { flex-wrap: wrap; }.graph-insight small { margin-left: 0; }
}
</style>
