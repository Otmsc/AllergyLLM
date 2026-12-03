<template>
  <div class="page ai-page">
    <p class="eyebrow"><span>Screen 05</span><span>AI 助手</span></p>

    <header class="page-head ai-head">
      <div class="page-head__titles">
        <h1>问药之前，<em>先问清楚</em>。</h1>
        <p>先检索本地药品知识库与已审核规则，再整理成可读的回答；风险结论仍以规则引擎为准。</p>
      </div>
      <div class="page-head__actions">
        <span class="mode-tag" :class="status.modelConfigured ? 'is-model' : 'is-local'">
          {{ status.modelConfigured ? '外部大模型已接入' : '本地知识库模板' }}
        </span>
        <button v-if="messages.length" class="btn btn--quiet btn--sm" type="button" @click="clearChat">
          清空对话
        </button>
      </div>
    </header>

    <div class="ai-grid">
      <section class="chat sheet" aria-label="AI 助手对话">
        <div class="chat__head">
          <div class="chat__id">
            <span class="chat__mark" aria-hidden="true">AI</span>
            <div>
              <b>药安鉴 AI 助手</b>
              <p class="mono">{{ sourceLine }}</p>
            </div>
          </div>
          <span class="chat__count mono">{{ messages.length }} 条对话</span>
        </div>

        <div ref="scrollBox" class="chat__body" aria-live="polite">
          <div v-if="!messages.length" class="chat__empty">
            <p class="chat__hello">可以问我药品成分、过敏原关联或用药注意事项。</p>
            <div class="chat__chips">
              <button
                v-for="item in suggestions"
                :key="item"
                class="chip"
                type="button"
                @click="send(item)"
              >
                {{ item }}
              </button>
            </div>
            <p v-if="!status.modelConfigured" class="chat__mode">
              当前未配置外部大模型：回答由本地知识库与规则模板生成，不会冒充模型输出。
            </p>
            <p class="chat__empty-note">
              命中本地药品时，助手会列出成分与已审核规则；结合当前档案时只做只读比对，不写入筛查记录。
            </p>
          </div>

          <template v-for="(msg, index) in messages" :key="index">
            <article v-if="msg.role === 'user'" class="msg msg--user">
              <p class="msg__cap mono">你 · {{ msg.time }}</p>
              <p class="msg__text">{{ msg.content }}</p>
            </article>

            <article v-else class="msg msg--ai">
              <p class="msg__cap mono">AI 助手 · {{ msg.providerLabel }}</p>
              <p v-for="(para, i) in paragraphs(msg.content)" :key="i" class="msg__text">{{ para }}</p>

              <p v-if="msg.grounded === false" class="msg__warn">
                本次未检索到本地药品或过敏原条目，以上为通用信息，需人工核对。
              </p>
              <p v-if="msg.fallbackUsed" class="msg__warn">
                外部模型调用失败，本次回答已降级为本地知识库模板。
              </p>

              <div v-if="msg.references && msg.references.length" class="refs">
                <p class="refs__cap mono">依据 · {{ msg.references.length }} 条</p>
                <component
                  :is="ref.link ? 'router-link' : 'div'"
                  v-for="(ref, i) in msg.references"
                  :key="i"
                  v-bind="ref.link ? { to: ref.link } : {}"
                  class="ref"
                >
                  <span class="ref__tag">{{ ref.tag }}</span>
                  <span class="ref__main">
                    <b>{{ ref.title }}</b>
                    <small>{{ ref.detail }}</small>
                  </span>
                  <span v-if="ref.link" class="ref__go mono" aria-hidden="true">→</span>
                </component>
              </div>

              <p class="msg__note">{{ msg.disclaimer || status.disclaimer }}</p>
            </article>
          </template>

          <div v-if="loading" class="msg msg--ai">
            <p class="msg__cap mono">AI 助手 · 检索中</p>
            <p class="msg__thinking">正在检索药品知识库与已审核规则…</p>
          </div>

          <p v-if="error" class="chat__error">{{ error }}</p>
        </div>

        <form class="composer" @submit.prevent="send()">
          <label class="sr-only" for="ai-question">输入问题</label>
          <textarea
            id="ai-question"
            v-model="draft"
            rows="2"
            maxlength="500"
            placeholder="例如：阿莫西林胶囊和青霉素过敏有什么关系？"
            @keydown.enter.exact.prevent="send()"
          />
          <div class="composer__foot">
            <p class="composer__hint mono">Enter 发送 · Shift+Enter 换行 · 请勿输入姓名与手机号</p>
            <span class="composer__count mono">{{ draft.length }}/500</span>
            <button class="btn btn--primary btn--sm" type="submit" :disabled="loading || !draft.trim()">
              发送
            </button>
          </div>
        </form>
      </section>

      <aside class="ai-side">
        <section class="side-card sheet">
          <p class="side-card__cap mono">CURRENT FILE · 当前档案</p>
          <p class="side-card__name">{{ profileName }}</p>
          <p class="side-card__desc">
            提问时可结合当前档案做只读比对；助手不写入筛查记录，正式结论请以结果页为准。
          </p>
          <router-link class="btn btn--ghost btn--block btn--sm" to="/profile">管理过敏档案</router-link>
        </section>

        <section class="side-card sheet">
          <p class="side-card__cap mono">BOUNDARY · 能力边界</p>
          <ul class="side-list">
            <li>先查知识库，再组织语言；未收录会如实说明。</li>
            <li>风险结论只来自规则引擎，模型不得改写。</li>
            <li>不诊断、不开处方、不推荐具体剂量。</li>
            <li>未命中不等于安全；严重过敏请立即就医。</li>
          </ul>
        </section>

        <section class="side-card side-card--note">
          <p class="tiny">{{ status.disclaimer }}</p>
          <p class="tiny">本地知识库 {{ knowledgeLine }}</p>
        </section>
      </aside>
    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import { chatAssistant, getAssistantStatus, listProfiles } from '../api'
