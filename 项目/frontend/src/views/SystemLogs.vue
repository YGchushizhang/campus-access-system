<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="page-title">操作与登录日志</div>
        <div class="page-desc">查询、导出、权限与数据范围变更、规则修改、人员导入等操作均留痕；日志不可删除与修改，非管理员不可见本页</div>
      </div>
    </div>

    <div class="panel">
      <el-tabs v-model="tab" @tab-change="onTabChange">
        <!-- 操作日志 -->
        <el-tab-pane label="操作日志" name="operation">
          <div class="toolbar" style="margin-bottom: 12px">
            <el-select v-model="opFilters.logType" placeholder="日志类型" clearable style="width: 150px">
              <el-option v-for="(label, key) in logTypeNames" :key="key" :label="label" :value="key" />
            </el-select>
            <el-select v-model="opFilters.result" placeholder="结果" clearable style="width: 110px">
              <el-option label="成功" value="SUCCESS" />
              <el-option label="失败" value="FAIL" />
              <el-option label="拒绝" value="DENIED" />
            </el-select>
            <el-input v-model="opFilters.operator" placeholder="操作人账号 / 姓名" clearable style="width: 160px" />
            <el-input v-model="opFilters.keyword" placeholder="操作内容关键字" clearable style="width: 170px" />
            <el-date-picker
              v-model="opTimeRange"
              type="datetimerange"
              value-format="YYYY-MM-DD HH:mm:ss"
              range-separator="~"
              start-placeholder="开始时间"
              end-placeholder="结束时间"
              style="width: 360px"
            />
            <el-button type="primary" @click="queryOp"><el-icon><Search /></el-icon>查询</el-button>
            <el-button @click="resetOp">重置</el-button>
            <el-button v-if="store.hasPerm('system:log:export')" type="success" plain @click="exportOp">
              <el-icon><Download /></el-icon>导出操作日志
            </el-button>
          </div>
          <el-table :data="opRows" v-loading="opLoading" border stripe size="small" style="width: 100%">
            <el-table-column prop="createdAt" label="时间" width="160" />
            <el-table-column prop="username" label="账号" width="100">
              <template #default="{ row }">{{ row.username || '设备/系统' }}</template>
            </el-table-column>
            <el-table-column prop="realName" label="姓名" width="100">
              <template #default="{ row }">{{ row.realName || '—' }}</template>
            </el-table-column>
            <el-table-column label="类型" width="110">
              <template #default="{ row }">{{ logTypeNames[row.logType] || row.logType }}</template>
            </el-table-column>
            <el-table-column prop="module" label="模块" width="100" />
            <el-table-column prop="content" label="内容" min-width="250" show-overflow-tooltip />
            <el-table-column label="请求" width="170" show-overflow-tooltip>
              <template #default="{ row }"><span class="mono" style="font-size: 12px">{{ row.method }} {{ row.url }}</span></template>
            </el-table-column>
            <el-table-column prop="ip" label="IP" width="120" />
            <el-table-column label="结果" width="80">
              <template #default="{ row }">
                <el-tag size="small" :type="row.result === 'SUCCESS' ? 'success' : (row.result === 'DENIED' ? 'warning' : 'danger')">
                  {{ row.result === 'SUCCESS' ? '成功' : (row.result === 'DENIED' ? '拒绝' : '失败') }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="costMs" label="耗时(ms)" width="82">
              <template #default="{ row }">{{ row.costMs ?? '—' }}</template>
            </el-table-column>
          </el-table>
          <div class="pager">
            <el-pagination
              v-model:current-page="opPage"
              v-model:page-size="opSize"
              :page-sizes="[10, 20, 50]"
              :total="opTotal"
              layout="total, sizes, prev, pager, next, jumper"
              background
              @size-change="queryOp"
              @current-change="loadOp"
            />
          </div>
        </el-tab-pane>

        <!-- 登录日志 -->
        <el-tab-pane label="登录日志" name="login">
          <div class="toolbar" style="margin-bottom: 12px">
            <el-input v-model="loginFilters.username" placeholder="账号 / 姓名" clearable style="width: 180px" />
            <el-select v-model="loginFilters.success" placeholder="结果" clearable style="width: 120px">
              <el-option label="成功" :value="1" />
              <el-option label="失败" :value="0" />
            </el-select>
            <el-date-picker
              v-model="loginTimeRange"
              type="datetimerange"
              value-format="YYYY-MM-DD HH:mm:ss"
              range-separator="~"
              start-placeholder="开始时间"
              end-placeholder="结束时间"
              style="width: 360px"
            />
            <el-button type="primary" @click="queryLogin"><el-icon><Search /></el-icon>查询</el-button>
            <el-button @click="resetLogin">重置</el-button>
            <el-button v-if="store.hasPerm('system:log:export')" type="success" plain @click="exportLogin">
              <el-icon><Download /></el-icon>导出登录日志
            </el-button>
          </div>
          <el-table :data="loginRows" v-loading="loginLoading" border stripe size="small" style="width: 100%">
            <el-table-column prop="createdAt" label="时间" width="170" />
            <el-table-column prop="username" label="账号" width="140" />
            <el-table-column prop="realName" label="姓名" width="130">
              <template #default="{ row }">{{ row.realName || '—' }}</template>
            </el-table-column>
            <el-table-column label="结果" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.success === 1 ? 'success' : 'danger'">{{ row.success === 1 ? '成功' : '失败' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="ip" label="IP" width="140" />
            <el-table-column prop="message" label="说明" min-width="220" />
          </el-table>
          <div class="pager">
            <el-pagination
              v-model:current-page="loginPage"
              v-model:page-size="loginSize"
              :page-sizes="[10, 20, 50]"
              :total="loginTotal"
              layout="total, sizes, prev, pager, next, jumper"
              background
              @size-change="queryLogin"
              @current-change="loadLogin"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request, { download } from '@/api/request'
import { useUserStore } from '@/stores/user'

const store = useUserStore()
const tab = ref('operation')

const logTypeNames = {
  QUERY: '查询',
  EXPORT: '导出',
  PERM_CHANGE: '权限变更',
  SCOPE_CHANGE: '数据范围变更',
  RULE_CHANGE: '规则修改',
  RULE_EVENT: '规则事件',
  PERSON_IMPORT: '人员导入',
  PERSON_EXPORT: '人员导出',
  PERSON_CHANGE: '人员维护',
  RECORD_IMPORT: '记录导入',
  ANOMALY_HANDLE: '异常处置',
  DATA_CLAIM: '认领/作废',
  WATCH_CHANGE: '名单变更',
  BASE: '基础信息',
  AUTH: '越权访问'
}

// 操作日志
const opFilters = reactive({ logType: '', result: '', operator: '', keyword: '' })
const opTimeRange = ref([])
const opRows = ref([])
const opLoading = ref(false)
const opPage = ref(1)
const opSize = ref(10)
const opTotal = ref(0)

function opParams(withPaging = true) {
  const p = {}
  if (opFilters.logType) p.logType = opFilters.logType
  if (opFilters.result) p.result = opFilters.result
  if (opFilters.operator.trim()) p.operator = opFilters.operator.trim()
  if (opFilters.keyword.trim()) p.keyword = opFilters.keyword.trim()
  if (opTimeRange.value && opTimeRange.value.length === 2) {
    p.startTime = opTimeRange.value[0]
    p.endTime = opTimeRange.value[1]
  }
  if (withPaging) {
    p.page = opPage.value
    p.size = opSize.value
  }
  return p
}
async function loadOp() {
  opLoading.value = true
  try {
    const data = await request.get('/api/logs/operation', { params: opParams(true) })
    opRows.value = data.list || []
    opTotal.value = data.total || 0
  } finally {
    opLoading.value = false
  }
}
function queryOp() {
  opPage.value = 1
  loadOp()
}
function resetOp() {
  opFilters.logType = ''
  opFilters.result = ''
  opFilters.operator = ''
  opFilters.keyword = ''
  opTimeRange.value = []
  queryOp()
}
async function exportOp() {
  await download('/api/logs/operation/export', { params: opParams(false), fallbackName: '操作日志.xlsx' })
  ElMessage.success('操作日志已导出')
}

// 登录日志
const loginFilters = reactive({ username: '', success: '' })
const loginTimeRange = ref([])
const loginRows = ref([])
const loginLoading = ref(false)
const loginPage = ref(1)
const loginSize = ref(10)
const loginTotal = ref(0)

function loginParams(withPaging = true) {
  const p = {}
  if (loginFilters.username.trim()) p.username = loginFilters.username.trim()
  if (loginFilters.success !== '' && loginFilters.success !== null) p.success = loginFilters.success
  if (loginTimeRange.value && loginTimeRange.value.length === 2) {
    p.startTime = loginTimeRange.value[0]
    p.endTime = loginTimeRange.value[1]
  }
  if (withPaging) {
    p.page = loginPage.value
    p.size = loginSize.value
  }
  return p
}
async function loadLogin() {
  loginLoading.value = true
  try {
    const data = await request.get('/api/logs/login', { params: loginParams(true) })
    loginRows.value = data.list || []
    loginTotal.value = data.total || 0
  } finally {
    loginLoading.value = false
  }
}
function queryLogin() {
  loginPage.value = 1
  loadLogin()
}
function resetLogin() {
  loginFilters.username = ''
  loginFilters.success = ''
  loginTimeRange.value = []
  queryLogin()
}
async function exportLogin() {
  await download('/api/logs/login/export', { params: loginParams(false), fallbackName: '登录日志.xlsx' })
  ElMessage.success('登录日志已导出')
}

function onTabChange(name) {
  if (name === 'login') loadLogin()
  else loadOp()
}

onMounted(() => {
  loadOp()
})
</script>
