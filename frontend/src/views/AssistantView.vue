<template>
  <div class="page ai-page">

    <header class="page-head ai-head">
      <div class="page-head__titles">
        <h1>问药之前，<em>先问清楚</em>。</h1>
      </div>
      <div class="page-head__actions">
        <span class="mode-tag">智能问答</span>
        <button class="btn btn--quiet btn--sm" type="button" @click="openHistory">
          对话历史
        </button>
      </div>
    </header>

    <!-- ============================== 对话首页 ============================== -->
    <section v-if="mode === 'home'" class="home sheet">
      <div class="home__hero">
        <div class="home__mark" aria-hidden="true">AI</div>
        <div class="home__text">
          <p class="home__hello">你好，我是 AI 用药助手。</p>
        </div>
      </div>

      <p class="home__cap mono">COMMON QUESTIONS · 常见问题</p>
      <div class="home__chips">
        <button v-for="item in suggestions" :key="item" class="chip" type="button" @click="send(item)">
          {{ item }}
        </button>
      </div>

      <div class="home__entries">
        <button class="entry" type="button" @click="openQuick('drug')">
          <span class="entry__mark entry__mark--drug mono">DRUG</span>
          <span class="entry__main">
            <b>药品查询</b>
            <small>查成分、说明书与数据来源</small>
          </span>
          <span class="entry__go mono" aria-hidden="true">→</span>
        </button>
        <button class="entry" type="button" @click="openQuick('risk')">
          <span class="entry__mark entry__mark--risk mono">RISK</span>
          <span class="entry__main">
            <b>过敏风险筛查</b>
            <small>调用规则引擎做真实筛查</small>
          </span>
          <span class="entry__go mono" aria-hidden="true">→</span>
        </button>
      </div>

      <div v-if="quick" class="quick-form">
        <label class="mono quick-form__label" for="quick-name">
          {{ quick.kind === 'drug' ? '输入药品名称，查询成分与说明书' : '输入药品名称，进行过敏风险筛查' }}
        </label>
        <div class="quick-form__row">
          <input
            id="quick-name"
            v-model="quick.name"
            type="text"
            maxlength="50"
            :placeholder="quick.kind === 'drug' ? '例如：阿莫西林胶囊' : '例如：头孢克肟分散片'"
            @keydown.enter.prevent="submitQuick"
          />
          <button class="btn btn--primary btn--sm" type="button" :disabled="!quick.name.trim()" @click="submitQuick">
            {{ quick.kind === 'drug' ? '查询' : '筛查' }}
          </button>
        </div>
      </div>

      <form class="composer" @submit.prevent="send()">
        <label class="sr-only" for="ai-question">输入问题</label>
        <textarea
          id="ai-question"
          ref="composerInput"
          v-model="draft"
          rows="2"
          maxlength="500"
          placeholder="直接提问：例如「阿莫西林胶囊和青霉素过敏有什么关系？」"
          @keydown.enter.exact.prevent="send()"
        />
        <div class="composer__foot">
          <span class="composer__count mono">{{ draft.length }}/500</span>
          <button class="btn btn--primary btn--sm" type="submit" :disabled="!draft.trim()">
            发送
          </button>
        </div>
      </form>

      <div class="assist-scan">
        <router-link class="assist-scan__link" to="/scan">
          <span aria-hidden="true">📷</span> 拍下药盒识药
        </router-link>
        <span class="assist-scan__hint">服药后不舒服？先拍药盒识别药品，再描述症状交给 AI 助手分析</span>
      </div>

      <p class="home__note mono">AI 回答不构成诊断或处方；严重过敏（呼吸困难、喉头水肿等）请立即就医。</p>
    </section>

    <!-- ============================== 对话界面 ============================== -->
    <section v-else class="chat sheet">
      <div class="chat__head">
        <div class="chat__id">
          <span class="chat__mark" aria-hidden="true">AI</span>
          <div>
            <b>AI 用药助手</b>
            <p class="mono">{{ conversationId ? `CONVERSATION · ${conversationId}` : 'NEW CONVERSATION' }}</p>
          </div>
        </div>
        <div class="chat__actions">
          <button class="btn btn--quiet btn--sm" type="button" @click="openHistory">历史</button>
          <button
            class="btn btn--quiet btn--sm"
            type="button"
            :disabled="!messages.length || streaming"
            title="把当前对话导出为 Markdown 文件"
            @click="exportConversation"
          >
            导出
          </button>
          <button class="btn btn--quiet btn--sm" type="button" @click="newChat">新对话</button>
        </div>
      </div>

      <div ref="scrollBox" class="chat__body" aria-live="polite">
        <SkeletonBlock v-if="loadingHistory" variant="chat" :rows="4" />

        <template v-for="msg in messages" :key="msg.id">
          <!-- 用户消息 -->
          <article v-if="msg.role === 'user'" class="msg msg--user">
            <div class="msg__top">
              <p class="msg__cap mono">你 · {{ msg.time }}</p>
              <button class="msg__action mono" type="button" @click="copyText(msg.content)">复制</button>
            </div>
            <p class="msg__text">{{ msg.content }}</p>
          </article>

          <!-- AI 消息 -->
          <article v-else class="msg msg--ai" :class="{ 'msg--error': msg.status === 'error' }">
            <div class="msg__top">
              <p class="msg__cap mono">
                AI 助手 · {{ providerLabel(msg) }}
              </p>
              <div class="msg__actions">
                <button v-if="msg.status === 'streaming'" class="msg__action msg__action--stop mono" type="button" @click="stopGenerating">
                  停止生成
                </button>
                <template v-else>
                  <button class="msg__action mono" type="button" :disabled="!msg.content" @click="copyText(msg.content)">
                    复制
                  </button>
                  <button class="msg__action mono" type="button" @click="openEvidence(msg)">证据与分析</button>
                  <button class="msg__action mono" type="button" @click="regenerate(msg)">重新生成</button>
                  <button v-if="msg.status === 'error'" class="msg__action msg__action--retry mono" type="button" @click="retry(msg)">
                    错误重试
                  </button>
                </template>
              </div>
            </div>

            <!-- DEC-108：思考过程（思考中展开；开始回答 / 完成后自动收起，可点击展开查看） -->
            <div
              v-if="msg.reasoning"
              class="think"
              :class="{ 'is-open': msg.reasoningOpen, 'is-live': msg.status === 'streaming' && !msg.content }"
            >
              <button
                class="think__toggle"
                type="button"
                :aria-expanded="msg.reasoningOpen"
                @click="msg.reasoningOpen = !msg.reasoningOpen"
              >
                <span class="think__icon" aria-hidden="true"></span>
                <span>{{ thinkLabel(msg) }}</span>
                <span class="think__chev" aria-hidden="true">{{ msg.reasoningOpen ? '▾' : '▸' }}</span>
              </button>
              <div v-show="msg.reasoningOpen" class="think__body">{{ msg.reasoning }}</div>
            </div>

            <!-- Markdown 渲染（DOMPurify 消毒） -->
            <div class="msg__markdown" v-html="renderMarkdown(msg.content)" />
            <span v-if="msg.status === 'streaming'" class="msg__caret" aria-hidden="true"></span>

            <p v-if="msg.status === 'error'" class="msg__warn">
              {{ msg.error || '回答失败，请点击「错误重试」或重新生成。' }}
            </p>
            <p v-if="msg.status === 'stopped'" class="msg__warn">已停止生成。</p>

            <!-- 风险结果卡片（数据只来自后端规则引擎） -->
            <RiskResultCard :details="msg.riskDetails" :result="msg.riskResult" :time="msg.time" />

            <!-- 证据展示（可展开） -->
            <EvidencePanel :evidence="msg.evidence" />

            <!-- 用户确认交互（待确认写入 / 写入结果） -->
            <ConfirmCard :tool-calls="msg.toolCalls" :busy="confirming" @confirm="confirmWrite(msg)" />

            <!-- DEC-106：症状追问卡片（模型按需出的选项题，含「不知道」与跳过） -->
            <ClarifyCard
              v-if="msg.clarify"
              :clarify="msg.clarify"
              :disabled="streaming"
              @submit="submitClarify(msg, $event)"
              @skip="skipClarify(msg)"
            />

            <!-- DEC-106：用药后症状分析结果（分诊 / 线索 / 信息不足说明 / 建议 / 红线） -->
            <SymptomResultCard :analysis="symptomAnalysis(msg)" />

            <p v-if="msg.warning" class="msg__note">{{ msg.warning }}</p>
          </article>
        </template>
      </div>

      <form class="composer" @submit.prevent="send()">
        <label class="sr-only" for="ai-question-chat">输入问题</label>
        <textarea
          id="ai-question-chat"
          v-model="draft"
          rows="2"
          maxlength="500"
          placeholder="继续提问，或回复「确认」写入待确认记录…"
          @keydown.enter.exact.prevent="send()"
        />
        <div class="composer__foot">
          <p class="composer__hint mono">Enter 发送 · Shift+Enter 换行</p>
          <span class="composer__count mono">{{ draft.length }}/500</span>
          <button
            v-if="streaming"
            class="btn btn--danger btn--sm"
            type="button"
            @click="stopGenerating"
          >
            停止
          </button>
          <button
            v-else
            class="btn btn--primary btn--sm"
            type="submit"
            :disabled="!draft.trim() || streaming"
          >
            发送
          </button>
        </div>
      </form>
    </section>

    <!-- ============================== 会话历史抽屉 ============================== -->
    <el-drawer v-model="historyOpen" title="对话历史" :size="drawerSize" append-to-body>
      <div class="history">
        <button class="btn btn--ghost btn--block btn--sm" type="button" @click="newChat">
          + 新建对话
        </button>
        <input
          v-model.trim="historyKeyword"
          class="history__search"
          type="search"
          placeholder="搜索会话标题…"
          aria-label="搜索会话标题"
        />
        <SkeletonBlock v-if="loadingConversations && !conversations.length" :rows="4" />
        <p v-else-if="!conversations.length" class="history__empty">
          暂无历史会话。开始提问后将自动保存会话。
        </p>
        <p v-else-if="!filteredConversations.length" class="history__empty">
          没有匹配「{{ historyKeyword }}」的会话。
        </p>
        <ul v-else class="history__list">
          <li v-for="conv in filteredConversations" :key="conv.conversationId" class="history__item">
            <button class="history__main" type="button" @click="selectConversation(conv)">
              <b>{{ conv.title || '未命名会话' }}</b>
              <small class="mono">{{ conv.messageCount || 0 }} 条消息 · {{ shortTime(conv.updatedAt) }}</small>
            </button>
            <button class="history__del mono" type="button" aria-label="删除会话" @click="removeConversation(conv)">
              删除
            </button>
          </li>
        </ul>
      </div>
    </el-drawer>

    <EvidenceDrawer v-model="evidenceOpen" :bundle="evidenceBundle" />
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  agentChat,
  agentChatStream,
  deleteAiConversation,
  listAiConversations,
  listAiMessages
} from '../api/ai'
import { session } from '../stores/session'
import { renderMarkdown, stripReasoning } from '../utils/markdown'
import RiskResultCard from '../components/assistant/RiskResultCard.vue'
import EvidencePanel from '../components/assistant/EvidencePanel.vue'
import EvidenceDrawer from '../components/EvidenceDrawer.vue'
import ConfirmCard from '../components/assistant/ConfirmCard.vue'
import ClarifyCard from '../components/assistant/ClarifyCard.vue'
import SymptomResultCard from '../components/assistant/SymptomResultCard.vue'
import SkeletonBlock from '../components/SkeletonBlock.vue'
import { takeAssistantDraft } from '../utils/symptomPrompt'
import { downloadConversationMarkdown } from '../utils/conversationExport'
import { sanitizeWarning } from '../utils/warningText'
import { buildAssistantEvidence } from '../utils/evidence'

