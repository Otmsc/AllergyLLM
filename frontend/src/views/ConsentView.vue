<template>
  <section class="consent-page">
    <header class="consent-top">
      <router-link class="brand" to="/consent" aria-label="安全用药平台">
        <span class="brandmark" aria-hidden="true">安</span>
        <span class="brand__name">安全用药平台</span>
      </router-link>
      <button class="link-quiet" type="button" @click="logout">退出登录</button>
    </header>

    <main class="consent-main">
      <article class="consent-sheet">
        <RegistryLine
          :items="[
            { label: '同意书编号', value: 'YA-C-0001' },
            { label: '版本', value: 'v2.0' },
            { label: '生效日期', value: '2026-12-01' }
          ]"
          aside-label="状态"
          :aside="statusText"
        />

        <p class="consent-eyebrow mono">第 1 步 · 建档前单独同意</p>
        <h1 class="consent-title">采集你的过敏史前，<br />需要一次单独同意</h1>
        <p class="consent-desc">
          <span class="key">过敏史属于敏感个人信息</span>。按《个人信息保护法》要求，我们就「采集过敏史用于药品成分比对」这一具体用途单独征得你的同意——它与注册协议分开，不勾选不能进入建档。同意记录保存在服务端并版本化，你可随时撤回。
        </p>

        <div class="triple">
          <div class="triple__cell">
            <span class="triple__no mono">01</span>
            <h3>采集什么</h3>
            <p>过敏原、反应表现、严重程度、是否医生确认。</p>
          </div>
          <div class="triple__cell">
            <span class="triple__no mono">02</span>
            <h3>用来做什么</h3>
            <p>只与你查询的药品成分逐项比对，不做广告与画像；外发字段见下方披露。</p>
          </div>
          <div class="triple__cell">
            <span class="triple__no mono">03</span>
            <h3>你能控制什么</h3>
            <p>随时修改或删除单条记录；注销时立即删除健康数据并匿名化账号。</p>
          </div>
        </div>

        <section class="policy">
          <div class="policy__head">
            <h2>敏感个人信息处理规则</h2>
            <span class="mono">v2.0 · 2026-12-01 生效</span>
          </div>

          <div class="policy__section">
            <h3>一、处理目的与必要性</h3>
            <p>仅用于将你录入的过敏原与你查询的药品成分进行自动比对，并据此生成风险提示。不用于广告投放、用户画像。除下方「第三方处理者」披露的最小必要字段外，不向任何第三方提供你的个人信息。</p>
          </div>
          <div class="policy__section">
            <h3>二、保存期限与删除</h3>
            <p>健康数据保存至你主动删除或注销账号。注销时立即删除健康数据并匿名化账号，不可恢复。AI 对话审计记录保留 90 天后自动清理。</p>
          </div>
          <div class="policy__section">
            <h3>三、第三方处理者（委托处理）</h3>
            <p>为实现 AI 对话与检索，下列处理者仅接收最小必要字段，不会收到你的反应描述与备注原文：</p>
            <ul class="policy__list">
              <li><b>DeepSeek</b>（对话与解释）：仅发送药名、结构化风险结论、过敏原标准名与严重度码。</li>
              <li><b>SiliconFlow</b>（向量化）：仅发送用于向量化的文本。</li>
              <li><b>博查 / Bing</b>（联网检索）：仅发送检索查询词。</li>
            </ul>
          </div>
          <div class="policy__section">
            <h3>四、你的权利与撤回</h3>
            <p>可随时查看、更正、删除任一条过敏记录，也可导出你的全部个人数据；导出与注销入口均在「工具」面板。</p>
          </div>
        </section>

        <p class="consent-links tiny">
          完整条款：
          <router-link to="/legal/terms">《用户协议》</router-link>
          <router-link to="/legal/privacy">《隐私政策》</router-link>
          <router-link to="/legal/sensitive">《敏感个人信息处理规则》</router-link>
        </p>

        <div class="sign">
          <label class="check">
            <input v-model="agreed" type="checkbox" :disabled="serverAgreed" />
            <span>我已阅读并同意《敏感个人信息处理规则》v2.0，并知悉过敏史将用于药品成分比对。</span>
          </label>
          <div class="sign__line">
            <span class="mono">签署位</span>
            <span class="sign__dash" aria-hidden="true"></span>
            <span class="mono">{{ agreed ? `已勾选 · ${today}` : '未勾选' }}</span>
          </div>
        </div>

        <p v-if="serverAgreed" class="note note--low" style="margin-top: 16px">
          <span>你已完成单独同意（{{ consent.version || 'v2.0' }}）。</span>
        </p>
        <p v-else-if="!agreed" class="note note--medium" style="margin-top: 16px">
          <span>请先勾选上方同意，才能开始建档（这是法规要求，不能跳过）。</span>
        </p>

        <div class="consent-actions">
          <button class="btn btn--primary" type="button" :disabled="!agreed || submitting" @click="start">
            {{ serverAgreed ? '进入我的档案' : submitting ? '正在记录同意…' : '同意并开始建档' }}
          </button>
          <button class="btn btn--quiet" type="button" @click="skip">暂不建档，先看看</button>
        </div>
      </article>
    </main>

    <p class="consent-bottom">
      本平台为用药信息辅助工具，不提供诊断、处方与治疗建议，不替代医师或药师。
    </p>
  </section>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import RegistryLine from '../components/RegistryLine.vue'
