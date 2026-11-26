<template>
  <div v-loading="loading">
    <div class="section-head">
      <div>
        <h2 class="page-title">{{ profile.profileName || '档案详情' }}</h2>
        <p class="page-desc">
          {{ RELATION_LABEL[profile.relationToOwner] || profile.relationToOwner }}
          <el-tag v-if="profile.permission && profile.permission !== 'OWNER'" type="info" size="small" style="margin-left: 8px">
            只读共享
          </el-tag>
        </p>
      </div>
      <div style="display: flex; gap: 8px">
        <el-button @click="$router.push('/profiles')">返回列表</el-button>
        <el-button type="primary" @click="goScreen">用该档案筛查</el-button>
        <el-button v-if="isOwner" @click="openEdit">编辑档案</el-button>
      </div>
    </div>

    <div class="section-card">
      <div class="detail-grid">
        <div class="detail-item"><div class="label">档案编号</div><div class="value">#{{ profile.profileId }}</div></div>
        <div class="detail-item">
          <div class="label">默认档案</div>
          <div class="value">{{ profile.isDefault === 1 ? '是' : '否' }}</div>
        </div>
        <div class="detail-item"><div class="label">备注</div><div class="value">{{ profile.remark || '—' }}</div></div>
        <div class="detail-item"><div class="label">过敏记录</div><div class="value">{{ allergies.length }} 条</div></div>
      </div>
    </div>

    <div class="section-card">
      <div class="section-head">
        <h3>过敏记录</h3>
        <el-button v-if="canEdit" type="primary" plain :icon="Plus" @click="openAllergyCreate">新增过敏记录</el-button>
      </div>

      <el-table v-if="allergies.length" :data="allergies" border style="width: 100%">
        <el-table-column prop="allergenName" label="过敏原" min-width="130" />
        <el-table-column prop="reactionDesc" label="反应描述" min-width="180" show-overflow-tooltip />
        <el-table-column label="严重程度" width="100">
          <template #default="{ row }">
            <el-tag :type="severityTag(row.severityCode)" size="small">
              {{ SEVERITY_LABEL[row.severityCode] || row.severityCode }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">{{ RECORD_STATUS_LABEL[row.recordStatus] || row.recordStatus }}</template>
        </el-table-column>
        <el-table-column label="来源" width="110">
          <template #default="{ row }">{{ SOURCE_TYPE_LABEL[row.sourceType] || row.sourceType }}</template>
        </el-table-column>
        <el-table-column prop="confirmedDate" label="确认日期" width="120" />
        <el-table-column v-if="canEdit" label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button text type="primary" @click="openAllergyEdit(row)">编辑</el-button>
            <el-button text type="danger" @click="confirmDeleteAllergy(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-else description="暂无过敏记录，建议录入以提升筛查准确度" :image-size="90" />
    </div>

    <div class="disclaimer">
      过敏记录仅用于规则匹配参考；如记录有误请及时更新，并咨询医生或药师。
    </div>

    <el-dialog v-model="editVisible" title="编辑档案" width="440px">
      <el-form ref="profileFormRef" :model="profileForm" :rules="profileRules" label-width="90px">
        <el-form-item label="档案名称" prop="profileName">
          <el-input v-model="profileForm.profileName" maxlength="50" />
        </el-form-item>
        <el-form-item label="与本人关系" prop="relationToOwner">
          <el-select v-model="profileForm.relationToOwner" style="width: 100%">
            <el-option v-for="(label, value) in RELATION_LABEL" :key="value" :label="label" :value="value" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="profileForm.remark" maxlength="255" />
        </el-form-item>
        <el-form-item label="设为默认">
          <el-switch v-model="profileForm.isDefault" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitProfile">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="allergyVisible" :title="allergyForm.profileAllergyId ? '编辑过敏记录' : '新增过敏记录'" width="520px">
      <el-form ref="allergyFormRef" :model="allergyForm" :rules="allergyRules" label-width="100px">
        <el-form-item label="过敏原" prop="allergenId">
          <el-select v-model="allergyForm.allergenId" filterable placeholder="选择过敏原" style="width: 100%">
            <el-option v-for="item in allergens" :key="item.allergenId" :label="item.standardName" :value="item.allergenId" />
          </el-select>
        </el-form-item>
        <el-form-item label="反应描述">
          <el-input v-model="allergyForm.reactionDesc" type="textarea" :rows="2" maxlength="500" />
        </el-form-item>
        <el-form-item label="严重程度" prop="severityCode">
          <el-select v-model="allergyForm.severityCode" style="width: 100%">
            <el-option v-for="(label, value) in SEVERITY_LABEL" :key="value" :label="label" :value="value" />
          </el-select>
        </el-form-item>
        <el-form-item label="记录状态" prop="recordStatus">
          <el-select v-model="allergyForm.recordStatus" style="width: 100%">
            <el-option v-for="(label, value) in RECORD_STATUS_LABEL" :key="value" :label="label" :value="value" />
          </el-select>
        </el-form-item>
        <el-form-item label="来源" prop="sourceType">
          <el-select v-model="allergyForm.sourceType" style="width: 100%">
            <el-option v-for="(label, value) in SOURCE_TYPE_LABEL" :key="value" :label="label" :value="value" />
          </el-select>
        </el-form-item>
        <el-form-item label="确认日期">
          <el-date-picker v-model="allergyForm.confirmedDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="补充说明">
          <el-input v-model="allergyForm.note" maxlength="500" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="allergyVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitAllergy">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  addAllergy,
  deleteAllergy,
  getProfile,
  listAllergens,
  listAllergies,
  updateAllergy,
  updateProfile
} from '../api'
import {
  RECORD_STATUS_LABEL,
  RELATION_LABEL,
  SEVERITY_LABEL,
  SOURCE_TYPE_LABEL
} from '../utils/format'