import { session } from '../stores/session'

const STORAGE_KEY = 'allergy.assistant.history.v1'
const MAX_STORED = 20

const status = reactive({
  modelConfigured: false,
  provider: 'TEMPLATE',
  modelName: '',
  disclaimer: 'AI 助手仅用于用药信息整理与知识库检索，不构成诊断或处方；风险判定以规则引擎结果和医生、药师意见为准。',
  suggestions: []
})
const profiles = ref([])
const messages = ref(readMessages())
const draft = ref('')
const loading = ref(false)
const error = ref('')
const scrollBox = ref(null)

const suggestions = computed(() => (status.suggestions?.length ? status.suggestions : [
  '阿莫西林胶囊有哪些成分？',
  '青霉素过敏，用药要注意什么？',
  '未命中是不是就安全？',
  '严重过敏反应怎么处理？'
]))

const sourceLine = computed(() =>
  status.modelConfigured
    ? `MODEL · ${status.modelName || 'openai-compatible'}`
    : 'LOCAL KNOWLEDGE · knowledge-template-v1'
)

const profileName = computed(() => {
  const current = profiles.value.find((item) => item.profileId === session.profileId)
  return current?.profileName || '尚未选择档案'
})

const knowledgeLine = computed(() => (status.modelConfigured ? '与外部模型共用同一份检索结果' : '回答不依赖外部网络'))

function readMessages() {
  try {
    const value = JSON.parse(sessionStorage.getItem(STORAGE_KEY) || '[]')
    if (!Array.isArray(value)) return []
    return value
      .filter((item) => item && ['user', 'assistant'].includes(item.role) && typeof item.content === 'string')
      .slice(-MAX_STORED)
  } catch {
    return []
  }
}

function persist() {
  try {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(messages.value.slice(-MAX_STORED)))
  } catch {
    /* 存储不可用时仅保留内存对话 */
  }
}

function now() {
  return new Date().toLocaleTimeString('zh-CN', { hour12: false, hour: '2-digit', minute: '2-digit' })
}

function paragraphs(text) {
  return String(text || '')
    .split(/\n+/)
    .map((item) => item.trim())
    .filter(Boolean)
}

function providerLabelOf(data) {
  if (data.fallbackUsed) return '本地知识库模板 · 模型降级'
  if (data.provider === 'TEMPLATE') return '本地知识库模板'
  return `模型 · ${data.modelName || data.provider}`
}