const DISCLAIMER =
  'AI 回答仅用于用药信息整理，不构成诊断或处方；风险判定以规则引擎结果和医生、药师意见为准。'

const mode = ref('home')
const conversationId = ref(null)
const conversations = ref([])
const messages = ref([])
const draft = ref('')
const streaming = ref(false)
const confirming = ref(false)
const loadingHistory = ref(false)
const historyOpen = ref(false)
const historyKeyword = ref('')
const loadingConversations = ref(false)
const quick = ref(null)
const scrollBox = ref(null)
const composerInput = ref(null)
const evidenceOpen = ref(false)
const evidenceBundle = ref(null)
let streamController = null
let seq = 0

const suggestions = [
  '阿莫西林胶囊有哪些成分？',
  '我用阿莫西林胶囊会过敏吗',
  '我的过敏档案里有哪些过敏原？',
  '青霉素过敏，用药要注意什么？'
]

const drawerSize = computed(() =>
  typeof window !== 'undefined' && window.innerWidth < 560 ? '100%' : '420px'
)

const filteredConversations = computed(() => {
  const keyword = historyKeyword.value.toLowerCase()
  if (!keyword) return conversations.value
  return conversations.value.filter((conv) =>
    (conv.title || '').toLowerCase().includes(keyword)
  )
})

