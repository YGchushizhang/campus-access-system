<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="page-title">通行概览</div>
        <div class="page-desc">
          数据范围：{{ store.user && store.user.dataScope === 'ALL' ? '全校' : '本院系（' + (store.user && store.user.deptName) + '）' }}，
          指标按所选校区与日期实时统计
        </div>
      </div>
      <div class="toolbar">
        <el-date-picker v-model="date" type="date" value-format="YYYY-MM-DD" placeholder="选择日期" style="width: 150px" @change="loadAll" />
        <el-select v-model="campusId" placeholder="全部校区" clearable style="width: 150px" @change="loadAll">
          <el-option v-for="c in campuses" :key="c.id" :label="c.campusName" :value="c.id" />
        </el-select>
        <el-button @click="loadAll"><el-icon><Refresh /></el-icon>刷新</el-button>
      </div>
    </div>

    <div class="card-grid" v-loading="loading">
      <div class="stat-card" @click="goRecords">
        <div class="stat-label">今日进出人次（校门）</div>
        <div class="stat-value">{{ ov.todayPass || 0 }}</div>
        <div class="stat-sub">进校 {{ ov.todayIn || 0 }} 人次 · 出校 {{ ov.todayOut || 0 }} 人次</div>
        <div class="stat-icon"><el-icon><Switch /></el-icon></div>
      </div>
      <div class="stat-card ok" @click="goRecords">
        <div class="stat-label">当前在校人数</div>
        <div class="stat-value">{{ ov.currentOnCampus || 0 }}</div>
        <div class="stat-sub">按最近一次校门有效通行方向判定</div>
        <div class="stat-icon"><el-icon><UserFilled /></el-icon></div>
      </div>
      <div class="stat-card danger" @click="goAnomalies">
        <div class="stat-label">今日异常数</div>
        <div class="stat-value">{{ ov.todayAnomaly || 0 }}</div>
        <div class="stat-sub">点击查看异常待办列表</div>
        <div class="stat-icon"><el-icon><WarningFilled /></el-icon></div>
      </div>
      <div class="stat-card warn" @click="goDevices">
        <div class="stat-label">设备在线率</div>
        <div class="stat-value">{{ ov.deviceOnlineRate || 0 }}%</div>
        <div class="stat-sub">在线 {{ ov.deviceOnline || 0 }} / 启用 {{ ov.deviceTotal || 0 }} 台（{{ ov.onlineThresholdMinutes || 5 }} 分钟内有上报），点击查看离线设备明细</div>
        <div class="stat-icon"><el-icon><Monitor /></el-icon></div>
      </div>
    </div>

    <template v-if="store.hasPerm('stats:view')">
      <div class="chart-grid">
        <div class="panel">
          <div class="panel-title">今日各时段通行分布</div>
          <BaseChart v-if="hourOption" :option="hourOption" :height="280" />
          <el-empty v-else description="暂无数据" :image-size="70" />
        </div>
        <div class="panel">
          <div class="panel-title">近 7 日通行趋势</div>
          <BaseChart v-if="trendOption" :option="trendOption" :height="280" />
          <el-empty v-else description="暂无数据" :image-size="70" />
        </div>
      </div>
      <div class="chart-grid">
        <div class="panel">
          <div class="panel-title">当日院系通行分布</div>
          <BaseChart v-if="deptOption" :option="deptOption" :height="280" />
          <el-empty v-else description="暂无数据" :image-size="70" />
        </div>
        <div class="panel">
          <div class="panel-title">当日通行方式占比</div>
          <BaseChart v-if="modeOption" :option="modeOption" :height="280" />
          <el-empty v-else description="暂无数据" :image-size="70" />
        </div>
      </div>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import dayjs from 'dayjs'
import request from '@/api/request'
import { useUserStore } from '@/stores/user'
import BaseChart from '@/components/BaseChart.vue'

const router = useRouter()
const store = useUserStore()

const today = dayjs().format('YYYY-MM-DD')
const date = ref(today)
const campusId = ref(null)
const campuses = ref([])
const loading = ref(false)
const ov = reactive({})

const hourData = ref([])
const trendData = ref([])
const deptData = ref([])
const modeData = ref([])

const baseText = { color: '#64748b' }
const axisLine = { lineStyle: { color: '#d7dee8' } }

function tooltipTrigger() {
  return { trigger: 'axis', backgroundColor: 'rgba(18,51,92,0.92)', borderWidth: 0, textStyle: { color: '#fff' } }
}

const hourOption = computed(() => {
  if (!hourData.value.length) return null
  return {
    tooltip: tooltipTrigger(),
    grid: { left: 40, right: 16, top: 24, bottom: 28 },
    xAxis: { type: 'category', data: hourData.value.map((i) => i.name), axisLabel: { color: '#64748b', interval: 2 }, axisLine },
    yAxis: { type: 'value', minInterval: 1, axisLabel: baseText, splitLine: { lineStyle: { color: '#eef2f7' } } },
    series: [
      {
        type: 'bar',
        data: hourData.value.map((i) => i.value),
        barMaxWidth: 16,
        itemStyle: { borderRadius: [4, 4, 0, 0], color: { type: 'linear', x: 0, y: 0, x2: 0, y2: 1, colorStops: [{ offset: 0, color: '#2a9d8f' }, { offset: 1, color: '#1d4e89' }] } }
      }
    ]
  }
})

