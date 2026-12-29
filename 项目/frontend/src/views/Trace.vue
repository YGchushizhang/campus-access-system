<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="page-title">人员轨迹查询</div>
        <div class="page-desc">选定人员与日期范围（最长 {{ maxDays }} 天），按时间顺序还原进出门禁点位的时间线，并给出各点位首次与最后通行时间</div>
      </div>
    </div>

    <div class="panel panel-tight">
      <div class="toolbar">
        <div style="width: 300px">
          <span class="filter-label">选择人员（姓名 / 学号 / 工号 / 卡号）</span>
          <el-select
            v-model="personId"
            filterable
            remote
            clearable
            reserve-keyword
            :remote-method="searchPersons"
            :loading="personLoading"
            placeholder="输入关键字搜索人员"
            style="width: 100%"
          >
            <el-option v-for="p in personOptions" :key="p.id" :label="personLabel(p)" :value="p.id" />
          </el-select>
        </div>
        <div>
          <span class="filter-label">日期范围</span>
          <el-date-picker
            v-model="dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            range-separator="~"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            :shortcuts="shortcuts"
            style="width: 260px"
          />
        </div>
        <el-button type="primary" :loading="loading" @click="query"><el-icon><Search /></el-icon>查询轨迹</el-button>
      </div>
    </div>

    <div v-loading="loading">
      <template v-if="result">
        <div class="panel person-card">
          <div class="avatar">{{ (result.person && result.person.name || '?').slice(0, 1) }}</div>
          <div class="person-main">
            <div class="person-name">
              {{ result.person.name }}
              <el-tag size="small" style="margin-left: 8px">{{ personTypeName(result.person.personType) }}</el-tag>
              <el-tag size="small" type="info" effect="plain" style="margin-left: 6px">{{ result.person.deptName || '无院系' }}</el-tag>
            </div>
            <div class="person-meta">
              <span>人员标识：<b class="mono">{{ result.person.studentNo || result.person.staffNo || '—' }}</b></span>
              <span>门禁卡号：{{ result.person.cardNo || '—' }}</span>
              <span>证件号：{{ result.person.idCard || '—' }}</span>
              <span>手机号：{{ result.person.phone || '—' }}</span>
            </div>
          </div>
          <div class="person-count">
            <div class="count-num">{{ result.total }}</div>
            <div class="muted">区间通行次数</div>
          </div>
        </div>

        <div v-if="result.total === 0" class="panel">
          <el-empty description="所选日期范围内暂无通行记录" />
        </div>

        <template v-else>
          <div class="panel">
            <div class="block-title">各点位首次 / 最后通行时间</div>
            <el-table :data="result.pointStats" size="small" border>
              <el-table-column prop="pointName" label="门禁点位" min-width="160" />
              <el-table-column label="首次通行" min-width="200">
                <template #default="{ row }">
                  <span>{{ row.firstTime }}</span>
                  <el-tag size="small" :type="row.firstDirection === 'IN' ? 'success' : 'info'" style="margin-left: 6px">
                    {{ store.dictName('direction', row.firstDirection) }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="最后通行" min-width="200">
                <template #default="{ row }">
                  <span>{{ row.lastTime }}</span>
                  <el-tag size="small" :type="row.lastDirection === 'IN' ? 'success' : 'info'" style="margin-left: 6px">
                    {{ store.dictName('direction', row.lastDirection) }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="count" label="通行次数" width="100" />
            </el-table>
          </div>

          <div class="panel">
            <div class="block-title">通行时间线（按日分组）</div>
            <div v-for="day in result.days" :key="day.date" class="day-group">
              <div class="day-head">
                <span class="day-date">{{ day.date }}</span>
                <span class="muted">共 {{ day.count }} 条通行记录</span>
              </div>
              <div class="timeline">
                <div v-for="r in day.records" :key="r.id" class="timeline-item">
                  <div class="t-time">{{ (r.passTime || '').slice(11, 19) }}</div>
                  <div class="t-rail">
                    <span class="t-dot" :class="dotClass(r)"></span>
                  </div>
                  <div class="t-content">
                    <div class="t-line1">
                      <el-tag size="small" :type="r.direction === 'IN' ? 'success' : 'info'" effect="dark">
                        {{ store.dictName('direction', r.direction) }}
                      </el-tag>
                      <span class="t-point">{{ r.pointName }}</span>
                      <span class="muted">{{ r.buildingName }} · {{ r.campusName }}</span>
                    </div>
                    <div class="t-line2">
                      <span>方式：{{ store.dictName('pass_mode', r.passMode) }}</span>
                      <span>结果：
                        <span :class="r.passResult === 'SUCCESS' ? 'text-success' : 'text-danger'">
                          {{ store.dictName('pass_result', r.passResult) }}
                          <template v-if="r.failReason">（{{ store.dictName('fail_reason', r.failReason) }}）</template>
                        </span>
                      </span>
                      <span>事件号：<span class="mono">{{ r.eventId }}</span></span>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </template>
      </template>

      <div v-else class="panel">
        <el-empty description="请选择人员与日期范围后查询轨迹" />
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import dayjs from 'dayjs'
import request from '@/api/request'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const store = useUserStore()

const params = computed(() => (store.options && store.options.params) || {})
const maxDays = computed(() => params.value.traceMaxDays || 31)

const personId = ref(null)
const personOptions = ref([])
const personLoading = ref(false)
const dateRange = ref([])
const loading = ref(false)
const result = ref(null)

const shortcuts = [
  { text: '今日', value: () => [dayjs().startOf('day').toDate(), dayjs().endOf('day').toDate()] },
  { text: '近 7 天', value: () => [dayjs().subtract(6, 'day').startOf('day').toDate(), dayjs().endOf('day').toDate()] },
  { text: '近 14 天', value: () => [dayjs().subtract(13, 'day').startOf('day').toDate(), dayjs().endOf('day').toDate()] }
]

function personLabel(p) {
  return (p.name || '') + '（' + (p.personNo || p.cardNo || '') + '）' + (p.deptName ? ' · ' + p.deptName : '')
}

function personTypeName(code) {
  return store.dictName('person_type', code) || code || '—'
}

function dotClass(r) {
  if (r.passResult !== 'SUCCESS') return 'fail'
  return r.direction === 'IN' ? 'in' : 'out'
}

async function searchPersons(keyword) {
  personLoading.value = true
  try {
    const list = await request.get('/api/meta/persons', { params: { keyword: keyword || '', limit: 30 } })
    personOptions.value = list || []
  } finally {
    personLoading.value = false
  }
}

async function query() {
  if (!personId.value) {
    ElMessage.warning('请先选择人员')
    return
  }
  if (!dateRange.value || dateRange.value.length !== 2) {
    ElMessage.warning('请选择日期范围')
    return
  }
  const days = dayjs(dateRange.value[1]).diff(dayjs(dateRange.value[0]), 'day') + 1
  if (days > maxDays.value) {
    ElMessage.warning('轨迹查询日期跨度不能超过 ' + maxDays.value + ' 天')
    return
  }
  loading.value = true
  try {
    const data = await request.get('/api/records/trace', {
      params: { personId: personId.value, startDate: dateRange.value[0], endDate: dateRange.value[1] }
    })
    result.value = data
    if (data && data.person && !personOptions.value.some((p) => p.id === data.person.id)) {
      personOptions.value = [
        {
          id: data.person.id,
          name: data.person.name,
          personNo: data.person.studentNo || data.person.staffNo || '',
          deptName: data.person.deptName,
          cardNo: data.person.cardNo
        },
        ...personOptions.value
      ]
    }
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  await store.loadOptions().catch(() => {})
  searchPersons('')
  const q = route.query || {}
  if (q.personId) {
    personId.value = Number(q.personId)
    const d = q.date ? String(q.date) : dayjs().format('YYYY-MM-DD')
    dateRange.value = [d, d]
    await query()
  } else {
    dateRange.value = [dayjs().subtract(6, 'day').format('YYYY-MM-DD'), dayjs().format('YYYY-MM-DD')]
  }
})
</script>

<style scoped>
.person-card {
  display: flex;
  align-items: center;
  gap: 16px;
}

.avatar {
  width: 52px;
  height: 52px;
  border-radius: 50%;
  background: linear-gradient(135deg, #1d4e89, #2a9d8f);
  color: #fff;
  font-size: 20px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.person-main {
  flex: 1;
  min-width: 0;
}

.person-name {
  font-size: 17px;
  font-weight: 700;
  color: #16304f;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
}

.person-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 20px;
  margin-top: 8px;
  color: #64748b;
  font-size: 13px;
}

.person-count {
  text-align: center;
  padding: 0 20px;
  border-left: 1px solid var(--border);
}

.count-num {
  font-size: 28px;
  font-weight: 700;
  color: #1d4e89;
  line-height: 1.2;
}

.block-title {
  font-weight: 700;
  color: #16304f;
  margin-bottom: 10px;
}

.day-group {
  margin-bottom: 18px;
}

.day-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  padding: 6px 0;
  border-bottom: 1px dashed #dbe3ed;
  margin-bottom: 8px;
}

.day-date {
  font-size: 15px;
  font-weight: 700;
  color: #12335c;
}

.timeline {
  position: relative;
}

.timeline-item {
  display: flex;
  gap: 10px;
  padding: 4px 0;
}

.t-time {
  width: 64px;
  flex-shrink: 0;
  text-align: right;
  color: #475569;
  font-family: Consolas, monospace;
  font-size: 13px;
  padding-top: 8px;
}

.t-rail {
  width: 18px;
  flex-shrink: 0;
  display: flex;
  justify-content: center;
  position: relative;
}

.t-rail::before {
  content: '';
  position: absolute;
  top: 0;
  bottom: 0;
  width: 1px;
  background: #dbe3ed;
}

.t-dot {
  margin-top: 9px;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: #94a3b8;
  border: 2px solid #fff;
  box-shadow: 0 0 0 1px #cbd5e1;
  position: relative;
  z-index: 1;
}

.t-dot.in {
  background: #16a34a;
  box-shadow: 0 0 0 1px #86efac;
}

.t-dot.out {
  background: #2563eb;
  box-shadow: 0 0 0 1px #93c5fd;
}

.t-dot.fail {
  background: #dc2626;
  box-shadow: 0 0 0 1px #fca5a5;
}

.t-content {
  flex: 1;
  min-width: 0;
  background: #f8fafc;
  border: 1px solid #e6ecf4;
  border-radius: 8px;
  padding: 8px 12px;
  margin-bottom: 6px;
}

.t-line1 {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.t-point {
  font-weight: 600;
  color: #16304f;
}

.t-line2 {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 18px;
  color: #64748b;
  font-size: 12px;
  margin-top: 5px;
}
</style>
