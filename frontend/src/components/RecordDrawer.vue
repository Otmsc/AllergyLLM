<template>
  <Teleport to="body">
    <template v-if="modelValue">
      <div class="drawer-mask" @click.self="close"></div>
      <aside
        class="record-drawer"
        role="dialog"
        aria-modal="true"
        aria-labelledby="recordDrawerTitle"
        @keydown.esc="close"
      >
        <header class="record-drawer__head">
          <div>
            <p class="record-drawer__eyebrow mono">{{ isMedication ? '用药记录' : '反应日志' }}</p>
            <h2 id="recordDrawerTitle">{{ title }}</h2>
            <p class="tiny" style="margin-top: 6px">{{ subtitle }}</p>
          </div>
          <button class="icon-btn" type="button" aria-label="关闭" @click="close">
            <AppIcon name="close" :w="16" :h="16" />
          </button>
        </header>

        <div class="record-drawer__body">
          <template v-if="isMedication">
            <div class="field">
              <label class="field__label" for="medDrugName">药品名称 <span class="req">*</span></label>
              <input
                id="medDrugName"
                v-model="medForm.drugName"
                class="input"
                type="text"
                maxlength="150"
                placeholder="如 阿莫西林胶囊，按包装上的名称填写"
                autocomplete="off"
              />
            </div>

            <div class="grid-2">
              <div class="field">
                <label class="field__label" for="medDose">剂量</label>
                <input id="medDose" v-model="medForm.doseDesc" class="input" type="text" maxlength="100" placeholder="如 每次 0.5g" />
              </div>
              <div class="field">
                <label class="field__label" for="medFrequency">频次</label>
                <input id="medFrequency" v-model="medForm.frequencyDesc" class="input" type="text" maxlength="100" placeholder="如 每日三次" />
              </div>
            </div>

            <div class="grid-2">
              <div class="field">
                <label class="field__label" for="medStart">开始日期</label>
                <input id="medStart" v-model="medForm.startDate" class="input" type="date" />
              </div>
              <div class="field">
                <label class="field__label" for="medEnd">结束日期</label>
                <input id="medEnd" v-model="medForm.endDate" class="input" type="date" />
              </div>
            </div>

            <div class="field">
              <label class="field__label" for="medStatus">当前状态</label>
              <select id="medStatus" v-model="medForm.medicationStatus" class="input">
                <option value="CURRENT">正在服用</option>
                <option value="COMPLETED">已按疗程用完</option>
                <option value="STOPPED">已停用</option>
              </select>
            </div>

            <div class="field">
              <label class="field__label" for="medNote">备注</label>
              <textarea id="medNote" v-model="medForm.note" class="input" rows="3" maxlength="500" placeholder="如医生交代的注意事项、服药后的初步感受"></textarea>
            </div>
          </template>

          <template v-else>
            <div class="field">
              <label class="field__label" for="reactionMedication">关联用药记录</label>
              <select id="reactionMedication" v-model="reactionForm.medicationId" class="input" @change="onMedicationChange">
                <option value="">不关联某条用药记录</option>
                <option v-for="item in medications" :key="item.medicationId" :value="String(item.medicationId)">
                  {{ item.drugName }}{{ item.startDate ? `（${item.startDate} 起）` : '' }}
                </option>
              </select>
              <p class="tiny" style="margin-top: 5px">关联后可追溯是哪一次用药出现反应；不关联也可以单独记录。</p>
            </div>

            <div class="field">
              <label class="field__label" for="reactionDrug">药品名称</label>
              <input id="reactionDrug" v-model="reactionForm.drugName" class="input" type="text" maxlength="150" placeholder="如未关联用药记录，请手动填写药品名" />
            </div>

            <div class="field">
              <label class="field__label" for="reactionTime">发生时间</label>
              <input id="reactionTime" v-model="reactionForm.occurredAt" class="input" type="datetime-local" />
            </div>

            <div class="field">
              <label class="field__label" for="reactionSymptom">症状描述 <span class="req">*</span></label>
              <textarea id="reactionSymptom" v-model="reactionForm.symptomDesc" class="input" rows="3" maxlength="1000" placeholder="如服药 30 分钟后出现全身皮疹、瘙痒"></textarea>
            </div>

            <p class="field__label" style="margin-top: 18px">严重程度</p>
            <div class="sev-pick">
              <button
                v-for="option in severityOptions"
                :key="option.value"
                class="sev-pick__opt"
                :class="{ 'is-active': reactionForm.severityCode === option.value }"
                type="button"
                :aria-pressed="reactionForm.severityCode === option.value"
                @click="reactionForm.severityCode = option.value"
              >
                <span class="sev-pick__label">{{ option.label }}</span>
                <span class="sev-pick__desc mono">{{ option.desc }}</span>
              </button>
            </div>

            <div class="field" style="margin-top: 16px">
              <label class="field__label" for="reactionOutcome">后续情况</label>
              <textarea id="reactionOutcome" v-model="reactionForm.outcomeDesc" class="input" rows="2" maxlength="500" placeholder="如停药后缓解、已就医处理"></textarea>
            </div>

            <div class="field">
              <label class="field__label" for="reactionSource">记录来源</label>
              <select id="reactionSource" v-model="reactionForm.reportSource" class="input">
                <option value="USER">本人记录</option>
                <option value="FAMILY">家属记录</option>
                <option value="OTHER">其他来源</option>
              </select>
            </div>

            <div class="field">
              <label class="field__label" for="reactionNote">补充备注</label>
              <textarea id="reactionNote" v-model="reactionForm.note" class="input" rows="2" maxlength="500" placeholder="选填"></textarea>
            </div>

            <div class="note note--medium" style="margin-top: 14px">
              <p>反应日志只用于个人回顾与复诊沟通，不构成诊断。出现呼吸困难、喉头水肿或休克表现时请立即就医或拨打急救电话。</p>
            </div>
          </template>
        </div>

        <footer class="record-drawer__foot">
          <p class="tiny">记录可在本页随时修改或删除</p>
          <div class="foot-actions">
            <button class="btn btn--ghost btn--sm" type="button" @click="close">取消</button>
            <button class="btn btn--primary btn--sm" type="button" :disabled="saving" @click="save">
              {{ saving ? '保存中…' : '保存' }}
            </button>
          </div>
        </footer>
      </aside>
    </template>
  </Teleport>
