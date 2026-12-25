<template>
  <Teleport to="body">
    <template v-if="modelValue">
      <div class="drawer-mask" @click.self="close"></div>
      <aside
        class="allergen-drawer"
        role="dialog"
        aria-modal="true"
        aria-labelledby="allergenTitle"
        @keydown.esc="close"
      >
        <header class="allergen-drawer__head">
          <div>
            <p class="allergen-drawer__eyebrow mono">档案过敏原</p>
            <h2 id="allergenTitle">{{ record ? '编辑过敏记录' : '添加过敏记录' }}</h2>
            <p class="tiny" style="margin-top: 6px">
              选标准标签才能自动比对；自定义项只会被记录，不参与匹配。
            </p>
          </div>
          <button class="icon-btn" type="button" aria-label="关闭" @click="close">
            <AppIcon name="close" :w="16" :h="16" />
          </button>
        </header>

        <div class="allergen-drawer__body">
          <section class="form-section">
            <div class="sec-head">
              <div class="sec-head__left">
                <span class="sec-head__no">01 /</span>
                <h3 class="sec-head__title">选择过敏原</h3>
              </div>
            </div>

            <div class="search-line">
              <AppIcon name="search-sm" :w="16" :h="16" />
              <input
                v-model.trim="keyword"
                type="search"
                placeholder="搜索过敏原，如 青霉素 / 磺胺 / 乳糖"
                autocomplete="off"
                @input="onSearch"
              />
              <button
                v-if="keyword"
                class="search-line__clear"
                type="button"
                aria-label="清空关键词"
                @click="clearKeyword"
              >
                ×
              </button>
            </div>

            <div class="allergen-list">
              <div v-if="loadingAllergens" class="tiny">正在读取过敏原库…</div>
              <template v-else>
                <template v-for="group in groupedAllergens" :key="group.code">
                  <p class="allergen-group mono">{{ group.label }}</p>
                  <button
                    v-for="item in group.items"
                    :key="item.allergenId"
                    class="allergen-opt"
                    :class="{ 'is-selected': selectedId === item.allergenId }"
                    type="button"
                    @click="selectAllergen(item)"
                  >
                    <span class="allergen-opt__main">
                      <strong>{{ item.standardName }}</strong>
                      <small>{{ item.description || item.categoryCode || '标准过敏原' }}</small>
                    </span>
                    <span v-if="selectedId === item.allergenId" class="allergen-opt__mark mono">已选</span>
                  </button>
                </template>
                <p v-if="!groupedAllergens.length" class="tiny" style="padding: 12px 0">
                  没有匹配的过敏原，可换个关键词；知识库未收录的请先记录在纸质病历并咨询医生。
                </p>
              </template>
            </div>
          </section>

          <section class="form-section">
            <div class="sec-head">
              <div class="sec-head__left">
                <span class="sec-head__no">02 /</span>
                <h3 class="sec-head__title">反应与严重程度</h3>
              </div>
            </div>

            <p class="field__label" style="margin-top: 14px">反应表现（可多选）</p>
            <div class="chip-row">
              <button
                v-for="chip in reactionOptions"
                :key="chip"
                class="chip"
                :class="{ 'is-on': reactions.includes(chip) }"
                type="button"
                :aria-pressed="reactions.includes(chip)"
                @click="toggleReaction(chip)"
              >
                {{ chip }}
              </button>
            </div>

            <p class="field__label" style="margin-top: 18px">严重程度（决定风险分级）</p>
            <div class="sev-pick">
              <button
                v-for="option in severityOptions"
                :key="option.value"
                class="sev-pick__opt"
                :class="[option.tone, { 'is-active': severity === option.value }]"
                type="button"
                :aria-pressed="severity === option.value"
                @click="severity = option.value"
              >
                <span class="sev-pick__label">{{ option.label }}</span>
                <span class="sev-pick__desc mono">{{ option.desc }}</span>
              </button>
            </div>

            <div class="note note--high" style="margin-top: 14px">
              <AppIcon name="warn-triangle-red" :w="15" :h="15" />
              <p>
                标记「重度」后，命中该类过敏原的结论会提升为最高级。如果曾出现休克，请在上方勾选「休克」，结果页会附带急救提示。
              </p>
            </div>

            <div class="switch-row">
              <span>
                记录状态（医生确认情况）
                <small>已确认 / 疑似仍参与筛查，疑似会注明可信度；标记「已排除」的记录仅保留在档案中，不参与比对。</small>
              </span>
              <select
                id="allergyStatus"
                v-model="recordStatus"
                class="input"
                aria-label="过敏记录状态"
                style="max-width: 168px"
              >
                <option value="CONFIRMED">医生已确认</option>
                <option value="SUSPECTED">疑似（未确认）</option>
                <option value="RULED_OUT">已排除</option>
              </select>
            </div>

            <div class="field" style="margin-top: 14px">
              <label class="field__label" for="allergyDate">发生时间（可选）</label>
              <input id="allergyDate" v-model="confirmedDate" class="input" type="date" />
            </div>

            <div class="field" style="margin-top: 14px">
              <label class="field__label" for="allergySource">记录来源</label>
              <select id="allergySource" v-model="sourceType" class="input">
                <option value="SELF_REPORTED">本人自述</option>
                <option value="CLINICAL_RECORD">临床记录</option>
                <option value="OTHER">其他</option>
              </select>
            </div>
          </section>
        </div>

        <footer class="allergen-drawer__foot">
          <p class="tiny">保存后仍可在「我的档案」中随时修改或删除</p>
          <div class="foot-actions">
            <button class="btn btn--ghost btn--sm" type="button" @click="close">取消</button>
            <button class="btn btn--primary btn--sm" type="button" :disabled="saving" @click="save">
              {{ saving ? '保存中…' : '保存这条记录' }}
            </button>
          </div>
        </footer>
      </aside>
    </template>
  </Teleport>