// ------------------------------------------------------------------ 基础工具

function now() {
  return new Date().toLocaleTimeString('zh-CN', {
    hour12: false,
    hour: '2-digit',
    minute: '2-digit'
  })
}

function shortTime(value) {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  return date.toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false
  })
}

function providerLabel(msg) {
  if (msg.status === 'streaming') return '生成中'
  return '回复'
}

/** DEC-108：思考面板标题——思考中显示进行态，其余显示展开/收起文案 */
function thinkLabel(msg) {
  if (msg.status === 'streaming' && !msg.content) return '正在思考…'
  return msg.reasoningOpen ? '收起思考过程' : '查看思考过程'
}

async function scrollToBottom() {
  await nextTick()
  const box = scrollBox.value
  if (box) box.scrollTop = box.scrollHeight
}

async function copyText(text) {
  if (!text) return
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('已复制')
  } catch {
    ElMessage.error('复制失败，请手动选择复制')
  }
}

// ------------------------------------------------------------------ 消息模型

function openEvidence(msg) {
  evidenceBundle.value = buildAssistantEvidence(msg)
  evidenceOpen.value = true
}

function newUserMessage(content, extra = {}) {
  return {
    id: ++seq,
    role: 'user',
    content,
    time: now(),
    status: 'done',
    // 这条是「针对追问的回答」：重新生成时不能只重发答案文本
    clarifyAnswer: Boolean(extra.clarify)
  }
}

