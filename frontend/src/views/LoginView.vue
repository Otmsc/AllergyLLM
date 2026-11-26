<template>
  <div class="login-page">
    <section class="login-hero">
      <span class="hero-badge">大模型 × 过敏原知识库</span>
      <h1>药物过敏风险<br />智能筛查与安全用药</h1>
      <p>
        选择健康档案、输入药品名称，规则引擎给出可追溯的风险提示；
        大模型仅提供辅助解释，不参与风险判定。
      </p>
      <div class="hero-points">
        <span>可追溯依据快照</span>
        <span>最高风险合并</span>
        <span>未命中 ≠ 安全</span>
      </div>
    </section>

    <el-card class="login-card" shadow="never">
      <el-tabs v-model="tab">
        <el-tab-pane label="登录" name="login">
          <el-form ref="loginRef" :model="loginForm" :rules="loginRules" label-position="top" @submit.prevent>
            <el-form-item label="用户名" prop="username">
              <el-input v-model="loginForm.username" placeholder="请输入用户名" autocomplete="username" />
            </el-form-item>
            <el-form-item label="密码" prop="password">
              <el-input
                v-model="loginForm.password"
                type="password"
                show-password
                placeholder="请输入密码"
                autocomplete="current-password"
                @keyup.enter="doLogin"
              />
            </el-form-item>
            <el-button type="primary" class="submit-btn" :loading="loading" @click="doLogin">登录</el-button>
          </el-form>
        </el-tab-pane>

        <el-tab-pane label="注册" name="register">
          <el-form ref="registerRef" :model="registerForm" :rules="registerRules" label-position="top" @submit.prevent>
            <el-form-item label="用户名" prop="username">
              <el-input v-model="registerForm.username" placeholder="3-50 个字符" />
            </el-form-item>
            <el-form-item label="密码" prop="password">
              <el-input v-model="registerForm.password" type="password" show-password placeholder="至少 8 位" />
            </el-form-item>
            <el-form-item label="确认密码" prop="confirmPassword">
              <el-input v-model="registerForm.confirmPassword" type="password" show-password placeholder="再次输入密码" />
            </el-form-item>
            <el-button type="primary" class="submit-btn" :loading="loading" @click="doRegister">注册并登录</el-button>
          </el-form>
        </el-tab-pane>
      </el-tabs>
      <p class="login-note">首次使用请先注册；本平台不提供任何诊断结论。</p>
    </el-card>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { login, register } from '../api'
import { setAuth } from '../stores/auth'

const router = useRouter()
const route = useRoute()
const tab = ref('login')
const loading = ref(false)
const loginRef = ref()
const registerRef = ref()

const loginForm = reactive({ username: '', password: '' })
const registerForm = reactive({ username: '', password: '', confirmPassword: '' })

const loginRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const registerRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 50, message: '用户名需为 3-50 个字符', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 8, message: '密码至少 8 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== registerForm.password) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

function afterLogin(data) {
  setAuth(data.token, data.user)
  ElMessage.success('登录成功')
  router.push(route.query.redirect || '/')
}

async function doLogin() {
  await loginRef.value.validate()
  loading.value = true
  try {
    const data = await login({ username: loginForm.username, password: loginForm.password })
    afterLogin(data)
  } finally {
    loading.value = false
  }
}

async function doRegister() {
  await registerRef.value.validate()
  loading.value = true
  try {
    await register({ username: registerForm.username, password: registerForm.password })
    const data = await login({ username: registerForm.username, password: registerForm.password })
    afterLogin(data)
  } finally {
    loading.value = false
  }
}
</script>
