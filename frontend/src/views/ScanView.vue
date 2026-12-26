<template>
  <div class="page scan">
    <h1 class="scan__title">拍下药盒，<em>认对药名</em>再比对你的过敏原</h1>

    <!-- 第一步：选图 -->
    <section v-if="step === 'pick'" class="sheet scan__card">
      <p class="scan__lead">对准药品包装正面拍照或选择图片，系统识别药名后由你确认，再查看药品信息或按档案比对。</p>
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
        识别结果只是候选，<b>必须由你确认药名</b>后才会进行过敏原比对或症状分析；没有识别到你手里的药时可直接手动搜索。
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
          <div class="scan-cand__row">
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
              <button
                class="btn btn--ghost btn--sm"
                type="button"
                :aria-expanded="symptomFor && symptomFor.drugId === item.drugId"
                @click="openSymptom(item)"
              >
                服后不舒服？描述症状
              </button>
            </div>
          </div>

          <!-- DEC-106：吃了这个药之后出现症状 → 自动拼提示词交给 AI 助手（由助手按需追问后分析） -->
          <div v-if="symptomFor && symptomFor.drugId === item.drugId" class="symptom-panel">
            <label class="symptom-panel__label" for="scan-symptom">
              服用了「{{ item.genericName }}」之后，出现了什么症状？
            </label>
            <textarea
              id="scan-symptom"
              v-model="symptomText"
              class="symptom-panel__input"
              rows="3"
              maxlength="300"
              placeholder="例如：吃完半小时后脸上起红豆，有点痒"
            ></textarea>
            <div class="symptom-panel__tags" role="group" aria-label="常用症状快捷填入">
              <button
                v-for="tag in symptomTags"
                :key="tag"
                class="scan__tag"
                type="button"
                @click="appendSymptomTag(tag)"
              >
                {{ tag }}
              </button>
            </div>
            <p class="symptom-panel__preview">
              <span class="mono">将发给 AI 助手：</span>{{ previewPrompt(item) }}
            </p>
            <div class="symptom-panel__row">
              <button
                class="btn btn--primary btn--sm"
                type="button"
                :disabled="!symptomText.trim()"
                @click="askAssistant(item)"
              >
                交给 AI 助手分析 →
              </button>
              <button class="link-quiet" type="button" @click="closeSymptom">收起</button>
            </div>
            <p class="scan__hint">
              AI 助手可能先问 1–2 轮选择题（每题都可选「不知道 / 说不清」，也能跳过），再结合这个药与你的过敏档案给出分诊与就诊建议；不构成诊断。
            </p>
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
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { recognizeDrug, confirmRecognizedDrug } from '../api'
import { resolveAssetUrl } from '../utils/assets'
import { composeDrugSymptomPrompt, saveAssistantDraft } from '../utils/symptomPrompt'

const router = useRouter()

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
  closeSymptom()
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
  closeSymptom()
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

// ---------- DEC-106：服后症状描述 → 交给 AI 助手 ----------
const symptomFor = ref(null)
const symptomText = ref('')
const symptomTags = ['皮疹 / 红点', '瘙痒', '嘴唇或眼皮肿', '呼吸不畅', '腹痛呕吐', '头晕', '发热']

function openSymptom(item) {
  if (symptomFor.value && symptomFor.value.drugId === item.drugId) {
    closeSymptom()
    return
  }
  symptomFor.value = item
  symptomText.value = ''
}

function closeSymptom() {
  symptomFor.value = null
  symptomText.value = ''
}

function appendSymptomTag(tag) {
  const current = symptomText.value.trim()
  if (current.includes(tag)) return
  symptomText.value = current ? `${current}，${tag}` : tag
}

function previewPrompt(item) {
  return symptomText.value.trim()
    ? composeDrugSymptomPrompt(item, symptomText.value)
    : `我服用了「${item?.genericName || '…'}」之后，出现了：…`
}

async function askAssistant(item) {
  const text = composeDrugSymptomPrompt(item, symptomText.value)
  if (!symptomText.value.trim()) return
  await confirmDrug(item)
  // 先存到 sessionStorage，助手页加载后取出并自动发送（携带 drugId 作为已知药品上下文）
  saveAssistantDraft({ text, drugId: item.drugId, drugName: item.genericName })
  router.push('/assistant')
}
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
  border: 1px solid var(--line);
  border-radius: 8px;
  background: var(--card);
  padding: 14px;
}
.scan-cand__row {
  display: flex;
  align-items: center;
  gap: 16px;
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

/* DEC-106：服后症状描述面板 */
.symptom-panel {
  margin-top: 14px;
  padding: 14px 16px;
  border: 1px solid var(--line-2);
  border-left: 3px solid var(--red);
  border-radius: 6px;
  background: var(--paper);
}
.symptom-panel__label {
  display: block;
  margin-bottom: 8px;
  font-weight: 600;
}
.symptom-panel__input {
  width: 100%;
  padding: 10px 12px;
  border: 1px solid var(--line-2);
  border-radius: 8px;
  background: var(--card);
  font-family: var(--f-sans);
  font-size: calc(14px * var(--fs-scale));
  color: var(--ink);
  resize: vertical;
}
.symptom-panel__input:focus {
  outline: 2px solid var(--red);
  outline-offset: 1px;
}
.symptom-panel__tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 10px 0;
}
.scan__tag {
  padding: 5px 12px;
  border: 1px solid var(--line-2);
  border-radius: 999px;
  background: var(--card);
  color: var(--ink-2);
  font-size: calc(12.5px * var(--fs-scale));
  cursor: pointer;
  transition: all var(--dur-fast) var(--ease);
}
.scan__tag:hover {
  border-color: var(--red);
  color: var(--red-deep);
  background: var(--red-wash);
}
.symptom-panel__preview {
  margin: 0 0 10px;
  padding: 8px 10px;
  border-radius: 4px;
  background: var(--paper-2);
  color: var(--ink-2);
  font-size: calc(12px * var(--fs-scale));
  word-break: break-all;
}
.symptom-panel__row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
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
@media (max-width: 640px) {
  .scan-cand__row {
    flex-wrap: wrap;
  }
  .scan-cand__acts {
    flex-direction: row;
    flex-wrap: wrap;
    width: 100%;
  }
}
</style>