function newAssistantMessage() {
  return reactive({
    id: ++seq,
    role: 'assistant',
    content: '',
    time: now(),
    status: 'streaming',
    provider: '',
    model: '',
    fallback: false,
    answerSource: '',
    citations: [],
    evidence: [],
    riskDetails: null,
    riskResult: null,
    warning: '',
    toolCalls: [],
    clarify: null,
    reasoning: '',
    reasoningOpen: true,
    error: ''
  })
}

function fillAssistantMessage(msg, data, finalStatus) {
  msg.status = finalStatus
  if (data.answer != null) msg.content = stripReasoning(data.answer)
  if (data.reasoning) msg.reasoning = data.reasoning
  msg.reasoningOpen = false
  msg.provider = data.provider || ''
  msg.model = data.model || ''
  msg.fallback = Boolean(data.fallback)
  msg.answerSource = data.answerSource || ''
  msg.citations = data.citations || []
  msg.evidence = data.evidence || []
  msg.riskDetails = data.riskDetails || null
  msg.riskResult = data.riskResult || null
  msg.warning = sanitizeWarning(data.warning)
  msg.toolCalls = data.toolCalls || []
  msg.clarify = data.clarify || null
  msg.time = now()
}

function toHistoryMessage(message) {
  const time = message.createdAt
    ? new Date(message.createdAt).toLocaleTimeString('zh-CN', {
        hour12: false,
        hour: '2-digit',
        minute: '2-digit'
      })
    : ''
  if (message.role === 'USER') {
    return {
      id: `h${message.messageId}`,
      role: 'user',
      content: message.content,
      time,
      status: 'done'
    }
  }
  return {
    id: `h${message.messageId}`,
    role: 'assistant',
    content: stripReasoning(message.content),
    time,
    status: 'done',
    provider: message.llmProvider || '',
    model: message.llmModel || '',
    fallback: Boolean(message.fallback),
    answerSource: message.answerSource || '',
    citations: message.citations || [],
    evidence: message.evidence || [],
    riskDetails: message.riskDetails || null,
    riskResult: message.riskResult || null,
    warning: sanitizeWarning(message.warning),
    toolCalls: [],
    clarify: message.clarify || null,
    reasoning: message.reasoning || '',
    reasoningOpen: false,
    error: ''
  }
}

// ------------------------------------------------------------------ 发送与流式

function send(text, extra = {}) {
  const content = String(text ?? draft.value).trim()
  if (!content || streaming.value) return
  if (content.length > 500) {
    ElMessage.error('问题不能超过 500 字。')
    return
  }
  quick.value = null
  if (mode.value !== 'chat') mode.value = 'chat'

  messages.value.push(newUserMessage(content, extra))
  const assistant = newAssistantMessage()
  messages.value.push(assistant)
  draft.value = ''
  streaming.value = true
  scrollToBottom()

  streamController = agentChatStream(
    {
      message: content,
      conversationId: conversationId.value,
      profileId: session.profileId || null,
      topK: 5,
      // DEC-106：拍照识药确认的药品；回答追问时携带 clarifyId + 所选选项
      drugId: extra.drugId ?? null,
      clarify: extra.clarify ?? null
    },
    {
      onMeta: (meta) => {
        if (!conversationId.value && meta.conversationId) {
          conversationId.value = meta.conversationId
        }
        if (meta.answerSource) assistant.answerSource = meta.answerSource
      },
      onReasoning: (text) => {
        if (!text) return
        assistant.reasoning += text
        if (assistant.status === 'streaming' && !assistant.content) assistant.reasoningOpen = true
        scrollToBottom()
      },
      onDelta: (delta) => {
        if (delta) {
          // DEC-108：开始输出回答时自动收起思考过程，用户仍可点击展开
          if (!assistant.content && assistant.reasoning) assistant.reasoningOpen = false
          assistant.content += delta
          scrollToBottom()
        }
      },
      onDone: (data) => {
        fillAssistantMessage(assistant, data, 'done')
        streaming.value = false
        streamController = null
        refreshConversations()
        scrollToBottom()
      },
      onError: (error) => {
        assistant.error = error?.message || '回答失败，请重试。'
        assistant.status = 'error'
        streaming.value = false
        streamController = null
        scrollToBottom()
      }
    }
  )
}

