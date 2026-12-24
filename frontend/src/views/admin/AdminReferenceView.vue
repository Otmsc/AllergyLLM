<template>
  <div class="page page--wide">
    <p class="admin-eyebrow">Admin / Reference</p>
    <h1 class="admin-title">基础 <em>数据</em></h1>

    <div class="admin-toolbar" style="gap: 8px">
      <button class="btn btn--sm" :class="{ 'btn--primary': tab === 'drugs' }" type="button"
              @click="switchTab('drugs')">
        药品
      </button>
      <button class="btn btn--sm" :class="{ 'btn--primary': tab === 'ingredients' }" type="button"
              @click="switchTab('ingredients')">
        成分
      </button>
      <button class="btn btn--sm" :class="{ 'btn--primary': tab === 'allergens' }" type="button"
              @click="switchTab('allergens')">
        过敏原
      </button>
      <button class="btn btn--sm" :class="{ 'btn--primary': tab === 'sources' }" type="button"
              @click="switchTab('sources')">
        知识来源
      </button>
    </div>

    <AdminDrugsPanel v-if="tab === 'drugs'" ref="drugsPanelRef" />

    <template v-else-if="tab === 'ingredients'">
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
            <span>
              <span class="admin-row__main">{{ item.standardName }}</span>
              <span v-if="item.aliases && item.aliases.length" class="admin-row__sub">别名：{{ item.aliases.join(' / ') }}</span>
            </span>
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
              <button class="btn btn--ghost btn--xs" type="button" @click="openIngredientSources(item)">来源</button>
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

    <template v-else-if="tab === 'allergens'">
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
            <span>
              <span class="admin-row__main">{{ item.standardName }}</span>
              <span v-if="item.aliases && item.aliases.length" class="admin-row__sub">别名：{{ item.aliases.join(' / ') }}</span>
            </span>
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

    <template v-else>
      <form class="admin-toolbar" @submit.prevent="applySourceFilter">
        <div class="field">
          <label class="field__label" for="src-keyword">来源名称 / 发布机构 / 文件标题</label>
          <input id="src-keyword" v-model.trim="srcKeyword" class="input" type="search" placeholder="输入关键词" />
        </div>
        <div class="admin-toolbar__spacer" />
        <button class="btn btn--ghost btn--sm" type="button" :disabled="srcLoading" @click="resetSources">重置</button>
        <button class="btn btn--sm" type="button" @click="openCreateSource">新增来源</button>
      </form>

      <div v-if="srcLoading" class="admin-empty">正在加载知识来源…</div>
      <div v-else-if="srcError" class="admin-empty">{{ srcError }}</div>
      <div v-else-if="!sourceRows.length" class="admin-empty">没有符合条件的知识来源。</div>

      <template v-else>
        <p class="admin-note">共 {{ srcTotal }} 条来源 · 第 {{ srcPage }} / {{ srcPages }} 页</p>
        <div class="admin-table">
          <div class="admin-row admin-row--head" :style="srcGridStyle">
            <span>#</span>
            <span>来源名称</span>
            <span>类型</span>
            <span>发布机构</span>
            <span>修订日期</span>
            <span>状态</span>
            <span>操作</span>
          </div>
          <div v-for="item in sourceRows" :key="item.sourceId" class="admin-row" :style="srcGridStyle">
            <span class="admin-row__mono">{{ item.sourceId }}</span>
            <span>
              <span class="admin-row__main">{{ item.sourceName }}</span>
              <span class="admin-row__sub">{{ item.documentTitle || item.documentNo || '—' }}</span>
            </span>
            <span class="admin-row__mono">{{ item.sourceType }}</span>
            <span class="admin-row__sub">{{ item.publisher || '—' }}</span>
            <span class="admin-row__sub">{{ item.revisionDate || '—' }}</span>
            <span>
              <span class="tag" :class="item.sourceStatus === 1 ? 'tag--ok' : 'tag--off'">
                {{ item.sourceStatus === 1 ? '启用' : '停用' }}
              </span>
            </span>
            <span class="admin-row__actions">
              <button class="btn btn--ghost btn--xs" type="button" @click="openEditSource(item)">编辑</button>
              <button v-if="item.sourceStatus === 1" class="btn btn--danger btn--xs" type="button"
                      @click="disableSource(item)">停用</button>
            </span>
          </div>
        </div>

        <div class="admin-pager">
          <button class="btn btn--ghost btn--sm" :disabled="srcLoading || srcPage <= 1" @click="goSourcePage(srcPage - 1)">上一页</button>
          <span class="admin-pager__info">{{ srcPage }} / {{ srcPages }}</span>
          <button class="btn btn--ghost btn--sm" :disabled="srcLoading || srcPage >= srcPages" @click="goSourcePage(srcPage + 1)">下一页</button>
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
          <label class="field__label" for="ing-aliases">别名（多个用逗号或顿号分隔，最多 20 个）</label>
          <textarea id="ing-aliases" v-model.trim="ingredientForm.aliasesText" class="input" rows="2"
                    placeholder="例如：青霉素G、Penicillin G" />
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
          <label class="field__label" for="alg-aliases">别名（多个用逗号或顿号分隔，最多 20 个）</label>
          <textarea id="alg-aliases" v-model.trim="allergenForm.aliasesText" class="input" rows="2"
                    placeholder="例如：盘尼西林" />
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

    <AdminDialog v-model="sourceDialogOpen" :title="editingSource ? '编辑知识来源' : '新增知识来源'"
                 eyebrow="Knowledge Source" width="720px">
      <div class="admin-form-grid">
        <div class="field">
          <label class="field__label" for="src-name">来源名称 *</label>
          <input id="src-name" v-model.trim="sourceForm.sourceName" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="src-type">来源类型 *</label>
          <select id="src-type" v-model="sourceForm.sourceType" class="input">
            <option value="REGULATORY_LABEL">监管说明书</option>
            <option value="OFFICIAL_DATABASE">官方数据库</option>
            <option value="PUBLIC_DATABASE">公开数据库</option>
            <option value="MANUAL_REVIEW">人工审核</option>
            <option value="OTHER">其他</option>
          </select>
        </div>
        <div class="field">
          <label class="field__label" for="src-publisher">发布机构</label>
          <input id="src-publisher" v-model.trim="sourceForm.publisher" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="src-url">来源地址</label>
          <input id="src-url" v-model.trim="sourceForm.sourceUrl" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="src-title">文件 / 说明书标题</label>
          <input id="src-title" v-model.trim="sourceForm.documentTitle" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="src-no">文件编号</label>
          <input id="src-no" v-model.trim="sourceForm.documentNo" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="src-rev">修订日期</label>
          <input id="src-rev" v-model="sourceForm.revisionDate" class="input" type="date" />
        </div>
        <div class="field">
          <label class="field__label" for="src-status">状态</label>
          <select id="src-status" v-model.number="sourceForm.sourceStatus" class="input">
            <option :value="1">启用</option>
            <option :value="0">停用</option>
          </select>
        </div>
        <div class="field field--full">
          <label class="field__label" for="src-license">授权 / 使用限制说明</label>
          <textarea id="src-license" v-model.trim="sourceForm.licenseNote" class="input" rows="2" />
        </div>
      </div>
      <p v-if="sourceFormError" class="field__error">{{ sourceFormError }}</p>
      <template #footer>
        <button class="btn btn--ghost btn--sm" type="button" @click="sourceDialogOpen = false">取消</button>
        <button class="btn btn--primary btn--sm" type="button" :disabled="sourceSaving" @click="submitSource">
          {{ sourceSaving ? '保存中…' : '保存' }}
        </button>
      </template>
    </AdminDialog>

    <AdminDialog v-model="ingSourceDialogOpen" :title="`成分来源 · ${activeIngredient?.standardName || ''}`"
                 eyebrow="Ingredient Sources" width="760px">
      <div v-if="ingSourcesLoading" class="admin-empty">正在加载来源关联…</div>
      <div v-else-if="ingSourcesError" class="admin-empty">{{ ingSourcesError }}</div>
      <div v-else-if="!ingSources.length" class="admin-empty">该成分尚未关联知识来源。</div>
      <div v-else class="admin-table">
        <div class="admin-row admin-row--head" :style="sourceGridStyle">
          <span>来源</span>
          <span>条目定位</span>
          <span>核验状态</span>
          <span>操作</span>
        </div>
        <div v-for="link in ingSources" :key="link.linkId" class="admin-row" :style="sourceGridStyle">
          <span>
            <span class="admin-row__main">{{ link.sourceName }}</span>
            <span class="admin-row__sub">{{ link.sourceType }}</span>
          </span>
          <span class="admin-row__sub">{{ link.sourceItemRef || '—' }}</span>
          <span>
            <select class="input input--mini" :value="link.verifiedStatus" aria-label="来源核验状态"
                    @change="updateIngSourceStatus(link, $event.target.value)">
              <option value="PENDING">待核验</option>
              <option value="VERIFIED">已核验</option>
              <option value="REJECTED">已驳回</option>
            </select>
          </span>
          <span class="admin-row__actions">
            <button class="btn btn--danger btn--xs" type="button" :disabled="removingIngSourceId === link.linkId"
                    @click="removeIngSource(link)">
              取消关联
            </button>
          </span>
        </div>
      </div>
      <p class="admin-note">规则若要引用来源，需先在本成分类别把来源核验为「已核验（VERIFIED）」。</p>
      <div class="admin-form-grid" style="margin-top: 12px">
        <div class="field">
          <label class="field__label" for="ing-src-select">来源 *</label>
          <select id="ing-src-select" v-model.number="ingSourceForm.sourceId" class="input">
            <option :value="0">请选择来源</option>
            <option v-for="item in sourceOptions" :key="item.sourceId" :value="item.sourceId">
              {{ item.sourceName }}（{{ item.sourceType }}）
            </option>
          </select>
        </div>
        <div class="field">
          <label class="field__label" for="ing-src-ref">条目定位</label>
          <input id="ing-src-ref" v-model.trim="ingSourceForm.sourceItemRef" class="input" type="text" />
        </div>
        <div class="field">
          <label class="field__label" for="ing-src-verified">核验状态</label>
          <select id="ing-src-verified" v-model="ingSourceForm.verifiedStatus" class="input">
            <option value="PENDING">待核验</option>
            <option value="VERIFIED">已核验</option>
            <option value="REJECTED">已驳回</option>
          </select>
        </div>
      </div>
      <template #footer>
        <button class="btn btn--ghost btn--sm" type="button" @click="ingSourceDialogOpen = false">关闭</button>
        <button class="btn btn--primary btn--sm" type="button" :disabled="!ingSourceForm.sourceId || addingIngSource"
                @click="addIngSource">
          {{ addingIngSource ? '关联中…' : '关联来源' }}
        </button>
      </template>
    </AdminDialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminDialog from '../../components/AdminDialog.vue'
