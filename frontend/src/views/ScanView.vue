<template>
  <div class="page scan">
    <PageTabs v-model="activeTab" :items="tabs" label="拍照识药与症状分析" />

    <!-- ============ 拍照识药 ============ -->
    <template v-if="activeTab === 'recognize'">
      <h1 class="scan__title">拍下药盒，<em>认对药名</em>再比对你的过敏原</h1>

      <!-- 第一步：选图 -->
      <section v-if="step === 'pick'" class="sheet scan__card">
        <p class="scan__lead">对准药品包装正面拍照或选择图片，系统识别药名后由你确认，再进入成分比对。</p>
        <label class="scan__upload" :class="{ 'is-busy': recognizing }">
          <input
            ref="fileInput"
            class="scan__file"
            type="file"
            accept="image/jpeg,image/png,image/webp"
            capture="environment"
            :disabled="recognizing"
            @change="onPickFile"
          />
          <span class="scan__upload-icon" aria-hidden="true">📷</span>
          <span class="scan__upload-text">{{ recognizing ? '正在识别药品包装…' : '拍照 / 选择药品图片' }}</span>
          <span class="scan__upload-hint">支持 JPG / PNG / WebP，建议不超过 5MB；识别后原图即删除</span>
        </label>
        <p v-if="recognizeError" class="scan__error" role="alert">{{ recognizeError }}</p>
        <div class="scan__hint">
          识别结果只是候选，<b>必须由你确认药名</b>后才会进行过敏原比对；没有识别到你手里的药时可直接手动搜索。
        </div>
      </section>

      <!-- 第二步：确认候选 -->
      <section v-else-if="step === 'confirm'" class="sheet scan__card">
        <div class="scan__step-head">
          <h2>识别到 {{ candidates.length }} 个候选药品</h2>
          <button class="btn btn--quiet btn--sm" type="button" @click="resetRecognize">重新拍照</button>
        </div>
        <p v-if="result.warning" class="scan__warn" role="status">{{ result.warning }}</p>

        <div class="scan__candidates">
          <article v-for="item in candidates" :key="item.drugId" class="scan-cand">
            <img
              v-if="item.imageUrl"
              class="scan-cand__img"
              :src="resolveAssetUrl(item.imageUrl)"
              :alt="item.genericName"
            />
            <div v-else class="scan-cand__img scan-cand__img--empty" aria-hidden="true">无图</div>
            <div class="scan-cand__body">
              <p class="scan-cand__name">{{ item.genericName }}</p>
              <p class="scan-cand__meta mono">
                {{ item.dosageForm || '剂型未记录' }} · {{ item.strength || '规格未记录' }}
                <template v-if="item.manufacturer"> · {{ item.manufacturer }}</template>
              </p>
              <p class="scan-cand__hit mono">识别依据：命中「{{ item.hitTerm }}」</p>
            </div>
            <div class="scan-cand__acts">
              <button class="btn btn--primary btn--sm" type="button" @click="goDrugDetail(item)">
                查看药品信息
              </button>
              <button class="btn btn--ghost btn--sm" type="button" @click="goScreening(item)">
                按我的档案比对
              </button>
            </div>
          </article>
        </div>

        <details v-if="result.ocrText" class="scan__ocr">
          <summary>查看识别到的文字</summary>
          <pre>{{ result.ocrText }}</pre>
        </details>

        <p class="scan__hint">
          以上都不是？<button class="link-quiet" type="button" @click="manualSearch">手动搜索药品名称</button>
        </p>
      </section>

      <!-- 识别失败 -->
      <section v-else class="state scan__card" role="alert">
        <h2 class="state__title">未能识别出药品</h2>
        <p class="state__text">{{ recognizeError || result.warning || '请换一张更清晰的包装正面照片，或手动搜索药品名称。' }}</p>
        <div class="state__actions">
          <button class="btn btn--primary btn--sm" type="button" @click="resetRecognize">重新拍照</button>
          <button class="btn btn--ghost btn--sm" type="button" @click="manualSearch">手动搜索</button>
        </div>
      </section>
    </template>

    <!-- ============ 过敏症状分析 ============ -->
    <template v-else>
      <h1 class="scan__title">出现了过敏症状？说说<em>发生了什么</em></h1>

      <section class="sheet scan__card">
        <form @submit.prevent="runSymptomAnalysis">
          <label class="scan__label" for="symptomText">描述你现在的症状（越具体越好）</label>
          <textarea
            id="symptomText"
            v-model="symptomText"
            class="scan__textarea"
            maxlength="1000"
            rows="4"
            placeholder="例如：昨天吃了阿莫西林，今天身上起了红色疹子，很痒，嘴唇也有点肿。"
            :disabled="analyzing"
          ></textarea>
          <div class="scan__quick" role="group" aria-label="常用症状快捷填入">
            <button
              v-for="tag in quickTags"
              :key="tag"
              class="scan__tag"
              type="button"
              :disabled="analyzing"
              @click="appendTag(tag)"
            >
              {{ tag }}
            </button>
          </div>
          <div class="scan__row">
            <span class="scan__count mono">{{ symptomText.length }} / 1000</span>
            <button class="btn btn--primary" type="submit" :disabled="analyzing || !symptomText.trim()">
              {{ analyzing ? '正在分析…' : '分析可能原因与就诊建议' }}
            </button>
          </div>
        </form>
        <p v-if="symptomError" class="scan__error" role="alert">{{ symptomError }}</p>
        <p class="scan__hint">
          本功能只做辅助分诊，<b>不构成诊断</b>。若出现呼吸困难、喉咙发紧、嘴唇或舌头肿胀、意识模糊，请立即拨打 120。
        </p>
      </section>

      <section v-if="analysis" class="scan__result" aria-live="polite">
        <div class="triage" :class="'triage--' + analysis.triageLevel.toLowerCase()">
          <p class="triage__level">{{ triageLabel(analysis.triageLevel) }}</p>
          <p class="triage__reason">{{ analysis.triageReason }}</p>
          <p class="triage__urgency">{{ analysis.advice.urgency }} · 建议就诊：{{ analysis.advice.department }}</p>
        </div>

        <div v-if="analysis.suspectedTriggers?.length || analysis.suspectedDrugs?.length" class="sheet scan__card">
          <h2 class="scan__sub">可能相关的线索</h2>
          <ul v-if="analysis.suspectedTriggers?.length" class="scan__list">
            <li v-for="t in analysis.suspectedTriggers" :key="'a' + t.allergenName">
              <b>{{ t.allergenName }}</b>
              <span class="scan__conf mono">{{ Math.round((t.confidence || 0) * 100) }}%</span>
              <span class="scan__basis">{{ t.basis }}</span>
            </li>
          </ul>
          <ul v-if="analysis.suspectedDrugs?.length" class="scan__list">
            <li v-for="d in analysis.suspectedDrugs" :key="'d' + d.drugName">
              <b>{{ d.drugName }}</b>
              <span class="scan__conf mono">{{ Math.round((d.confidence || 0) * 100) }}%</span>
              <span class="scan__basis">{{ d.basis }}</span>
            </li>
          </ul>
        </div>

        <div class="sheet scan__card">
          <h2 class="scan__sub">就医建议</h2>
          <ul class="scan__list">
            <li v-for="item in analysis.advice.selfCare || []" :key="item">{{ item }}</li>
          </ul>
          <template v-if="analysis.advice.redFlags?.length">
            <h3 class="scan__sub scan__sub--sm">出现以下情况立即就医</h3>
            <ul class="scan__list scan__list--red">
              <li v-for="item in analysis.advice.redFlags" :key="item">{{ item }}</li>
            </ul>
          </template>
          <template v-if="analysis.missingInfo?.length">
            <h3 class="scan__sub scan__sub--sm">建议补充的信息</h3>
            <ul class="scan__list scan__list--muted">
              <li v-for="item in analysis.missingInfo" :key="item">{{ item }}</li>
            </ul>
          </template>
          <p class="scan__disclaimer">{{ analysis.disclaimer }}</p>
        </div>

        <div class="scan__actions">
          <button class="btn btn--ghost btn--sm" type="button" @click="goProfile">去核对我的过敏档案</button>
          <router-link class="btn btn--quiet btn--sm" to="/assistant">到 AI 助手继续问</router-link>
        </div>
      </section>
    </template>
  </div>
