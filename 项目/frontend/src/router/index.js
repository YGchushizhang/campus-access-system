import { createRouter, createWebHistory } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/Login.vue'),
    meta: { title: '登录' }
  },
  {
    path: '/',
    component: () => import('@/layout/MainLayout.vue'),
    children: [
      { path: '', redirect: '/dashboard' },
      { path: 'dashboard', name: 'Dashboard', component: () => import('@/views/Dashboard.vue'), meta: { title: '通行概览', perm: 'dashboard:view' } },
      { path: 'records', name: 'Records', component: () => import('@/views/Records.vue'), meta: { title: '通行记录查询', perm: 'record:view' } },
      { path: 'trace', name: 'Trace', component: () => import('@/views/Trace.vue'), meta: { title: '人员轨迹查询', perm: 'trace:view' } },
      { path: 'anomalies', name: 'Anomalies', component: () => import('@/views/Anomalies.vue'), meta: { title: '异常待办', perm: 'anomaly:view' } },
      { path: 'anomaly-rules', name: 'AnomalyRules', component: () => import('@/views/AnomalyRules.vue'), meta: { title: '异常规则配置', perm: 'anomaly:rule' } },
      { path: 'watchlist', name: 'Watchlist', component: () => import('@/views/Watchlist.vue'), meta: { title: '关注名单管理', perm: 'anomaly:watch' } },
      { path: 'ingest', name: 'Ingest', component: () => import('@/views/Ingest.vue'), meta: { title: '数据接入中心', perm: 'ingest:view' } },
      { path: 'stats', name: 'Stats', component: () => import('@/views/Stats.vue'), meta: { title: '统计分析', perm: 'stats:view' } },
      { path: 'base/org', name: 'BaseOrg', component: () => import('@/views/BaseOrg.vue'), meta: { title: '院系与门禁点位', perm: 'base:point' } },
      { path: 'base/devices', name: 'BaseDevices', component: () => import('@/views/BaseDevices.vue'), meta: { title: '门禁设备台账', perm: 'base:device' } },
      { path: 'base/persons', name: 'BasePersons', component: () => import('@/views/BasePersons.vue'), meta: { title: '人员信息管理', perm: 'base:person' } },
      { path: 'base/dict', name: 'BaseDict', component: () => import('@/views/BaseDict.vue'), meta: { title: '数据字典与参数', perm: 'base:dict' } },
      { path: 'system/users', name: 'SystemUsers', component: () => import('@/views/SystemUsers.vue'), meta: { title: '用户管理', perm: 'system:user' } },
      { path: 'system/roles', name: 'SystemRoles', component: () => import('@/views/SystemRoles.vue'), meta: { title: '角色权限配置', perm: 'system:role' } },
      { path: 'system/logs', name: 'SystemLogs', component: () => import('@/views/SystemLogs.vue'), meta: { title: '操作与登录日志', perm: 'system:log' } },
      { path: 'system/exports', name: 'SystemExports', component: () => import('@/views/SystemExports.vue'), meta: { title: '导出审计', perm: 'export:audit' } },
      { path: '403', name: 'Forbidden', component: () => import('@/views/Forbidden.vue'), meta: { title: '无权限' } }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

export function homePath(perms) {
  const candidates = [
    ['/dashboard', 'dashboard:view'],
    ['/stats', 'stats:view'],
    ['/records', 'record:view'],
    ['/ingest', 'ingest:view']
  ]
  for (const [path, perm] of candidates) {
    if (perms.includes(perm)) return path
  }
  return '/403'
}

router.beforeEach(async (to) => {
  const store = useUserStore()
  if (to.path === '/login') {
    if (store.token) return homePath(store.perms)
    return true
  }
  if (!store.token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (!store.user || !store.perms || store.perms.length === 0) {
    try {
      await store.loadMe()
    } catch (e) {
      store.clear()
      return { path: '/login' }
    }
  }
  if (to.meta && to.meta.perm && !store.hasPerm(to.meta.perm)) {
    ElMessage.warning('无权限访问该页面：' + (to.meta.title || ''))
    return { path: '/403' }
  }
  if (to.meta && to.meta.title) {
    document.title = to.meta.title + ' - 校园门禁通行记录查询系统'
  }
  return true
})

export default router
