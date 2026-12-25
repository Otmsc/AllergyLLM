<template>
  <div class="page">

    <div class="detail-head">
      <button class="back-link" type="button" @click="router.back()">← 返回药库</button>
      <router-link
        v-if="drug"
        class="btn btn--ghost btn--sm"
        :to="{ path: '/knowledge-graph', query: { drugId: drug.drugId } }"
      >
        在知识图谱中查看 →
      </router-link>
    </div>

    <SkeletonBlock v-if="loading" variant="detail" />
    <div v-else-if="error" class="ledger-hint ledger-hint--err">{{ error }}</div>

    <div v-else-if="drug" class="detail-grid">
      <aside class="detail-side">
        <div class="drug-photo">
          <img :src="resolveAssetUrl(drug.imageUrl) || PLACEHOLDER" :alt="drug.genericName || '药品'"
               @error="onImgError" />
          <span class="drug-photo__cap mono">{{ drug.genericName || '未记录' }}</span>
        </div>
        <p class="img-src">{{ imgSourceNote }}</p>
        <div class="side-meta">
          <p class="side-meta__row"><span>剂型</span><b>{{ drug.dosageForm || '' }}</b></p>
          <p class="side-meta__row"><span>规格</span><b>{{ drug.strength || '' }}</b></p>
          <p class="side-meta__row"><span>厂商</span><b>{{ drug.manufacturer || '' }}</b></p>
        </div>
      </aside>

      <section class="detail-main">
        <h1 class="detail-title">{{ drug.genericName || '未记录' }}</h1>
        <p class="detail-sub mono">
          {{ drug.brandName ? '商品名 ' + drug.brandName + ' · ' : '' }}{{ drug.approvalNo || '批准文号未记录' }}
        </p>

        <h2 class="block-title">基本信息</h2>
        <dl class="info-list">
          <div class="info-row"><dt>通用名</dt><dd>{{ drug.genericName || '' }}</dd></div>
          <div class="info-row"><dt>商品名</dt><dd>{{ drug.brandName || '' }}</dd></div>
          <div class="info-row"><dt>全名</dt><dd>{{ drug.fullName || '' }}</dd></div>
          <div class="info-row"><dt>英文名</dt><dd>{{ drug.englishName || '' }}</dd></div>
          <div class="info-row"><dt>批准文号</dt><dd class="mono">{{ drug.approvalNo || '' }}</dd></div>
          <div class="info-row"><dt>剂型</dt><dd>{{ drug.dosageForm || '' }}</dd></div>
          <div class="info-row"><dt>规格</dt><dd>{{ drug.strength || '' }}</dd></div>
          <div class="info-row"><dt>生产厂商</dt><dd>{{ drug.manufacturer || '' }}</dd></div>
          <div class="info-row"><dt>成分</dt><dd>{{ ingredientText }}</dd></div>
        </dl>

        <template v-if="drug.ingredients && drug.ingredients.length">
          <h2 class="block-title">成分与过敏原关联</h2>
          <IngredientGraph
            :drug="drug"
            :relations="relations"
            :loading="relationsLoading"
            :failed="relationsFailed"
          />
        </template>

        <h2 class="block-title">说明书信息</h2>
        <dl class="info-list">
          <div class="info-row"><dt>用法用量</dt><dd class="multiline">{{ drug.usageDosage || '' }}</dd></div>
          <div class="info-row"><dt>功效 / 适应症</dt><dd class="multiline">{{ drug.indications || '' }}</dd></div>
          <div class="info-row"><dt>禁忌</dt><dd class="multiline">{{ drug.contraindications || '' }}</dd></div>
          <div class="info-row"><dt>不良反应</dt><dd class="multiline">{{ drug.adverseReactions || '' }}</dd></div>
          <div class="info-row"><dt>贮藏</dt><dd>{{ drug.storage || '' }}</dd></div>
          <div class="info-row">
            <dt>说明书来源</dt>
            <dd>
              <template v-if="sourceLines.length">
                <p v-for="(line, idx) in sourceLines" :key="idx" class="source-line">{{ line }}</p>
              </template>
              <template v-else>{{ drug.labelVersion || '' }}</template>
            </dd>
          </div>
        </dl>

      </section>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getDrug, listIngredientAllergens } from '../api'
import IngredientGraph from '../components/IngredientGraph.vue'
import SkeletonBlock from '../components/SkeletonBlock.vue'
import { resolveAssetUrl } from '../utils/assets'

const PLACEHOLDER = resolveAssetUrl('/img/drug-placeholder.svg')
const route = useRoute()
const router = useRouter()

const drug = ref(null)
const loading = ref(false)
const error = ref('')
const relations = ref({})
const relationsLoading = ref(false)
const relationsFailed = ref(false)

const ingredientText = computed(() => {
  const list = drug.value?.ingredients || []
  if (!list.length) return ''
  return list.map((item) => item.name).join('、')
})

const imgSourceNote = computed(() => {
  const url = drug.value?.imageUrl || ''
  if (url.includes('/cn-')) return '图片来源：博查检索公开商品图　·　仅供参考'
  if (url.endsWith('.jpg')) return '图片来源：DailyMed (NLM)　·　非本药实拍，仅供参考'
  return '示意图 · 暂无实拍图片'
})

const sourceTypeLabel = {
  REGULATORY_LABEL: '监管说明书',
  OFFICIAL_DATABASE: '官方数据库',
  PUBLIC_DATABASE: '公开药品数据库',
  MANUAL_REVIEW: '人工核对',
  OTHER: '其他'
}

