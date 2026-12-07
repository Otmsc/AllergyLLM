<template>
  <div class="page page--wide">
    <p class="admin-eyebrow">Admin / Drugs</p>
    <h1 class="admin-title">药品 <em>与成分</em></h1>

    <form class="admin-toolbar" @submit.prevent="applyFilter">
      <div class="field">
        <label class="field__label" for="drug-keyword">通用名 / 商品名 / 批准文号 / 厂商</label>
        <input id="drug-keyword" v-model.trim="keyword" class="input" type="search" placeholder="输入关键词" />
      </div>
      <div class="admin-toolbar__spacer" />
      <button class="btn btn--ghost btn--sm" type="button" :disabled="loading" @click="reset">重置</button>
      <button class="btn btn--sm" type="button" @click="openCreate">新增药品</button>
    </form>

    <div v-if="loading" class="admin-empty">正在加载药品…</div>
    <div v-else-if="error" class="admin-empty">{{ error }}</div>
    <div v-else-if="!rows.length" class="admin-empty">没有符合条件的药品。</div>

    <template v-else>
      <p class="admin-note">共 {{ total }} 种药品 · 第 {{ page }} / {{ totalPages }} 页</p>
      <div class="admin-table">
        <div class="admin-row admin-row--head" :style="gridStyle">
          <span>#</span>
          <span>药品</span>
          <span>批准文号</span>
          <span>剂型 / 规格</span>
          <span>生产厂商</span>
          <span>成分</span>
          <span>状态</span>
          <span>操作</span>
        </div>
        <div v-for="drug in rows" :key="drug.drugId" class="admin-row" :style="gridStyle">
          <span class="admin-row__mono">{{ drug.drugId }}</span>
          <span>
            <span class="admin-row__main">{{ drug.genericName }}</span>
            <span class="admin-row__sub">{{ drug.brandName || drug.englishName || '—' }}</span>
          </span>
          <span class="admin-row__mono">{{ drug.approvalNo || '—' }}</span>
          <span>
            <span class="admin-row__main">{{ drug.dosageForm || '—' }}</span>
            <span class="admin-row__sub">{{ drug.strength || '未填写规格' }}</span>
          </span>
          <span class="admin-row__sub">{{ drug.manufacturer || '—' }}</span>
          <span class="admin-row__mono">{{ drug.ingredientCount }}</span>
          <span>
            <span class="tag" :class="drug.drugStatus === 1 ? 'tag--ok' : 'tag--off'">
              {{ drug.drugStatus === 1 ? '有效' : '停用' }}
            </span>
          </span>
          <span class="admin-row__actions">
            <button class="btn btn--ghost btn--xs" type="button" @click="openEdit(drug)">编辑</button>
            <button class="btn btn--ghost btn--xs" type="button" @click="openIngredients(drug)">成分</button>
          </span>
        </div>
      </div>

      <div class="admin-pager">
        <button class="btn btn--ghost btn--sm" :disabled="loading || page <= 1" @click="goPage(page - 1)">上一页</button>
        <span class="admin-pager__info">{{ page }} / {{ totalPages }}</span>
        <button class="btn btn--ghost btn--sm" :disabled="loading || page >= totalPages" @click="goPage(page + 1)">下一页</button>
      </div>
    </template>

    <AdminDialog v-model="drugDialogOpen" :title="editingDrug ? '编辑药品' : '新增药品'"
                 eyebrow="Drug Registry" width="820px">
      <div class="admin-form-grid">
        <div class="field">
          <label class="field__label" for="drug-generic">通用名称 *</label>
          <input id="drug-generic" v-model.trim="drugForm.genericName" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="drug-brand">商品名称</label>
          <input id="drug-brand" v-model.trim="drugForm.brandName" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="drug-full">完整名称</label>
          <input id="drug-full" v-model.trim="drugForm.fullName" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="drug-english">英文名称</label>
          <input id="drug-english" v-model.trim="drugForm.englishName" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="drug-manufacturer">生产企业</label>
          <input id="drug-manufacturer" v-model.trim="drugForm.manufacturer" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="drug-approval">批准文号</label>
          <input id="drug-approval" v-model.trim="drugForm.approvalNo" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="drug-form">剂型</label>
          <input id="drug-form" v-model.trim="drugForm.dosageForm" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="drug-strength">规格</label>
          <input id="drug-strength" v-model.trim="drugForm.strength" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="drug-region">地区代码</label>
          <input id="drug-region" v-model.trim="drugForm.regionCode" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="drug-status">状态</label>
          <select id="drug-status" v-model.number="drugForm.drugStatus" class="input">
            <option :value="1">有效</option>
            <option :value="0">停用</option>
          </select>
        </div>
        <div class="field field--full">
          <label class="field__label" for="drug-image">图片地址</label>
          <input id="drug-image" v-model.trim="drugForm.imageUrl" class="input" type="text" />
        </div>
        <div class="field field--full">
          <label class="field__label" for="drug-usage">用法用量</label>
          <textarea id="drug-usage" v-model.trim="drugForm.usageDosage" class="input" rows="2" />
        </div>
        <div class="field field--full">
          <label class="field__label" for="drug-indications">适应症</label>
          <textarea id="drug-indications" v-model.trim="drugForm.indications" class="input" rows="2" />
        </div>
        <div class="field field--full">
          <label class="field__label" for="drug-contra">禁忌</label>
          <textarea id="drug-contra" v-model.trim="drugForm.contraindications" class="input" rows="2" />
        </div>
        <div class="field field--full">
          <label class="field__label" for="drug-adverse">不良反应</label>
          <textarea id="drug-adverse" v-model.trim="drugForm.adverseReactions" class="input" rows="2" />
        </div>
        <div class="field field--full">
          <label class="field__label" for="drug-storage">贮藏</label>
          <textarea id="drug-storage" v-model.trim="drugForm.storage" class="input" rows="2" />
        </div>
      </div>
      <p v-if="formError" class="field__error">{{ formError }}</p>
      <template #footer>
        <button class="btn btn--ghost btn--sm" type="button" @click="drugDialogOpen = false">取消</button>
        <button class="btn btn--primary btn--sm" type="button" :disabled="saving" @click="submitDrug">
          {{ saving ? '保存中…' : '保存' }}
        </button>
      </template>
    </AdminDialog>

    <AdminDialog v-model="ingredientDialogOpen" :title="`成分关联 · ${activeDrug?.genericName || ''}`"
                 eyebrow="Drug Ingredients" width="780px">
      <div v-if="linksLoading" class="admin-empty">正在加载成分关联…</div>
      <div v-else-if="linksError" class="admin-empty">{{ linksError }}</div>
      <div v-else-if="!links.length" class="admin-empty">该药品尚未关联任何成分。</div>
      <div v-else class="admin-table">
        <div class="admin-row admin-row--head" :style="linkGridStyle">
          <span>成分</span>
          <span>类型</span>
          <span>角色</span>
          <span>含量</span>
          <span>操作</span>
        </div>
        <div v-for="link in links" :key="link.drugIngredientId" class="admin-row" :style="linkGridStyle">
          <span>
            <span class="admin-row__main">{{ link.standardName }}</span>
            <span class="admin-row__sub">{{ link.englishName || '—' }}</span>
          </span>
          <span class="admin-row__mono">{{ link.ingredientType === 'EXCIPIENT' ? '辅料' : '有效成分' }}</span>
          <span class="admin-row__mono">{{ link.ingredientRole === 'EXCIPIENT' ? '辅料' : '有效成分' }}</span>
          <span class="admin-row__sub">{{ link.contentDesc || '—' }}</span>
          <span class="admin-row__actions">
            <button class="btn btn--danger btn--xs" type="button" :disabled="removingId === link.drugIngredientId"
                    @click="removeIngredient(link)">
              取消关联
            </button>
          </span>
        </div>
      </div>

      <div class="admin-inline" style="margin-top: 18px">
        <div class="field" style="flex: 1; min-width: 220px">
          <label class="field__label" for="ingredient-keyword">搜索成分</label>
          <input id="ingredient-keyword" v-model.trim="ingredientKeyword" class="input" type="search"
                 placeholder="成分名称" @keyup.enter="searchIngredients" />
        </div>
      </div>

      <div class="admin-form-grid" style="margin-top: 14px">
        <div class="field">
          <label class="field__label" for="ingredient-select">成分 *</label>
          <select id="ingredient-select" v-model.number="linkForm.ingredientId" class="input">
            <option :value="0">请选择成分</option>
            <option v-for="item in ingredientOptions" :key="item.ingredientId" :value="item.ingredientId">
              {{ item.standardName }}{{ item.englishName ? `（${item.englishName}）` : '' }}
            </option>
          </select>
        </div>
        <div class="field">
          <label class="field__label" for="ingredient-role">角色</label>
          <select id="ingredient-role" v-model="linkForm.ingredientRole" class="input">
            <option value="ACTIVE">有效成分</option>
            <option value="EXCIPIENT">辅料</option>
          </select>
        </div>
        <div class="field">
          <label class="field__label" for="ingredient-content">含量描述</label>
          <input id="ingredient-content" v-model.trim="linkForm.contentDesc" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="ingredient-sort">显示顺序</label>
          <input id="ingredient-sort" v-model.number="linkForm.sortNo" class="input" type="number" min="0" />
        </div>
      </div>

      <template #footer>
        <button class="btn btn--ghost btn--sm" type="button" @click="ingredientDialogOpen = false">关闭</button>
        <button class="btn btn--primary btn--sm" type="button" :disabled="adding" @click="addIngredient">
          {{ adding ? '关联中…' : '关联成分' }}
        </button>
      </template>
    </AdminDialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminDialog from '../../components/AdminDialog.vue'
