<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="page-title">异常待办</div>
        <div class="page-desc">通行事件命中已启用异常规则时自动生成异常记录；支持按类型、时间、状态、点位筛选，并进行核实、通知、忽略、误报标记等处置</div>
      </div>
    </div>

    <div class="panel panel-tight">
      <el-form :model="filters" label-width="0" @submit.prevent>
        <div class="filter-grid">
          <div>
            <span class="filter-label">异常类型</span>
            <el-select v-model="filters.ruleType" placeholder="全部类型" clearable style="width: 100%">
              <el-option v-for="i in dict('anomaly_type')" :key="i.itemCode" :label="i.itemName" :value="i.itemCode" />
            </el-select>
          </div>
          <div>
            <span class="filter-label">处理状态</span>
            <el-select v-model="filters.status" placeholder="全部状态" clearable style="width: 100%">
              <el-option label="待处理" value="PENDING" />
              <el-option label="已处理" value="HANDLED" />
            </el-select>
          </div>
          <div>
            <span class="filter-label">异常级别</span>
            <el-select v-model="filters.level" placeholder="全部级别" clearable style="width: 100%">
              <el-option label="高" value="HIGH" />
              <el-option label="中" value="MEDIUM" />
              <el-option label="低" value="LOW" />
            </el-select>
          </div>
          <div>
            <span class="filter-label">门禁点位</span>
            <el-select v-model="filters.pointId" placeholder="全部点位" clearable style="width: 100%">
              <el-option v-for="p in options.points" :key="p.id" :label="p.pointName" :value="p.id" />
            </el-select>
          </div>
          <div class="wide">
            <span class="filter-label">发生时间</span>
            <el-date-picker
              v-model="timeRange"
              type="datetimerange"
              value-format="YYYY-MM-DD HH:mm:ss"
              range-separator="~"
              start-placeholder="开始时间"
              end-placeholder="结束时间"
              :shortcuts="shortcuts"
              style="width: 100%"
            />
          </div>
          <div>
            <span class="filter-label">关键字</span>
            <el-input v-model="filters.keyword" placeholder="异常编号 / 人员姓名" clearable @keyup.enter="handleQuery" />
          </div>
          <div class="btn-item">
            <el-button type="primary" @click="handleQuery"><el-icon><Search /></el-icon>查询</el-button>
            <el-button @click="reset"><el-icon><RefreshLeft /></el-icon>重置</el-button>
          </div>
        </div>
      </el-form>
    </div>

    <div class="panel">
      <el-table :data="rows" v-loading="loading" border stripe size="small" style="width: 100%" @row-click="(row) => openDetail(row.id)" class="click-table">
        <el-table-column prop="anomalyNo" label="异常编号" width="150">
          <template #default="{ row }"><span class="mono">{{ row.anomalyNo }}</span></template>
        </el-table-column>
        <el-table-column label="异常类型" width="130">
          <template #default="{ row }">{{ store.dictName('anomaly_type', row.ruleType) }}</template>
        </el-table-column>
        <el-table-column label="级别" width="70">
          <template #default="{ row }">
            <el-tag size="small" :type="levelTag(row.level)" effect="light">{{ levelName(row.level) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="人员" width="110">
          <template #default="{ row }">{{ row.personName || '陌生人员' }}</template>
        </el-table-column>
        <el-table-column prop="pointName" label="门禁点位" min-width="130" show-overflow-tooltip />
        <el-table-column prop="occurTime" label="发生时间" width="160" />
        <el-table-column label="状态" width="86">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'PENDING' ? 'warning' : 'success'">
              {{ row.status === 'PENDING' ? '待处理' : '已处理' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="处置方式" width="100">
          <template #default="{ row }">{{ row.handleType ? store.dictName('handle_type', row.handleType) : '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click.stop="openDetail(row.id)">查看</el-button>
            <el-button v-if="store.hasPerm('anomaly:handle')" link type="warning" size="small" @click.stop="openHandle(row)">
              {{ row.status === 'PENDING' ? '处置' : '再处置' }}
            </el-button>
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

    <!-- 详情 -->
    <el-drawer v-model="detailVisible" title="异常记录详情" size="620px" destroy-on-close>
      <div v-if="detail.anomaly" v-loading="detailLoading">
        <div class="detail-head">
          <div>
            <div class="detail-title">
              {{ store.dictName('anomaly_type', detail.anomaly.ruleType) }}
              <el-tag size="small" :type="levelTag(detail.anomaly.level)" style="margin-left: 6px">{{ levelName(detail.anomaly.level) }}</el-tag>
              <el-tag size="small" :type="detail.anomaly.status === 'PENDING' ? 'warning' : 'success'" style="margin-left: 6px">
                {{ detail.anomaly.status === 'PENDING' ? '待处理' : '已处理' }}
              </el-tag>
            </div>
            <div class="muted" style="margin-top: 4px; font-size: 12px">
              异常编号 {{ detail.anomaly.anomalyNo }} · 发生时间 {{ detail.anomaly.occurTime }}
            </div>
          </div>
          <div v-if="store.hasPerm('anomaly:handle')">
            <el-button type="primary" @click="openHandle(detail.anomaly)">
              {{ detail.anomaly.status === 'PENDING' ? '处置该异常' : '再次处置' }}
            </el-button>
          </div>
        </div>

        <div class="block">
          <div class="block-title">命中规则</div>
          <el-descriptions :column="2" size="small" border>
            <el-descriptions-item label="规则名称">{{ detail.rule ? detail.rule.ruleName : '—' }}</el-descriptions-item>
            <el-descriptions-item label="规则编号">{{ detail.rule ? detail.rule.ruleCode : '—' }}</el-descriptions-item>
            <el-descriptions-item label="规则类型">{{ store.dictName('anomaly_type', detail.anomaly.ruleType) }}</el-descriptions-item>
            <el-descriptions-item label="规则状态">
              <el-tag size="small" :type="detail.rule && detail.rule.enabled === 1 ? 'success' : 'info'">
                {{ detail.rule && detail.rule.enabled === 1 ? '启用中' : '已停用' }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="阈值配置" :span="2">{{ ruleThresholdText(detail.rule) }}</el-descriptions-item>
            <el-descriptions-item label="规则说明" :span="2">{{ (detail.rule && detail.rule.remark) || '—' }}</el-descriptions-item>
          </el-descriptions>
        </div>

        <div class="block">
          <div class="block-title">关联原始通行记录</div>
          <template v-if="detail.record">
            <el-descriptions :column="2" size="small" border>
              <el-descriptions-item label="通行时间">{{ detail.record.passTime }}</el-descriptions-item>
              <el-descriptions-item label="事件唯一号"><span class="mono">{{ detail.record.eventId }}</span></el-descriptions-item>
              <el-descriptions-item label="人员">{{ detail.record.personName || '未匹配人员' }}</el-descriptions-item>
              <el-descriptions-item label="人员标识">{{ detail.record.personNo || detail.record.personKey || '—' }}</el-descriptions-item>
              <el-descriptions-item label="门禁点位">{{ detail.record.pointName }}（{{ detail.record.buildingName }}）</el-descriptions-item>
              <el-descriptions-item label="设备编号">{{ detail.record.deviceCode }}</el-descriptions-item>
              <el-descriptions-item label="方向 / 方式">
                {{ store.dictName('direction', detail.record.direction) }} / {{ store.dictName('pass_mode', detail.record.passMode) }}
              </el-descriptions-item>
              <el-descriptions-item label="通行结果">
                {{ store.dictName('pass_result', detail.record.passResult) }}
                <span v-if="detail.record.failReason" class="text-danger">（{{ store.dictName('fail_reason', detail.record.failReason) }}）</span>
              </el-descriptions-item>
              <el-descriptions-item label="记录状态">{{ recStatusName(detail.record.status) }}</el-descriptions-item>
              <el-descriptions-item label="数据来源">{{ detail.record.source }}</el-descriptions-item>
            </el-descriptions>
            <div style="margin-top: 10px">
              <SnapshotImg :src="detail.record.snapshotUrl" alt="异常记录抓拍" />
            </div>
          </template>
          <div v-else class="muted">原始记录不存在</div>
        </div>

        <div class="block">
          <div class="block-title">处置信息与留痕</div>
          <el-descriptions :column="2" size="small" border v-if="detail.anomaly.handleTime">
            <el-descriptions-item label="处置方式">{{ store.dictName('handle_type', detail.anomaly.handleType) }}</el-descriptions-item>
            <el-descriptions-item label="处置人">{{ detail.anomaly.handleUserName }}</el-descriptions-item>
            <el-descriptions-item label="处置时间">{{ detail.anomaly.handleTime }}</el-descriptions-item>
            <el-descriptions-item label="变更原因">{{ detail.anomaly.changeReason || '—' }}</el-descriptions-item>
            <el-descriptions-item label="处置意见" :span="2">{{ detail.anomaly.handleOpinion }}</el-descriptions-item>
          </el-descriptions>
          <div v-else class="muted" style="margin-bottom: 8px">该异常尚未处置</div>
          <div v-if="detail.handleLogs && detail.handleLogs.length" class="log-list">
            <div v-for="l in detail.handleLogs" :key="l.id" class="log-item">
              <span class="log-time">{{ l.createdAt }}</span>
              <span class="log-user">{{ l.operatorName }}</span>
              <span>{{ l.action === 'REHANDLE' ? '再次处置' : '处置' }}：{{ store.dictName('handle_type', l.handleType) }}，意见：{{ l.opinion }}
                <span v-if="l.changeReason" class="muted">（变更原因：{{ l.changeReason }}）</span>
              </span>
            </div>
          </div>
        </div>
      </div>
    </el-drawer>

    <!-- 处置弹窗 -->
    <el-dialog v-model="handleVisible" :title="handleTarget && handleTarget.status === 'HANDLED' ? '再次处置异常' : '处置异常'" width="520px">
      <el-form label-width="90px">
        <el-form-item label="异常记录">
          <span>{{ handleTarget && (handleTarget.anomalyNo + ' · ' + store.dictName('anomaly_type', handleTarget.ruleType)) }}</span>
        </el-form-item>
        <el-form-item label="处置方式" required>
          <el-select v-model="handleForm.handleType" placeholder="请选择处置方式" style="width: 100%">
            <el-option v-for="i in dict('handle_type')" :key="i.itemCode" :label="i.itemName" :value="i.itemCode" />
          </el-select>
        </el-form-item>
        <el-form-item label="处置意见" required>
          <el-input v-model="handleForm.opinion" type="textarea" :rows="3" maxlength="480" show-word-limit placeholder="请填写处置意见（必填）" />
        </el-form-item>
        <el-form-item v-if="handleTarget && handleTarget.status === 'HANDLED'" label="变更原因" required>
          <el-input v-model="handleForm.changeReason" type="textarea" :rows="2" maxlength="480" placeholder="已处理记录再次处置须填写变更原因" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="handleVisible = false">取消</el-button>
        <el-button type="primary" :loading="handling" @click="submitHandle">提交处置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import dayjs from 'dayjs'
import request from '@/api/request'
import { useUserStore } from '@/stores/user'
import SnapshotImg from '@/components/SnapshotImg.vue'

const route = useRoute()
const store = useUserStore()

const options = reactive({ points: [], dicts: {} })
const dict = (code) => (options.dicts && options.dicts[code]) || []

const filters = reactive({ ruleType: '', status: '', level: '', pointId: null, keyword: '' })
const timeRange = ref([])
const page = ref(1)
const size = ref(10)
const total = ref(0)
const rows = ref([])
const loading = ref(false)

const shortcuts = [
  { text: '今日', value: () => [dayjs().startOf('day').toDate(), dayjs().endOf('day').toDate()] },
  { text: '近 7 天', value: () => [dayjs().subtract(6, 'day').startOf('day').toDate(), dayjs().endOf('day').toDate()] },
  { text: '近 14 天', value: () => [dayjs().subtract(13, 'day').startOf('day').toDate(), dayjs().endOf('day').toDate()] }
]

function levelTag(l) {
  if (l === 'HIGH') return 'danger'
  if (l === 'MEDIUM') return 'warning'
  return 'info'
}
function levelName(l) {
  if (l === 'HIGH') return '高'
  if (l === 'MEDIUM') return '中'
  if (l === 'LOW') return '低'
  return l
}
function recStatusName(s) {
  if (s === 'NORMAL') return '正常'
  if (s === 'PENDING_CLAIM') return '待认领'
  if (s === 'VOID') return '已作废'
  return s
}
function ruleThresholdText(rule) {
  if (!rule) return '—'
  const parts = []
  if (rule.thresholdCount) parts.push('次数阈值 ' + rule.thresholdCount + ' 次')
  if (rule.thresholdMinutes) parts.push('时间窗口 ' + rule.thresholdMinutes + ' 分钟')
  if (rule.startTime && rule.endTime) parts.push('时段 ' + rule.startTime + '~' + rule.endTime)
  if (rule.pointIds) parts.push('适用点位 ID：' + rule.pointIds)
  else parts.push('适用全部点位')
  return parts.join('；')
}

function buildParams() {
  const p = { page: page.value, size: size.value }
  if (timeRange.value && timeRange.value.length === 2) {
    p.startTime = timeRange.value[0]
    p.endTime = timeRange.value[1]
  }
  ;['ruleType', 'status', 'level', 'pointId', 'keyword'].forEach((k) => {
    if (filters[k] !== null && filters[k] !== undefined && filters[k] !== '') p[k] = filters[k]
  })
  return p
}

async function loadList() {
  loading.value = true
  try {
    const data = await request.get('/api/anomalies', { params: buildParams() })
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
  filters.ruleType = ''
  filters.status = ''
  filters.level = ''
  filters.pointId = null
  filters.keyword = ''
  timeRange.value = [dayjs().subtract(6, 'day').startOf('day').format('YYYY-MM-DD HH:mm:ss'), dayjs().endOf('day').format('YYYY-MM-DD HH:mm:ss')]
  handleQuery()
}

// 详情
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = reactive({ anomaly: null, rule: null, record: null, handleLogs: [] })

async function openDetail(id) {
  detailVisible.value = true
  detailLoading.value = true
  try {
    const data = await request.get('/api/anomalies/' + id)
    detail.anomaly = data.anomaly
    detail.rule = data.rule
    detail.record = data.record
    detail.handleLogs = data.handleLogs || []
  } finally {
    detailLoading.value = false
  }
}

// 处置
const handleVisible = ref(false)
const handling = ref(false)
const handleTarget = ref(null)
const handleForm = reactive({ handleType: '', opinion: '', changeReason: '' })

function openHandle(row) {
  handleTarget.value = row
  handleForm.handleType = ''
  handleForm.opinion = ''
  handleForm.changeReason = ''
  handleVisible.value = true
}

async function submitHandle() {
  if (!handleTarget.value) return
  if (!handleForm.handleType) {
    ElMessage.warning('请选择处置方式')
    return
  }
  if (!handleForm.opinion.trim()) {
    ElMessage.warning('处置意见必填')
    return
  }
  if (handleTarget.value.status === 'HANDLED' && !handleForm.changeReason.trim()) {
    ElMessage.warning('已处理记录再次处置须填写变更原因')
    return
  }
  handling.value = true
  try {
    await request.post('/api/anomalies/' + handleTarget.value.id + '/handle', {
      handleType: handleForm.handleType,
      opinion: handleForm.opinion.trim(),
      changeReason: handleForm.changeReason.trim() || undefined
    })
    ElMessage.success('处置已提交并留痕')
    handleVisible.value = false
    await loadList()
    if (detailVisible.value && detail.anomaly && detail.anomaly.id === handleTarget.value.id) {
      await openDetail(handleTarget.value.id)
    }
  } finally {
    handling.value = false
  }
}

onMounted(async () => {
  const opt = await store.loadOptions().catch(() => null)
  if (opt) {
    options.points = opt.points || []
    options.dicts = opt.dicts || {}
  }
  const q = route.query || {}
  if (q.startTime && q.endTime) {
    const s = String(q.startTime)
    const e = String(q.endTime)
    timeRange.value = [s.length === 10 ? s + ' 00:00:00' : s, e.length === 10 ? e + ' 23:59:59' : e]
  } else {
    timeRange.value = [dayjs().subtract(6, 'day').startOf('day').format('YYYY-MM-DD HH:mm:ss'), dayjs().endOf('day').format('YYYY-MM-DD HH:mm:ss')]
  }
  await loadList()
})
</script>

<style scoped>
.filter-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px 14px;
}

.filter-grid .wide {
  grid-column: span 2;
}

.filter-grid .btn-item {
  display: flex;
  align-items: flex-end;
  gap: 8px;
  justify-content: flex-end;
}

.click-table :deep(.el-table__row) {
  cursor: pointer;
}

.detail-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--border);
  margin-bottom: 14px;
}

.detail-title {
  font-size: 17px;
  font-weight: 700;
  color: #16304f;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
}

.block {
  margin-bottom: 18px;
}

.block-title {
  font-weight: 700;
  color: #16304f;
  margin-bottom: 8px;
  font-size: 14px;
}

.log-list {
  margin-top: 8px;
  border-left: 2px solid #dbe3ed;
  padding-left: 12px;
}

.log-item {
  font-size: 12.5px;
  color: #475569;
  line-height: 1.8;
}

.log-time {
  color: #94a3b8;
  margin-right: 8px;
}

.log-user {
  font-weight: 600;
  margin-right: 8px;
  color: #1d4e89;
}

@media (max-width: 1200px) {
  .filter-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