const sourceLines = computed(() => {
  const list = drug.value?.sources || []
  return list.slice(0, 5).map((item) => {
    const name = item.publisher || item.sourceName || ''
    const title = item.documentTitle || ''
    const type = sourceTypeLabel[item.sourceType] || item.sourceType || ''
    return [name, title, type].filter(Boolean).join(' · ')
  })
})

async function load() {
  loading.value = true
  error.value = ''
  drug.value = null
  relations.value = {}
  relationsFailed.value = false
  try {
    drug.value = await getDrug(route.params.id)
    loadRelations()
  } catch (e) {
    error.value = e?.response?.data?.message || '药品不存在或加载失败'
  } finally {
    loading.value = false
  }
}

// 关系图数据：按成分逐个取已审核关联，最多 10 个成分（活性成分优先）
async function loadRelations() {
  const list = drug.value?.ingredients || []
  if (!list.length) return
  const picked = [...list]
    .sort((a, b) => (a.role === 'ACTIVE' ? 0 : 1) - (b.role === 'ACTIVE' ? 0 : 1))
    .slice(0, 10)
  relationsLoading.value = true
  relationsFailed.value = false
  try {
    const results = await Promise.allSettled(
      picked.map((item) => listIngredientAllergens(item.ingredientId))
    )
    const map = {}
    let ok = 0
    results.forEach((res, idx) => {
      if (res.status === 'fulfilled') {
        ok += 1
        map[picked[idx].ingredientId] = res.value?.items || []
      }
    })
    relations.value = map
    relationsFailed.value = ok === 0
  } finally {
    relationsLoading.value = false
  }
}

function onImgError(e) {
  if (e?.target && !e.target.dataset.fallback) {
    e.target.dataset.fallback = '1'
    e.target.src = PLACEHOLDER
  }
}

watch(() => route.params.id, load)
onMounted(load)
</script>

<style scoped>
.detail-head { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 10px; margin-bottom: 22px; }
.back-link { background: none; border: none; padding: 0; cursor: pointer; color: var(--ink-2); font-size: calc(13px * var(--fs-scale)); text-decoration: underline; text-underline-offset: 3px; }
.back-link:hover { color: var(--red-deep); }

.ledger-hint { padding: 14px 16px; border: 1px dashed var(--line-2); color: var(--ink-2); font-size: calc(14px * var(--fs-scale)); }
.ledger-hint--err { border-color: var(--red); color: var(--red-deep); }

.detail-grid { display: grid; grid-template-columns: 300px minmax(0, 1fr); gap: 34px; align-items: start; }

.detail-side { position: sticky; top: 88px; }
.drug-photo { border: 1px solid var(--line); border-radius: 2px; overflow: hidden; background: var(--paper); }
.drug-photo img { display: block; width: 100%; height: auto; }
.drug-photo__cap { display: block; padding: 6px 10px; background: var(--ink); color: var(--paper); font-size: calc(11px * var(--fs-scale)); letter-spacing: .03em; }
.img-src { margin: 8px 0 0; color: var(--ink-3); font-size: calc(11px * var(--fs-scale)); line-height: 1.6; }

.side-meta { margin-top: 14px; border-top: 1px solid var(--line); }
.side-meta__row { display: flex; justify-content: space-between; gap: 12px; margin: 0; padding: 8px 0; border-bottom: 1px dashed var(--line-2); font-size: calc(13px * var(--fs-scale)); }
.side-meta__row span { color: var(--ink-3); }
.side-meta__row b { font-weight: 600; color: var(--ink); text-align: right; }

.detail-title { margin: 0; font-family: var(--f-display); font-size: calc(30px * var(--fs-scale)); letter-spacing: .02em; color: var(--ink); }
.detail-sub { margin: 8px 0 0; color: var(--ink-3); font-size: calc(12px * var(--fs-scale)); }

.block-title { margin: 30px 0 6px; font-size: calc(13px * var(--fs-scale)); letter-spacing: .12em; text-transform: uppercase; color: var(--ink-3); }
.block-title::after { content: ""; display: block; height: 1px; background: var(--line); margin-top: 8px; }

.info-list { margin: 4px 0 0; }
.api-note { margin: 10px 0 12px; padding: 9px 12px; border-left: 3px solid var(--amber); background: var(--amber-wash); color: var(--ink-2); font-size: calc(12px * var(--fs-scale)); line-height: 1.7; }
.source-line { margin: 0 0 4px; font-size: calc(13px * var(--fs-scale)); line-height: 1.7; color: var(--ink-2); }
.source-line:last-child { margin-bottom: 0; }
.info-row { display: grid; grid-template-columns: 132px minmax(0, 1fr); gap: 16px; padding: 10px 0; border-bottom: 1px solid var(--line); font-size: calc(13px * var(--fs-scale)); line-height: 1.75; }
.info-row dt { color: var(--ink-3); }
.info-row dd { margin: 0; color: var(--ink-2); min-height: 1em; }
.info-row dd.multiline { white-space: pre-wrap; }

.footer-note { margin-top: 26px; padding-top: 16px; border-top: 1px solid var(--line); color: var(--ink-3); font-size: calc(12px * var(--fs-scale)); line-height: 1.8; }

@media (max-width: 860px) {
  .detail-grid { grid-template-columns: 1fr; gap: 22px; }
  .detail-side { position: static; }
  .drug-photo { max-width: 320px; }
  .detail-title { font-size: calc(24px * var(--fs-scale)); }
  .info-row { grid-template-columns: 100px minmax(0, 1fr); gap: 12px; }
}
</style>
