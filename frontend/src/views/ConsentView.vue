<template>
  <section class="consent-page">
    <header class="consent-top">
      <router-link class="brand" to="/consent" aria-label="药安鉴">
        <span class="brandmark" aria-hidden="true">安</span>
        <span class="brand__name">药安鉴</span>
      </router-link>
      <button class="link-quiet" type="button" @click="logout">退出登录</button>
    </header>

    <main class="consent-main">
      <article class="consent-sheet">
        <RegistryLine
          :items="[
            { label: '同意书编号', value: 'YA-C-0001' },
            { label: '版本', value: 'v1.0' },
            { label: '生效日期', value: '2026-11-06' }
          ]"
          aside-label="状态"
          :aside="agreed ? '已勾选' : '待勾选'"
        />

        <p class="consent-eyebrow mono">第 1 步 · 建档前单独同意</p>
        <h1 class="consent-title">采集你的过敏史前，<br />需要一次单独同意</h1>
        <p class="consent-desc">
          <span class="key">过敏史属于敏感个人信息</span>。按《个人信息保护法》要求，我们就「采集过敏史用于药品成分比对」这一具体用途单独征得你的同意——它与注册协议分开，不勾选不能进入建档。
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
            <p>只与你查询的药品成分逐项比对，不做他用、不对外提供。</p>
          </div>
          <div class="triple__cell">
            <span class="triple__no mono">03</span>
            <h3>你能控制什么</h3>
            <p>随时修改或删除单条记录；注销后 15 日内删除或匿名化。</p>
          </div>
        </div>

        <section class="policy">
          <div class="policy__head">
            <h2>敏感个人信息处理规则</h2>
            <span class="mono">v1.0 · 2026-11-06 生效</span>
          </div>

          <div class="policy__section">
            <h3>一、处理目的与必要性</h3>
            <p>仅用于将你录入的过敏原与你查询的药品成分进行自动比对，并据此生成风险提示。不用于广告投放、用户画像，不向第三方提供。</p>
          </div>
          <div class="policy__section">
            <h3>二、保存期限与删除</h3>
            <p>保存至你主动删除或注销账号。注销后 15 日内完成删除或匿名化处理，并可申请删除凭证。</p>
          </div>
          <div class="policy__section">
            <h3>三、你的权利</h3>
            <p>可随时查看、更正、删除任一条过敏记录，也可在「工具 → 同意记录」中撤回本次同意；撤回后不影响撤回前已完成的处理。</p>
          </div>
        </section>

        <div class="sign">
          <label class="check">
            <input v-model="agreed" type="checkbox" />
            <span>我已阅读并同意《敏感个人信息处理规则》v1.0，并知悉过敏史将用于药品成分比对。</span>
          </label>
          <div class="sign__line">
            <span class="mono">签署位</span>
            <span class="sign__dash" aria-hidden="true"></span>
            <span class="mono">{{ agreed ? `已勾选 · ${today}` : '未勾选' }}</span>
          </div>
        </div>

        <p v-if="!agreed" class="note note--medium" style="margin-top: 16px">
          <span>请先勾选上方同意，才能开始建档（这是法规要求，不能跳过）。</span>
        </p>

        <div class="consent-actions">
          <button class="btn btn--primary" type="button" :disabled="!agreed" @click="start">
            同意并开始建档
          </button>
          <button class="btn btn--quiet" type="button" @click="skip">暂不建档，先看看</button>
        </div>
      </article>
    </main>

    <p class="consent-bottom">
      药安鉴为用药信息辅助工具，不提供诊断、处方与治疗建议，不替代医师或药师。
    </p>
  </section>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import RegistryLine from '../components/RegistryLine.vue'
import { clearAuth } from '../stores/auth'
import { resetSession } from '../stores/session'

const router = useRouter()
const agreed = ref(localStorage.getItem('allergy.consent.v1') === '1')
const today = new Date().toISOString().slice(0, 10)

function start() {
  if (!agreed.value) return
  localStorage.setItem('allergy.consent.v1', '1')
  router.push('/profile')
}

function skip() {
  router.push('/profile')
}

function logout() {
  clearAuth()
  resetSession()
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
  font-size: 10px;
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
  font-size: 0.9375rem;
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
  font-size: 9.5px;
  letter-spacing: 0.1em;
  color: var(--ink-3);
}

.triple__cell h3 {
  margin-top: 6px;
  font-size: 1.0625rem;
}

.triple__cell p {
  margin-top: 6px;
  font-size: 0.8125rem;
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
  font-size: 1.125rem;
}

.policy__head span {
  font-size: 10px;
  letter-spacing: 0.06em;
  color: var(--ink-3);
}

.policy__section {
  padding: 16px 0;
  border-bottom: 1px solid var(--line);
}

.policy__section h3 {
  font-size: 0.9375rem;
}

.policy__section p {
  margin-top: 6px;
  max-width: 66ch;
  font-size: 0.875rem;
  line-height: 1.8;
  color: var(--ink-2);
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
  font-size: 10px;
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
  font-size: 0.6875rem;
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
