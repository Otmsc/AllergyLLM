<template>
  <div class="page page--wide">
    <p class="admin-eyebrow">Admin / Reference</p>
    <h1 class="admin-title">基础 <em>数据</em></h1>

    <div class="admin-toolbar" style="gap: 8px">
      <button class="btn btn--sm" :class="{ 'btn--primary': tab === 'ingredients' }" type="button"
              @click="tab = 'ingredients'">
        成分
      </button>
      <button class="btn btn--sm" :class="{ 'btn--primary': tab === 'allergens' }" type="button"
              @click="tab = 'allergens'">
        过敏原
      </button>
    </div>

    <template v-if="tab === 'ingredients'">
      <form class="admin-toolbar" @submit.prevent="applyIngredientFilter">
        <div class="field">
          <label class="field__label" for="ing-keyword">成分名称 / 英文名</label>
          <input id="ing-keyword" v-model.trim="ingKeyword" class="input" type="search" placeholder="输入关键词" />
        </div>
        <div class="admin-toolbar__spacer" />
        <button class="btn btn--ghost btn--sm" type="button" :disabled="ingLoading" @click="resetIngredients">重置</button>
        <button class="btn btn--sm" type="button" @click="openCreateIngredient">新增成分</button>
      </form>

      <div v-if="ingLoading" class="admin-empty">正在加载成分…</div>
      <div v-else-if="ingError" class="admin-empty">{{ ingError }}</div>
      <div v-else-if="!ingredientRows.length" class="admin-empty">没有符合条件的成分。</div>

      <template v-else>
        <p class="admin-note">共 {{ ingTotal }} 条成分 · 第 {{ ingPage }} / {{ ingPages }} 页</p>
        <div class="admin-table">
          <div class="admin-row admin-row--head" :style="ingGridStyle">
            <span>#</span>
            <span>标准名称</span>
            <span>英文名</span>
            <span>类型</span>
            <span>规则数</span>
            <span>状态</span>
            <span>操作</span>
          </div>
          <div v-for="item in ingredientRows" :key="item.ingredientId" class="admin-row" :style="ingGridStyle">
            <span class="admin-row__mono">{{ item.ingredientId }}</span>
            <span class="admin-row__main">{{ item.standardName }}</span>
            <span class="admin-row__sub">{{ item.englishName || '—' }}</span>
            <span class="admin-row__mono">{{ item.ingredientType === 'EXCIPIENT' ? '辅料' : '有效成分' }}</span>
            <span class="admin-row__mono">{{ item.allergenRuleCount }}</span>
            <span>
              <span class="tag" :class="item.recordStatus === 1 ? 'tag--ok' : 'tag--off'">
                {{ item.recordStatus === 1 ? '启用' : '停用' }}
              </span>
            </span>
            <span class="admin-row__actions">
              <button class="btn btn--ghost btn--xs" type="button" @click="openEditIngredient(item)">编辑</button>
            </span>
          </div>
        </div>

        <div class="admin-pager">
          <button class="btn btn--ghost btn--sm" :disabled="ingLoading || ingPage <= 1" @click="goIngredientPage(ingPage - 1)">上一页</button>
          <span class="admin-pager__info">{{ ingPage }} / {{ ingPages }}</span>
          <button class="btn btn--ghost btn--sm" :disabled="ingLoading || ingPage >= ingPages" @click="goIngredientPage(ingPage + 1)">下一页</button>
        </div>
      </template>
    </template>

    <template v-else>
      <form class="admin-toolbar" @submit.prevent="applyAllergenFilter">
        <div class="field">
          <label class="field__label" for="alg-keyword">过敏原名称</label>
          <input id="alg-keyword" v-model.trim="algKeyword" class="input" type="search" placeholder="输入关键词" />
        </div>
        <div class="admin-toolbar__spacer" />
        <button class="btn btn--ghost btn--sm" type="button" :disabled="algLoading" @click="resetAllergens">重置</button>
        <button class="btn btn--sm" type="button" @click="openCreateAllergen">新增过敏原</button>
      </form>

      <div v-if="algLoading" class="admin-empty">正在加载过敏原…</div>
      <div v-else-if="algError" class="admin-empty">{{ algError }}</div>
      <div v-else-if="!allergenRows.length" class="admin-empty">没有符合条件的过敏原。</div>

      <template v-else>
        <p class="admin-note">共 {{ algTotal }} 条过敏原 · 第 {{ algPage }} / {{ algPages }} 页</p>
        <div class="admin-table">
          <div class="admin-row admin-row--head" :style="algGridStyle">
            <span>#</span>
            <span>标准名称</span>
            <span>类别</span>
            <span>说明</span>
            <span>提示说明</span>
            <span>状态</span>
            <span>操作</span>
          </div>
          <div v-for="item in allergenRows" :key="item.allergenId" class="admin-row" :style="algGridStyle">
            <span class="admin-row__mono">{{ item.allergenId }}</span>
            <span class="admin-row__main">{{ item.standardName }}</span>
            <span class="admin-row__mono">{{ item.categoryCode }}</span>
            <span class="admin-row__sub">{{ item.description || '—' }}</span>
            <span class="admin-row__sub">{{ item.riskNote || '—' }}</span>
            <span>
              <span class="tag" :class="item.recordStatus === 1 ? 'tag--ok' : 'tag--off'">
                {{ item.recordStatus === 1 ? '启用' : '停用' }}
              </span>
            </span>
            <span class="admin-row__actions">
              <button class="btn btn--ghost btn--xs" type="button" @click="openEditAllergen(item)">编辑</button>
            </span>
          </div>
        </div>

        <div class="admin-pager">
          <button class="btn btn--ghost btn--sm" :disabled="algLoading || algPage <= 1" @click="goAllergenPage(algPage - 1)">上一页</button>
          <span class="admin-pager__info">{{ algPage }} / {{ algPages }}</span>
          <button class="btn btn--ghost btn--sm" :disabled="algLoading || algPage >= algPages" @click="goAllergenPage(algPage + 1)">下一页</button>
        </div>
      </template>
    </template>

    <AdminDialog v-model="ingredientDialogOpen" :title="editingIngredient ? '编辑成分' : '新增成分'"
                 eyebrow="Ingredient" width="680px">
      <div class="admin-form-grid">
        <div class="field">
          <label class="field__label" for="ing-name">标准名称 *</label>
          <input id="ing-name" v-model.trim="ingredientForm.standardName" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="ing-en">英文名</label>
          <input id="ing-en" v-model.trim="ingredientForm.englishName" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="ing-type">类型</label>
          <select id="ing-type" v-model="ingredientForm.ingredientType" class="input">
            <option value="ACTIVE">有效成分</option>
            <option value="EXCIPIENT">辅料</option>
          </select>
        </div>
        <div class="field">
          <label class="field__label" for="ing-status">状态</label>
          <select id="ing-status" v-model.number="ingredientForm.recordStatus" class="input">
            <option :value="1">启用</option>
            <option :value="0">停用</option>
          </select>
        </div>
        <div class="field field--full">
          <label class="field__label" for="ing-desc">成分说明</label>
          <textarea id="ing-desc" v-model.trim="ingredientForm.description" class="input" rows="3" />
        </div>
      </div>
      <p v-if="ingredientFormError" class="field__error">{{ ingredientFormError }}</p>
      <template #footer>
        <button class="btn btn--ghost btn--sm" type="button" @click="ingredientDialogOpen = false">取消</button>
        <button class="btn btn--primary btn--sm" type="button" :disabled="ingredientSaving" @click="submitIngredient">
          {{ ingredientSaving ? '保存中…' : '保存' }}
        </button>
      </template>
    </AdminDialog>

    <AdminDialog v-model="allergenDialogOpen" :title="editingAllergen ? '编辑过敏原' : '新增过敏原'"
                 eyebrow="Allergen" width="680px">
      <div class="admin-form-grid">
        <div class="field">
          <label class="field__label" for="alg-name">标准名称 *</label>
          <input id="alg-name" v-model.trim="allergenForm.standardName" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="alg-category">类别</label>
          <select id="alg-category" v-model="allergenForm.categoryCode" class="input">
            <option value="DRUG">药物</option>
            <option value="FOOD">食物</option>
            <option value="OTHER">其他</option>
          </select>
        </div>
        <div class="field">
          <label class="field__label" for="alg-status">状态</label>
          <select id="alg-status" v-model.number="allergenForm.recordStatus" class="input">
            <option :value="1">启用</option>
            <option :value="0">停用</option>
          </select>
        </div>
        <div class="field field--full">
          <label class="field__label" for="alg-desc">过敏原说明</label>
          <textarea id="alg-desc" v-model.trim="allergenForm.description" class="input" rows="2" />
        </div>
        <div class="field field--full">
          <label class="field__label" for="alg-note">提示说明（不构成诊断）</label>
          <textarea id="alg-note" v-model.trim="allergenForm.riskNote" class="input" rows="2" />
        </div>
      </div>
      <p v-if="allergenFormError" class="field__error">{{ allergenFormError }}</p>
      <template #footer>
        <button class="btn btn--ghost btn--sm" type="button" @click="allergenDialogOpen = false">取消</button>
        <button class="btn btn--primary btn--sm" type="button" :disabled="allergenSaving" @click="submitAllergen">
          {{ allergenSaving ? '保存中…' : '保存' }}
        </button>
      </template>
    </AdminDialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import AdminDialog from '../../components/AdminDialog.vue'
