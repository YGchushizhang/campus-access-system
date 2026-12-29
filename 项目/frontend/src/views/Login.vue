<template>
  <div class="login-page">
    <div class="login-left">
      <div class="brand">
        <div class="brand-mark"><el-icon :size="30"><Lock /></el-icon></div>
        <div>
          <div class="brand-title">校园门禁通行记录查询系统</div>
          <div class="brand-sub">Campus Access Record Query System</div>
        </div>
      </div>
      <div class="intro">
        <h2>让每一次通行，都可查询、可追溯、可分析</h2>
        <p>面向保卫处、院系辅导员与学校管理层的门禁通行记录集中查询、人员轨迹还原、异常通行识别与统计分析平台。</p>
        <ul>
          <li><el-icon><Search /></el-icon> 多条件组合查询与人员轨迹时间线</li>
          <li><el-icon><Warning /></el-icon> 6 类异常通行规则识别与处置闭环</li>
          <li><el-icon><DataAnalysis /></el-icon> 多维统计分析与日报定时汇总</li>
          <li><el-icon><Lock /></el-icon> 数据范围权限、脱敏展示与导出审计</li>
        </ul>
      </div>
      <div class="left-foot">实训项目 · 模拟数据演示 · 不含真实师生个人信息</div>
    </div>

    <div class="login-right">
      <div class="login-card">
        <div class="card-title">账号登录</div>
        <div class="card-sub">请使用系统分配的账号登录</div>
        <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @keyup.enter="submit">
          <el-form-item label="账号" prop="username">
            <el-input v-model="form.username" placeholder="请输入账号" size="large" clearable>
              <template #prefix><el-icon><User /></el-icon></template>
            </el-input>
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input v-model="form.password" type="password" placeholder="请输入密码" size="large" show-password>
              <template #prefix><el-icon><Key /></el-icon></template>
            </el-input>
          </el-form-item>
          <el-form-item label="验证码" prop="captchaCode">
            <div class="captcha-row">
              <el-input v-model="form.captchaCode" placeholder="请输入验证码" size="large" maxlength="4">
                <template #prefix><el-icon><Picture /></el-icon></template>
              </el-input>
              <img v-if="captchaImage" :src="captchaImage" class="captcha-img" title="点击刷新验证码" @click="refreshCaptcha" />
            </div>
          </el-form-item>
          <el-button type="primary" size="large" class="login-btn" :loading="loading" @click="submit">登 录</el-button>
        </el-form>
        <div class="demo-box">
          <div class="demo-title">演示账号（模拟数据）</div>
          <div class="demo-grid">
            <span>系统管理员：admin / Admin@123</span>
            <span>保卫处：security / Security@123</span>
            <span>辅导员：counselor / Counselor@123</span>
            <span>管理层只读：auditor / Auditor@123</span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '@/api/request'
import { useUserStore } from '@/stores/user'
import { homePath } from '@/router'

const router = useRouter()
const route = useRoute()
const store = useUserStore()

const formRef = ref(null)
const loading = ref(false)
const captchaImage = ref('')
const form = reactive({
  username: '',
  password: '',
  captchaId: '',
  captchaCode: ''
})
const rules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
  captchaCode: [{ required: true, message: '请输入验证码', trigger: 'blur' }]
}

async function refreshCaptcha() {
  try {
    const data = await request.get('/api/auth/captcha')
    form.captchaId = data.captchaId
    form.captchaCode = ''
    captchaImage.value = data.image
  } catch (e) {
    // ignore
  }
}

async function submit() {
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }
  loading.value = true
  try {
    const data = await store.login({ ...form })
    await store.loadOptions(true).catch(() => {})
    ElMessage.success('登录成功，欢迎 ' + data.user.realName)
    const target = route.query.redirect
    if (target && typeof target === 'string' && target.startsWith('/')) {
      router.replace(target)
    } else {
      router.replace(homePath(store.perms))
    }
  } catch (e) {
    refreshCaptcha()
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  refreshCaptcha()
})
</script>

<style scoped>
.login-page {
  display: flex;
  height: 100vh;
  min-height: 640px;
  background: #eef2f8;
}

.login-left {
  flex: 1.1;
  position: relative;
  padding: 48px 56px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  color: #fff;
  background: radial-gradient(circle at 20% 10%, #2a6aa8 0%, #123a63 45%, #0b2440 100%);
  overflow: hidden;
}

.login-left::after {
  content: '';
  position: absolute;
  right: -120px;
  bottom: -140px;
  width: 420px;
  height: 420px;
  border-radius: 50%;
  border: 60px solid rgba(79, 209, 197, 0.1);
}

.brand {
  display: flex;
  align-items: center;
  gap: 12px;
  position: relative;
  z-index: 1;
}

.brand-mark {
  width: 52px;
  height: 52px;
  border-radius: 14px;
  background: linear-gradient(135deg, #2a9d8f, #4fd1c5);
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 8px 20px rgba(42, 157, 143, 0.4);
}

.brand-title {
  font-size: 20px;
  font-weight: 700;
  letter-spacing: 1px;
}

.brand-sub {
  font-size: 12px;
  color: #9fc1df;
  margin-top: 4px;
  letter-spacing: 0.5px;
}

.intro {
  position: relative;
  z-index: 1;
  max-width: 560px;
}

.intro h2 {
  font-size: 30px;
  line-height: 1.4;
  margin: 0 0 16px;
  font-weight: 700;
}

.intro p {
  color: #c3d7ea;
  line-height: 1.9;
  margin: 0 0 24px;
  font-size: 14px;
}

.intro ul {
  list-style: none;
  padding: 0;
  margin: 0;
  display: grid;
  gap: 12px;
}

.intro li {
  display: flex;
  align-items: center;
  gap: 10px;
  color: #dbe9f6;
  font-size: 14px;
}

.intro li .el-icon {
  width: 28px;
  height: 28px;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.1);
  justify-content: center;
}

.left-foot {
  color: #8fb0cd;
  font-size: 12px;
  position: relative;
  z-index: 1;
}

.login-right {
  flex: 0.9;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 32px;
}

.login-card {
  width: 100%;
  max-width: 420px;
  background: #fff;
  border-radius: 16px;
  padding: 34px 34px 24px;
  box-shadow: 0 18px 48px rgba(18, 51, 92, 0.12);
  border: 1px solid #e5ebf3;
}

.card-title {
  font-size: 22px;
  font-weight: 700;
  color: #14304f;
}

.card-sub {
  color: #8a99ab;
  font-size: 13px;
  margin: 6px 0 20px;
}

.captcha-row {
  display: flex;
  gap: 10px;
  width: 100%;
  align-items: center;
}

.captcha-img {
  height: 40px;
  width: 112px;
  border-radius: 6px;
  cursor: pointer;
  border: 1px solid #dbe3ed;
  flex-shrink: 0;
}

.login-btn {
  width: 100%;
  margin-top: 4px;
  letter-spacing: 4px;
  font-weight: 600;
}

.demo-box {
  margin-top: 20px;
  background: #f5f8fc;
  border: 1px dashed #cdd9e7;
  border-radius: 10px;
  padding: 10px 12px;
}

.demo-title {
  font-size: 12px;
  color: #5b7189;
  margin-bottom: 6px;
  font-weight: 600;
}

.demo-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 4px 10px;
  font-size: 11.5px;
  color: #6f8196;
}

@media (max-width: 960px) {
  .login-left {
    display: none;
  }
}
</style>
