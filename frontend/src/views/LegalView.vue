<template>
  <section class="legal-page">
    <header class="legal-top">
      <router-link class="brand" to="/search?tab=common" aria-label="安全用药平台">
        <span class="brandmark" aria-hidden="true">安</span>
        <span class="brand__name">安全用药平台</span>
      </router-link>
      <button class="link-quiet" type="button" @click="goBack">返回</button>
    </header>

    <main class="legal-main">
      <article class="legal-sheet">
        <RegistryLine
          :items="[
            { label: '文档编号', value: doc.code },
            { label: '版本', value: 'v2.0' },
            { label: '生效日期', value: '2026-12-01' }
          ]"
          aside-label="类型"
          :aside="doc.label"
        />

        <nav class="legal-nav" aria-label="法律文档导航">
          <router-link
            v-for="item in docs"
            :key="item.key"
            :to="item.path"
            class="legal-nav__link"
            :class="{ 'is-active': item.key === docKey }"
          >
            {{ item.label }}
          </router-link>
        </nav>

        <div class="legal-body" v-html="html"></div>
      </article>
    </main>

    <p class="legal-bottom">
      本平台为用药信息辅助工具，不提供诊断、处方与治疗建议，不替代医师或药师。
    </p>
  </section>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import RegistryLine from '../components/RegistryLine.vue'
import { renderLegalMarkdown } from '../utils/markdown'
import termsMd from '../legal/terms.md?raw'
import privacyMd from '../legal/privacy.md?raw'
import sensitiveMd from '../legal/sensitive.md?raw'

const route = useRoute()
const router = useRouter()

const docs = [
  { key: 'terms', label: '用户协议', path: '/legal/terms', code: 'YA-L-0001', source: termsMd },
  { key: 'privacy', label: '隐私政策', path: '/legal/privacy', code: 'YA-L-0002', source: privacyMd },
  { key: 'sensitive', label: '敏感个人信息处理规则', path: '/legal/sensitive', code: 'YA-L-0003', source: sensitiveMd }
]

const docKey = computed(() => (route.meta.doc || 'terms'))
const doc = computed(() => docs.find((item) => item.key === docKey.value) || docs[0])
const html = computed(() => renderLegalMarkdown(doc.value.source))

function goBack() {
  if (window.history.length > 1) router.back()
  else router.push('/search?tab=common')
}
</script>

<style scoped>
.legal-page {
  min-height: 100vh;
  padding-bottom: 40px;
}

.legal-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  width: 100%;
  max-width: var(--container-wide);
  height: 72px;
  margin: 0 auto;
  padding: 0 24px;
  border-bottom: 1px solid var(--rule);
}

.legal-main {
  padding: 36px 24px 0;
}

.legal-sheet {
  width: 100%;
  max-width: 880px;
  margin: 0 auto;
  padding: 32px 44px 38px;
  background: var(--card);
  border: 1px solid var(--line-2);
  border-top: 2px solid var(--ink);
  border-radius: 3px;
}

.legal-nav {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 18px;
  margin-top: 22px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--line);
}

.legal-nav__link {
  font-size: calc(0.8125rem * var(--fs-scale));
  color: var(--ink-3);
  text-decoration: none;
  padding-bottom: 2px;
  border-bottom: 2px solid transparent;
}

.legal-nav__link:hover {
  color: var(--ink);
}

.legal-nav__link.is-active {
  color: var(--red);
  border-bottom-color: var(--red);
  font-weight: 500;
}

.legal-body {
  margin-top: 22px;
  font-size: calc(0.9375rem * var(--fs-scale));
  line-height: 1.9;
  color: var(--ink-2);
  word-break: break-word;
}

.legal-body :deep(h1) {
  font-size: clamp(1.6rem, 2.6vw, 2.1rem);
  line-height: 1.3;
  color: var(--ink);
  margin: 0 0 12px;
}

.legal-body :deep(h2) {
  font-size: calc(1.125rem * var(--fs-scale));
  color: var(--ink);
  margin: 26px 0 10px;
  padding-bottom: 6px;
  border-bottom: 1px solid var(--line);
}

.legal-body :deep(h3) {
  font-size: calc(1rem * var(--fs-scale));
  color: var(--ink);
  margin: 18px 0 8px;
}

.legal-body :deep(p) {
  margin: 0 0 10px;
}

.legal-body :deep(ul),
.legal-body :deep(ol) {
  margin: 6px 0 12px;
  padding-left: 22px;
}

.legal-body :deep(li) {
  margin: 4px 0;
}

.legal-body :deep(strong) {
  color: var(--ink);
  font-weight: 600;
}

.legal-body :deep(hr) {
  border: 0;
  border-top: 1px dashed var(--line-2);
  margin: 20px 0;
}

.legal-body :deep(table) {
  width: 100%;
  border-collapse: collapse;
  margin: 12px 0 16px;
  font-size: calc(0.8125rem * var(--fs-scale));
}

.legal-body :deep(th),
.legal-body :deep(td) {
  border: 1px solid var(--line-2);
  padding: 8px 10px;
  text-align: left;
  vertical-align: top;
  line-height: 1.7;
}

.legal-body :deep(th) {
  background: var(--paper-2);
  color: var(--ink);
  font-weight: 600;
}

.legal-body :deep(a) {
  color: var(--red);
  text-decoration: underline;
}

.legal-bottom {
  max-width: 880px;
  margin: 22px auto 0;
  padding: 0 24px;
  font-size: calc(0.6875rem * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-3);
  text-align: center;
}

@media (max-width: 767px) {
  .legal-top {
    height: 60px;
    padding: 0 16px;
  }

  .legal-main {
    padding: 20px 16px 0;
  }

  .legal-sheet {
    padding: 22px 18px 26px;
  }

  .legal-body :deep(table) {
    display: block;
    overflow-x: auto;
  }
}
</style>