import { clearAuth } from '../stores/auth'
import { resetSession } from '../stores/session'
import { agreeConsent, CONSENT_VERSION } from '../api'
import { consent, applyConsentView, syncConsent, resetConsent, safeRedirectPath } from '../stores/consent'

const router = useRouter()
const route = useRoute()
const agreed = ref(localStorage.getItem('allergy.consent.v1') === '1')
const submitting = ref(false)
const today = new Date().toISOString().slice(0, 10)

const serverAgreed = computed(() => consent.synced && consent.agreed)
const statusText = computed(() => {
  if (serverAgreed.value) return '已同意'
  if (consent.synced && consent.withdrawnAt) return '已撤回'
  return agreed.value ? '已勾选' : '待勾选'
})

// 进入页面时以服务端为准同步同意状态（localStorage 仅兜底）
onMounted(async () => {
  const view = await syncConsent()
  if (view?.agreed) agreed.value = true
})

async function start() {
  if (!agreed.value || submitting.value) return
  const target = safeRedirectPath(route.query.redirect) || '/profile'
  // 已同意：直接进入，不重复落库
  if (serverAgreed.value) {
    router.push(target)
    return
  }
  submitting.value = true
  try {
    // 先调服务端 POST consent，成功后再写 localStorage 镜像（键保留兼容）
    const view = await agreeConsent(CONSENT_VERSION)
    applyConsentView(view)
    agreed.value = true
    ElMessage.success('已记录你的单独同意')
    router.push(target)
  } catch {
    // 错误提示由 http 拦截器统一弹出
  } finally {
    submitting.value = false
  }
}

function skip() {
  // 只读浏览，不进入建档页，也不写同意标记
  router.push('/search?tab=common')
}

function logout() {
  clearAuth()
  resetSession()
  resetConsent()
  router.push('/login')
}
</script>

<style scoped>
.consent-page {
  min-height: 100vh;
  padding-bottom: 40px;
}