async function scrollToBottom() {
  await nextTick()
  const box = scrollBox.value
  if (box) box.scrollTop = box.scrollHeight
}

async function send(text) {
  const content = String(text ?? draft.value).trim()
  if (!content || loading.value) return
  if (content.length > 500) {
    error.value = '问题不能超过 500 字。'
    return
  }
  error.value = ''
  const history = messages.value.slice(-6).map((item) => ({ role: item.role, content: item.content }))
  messages.value.push({ role: 'user', content, time: now() })
  draft.value = ''
  persist()
  loading.value = true
  await scrollToBottom()
  try {
    const data = await chatAssistant({
      message: content,
      profileId: session.profileId || null,
      history
    })
    messages.value.push({
      role: 'assistant',
      content: data.answer,
      time: now(),
      providerLabel: providerLabelOf(data),
      references: data.references || [],
      fallbackUsed: Boolean(data.fallbackUsed),
      grounded: data.grounded,
      disclaimer: data.disclaimer
    })
  } catch {
    messages.value.push({
      role: 'assistant',
      content: '本次回答失败，请稍后重试。已有的规则筛查结果不受影响。',
      time: now(),
      providerLabel: '连接失败',
      grounded: false
    })
  } finally {
    loading.value = false
    persist()
    await scrollToBottom()
  }
}

async function clearChat() {
  try {
    await ElMessageBox.confirm('清空当前对话？本地知识库与筛查记录不受影响。', '清空对话', {
      confirmButtonText: '清空',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  messages.value = []
  draft.value = ''
  error.value = ''
  sessionStorage.removeItem(STORAGE_KEY)
}

async function loadStatus() {
  try {
    const data = await getAssistantStatus()
    Object.assign(status, data)
  } catch {
    /* 状态读取失败时保留本地默认提示，不阻塞提问 */
  }
}

async function loadProfiles() {
  try {
    profiles.value = (await listProfiles()) || []
  } catch {
    /* 401 由拦截器统一处理 */
  }
}

onMounted(() => {
  loadStatus()
  loadProfiles()
  scrollToBottom()
})
</script>

<style scoped>
.eyebrow {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 20px;
  font-family: var(--f-mono);
  font-size: 10.5px;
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
  font-size: 9.5px;
  letter-spacing: 0.08em;
  color: var(--ink-2);
  background: var(--paper);
}

.mode-tag.is-model {
  border-color: rgba(47, 75, 63, 0.4);
  color: var(--safe);
  background: rgba(47, 75, 63, 0.06);
}

.ai-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.45fr) minmax(0, 0.55fr);
  gap: 20px;
  align-items: start;
}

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
  padding: 16px 20px;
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
  border: 1.5px solid var(--ink);
  border-radius: 3px;
  font-family: var(--f-mono);
  font-size: 11px;
  letter-spacing: 0.04em;
}

.chat__id b {
  display: block;
  font-size: 13px;
  letter-spacing: 0.03em;
}

.chat__id p {
  margin-top: 2px;
  font-size: 9.5px;
  letter-spacing: 0.1em;
  color: var(--ink-3);
}

.chat__count {
  font-size: 10px;
  color: var(--ink-3);
}

.chat__body {
  display: flex;
  flex-direction: column;
  gap: 18px;
  min-height: 420px;
  max-height: 560px;
  overflow-y: auto;
  padding: 22px 20px;
  scroll-behavior: smooth;
}

.chat__empty {
  padding: 16px 0 8px;
}

.chat__hello {
  font-family: var(--f-display);
  font-size: 20px;
  color: var(--ink);
}

.chat__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 16px;
}

.chip {
  max-width: 100%;
  padding: 8px 11px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: var(--paper);
  color: var(--ink-2);
  font-size: 12px;
  text-align: left;
  cursor: pointer;
  transition: background var(--dur-fast) var(--ease), border-color var(--dur-fast) var(--ease);
}

.chip:hover {
  border-color: var(--ink);
  background: var(--card);
  color: var(--ink);
}