import {
  adminAddDrugIngredient,
  adminCreateDrug,
  adminListDrugIngredients,
  adminListDrugs,
  adminListIngredients,
  adminRemoveDrugIngredient,
  adminUpdateDrug
} from '../../api'
import { debounce } from '../../utils/debounce'

const gridStyle = {
  gridTemplateColumns: '52px minmax(160px, 1.6fr) 130px 130px minmax(120px, 1fr) 56px 70px 140px'
}
const linkGridStyle = {
  gridTemplateColumns: 'minmax(160px, 1.4fr) 80px 80px 120px 100px'
}

const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 20
const keyword = ref('')
const appliedKeyword = ref('')
const loading = ref(false)
const error = ref('')
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))

const drugDialogOpen = ref(false)
const editingDrug = ref(null)
const saving = ref(false)
const formError = ref('')
const emptyDrugForm = () => ({
  genericName: '',
  brandName: '',
  fullName: '',
  englishName: '',
  manufacturer: '',
  approvalNo: '',
  dosageForm: '',
  strength: '',
  imageUrl: '',
  usageDosage: '',
  indications: '',
  contraindications: '',
  adverseReactions: '',
  storage: '',
  regionCode: 'CN',
  labelVersion: '',
  drugStatus: 1
})
const drugForm = reactive(emptyDrugForm())