</template>

<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import AppIcon from './AppIcon.vue'
import { addAllergy, listAllergens, updateAllergy } from '../api'
import { debounce } from '../utils/debounce'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  profileId: { type: Number, default: null },
  record: { type: Object, default: null }
})
const emit = defineEmits(['update:modelValue', 'saved'])

const reactionOptions = ['皮疹', '荨麻疹', '呼吸困难', '喉头水肿', '恶心呕吐', '腹泻', '休克']
const severityOptions = [
  { value: 'LOW', label: '轻度', desc: '局部皮疹 / 瘙痒', tone: 'tone-low' },
  { value: 'MEDIUM', label: '中度', desc: '需处理，可缓解', tone: 'tone-medium' },
  { value: 'HIGH', label: '重度', desc: '休克 / 喉头水肿', tone: 'tone-high' },
  { value: 'UNKNOWN', label: '未确定', desc: '程度不详', tone: 'tone-unknown' }
]

const keyword = ref('')
const allergens = ref([])
const loadingAllergens = ref(false)
const selectedId = ref(null)
const selectedName = ref('')
const reactions = ref([])
const severity = ref('MEDIUM')
const recordStatus = ref('SUSPECTED')
const confirmedDate = ref('')
const sourceType = ref('SELF_REPORTED')
const saving = ref(false)

const CATEGORY_LABEL = {
  DRUG: '药物过敏原',
  FOOD: '食物过敏原',
  ENVIRONMENT: '环境过敏原',
  OTHER: '其他过敏原'
}

const groupedAllergens = computed(() => {
  const map = new Map()
  for (const item of allergens.value) {
    const code = item.categoryCode || 'OTHER'
    if (!map.has(code)) {
      map.set(code, { code, label: CATEGORY_LABEL[code] || item.categoryCode || '其他过敏原', items: [] })
    }
    map.get(code).items.push(item)
  }
  return [...map.values()]
})

async function loadAllergens() {
  loadingAllergens.value = true
  try {
    allergens.value = (await listAllergens(keyword.value)) || []
  } finally {
    loadingAllergens.value = false
  }
}

const debouncedSearch = debounce(loadAllergens, 300)

function onSearch() {
  debouncedSearch()
}

