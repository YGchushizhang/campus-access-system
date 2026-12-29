<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="page-title">数据接入中心</div>
        <div class="page-desc">历史数据批量导入、离线补传对账、未匹配记录认领/作废、上报拒收日志查询</div>
      </div>
    </div>

    <div class="panel">
      <el-tabs v-model="activeTab" @tab-change="onTabChange">
        <!-- 待认领处理 -->
        <el-tab-pane label="待认领处理" name="claims">
          <div class="toolbar" style="margin-bottom: 12px">
            <div>
              <span class="filter-label">记录时间范围</span>
              <el-date-picker
                v-model="claimTimeRange"
                type="datetimerange"
                value-format="YYYY-MM-DD HH:mm:ss"
                range-separator="~"
                start-placeholder="开始时间"
                end-placeholder="结束时间"
                style="width: 380px"
              />
            </div>
            <el-button type="primary" @click="queryClaims"><el-icon><Search /></el-icon>查询待认领</el-button>
            <div class="toolbar-spacer"></div>
            <div class="muted">共 {{ claimTotal }} 条待认领记录</div>
          </div>
          <el-alert
            v-if="!store.hasPerm('ingest:edit')"
            type="info"
            :closable="false"
            title="当前账号仅可查看待认领列表，认领与作废操作需要「导入/认领/对账操作」权限。"
            style="margin-bottom: 10px"
          />
          <el-table :data="claimRows" v-loading="claimLoading" border stripe size="small" style="width: 100%">
            <el-table-column prop="passTime" label="通行时间" width="160" />
            <el-table-column prop="personKey" label="人员标识（未匹配）" width="150">
              <template #default="{ row }"><span class="mono">{{ row.personKey || '—' }}</span></template>
            </el-table-column>
            <el-table-column label="设备" width="110">
              <template #default="{ row }">{{ row.deviceCode }}</template>
            </el-table-column>
            <el-table-column label="楼宇 / 点位" min-width="170" show-overflow-tooltip>
              <template #default="{ row }">{{ row.pointName }} / {{ row.buildingName }}</template>
            </el-table-column>
            <el-table-column label="方向" width="64">
              <template #default="{ row }">{{ store.dictName('direction', row.direction) }}</template>
            </el-table-column>
            <el-table-column label="方式" width="70">
              <template #default="{ row }">{{ store.dictName('pass_mode', row.passMode) }}</template>
            </el-table-column>
            <el-table-column label="结果" width="70">
              <template #default="{ row }">{{ store.dictName('pass_result', row.passResult) }}</template>
            </el-table-column>
            <el-table-column label="事件唯一号" min-width="150" show-overflow-tooltip>
              <template #default="{ row }"><span class="mono">{{ row.eventId }}</span></template>
            </el-table-column>
            <el-table-column label="操作" width="120" fixed="right" v-if="store.hasPerm('ingest:edit')">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openClaim(row)">认领</el-button>
                <el-button link type="danger" size="small" @click="openVoid(row)">作废</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="pager">
            <el-pagination
              v-model:current-page="claimPage"
              v-model:page-size="claimSize"
              :page-sizes="[10, 20, 50]"
              :total="claimTotal"
              layout="total, sizes, prev, pager, next, jumper"
              background
              @size-change="queryClaims"
              @current-change="loadClaims"
            />
          </div>
        </el-tab-pane>

        <!-- 批量导入 -->
        <el-tab-pane label="批量导入" name="import">
          <el-alert
            v-if="!store.hasPerm('ingest:edit')"
            type="info"
            :closable="false"
            title="当前账号仅可查看导入记录，上传与确认导入需要「导入/认领/对账操作」权限。"
            style="margin-bottom: 10px"
          />
          <div class="import-grid">
            <div class="import-card">
              <div class="import-title"><el-icon><Document /></el-icon>通行记录批量导入</div>
              <div class="import-desc">支持 Excel(xlsx/xls) / CSV，单次最多 10000 条；错误行逐行定位且不写入。</div>
              <div class="import-actions">
                <el-button size="small" @click="downloadTemplate('/api/ingest/records/template', '通行记录导入模板.xlsx')">
                  <el-icon><Download /></el-icon>下载模板
                </el-button>
                <el-upload
                  :show-file-list="false"
                  :http-request="(opt) => uploadFile('record', opt)"
                  accept=".xlsx,.xls,.csv"
                  :disabled="!store.hasPerm('ingest:edit')"
                >
                  <el-button size="small" type="primary" :loading="recordUploading" :disabled="!store.hasPerm('ingest:edit')">
                    <el-icon><Upload /></el-icon>上传并预校验
                  </el-button>
                </el-upload>
              </div>
              <div v-if="recordPre" class="pre-box">
                <div class="pre-summary">
                  <span>文件：{{ recordPre.fileName }}</span>
                  <span>总行数 <b>{{ recordPre.total }}</b></span>
                  <span class="text-success">可导入 <b>{{ recordPre.validCount }}</b></span>
                  <span class="text-danger">错误 <b>{{ recordPre.invalidCount }}</b></span>
                </div>
                <el-table v-if="recordPre.errors && recordPre.errors.length" :data="recordPre.errors" size="small" border max-height="180">
                  <el-table-column prop="row" label="行号" width="70" />
                  <el-table-column prop="reason" label="错误原因" />
                </el-table>
                <div style="margin-top: 10px">
                  <el-button type="success" :loading="recordConfirming" :disabled="recordPre.validCount === 0" @click="confirmImport('record')">
                    确认导入（{{ recordPre.validCount }} 条有效数据）
                  </el-button>
                  <el-button @click="recordPre = null">放弃本批次</el-button>
                </div>
              </div>
              <div v-if="recordResult" class="result-box">
                <el-alert
                  :type="recordResult.failCount === 0 ? 'success' : 'warning'"
                  :closable="false"
                  :title="'导入完成：总数 ' + recordResult.total + '，成功 ' + recordResult.successCount + '，失败 ' + recordResult.failCount"
                />
                <el-table v-if="recordResult.errors && recordResult.errors.length" :data="recordResult.errors" size="small" border max-height="180" style="margin-top: 8px">
                  <el-table-column prop="row" label="行号" width="70" />
                  <el-table-column prop="reason" label="失败原因" />
                </el-table>
              </div>
            </div>

            <div class="import-card" v-if="store.hasPerm('base:person:import')">
              <div class="import-title"><el-icon><User /></el-icon>人员信息批量导入</div>
              <div class="import-desc">按模板导入学生 / 教职工 / 访客信息，校验学号、工号、门禁卡号唯一性，错误行不写入。</div>
              <div class="import-actions">
                <el-button size="small" @click="downloadTemplate('/api/persons/import/template', '人员导入模板.xlsx')">
                  <el-icon><Download /></el-icon>下载模板
                </el-button>
                <el-upload
                  :show-file-list="false"
                  :http-request="(opt) => uploadFile('person', opt)"
                  accept=".xlsx,.xls,.csv"
                  :disabled="!store.hasPerm('base:person:import')"
                >
                  <el-button size="small" type="primary" :loading="personUploading" :disabled="!store.hasPerm('base:person:import')">
                    <el-icon><Upload /></el-icon>上传并预校验
                  </el-button>
                </el-upload>
              </div>
              <div v-if="personPre" class="pre-box">
                <div class="pre-summary">
                  <span>文件：{{ personPre.fileName }}</span>
                  <span>总行数 <b>{{ personPre.total }}</b></span>
                  <span class="text-success">可导入 <b>{{ personPre.validCount }}</b></span>
                  <span class="text-danger">错误 <b>{{ personPre.invalidCount }}</b></span>
                </div>
                <el-table v-if="personPre.errors && personPre.errors.length" :data="personPre.errors" size="small" border max-height="180">
                  <el-table-column prop="row" label="行号" width="70" />
                  <el-table-column prop="reason" label="错误原因" />
                </el-table>
                <div style="margin-top: 10px">
                  <el-button type="success" :loading="personConfirming" :disabled="personPre.validCount === 0" @click="confirmImport('person')">
                    确认导入（{{ personPre.validCount }} 条有效数据）
                  </el-button>
                  <el-button @click="personPre = null">放弃本批次</el-button>
                </div>
              </div>
              <div v-if="personResult" class="result-box">
                <el-alert
                  :type="personResult.failCount === 0 ? 'success' : 'warning'"
                  :closable="false"
                  :title="'导入完成：总数 ' + personResult.total + '，成功 ' + personResult.successCount + '，失败 ' + personResult.failCount"
                />
                <el-table v-if="personResult.errors && personResult.errors.length" :data="personResult.errors" size="small" border max-height="180" style="margin-top: 8px">
                  <el-table-column prop="row" label="行号" width="70" />
                  <el-table-column prop="reason" label="失败原因" />
                </el-table>
              </div>
            </div>
          </div>

          <div class="block-title" style="margin-top: 18px">最近导入任务</div>
          <el-table :data="tasks" v-loading="taskLoading" border size="small" style="width: 100%">
            <el-table-column prop="createdAt" label="提交时间" width="160" />
            <el-table-column label="类型" width="90">
              <template #default="{ row }">{{ row.taskType === 'PERSON' ? '人员' : '通行记录' }}</template>
            </el-table-column>
            <el-table-column prop="fileName" label="文件名" min-width="180" show-overflow-tooltip />
            <el-table-column prop="totalCount" label="总行数" width="80" />
            <el-table-column prop="validCount" label="有效行" width="80" />
            <el-table-column prop="successCount" label="成功" width="70" />
            <el-table-column prop="failCount" label="失败" width="70" />
            <el-table-column prop="status" label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 'SUCCESS' ? 'success' : (row.status === 'PRECHECKED' ? 'info' : 'danger')">
                  {{ row.status === 'SUCCESS' ? '已完成' : (row.status === 'PRECHECKED' ? '预校验' : '失败') }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="operatorName" label="操作人" width="100" />
          </el-table>
        </el-tab-pane>

        <!-- 离线对账 -->
        <el-tab-pane label="离线对账" name="reconcile">
          <div class="toolbar" style="margin-bottom: 14px">
            <div>
              <span class="filter-label">门禁设备</span>
              <el-select v-model="reconcileForm.deviceId" placeholder="请选择设备" filterable style="width: 240px">
                <el-option v-for="d in deviceOptions" :key="d.id" :label="d.deviceCode + ' · ' + d.deviceName" :value="d.id" />
              </el-select>
            </div>
            <div>
              <span class="filter-label">对账时间窗口</span>
              <el-date-picker
                v-model="reconcileForm.timeRange"
                type="datetimerange"
                value-format="YYYY-MM-DD HH:mm:ss"
                range-separator="~"
                start-placeholder="开始时间"
                end-placeholder="结束时间"
                style="width: 360px"
              />
            </div>
            <div>
              <span class="filter-label">缺失判定间隔（分钟）</span>
              <el-input-number v-model="reconcileForm.gapMinutes" :min="1" :max="1440" style="width: 140px" />
            </div>
            <el-button type="primary" :loading="reconciling" @click="doReconcile"><el-icon><Search /></el-icon>发起对账</el-button>
          </div>
          <el-alert type="info" :closable="false" title="对账口径：统计窗口内该设备正常状态通行记录，相邻记录间隔（含窗口首尾）超过判定间隔的时段列为缺失时段；补录后重新发起对账复核。" style="margin-bottom: 12px" />
          <template v-if="reconcileResult">
            <el-descriptions :column="3" size="small" border style="margin-bottom: 12px">
              <el-descriptions-item label="设备编号">{{ reconcileResult.deviceCode }}</el-descriptions-item>
              <el-descriptions-item label="设备名称">{{ reconcileResult.deviceName }}</el-descriptions-item>
              <el-descriptions-item label="窗口内记录数">{{ reconcileResult.recordCount }} 条</el-descriptions-item>
              <el-descriptions-item label="对账窗口" :span="2">{{ reconcileResult.startTime }} ~ {{ reconcileResult.endTime }}</el-descriptions-item>
              <el-descriptions-item label="判定间隔">{{ reconcileResult.gapMinutes }} 分钟</el-descriptions-item>
            </el-descriptions>
            <el-alert
              v-if="!reconcileResult.gaps || reconcileResult.gaps.length === 0"
              type="success"
              :closable="false"
              title="对账完成：未发现超过判定间隔的缺失时段"
            />
            <el-table v-else :data="reconcileResult.gaps" border size="small" style="width: 100%">
              <el-table-column type="index" label="序号" width="70" />
              <el-table-column prop="startTime" label="缺失开始时间" width="180" />
              <el-table-column prop="endTime" label="缺失结束时间" width="180" />
              <el-table-column prop="minutes" label="缺失时长（分钟）" width="160" />
              <el-table-column label="处理建议" min-width="220">
                <template #default>
                  <span class="muted">可通过批量导入补录该时段数据后重新对账复核；无法补齐时登记待处理</span>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="130" fixed="right">
                <template #default="{ row }">
                  <el-tag v-if="row.pending" size="small" type="warning" effect="light">已登记待处理</el-tag>
                  <el-button v-else link type="primary" size="small" :disabled="!store.hasPerm('ingest:edit')" @click="openPending(row)">
                    登记待处理
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
          </template>
        </el-tab-pane>

        <!-- 拒收日志 -->
        <el-tab-pane label="拒收日志" name="rejects">
          <div class="toolbar" style="margin-bottom: 12px">
            <el-input v-model="rejectFilters.deviceCode" placeholder="设备编号" clearable style="width: 150px" />
            <el-input v-model="rejectFilters.eventId" placeholder="事件唯一号" clearable style="width: 170px" />
            <el-date-picker
              v-model="rejectTimeRange"
              type="datetimerange"
              value-format="YYYY-MM-DD HH:mm:ss"
              range-separator="~"
              start-placeholder="开始时间"
              end-placeholder="结束时间"
              style="width: 360px"
            />
            <el-button type="primary" @click="queryRejects"><el-icon><Search /></el-icon>查询</el-button>
            <el-button @click="resetRejects">重置</el-button>
          </div>
          <el-table :data="rejectRows" v-loading="rejectLoading" border stripe size="small" style="width: 100%">
            <el-table-column prop="createdAt" label="拒收时间" width="160" />
            <el-table-column prop="deviceCode" label="设备编号" width="120">
              <template #default="{ row }">{{ row.deviceCode || '—' }}</template>
            </el-table-column>
            <el-table-column prop="eventId" label="事件唯一号" width="170">
              <template #default="{ row }"><span class="mono">{{ row.eventId || '—' }}</span></template>
            </el-table-column>
            <el-table-column prop="reason" label="拒收原因" min-width="200" />
            <el-table-column prop="rawPayload" label="原始报文（截断）" min-width="220" show-overflow-tooltip>
              <template #default="{ row }"><span class="mono" style="font-size: 12px">{{ row.rawPayload }}</span></template>
            </el-table-column>
          </el-table>
          <div class="pager">
            <el-pagination
              v-model:current-page="rejectPage"
              v-model:page-size="rejectSize"
              :page-sizes="[10, 20, 50]"
              :total="rejectTotal"
              layout="total, sizes, prev, pager, next, jumper"
              background
              @size-change="queryRejects"
              @current-change="loadRejects"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>

    <!-- 认领弹窗 -->
    <el-dialog v-model="claimVisible" title="认领待认领记录" width="500px" destroy-on-close>
      <el-form label-width="90px">
        <el-form-item label="记录事件号"><span class="mono">{{ claimTarget && claimTarget.eventId }}</span></el-form-item>
        <el-form-item label="通行信息">
          <span>{{ claimTarget && (claimTarget.passTime + ' · ' + claimTarget.pointName + ' · ' + store.dictName('direction', claimTarget.direction)) }}</span>
        </el-form-item>
        <el-form-item label="认领人员" required>
          <el-select
            v-model="claimForm.personId"
            filterable
            remote
            :remote-method="searchPersons"
            :loading="personLoading"
            placeholder="搜索姓名 / 学号 / 工号 / 卡号"
            style="width: 100%"
          >
            <el-option v-for="p in personOptions" :key="p.id" :label="p.name + '（' + (p.personNo || '') + '）' + (p.deptName ? ' · ' + p.deptName : '')" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="认领依据" required>
          <el-input v-model="claimForm.opinion" type="textarea" :rows="3" maxlength="240" show-word-limit placeholder="请填写认领依据（必填），如监控比对、本人确认等" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="claimVisible = false">取消</el-button>
        <el-button type="primary" :loading="claimSubmitting" @click="submitClaim">确认认领</el-button>
      </template>
    </el-dialog>

    <!-- 对账缺失时段登记待处理 -->
    <el-dialog v-model="pendingVisible" title="登记对账缺失时段待处理" width="520px" destroy-on-close>
      <el-form label-width="96px">
        <el-form-item label="门禁设备">
          <span>{{ reconcileResult ? reconcileResult.deviceCode + ' · ' + reconcileResult.deviceName : '—' }}</span>
        </el-form-item>
        <el-form-item label="缺失时段">
          <span class="mono">{{ pendingTarget ? pendingTarget.startTime + ' ~ ' + pendingTarget.endTime : '—' }}</span>
        </el-form-item>
        <el-form-item label="缺失时长">
          <span>{{ pendingTarget ? pendingTarget.minutes : 0 }} 分钟</span>
        </el-form-item>
        <el-form-item label="登记说明" required>
          <el-input
            v-model="pendingForm.opinion"
            type="textarea"
            :rows="3"
            maxlength="240"
            show-word-limit
            placeholder="请填写无法补齐的原因与后续跟进方式（必填）"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pendingVisible = false">取消</el-button>
        <el-button type="primary" :loading="pendingSubmitting" @click="submitPending">确认登记</el-button>
      </template>
    </el-dialog>

    <!-- 作废弹窗 -->
    <el-dialog v-model="voidVisible" title="作废通行记录" width="480px" destroy-on-close>
      <el-form label-width="90px">
        <el-form-item label="记录事件号"><span class="mono">{{ voidTarget && voidTarget.eventId }}</span></el-form-item>
        <el-form-item label="作废依据" required>
          <el-input v-model="voidForm.opinion" type="textarea" :rows="3" maxlength="240" show-word-limit placeholder="请填写作废依据（必填），作废后记录不参与统计" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="voidVisible = false">取消</el-button>
        <el-button type="danger" :loading="voidSubmitting" @click="submitVoid">确认作废</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import dayjs from 'dayjs'
import request, { download } from '@/api/request'
import { useUserStore } from '@/stores/user'

const store = useUserStore()
const activeTab = ref('claims')

// ============ 待认领 ============
const claimTimeRange = ref([])
const claimRows = ref([])
const claimLoading = ref(false)
const claimPage = ref(1)
const claimSize = ref(10)
const claimTotal = ref(0)

async function loadClaims() {
  claimLoading.value = true
  try {
    const params = { status: 'PENDING_CLAIM', page: claimPage.value, size: claimSize.value }
    if (claimTimeRange.value && claimTimeRange.value.length === 2) {
      params.startTime = claimTimeRange.value[0]
      params.endTime = claimTimeRange.value[1]
    }
    const data = await request.get('/api/records', { params })
    claimRows.value = data.list || []
    claimTotal.value = data.total || 0
  } finally {
    claimLoading.value = false
  }
}
function queryClaims() {
  claimPage.value = 1
  loadClaims()
}

const claimVisible = ref(false)
const claimSubmitting = ref(false)
const claimTarget = ref(null)
const claimForm = reactive({ personId: null, opinion: '' })
const personLoading = ref(false)
const personOptions = ref([])

async function searchPersons(keyword) {
  personLoading.value = true
  try {
    personOptions.value = await request.get('/api/meta/persons', { params: { keyword: keyword || '', limit: 30 } })
  } finally {
    personLoading.value = false
  }
}
function openClaim(row) {
  claimTarget.value = row
  claimForm.personId = null
  claimForm.opinion = ''
  searchPersons('')
  claimVisible.value = true
}
async function submitClaim() {
  if (!claimForm.personId) {
    ElMessage.warning('请选择认领人员')
    return
  }
  if (!claimForm.opinion.trim()) {
    ElMessage.warning('请填写认领依据')
    return
  }
  claimSubmitting.value = true
  try {
    await request.post('/api/records/' + claimTarget.value.id + '/claim', {
      personId: claimForm.personId,
      opinion: claimForm.opinion.trim()
    })
    ElMessage.success('认领成功，记录状态已更新为正常')
    claimVisible.value = false
    await loadClaims()
  } finally {
    claimSubmitting.value = false
  }
}

const voidVisible = ref(false)
const voidSubmitting = ref(false)
const voidTarget = ref(null)
const voidForm = reactive({ opinion: '' })
function openVoid(row) {
  voidTarget.value = row
  voidForm.opinion = ''
  voidVisible.value = true
}
async function submitVoid() {
  if (!voidForm.opinion.trim()) {
    ElMessage.warning('请填写作废依据')
    return
  }
  voidSubmitting.value = true
  try {
    await request.post('/api/records/' + voidTarget.value.id + '/void', { opinion: voidForm.opinion.trim() })
    ElMessage.success('记录已标记作废，不再参与统计')
    voidVisible.value = false
    await loadClaims()
  } finally {
    voidSubmitting.value = false
  }
}

// ============ 批量导入 ============
const recordPre = ref(null)
const recordResult = ref(null)
const recordUploading = ref(false)
const recordConfirming = ref(false)
const personPre = ref(null)
const personResult = ref(null)
const personUploading = ref(false)
const personConfirming = ref(false)
const tasks = ref([])
const taskLoading = ref(false)

function downloadTemplate(url, fallbackName) {
  download(url, { fallbackName }).catch(() => {})
}

async function uploadFile(kind, opt) {
  const file = opt.file
  const isRecord = kind === 'record'
  const formData = new FormData()
  formData.append('file', file)
  if (isRecord) {
    recordUploading.value = true
    recordResult.value = null
  } else {
    personUploading.value = true
    personResult.value = null
  }
  try {
    const url = isRecord ? '/api/ingest/records/precheck' : '/api/persons/import/precheck'
    const data = await request.post(url, formData)
    if (isRecord) {
      recordPre.value = data
    } else {
      personPre.value = data
    }
    ElMessage.success('预校验完成：有效 ' + data.validCount + ' 条，错误 ' + data.invalidCount + ' 条')
    loadTasks()
  } finally {
    if (isRecord) {
      recordUploading.value = false
    } else {
      personUploading.value = false
    }
  }
}

async function confirmImport(kind) {
  const isRecord = kind === 'record'
  const pre = isRecord ? recordPre.value : personPre.value
  if (!pre || !pre.batchId) return
  if (isRecord) {
    recordConfirming.value = true
  } else {
    personConfirming.value = true
  }
  try {
    const url = isRecord ? '/api/ingest/records/confirm' : '/api/persons/import/confirm'
    const data = await request.post(url, { batchId: pre.batchId })
    if (isRecord) {
      recordResult.value = data
      recordPre.value = null
    } else {
      personResult.value = data
      personPre.value = null
    }
    ElMessage.success('导入完成：成功 ' + data.successCount + ' 条，失败 ' + data.failCount + ' 条')
    await loadTasks()
    if (isRecord) loadClaims()
  } finally {
    if (isRecord) {
      recordConfirming.value = false
    } else {
      personConfirming.value = false
    }
  }
}

async function loadTasks() {
  taskLoading.value = true
  try {
    tasks.value = await request.get('/api/ingest/tasks', { params: { limit: 10 } })
  } finally {
    taskLoading.value = false
  }
}

// ============ 对账 ============
const deviceOptions = ref([])
const reconcileForm = reactive({ deviceId: null, timeRange: [], gapMinutes: 30 })
const reconciling = ref(false)
const reconcileResult = ref(null)

async function loadDevices() {
  try {
    const data = await request.get('/api/devices', { params: { page: 1, size: 100 } })
    deviceOptions.value = data.list || []
  } catch (e) {
    deviceOptions.value = []
  }
}

async function doReconcile() {
  if (!reconcileForm.deviceId) {
    ElMessage.warning('请选择门禁设备')
    return
  }
  if (!reconcileForm.timeRange || reconcileForm.timeRange.length !== 2) {
    ElMessage.warning('请选择对账时间窗口')
    return
  }
  reconciling.value = true
  try {
    reconcileResult.value = await request.post('/api/ingest/reconcile', {
      deviceId: reconcileForm.deviceId,
      startTime: reconcileForm.timeRange[0],
      endTime: reconcileForm.timeRange[1],
      gapMinutes: reconcileForm.gapMinutes
    })
  } finally {
    reconciling.value = false
  }
}

// ============ 对账缺失时段登记待处理 ============
const pendingVisible = ref(false)
const pendingSubmitting = ref(false)
const pendingTarget = ref(null)
const pendingForm = reactive({ opinion: '' })

function openPending(row) {
  if (!store.hasPerm('ingest:edit')) {
    ElMessage.warning('当前账号无「导入/认领/对账操作」权限，无法登记待处理')
    return
  }
  pendingTarget.value = row
  pendingForm.opinion = ''
  pendingVisible.value = true
}

async function submitPending() {
  if (!pendingForm.opinion.trim()) {
    ElMessage.warning('请填写登记说明')
    return
  }
  pendingSubmitting.value = true
  try {
    const task = await request.post('/api/ingest/reconcile/pending', {
      deviceId: reconcileResult.value ? reconcileResult.value.deviceId : null,
      startTime: pendingTarget.value.startTime,
      endTime: pendingTarget.value.endTime,
      gapMinutes: reconcileResult.value ? reconcileResult.value.gapMinutes : null,
      opinion: pendingForm.opinion.trim()
    })
    pendingTarget.value.pending = true
    pendingTarget.value.pendingId = task && task.id
    pendingVisible.value = false
    ElMessage.success('缺失时段已登记待处理')
  } finally {
    pendingSubmitting.value = false
  }
}

// ============ 拒收日志 ============
const rejectFilters = reactive({ deviceCode: '', eventId: '' })
const rejectTimeRange = ref([])
const rejectRows = ref([])
const rejectLoading = ref(false)
const rejectPage = ref(1)
const rejectSize = ref(10)
const rejectTotal = ref(0)

async function loadRejects() {
  rejectLoading.value = true
  try {
    const params = { page: rejectPage.value, size: rejectSize.value }
    if (rejectFilters.deviceCode.trim()) params.deviceCode = rejectFilters.deviceCode.trim()
    if (rejectFilters.eventId.trim()) params.eventId = rejectFilters.eventId.trim()
    if (rejectTimeRange.value && rejectTimeRange.value.length === 2) {
      params.startTime = rejectTimeRange.value[0]
      params.endTime = rejectTimeRange.value[1]
    }
    const data = await request.get('/api/ingest/rejects', { params })
    rejectRows.value = data.list || []
    rejectTotal.value = data.total || 0
  } finally {
    rejectLoading.value = false
  }
}
function queryRejects() {
  rejectPage.value = 1
  loadRejects()
}
function resetRejects() {
  rejectFilters.deviceCode = ''
  rejectFilters.eventId = ''
  rejectTimeRange.value = []
  queryRejects()
}

function onTabChange(name) {
  if (name === 'import') {
    loadTasks()
  } else if (name === 'reconcile') {
    loadDevices()
  } else if (name === 'rejects') {
    loadRejects()
  } else if (name === 'claims') {
    loadClaims()
  }
}

onMounted(async () => {
  const opt = await store.loadOptions().catch(() => null)
  if (opt && opt.params) {
    reconcileForm.gapMinutes = opt.params.reconcileGapMinutes || 30
  }
  const now = dayjs()
  claimTimeRange.value = [now.subtract(6, 'day').startOf('day').format('YYYY-MM-DD HH:mm:ss'), now.endOf('day').format('YYYY-MM-DD HH:mm:ss')]
  reconcileForm.timeRange = [now.subtract(1, 'day').format('YYYY-MM-DD HH:mm:ss'), now.format('YYYY-MM-DD HH:mm:ss')]
  loadClaims()
  loadTasks()
})
</script>

<style scoped>
.import-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.import-card {
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 14px;
  background: #fbfcfe;
}

.import-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-weight: 700;
  color: #16304f;
  font-size: 15px;
}

.import-desc {
  color: #6b7280;
  font-size: 12.5px;
  margin: 6px 0 12px;
  line-height: 1.7;
}

.import-actions {
  display: flex;
  gap: 10px;
  align-items: center;
}

.pre-box,
.result-box {
  margin-top: 12px;
  padding: 10px;
  border: 1px dashed #cbd5e1;
  border-radius: 8px;
  background: #fff;
}

.pre-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
  font-size: 13px;
  margin-bottom: 8px;
  color: #334155;
}

.block-title {
  font-weight: 700;
  color: #16304f;
  margin-bottom: 8px;
  font-size: 14px;
}

@media (max-width: 1200px) {
  .import-grid {
    grid-template-columns: 1fr;
  }
}
</style>
