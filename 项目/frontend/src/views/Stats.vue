<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="page-title">统计分析</div>
        <div class="page-desc">按时间范围与维度查看趋势、分布与排名；统计口径：按通行时间归属，仅统计正常状态记录（待认领、已作废不参与统计）</div>
      </div>
      <div v-if="store.hasPerm('stats:export')" class="toolbar">
        <el-button type="primary" plain @click="exportReport('CUSTOM')"><el-icon><Download /></el-icon>导出当前范围报表</el-button>
        <el-button @click="exportReport('DAILY')">导出日报</el-button>
        <el-button @click="exportReport('WEEKLY')">导出周报</el-button>
      </div>
    </div>

    <div class="panel panel-tight">
      <div class="toolbar">
        <div>
          <span class="filter-label">统计时间范围</span>
          <el-date-picker
            v-model="dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            range-separator="~"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            :shortcuts="dateShortcuts"
            style="width: 260px"
          />
        </div>
        <div>
          <span class="filter-label">校区</span>
          <el-select v-model="filters.campusId" placeholder="全部校区" clearable style="width: 140px" @change="filters.buildingId = null; filters.pointId = null">
            <el-option v-for="c in options.campuses" :key="c.id" :label="c.campusName" :value="c.id" />
          </el-select>
        </div>
        <div>
          <span class="filter-label">楼宇</span>
          <el-select v-model="filters.buildingId" placeholder="全部楼宇" clearable style="width: 150px" @change="filters.pointId = null">
            <el-option v-for="b in buildingOptions" :key="b.id" :label="b.buildingName" :value="b.id" />
          </el-select>
        </div>
        <div>
          <span class="filter-label">门禁点位</span>
          <el-select v-model="filters.pointId" placeholder="全部点位" clearable style="width: 160px">
            <el-option v-for="p in pointOptions" :key="p.id" :label="p.pointName" :value="p.id" />
          </el-select>
        </div>
        <div>
          <span class="filter-label">趋势时间粒度</span>
          <el-radio-group v-model="granularity" @change="loadTrend">
            <el-radio-button value="day">日</el-radio-button>
            <el-radio-button value="week">周</el-radio-button>
            <el-radio-button value="month">月</el-radio-button>
          </el-radio-group>
        </div>
        <el-button type="primary" :loading="loading" @click="loadAll"><el-icon><Search /></el-icon>查询统计</el-button>
      </div>
    </div>

    <div class="summary-bar" v-if="summary">
      <div class="summary-item">
        <span class="muted">区间通行记录总数</span>
        <b>{{ summary.total }}</b>
      </div>
      <div class="summary-item">
        <span class="muted">区间异常记录数</span>
        <b class="text-danger">{{ summary.anomalyTotal }}</b>
      </div>
      <div class="summary-item">
        <span class="muted">区间异常率</span>
        <b>{{ summary.overallRate }}%</b>
      </div>
      <div class="summary-item">
        <span class="muted">统计范围</span>
        <b>{{ dateRange[0] }} ~ {{ dateRange[1] }}</b>
      </div>
    </div>

    <div v-loading="loading" class="charts">
      <div class="panel span2">
        <div class="panel-title">通行趋势<span class="panel-sub">（{{ granularityName }}）</span></div>
        <BaseChart v-if="trendOption" :option="trendOption" :height="290" />
        <el-empty v-else description="暂无可统计数据" :image-size="70" />
      </div>
      <div class="panel span2">
        <div class="panel-title">异常率趋势<span class="panel-sub">（异常数 / 通行记录数）</span></div>
        <BaseChart v-if="anomalyOption" :option="anomalyOption" :height="260" />
        <el-empty v-else description="暂无可统计数据" :image-size="70" />
      </div>
      <div class="panel">
        <div class="panel-title">时段分布（0~23 时）</div>
        <BaseChart v-if="hourOption" :option="hourOption" :height="270" />
        <el-empty v-else description="暂无可统计数据" :image-size="70" />
      </div>
      <div class="panel">
        <div class="panel-title">通行方式占比</div>
        <BaseChart v-if="modeOption" :option="modeOption" :height="270" />
        <el-empty v-else description="暂无可统计数据" :image-size="70" />
      </div>
      <div class="panel">
        <div class="panel-title">院系通行分布</div>
        <BaseChart v-if="deptOption" :option="deptOption" :height="270" />
        <el-empty v-else description="暂无可统计数据" :image-size="70" />
      </div>
      <div class="panel">
        <div class="panel-title">通行结果分布</div>
        <BaseChart v-if="resultOption" :option="resultOption" :height="270" />
        <el-empty v-else description="暂无可统计数据" :image-size="70" />
      </div>
      <div class="panel">
        <div class="panel-title">楼宇通行排名 TOP</div>
        <BaseChart v-if="buildingOption" :option="buildingOption" :height="280" />
        <el-empty v-else description="暂无可统计数据" :image-size="70" />
      </div>
      <div class="panel">
        <div class="panel-title">门禁点位通行排名 TOP</div>
        <BaseChart v-if="pointOption" :option="pointOption" :height="280" />
        <el-empty v-else description="暂无可统计数据" :image-size="70" />
      </div>
    </div>

    <div v-if="store.hasPerm('stats:export')" class="panel">
      <div class="panel-head">
        <div class="panel-title" style="margin-bottom: 0">每日定时汇总</div>
        <div class="toolbar">
          <el-date-picker v-model="genDate" type="date" value-format="YYYY-MM-DD" placeholder="汇总日期" style="width: 150px" />
          <el-button type="primary" plain :loading="generating" @click="generateSummary">
            <el-icon><Refresh /></el-icon>手动生成汇总
          </el-button>
          <el-button @click="loadSummaries">刷新列表</el-button>
        </div>
      </div>
      <div class="muted" style="font-size: 12px; margin: 8px 0 10px">
        系统每日 00:05 自动生成前一日汇总（可在数据字典与参数中通过 daily_report_enabled 关闭）；同一日期重复生成时以最新版本覆盖。
      </div>
      <el-table :data="summaries" v-loading="summaryLoading" border size="small" style="width: 100%">
        <el-table-column prop="reportDate" label="报表日期" width="120" />
        <el-table-column label="版本" width="80">
          <template #default="{ row }">v{{ row.version }}</template>
        </el-table-column>
        <el-table-column label="生成方式" width="100">
          <template #default="{ row }">{{ row.triggeredBy === 'AUTO' ? '每日定时' : '手动生成' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'SUCCESS' ? 'success' : 'danger'">
              {{ row.status === 'SUCCESS' ? '成功' : '失败' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="fileName" label="文件名" min-width="180" show-overflow-tooltip />
        <el-table-column prop="updatedAt" label="生成时间" width="160" />
        <el-table-column prop="errorMsg" label="失败原因" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">{{ row.errorMsg || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" :disabled="row.status !== 'SUCCESS'" @click="downloadSummary(row)">下载</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination
          v-model:current-page="summaryPage"
          v-model:page-size="summarySize"
          :page-sizes="[5, 10, 20]"
          :total="summaryTotal"
          layout="total, sizes, prev, pager, next"
          background
          @size-change="loadSummaries"
          @current-change="loadSummaries"
        />
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import dayjs from 'dayjs'
import request, { download } from '@/api/request'
import { useUserStore } from '@/stores/user'
import BaseChart from '@/components/BaseChart.vue'

const store = useUserStore()
const options = reactive({ campuses: [], buildings: [], points: [], params: {} })
const filters = reactive({ campusId: null, buildingId: null, pointId: null })
const dateRange = ref([])
const granularity = ref('day')
const loading = ref(false)

const summaries = ref([])
const summaryLoading = ref(false)
const summaryPage = ref(1)
const summarySize = ref(5)
const summaryTotal = ref(0)
const genDate = ref(dayjs().subtract(1, 'day').format('YYYY-MM-DD'))
const generating = ref(false)

const dateShortcuts = [
  { text: '今日', value: () => [dayjs().toDate(), dayjs().toDate()] },
  { text: '近 7 天', value: () => [dayjs().subtract(6, 'day').toDate(), dayjs().toDate()] },
  { text: '近 30 天', value: () => [dayjs().subtract(29, 'day').toDate(), dayjs().toDate()] },
  { text: '本月', value: () => [dayjs().startOf('month').toDate(), dayjs().toDate()] }
]

const granularityName = computed(() => ({ day: '按日', week: '按周', month: '按月' }[granularity.value] || ''))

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

const summary = ref(null)
const trendItems = ref([])
const anomalyItems = ref([])
const hourItems = ref([])
const modeItems = ref([])
const deptItems = ref([])
const resultItems = ref([])
const buildingItems = ref([])
const pointItems = ref([])

const colors = ['#1d4e89', '#2a9d8f', '#e9a23b', '#8b5cf6', '#ef4444', '#0ea5e9', '#14b8a6']

function baseParams(extra = {}) {
  const p = {
    startDate: dateRange.value[0],
    endDate: dateRange.value[1],
    campusId: filters.campusId || undefined,
    buildingId: filters.buildingId || undefined,
    pointId: filters.pointId || undefined,
    ...extra
  }
  return p
}

async function loadTrend() {
  const [trend, anomaly] = await Promise.all([
    request.get('/api/stats/analysis', { params: baseParams({ dimension: 'trend', granularity: granularity.value }) }),
    request.get('/api/stats/analysis', { params: baseParams({ dimension: 'anomalyRate', granularity: granularity.value }) })
  ])
  trendItems.value = trend.items || []
  anomalyItems.value = anomaly.items || []
  summary.value = {
    total: trend.total || 0,
    anomalyTotal: anomaly.anomalyTotal || 0,
    overallRate: anomaly.overallRate || 0
  }
}

async function loadAll() {
  if (!dateRange.value || dateRange.value.length !== 2) {
    ElMessage.warning('请选择统计时间范围')
    return
  }
  loading.value = true
  try {
    const dims = ['hour', 'mode', 'dept', 'result', 'building', 'point']
    const results = await Promise.all([
      loadTrend(),
      ...dims.map((d) => request.get('/api/stats/analysis', { params: baseParams({ dimension: d }) }))
    ])
    hourItems.value = results[1].items || []
    modeItems.value = results[2].items || []
    deptItems.value = results[3].items || []
    resultItems.value = results[4].items || []
    buildingItems.value = results[5].items || []
    pointItems.value = results[6].items || []
  } finally {
    loading.value = false
  }
}

const axisLine = { lineStyle: { color: '#d7dee8' } }
const axisLabel = { color: '#64748b' }
const splitLine = { lineStyle: { color: '#eef2f7' } }
const tooltipBase = { backgroundColor: 'rgba(18,51,92,0.92)', borderWidth: 0, textStyle: { color: '#fff' } }

const trendOption = computed(() => {
  if (!trendItems.value.length) return null
  return {
    tooltip: { trigger: 'axis', ...tooltipBase },
    grid: { left: 48, right: 24, top: 24, bottom: 40 },
    xAxis: { type: 'category', boundaryGap: false, data: trendItems.value.map((i) => i.label || i.name), axisLabel, axisLine },
    yAxis: { type: 'value', minInterval: 1, axisLabel, splitLine },
    series: [
      {
        name: '通行次数',
        type: 'line',
        smooth: true,
        symbolSize: 6,
        data: trendItems.value.map((i) => i.value),
        lineStyle: { width: 3, color: '#1d4e89' },
        itemStyle: { color: '#2a9d8f' },
        areaStyle: {
          color: {
            type: 'linear', x: 0, y: 0, x2: 0, y2: 1,
            colorStops: [{ offset: 0, color: 'rgba(29,78,137,0.30)' }, { offset: 1, color: 'rgba(29,78,137,0.02)' }]
          }
        }
      }
    ]
  }
})

const anomalyOption = computed(() => {
  if (!anomalyItems.value.length) return null
  return {
    tooltip: {
      trigger: 'axis',
      ...tooltipBase,
      formatter: (params) => {
        const p = params[0]
        const item = anomalyItems.value[p.dataIndex]
        return `${item.label || item.name}<br/>异常率：${item.value}%<br/>异常数：${item.anomaly}<br/>通行次数：${item.total}`
      }
    },
    grid: { left: 52, right: 24, top: 24, bottom: 40 },
    xAxis: { type: 'category', boundaryGap: false, data: anomalyItems.value.map((i) => i.label || i.name), axisLabel, axisLine },
    yAxis: { type: 'value', axisLabel: { ...axisLabel, formatter: '{value}%' }, splitLine },
    series: [
      {
        name: '异常率',
        type: 'line',
        smooth: true,
        symbolSize: 6,
        data: anomalyItems.value.map((i) => i.value),
        lineStyle: { width: 3, color: '#d97706' },
        itemStyle: { color: '#ef4444' },
        areaStyle: {
          color: {
            type: 'linear', x: 0, y: 0, x2: 0, y2: 1,
            colorStops: [{ offset: 0, color: 'rgba(239,68,68,0.22)' }, { offset: 1, color: 'rgba(239,68,68,0.02)' }]
          }
        }
      }
    ]
  }
})

function buildBarOption(items, horizontal, colorFrom, colorTo) {
  if (!items.length) return null
  const labels = items.map((i) => i.label || i.name)
  const values = items.map((i) => i.value)
  if (horizontal) {
    return {
      tooltip: { trigger: 'axis', ...tooltipBase },
      grid: { left: 96, right: 40, top: 12, bottom: 24 },
      xAxis: { type: 'value', minInterval: 1, axisLabel, splitLine },
      yAxis: { type: 'category', inverse: true, data: labels, axisLabel: { color: '#475569', width: 90, overflow: 'truncate' }, axisLine },
      series: [
        {
          type: 'bar',
          data: values,
          barMaxWidth: 16,
          itemStyle: {
            borderRadius: [0, 4, 4, 0],
            color: { type: 'linear', x: 0, y: 0, x2: 1, y2: 0, colorStops: [{ offset: 0, color: colorFrom }, { offset: 1, color: colorTo }] }
          },
          label: { show: true, position: 'right', color: '#475569' }
        }
      ]
    }
  }
  return {
    tooltip: { trigger: 'axis', ...tooltipBase },
    grid: { left: 44, right: 16, top: 20, bottom: 30 },
    xAxis: { type: 'category', data: labels, axisLabel: { ...axisLabel, interval: 0, rotate: labels.length > 10 ? 35 : 0 }, axisLine },
    yAxis: { type: 'value', minInterval: 1, axisLabel, splitLine },
    series: [
      {
        type: 'bar',
        data: values,
        barMaxWidth: 18,
        itemStyle: {
          borderRadius: [4, 4, 0, 0],
          color: { type: 'linear', x: 0, y: 0, x2: 0, y2: 1, colorStops: [{ offset: 0, color: colorTo }, { offset: 1, color: colorFrom }] }
        }
      }
    ]
  }
}

const hourOption = computed(() => buildBarOption(hourItems.value, false, '#1d4e89', '#2a9d8f'))
const deptOption = computed(() => buildBarOption(deptItems.value, true, '#1d4e89', '#2a9d8f'))
const buildingOption = computed(() => buildBarOption(buildingItems.value, true, '#1d4e89', '#2a9d8f'))
const pointOption = computed(() => buildBarOption(pointItems.value, true, '#1d4e89', '#2a9d8f'))

function pieOption(items) {
  if (!items.length) return null
  return {
    tooltip: { trigger: 'item', ...tooltipBase },
    legend: { bottom: 0, textStyle: { color: '#64748b' }, type: 'scroll' },
    color: colors,
    series: [
      {
        type: 'pie',
        radius: ['40%', '68%'],
        center: ['50%', '44%'],
        itemStyle: { borderColor: '#fff', borderWidth: 2 },
        label: { formatter: '{b}\n{c}（{d}%）', fontSize: 12 },
        data: items.map((i) => ({ name: i.label || i.name, value: i.value }))
      }
    ]
  }
}
const modeOption = computed(() => pieOption(modeItems.value))
const resultOption = computed(() => pieOption(resultItems.value))

async function exportReport(reportType) {
  // 导出范围必须与页面当前筛选一致：校区/楼宇/点位一并提交
  const payload = {
    reportType,
    campusId: filters.campusId || undefined,
    buildingId: filters.buildingId || undefined,
    pointId: filters.pointId || undefined
  }
  if (reportType === 'CUSTOM') {
    if (!dateRange.value || dateRange.value.length !== 2) {
      ElMessage.warning('请先选择统计时间范围')
      return
    }
    payload.startDate = dateRange.value[0]
    payload.endDate = dateRange.value[1]
  }
  const names = { DAILY: '通行统计日报.xlsx', WEEKLY: '通行统计周报.xlsx', CUSTOM: '通行统计报表.xlsx' }
  await download('/api/stats/report/export', { method: 'post', data: payload, fallbackName: names[reportType] })
  ElMessage.success('报表已生成并开始下载')
}

async function generateSummary() {
  if (!genDate.value) {
    ElMessage.warning('请选择汇总日期')
    return
  }
  generating.value = true
  try {
    await request.post('/api/stats/daily-summary/generate', { date: genDate.value })
    ElMessage.success('每日汇总已生成')
    await loadSummaries()
  } finally {
    generating.value = false
  }
}

async function loadSummaries() {
  summaryLoading.value = true
  try {
    const data = await request.get('/api/stats/daily-summary', { params: { page: summaryPage.value, size: summarySize.value } })
    summaries.value = data.list || []
    summaryTotal.value = data.total || 0
  } finally {
    summaryLoading.value = false
  }
}

async function downloadSummary(row) {
  await download('/api/stats/daily-summary/' + row.id + '/download', { fallbackName: row.fileName || '每日汇总.xlsx' })
}

onMounted(async () => {
  const opt = await store.loadOptions().catch(() => null)
  if (opt) {
    Object.assign(options, opt)
  }
  dateRange.value = [dayjs().subtract(6, 'day').format('YYYY-MM-DD'), dayjs().format('YYYY-MM-DD')]
  await loadAll()
  if (store.hasPerm('stats:export')) {
    await loadSummaries()
  }
})
</script>

<style scoped>
.charts {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.span2 {
  grid-column: span 2;
}

.panel-title {
  font-size: 15px;
  font-weight: 700;
  color: #16304f;
  margin-bottom: 10px;
}

.panel-sub {
  font-size: 12px;
  font-weight: 400;
  color: #94a3b8;
  margin-left: 4px;
}

.summary-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  background: #fff;
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 12px 16px;
}

.summary-item {
  display: flex;
  align-items: baseline;
  gap: 8px;
  padding-right: 22px;
  margin-right: 8px;
  border-right: 1px solid var(--border);
  font-size: 13px;
}

.summary-item:last-child {
  border-right: none;
}

.summary-item b {
  font-size: 17px;
  color: #12335c;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

@media (max-width: 1100px) {
  .charts {
    grid-template-columns: 1fr;
  }
  .span2 {
    grid-column: span 1;
  }
}
</style>