function clearKeyword() {
  keyword.value = ''
  debouncedSearch.cancel()
  loadAllergens()
}

function selectAllergen(item) {
  selectedId.value = item.allergenId
  selectedName.value = item.standardName
}

function toggleReaction(chip) {
  reactions.value = reactions.value.includes(chip)
    ? reactions.value.filter((item) => item !== chip)
    : [...reactions.value, chip]
}

function reset() {
  const record = props.record
  keyword.value = ''
  debouncedSearch.cancel()
  selectedId.value = record?.allergenId || null
  selectedName.value = record?.allergenName || ''
  reactions.value = record?.reactionDesc
    ? String(record.reactionDesc).split(/[、,，/]/).map((item) => item.trim()).filter(Boolean)
    : []
  severity.value = record?.severityCode || 'MEDIUM'
  recordStatus.value = record?.recordStatus || 'SUSPECTED'
  confirmedDate.value = record?.confirmedDate || ''
  sourceType.value = record?.sourceType || 'SELF_REPORTED'
  loadAllergens()
}

function onKeydown(event) {
  if (event.key === 'Escape') close()
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      reset()
      document.addEventListener('keydown', onKeydown)
    } else {
      document.removeEventListener('keydown', onKeydown)
    }
  }
)

onBeforeUnmount(() => {
  document.removeEventListener('keydown', onKeydown)
  debouncedSearch.cancel()
})

function close() {
  emit('update:modelValue', false)
}

