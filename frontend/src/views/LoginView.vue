<template>
  <section class="login">
    <div class="login-pitch">
      <div class="brand">
        <span class="brandmark" aria-hidden="true">安</span>
        <span class="brand__txt">
          <span class="brand__name">安全用药平台</span>
          <span class="brand__en">Medication Safety</span>
        </span>
      </div>

      <p class="login-eyebrow mono">用药信息辅助 · 非诊断工具</p>

      <h1 class="login-title">
        把<em>你的过敏史</em>，<br />和<em>每一盒药</em>对起来。
      </h1>
    </div>

    <form class="login-sheet" novalidate @submit.prevent="submit">
      <div class="login-sheet__head">
        <p class="login-sheet__eyebrow mono">{{ mode === 'login' ? '登录 / SIGN IN' : '注册 / REGISTER' }}</p>
        <h2>{{ mode === 'login' ? '继续查看你的药历' : '建立一份可追溯的药历' }}</h2>
        <p class="tiny">
          {{ mode === 'login' ? '使用账号密码登录；首次使用请先注册。' : '注册后即可建立过敏档案；过敏史会单独征得同意。' }}
        </p>
      </div>

      <div class="field">
        <label class="field__label" for="username">用户名</label>
        <input
          id="username"
          v-model.trim="form.username"
          class="input"
          type="text"
          autocomplete="username"
          placeholder="请输入用户名"
        />
      </div>

      <div class="field">
        <label class="field__label" for="password">密码</label>
        <input
          id="password"
          v-model="form.password"
          class="input"
          type="password"
          :autocomplete="mode === 'login' ? 'current-password' : 'new-password'"
          :placeholder="mode === 'login' ? '请输入密码' : '至少 8 位'"
        />
      </div>

      <div v-if="mode === 'register'" class="field">
        <label class="field__label" for="confirm">确认密码</label>
        <input
          id="confirm"
          v-model="form.confirmPassword"
          class="input"
          type="password"
          autocomplete="new-password"
          placeholder="再次输入密码"
        />
      </div>

      <button class="btn btn--primary btn--block" type="submit" :disabled="loading">
        {{ loading ? '请稍候…' : mode === 'login' ? '登录' : '注册并登录' }}
      </button>

      <label class="check">
        <input v-model="agreed" type="checkbox" />
        <span>
          我已阅读并同意
          <router-link to="/legal/terms" target="_blank">《用户协议》</router-link>
          <router-link to="/legal/privacy" target="_blank">《隐私政策》</router-link>
          <router-link to="/legal/sensitive" target="_blank">《敏感个人信息处理规则》</router-link>
        </span>
      </label>
      <p v-if="!agreed" class="login-hint">勾选协议后才能继续；过敏史会在下一步单独征得同意。</p>

      <button class="login-switch" type="button" @click="mode = mode === 'login' ? 'register' : 'login'">
        {{ mode === 'login' ? '没有账号？去注册' : '已有账号？去登录' }}
      </button>

      <p class="login-legal">本平台不提供任何诊断结论，判定仅由结构化规则引擎生成。</p>
    </form>

    <div class="login-facts">
      <div class="fact">
        <span class="fact__no mono">01</span>
        <p>逐项比对有效成分与辅料，不只比药名。</p>
      </div>
      <div class="fact">
        <span class="fact__no mono">02</span>
        <p>未完成、低、中、高四级结论，每条都能追溯依据。</p>
      </div>
      <div class="fact">
        <span class="fact__no mono">03</span>
        <p>查不到时明确说「没查到 ≠ 安全」，绝不给你空欢喜。</p>
      </div>
    </div>

    <p class="login-bottom-legal">
      本产品为用药信息辅助工具，不提供诊断、处方与治疗建议，不替代医师或药师。
    </p>

    <p class="login-android">
      <a class="login-android__link" :href="androidApkUrl" download>下载安卓版（演示包）</a>
      <span>安装时需允许“未知来源应用”；演示包已放行服务器自签证书，仅用于功能演示</span>
    </p>
  </section>
</template>

<script setup>
const androidApkUrl = `${import.meta.env.BASE_URL || '/'}download/yaoanjian-demo.apk`
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { login, register } from '../api'
import { setAuth, auth } from '../stores/auth'
import { syncConsent, isHealthPath, safeRedirectPath } from '../stores/consent'

const router = useRouter()
const route = useRoute()
const mode = ref('login')
const loading = ref(false)
const agreed = ref(false)
const form = reactive({
  username: '',
  password: '',
  confirmPassword: ''
})

// 登录成功后的跳转：目标为健康页且未同意时先跳 /consent；浏览页不受限（评审 P0-4）
async function resolveNextPath() {
  const redirect = safeRedirectPath(route.query.redirect)
  if (auth.user?.roleCode === 'ADMIN') return redirect || '/admin/overview'
  const target = redirect || '/profile'
  if (!isHealthPath(target)) return target
  const view = await syncConsent()
  const agreedNow = view ? view.agreed : localStorage.getItem('allergy.consent.v1') === '1'
  if (agreedNow) return target
  return { path: '/consent', query: { redirect: target } }
}