const route = useRoute()
const router = useRouter()
const profileId = Number(route.params.id)

const loading = ref(false)
const saving = ref(false)
const profile = ref({})
const allergies = ref([])
const allergens = ref([])

const isOwner = computed(() => profile.value.permission === 'OWNER')
const canEdit = computed(() => profile.value.permission === 'OWNER' || profile.value.permission === 'EDIT')

const editVisible = ref(false)
const profileFormRef = ref()
const profileForm = reactive({ profileName: '', relationToOwner: 'SELF', remark: '', isDefault: 0 })
const profileRules = {
  profileName: [{ required: true, message: '请输入档案名称', trigger: 'blur' }],
  relationToOwner: [{ required: true, message: '请选择关系', trigger: 'change' }]
}

const allergyVisible = ref(false)
const allergyFormRef = ref()
const allergyForm = reactive({
  profileAllergyId: null,
  allergenId: null,
  reactionDesc: '',
  severityCode: 'MEDIUM',
  recordStatus: 'CONFIRMED',
  sourceType: 'SELF_REPORTED',
  confirmedDate: '',
  note: ''
})
const allergyRules = {
  allergenId: [{ required: true, message: '请选择过敏原', trigger: 'change' }],
  severityCode: [{ required: true, message: '请选择严重程度', trigger: 'change' }],
  recordStatus: [{ required: true, message: '请选择记录状态', trigger: 'change' }],
  sourceType: [{ required: true, message: '请选择来源', trigger: 'change' }]
}

function severityTag(code) {
  return code === 'HIGH' ? 'danger' : code === 'MEDIUM' ? 'warning' : code === 'LOW' ? 'success' : 'info'
}

async function load() {
  loading.value = true
  try {
    [profile.value, allergies.value] = await Promise.all([
      getProfile(profileId),
      listAllergies(profileId)
    ])
  } finally {
    loading.value = false
  }
}

function goScreen() {
  router.push({ path: '/screen', query: { profileId } })
}

function openEdit() {
  profileForm.profileName = profile.value.profileName
  profileForm.relationToOwner = profile.value.relationToOwner
  profileForm.remark = profile.value.remark || ''
  profileForm.isDefault = profile.value.isDefault || 0
  editVisible.value = true
}

async function submitProfile() {
  await profileFormRef.value.validate()
  saving.value = true
  try {
    await updateProfile(profileId, { ...profileForm })
    ElMessage.success('档案已更新')
    editVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function openAllergyCreate() {
  Object.assign(allergyForm, {
    profileAllergyId: null,
    allergenId: null,
    reactionDesc: '',
    severityCode: 'MEDIUM',
    recordStatus: 'CONFIRMED',
    sourceType: 'SELF_REPORTED',
    confirmedDate: '',
    note: ''
  })
  if (!allergens.value.length) {
    allergens.value = await listAllergens()
  }
  allergyVisible.value = true
}

async function openAllergyEdit(row) {
  Object.assign(allergyForm, {
    profileAllergyId: row.profileAllergyId,
    allergenId: row.allergenId,
    reactionDesc: row.reactionDesc || '',
    severityCode: row.severityCode,
    recordStatus: row.recordStatus,
    sourceType: row.sourceType,
    confirmedDate: row.confirmedDate || '',
    note: row.note || ''
  })
  if (!allergens.value.length) {
    allergens.value = await listAllergens()
  }
  allergyVisible.value = true
}

async function submitAllergy() {
  await allergyFormRef.value.validate()
  saving.value = true
  try {
    const payload = {
      allergenId: allergyForm.allergenId,
      reactionDesc: allergyForm.reactionDesc || null,
      severityCode: allergyForm.severityCode,
      recordStatus: allergyForm.recordStatus,
      sourceType: allergyForm.sourceType,
      confirmedDate: allergyForm.confirmedDate || null,
      note: allergyForm.note || null
    }
    if (allergyForm.profileAllergyId) {
      await updateAllergy(profileId, allergyForm.profileAllergyId, payload)
    } else {
      await addAllergy(profileId, payload)
    }
    ElMessage.success('过敏记录已保存')
    allergyVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function confirmDeleteAllergy(row) {
  try {
    await ElMessageBox.confirm(`确定删除「${row.allergenName}」过敏记录吗？`, '删除确认', { type: 'warning' })
    await deleteAllergy(profileId, row.profileAllergyId)
    ElMessage.success('已删除')
    await load()
  } catch {
    /* 取消 */
  }
}

onMounted(load)
</script>
