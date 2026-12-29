<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="page-title">门禁设备台账</div>
        <div class="page-desc">维护设备编号、型号、所属点位、通信方式与启用状态；在线状态依据最近上报时间判定（阈值 {{ onlineMinutes }} 分钟），停用设备的上报数据将被拒收并记录</div>
      </div>
      <div>
        <el-button type="primary" :disabled="!canEdit" @click="openAdd"><el-icon><Plus /></el-icon>登记设备</el-button>
      </div>
    </div>

    <div class="panel panel-tight">
      <div class="toolbar">
        <el-input v-model="filters.keyword" placeholder="设备编号 / 名称" clearable style="width: 200px" @keyup.enter="handleQuery" />
        <el-select v-model="filters.pointId" placeholder="全部点位" clearable style="width: 180px">
          <el-option v-for="p in options.points" :key="p.id" :label="p.pointName" :value="p.id" />
        </el-select>
        <el-select v-model="filters.status" placeholder="启用状态" clearable style="width: 120px">
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
        <el-select v-model="filters.online" placeholder="在线状态" clearable style="width: 120px">
          <el-option label="在线" :value="true" />
          <el-option label="离线" :value="false" />
        </el-select>
        <el-button type="primary" @click="handleQuery"><el-icon><Search /></el-icon>查询</el-button>
        <el-button @click="reset">重置</el-button>
      </div>
    </div>

    <div class="panel">
      <el-table :data="rows" v-loading="loading" border stripe size="small" style="width: 100%">
        <el-table-column prop="deviceCode" label="设备编号" width="105" />
        <el-table-column prop="deviceName" label="设备名称" min-width="150" show-overflow-tooltip />
        <el-table-column prop="model" label="型号" width="100" />
        <el-table-column label="所属楼宇 / 点位" min-width="160" show-overflow-tooltip>
          <template #default="{ row }">{{ row.buildingName }} / {{ row.pointName }}</template>
        </el-table-column>
        <el-table-column label="通信方式" width="90">
          <template #default="{ row }">{{ store.dictName('comm_type', row.commType) }}</template>
        </el-table-column>
        <el-table-column label="在线状态" width="92">
          <template #default="{ row }">
            <el-tag size="small" :type="row.online ? 'success' : 'info'" effect="light">
              {{ row.online ? '在线' : '离线' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="lastReportTime" label="最近上报时间" width="160">
          <template #default="{ row }">{{ row.lastReportTime || '—' }}</template>
        </el-table-column>
        <el-table-column label="启用状态" width="86">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : 'danger'" effect="plain">
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="上报凭证" width="150">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="copyCredential(row.credential)">
              {{ row.credential && row.credential.length > 14 ? row.credential.slice(0, 14) + '…' : row.credential }}
              <el-icon style="margin-left: 2px"><CopyDocument /></el-icon>
            </el-button>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" :disabled="!canEdit" @click="openEdit(row)">编辑</el-button>
            <el-button link :type="row.status === 1 ? 'warning' : 'success'" size="small" :disabled="!canEdit" @click="toggleStatus(row)">
              {{ row.status === 1 ? '停用' : '启用' }}
            </el-button>
            <el-button link type="danger" size="small" :disabled="!canEdit" @click="remove(row)">删除</el-button>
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

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑设备' : '登记设备'" width="520px" destroy-on-close>
      <el-form label-width="96px">
        <el-form-item label="设备编号" required><el-input v-model="form.deviceCode" maxlength="32" placeholder="如 DEV013" /></el-form-item>
        <el-form-item label="设备名称" required><el-input v-model="form.deviceName" maxlength="60" /></el-form-item>
        <el-form-item label="型号"><el-input v-model="form.model" maxlength="60" placeholder="如 ZK-T800" /></el-form-item>
        <el-form-item label="所属点位" required>
          <el-select v-model="form.pointId" filterable style="width: 100%">
            <el-option v-for="p in options.points" :key="p.id" :label="p.pointName + '（' + p.buildingName + '）'" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="通信方式" required>
          <el-select v-model="form.commType" style="width: 100%">
            <el-option v-for="i in dict('comm_type')" :key="i.itemCode" :label="i.itemName" :value="i.itemCode" />
          </el-select>
        </el-form-item>
        <el-form-item label="上报凭证">
          <el-input v-model="form.credential" maxlength="64" :placeholder="form.id ? '留空表示不修改凭证' : '留空将自动生成'" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0" />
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
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useRoute } from 'vue-router'
import request from '@/api/request'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const store = useUserStore()
const canEdit = computed(() => store.hasPerm('base:device:edit'))
const options = reactive({ points: [], dicts: {}, params: {} })
const dict = (code) => options.dicts[code] || []
const onlineMinutes = computed(() => options.params.heartbeatOnlineMinutes || 5)

const filters = reactive({ keyword: '', pointId: null, status: null, online: null })
const rows = ref([])
const loading = ref(false)
const page = ref(1)
const size = ref(10)
const total = ref(0)

async function loadList() {
  loading.value = true
  try {
    const params = { page: page.value, size: size.value }
    if (filters.keyword.trim()) params.keyword = filters.keyword.trim()
    if (filters.pointId) params.pointId = filters.pointId
    if (filters.status !== null && filters.status !== '') params.status = filters.status
    if (filters.online !== null && filters.online !== '') params.online = filters.online
    const data = await request.get('/api/devices', { params })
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
  filters.keyword = ''
  filters.pointId = null
  filters.status = null
  filters.online = null
  handleQuery()
}

const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive({ id: null, deviceCode: '', deviceName: '', model: '', pointId: null, commType: 'WIRED', credential: '', status: 1 })

function openAdd() {
  Object.assign(form, { id: null, deviceCode: '', deviceName: '', model: '', pointId: null, commType: 'WIRED', credential: '', status: 1 })
  dialogVisible.value = true
}
function openEdit(row) {
  Object.assign(form, {
    id: row.id,
    deviceCode: row.deviceCode,
    deviceName: row.deviceName,
    model: row.model || '',
    pointId: row.pointId,
    commType: row.commType,
    credential: '',
    status: row.status
  })
  dialogVisible.value = true
}
async function save() {
  if (!form.deviceCode.trim() || !form.deviceName.trim()) {
    ElMessage.warning('设备编号与名称必填')
    return
  }
  if (!form.pointId) {
    ElMessage.warning('请选择所属点位')
    return
  }
  saving.value = true
  try {
    const payload = {
      deviceCode: form.deviceCode.trim(),
      deviceName: form.deviceName.trim(),
      model: form.model,
      pointId: form.pointId,
      commType: form.commType,
      credential: form.credential,
      status: form.status
    }
    if (form.id) await request.put('/api/devices/' + form.id, payload)
    else await request.post('/api/devices', payload)
    ElMessage.success(form.id ? '设备已更新' : '设备已登记')
    dialogVisible.value = false
    await loadList()
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row) {
  const next = row.status === 1 ? 0 : 1
  await request.put('/api/devices/' + row.id + '/status', { status: next })
  ElMessage.success(next === 1 ? '设备已启用' : '设备已停用')
  await loadList()
}

async function remove(row) {
  try {
    await ElMessageBox.confirm('确定删除设备「' + row.deviceCode + '」吗？已产生通行记录的设备仅可停用。', '删除确认', { type: 'warning' })
  } catch (e) {
    return
  }
  await request.delete('/api/devices/' + row.id)
  ElMessage.success('设备已删除')
  await loadList()
}

async function copyCredential(cred) {
  try {
    await navigator.clipboard.writeText(cred || '')
    ElMessage.success('上报凭证已复制')
  } catch (e) {
    ElMessage.info('上报凭证：' + cred)
  }
}

// 概览指标卡跳转时带上 online/status 过滤条件
function applyRouteQuery() {
  const q = route.query || {}
  if (q.online === 'true') filters.online = true
  else if (q.online === 'false') filters.online = false
  if (q.status === '1') filters.status = 1
  else if (q.status === '0') filters.status = 0
  if (q.pointId) filters.pointId = Number(q.pointId)
}

onMounted(async () => {
  const opt = await store.loadOptions().catch(() => null)
  if (opt) {
    options.points = opt.points || []
    options.dicts = opt.dicts || {}
    options.params = opt.params || {}
  }
  applyRouteQuery()
  await loadList()
})
</script>