function stopGenerating() {
  if (!streaming.value) return
  streamController?.abort()
  streamController = null
  const current = [...messages.value].reverse().find((item) => item.role === 'assistant' && item.status === 'streaming')
  if (current) {
    current.status = 'stopped'
  }
  streaming.value = false
}

function regenerate(aiMessage) {
  const index = messages.value.indexOf(aiMessage)
  if (index < 1) return
  const previous = messages.value[index - 1]
  if (!previous || previous.role !== 'user') return
  if (previous.clarifyAnswer) {
    ElMessage.info('这是对追问的回答，如需重新分析请重新描述症状。')
    return
  }
  messages.value.splice(index, 1)
  send(previous.content)
}

// ------------------------------------------------------------------ DEC-106 症状追问

/** 从工具结果里取症状分析结构（后端 SymptomAnalysisTool 返回的 data.analysis） */
function symptomAnalysis(msg) {
  const call = (msg.toolCalls || []).find(
    (item) => item.toolName === 'SYMPTOM_ANALYSIS' && item.status === 'SUCCESS'
  )
  return call?.data?.analysis || null
}

/** 用户点选追问题目后提交：拼成一条可读的用户消息，并携带结构化答案 */
function submitClarify(msg, answers) {
  const questions = msg.clarify?.questions || []
  const labels = []
  for (const answer of answers) {
    const q = questions.find((item) => item.id === answer.questionId)
    const opt = q?.options?.find((item) => item.id === answer.optionId)
    if (q && opt) labels.push(`${q.text} ${opt.label}`)
  }
  const clarifyId = msg.clarify?.clarifyId
  msg.clarify = null
  if (!clarifyId) return
  send(`补充情况：${labels.join('；')}`.slice(0, 500), {
    clarify: { clarifyId, answers }
  })
}

/** 用户跳过追问：answers 为空数组，后端强制直接分析并把缺口写进「信息不足说明」 */
function skipClarify(msg) {
  const clarifyId = msg.clarify?.clarifyId
  msg.clarify = null
  if (!clarifyId) return
  send('跳过补充，直接分析', { clarify: { clarifyId, answers: [] } })
}

function retry(aiMessage) {
  regenerate(aiMessage)
}

// ------------------------------------------------------------------ 用户确认写入

async function confirmWrite(aiMessage) {
  if (confirming.value || !conversationId.value) return
  confirming.value = true
  try {
    const data = await agentChat({
      message: '确认',
      conversationId: conversationId.value
    })
    const assistant = newAssistantMessage()
    fillAssistantMessage(assistant, data, 'done')
    messages.value.push(assistant)
    await scrollToBottom()
    // 用户消息（确认）也一并补入，保证历史与服务端一致
    messages.value.splice(messages.value.length - 1, 0, newUserMessage('确认'))
  } catch {
    ElMessage.error('确认写入失败，请稍后重试。')
  } finally {
    confirming.value = false
  }
}

// ------------------------------------------------------------------ 会话历史

async function loadConversations() {
  loadingConversations.value = true
  try {
    const page = await listAiConversations()
    conversations.value = page.items || []
  } catch {
    /* 401 由拦截器统一处理 */
  } finally {
    loadingConversations.value = false
  }
}

function exportConversation() {
  const usable = messages.value.filter((m) => m.content && m.status !== 'streaming')
  if (!usable.length) {
    ElMessage.warning('当前没有可导出的对话内容。')
    return
  }
  const conv = conversations.value.find((c) => c.conversationId === conversationId.value)
  try {
    downloadConversationMarkdown(usable, { title: conv?.title || '' })
    ElMessage.success('已导出 Markdown 文件')
  } catch {
    ElMessage.error('导出失败，请稍后重试。')
  }
}

function openHistory() {
  historyOpen.value = true
  loadConversations()
}

async function selectConversation(conv) {
  historyOpen.value = false
  conversationId.value = conv.conversationId
  mode.value = 'chat'
  loadingHistory.value = true
  messages.value = []
  try {
    const page = await listAiMessages(conv.conversationId)
    messages.value = (page.items || []).map(toHistoryMessage)
  } catch {
    ElMessage.error('加载历史消息失败。')
  } finally {
    loadingHistory.value = false
    await scrollToBottom()
  }
}