</template>

<script setup>
import { ref, reactive, watch, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import PageTabs from '../components/PageTabs.vue'
import { recognizeDrug, confirmRecognizedDrug, analyzeSymptom } from '../api'
import { resolveAssetUrl } from '../utils/assets'

const route = useRoute()
const router = useRouter()

const tabs = [
  { key: 'recognize', label: '拍照识药' },
  { key: 'symptom', label: '过敏症状分析' }
]
const activeTab = ref(route.query.tab === 'symptom' ? 'symptom' : 'recognize')
watch(activeTab, (tab) => {
  router.replace({ path: route.path, query: { ...route.query, tab } })
})

// ---------- 拍照识药 ----------
const step = ref('pick') // pick | confirm | failed
const recognizing = ref(false)
const recognizeError = ref('')
const result = reactive({ jobId: null, candidates: [], warning: '', ocrText: '', provider: '' })
const candidates = ref([])
const fileInput = ref(null)

function onPickFile(event) {
  const file = event.target.files?.[0]
  if (!file) return
  if (!/^image\/(jpeg|png|webp)$/.test(file.type)) {
    recognizeError.value = '仅支持 JPG / PNG / WebP 格式的图片'
    return
  }
  if (file.size > 5 * 1024 * 1024) {
    recognizeError.value = '图片过大，请压缩到 5MB 以内'
    return
  }
  recognizing.value = true
  recognizeError.value = ''
  result.candidates = []
  result.warning = ''
  result.ocrText = ''
  recognizeDrug(file)
    .then((res) => {
      // http 拦截器已解包 ApiResponse，res 即 data；兼容未解包场景
      const data = res?.data?.candidates ? res.data : (res || {})
      result.jobId = data.jobId
      result.candidates = data.candidates || []
      result.warning = data.warning || ''
      result.ocrText = data.ocrText || ''
      result.provider = data.provider || ''
      candidates.value = result.candidates
      if (data.status === 'FAILED' || !candidates.value.length) {
        step.value = 'failed'
        recognizeError.value = data.warning || ''
      } else {
        step.value = 'confirm'
      }
    })
    .catch((err) => {
      step.value = 'failed'
      recognizeError.value = err?.response?.data?.message || '识别失败，请重试或手动搜索药品名称'
    })
    .finally(() => {
      recognizing.value = false
      if (fileInput.value) fileInput.value.value = ''
    })
}

function resetRecognize() {
  step.value = 'pick'
  candidates.value = []
  result.jobId = null
  result.warning = ''
  result.ocrText = ''
  recognizeError.value = ''
}

/** 用户确认药品：先回写 chosenDrugId（识别药 ≠ 确认药的追溯），再跳转。 */
async function confirmDrug(item) {
  if (result.jobId) {
    try {
      await confirmRecognizedDrug(result.jobId, item.drugId)
    } catch {
      // 追溯失败不阻断用户继续操作
    }
  }
}

async function goDrugDetail(item) {
  await confirmDrug(item)
  router.push(`/drugs/${item.drugId}`)
}

async function goScreening(item) {
  await confirmDrug(item)
  router.push({ path: '/candidates', query: { keyword: item.genericName, drugId: String(item.drugId) } })
}

function manualSearch() {
  router.push('/search')
}

// ---------- 过敏症状分析 ----------
const symptomText = ref('')
const analyzing = ref(false)
const symptomError = ref('')
const analysis = ref(null)
const quickTags = [
  '皮疹瘙痒', '嘴唇肿胀', '呼吸困难', '喉咙发紧',
  '腹痛呕吐', '头晕', '打喷嚏流鼻涕', '眼睛肿'
]

function appendTag(tag) {
  const current = symptomText.value.trim()
  if (current.includes(tag)) return
  symptomText.value = current ? `${current}，${tag}` : tag
}

function runSymptomAnalysis() {
  if (!symptomText.value.trim()) return
  analyzing.value = true
  symptomError.value = ''
  analysis.value = null
  analyzeSymptom({ symptomText: symptomText.value.trim() })
    .then((res) => {
      // http 拦截器已解包 ApiResponse；兼容未解包场景
      analysis.value = res?.data?.triageLevel ? res.data : (res || null)
    })
    .catch((err) => {
      symptomError.value = err?.response?.data?.message || '分析失败，请稍后重试'
    })
    .finally(() => {
      analyzing.value = false
    })
}

function triageLabel(level) {
  if (level === 'EMERGENCY') return '立即就医 · 紧急'
  if (level === 'URGENT') return '尽快就医'
  return '可先观察，必要时门诊'
}

function goProfile() {
  router.push('/profile')
}

onMounted(() => {
  // 保留路由 query 直达页签；不需要额外请求
})
</script>

<style scoped>
.scan__title {
  font-family: var(--f-display);
  font-size: var(--t-h1);
  font-weight: 700;
  line-height: 1.25;
  margin: 0 0 18px;
}
.scan__title em {
  color: var(--red);
  font-style: normal;
}
.scan__card {
  margin-bottom: 18px;
  padding: 22px 24px;
}
.scan__lead {
  color: var(--ink-2);
  margin: 0 0 16px;
}
.scan__upload {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 34px 16px;
  border: 2px dashed var(--line-2);
  border-radius: 10px;
  background: var(--paper-2);
  cursor: pointer;
  transition: border-color var(--dur-fast) var(--ease), background var(--dur-fast) var(--ease);
}
.scan__upload:hover {
  border-color: var(--red);
  background: var(--red-wash);
}
.scan__upload.is-busy {
  opacity: 0.7;
  cursor: progress;
}
.scan__file {
  position: absolute;
  width: 1px;
  height: 1px;
  opacity: 0;
  overflow: hidden;
}
.scan__upload-icon {
  font-size: calc(28px * var(--fs-scale));
}
.scan__upload-text {
  font-size: calc(16px * var(--fs-scale));
  font-weight: 600;
}
.scan__upload-hint {
  font-size: calc(12px * var(--fs-scale));
  color: var(--ink-3);
  text-align: center;
}
.scan__error {
  margin: 14px 0 0;
  padding: 10px 14px;
  border-left: 3px solid var(--red);
  background: var(--red-wash);
  color: var(--red-deep);
  border-radius: 4px;
}
.scan__warn {
  margin: 0 0 14px;
  padding: 10px 14px;
  border-left: 3px solid var(--amber);
  background: var(--amber-wash);
  color: var(--ink-2);
  border-radius: 4px;
}
.scan__hint {
  margin: 14px 0 0;
  color: var(--ink-3);
  font-size: calc(12.5px * var(--fs-scale));
}
.scan__step-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}
.scan__step-head h2 {
  margin: 0;
  font-size: var(--t-h2);
  font-family: var(--f-display);
}
.scan__candidates {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.scan-cand {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 14px;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: var(--card);
}
.scan-cand__img {
  width: 80px;
  height: 80px;
  object-fit: cover;
  border-radius: 6px;
  flex-shrink: 0;
  background: var(--paper-2);
}
.scan-cand__img--empty {
  display: grid;
  place-items: center;
  color: var(--ink-3);
  font-size: calc(12px * var(--fs-scale));
}
.scan-cand__body {
  flex: 1;
  min-width: 0;
}
.scan-cand__name {
  margin: 0 0 4px;
  font-weight: 700;
  font-size: calc(16px * var(--fs-scale));
}
.scan-cand__meta,
.scan-cand__hit {
  margin: 0;
  color: var(--ink-3);
  font-size: calc(12px * var(--fs-scale));
}
.scan-cand__acts {
  display: flex;
  flex-direction: column;
  gap: 8px;
  flex-shrink: 0;
}
.scan__ocr {
  margin-top: 14px;
  font-size: calc(12.5px * var(--fs-scale));
}
.scan__ocr summary {
  cursor: pointer;
  color: var(--ink-3);
}
.scan__ocr pre {
  margin: 8px 0 0;
  padding: 10px 12px;
  background: var(--paper-2);
  border-radius: 6px;
  white-space: pre-wrap;
  word-break: break-all;
  font-family: var(--f-mono);
  max-height: 180px;
  overflow: auto;
}
.scan__label {
  display: block;
  margin-bottom: 8px;
  font-weight: 600;
}
.scan__textarea {
  width: 100%;
  padding: 12px 14px;
  border: 1px solid var(--line-2);
  border-radius: 8px;
  background: var(--card);
  font-family: var(--f-sans);
  font-size: calc(15px * var(--fs-scale));
  color: var(--ink);
  resize: vertical;
}
.scan__textarea:focus {
  outline: 2px solid var(--red);
  outline-offset: 1px;
}
.scan__quick {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 12px 0;
}
.scan__tag {
  padding: 6px 14px;
  border: 1px solid var(--line-2);
  border-radius: 999px;
  background: var(--card);
  color: var(--ink-2);
  font-size: calc(13px * var(--fs-scale));
  cursor: pointer;
  transition: all var(--dur-fast) var(--ease);
}
.scan__tag:hover:not(:disabled) {
  border-color: var(--red);
  color: var(--red-deep);
  background: var(--red-wash);
}
.scan__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.scan__count {
  color: var(--ink-3);
  font-size: calc(12px * var(--fs-scale));
}
.triage {
  margin-bottom: 16px;
  padding: 18px 22px;
  border-radius: 10px;
  border-left: 5px solid var(--unknown);
  background: var(--unknown-wash);
}
.triage--emergency {
  border-left-color: var(--red);
  background: var(--red-wash);
}
.triage--urgent {
  border-left-color: var(--amber);
  background: var(--amber-wash);
}
.triage--routine {
  border-left-color: var(--safe);
  background: var(--paper-2);
}
.triage__level {
  margin: 0 0 4px;
  font-size: var(--t-h2);
  font-family: var(--f-display);
  font-weight: 700;
}
.triage--emergency .triage__level {
  color: var(--red-deep);
}
.triage__reason {
  margin: 0 0 4px;
  color: var(--ink-2);
}
.triage__urgency {
  margin: 0;
  font-weight: 600;
}
.scan__sub {
  margin: 0 0 10px;
  font-size: calc(17px * var(--fs-scale));
  font-family: var(--f-display);
}
.scan__sub--sm {
  margin-top: 16px;
  font-size: calc(14px * var(--fs-scale));
  color: var(--ink-2);
}
.scan__list {
  margin: 0;
  padding-left: 20px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.scan__list--red li {
  color: var(--red-deep);
  font-weight: 600;
}
.scan__list--muted li {
  color: var(--ink-3);
}
.scan__conf {
  margin-left: 8px;
  color: var(--ink-3);
  font-size: calc(12px * var(--fs-scale));
}
.scan__basis {
  display: block;
  color: var(--ink-3);
  font-size: calc(12.5px * var(--fs-scale));
}
.scan__disclaimer {
  margin: 16px 0 0;
  padding-top: 12px;
  border-top: 1px dashed var(--line);
  color: var(--ink-3);
  font-size: calc(12.5px * var(--fs-scale));
}
.scan__actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}
@media (max-width: 640px) {
  .scan-cand {
    flex-wrap: wrap;
  }
  .scan-cand__acts {
    flex-direction: row;
    width: 100%;
  }
}
</style>