import AdminDrugsPanel from './AdminDrugsPanel.vue'
import {
  adminAddIngredientSource,
  adminCreateAllergen,
  adminCreateIngredient,
  adminCreateSource,
  adminDisableSource,
  adminListAllergens,
  adminListIngredientSources,
  adminListIngredients,
  adminListSources,
  adminRemoveIngredientSource,
  adminUpdateAllergen,
  adminUpdateIngredient,
  adminUpdateIngredientSource,
  adminUpdateSource
} from '../../api'
import { debounce } from '../../utils/debounce'

const ingGridStyle = {
  gridTemplateColumns: '52px minmax(150px, 1.4fr) minmax(110px, 1fr) 84px 56px 66px 168px'
}
const algGridStyle = {
  gridTemplateColumns: '52px minmax(130px, 0.9fr) 80px minmax(150px, 1.3fr) minmax(150px, 1.3fr) 66px 96px'
}
const srcGridStyle = {
  gridTemplateColumns: '52px minmax(160px, 1.5fr) 130px minmax(110px, 1fr) 96px 66px 170px'
}
const sourceGridStyle = {
  gridTemplateColumns: 'minmax(180px, 1.5fr) 140px 120px 100px'
}

function parseAliases(text) {
  return String(text || '')
    .split(/[,，、;；\n]/)
    .map((item) => item.trim())
    .filter(Boolean)
}

