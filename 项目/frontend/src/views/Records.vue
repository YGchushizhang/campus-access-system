<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="page-title">通行记录查询</div>
        <div class="page-desc">
          支持时间、人员、院系、校区、楼宇、点位、方向、通行方式与结果的组合查询；默认最近 7 天，最长查询跨度 {{ params.maxQueryDays || 90 }} 天
        </div>
      </div>
    </div>

    <div class="panel panel-tight">
      <el-form :model="filters" label-width="0" class="filter-form" @submit.prevent>
        <div class="filter-grid">
          <div class="filter-item wide">
            <span class="filter-label">通行时间</span>
            <el-date-picker
              v-model="timeRange"
              type="datetimerange"
              range-separator="~"
              start-placeholder="开始时间"
              end-placeholder="结束时间"
              value-format="YYYY-MM-DD HH:mm:ss"
              :shortcuts="shortcuts"
              style="width: 100%"
            />
          </div>
          <div class="filter-item">
            <span class="filter-label">姓名</span>
            <el-input v-model="filters.name" placeholder="姓名关键字" clearable @keyup.enter="handleQuery" />
          </div>
          <div class="filter-item">
            <span class="filter-label">学号/工号/卡号/证件号</span>
            <el-input v-model="filters.personCode" placeholder="人员标识" clearable @keyup.enter="handleQuery" />
          </div>
          <div class="filter-item">
            <span class="filter-label">院系</span>
            <el-select v-model="filters.deptId" placeholder="全部院系" clearable :disabled="deptLocked" style="width: 100%">
              <el-option v-for="d in options.depts" :key="d.id" :label="d.deptName" :value="d.id" />
            </el-select>
          </div>
          <div class="filter-item">
            <span class="filter-label">校区</span>
            <el-select v-model="filters.campusId" placeholder="全部校区" clearable style="width: 100%" @change="filters.buildingId = null; filters.pointId = null">
              <el-option v-for="c in options.campuses" :key="c.id" :label="c.campusName" :value="c.id" />
            </el-select>
          </div>
          <div class="filter-item">
            <span class="filter-label">楼宇</span>
            <el-select v-model="filters.buildingId" placeholder="全部楼宇" clearable style="width: 100%" @change="filters.pointId = null">
              <el-option v-for="b in buildingOptions" :key="b.id" :label="b.buildingName" :value="b.id" />
            </el-select>
          </div>
          <div class="filter-item">
            <span class="filter-label">门禁点位</span>
            <el-select v-model="filters.pointId" placeholder="全部点位" clearable style="width: 100%">
              <el-option v-for="p in pointOptions" :key="p.id" :label="p.pointName" :value="p.id" />
            </el-select>
          </div>
          <div class="filter-item">
            <span class="filter-label">方向</span>
            <el-select v-model="filters.direction" placeholder="全部" clearable style="width: 100%">
              <el-option v-for="i in dict('direction')" :key="i.itemCode" :label="i.itemName" :value="i.itemCode" />
            </el-select>
          </div>
          <div class="filter-item">
            <span class="filter-label">通行方式</span>
            <el-select v-model="filters.passMode" placeholder="全部" clearable style="width: 100%">
              <el-option v-for="i in dict('pass_mode')" :key="i.itemCode" :label="i.itemName" :value="i.itemCode" />
            </el-select>
          </div>
          <div class="filter-item">
            <span class="filter-label">通行结果</span>
            <el-select v-model="filters.passResult" placeholder="全部" clearable style="width: 100%">
              <el-option v-for="i in dict('pass_result')" :key="i.itemCode" :label="i.itemName" :value="i.itemCode" />
            </el-select>
          </div>
          <div class="filter-item">
            <span class="filter-label">记录状态</span>
            <el-select v-model="filters.status" placeholder="全部" clearable style="width: 100%">
              <el-option label="正常" value="NORMAL" />
              <el-option label="待认领" value="PENDING_CLAIM" />
              <el-option label="已作废" value="VOID" />
            </el-select>
          </div>
          <div class="filter-item btn-item">
            <el-button type="primary" @click="handleQuery"><el-icon><Search /></el-icon>查询</el-button>
            <el-button @click="reset"><el-icon><RefreshLeft /></el-icon>重置</el-button>
          </div>
        </div>
      </el-form>
    </div>

    <div class="panel">
      <div class="table-toolbar">
        <div class="plan-bar" v-if="store.hasPerm('record:plan')">
          <el-select v-model="planId" placeholder="常用查询方案" clearable style="width: 190px" @change="applyPlan">
            <el-option v-for="p in plans" :key="p.id" :label="(p.isDefault ? '★ ' : '') + p.name" :value="p.id" />
          </el-select>
          <el-button size="small" @click="openSavePlan"><el-icon><Star /></el-icon>保存当前条件</el-button>
          <el-button size="small" :disabled="!currentPlan" @click="setDefaultPlan">设为默认</el-button>
          <el-button size="small" :disabled="!currentPlan" @click="renamePlan">改名</el-button>
          <el-button size="small" type="danger" plain :disabled="!currentPlan" @click="deletePlan">删除</el-button>
        </div>
        <div class="table-summary">
          共 <b>{{ total }}</b> 条记录
        </div>
        <div class="table-actions">
          <el-button v-if="store.hasPerm('record:export')" type="primary" plain @click="handleExport">
            <el-icon><Download /></el-icon>导出当前结果
          </el-button>
        </div>
      </div>

      <el-table :data="rows" v-loading="loading" border stripe size="small" style="width: 100%" @sort-change="onSortChange" @row-click="(row) => openDetail(row.id)" class="record-table">
        <el-table-column prop="passTime" label="通行时间" width="158" sortable="custom" />
        <el-table-column prop="personName" label="姓名" width="92" sortable="custom">
          <template #default="{ row }">{{ row.personName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="personNo" label="人员标识" width="112" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="mono">{{ row.personNo || row.personKey || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="类别" width="68">
          <template #default="{ row }">{{ store.dictName('person_type', row.personType) || '—' }}</template>
        </el-table-column>
        <el-table-column prop="deptName" label="院系" width="100" show-overflow-tooltip>
          <template #default="{ row }">{{ row.deptName || '—' }}</template>
        </el-table-column>
        <el-table-column label="楼宇 / 点位" min-width="170" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ row.pointName }}</span>
            <span class="muted" style="font-size: 12px"> / {{ row.buildingName }}</span>
          </template>
        </el-table-column>
        <el-table-column label="方向" width="62">
          <template #default="{ row }">
            <el-tag size="small" :type="row.direction === 'IN' ? 'success' : 'info'" effect="light">
              {{ store.dictName('direction', row.direction) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="方式" width="70">
          <template #default="{ row }">{{ store.dictName('pass_mode', row.passMode) }}</template>
        </el-table-column>
        <el-table-column label="结果" width="72">
          <template #default="{ row }">
            <el-tag size="small" :type="row.passResult === 'SUCCESS' ? 'success' : 'danger'" effect="plain">
              {{ store.dictName('pass_result', row.passResult) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="80">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTag(row.status)" effect="light">{{ statusName(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="70" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click.stop="openDetail(row.id)">详情</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="size"
          :page-sizes="[10, 20, 50, 100]"
          :total="total"
          layout="total, sizes, prev, pager, next, jumper"
          background
          @size-change="handleQuery"
          @current-change="loadRecords"
        />
      </div>
    </div>

    <!-- 记录详情 -->
    <el-drawer v-model="detailVisible" title="通行记录详情" size="620px" destroy-on-close>
      <div v-if="detail.record" v-loading="detailLoading">
        <div class="detail-head">
          <div>
            <div class="detail-name">{{ detail.record.personName || '未匹配人员' }}</div>
            <div class="muted" style="margin-top: 4px">
              {{ detail.record.passTime }} · {{ detail.record.pointName }} · {{ store.dictName('direction', detail.record.direction) }}
            </div>
          </div>
          <div>
            <el-tag :type="detail.record.passResult === 'SUCCESS' ? 'success' : 'danger'" style="margin-right: 6px">
              {{ store.dictName('pass_result', detail.record.passResult) }}
            </el-tag>
            <el-tag :type="statusTag(detail.record.status)">{{ statusName(detail.record.status) }}</el-tag>
          </div>
        </div>

        <div class="detail-grid">
          <div class="detail-block">
            <div class="block-title">记录信息</div>
            <el-descriptions :column="2" size="small" border>
              <el-descriptions-item label="事件唯一号" :span="2"><span class="mono">{{ detail.record.eventId }}</span></el-descriptions-item>
              <el-descriptions-item label="通行时间">{{ detail.record.passTime }}</el-descriptions-item>
              <el-descriptions-item label="数据来源">{{ sourceName(detail.record.source) }}</el-descriptions-item>
              <el-descriptions-item label="设备编号">{{ detail.record.deviceCode }}</el-descriptions-item>
              <el-descriptions-item label="设备名称">{{ detail.record.deviceName || '—' }}</el-descriptions-item>
              <el-descriptions-item label="门禁点位">{{ detail.record.pointName }}</el-descriptions-item>
              <el-descriptions-item label="楼宇 / 校区">{{ detail.record.buildingName }} / {{ detail.record.campusName }}</el-descriptions-item>
              <el-descriptions-item label="通行方式">{{ store.dictName('pass_mode', detail.record.passMode) }}</el-descriptions-item>
              <el-descriptions-item label="通行结果">
                {{ store.dictName('pass_result', detail.record.passResult) }}
                <span v-if="detail.record.failReason" class="text-danger">（{{ store.dictName('fail_reason', detail.record.failReason) }}）</span>
              </el-descriptions-item>
              <el-descriptions-item label="记录状态">{{ statusName(detail.record.status) }}</el-descriptions-item>
              <el-descriptions-item label="入库时间">{{ detail.record.createdAt }}</el-descriptions-item>
              <el-descriptions-item v-if="detail.record.handleOpinion" label="处理说明" :span="2">
                {{ detail.record.handleOpinion }}（{{ detail.record.handleUser || '—' }}，{{ detail.record.handleTime || '—' }}）
              </el-descriptions-item>
            </el-descriptions>
          </div>

          <div class="detail-block">
            <div class="block-title">人员信息</div>
            <el-descriptions v-if="detail.record.personId" :column="2" size="small" border>
              <el-descriptions-item label="姓名">{{ detail.record.personName }}</el-descriptions-item>
              <el-descriptions-item label="人员类别">{{ store.dictName('person_type', detail.record.personType) }}</el-descriptions-item>
              <el-descriptions-item label="人员标识"><span class="mono">{{ detail.record.personNo }}</span></el-descriptions-item>
              <el-descriptions-item label="院系">{{ detail.record.deptName || '—' }}</el-descriptions-item>
              <el-descriptions-item label="证件号">{{ idCardShown(detail.record) }}</el-descriptions-item>
              <el-descriptions-item label="手机号">{{ detail.record.phone || '—' }}</el-descriptions-item>
              <el-descriptions-item label="门禁卡号" :span="2">{{ detail.record.cardNo || '—' }}</el-descriptions-item>
            </el-descriptions>
            <el-descriptions v-else :column="1" size="small" border>
              <el-descriptions-item label="匹配状态">
                <span class="text-warn">未匹配到系统人员（人员标识：{{ detail.record.personKey || '—' }}），记录状态为待认领</span>
              </el-descriptions-item>
            </el-descriptions>
            <div v-if="detail.record.personId && store.hasPerm('trace:view')" style="margin-top: 10px">
              <el-button type="primary" plain size="small" @click="goTrace(detail.record)">
                <el-icon><Location /></el-icon>查看该人员当日轨迹
              </el-button>
            </div>
          </div>

          <div class="detail-block">
            <div class="block-title">抓拍图片</div>
            <SnapshotImg :src="detail.record.snapshotUrl" />
            <div class="muted" style="font-size: 12px; margin-top: 6px">
              {{ detail.record.snapshotUrl ? '抓拍地址：' + detail.record.snapshotUrl : '该记录无抓拍图片地址，已显示占位图' }}
            </div>
          </div>

          <div class="detail-block">
            <div class="block-title">同一设备前后 5 分钟临近记录（{{ (detail.nearby || []).length }} 条）</div>
            <el-table :data="detail.nearby || []" size="small" border @row-click="(row) => openDetail(row.id)" style="cursor: pointer">
              <el-table-column prop="passTime" label="时间" width="140">
                <template #default="{ row }">{{ row.passTime && row.passTime.slice(11) }}</template>
              </el-table-column>
              <el-table-column prop="personName" label="姓名" width="90">
                <template #default="{ row }">{{ row.personName || '—' }}</template>
              </el-table-column>
              <el-table-column label="方向" width="60">
                <template #default="{ row }">{{ store.dictName('direction', row.direction) }}</template>
              </el-table-column>
              <el-table-column label="方式" width="70">
                <template #default="{ row }">{{ store.dictName('pass_mode', row.passMode) }}</template>
              </el-table-column>
              <el-table-column label="结果" width="70">
                <template #default="{ row }">
                  <span :class="row.passResult === 'SUCCESS' ? 'text-success' : 'text-danger'">
                    {{ store.dictName('pass_result', row.passResult) }}
                  </span>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </div>
      </div>
    </el-drawer>

    <!-- 保存方案 -->
    <el-dialog v-model="savePlanVisible" title="保存常用查询方案" width="420px">
      <el-form label-width="84px">
        <el-form-item label="方案名称">
          <el-input v-model="savePlanForm.name" maxlength="50" placeholder="请输入方案名称" />
        </el-form-item>
        <el-form-item label="设为默认">
          <el-switch v-model="savePlanForm.isDefault" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <div class="muted" style="font-size: 12px; padding-left: 84px">最多保存 20 个方案，方案名称不能重复</div>
      </el-form>
      <template #footer>
        <el-button @click="savePlanVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingPlan" @click="savePlan">保存</el-button>
      </template>
    </el-dialog>

    <!-- 改名 -->
    <el-dialog v-model="renameVisible" title="修改方案名称" width="400px">
      <el-form label-width="84px">
        <el-form-item label="方案名称">
          <el-input v-model="renameForm.name" maxlength="50" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="renameVisible = false">取消</el-button>
        <el-button type="primary" @click="doRename">保存</el-button>
      </template>
    </el-dialog>

    <!-- 导出任务进度 -->
    <el-dialog v-model="exportVisible" title="查询结果导出" width="480px" :close-on-click-modal="false">
      <div v-if="exportTask">
        <el-steps :active="exportTask.status === 'SUCCESS' ? 2 : (exportTask.status === 'FAILED' ? 1 : 1)" simple>
          <el-step title="提交导出" />
          <el-step :title="exportTask.status === 'FAILED' ? '生成失败' : '生成文件'" />
          <el-step title="下载文件" />
        </el-steps>
        <div class="export-info">
          <div><span class="muted">导出方式：</span>{{ exportTask.mode === 'ASYNC' ? '异步导出' : '同步导出' }}</div>
          <div><span class="muted">记录条数：</span>{{ exportTask.rowCount }} 条</div>
          <div><span class="muted">查询条件：</span>{{ exportTask.conditionText }}</div>
          <div><span class="muted">任务状态：</span>
            <el-tag v-if="exportTask.status === 'RUNNING'" type="warning">生成中…</el-tag>
            <el-tag v-else-if="exportTask.status === 'SUCCESS'" type="success">已完成</el-tag>
            <el-tag v-else type="danger">失败</el-tag>
          </div>
          <div v-if="exportTask.status === 'FAILED'" class="text-danger" style="margin-top: 6px">失败原因：{{ exportTask.errorMsg || '未知' }}</div>
        </div>
      </div>
      <template #footer>
        <el-button @click="exportVisible = false">关闭</el-button>
        <el-button v-if="exportTask && exportTask.status === 'FAILED'" type="warning" @click="retryExport">重试</el-button>
        <el-button v-if="exportTask && exportTask.status === 'SUCCESS'" type="primary" @click="downloadExport">下载文件</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import dayjs from 'dayjs'
import request, { download } from '@/api/request'
import { useUserStore } from '@/stores/user'
import SnapshotImg from '@/components/SnapshotImg.vue'

const router = useRouter()
const route = useRoute()
const store = useUserStore()

const options = reactive({ depts: [], campuses: [], buildings: [], points: [], dicts: {}, params: {} })
const deptLocked = computed(() => store.user && store.user.dataScope === 'DEPT')

const filters = reactive({
  startTime: '',
  endTime: '',
  name: '',
  personCode: '',
  deptId: null,
  campusId: null,
  buildingId: null,
  pointId: null,
  direction: '',
  passMode: '',
  passResult: '',
  status: '',
  sortField: 'passTime',
  sortOrder: 'desc'
})
const timeRange = ref([])
const page = ref(1)
const size = ref(10)
const total = ref(0)
const rows = ref([])
const loading = ref(false)

const shortcuts = [
  { text: '今日', value: () => [dayjs().startOf('day').toDate(), dayjs().endOf('day').toDate()] },
  { text: '近 7 天', value: () => [dayjs().subtract(6, 'day').startOf('day').toDate(), dayjs().endOf('day').toDate()] },
  { text: '近 30 天', value: () => [dayjs().subtract(29, 'day').startOf('day').toDate(), dayjs().endOf('day').toDate()] },
  { text: '近 90 天', value: () => [dayjs().subtract(89, 'day').startOf('day').toDate(), dayjs().endOf('day').toDate()] }
]

const dict = (code) => (options.dicts && options.dicts[code]) || []
const params = computed(() => options.params || {})

const buildingOptions = computed(() => {
  if (!filters.campusId) return options.buildings
  return options.buildings.filter((b) => b.campusId === filters.campusId)
})
const pointOptions = computed(() => {
  return options.points.filter((p) => {
    if (filters.campusId && p.campusId !== filters.campusId) return false
    if (filters.buildingId && p.buildingId !== filters.buildingId) return false
    return true
  })
})

function statusTag(s) {
  if (s === 'NORMAL') return 'success'
  if (s === 'PENDING_CLAIM') return 'warning'
  return 'info'
}
function statusName(s) {
  if (s === 'NORMAL') return '正常'
  if (s === 'PENDING_CLAIM') return '待认领'
  if (s === 'VOID') return '已作废'
  return s || '—'
}
function sourceName(s) {
  if (s === 'REALTIME') return '实时上报'
  if (s === 'IMPORT') return '批量导入'
  if (s === 'REPLAY') return '离线补传'
  return s || '—'
}
function idCardShown(rec) {
  return rec.idCard || '—'
}

function applyRouteQuery() {
  const q = route.query || {}
  if (q.startTime && q.endTime) {
    const s = String(q.startTime)
    const e = String(q.endTime)
    timeRange.value = [s.length === 10 ? s + ' 00:00:00' : s, e.length === 10 ? e + ' 23:59:59' : e]
  } else {
    timeRange.value = [dayjs().subtract(6, 'day').startOf('day').format('YYYY-MM-DD HH:mm:ss'), dayjs().endOf('day').format('YYYY-MM-DD HH:mm:ss')]
  }
}

function buildParams(includePaging = true) {
  const p = {}
  if (timeRange.value && timeRange.value.length === 2) {
    p.startTime = timeRange.value[0]
    p.endTime = timeRange.value[1]
  }
  const keys = ['name', 'personCode', 'deptId', 'campusId', 'buildingId', 'pointId', 'direction', 'passMode', 'passResult', 'status', 'sortField', 'sortOrder']
  keys.forEach((k) => {
    const v = filters[k]
    if (v !== null && v !== undefined && v !== '') p[k] = v
  })
  if (includePaging) {
    p.page = page.value
    p.size = size.value
  }
  return p
}

function currentConditions() {
  return buildParams(false)
}

async function loadRecords() {
  loading.value = true
  try {
    const data = await request.get('/api/records', { params: buildParams(true) })
    rows.value = data.list || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function handleQuery() {
  page.value = 1
  loadRecords()
}

function reset() {
  filters.name = ''
  filters.personCode = ''
  filters.deptId = deptLocked.value ? store.user.deptId : null
  filters.campusId = null
  filters.buildingId = null
  filters.pointId = null
  filters.direction = ''
  filters.passMode = ''
  filters.passResult = ''
  filters.status = ''
  filters.sortField = 'passTime'
  filters.sortOrder = 'desc'
  planId.value = null
  timeRange.value = [dayjs().subtract(6, 'day').startOf('day').format('YYYY-MM-DD HH:mm:ss'), dayjs().endOf('day').format('YYYY-MM-DD HH:mm:ss')]
  handleQuery()
}

function onSortChange({ prop, order }) {
  if (!order) {
    filters.sortField = 'passTime'
    filters.sortOrder = 'desc'
  } else {
    filters.sortField = prop === 'personName' ? 'personName' : 'passTime'
    filters.sortOrder = order === 'ascending' ? 'asc' : 'desc'
  }
  handleQuery()
}

// ============ 详情 ============
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = reactive({ record: null, nearby: [] })

async function openDetail(id) {
  detailVisible.value = true
  detailLoading.value = true
  try {
    const data = await request.get('/api/records/' + id)
    detail.record = data.record
    detail.nearby = data.nearby || []
  } finally {
    detailLoading.value = false
  }
}

function goTrace(rec) {
  detailVisible.value = false
  router.push({ path: '/trace', query: { personId: rec.personId, date: rec.passTime ? rec.passTime.slice(0, 10) : '' } })
}

// ============ 方案 ============
const plans = ref([])
const planId = ref(null)
const currentPlan = computed(() => plans.value.find((p) => p.id === planId.value) || null)
const savePlanVisible = ref(false)
const savingPlan = ref(false)
const savePlanForm = reactive({ name: '', isDefault: 0 })
const renameVisible = ref(false)
const renameForm = reactive({ name: '' })

async function loadPlans() {
  if (!store.hasPerm('record:plan')) return
  try {
    plans.value = await request.get('/api/query-plans')
  } catch (e) {
    // ignore
  }
}

// 把方案条件回填到筛选表单（不触发查询）
function fillFormByPlan(plan) {
  const c = plan.conditions || {}
  filters.name = c.name || ''
  filters.personCode = c.personCode || ''
  filters.deptId = c.deptId || (deptLocked.value ? store.user.deptId : null)
  filters.campusId = c.campusId || null
  filters.buildingId = c.buildingId || null
  filters.pointId = c.pointId || null
  filters.direction = c.direction || ''
  filters.passMode = c.passMode || ''
  filters.passResult = c.passResult || ''
  filters.status = c.status || ''
  filters.sortField = c.sortField || 'passTime'
  filters.sortOrder = c.sortOrder || 'desc'
  if (c.startTime && c.endTime) {
    timeRange.value = [c.startTime, c.endTime]
  }
}

function applyPlan(id) {
  const plan = plans.value.find((p) => p.id === id)
  if (!plan) return
  fillFormByPlan(plan)
  ElMessage.success('已套用方案：' + plan.name)
  handleQuery()
}

function openSavePlan() {
  savePlanForm.name = ''
  savePlanForm.isDefault = 0
  savePlanVisible.value = true
}

async function savePlan() {
  if (!savePlanForm.name.trim()) {
    ElMessage.warning('请输入方案名称')
    return
  }
  savingPlan.value = true
  try {
    const created = await request.post('/api/query-plans', {
      name: savePlanForm.name.trim(),
      conditions: currentConditions(),
      isDefault: savePlanForm.isDefault
    })
    ElMessage.success('查询方案已保存')
    savePlanVisible.value = false
    await loadPlans()
    if (created && created.id) planId.value = created.id
  } finally {
    savingPlan.value = false
  }
}

async function setDefaultPlan() {
  if (!currentPlan.value) return
  const id = currentPlan.value.id
  await request.put('/api/query-plans/' + id + '/default')
  ElMessage.success('已设为默认方案，下次进入页面将自动套用')
  await loadPlans()
  planId.value = id
}

function renamePlan() {
  if (!currentPlan.value) return
  renameForm.name = currentPlan.value.name
  renameVisible.value = true
}

async function doRename() {
  if (!currentPlan.value) return
  if (!renameForm.name.trim()) {
    ElMessage.warning('请输入方案名称')
    return
  }
  await request.put('/api/query-plans/' + currentPlan.value.id, { name: renameForm.name.trim() })
  ElMessage.success('方案名称已修改')
  renameVisible.value = false
  await loadPlans()
}

async function deletePlan() {
  if (!currentPlan.value) return
  try {
    await ElMessageBox.confirm('确定删除查询方案「' + currentPlan.value.name + '」吗？', '删除确认', { type: 'warning' })
  } catch (e) {
    return
  }
  await request.delete('/api/query-plans/' + currentPlan.value.id)
  ElMessage.success('方案已删除')
  planId.value = null
  await loadPlans()
}

// ============ 导出 ============
const exportVisible = ref(false)
const exportTask = ref(null)
let exportTimer = null

async function handleExport() {
  if (total.value === 0) {
    ElMessage.warning('当前查询结果为空，无法导出')
    return
  }
  try {
    await ElMessageBox.confirm(
      '将按当前查询条件导出 ' + total.value + ' 条记录（身份证号、手机号已脱敏），是否继续？',
      '确认导出',
      { type: 'info', confirmButtonText: '开始导出', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  const task = await request.post('/api/exports/records', currentConditions())
  exportTask.value = task
  exportVisible.value = true
  if (task.status === 'SUCCESS') {
    await downloadExport()
  } else if (task.status === 'RUNNING') {
    startExportPolling(task.id)
  }
}

function startExportPolling(id) {
  stopExportPolling()
  if (exportTask.value && exportTask.value.status === 'SUCCESS') return
  exportTimer = setInterval(async () => {
    try {
      const task = await request.get('/api/exports/' + id)
      exportTask.value = task
      if (task.status === 'SUCCESS') {
        stopExportPolling()
        ElMessage.success('导出文件已生成，开始下载')
        await downloadExport()
      } else if (task.status === 'FAILED') {
        stopExportPolling()
      }
    } catch (e) {
      stopExportPolling()
    }
  }, 1500)
}

function stopExportPolling() {
  if (exportTimer) {
    clearInterval(exportTimer)
    exportTimer = null
  }
}

async function downloadExport() {
  if (!exportTask.value) return
  await download('/api/exports/' + exportTask.value.id + '/download', { fallbackName: exportTask.value.fileName || '通行记录导出.xlsx' })
}

async function retryExport() {
  if (!exportTask.value) return
  const task = await request.post('/api/exports/' + exportTask.value.id + '/retry')
  exportTask.value = task
  startExportPolling(task.id)
}

onMounted(async () => {
  const opt = await store.loadOptions().catch(() => null)
  if (opt) {
    Object.assign(options, opt)
  }
  if (deptLocked.value) {
    filters.deptId = store.user.deptId
  }
  // 带时间参数的跳转（如概览指标卡）优先使用跳转条件，其余情况自动套用默认方案
  const hasRouteFilter = !!(route.query.startTime && route.query.endTime)
  applyRouteQuery()
  await loadPlans()
  const def = plans.value.find((p) => p.isDefault === 1)
  if (!hasRouteFilter && def) {
    planId.value = def.id
    fillFormByPlan(def)
  }
  await loadRecords()
})

onBeforeUnmount(() => {
  stopExportPolling()
})
</script>

<style scoped>
.filter-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px 14px;
}

.filter-item.wide {
  grid-column: span 2;
}

.filter-item.btn-item {
  display: flex;
  align-items: flex-end;
  gap: 8px;
  justify-content: flex-end;
}

.table-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.plan-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.plan-bar .el-button + .el-button {
  margin-left: 0;
}

.table-summary {
  flex: 1;
  color: #475569;
  font-size: 13px;
}

.table-summary b {
  color: #1d4e89;
  font-size: 15px;
}

.detail-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--border);
  margin-bottom: 14px;
}

.detail-name {
  font-size: 18px;
  font-weight: 700;
  color: #16304f;
}

.detail-block {
  margin-bottom: 18px;
}

.block-title {
  font-weight: 700;
  color: #16304f;
  margin-bottom: 8px;
  font-size: 14px;
}

.export-info {
  margin-top: 16px;
  line-height: 1.9;
  font-size: 13px;
  color: #334155;
  word-break: break-all;
}

.record-table :deep(.el-table__row) {
  cursor: pointer;
}

@media (max-width: 1200px) {
  .filter-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
