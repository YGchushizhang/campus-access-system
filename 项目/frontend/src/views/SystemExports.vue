<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="page-title">导出审计</div>
        <div class="page-desc">每次查询结果导出均记录导出人、导出时间、查询条件、条数、方式与文件，管理员可查询全部导出记录并下载核对，导出留痕率 100%</div>
      </div>
    </div>

    <div class="panel panel-tight">
      <div class="toolbar">
        <el-input v-model="filters.userName" placeholder="导出人（姓名/账号）" clearable style="width: 180px" />
        <el-select v-model="filters.mode" placeholder="导出方式" clearable style="width: 120px">
          <el-option label="同步导出" value="SYNC" />
          <el-option label="异步导出" value="ASYNC" />
        </el-select>
        <el-select v-model="filters.status" placeholder="任务状态" clearable style="width: 120px">
          <el-option label="生成中" value="RUNNING" />
          <el-option label="已完成" value="SUCCESS" />
          <el-option label="失败" value="FAILED" />
        </el-select>
        <el-date-picker
          v-model="timeRange"
          type="datetimerange"
          value-format="YYYY-MM-DD HH:mm:ss"
          range-separator="~"
          start-placeholder="开始时间"
          end-placeholder="结束时间"
          style="width: 360px"
        />
        <el-button type="primary" @click="handleQuery"><el-icon><Search /></el-icon>查询</el-button>
        <el-button @click="reset">重置</el-button>
      </div>
    </div>

    <div class="panel">
      <el-table :data="rows" v-loading="loading" border stripe size="small" style="width: 100%">
        <el-table-column prop="id" label="任务ID" width="76" />
        <el-table-column prop="userName" label="导出人" width="150" />
        <el-table-column prop="conditionText" label="查询条件" min-width="260" show-overflow-tooltip />
        <el-table-column prop="rowCount" label="条数" width="80" />
        <el-table-column label="方式" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.mode === 'ASYNC' ? 'warning' : 'success'" effect="plain">
              {{ row.mode === 'ASYNC' ? '异步' : '同步' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'SUCCESS' ? 'success' : (row.status === 'FAILED' ? 'danger' : 'warning')">
              {{ row.status === 'SUCCESS' ? '已完成' : (row.status === 'FAILED' ? '失败' : '生成中') }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="导出时间" width="160" />
        <el-table-column prop="finishedAt" label="完成时间" width="160">
          <template #default="{ row }">{{ row.finishedAt || '—' }}</template>
        </el-table-column>
        <el-table-column prop="fileName" label="文件" width="200" show-overflow-tooltip>
          <template #default="{ row }">{{ row.fileName || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="showDetail(row)">详情</el-button>
            <el-button link type="success" size="small" :disabled="row.status !== 'SUCCESS'" @click="downloadFile(row)">下载</el-button>
            <el-button link type="warning" size="small" :disabled="row.status !== 'FAILED'" @click="retry(row)">重试</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="size"
          :page-sizes="[10, 20, 50]"
          :total="total"
          layout="total, sizes, prev, pager, next, jumper"
          background
          @size-change="handleQuery"
          @current-change="loadList"
        />
      </div>
    </div>

    <el-dialog v-model="detailVisible" title="导出任务详情" width="640px">
      <div v-if="detail">
        <el-descriptions :column="2" size="small" border>
          <el-descriptions-item label="任务ID">{{ detail.id }}</el-descriptions-item>
          <el-descriptions-item label="导出人">{{ detail.userName }}</el-descriptions-item>
          <el-descriptions-item label="导出方式">{{ detail.mode === 'ASYNC' ? '异步导出' : '同步导出' }}</el-descriptions-item>
          <el-descriptions-item label="记录条数">{{ detail.rowCount }} 条</el-descriptions-item>
          <el-descriptions-item label="状态">{{ detail.status === 'SUCCESS' ? '已完成' : (detail.status === 'FAILED' ? '失败' : '生成中') }}</el-descriptions-item>
          <el-descriptions-item label="文件">{{ detail.fileName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="提交时间">{{ detail.createdAt }}</el-descriptions-item>
          <el-descriptions-item label="完成时间">{{ detail.finishedAt || '—' }}</el-descriptions-item>
          <el-descriptions-item label="查询条件" :span="2">{{ detail.conditionText }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.errorMsg" label="失败原因" :span="2">
            <span class="text-danger">{{ detail.errorMsg }}</span>
          </el-descriptions-item>
        </el-descriptions>
        <div class="block-title" style="margin-top: 14px">导出条件 JSON</div>
        <pre class="json-box">{{ prettyConditions }}</pre>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request, { download } from '@/api/request'

const filters = reactive({ userName: '', mode: '', status: '' })
const timeRange = ref([])
const rows = ref([])
const loading = ref(false)
const page = ref(1)
const size = ref(10)
const total = ref(0)

function params() {
  const p = { page: page.value, size: size.value }
  if (filters.userName.trim()) p.userName = filters.userName.trim()
  if (filters.mode) p.mode = filters.mode
  if (filters.status) p.status = filters.status
  if (timeRange.value && timeRange.value.length === 2) {
    p.startTime = timeRange.value[0]
    p.endTime = timeRange.value[1]
  }
  return p
}

async function loadList() {
  loading.value = true
  try {
    const data = await request.get('/api/exports', { params: params() })
    rows.value = data.list || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}
function handleQuery() {
  page.value = 1
  loadList()
}
function reset() {
  filters.userName = ''
  filters.mode = ''
  filters.status = ''
  timeRange.value = []
  handleQuery()
}

const detailVisible = ref(false)
const detail = ref(null)
const prettyConditions = computed(() => {
  if (!detail.value || !detail.value.conditions) return '—'
  try {
    return JSON.stringify(JSON.parse(detail.value.conditions), null, 2)
  } catch (e) {
    return detail.value.conditions
  }
})
function showDetail(row) {
  detail.value = row
  detailVisible.value = true
}

async function downloadFile(row) {
  await download('/api/exports/' + row.id + '/download', { fallbackName: row.fileName || '通行记录导出.xlsx' })
}

async function retry(row) {
  await request.post('/api/exports/' + row.id + '/retry')
  ElMessage.success('已重新提交导出任务')
  await loadList()
}

onMounted(loadList)
</script>

<style scoped>
.block-title {
  font-weight: 700;
  color: #16304f;
  margin-bottom: 8px;
  font-size: 14px;
}

.json-box {
  background: #0f2742;
  color: #cfe6ff;
  border-radius: 8px;
  padding: 12px;
  font-size: 12px;
  line-height: 1.7;
  max-height: 220px;
  overflow: auto;
  margin: 0;
  font-family: Consolas, monospace;
}
</style>