async function removeConversation(conv) {
  try {
    await ElMessageBox.confirm('删除该会话？删除后不可恢复。', '删除会话', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await deleteAiConversation(conv.conversationId)
    if (conversationId.value === conv.conversationId) {
      newChat()
    }
    await loadConversations()
  } catch {
    ElMessage.error('删除会话失败，请稍后重试。')
  }
}

function newChat() {
  if (streaming.value) stopGenerating()
  conversationId.value = null
  messages.value = []
  draft.value = ''
  quick.value = null
  mode.value = 'home'
  historyOpen.value = false
}

function refreshConversations() {
  if (historyOpen.value) loadConversations()
}

// ------------------------------------------------------------------ 快捷入口

function openQuick(kind) {
  quick.value = { kind, name: '' }
}

function submitQuick() {
  const name = quick.value?.name?.trim()
  if (!name) return
  if (quick.value.kind === 'drug') {
    send(`查询药品「${name}」的成分与说明书`)
  } else {
    send(`我用${name}会过敏吗`)
  }
}

// ------------------------------------------------------------------ 初始化

onMounted(() => {
  scrollToBottom()
  // DEC-106：从拍照识药页「服后不舒服？描述症状」跳转而来 → 新建会话并自动发出
  const pendingDraft = takeAssistantDraft()
  if (pendingDraft?.text) {
    mode.value = 'chat'
    send(pendingDraft.text, { drugId: pendingDraft.drugId ?? null })
  }
})
</script>

<style scoped>
.eyebrow {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 20px;
  font-family: var(--f-mono);
  font-size: calc(10.5px * var(--fs-scale));
  letter-spacing: 0.18em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.eyebrow::after {
  content: "";
  flex: 1;
  height: 1px;
  background: var(--line);
}

.ai-head {
  align-items: center;
}

.ai-head h1 em {
  font-style: normal;
  border-bottom: 3px solid var(--red);
  padding-bottom: 2px;
}

.mode-tag {
  display: inline-flex;
  align-items: center;
  height: 26px;
  padding: 0 9px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  font-family: var(--f-mono);
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.08em;
  color: var(--ink-2);
  background: var(--paper);
}

.mode-tag.is-model {
  border-color: rgba(47, 75, 63, 0.4);
  color: var(--safe);
  background: #EDF4F0;
}

/* ------------------------------ 首页 ------------------------------ */

.home {
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding: 26px 24px;
}

.home__hero {
  display: flex;
  gap: 18px;
  align-items: flex-start;
}

.home__mark {
  flex: none;
  display: grid;
  place-items: center;
  width: 56px;
  height: 56px;
  border: 2px solid var(--safe);
  border-radius: 3px;
  font-family: var(--f-mono);
  font-size: calc(18px * var(--fs-scale));
  letter-spacing: 0.04em;
  color: var(--safe);
  background: #EDF4F0;
}

.home__hello {
  font-family: var(--f-display);
  font-size: calc(22px * var(--fs-scale));
  color: var(--ink);
}

.home__cap {
  font-size: calc(9px * var(--fs-scale));
  letter-spacing: 0.12em;
  color: var(--ink-3);
}

.home__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.chip {
  max-width: 100%;
  padding: 8px 11px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: var(--card);
  color: var(--ink-2);
  font-size: calc(12px * var(--fs-scale));
  text-align: left;
  cursor: pointer;
  transition: background var(--dur-fast) var(--ease), border-color var(--dur-fast) var(--ease);
}

.chip:hover {
  border-color: var(--safe);
  background: #EDF4F0;
  color: var(--ink);
}

.home__entries {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.entry {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 16px;
  border: 1px solid var(--line);
  border-radius: 2px;
  background: var(--card);
  text-align: left;
  cursor: pointer;
  transition: border-color var(--dur-fast) var(--ease), background var(--dur-fast) var(--ease);
}

.entry:hover {
  border-color: var(--safe);
  background: #F3F8F5;
}

.entry__mark {
  flex: none;
  padding: 3px 7px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  font-size: calc(9px * var(--fs-scale));
  letter-spacing: 0.06em;
  color: var(--ink-3);
}

.entry__mark--drug { color: var(--safe); border-color: rgba(47, 75, 63, 0.4); }
.entry__mark--risk { color: var(--red-deep); border-color: rgba(179, 46, 36, 0.4); }

.entry__main {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
  flex: 1;
}

.entry__main b {
  font-size: calc(13.5px * var(--fs-scale));
  color: var(--ink);
}

.entry__main small {
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-3);
}

.entry__go {
  color: var(--ink-3);
}

.quick-form {
  padding: 14px 16px;
  border: 1px dashed var(--line-2);
  border-radius: 2px;
  background: var(--paper);
}

.quick-form__label {
  display: block;
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.08em;
  color: var(--ink-3);
}

.quick-form__row {
  display: flex;
  gap: 10px;
  margin-top: 8px;
}

.quick-form input {
  flex: 1;
  min-width: 0;
  padding: 9px 12px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: var(--card);
  color: var(--ink);
  font: inherit;
  font-size: calc(13px * var(--fs-scale));
}

.quick-form input:focus {
  outline: none;
  border-color: var(--ink);
}

.home__note {
  font-size: calc(9px * var(--fs-scale));
  letter-spacing: 0.06em;
  color: var(--ink-3);
  line-height: 1.7;
}

/* DEC-104 拍照识药 / 症状分析入口 */
.assist-scan {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 12px;
}
.assist-scan__link {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 14px;
  border: 1px solid var(--line-2);
  border-radius: 999px;
  background: var(--card);
  color: var(--ink-2);
  font-size: calc(13px * var(--fs-scale));
  text-decoration: none;
}
.assist-scan__hint {
  align-self: center;
  color: var(--ink-3);
  font-size: calc(12px * var(--fs-scale));
}
.assist-scan__link:hover {
  border-color: var(--red);
  color: var(--red-deep);
  background: var(--red-wash);
}

/* ------------------------------ 对话 ------------------------------ */

.chat {
  display: flex;
  flex-direction: column;
  padding: 0;
  overflow: hidden;
}

.chat__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 20px;
  border-bottom: 1px solid var(--line);
  background: var(--paper);
}

.chat__id {
  display: flex;
  align-items: center;
  gap: 12px;
}

.chat__mark {
  display: grid;
  place-items: center;
  width: 32px;
  height: 32px;
  border: 1.5px solid var(--safe);
  border-radius: 3px;
  font-family: var(--f-mono);
  font-size: calc(11px * var(--fs-scale));
  letter-spacing: 0.04em;
  color: var(--safe);
}

.chat__id b {
  display: block;
  font-size: calc(13px * var(--fs-scale));
  letter-spacing: 0.03em;
}

.chat__id p {
  margin-top: 2px;
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.1em;
  color: var(--ink-3);
}

.chat__actions {
  display: flex;
  gap: 8px;
}

.chat__body {
  display: flex;
  flex-direction: column;
  gap: 18px;
  min-height: 420px;
  max-height: 640px;
  overflow-y: auto;
  padding: 22px 20px;
  scroll-behavior: smooth;
}

.chat__loading {
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-3);
}