import {
  adminCreateAllergen,
  adminCreateIngredient,
  adminListAllergens,
  adminListIngredients,
  adminUpdateAllergen,
  adminUpdateIngredient
} from '../../api'
import { debounce } from '../../utils/debounce'

const ingGridStyle = {
  gridTemplateColumns: '60px minmax(160px, 1.4fr) minmax(140px, 1.2fr) 100px 70px 80px 80px'
}
const algGridStyle = {
  gridTemplateColumns: '60px minmax(140px, 1fr) 80px minmax(160px, 1.4fr) minmax(160px, 1.4fr) 80px 80px'
}

const tab = ref('ingredients')

const ingredientRows = ref([])
const ingTotal = ref(0)
const ingPage = ref(1)
const ingPageSize = 20
const ingKeyword = ref('')
const ingApplied = ref('')
const ingLoading = ref(false)
const ingError = ref('')
const ingPages = computed(() => Math.max(1, Math.ceil(ingTotal.value / ingPageSize)))

const allergenRows = ref([])
const algTotal = ref(0)
const algPage = ref(1)
const algPageSize = 20
const algKeyword = ref('')
const algApplied = ref('')
const algLoading = ref(false)
const algError = ref('')
const algPages = computed(() => Math.max(1, Math.ceil(algTotal.value / algPageSize)))