async function save() {
  if (!props.profileId) {
    ElMessage.warning('请先选择档案')
    return
  }
  if (!selectedId.value) {
    ElMessage.warning('请选择一条标准过敏原')
    return
  }
  if (!reactions.value.length && severity.value !== 'UNKNOWN') {
    ElMessage.warning('请至少选择一种反应表现，或把严重程度设为未确定')
    return
  }

  const payload = {
    allergenId: selectedId.value,
    reactionDesc: reactions.value.join('、') || null,
    severityCode: severity.value,
    recordStatus: recordStatus.value,
    sourceType: sourceType.value,
    confirmedDate: confirmedDate.value || null,
    note: null
  }

  saving.value = true
  try {
    if (props.record) {
      await updateAllergy(props.profileId, props.record.profileAllergyId, payload)
      ElMessage.success('已更新这条过敏记录')
    } else {
      await addAllergy(props.profileId, payload)
      ElMessage.success('已保存这条过敏记录')
    }
    emit('saved')
    close()
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.allergen-drawer {
  position: fixed;
  top: 0;
  right: 0;
  bottom: 0;
  z-index: 121;
  display: flex;
  flex-direction: column;
  width: 480px;
  max-width: 94vw;
  background: var(--surface);
  border-left: 1px solid var(--ink);
  box-shadow: var(--shadow-overlay);
  animation: allergenIn var(--dur-base) var(--ease);
}

@keyframes allergenIn {
  from {
    transform: translateX(26px);
    opacity: 0;
  }
  to {
    transform: translateX(0);
    opacity: 1;
  }
}

.allergen-drawer__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding: 22px 24px 16px;
  border-bottom: 1px solid var(--rule-ink);
}

.allergen-drawer__eyebrow {
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.14em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.allergen-drawer__head h2 {
  margin-top: 6px;
  font-size: calc(1.375rem * var(--fs-scale));
}

.allergen-drawer__body {
  flex: 1;
  overflow-y: auto;
  padding: 4px 24px 28px;
}

.form-section {
  padding-top: 20px;
}

.form-section .sec-head__title {
  font-size: calc(1.0625rem * var(--fs-scale));
}

.search-line {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 14px;
  padding: 0 12px;
  height: 44px;
  border: 1px solid var(--rule-strong);
  border-radius: var(--radius-2);
  background: var(--surface);
  color: var(--ink-3);
}

.search-line:focus-within {
  border-color: var(--interactive);
  box-shadow: 0 0 0 4px rgba(20, 155, 139, 0.1);
}

.search-line input {
  flex: 1;
  min-width: 0;
  height: 100%;
  border: 0;
  background: none;
  color: var(--ink);
  font: inherit;
  font-size: calc(0.875rem * var(--fs-scale));
  outline: none;
}

.search-line input::placeholder {
  color: var(--ink-4);
}

.search-line__clear {
  width: 28px;
  height: 28px;
  border: 0;
  border-radius: 50%;
  background: var(--paper-deep);
  color: var(--ink-3);
  cursor: pointer;
  font-size: calc(16px * var(--fs-scale));
  line-height: 1;
}

.allergen-list {
  margin-top: 12px;
  max-height: 260px;
  overflow-y: auto;
  border: 1px solid var(--rule);
  border-radius: var(--radius-2);
  background: var(--surface);
}

.allergen-group {
  position: sticky;
  top: 0;
  z-index: 1;
  padding: 7px 12px;
  border-bottom: 1px solid var(--rule);
  background: var(--paper-deep);
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.12em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.allergen-opt {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  width: 100%;
  padding: 10px 12px;
  border: 0;
  border-bottom: 1px solid var(--rule);
  background: none;
  text-align: left;
  cursor: pointer;
}

.allergen-opt:hover {
  background: var(--paper);
}

.allergen-opt.is-selected {
  background: var(--brand-soft);
  box-shadow: inset 3px 0 0 var(--brand);
}

.allergen-opt__main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.allergen-opt__main strong {
  font-size: calc(0.875rem * var(--fs-scale));
  font-weight: 500;
  color: var(--ink);
}

.allergen-opt__main small {
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.allergen-opt__mark {
  flex: none;
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.08em;
  color: var(--brand);
}

.chip-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 8px;
}

.chip {
  height: 32px;
  padding: 0 12px;
  border: 1px solid var(--rule-strong);
  border-radius: var(--radius-2);
  background: var(--surface);
  color: var(--ink-2);
  font-size: calc(0.75rem * var(--fs-scale));
  cursor: pointer;
}

.chip:hover {
  border-color: var(--ink);
}

.chip.is-on {
  background: var(--brand);
  border-color: var(--brand);
  color: var(--surface);
}

.sev-pick {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
  margin-top: 8px;
}

.sev-pick__opt {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  padding: 9px 10px;
  border: 1px solid var(--rule-strong);
  border-radius: var(--radius-2);
  background: var(--surface);
  text-align: left;
  cursor: pointer;
}

.sev-pick__label {
  font-size: calc(0.8125rem * var(--fs-scale));
  font-weight: 500;
  color: var(--ink);
}

.sev-pick__desc {
  font-size: calc(9.5px * var(--fs-scale));
  color: var(--ink-3);
  line-height: 1.4;
}

.tone-low {
  --pick-color: var(--risk-low);
}

.tone-medium {
  --pick-color: var(--risk-medium);
}

.tone-high {
  --pick-color: var(--risk-high);
}

.tone-unknown {
  --pick-color: var(--risk-unknown);
}

.sev-pick__opt.is-active {
  border-color: var(--pick-color);
  box-shadow: inset 0 -3px 0 var(--pick-color);
  background: var(--paper);
}

.sev-pick__opt.is-active .sev-pick__label {
  color: var(--pick-color);
}

.switch-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-top: 18px;
  padding: 12px 0;
  border-top: 1px solid var(--rule);
}

.switch-row > span {
  font-size: calc(0.8125rem * var(--fs-scale));
  color: var(--ink-2);
}

.switch-row small {
  display: block;
  margin-top: 2px;
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-3);
}

.allergen-drawer__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 24px calc(14px + env(safe-area-inset-bottom));
  border-top: 1px solid var(--ink);
  background: var(--surface);
}

.foot-actions {
  display: flex;
  gap: 10px;
}

@media (max-width: 520px) {
  .allergen-drawer__body {
    padding: 4px 16px 22px;
  }

  .allergen-drawer__head,
  .allergen-drawer__foot {
    padding-left: 16px;
    padding-right: 16px;
  }

  .sev-pick {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .allergen-drawer__foot {
    flex-direction: column;
    align-items: stretch;
  }

  .foot-actions .btn {
    flex: 1;
  }
}
</style>