.msg {
  max-width: 94%;
}

.msg--user {
  align-self: flex-end;
  padding: 12px 14px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: var(--paper-2);
}

.msg--ai {
  align-self: stretch;
  padding: 14px 16px;
  border: 1px solid var(--line);
  border-left: 3px solid var(--safe);
  border-radius: 2px;
  background: var(--card);
}

.msg--error {
  border-left-color: var(--red);
}

.msg__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.msg__cap {
  font-size: calc(9px * var(--fs-scale));
  letter-spacing: 0.1em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.msg__actions {
  display: flex;
  gap: 10px;
}

.msg__action {
  padding: 0;
  border: 0;
  background: none;
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.04em;
  color: var(--ink-3);
  cursor: pointer;
  text-decoration: underline;
}

.msg__action:hover {
  color: var(--ink);
}

.msg__action--stop {
  color: var(--red-deep);
}

.msg__action--retry {
  color: var(--safe);
}

.think {
  margin-top: 10px;
  border: 1px solid var(--line);
  border-radius: 6px;
  background: var(--paper-2);
  overflow: hidden;
}

.think__toggle {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 10px;
  border: 0;
  background: transparent;
  color: var(--ink-3);
  font-family: inherit;
  font-size: calc(11.5px * var(--fs-scale));
  cursor: pointer;
  text-align: left;
}

.think__toggle:hover {
  color: var(--ink-2);
}

.think__icon {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--line-2);
  flex-shrink: 0;
}

.think.is-live .think__icon {
  background: var(--red);
  animation: thinkPulse 1s ease-in-out infinite;
}

.think__chev {
  margin-left: auto;
}

.think__body {
  max-height: 250px;
  overflow: auto;
  margin: 0 10px;
  padding: 8px 0 10px;
  border-top: 1px dashed var(--line);
  color: var(--ink-3);
  font-size: calc(12px * var(--fs-scale));
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}

@keyframes thinkPulse {
  0%, 100% { opacity: 0.3; }
  50% { opacity: 1; }
}

.msg__markdown {
  margin-top: 8px;
  font-size: calc(13.5px * var(--fs-scale));
  line-height: 1.85;
  color: var(--ink-2);
  word-break: break-word;
}

