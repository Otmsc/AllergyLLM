<template>
  <div>
    <div class="section-head">
      <div>
        <h2 class="page-title">健康档案</h2>
        <p class="page-desc">维护本人与家属的健康档案，过敏史是筛查的基础数据。</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreate">新建档案</el-button>
    </div>

    <div v-loading="loading">
      <el-empty v-if="!loading && !profiles.length" description="暂无档案，先创建一个本人档案" />
      <el-row v-else :gutter="16">
        <el-col v-for="profile in profiles" :key="profile.profileId" :xs="24" :sm="12" :md="8" style="margin-bottom: 16px">
          <div class="profile-card" @click="goDetail(profile)">
            <div class="profile-head">
              <span class="avatar">{{ (profile.profileName || '档').slice(0, 1) }}</span>
              <div style="flex: 1">
                <strong>{{ profile.profileName }}</strong>
                <div class="muted" style="font-size: 12px">
                  {{ RELATION_LABEL[profile.relationToOwner] || profile.relationToOwner }}
                </div>
              </div>
              <el-tag v-if="profile.permission !== 'OWNER'" type="info" size="small">只读共享</el-tag>
              <el-tag v-else-if="profile.isDefault === 1" size="small">默认</el-tag>
            </div>
            <p class="muted" style="margin: 0 0 6px; min-height: 22px">{{ profile.remark || '暂无备注' }}</p>
            <div class="profile-actions">
              <el-button text type="primary" @click.stop="goDetail(profile)">查看详情</el-button>
              <el-button
                v-if="profile.permission === 'OWNER'"
                text
                type="danger"
                @click.stop="confirmDisable(profile)"
              >
                停用
              </el-button>
            </div>
          </div>
        </el-col>
      </el-row>
    </div>

    <el-dialog v-model="dialogVisible" title="新建健康档案" width="440px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="档案名称" prop="profileName">
          <el-input v-model="form.profileName" maxlength="50" placeholder="如：张三本人 / 张三之子" />
        </el-form-item>
        <el-form-item label="与本人关系" prop="relationToOwner">
          <el-select v-model="form.relationToOwner" style="width: 100%">
            <el-option v-for="(label, value) in RELATION_LABEL" :key="value" :label="label" :value="value" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" maxlength="255" placeholder="选填" />
        </el-form-item>
        <el-form-item label="设为默认">
          <el-switch v-model="form.isDefault" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { createProfile, disableProfile, listProfiles } from '../api'
import { RELATION_LABEL } from '../utils/format'

const router = useRouter()
const profiles = ref([])
const loading = ref(false)
const dialogVisible = ref(false)
const saving = ref(false)
const formRef = ref()

const form = reactive({ profileName: '', relationToOwner: 'SELF', remark: '', isDefault: 0 })
const rules = {
  profileName: [{ required: true, message: '请输入档案名称', trigger: 'blur' }],
  relationToOwner: [{ required: true, message: '请选择关系', trigger: 'change' }]
}

async function load() {
  loading.value = true
  try {
    profiles.value = await listProfiles()
  } finally {
    loading.value = false
  }
}

function openCreate() {
  form.profileName = ''
  form.relationToOwner = 'SELF'
  form.remark = ''
  form.isDefault = profiles.value.length === 0 ? 1 : 0
  dialogVisible.value = true
}

async function submit() {
  await formRef.value.validate()
  saving.value = true
  try {
    await createProfile({ ...form })
    ElMessage.success('档案创建成功')
    dialogVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

function goDetail(profile) {
  router.push(`/profiles/${profile.profileId}`)
}

async function confirmDisable(profile) {
  try {
    await ElMessageBox.confirm(`确定停用档案「${profile.profileName}」吗？`, '停用确认', { type: 'warning' })
    await disableProfile(profile.profileId)
    ElMessage.success('档案已停用')
    await load()
  } catch {
    /* 取消 */
  }
}

onMounted(load)
</script>
