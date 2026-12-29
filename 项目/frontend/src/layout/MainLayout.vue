<template>
  <div class="layout">
    <aside class="aside">
      <div class="logo">
        <div class="logo-mark">
          <el-icon :size="22"><Lock /></el-icon>
        </div>
        <div class="logo-text">
          <div class="logo-title">校园门禁通行记录</div>
          <div class="logo-sub">查询与异常分析系统</div>
        </div>
      </div>
      <el-scrollbar class="menu-scroll">
        <el-menu
          :default-active="route.path"
          router
          background-color="transparent"
          text-color="#b9cbdf"
          active-text-color="#ffffff"
          class="side-menu"
        >
          <el-menu-item index="/dashboard" v-if="store.hasPerm('dashboard:view')">
            <el-icon><Odometer /></el-icon>
            <span>通行概览</span>
          </el-menu-item>

          <el-sub-menu index="record" v-if="store.hasPerm(['record:view', 'trace:view'])">
            <template #title>
              <el-icon><Search /></el-icon>
              <span>通行记录</span>
            </template>
            <el-menu-item index="/records" v-if="store.hasPerm('record:view')">记录查询</el-menu-item>
            <el-menu-item index="/trace" v-if="store.hasPerm('trace:view')">人员轨迹</el-menu-item>
          </el-sub-menu>

          <el-sub-menu index="anomaly" v-if="store.hasPerm(['anomaly:view', 'anomaly:rule', 'anomaly:watch'])">
            <template #title>
              <el-icon><Warning /></el-icon>
              <span>异常识别</span>
            </template>
            <el-menu-item index="/anomalies" v-if="store.hasPerm('anomaly:view')">异常待办</el-menu-item>
            <el-menu-item index="/anomaly-rules" v-if="store.hasPerm('anomaly:rule')">异常规则</el-menu-item>
            <el-menu-item index="/watchlist" v-if="store.hasPerm('anomaly:watch')">关注名单</el-menu-item>
          </el-sub-menu>

          <el-menu-item index="/ingest" v-if="store.hasPerm('ingest:view')">
            <el-icon><UploadFilled /></el-icon>
            <span>数据接入</span>
          </el-menu-item>

          <el-menu-item index="/stats" v-if="store.hasPerm('stats:view')">
            <el-icon><DataAnalysis /></el-icon>
            <span>统计分析</span>
          </el-menu-item>

          <el-sub-menu index="base" v-if="store.hasPerm(['base:point', 'base:device', 'base:person', 'base:dict'])">
            <template #title>
              <el-icon><OfficeBuilding /></el-icon>
              <span>基础信息</span>
            </template>
            <el-menu-item index="/base/org" v-if="store.hasPerm('base:point')">院系与点位</el-menu-item>
            <el-menu-item index="/base/devices" v-if="store.hasPerm('base:device')">门禁设备</el-menu-item>
            <el-menu-item index="/base/persons" v-if="store.hasPerm('base:person')">人员信息</el-menu-item>
            <el-menu-item index="/base/dict" v-if="store.hasPerm('base:dict')">字典与参数</el-menu-item>
          </el-sub-menu>

          <el-sub-menu index="system" v-if="store.hasPerm(['system:user', 'system:role', 'system:log', 'export:audit'])">
            <template #title>
              <el-icon><Setting /></el-icon>
              <span>系统管理</span>
            </template>
            <el-menu-item index="/system/users" v-if="store.hasPerm('system:user')">用户管理</el-menu-item>
            <el-menu-item index="/system/roles" v-if="store.hasPerm('system:role')">角色权限</el-menu-item>
            <el-menu-item index="/system/logs" v-if="store.hasPerm('system:log')">操作与登录日志</el-menu-item>
            <el-menu-item index="/system/exports" v-if="store.hasPerm('export:audit')">导出审计</el-menu-item>
          </el-sub-menu>
        </el-menu>
      </el-scrollbar>
      <div class="aside-foot">
        <div>模拟数据 · 教学实训</div>
        <div>SpringBoot 3 + Vue3</div>
      </div>
    </aside>

    <div class="main">
      <header class="header">
        <div class="header-left">
          <span class="header-title">{{ route.meta.title || '' }}</span>
          <span class="header-crumb muted">校园门禁通行记录查询系统</span>
        </div>
        <div class="header-right">
          <el-tag type="info" effect="plain" size="small">{{ store.user && store.user.roleName }}</el-tag>
          <el-tag v-if="store.user" :type="store.user.dataScope === 'ALL' ? 'success' : 'warning'" effect="plain" size="small">
            {{ store.user.dataScope === 'ALL' ? '全校数据' : '本院系：' + (store.user.deptName || '-') }}
          </el-tag>
          <el-tag v-if="store.user && store.user.maskEnabled" type="info" effect="plain" size="small">敏感字段脱敏</el-tag>
          <span class="header-user">
            <el-icon><User /></el-icon>
            {{ store.user && store.user.realName }}（{{ store.user && store.user.username }}）
          </span>
          <el-button type="primary" plain size="small" @click="handleLogout">
            <el-icon style="margin-right: 4px"><SwitchButton /></el-icon>退出
          </el-button>
        </div>
      </header>
      <main class="content">
        <router-view />
      </main>
    </div>
  </div>