</template>

<script setup>
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import AppIcon from './AppIcon.vue'
import { createMedication, createReaction, updateMedication, updateReaction } from '../api'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  profileId: { type: Number, default: null },
  mode: { type: String, default: 'medication' },
  record: { type: Object, default: null },
  medications: { type: Array, default: () => [] }
})
const emit = defineEmits(['update:modelValue', 'saved'])

const severityOptions = [
  { value: 'LOW', label: '轻度', desc: '皮疹 / 瘙痒' },
  { value: 'MEDIUM', label: '中度', desc: '需处理可缓解' },
  { value: 'HIGH', label: '重度', desc: '休克 / 喉头水肿' },
  { value: 'UNKNOWN', label: '未确定', desc: '程度不详' }
]

const isMedication = computed(() => props.mode === 'medication')
const title = computed(() => {
  if (isMedication.value) return props.record ? '编辑用药记录' : '新增用药记录'
  return props.record ? '编辑反应日志' : '记录一次反应'
})
const subtitle = computed(() =>
  isMedication.value
    ? '记下这次用了什么药、怎么用的，方便复诊时对照。'
    : '记下用药后的身体反应，形成可追溯的过敏反应日志。'
)

const medForm = reactive({
  drugName: '',
  doseDesc: '',
  frequencyDesc: '',
  startDate: '',
  endDate: '',
  medicationStatus: 'CURRENT',
  note: ''
})

const reactionForm = reactive({
  medicationId: '',
  drugName: '',
  occurredAt: '',
  symptomDesc: '',
  severityCode: 'MEDIUM',
  outcomeDesc: '',
  reportSource: 'USER',
  note: ''
})

const saving = ref(false)

function pad(value) {
  return String(value).padStart(2, '0')
}

function todayStr() {
  const date = new Date()
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

function nowLocal() {
  const date = new Date()
  return `${todayStr()}T${pad(date.getHours())}:${pad(date.getMinutes())}`
}

function trimToNull(value) {
  const text = String(value || '').trim()
  return text ? text : null
}

function onMedicationChange() {
  const selected = props.medications.find(
    (item) => String(item.medicationId) === String(reactionForm.medicationId)
  )
  if (selected) {
    reactionForm.drugName = selected.drugName || ''
  }
}

function reset() {
  const record = props.record
  if (isMedication.value) {
    medForm.drugName = record?.drugName || ''
    medForm.doseDesc = record?.doseDesc || ''
    medForm.frequencyDesc = record?.frequencyDesc || ''
    medForm.startDate = record?.startDate || todayStr()
    medForm.endDate = record?.endDate || ''
    medForm.medicationStatus = record?.medicationStatus || 'CURRENT'
    medForm.note = record?.note || ''
  } else {
    reactionForm.medicationId = record?.medicationId ? String(record.medicationId) : ''
    reactionForm.drugName = record?.drugName || ''
    reactionForm.occurredAt = record?.occurredAt ? String(record.occurredAt).slice(0, 16) : nowLocal()
    reactionForm.symptomDesc = record?.symptomDesc || ''
    reactionForm.severityCode = record?.severityCode || 'MEDIUM'
    reactionForm.outcomeDesc = record?.outcomeDesc || ''
    reactionForm.reportSource = record?.reportSource || 'USER'
    reactionForm.note = record?.note || ''
  }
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
})