async function submit() {
  if (!form.username || !form.password) {
    ElMessage.warning('请填写用户名和密码')
    return
  }
  if (!agreed.value) {
    ElMessage.warning('请先阅读并勾选同意相关协议')
    return
  }
  if (mode.value === 'register') {
    if (form.password.length < 8) {
      ElMessage.warning('密码至少 8 位')
      return
    }
    if (form.password !== form.confirmPassword) {
      ElMessage.warning('两次输入的密码不一致')
      return
    }
  }

  loading.value = true
  try {
    if (mode.value === 'register') {
      await register({ username: form.username, password: form.password })
    }
    const data = await login({ username: form.username, password: form.password })
    setAuth(data.token, data.user)
    router.push(await resolveNextPath())
  } catch {
    // 错误提示由 http 拦截器统一弹出，这里仅避免未处理的 Promise 拒绝
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login {
  display: grid;
  grid-template-columns: minmax(0, 1.2fr) minmax(360px, 0.85fr);
  grid-template-areas:
    "pitch sheet"
    "facts sheet"
    "legal sheet";
  grid-template-rows: auto 1fr auto;
  column-gap: 72px;
  width: 100%;
  max-width: var(--container);
  min-height: 100vh;
  margin: 0 auto;
  padding: 56px 40px 40px;
}

.login-pitch {
  grid-area: pitch;
  max-width: 640px;
  padding-top: 8px;
}

.login-eyebrow {
  margin-top: 40px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--line);
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.16em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.login-title {
  margin-top: 20px;
  font-size: clamp(2.2rem, 3.8vw, 3.4rem);
  font-weight: 600;
  line-height: 1.2;
}

.login-title em {
  position: relative;
  font-style: normal;
  white-space: nowrap;
}

.login-title em::after {
  content: "";
  position: absolute;
  left: -2px;
  right: -2px;
  bottom: 0.08em;
  height: 0.3em;
  background: rgba(179, 46, 36, 0.16);
  z-index: -1;
}

.login-facts {
  grid-area: facts;
  align-self: end;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0;
  max-width: 680px;
  margin-top: 44px;
  border-top: 1px solid var(--line);
}

.fact {
  display: flex;
  flex-direction: column;
  gap: 10px;
  align-items: flex-start;
  padding: 16px 16px 0 0;
}

.fact + .fact {
  padding-left: 16px;
  border-left: 1px solid var(--line);
}

.fact__no {
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.1em;
  color: var(--ink-3);
}

.fact p {
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-2);
}

.login-bottom-legal {
  grid-area: legal;
  align-self: end;
  max-width: 620px;
  padding-top: 18px;
  font-family: var(--f-mono);
  font-size: calc(10px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-3);
}

.login-sheet {
  grid-area: sheet;
  align-self: center;
  justify-self: end;
  width: 100%;
  max-width: 420px;
  padding: 30px 28px 28px;
  background: var(--card);
  border: 1px solid var(--line-2);
  border-top: 2px solid var(--ink);
}

.login-sheet__head {
  margin-bottom: 22px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--line);
}

.login-sheet__eyebrow {
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.16em;
  color: var(--ink-3);
}

.login-sheet__head h2 {
  margin-top: 8px;
  font-size: calc(1.5rem * var(--fs-scale));
  line-height: 1.35;
}

.login-sheet__head .tiny {
  margin-top: 6px;
}

.login-sheet .field {
  margin-bottom: 16px;
}

.login-sheet .btn {
  margin-top: 6px;
}

.login-sheet .check {
  margin-top: 16px;
}

.login-sheet .check a {
  color: var(--red);
  text-decoration: underline;
  text-underline-offset: 3px;
}

.login-hint {
  margin-top: 8px;
  font-size: calc(11.5px * var(--fs-scale));
  line-height: 1.6;
  color: var(--ink-3);
}

.login-switch {
  margin-top: 18px;
  padding: 0;
  border: 0;
  background: none;
  color: var(--red);
  font-size: calc(12px * var(--fs-scale));
  text-decoration: underline;
  text-underline-offset: 3px;
  cursor: pointer;
}

.login-legal {
  margin-top: 14px;
  font-family: var(--f-mono);
  font-size: calc(9.5px * var(--fs-scale));
  line-height: 1.6;
  color: var(--ink-3);
}

@media (max-width: 1023px) {
  .login {
    grid-template-columns: minmax(0, 1.05fr) minmax(330px, 0.95fr);
    column-gap: 40px;
    padding: 36px 28px;
  }

  .login-sheet {
    padding: 26px 22px;
  }
}

@media (max-width: 767px) {
  .login {
    display: flex;
    flex-direction: column;
    gap: 26px;
    min-height: 100vh;
    padding: 24px 18px 32px;
  }

  .login-eyebrow {
    margin-top: 26px;
  }

  .login-title {
    font-size: calc(2rem * var(--fs-scale));
  }

  .login-sheet {
    max-width: none;
    justify-self: stretch;
    padding: 22px 18px;
    order: 2;
  }

  .login-facts {
    grid-template-columns: minmax(0, 1fr);
    margin-top: 4px;
    order: 3;
  }

  .fact {
    flex-direction: row;
    align-items: center;
    padding: 12px 0;
  }

  .fact + .fact {
    padding-left: 0;
    border-left: 0;
    border-top: 1px solid var(--line);
  }

  .login-bottom-legal {
    order: 4;
  }
}

.login-android {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
  margin: 8px 0 0;
  font-size: calc(12px * var(--fs-scale));
  color: var(--ink-3);
}

.login-android__link {
  display: inline-flex;
  align-items: center;
  padding: 6px 14px;
  border: 1px solid var(--line-2);
  border-radius: 999px;
  background: var(--card);
  color: var(--ink-2);
  text-decoration: none;
}

.login-android__link:hover {
  border-color: var(--red);
  color: var(--red-deep);
}
</style>