</template>

<script setup>
import { onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const store = useUserStore()

onMounted(() => {
  store.loadOptions().catch(() => {})
})

async function handleLogout() {
  await store.logout()
  router.push('/login')
}
</script>

<style scoped>
.layout {
  display: flex;
  height: 100vh;
  width: 100%;
  overflow: hidden;
  background: var(--bg);
}

.aside {
  width: 224px;
  flex: 0 0 224px;
  display: flex;
  flex-direction: column;
  background: linear-gradient(180deg, #0e2946 0%, #123a63 55%, #0f3357 100%);
  color: #dbe7f5;
  box-shadow: 2px 0 8px rgba(9, 30, 55, 0.18);
}

.logo {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 18px 16px 14px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.logo-mark {
  width: 38px;
  height: 38px;
  border-radius: 10px;
  background: linear-gradient(135deg, #2a9d8f, #3db7a8);
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  box-shadow: 0 4px 10px rgba(42, 157, 143, 0.35);
}

.logo-title {
  font-size: 14px;
  font-weight: 700;
  color: #fff;
  letter-spacing: 0.5px;
}

.logo-sub {
  font-size: 11px;
  color: #8fb0cd;
  margin-top: 2px;
}

.menu-scroll {
  flex: 1;
  min-height: 0;
}

.side-menu {
  border-right: none;
  padding: 8px 0;
}

.side-menu :deep(.el-menu-item),
.side-menu :deep(.el-sub-menu__title) {
  height: 42px;
  line-height: 42px;
  margin: 2px 8px;
  border-radius: 8px;
  font-size: 13.5px;
}

.side-menu :deep(.el-menu-item:hover),
.side-menu :deep(.el-sub-menu__title:hover) {
  background: rgba(255, 255, 255, 0.08);
}

.side-menu :deep(.el-menu-item.is-active) {
  background: linear-gradient(90deg, rgba(42, 157, 143, 0.45), rgba(42, 157, 143, 0.12));
  font-weight: 600;
  box-shadow: inset 3px 0 0 #4fd1c5;
}

.side-menu :deep(.el-sub-menu .el-menu-item) {
  min-width: auto;
  padding-left: 46px !important;
  height: 38px;
  line-height: 38px;
  font-size: 13px;
}

.side-menu :deep(.el-sub-menu .el-menu) {
  background: transparent;
}

.aside-foot {
  padding: 10px 16px 14px;
  font-size: 11px;
  color: #7d9dbb;
  line-height: 1.7;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
}

.main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.header {
  height: 56px;
  flex: 0 0 56px;
  background: #fff;
  border-bottom: 1px solid var(--border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 18px;
  gap: 12px;
}

.header-left {
  display: flex;
  align-items: baseline;
  gap: 10px;
  min-width: 0;
}

.header-title {
  font-size: 16px;
  font-weight: 700;
  color: #16304f;
  white-space: nowrap;
}

.header-crumb {
  font-size: 12px;
  white-space: nowrap;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: nowrap;
}

.header-user {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 13px;
  color: #334155;
  white-space: nowrap;
}

.content {
  flex: 1;
  overflow: auto;
  padding: 16px;
}
</style>