const trendOption = computed(() => {
  if (!trendData.value.length) return null
  return {
    tooltip: tooltipTrigger(),
    grid: { left: 44, right: 20, top: 28, bottom: 28 },
    xAxis: { type: 'category', boundaryGap: false, data: trendData.value.map((i) => i.name), axisLabel: baseText, axisLine },
    yAxis: { type: 'value', minInterval: 1, axisLabel: baseText, splitLine: { lineStyle: { color: '#eef2f7' } } },
    series: [
      {
        type: 'line',
        smooth: true,
        symbolSize: 6,
        data: trendData.value.map((i) => i.value),
        lineStyle: { width: 3, color: '#1d4e89' },
        itemStyle: { color: '#2a9d8f' },
        areaStyle: { color: { type: 'linear', x: 0, y: 0, x2: 0, y2: 1, colorStops: [{ offset: 0, color: 'rgba(29,78,137,0.28)' }, { offset: 1, color: 'rgba(29,78,137,0.02)' }] } }
      }
    ]
  }
})

const deptOption = computed(() => {
  if (!deptData.value.length) return null
  return {
    tooltip: tooltipTrigger(),
    grid: { left: 76, right: 24, top: 16, bottom: 24 },
    xAxis: { type: 'value', minInterval: 1, axisLabel: baseText, splitLine: { lineStyle: { color: '#eef2f7' } } },
    yAxis: { type: 'category', inverse: true, data: deptData.value.map((i) => i.label || i.name), axisLabel: { color: '#475569' }, axisLine },
    series: [
      {
        type: 'bar',
        data: deptData.value.map((i) => i.value),
        barMaxWidth: 16,
        itemStyle: { borderRadius: [0, 4, 4, 0], color: { type: 'linear', x: 0, y: 0, x2: 1, y2: 0, colorStops: [{ offset: 0, color: '#1d4e89' }, { offset: 1, color: '#2a9d8f' }] } },
        label: { show: true, position: 'right', color: '#475569' }
      }
    ]
  }
})

const modeOption = computed(() => {
  if (!modeData.value.length) return null
  return {
    tooltip: { trigger: 'item', backgroundColor: 'rgba(18,51,92,0.92)', borderWidth: 0, textStyle: { color: '#fff' } },
    legend: { bottom: 0, textStyle: { color: '#64748b' } },
    color: ['#1d4e89', '#2a9d8f', '#e9a23b', '#8b5cf6'],
    series: [
      {
        type: 'pie',
        radius: ['42%', '70%'],
        center: ['50%', '45%'],
        itemStyle: { borderColor: '#fff', borderWidth: 2 },
        label: { formatter: '{b}\n{c}' },
        data: modeData.value.map((i) => ({ name: i.label || i.name, value: i.value }))
      }
    ]
  }
})

async function loadOverview() {
  loading.value = true
  try {
    const data = await request.get('/api/stats/overview', { params: { date: date.value, campusId: campusId.value || undefined } })
    Object.assign(ov, data)
  } finally {
    loading.value = false
  }
}

async function loadCharts() {
  if (!store.hasPerm('stats:view')) return
  const params = { startDate: date.value, endDate: date.value, campusId: campusId.value || undefined }
  const [hour, dept, mode] = await Promise.all([
    request.get('/api/stats/analysis', { params: { ...params, dimension: 'hour' } }),
    request.get('/api/stats/analysis', { params: { ...params, dimension: 'dept' } }),
    request.get('/api/stats/analysis', { params: { ...params, dimension: 'mode' } })
  ])
  hourData.value = hour.items || []
  deptData.value = dept.items || []
  modeData.value = mode.items || []
  const end = dayjs(date.value)
  const start = end.subtract(6, 'day')
  const trend = await request.get('/api/stats/analysis', {
    params: { dimension: 'trend', granularity: 'day', startDate: start.format('YYYY-MM-DD'), endDate: end.format('YYYY-MM-DD'), campusId: campusId.value || undefined }
  })
  trendData.value = trend.items || []
}

async function loadAll() {
  await loadOverview().catch(() => {})
  await loadCharts().catch(() => {})
}

async function init() {
  const opt = await store.loadOptions().catch(() => null)
  campuses.value = opt ? opt.campuses : []
  await loadAll()
}

function goRecords() {
  router.push({ path: '/records', query: { startTime: date.value, endTime: date.value } })
}

function goAnomalies() {
  router.push({ path: '/anomalies', query: { startTime: date.value, endTime: date.value } })
}

// 设备在线率 → 设备台账（只看启用且离线的设备，便于定位掉线终端）
function goDevices() {
  if (!store.hasPerm('base:device')) {
    ElMessage.info('当前账号无「门禁设备台账」查看权限，请联系管理员分配后查看设备明细')
    return
  }
  router.push({ path: '/base/devices', query: { online: 'false', status: '1' } })
}

onMounted(init)
</script>

<style scoped>
.chart-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.panel-title {
  font-size: 15px;
  font-weight: 700;
  color: #16304f;
  margin-bottom: 10px;
}

@media (max-width: 1100px) {
  .chart-grid {
    grid-template-columns: 1fr;
  }
}
</style>