const ingredientDialogOpen = ref(false)
const editingIngredient = ref(null)
const ingredientSaving = ref(false)
const ingredientFormError = ref('')
const emptyIngredientForm = () => ({
  standardName: '',
  englishName: '',
  ingredientType: 'ACTIVE',
  description: '',
  recordStatus: 1
})
const ingredientForm = reactive(emptyIngredientForm())

const allergenDialogOpen = ref(false)
const editingAllergen = ref(null)
const allergenSaving = ref(false)
const allergenFormError = ref('')
const emptyAllergenForm = () => ({
  standardName: '',
  categoryCode: 'DRUG',
  description: '',
  riskNote: '',
  recordStatus: 1
})
const allergenForm = reactive(emptyAllergenForm())

async function loadIngredients() {
  ingLoading.value = true
  ingError.value = ''
  try {
    const resp = await adminListIngredients({
      keyword: ingApplied.value || undefined,
      page: ingPage.value,
      size: ingPageSize
    })
    ingredientRows.value = resp?.items ?? []
    ingTotal.value = resp?.total ?? 0
  } catch (e) {
    ingError.value = e?.response?.data?.message || '成分列表加载失败'
    ingredientRows.value = []
    ingTotal.value = 0
  } finally {
    ingLoading.value = false
  }
}

async function loadAllergens() {
  algLoading.value = true
  algError.value = ''
  try {
    const resp = await adminListAllergens({
      keyword: algApplied.value || undefined,
      page: algPage.value,
      size: algPageSize
    })
    allergenRows.value = resp?.items ?? []
    algTotal.value = resp?.total ?? 0
  } catch (e) {
    algError.value = e?.response?.data?.message || '过敏原列表加载失败'
    allergenRows.value = []
    algTotal.value = 0
  } finally {
    algLoading.value = false
  }
}