const route = useRoute()
const router = useRouter()
const VALID_TABS = ['drugs', 'ingredients', 'allergens', 'sources']
const initialTab = VALID_TABS.includes(String(route.query.tab || '')) ? String(route.query.tab) : 'drugs'
const tab = ref(initialTab)
const drugsPanelRef = ref(null)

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
  recordStatus: 1,
  aliasesText: ''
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
  recordStatus: 1,
  aliasesText: ''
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
    recordStatus: item.recordStatus ?? 1,
    aliasesText: (item.aliases || []).join('、')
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
    const { aliasesText: ingAliasesText, ...ingRest } = ingredientForm
    const ingPayload = { ...ingRest, aliases: parseAliases(ingAliasesText) }
    if (editingIngredient.value) {
      await adminUpdateIngredient(editingIngredient.value.ingredientId, ingPayload)
      ElMessage.success('成分已更新')
    } else {
      await adminCreateIngredient(ingPayload)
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
    recordStatus: item.recordStatus ?? 1,
    aliasesText: (item.aliases || []).join('、')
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
    const { aliasesText: algAliasesText, ...algRest } = allergenForm
    const algPayload = { ...algRest, aliases: parseAliases(algAliasesText) }
    if (editingAllergen.value) {
      await adminUpdateAllergen(editingAllergen.value.allergenId, algPayload)
      ElMessage.success('过敏原已更新')
    } else {
      await adminCreateAllergen(algPayload)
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

// ---------------- 知识来源管理 ----------------
const srcRowsAll = ref([])
const sourceRows = srcRowsAll
const srcTotal = ref(0)
const srcPage = ref(1)
const srcPageSize = 20
const srcKeyword = ref('')
const srcApplied = ref('')
const srcLoading = ref(false)
const srcError = ref('')
const srcPages = computed(() => Math.max(1, Math.ceil(srcTotal.value / srcPageSize)))
const sourceOptions = ref([])

const sourceDialogOpen = ref(false)
const editingSource = ref(null)
const sourceSaving = ref(false)
const sourceFormError = ref('')
const emptySourceForm = () => ({
  sourceName: '',
  sourceType: 'REGULATORY_LABEL',
  publisher: '',
  sourceUrl: '',
  documentTitle: '',
  documentNo: '',
  revisionDate: '',
  licenseNote: '',
  sourceStatus: 1
})
const sourceForm = reactive(emptySourceForm())

async function loadSources() {
  srcLoading.value = true
  srcError.value = ''
  try {
    const resp = await adminListSources({
      keyword: srcApplied.value || undefined,
      page: srcPage.value,
      size: srcPageSize
    })
    srcRowsAll.value = resp?.items ?? []
    srcTotal.value = resp?.total ?? 0
  } catch (e) {
    srcError.value = e?.response?.data?.message || '知识来源加载失败'
    srcRowsAll.value = []
    srcTotal.value = 0
  } finally {
    srcLoading.value = false
  }
}

async function loadSourceOptions() {
  try {
    const resp = await adminListSources({ status: 1, page: 1, size: 50 })
    sourceOptions.value = resp?.items ?? []
  } catch {
    sourceOptions.value = []
  }
}

const debouncedSrcApply = debounce(() => {
  if (tab.value === 'sources') applySourceFilter()
}, 300)

watch(srcKeyword, (value) => {
  if (!value) {
    debouncedSrcApply.cancel()
    if (tab.value === 'sources') applySourceFilter()
    return
  }
  if (tab.value === 'sources') debouncedSrcApply()
})

function applySourceFilter() {
  debouncedSrcApply.cancel()
  srcPage.value = 1
  srcApplied.value = srcKeyword.value
  loadSources()
}

function resetSources() {
  srcKeyword.value = ''
}

function goSourcePage(target) {
  if (srcLoading.value || target < 1 || target > srcPages.value || target === srcPage.value) return
  srcPage.value = target
  loadSources()
}

function switchTab(name) {
  if (!VALID_TABS.includes(name)) name = 'drugs'
  tab.value = name
  if (String(route.query.tab || '') !== name) {
    router.replace({ query: { ...route.query, tab: name } })
  }
  if (name === 'sources') {
    loadSources()
    loadSourceOptions()
  } else if (name === 'ingredients') {
    loadIngredients()
  } else if (name === 'allergens') {
    loadAllergens()
  } else if (name === 'drugs') {
    drugsPanelRef.value?.load()
  }
}

watch(() => route.query.tab, (value) => {
  const next = VALID_TABS.includes(String(value || '')) ? String(value) : 'drugs'
  if (next !== tab.value) switchTab(next)
})

function openCreateSource() {
  editingSource.value = null
  Object.assign(sourceForm, emptySourceForm())
  sourceFormError.value = ''
  sourceDialogOpen.value = true
}

function openEditSource(item) {
  editingSource.value = item
  Object.assign(sourceForm, emptySourceForm(), {
    sourceName: item.sourceName || '',
    sourceType: item.sourceType || 'REGULATORY_LABEL',
    publisher: item.publisher || '',
    sourceUrl: item.sourceUrl || '',
    documentTitle: item.documentTitle || '',
    documentNo: item.documentNo || '',
    revisionDate: item.revisionDate || '',
    licenseNote: item.licenseNote || '',
    sourceStatus: item.sourceStatus ?? 1
  })
  sourceFormError.value = ''
  sourceDialogOpen.value = true
}

async function submitSource() {
  if (!sourceForm.sourceName) {
    sourceFormError.value = '来源名称不能为空'
    return
  }
  sourceSaving.value = true
  sourceFormError.value = ''
  try {
    const payload = { ...sourceForm, revisionDate: sourceForm.revisionDate || null }
    if (editingSource.value) {
      await adminUpdateSource(editingSource.value.sourceId, payload)
      ElMessage.success('知识来源已更新')
    } else {
      await adminCreateSource(payload)
      ElMessage.success('知识来源已新增')
    }
    sourceDialogOpen.value = false
    await Promise.all([loadSources(), loadSourceOptions()])
  } catch (e) {
    sourceFormError.value = e?.response?.data?.message || '保存失败'
  } finally {
    sourceSaving.value = false
  }
}

async function disableSource(item) {
  try {
    await ElMessageBox.confirm(`确定停用来源「${item.sourceName}」？已被规则引用的来源会被拒绝停用。`, '停用来源',
      { confirmButtonText: '停用', cancelButtonText: '返回', type: 'warning' })
  } catch {
    return
  }
  try {
    await adminDisableSource(item.sourceId)
    ElMessage.success('来源已停用')
    await Promise.all([loadSources(), loadSourceOptions()])
  } catch {
    // 错误提示由请求拦截器统一展示
  }
}

// ---------------- 成分来源关联 ----------------
const ingSourceDialogOpen = ref(false)
const activeIngredient = ref(null)
const ingSources = ref([])
const ingSourcesLoading = ref(false)
const ingSourcesError = ref('')
const addingIngSource = ref(false)
const removingIngSourceId = ref(null)
const ingSourceForm = reactive({ sourceId: 0, sourceItemRef: '', verifiedStatus: 'PENDING' })

async function openIngredientSources(item) {
  activeIngredient.value = item
  ingSourceForm.sourceId = 0
  ingSourceForm.sourceItemRef = ''
  ingSourceForm.verifiedStatus = 'PENDING'
  ingSourceDialogOpen.value = true
  await Promise.all([loadIngSources(), loadSourceOptions()])
}

async function loadIngSources() {
  if (!activeIngredient.value) return
  ingSourcesLoading.value = true
  ingSourcesError.value = ''
  try {
    ingSources.value = (await adminListIngredientSources(activeIngredient.value.ingredientId)) || []
  } catch (e) {
    ingSourcesError.value = e?.response?.data?.message || '来源关联加载失败'
    ingSources.value = []
  } finally {
    ingSourcesLoading.value = false
  }
}

async function addIngSource() {
  if (!ingSourceForm.sourceId) {
    ElMessage.warning('请选择知识来源')
    return
  }
  addingIngSource.value = true
  try {
    await adminAddIngredientSource(activeIngredient.value.ingredientId, {
      sourceId: ingSourceForm.sourceId,
      sourceItemRef: ingSourceForm.sourceItemRef || null,
      verifiedStatus: ingSourceForm.verifiedStatus,
      isPrimary: 0
    })
    ElMessage.success('来源已关联')
    ingSourceForm.sourceId = 0
    ingSourceForm.sourceItemRef = ''
    ingSourceForm.verifiedStatus = 'PENDING'
    await loadIngSources()
  } catch {
    // 错误提示由请求拦截器统一展示
  } finally {
    addingIngSource.value = false
  }
}

async function updateIngSourceStatus(link, status) {
  try {
    await adminUpdateIngredientSource(activeIngredient.value.ingredientId, link.linkId, {
      sourceId: link.sourceId,
      sourceItemRef: link.sourceItemRef || null,
      verifiedStatus: status,
      isPrimary: link.isPrimary
    })
    ElMessage.success('来源核验状态已更新')
    await loadIngSources()
  } catch {
    await loadIngSources()
  }
}

async function removeIngSource(link) {
  try {
    await ElMessageBox.confirm(`确定取消来源「${link.sourceName}」与该成分的关联？`, '取消关联',
      { confirmButtonText: '取消关联', cancelButtonText: '返回', type: 'warning' })
  } catch {
    return
  }
  removingIngSourceId.value = link.linkId
  try {
    await adminRemoveIngredientSource(activeIngredient.value.ingredientId, link.linkId)
    ElMessage.success('来源关联已取消')
    await loadIngSources()
  } catch {
    // 错误提示由请求拦截器统一展示
  } finally {
    removingIngSourceId.value = null
  }
}

onMounted(() => {
  if (tab.value === 'sources') {
    loadSources()
    loadSourceOptions()
  } else if (tab.value !== 'drugs') {
    loadIngredients()
    loadAllergens()
  }
})
</script>