.chat__mode {
  margin-top: 16px;
  padding: 10px 12px;
  border-left: 3px solid var(--amber);
  background: var(--amber-wash);
  font-size: 11.5px;
  line-height: 1.7;
  color: #7c4e0c;
}

.chat__empty-note {
  margin-top: 14px;
  font-size: 11.5px;
  line-height: 1.7;
  color: var(--ink-3);
}

.msg {
  max-width: 92%;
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
  border-left: 3px solid var(--ink);
  border-radius: 2px;
  background: var(--card);
}

.msg__cap {
  margin-bottom: 6px;
  font-size: 9px;
  letter-spacing: 0.1em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.msg__text {
  font-size: 13.5px;
  line-height: 1.85;
  color: var(--ink-2);
  white-space: pre-wrap;
}

.msg__text + .msg__text {
  margin-top: 8px;
}

.msg__warn {
  margin-top: 10px;
  padding: 8px 10px;
  border-left: 2px solid var(--amber);
  background: var(--amber-wash);
  font-size: 11.5px;
  line-height: 1.7;
  color: #7c4e0c;
}

.msg__thinking {
  font-size: 13px;
  color: var(--ink-3);
}

.msg__note {
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px dashed var(--line);
  font-family: var(--f-mono);
  font-size: 9.5px;
  line-height: 1.7;
  color: var(--ink-3);
}

.refs {
  margin-top: 12px;
  border-top: 1px solid var(--line);
  padding-top: 10px;
}

.refs__cap {
  margin-bottom: 6px;
  font-size: 9px;
  letter-spacing: 0.1em;
  color: var(--ink-3);
}

.ref {
  display: flex;
  align-items: flex-start;
  gap: 9px;
  padding: 7px 6px;
  border-bottom: 1px dashed var(--line);
  color: var(--ink-2);
}

.ref:last-child {
  border-bottom: 0;
}

a.ref:hover {
  background: var(--paper);
  color: var(--ink);
}

.ref__tag {
  flex: none;
  margin-top: 1px;
  padding: 1px 6px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  font-family: var(--f-mono);
  font-size: 9px;
  color: var(--ink-3);
}

.ref__main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.ref__main b {
  font-size: 12px;
  font-weight: 600;
  color: var(--ink);
}

.ref__main small {
  font-size: 10.5px;
  line-height: 1.55;
  color: var(--ink-3);
}

.ref__go {
  margin-left: auto;
  color: var(--ink-3);
}

.chat__error {
  padding: 9px 11px;
  border-left: 2px solid var(--red);
  background: var(--red-wash);
  font-size: 11.5px;
  color: var(--red-deep);
}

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
  font-size: 13.5px;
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
  font-size: 9.5px;
  color: var(--ink-3);
}

.composer__count {
  font-size: 9.5px;
  color: var(--ink-3);
}

.ai-side {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.side-card {
  padding: 18px;
}

.side-card__cap {
  font-size: 9px;
  letter-spacing: 0.12em;
  color: var(--ink-3);
}

.side-card__name {
  margin-top: 8px;
  font-family: var(--f-display);
  font-size: 20px;
  color: var(--ink);
}

.side-card__desc {
  margin: 8px 0 14px;
  font-size: 12px;
  line-height: 1.75;
  color: var(--ink-3);
}

.side-list {
  margin-top: 10px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.side-list li {
  position: relative;
  padding-left: 13px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--ink-2);
}

.side-list li::before {
  content: "";
  position: absolute;
  top: 8px;
  left: 0;
  width: 5px;
  height: 5px;
  background: var(--red);
}

.side-card--note {
  border: 1px solid var(--line);
  border-left: 3px solid var(--ink);
  background: var(--paper-2);
  padding: 14px 16px;
}

.side-card--note .tiny + .tiny {
  margin-top: 6px;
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

@media (max-width: 980px) {
  .ai-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .chat__body {
    max-height: none;
  }

  .ai-side {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .side-card--note {
    grid-column: 1 / -1;
  }
}

@media (max-width: 560px) {
  .msg {
    max-width: 100%;
  }

  .ai-side {
    grid-template-columns: minmax(0, 1fr);
  }

  .chat__body {
    padding: 16px 14px;
  }

  .composer {
    padding: 10px 12px 12px;
  }
}
</style>