const debouncedIngApply = debounce(applyIngredientFilter, 300)

watch(ingKeyword, (value) => {
  if (!value) {
    debouncedIngApply.cancel()
    applyIngredientFilter()
    return
  }
  debouncedIngApply()
})

function applyIngredientFilter() {
  debouncedIngApply.cancel()
  ingPage.value = 1
  ingApplied.value = ingKeyword.value
  loadIngredients()
}

function resetIngredients() {
  ingKeyword.value = ''
}

function goIngredientPage(target) {
  if (ingLoading.value || target < 1 || target > ingPages.value || target === ingPage.value) return
  ingPage.value = target
  loadIngredients()
}

const debouncedAlgApply = debounce(applyAllergenFilter, 300)

watch(algKeyword, (value) => {
  if (!value) {
    debouncedAlgApply.cancel()
    applyAllergenFilter()
    return
  }
  debouncedAlgApply()
})

function applyAllergenFilter() {
  debouncedAlgApply.cancel()
  algPage.value = 1
  algApplied.value = algKeyword.value
  loadAllergens()
}

function resetAllergens() {
  algKeyword.value = ''
}

function goAllergenPage(target) {
  if (algLoading.value || target < 1 || target > algPages.value || target === algPage.value) return
  algPage.value = target
  loadAllergens()
}

function openCreateIngredient() {
  editingIngredient.value = null
  Object.assign(ingredientForm, emptyIngredientForm())
  ingredientFormError.value = ''
  ingredientDialogOpen.value = true
}

function openEditIngredient(item) {
  editingIngredient.value = item
  Object.assign(ingredientForm, emptyIngredientForm(), {
    standardName: item.standardName || '',
    englishName: item.englishName || '',
    ingredientType: item.ingredientType || 'ACTIVE',
    description: item.description || '',
    recordStatus: item.recordStatus ?? 1
  })
  ingredientFormError.value = ''
  ingredientDialogOpen.value = true
}

async function submitIngredient() {
  if (!ingredientForm.standardName) {
    ingredientFormError.value = '标准名称不能为空'
    return
  }
  ingredientSaving.value = true
  ingredientFormError.value = ''
  try {
    if (editingIngredient.value) {
      await adminUpdateIngredient(editingIngredient.value.ingredientId, { ...ingredientForm })
      ElMessage.success('成分已更新')
    } else {
      await adminCreateIngredient({ ...ingredientForm })
      ElMessage.success('成分已新增')
    }
    ingredientDialogOpen.value = false
    await loadIngredients()
  } catch (e) {
    ingredientFormError.value = e?.response?.data?.message || '保存失败'
  } finally {
    ingredientSaving.value = false
  }
}

function openCreateAllergen() {
  editingAllergen.value = null
  Object.assign(allergenForm, emptyAllergenForm())
  allergenFormError.value = ''
  allergenDialogOpen.value = true
}

function openEditAllergen(item) {
  editingAllergen.value = item
  Object.assign(allergenForm, emptyAllergenForm(), {
    standardName: item.standardName || '',
    categoryCode: item.categoryCode || 'DRUG',
    description: item.description || '',
    riskNote: item.riskNote || '',
    recordStatus: item.recordStatus ?? 1
  })
  allergenFormError.value = ''
  allergenDialogOpen.value = true
}

async function submitAllergen() {
  if (!allergenForm.standardName) {
    allergenFormError.value = '标准名称不能为空'
    return
  }
  allergenSaving.value = true
  allergenFormError.value = ''
  try {
    if (editingAllergen.value) {
      await adminUpdateAllergen(editingAllergen.value.allergenId, { ...allergenForm })
      ElMessage.success('过敏原已更新')
    } else {
      await adminCreateAllergen({ ...allergenForm })
      ElMessage.success('过敏原已新增')
    }
    allergenDialogOpen.value = false
    await loadAllergens()
  } catch (e) {
    allergenFormError.value = e?.response?.data?.message || '保存失败'
  } finally {
    allergenSaving.value = false
  }
}

onMounted(() => {
  loadIngredients()
  loadAllergens()
})
</script>