.consent-top {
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

.consent-main {
  padding: 36px 24px 0;
}

.consent-sheet {
  width: 100%;
  max-width: 880px;
  margin: 0 auto;
  padding: 32px 44px 38px;
  background: var(--card);
  border: 1px solid var(--line-2);
  border-top: 2px solid var(--ink);
  border-radius: 3px;
}

.consent-eyebrow {
  display: inline-flex;
  margin-top: 26px;
  padding-bottom: 6px;
  border-bottom: 1px solid var(--line);
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.14em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.consent-title {
  margin-top: 16px;
  font-size: clamp(1.9rem, 3vw, 2.5rem);
  line-height: 1.28;
}

.consent-desc {
  margin-top: 16px;
  max-width: 68ch;
  font-size: calc(0.9375rem * var(--fs-scale));
  line-height: 1.85;
  color: var(--ink-2);
}

.key {
  background: rgba(179, 46, 36, 0.12);
  font-weight: 500;
  color: var(--ink);
}

.triple {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0;
  margin-top: 26px;
  border-top: 1px solid var(--line);
}

.triple__cell {
  padding: 18px 18px 0 0;
  border: 0;
  border-radius: 0;
  background: none;
}

.triple__cell + .triple__cell {
  padding-left: 18px;
  border-left: 1px solid var(--line);
}

.triple__no {
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.1em;
  color: var(--ink-3);
}

.triple__cell h3 {
  margin-top: 6px;
  font-size: calc(1.0625rem * var(--fs-scale));
}

.triple__cell p {
  margin-top: 6px;
  font-size: calc(0.8125rem * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-3);
}

.policy {
  margin-top: 28px;
}

.policy__head {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px 20px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--line-2);
}

.policy__head h2 {
  font-size: calc(1.125rem * var(--fs-scale));
}

.policy__head span {
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.06em;
  color: var(--ink-3);
}

.policy__section {
  padding: 16px 0;
  border-bottom: 1px solid var(--line);
}

.policy__section h3 {
  font-size: calc(0.9375rem * var(--fs-scale));
}

.policy__section p {
  margin-top: 6px;
  max-width: 66ch;
  font-size: calc(0.875rem * var(--fs-scale));
  line-height: 1.8;
  color: var(--ink-2);
}

.policy__list {
  margin: 8px 0 0;
  padding-left: 20px;
  max-width: 66ch;
}

.policy__list li {
  margin: 4px 0;
  font-size: calc(0.875rem * var(--fs-scale));
  line-height: 1.8;
  color: var(--ink-2);
}

.consent-links {
  margin-top: 16px;
}

.consent-links a {
  color: var(--red);
  text-decoration: underline;
  text-underline-offset: 3px;
  margin-right: 6px;
}

.sign {
  margin-top: 26px;
  padding: 18px;
  border: 1px dashed var(--line-2);
  border-radius: 2px;
  background: var(--paper-2);
}

.sign__line {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 16px;
}

.sign__line .mono {
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.08em;
  color: var(--ink-3);
}

.sign__dash {
  flex: 1;
  height: 1px;
  border-top: 1px dashed var(--rule-strong);
}

.consent-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 18px;
  margin-top: 26px;
  padding-top: 22px;
  border-top: 1px solid var(--rule-ink);
}

.consent-actions .btn--primary {
  min-width: 220px;
}

.consent-bottom {
  max-width: 880px;
  margin: 22px auto 0;
  padding: 0 24px;
  font-size: calc(0.6875rem * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-3);
  text-align: center;
}

@media (max-width: 767px) {
  .consent-top {
    height: 60px;
    padding: 0 16px;
  }

  .consent-main {
    padding: 20px 16px 0;
  }

  .consent-sheet {
    padding: 22px 18px 26px;
  }

  .consent-eyebrow {
    margin-top: 22px;
  }

  .triple {
    grid-template-columns: minmax(0, 1fr);
    gap: 10px;
  }

  .triple__cell,
  .triple__cell + .triple__cell {
    padding: 14px 0;
  }

  .triple__cell + .triple__cell {
    border-left: 0;
    border-top: 1px solid var(--line);
  }

  .consent-actions {
    position: sticky;
    bottom: 0;
    margin: 22px -18px -26px;
    padding: 14px 18px calc(14px + env(safe-area-inset-bottom));
    background: var(--paper);
    border-top: 1px solid var(--line);
    border-radius: 0;
  }

  .consent-actions .btn {
    flex: 1;
    min-width: 0;
  }

  .consent-bottom {
    padding: 0 16px;
  }
}
</style>