const ingredientDialogOpen = ref(false)
const activeDrug = ref(null)
const links = ref([])
const linksLoading = ref(false)
const linksError = ref('')
const ingredientOptions = ref([])
const ingredientKeyword = ref('')
const adding = ref(false)
const removingId = ref(null)
const linkForm = reactive({ ingredientId: 0, ingredientRole: 'ACTIVE', contentDesc: '', sortNo: 0 })

async function load() {
  loading.value = true
  error.value = ''
  try {
    const resp = await adminListDrugs({
      keyword: appliedKeyword.value || undefined,
      page: page.value,
      size: pageSize
    })
    rows.value = resp?.items ?? []
    total.value = resp?.total ?? 0
  } catch (e) {
    error.value = e?.response?.data?.message || '药品列表加载失败'
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

const debouncedApply = debounce(applyFilter, 300)

watch(keyword, (value) => {
  if (!value) {
    debouncedApply.cancel()
    applyFilter()
    return
  }
  debouncedApply()
})

function applyFilter() {
  debouncedApply.cancel()
  page.value = 1
  appliedKeyword.value = keyword.value
  load()
}

function reset() {
  keyword.value = ''
}

function goPage(target) {
  if (loading.value || target < 1 || target > totalPages.value || target === page.value) return
  page.value = target
  load()
}

function openCreate() {
  editingDrug.value = null
  Object.assign(drugForm, emptyDrugForm())
  formError.value = ''
  drugDialogOpen.value = true
}

function openEdit(drug) {
  editingDrug.value = drug
  Object.assign(drugForm, emptyDrugForm(), {
    genericName: drug.genericName || '',
    brandName: drug.brandName || '',
    fullName: drug.fullName || '',
    englishName: drug.englishName || '',
    manufacturer: drug.manufacturer || '',
    approvalNo: drug.approvalNo || '',
    dosageForm: drug.dosageForm || '',
    strength: drug.strength || '',
    imageUrl: drug.imageUrl || '',
    usageDosage: drug.usageDosage || '',
    indications: drug.indications || '',
    contraindications: drug.contraindications || '',
    adverseReactions: drug.adverseReactions || '',
    storage: drug.storage || '',
    regionCode: drug.regionCode || 'CN',
    labelVersion: drug.labelVersion || '',
    drugStatus: drug.drugStatus ?? 1
  })
  formError.value = ''
  drugDialogOpen.value = true
}

async function submitDrug() {
  if (!drugForm.genericName) {
    formError.value = '通用名称不能为空'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    const payload = { ...drugForm, drugStatus: Number(drugForm.drugStatus) }
    if (editingDrug.value) {
      await adminUpdateDrug(editingDrug.value.drugId, payload)
      ElMessage.success('药品已更新')
    } else {
      await adminCreateDrug(payload)
      ElMessage.success('药品已新增')
    }
    drugDialogOpen.value = false
    await load()
  } catch (e) {
    formError.value = e?.response?.data?.message || '保存失败'
  } finally {
    saving.value = false
  }
}

async function openIngredients(drug) {
  activeDrug.value = drug
  linkForm.ingredientId = 0
  linkForm.ingredientRole = 'ACTIVE'
  linkForm.contentDesc = ''
  linkForm.sortNo = 0
  // 先清空关键词再打开弹窗：sync watch 在弹窗未开时跳过，避免重复请求
  ingredientKeyword.value = ''
  ingredientDialogOpen.value = true
  await Promise.all([loadLinks(), loadIngredientOptions()])
}

async function loadLinks() {
  if (!activeDrug.value) return
  linksLoading.value = true
  linksError.value = ''
  try {
    links.value = (await adminListDrugIngredients(activeDrug.value.drugId)) || []
  } catch (e) {
    linksError.value = e?.response?.data?.message || '成分关联加载失败'
    links.value = []
  } finally {
    linksLoading.value = false
  }
}

async function loadIngredientOptions() {
  try {
    const resp = await adminListIngredients({
      keyword: ingredientKeyword.value || undefined,
      page: 1,
      size: 50
    })
    ingredientOptions.value = resp?.items ?? []
  } catch {
    ingredientOptions.value = []
  }
}

const debouncedIngredientSearch = debounce(() => {
  if (ingredientDialogOpen.value) loadIngredientOptions()
}, 300)

watch(ingredientKeyword, (value) => {
  if (!ingredientDialogOpen.value) return
  if (!value) {
    debouncedIngredientSearch.cancel()
    loadIngredientOptions()
    return
  }
  debouncedIngredientSearch()
}, { flush: 'sync' })

function searchIngredients() {
  debouncedIngredientSearch.cancel()
  loadIngredientOptions()
}

async function addIngredient() {
  if (!linkForm.ingredientId) {
    ElMessage.warning('请选择要关联的成分')
    return
  }
  adding.value = true
  try {
    await adminAddDrugIngredient(activeDrug.value.drugId, {
      ingredientId: linkForm.ingredientId,
      ingredientRole: linkForm.ingredientRole,
      contentDesc: linkForm.contentDesc || null,
      sortNo: Number(linkForm.sortNo) || 0
    })
    ElMessage.success('成分已关联')
    linkForm.ingredientId = 0
    linkForm.contentDesc = ''
    linkForm.sortNo = 0
    await Promise.all([loadLinks(), load()])
  } catch {
    // 错误提示由请求拦截器统一展示
  } finally {
    adding.value = false
  }
}

async function removeIngredient(link) {
  try {
    await ElMessageBox.confirm(
      `确定取消 ${link.standardName} 与当前药品的关联？`,
      '取消关联',
      { confirmButtonText: '取消关联', cancelButtonText: '返回', type: 'warning' }
    )
  } catch {
    return
  }
  removingId.value = link.drugIngredientId
  try {
    await adminRemoveDrugIngredient(activeDrug.value.drugId, link.drugIngredientId)
    ElMessage.success('关联已取消')
    await Promise.all([loadLinks(), load()])
  } catch {
    // 错误提示由请求拦截器统一展示
  } finally {
    removingId.value = null
  }
}

onMounted(load)
</script>