function close() {
  emit('update:modelValue', false)
}

async function save() {
  if (!props.profileId) {
    ElMessage.warning('请先选择过敏档案')
    return
  }

  saving.value = true
  try {
    if (isMedication.value) {
      if (!medForm.drugName.trim()) {
        ElMessage.warning('请填写药品名称')
        return
      }
      const payload = {
        drugId: props.record?.drugId ?? null,
        drugName: medForm.drugName.trim(),
        doseDesc: trimToNull(medForm.doseDesc),
        frequencyDesc: trimToNull(medForm.frequencyDesc),
        startDate: medForm.startDate || null,
        endDate: medForm.endDate || null,
        medicationStatus: medForm.medicationStatus,
        note: trimToNull(medForm.note)
      }
      if (props.record) {
        await updateMedication(props.profileId, props.record.medicationId, payload)
        ElMessage.success('已更新用药记录')
      } else {
        await createMedication(props.profileId, payload)
        ElMessage.success('已保存用药记录')
      }
    } else {
      if (!reactionForm.symptomDesc.trim()) {
        ElMessage.warning('请填写症状描述')
        return
      }
      const payload = {
        medicationId: reactionForm.medicationId ? Number(reactionForm.medicationId) : null,
        drugName: trimToNull(reactionForm.drugName),
        occurredAt: reactionForm.occurredAt || null,
        symptomDesc: reactionForm.symptomDesc.trim(),
        severityCode: reactionForm.severityCode,
        outcomeDesc: trimToNull(reactionForm.outcomeDesc),
        reportSource: reactionForm.reportSource,
        note: trimToNull(reactionForm.note)
      }
      if (props.record) {
        await updateReaction(props.profileId, props.record.reactionId, payload)
        ElMessage.success('已更新反应日志')
      } else {
        await createReaction(props.profileId, payload)
        ElMessage.success('已记录这次反应')
      }
    }
    emit('saved')
    close()
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.record-drawer {
  position: fixed;
  top: 0;
  right: 0;
  bottom: 0;
  z-index: 121;
  display: flex;
  flex-direction: column;
  width: 460px;
  max-width: 94vw;
  background: var(--surface);
  border-left: 1px solid var(--ink);
  box-shadow: var(--shadow-overlay);
  animation: recordIn var(--dur-base) var(--ease);
}

@keyframes recordIn {
  from {
    transform: translateX(26px);
    opacity: 0;
  }
  to {
    transform: translateX(0);
    opacity: 1;
  }
}

.record-drawer__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding: 22px 24px 16px;
  border-bottom: 1px solid var(--rule-ink);
}

.record-drawer__eyebrow {
  font-size: 10px;
  letter-spacing: 0.14em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.record-drawer__head h2 {
  margin-top: 6px;
  font-size: 1.375rem;
}

.record-drawer__body {
  flex: 1;
  overflow-y: auto;
  padding: 18px 24px 28px;
}

.record-drawer__body .field + .field,
.record-drawer__body .grid-2 + .field,
.record-drawer__body .field + .grid-2,
.record-drawer__body .grid-2 + .grid-2 {
  margin-top: 14px;
}

.grid-2 {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.req {
  color: var(--risk-high);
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
  font-size: 0.8125rem;
  font-weight: 500;
  color: var(--ink);
}

.sev-pick__desc {
  font-size: 9.5px;
  color: var(--ink-3);
  line-height: 1.4;
}

.sev-pick__opt.is-active {
  border-color: var(--risk-high);
  box-shadow: inset 0 -3px 0 var(--risk-high);
  background: var(--paper);
}

.sev-pick__opt.is-active .sev-pick__label {
  color: var(--risk-high);
}

.record-drawer__foot {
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
  .record-drawer__body {
    padding: 16px 16px 22px;
  }

  .record-drawer__head,
  .record-drawer__foot {
    padding-left: 16px;
    padding-right: 16px;
  }

  .grid-2,
  .sev-pick {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .record-drawer__foot {
    flex-direction: column;
    align-items: stretch;
  }

  .foot-actions .btn {
    flex: 1;
  }
}
</style>
