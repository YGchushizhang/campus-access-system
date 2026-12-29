<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="page-title">异常规则配置</div>
        <div class="page-desc">配置 6 类异常通行规则（无权限通行、非工作时段通行、短时多次验证失败、连续进入/反向通行、黑名单命中、陌生人员）；启用的规则对新上报/导入的通行记录实时生效</div>
      </div>
      <div>
        <el-button type="primary" @click="openAdd"><el-icon><Plus /></el-icon>新增规则</el-button>
      </div>
    </div>

    <div class="panel">
      <el-table :data="rules" v-loading="loading" border stripe size="small" style="width: 100%">
        <el-table-column prop="ruleCode" label="规则编号" width="130">
          <template #default="{ row }"><span class="mono">{{ row.ruleCode }}</span></template>
        </el-table-column>
        <el-table-column label="异常类型" width="140">
          <template #default="{ row }">{{ store.dictName('anomaly_type', row.ruleType) }}</template>
        </el-table-column>
        <el-table-column prop="ruleName" label="规则名称" width="140" />
        <el-table-column label="适用点位" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ pointNames(row.pointIds) }}</template>
        </el-table-column>
        <el-table-column label="阈值 / 时段配置" min-width="200">
          <template #default="{ row }">{{ ruleText(row) }}</template>
        </el-table-column>
        <el-table-column label="启用" width="90">
          <template #default="{ row }">
            <el-switch
              :model-value="row.enabled === 1"
              :disabled="!store.hasPerm('anomaly:rule')"
              @change="(val) => toggleEnabled(row, val)"
            />
          </template>
        </el-table-column>
        <el-table-column prop="priority" label="优先级" width="76" />
        <el-table-column prop="remark" label="说明" min-width="170" show-overflow-tooltip />
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" size="small" @click="removeRule(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="muted" style="font-size: 12px; margin-top: 10px">
        提示：规则停用后不再产生新的异常记录，历史异常记录保留可查；阈值范围校验：次数 1～60、分钟数 1～1440。
      </div>
    </div>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑异常规则' : '新增异常规则'" width="560px" destroy-on-close>
      <el-form label-width="110px">
        <el-form-item label="异常类型" required>
          <el-select v-model="form.ruleType" style="width: 100%" @change="onTypeChange">
            <el-option v-for="i in dict('anomaly_type')" :key="i.itemCode" :label="i.itemName" :value="i.itemCode" />
          </el-select>
        </el-form-item>
        <el-form-item label="规则名称" required>
          <el-input v-model="form.ruleName" maxlength="60" placeholder="请输入规则名称" />
        </el-form-item>
        <el-form-item label="适用点位">
          <el-select v-model="form.pointIdArr" multiple collapse-tags collapse-tags-tooltip placeholder="不选则适用全部点位" style="width: 100%">
            <el-option v-for="p in options.points" :key="p.id" :label="p.pointName + '（' + p.buildingName + '）'" :value="p.id" />
          </el-select>
        </el-form-item>

        <template v-if="form.ruleType === 'MULTI_FAIL'">
          <el-form-item label="失败次数阈值" required>
            <el-input-number v-model="form.thresholdCount" :min="1" :max="60" />
            <span class="muted" style="margin-left: 8px">次（1～60）</span>
          </el-form-item>
          <el-form-item label="时间窗口" required>
            <el-input-number v-model="form.thresholdMinutes" :min="1" :max="1440" />
            <span class="muted" style="margin-left: 8px">分钟（1～1440）</span>
          </el-form-item>
        </template>

        <template v-if="form.ruleType === 'REVERSE_PASS'">
          <el-form-item label="连续时间窗口">
            <el-input-number v-model="form.thresholdMinutes" :min="1" :max="1440" />
            <span class="muted" style="margin-left: 8px">分钟（同一人员同一时段内连续同向通行时命中）</span>
          </el-form-item>
        </template>

        <template v-if="form.ruleType === 'OFF_HOURS'">
          <el-form-item label="非工作时段" required>
            <div style="display: flex; align-items: center; gap: 8px; width: 100%">
              <el-time-select v-model="form.startTime" start="00:00" step="00:30" end="23:30" placeholder="开始" style="flex: 1" />
              <span>至</span>
              <el-time-select v-model="form.endTime" start="00:00" step="00:30" end="23:30" placeholder="结束" style="flex: 1" />
            </div>
          </el-form-item>
        </template>

        <el-form-item label="优先级">
          <el-input-number v-model="form.priority" :min="1" :max="99" />
          <span class="muted" style="margin-left: 8px">数值越小越先评估</span>
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <el-form-item label="规则说明">
          <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="240" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/api/request'
import { useUserStore } from '@/stores/user'

const store = useUserStore()
const options = reactive({ points: [], dicts: {} })
const dict = (code) => (options.dicts && options.dicts[code]) || []

const rules = ref([])
const loading = ref(false)

function pointNames(ids) {
  if (!ids) return '全部点位'
  const names = String(ids).split(',').map((s) => Number(s.trim())).filter((n) => !isNaN(n))
    .map((id) => {
      const p = options.points.find((x) => x.id === id)
      return p ? p.pointName : 'ID:' + id
    })
  return names.length ? names.join('、') : '全部点位'
}

function ruleText(rule) {
  const parts = []
  if (rule.thresholdCount) parts.push(rule.thresholdCount + ' 次')
  if (rule.thresholdMinutes) parts.push(rule.thresholdMinutes + ' 分钟内')
  if (rule.startTime && rule.endTime) parts.push(rule.startTime + ' ~ ' + rule.endTime)
  return parts.length ? parts.join(' / ') : '—'
}

async function loadRules() {
  loading.value = true
  try {
    rules.value = await request.get('/api/anomaly-rules')
  } finally {
    loading.value = false
  }
}

const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive({
  id: null,
  ruleType: '',
  ruleName: '',
  pointIdArr: [],
  thresholdCount: null,
  thresholdMinutes: null,
  startTime: '',
  endTime: '',
  priority: 10,
  enabled: 1,
  remark: ''
})

function resetForm() {
  form.id = null
  form.ruleType = ''
  form.ruleName = ''
  form.pointIdArr = []
  form.thresholdCount = null
  form.thresholdMinutes = null
  form.startTime = ''
  form.endTime = ''
  form.priority = 10
  form.enabled = 1
  form.remark = ''
}

function openAdd() {
  resetForm()
  form.ruleType = 'NO_PERMISSION'
  form.ruleName = store.dictName('anomaly_type', 'NO_PERMISSION')
  dialogVisible.value = true
}

function openEdit(row) {
  resetForm()
  form.id = row.id
  form.ruleType = row.ruleType
  form.ruleName = row.ruleName
  form.pointIdArr = row.pointIds ? String(row.pointIds).split(',').filter(Boolean).map((s) => Number(s)) : []
  form.thresholdCount = row.thresholdCount
  form.thresholdMinutes = row.thresholdMinutes
  form.startTime = row.startTime || ''
  form.endTime = row.endTime || ''
  form.priority = row.priority || 10
  form.enabled = row.enabled
  form.remark = row.remark || ''
  dialogVisible.value = true
}

function onTypeChange() {
  const labels = dict('anomaly_type')
  const found = labels.find((i) => i.itemCode === form.ruleType)
  if (found && !form.id) {
    form.ruleName = found.itemName
  }
  if (form.ruleType === 'OFF_HOURS' && !form.startTime) {
    form.startTime = '22:00'
    form.endTime = '06:00'
  }
  if (form.ruleType === 'MULTI_FAIL' && !form.thresholdCount) {
    form.thresholdCount = 3
    form.thresholdMinutes = 5
  }
  if (form.ruleType === 'REVERSE_PASS' && !form.thresholdMinutes) {
    form.thresholdMinutes = 60
  }
}

async function save() {
  if (!form.ruleType) {
    ElMessage.warning('请选择异常类型')
    return
  }
  if (!form.ruleName.trim()) {
    ElMessage.warning('请输入规则名称')
    return
  }
  if (form.ruleType === 'MULTI_FAIL') {
    if (!form.thresholdCount || form.thresholdCount < 1 || form.thresholdCount > 60) {
      ElMessage.warning('失败次数阈值应在 1～60 之间')
      return
    }
    if (!form.thresholdMinutes || form.thresholdMinutes < 1 || form.thresholdMinutes > 1440) {
      ElMessage.warning('时间窗口应在 1～1440 分钟之间')
      return
    }
  }
  if (form.ruleType === 'REVERSE_PASS' && form.thresholdMinutes && (form.thresholdMinutes < 1 || form.thresholdMinutes > 1440)) {
    ElMessage.warning('时间窗口应在 1～1440 分钟之间')
    return
  }
  if (form.ruleType === 'OFF_HOURS' && (!form.startTime || !form.endTime)) {
    ElMessage.warning('请选择非工作时段起止时间')
    return
  }
  const payload = {
    ruleType: form.ruleType,
    ruleName: form.ruleName.trim(),
    pointIds: form.pointIdArr.join(','),
    thresholdCount: ['MULTI_FAIL'].includes(form.ruleType) ? form.thresholdCount : null,
    thresholdMinutes: ['MULTI_FAIL', 'REVERSE_PASS'].includes(form.ruleType) ? form.thresholdMinutes : null,
    startTime: form.ruleType === 'OFF_HOURS' ? form.startTime : null,
    endTime: form.ruleType === 'OFF_HOURS' ? form.endTime : null,
    priority: form.priority,
    enabled: form.enabled,
    remark: form.remark
  }
  saving.value = true
  try {
    if (form.id) {
      await request.put('/api/anomaly-rules/' + form.id, payload)
      ElMessage.success('规则已更新')
    } else {
      await request.post('/api/anomaly-rules', payload)
      ElMessage.success('规则已新增')
    }
    dialogVisible.value = false
    await loadRules()
  } finally {
    saving.value = false
  }
}

async function toggleEnabled(row, val) {
  await request.put('/api/anomaly-rules/' + row.id + '/status', { enabled: val ? 1 : 0 })
  ElMessage.success(val ? '规则已启用' : '规则已停用')
  await loadRules()
}

async function removeRule(row) {
  try {
    await ElMessageBox.confirm('确定删除规则「' + row.ruleName + '（' + row.ruleCode + '）」吗？', '删除确认', { type: 'warning' })
  } catch (e) {
    return
  }
  await request.delete('/api/anomaly-rules/' + row.id)
  ElMessage.success('规则已删除')
  await loadRules()
}

onMounted(async () => {
  const opt = await store.loadOptions().catch(() => null)
  if (opt) {
    options.points = opt.points || []
    options.dicts = opt.dicts || {}
  }
  await loadRules()
})
</script>