.msg__markdown :deep(p) {
  margin: 0 0 8px;
}

.msg__markdown :deep(p:last-child) {
  margin-bottom: 0;
}

.msg__markdown :deep(ul),
.msg__markdown :deep(ol) {
  margin: 6px 0 8px;
  padding-left: 20px;
}

.msg__markdown :deep(li) {
  margin: 3px 0;
}

.msg__markdown :deep(pre) {
  margin: 8px 0;
  padding: 10px 12px;
  border: 1px solid var(--line);
  border-radius: 2px;
  background: var(--paper);
  overflow-x: auto;
  font-family: var(--f-mono);
  font-size: calc(12px * var(--fs-scale));
}

.msg__markdown :deep(code) {
  font-family: var(--f-mono);
  font-size: calc(12px * var(--fs-scale));
  background: var(--paper-2);
  padding: 1px 4px;
  border-radius: 2px;
}

.msg__markdown :deep(a) {
  color: var(--safe);
  text-decoration: underline;
}

.msg__text {
  font-size: calc(13.5px * var(--fs-scale));
  line-height: 1.85;
  color: var(--ink-2);
  white-space: pre-wrap;
  word-break: break-word;
}

.msg__caret {
  display: inline-block;
  width: 7px;
  height: 14px;
  margin-left: 3px;
  vertical-align: -2px;
  background: var(--safe);
  animation: blink 0.9s steps(2, start) infinite;
}

@keyframes blink {
  to { visibility: hidden; }
}

.msg__warn {
  margin-top: 10px;
  padding: 8px 10px;
  border-left: 2px solid var(--amber);
  background: var(--amber-wash);
  font-size: calc(11.5px * var(--fs-scale));
  line-height: 1.7;
  color: #7C4E0C;
}

.msg__note {
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px dashed var(--line);
  font-family: var(--f-mono);
  font-size: calc(9.5px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-3);
}

/* ------------------------------ 输入区 ------------------------------ */

.composer {
  border-top: 1px solid var(--line);
  padding: 12px 16px 14px;
  background: var(--paper);
}

.composer textarea {
  width: 100%;
  min-height: 66px;
  resize: vertical;
  padding: 10px 12px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: var(--card);
  color: var(--ink);
  font: inherit;
  font-size: calc(13.5px * var(--fs-scale));
  line-height: 1.7;
}

.composer textarea:focus {
  outline: none;
  border-color: var(--ink);
  box-shadow: 3px 3px 0 var(--line-2);
}

.composer__foot {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-top: 9px;
}

.composer__hint {
  flex: 1;
  min-width: 180px;
  font-size: calc(9.5px * var(--fs-scale));
  color: var(--ink-3);
}

.composer__count {
  font-size: calc(9.5px * var(--fs-scale));
  color: var(--ink-3);
}

/* ------------------------------ 历史抽屉 ------------------------------ */

.history {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.history__empty {
  padding: 18px 4px;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-3);
}

.history__search {
  width: 100%;
  padding: 8px 10px;
  border: 1px solid var(--line);
  border-radius: 2px;
  background: var(--card);
  font-size: calc(13px * var(--fs-scale));
  color: var(--ink);
  margin: 10px 0;
}

.history__search:focus {
  outline: none;
  border-color: var(--line-2);
}

.history__list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.history__item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border: 1px solid var(--line);
  border-radius: 2px;
  background: var(--card);
}

.history__main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 0;
  border: 0;
  background: none;
  text-align: left;
  cursor: pointer;
}

.history__main b {
  font-size: calc(12.5px * var(--fs-scale));
  color: var(--ink);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.history__main small {
  font-size: calc(9.5px * var(--fs-scale));
  color: var(--ink-3);
}

.history__del {
  flex: none;
  padding: 2px 6px;
  border: 0;
  background: none;
  font-size: calc(10px * var(--fs-scale));
  color: var(--red-deep);
  cursor: pointer;
  text-decoration: underline;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border: 0;
}

/* ------------------------------ 响应式 ------------------------------ */

@media (max-width: 980px) {
  .chat__body {
    max-height: none;
  }
}

@media (max-width: 560px) {
  .home {
    padding: 18px 14px;
  }

  .home__entries {
    grid-template-columns: minmax(0, 1fr);
  }

  .msg {
    max-width: 100%;
  }

  .chat__body {
    padding: 16px 14px;
    min-height: 320px;
  }

  .composer {
    padding: 10px 12px 12px;
  }

  .chat__actions .btn {
    padding: 4px 8px;
    font-size: calc(11px * var(--fs-scale));
  }
}
</style>
