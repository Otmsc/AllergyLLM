<template>
  <div>
    <h2 class="page-title">发起药物过敏筛查</h2>
    <p class="page-desc">选择健康档案与待查药品，规则引擎将基于已审核规则给出风险提示。</p>

    <div class="section-card">
      <el-form label-width="110px" style="max-width: 640px">
        <el-form-item label="健康档案" required>
          <el-select v-model="form.profileId" placeholder="请选择健康档案" style="width: 100%" :loading="profileLoading">
            <el-option
              v-for="item in profiles"
              :key="item.profileId"
              :label="`${item.profileName}（${RELATION_LABEL[item.relationToOwner] || item.relationToOwner}）`"
              :value="item.profileId"
            />
          </el-select>
          <div v-if="!profileLoading && !profiles.length" class="muted" style="font-size: 12px; margin-top: 6px">
            暂无可用档案，请先到「健康档案」创建。
          </div>
        </el-form-item>

        <el-form-item label="药品名称" required>
          <el-autocomplete
            v-model="form.drugName"
            :fetch-suggestions="suggest"
            placeholder="输入药品通用名、商品名或别名"
            style="width: 100%"
            clearable
            @select="onSelectDrug"
            @input="form.drugId = null"
          >
            <template #default="{ item }">
              <div style="display: flex; justify-content: space-between; gap: 12px">
                <span>{{ item.value }}</span>
                <span class="muted">{{ item.brandName || '' }}</span>
              </div>
            </template>
          </el-autocomplete>
          <div class="muted" style="font-size: 12px; margin-top: 6px">
            可从下拉结果中选择精确药品；直接输入名称时将按名称匹配，出现多个同名药品会提示确认。
          </div>
        </el-form-item>

        <el-form-item>
          <el-button type="primary" :loading="submitting" @click="submit">开始筛查</el-button>
          <el-button @click="$router.push('/drugs')">先查药品</el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="section-card">
      <div class="section-head"><h3>筛查规则说明</h3></div>
      <ul class="sub" style="margin: 0; padding-left: 20px">
        <li>仅使用审核状态为 APPROVED 的规则参与判定，PENDING / REJECTED 规则不生效。</li>
        <li>命中多条规则时取最高风险等级；未命中任何规则时显示“未知”，不代表确认安全。</li>
        <li>未找到药品、药品存在多个候选或成分数据缺失时，会给出对应说明而不是风险结论。</li>
        <li>每次筛查都会保存药品、成分、依据与来源快照，便于追溯。</li>
      </ul>
    </div>

    <div class="disclaimer">
      筛查结果不构成诊断或用药建议。如出现呼吸困难、面唇肿胀等严重症状，请立即就医。
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { createScreening, listProfiles, searchDrugs } from '../api'
import { RELATION_LABEL } from '../utils/format'

const route = useRoute()
const router = useRouter()
const profiles = ref([])
const profileLoading = ref(false)
const submitting = ref(false)

const form = reactive({
  profileId: route.query.profileId ? Number(route.query.profileId) : null,
  drugId: route.query.drugId ? Number(route.query.drugId) : null,
  drugName: route.query.drugName ? String(route.query.drugName) : ''
})

async function loadProfiles() {
  profileLoading.value = true
  try {
    profiles.value = await listProfiles()
    if (!form.profileId && profiles.value.length) {
      const preferred = profiles.value.find((item) => item.isDefault === 1) || profiles.value[0]
      form.profileId = preferred.profileId
    }
  } finally {
    profileLoading.value = false
  }
}

async function suggest(queryString, callback) {
  const keyword = (queryString || '').trim()
  if (!keyword) {
    callback([])
    return
  }
  try {
    const data = await searchDrugs(keyword, 1, 8)
    callback(
      (data.items || []).map((item) => ({
        value: item.genericName,
        drugId: item.drugId,
        brandName: item.brandName
      }))
    )
  } catch {
    callback([])
  }
}

function onSelectDrug(item) {
  form.drugId = item.drugId
  form.drugName = item.value
}

async function submit() {
  if (!form.profileId) {
    ElMessage.warning('请选择健康档案')
    return
  }
  if (!form.drugId && !form.drugName.trim()) {
    ElMessage.warning('请输入药品名称')
    return
  }
  submitting.value = true
  try {
    const payload = { profileId: form.profileId }
    if (form.drugId) {
      payload.drugId = form.drugId
    } else {
      payload.drugName = form.drugName.trim()
    }
    const result = await createScreening(payload)
    router.push(`/screenings/${result.screeningId}`)
  } finally {
    submitting.value = false
  }
}

onMounted(loadProfiles)
</script>
