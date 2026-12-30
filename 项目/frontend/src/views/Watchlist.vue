<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="page-title">关注名单管理</div>
        <div class="page-desc">名单内人员在有效期内通行会自动触发「黑名单命中」异常；到期后自动失效，失效后不再命中但历史异常保留</div>
      </div>
      <div>
        <el-button type="primary" @click="openAdd"><el-icon><Plus /></el-icon>新增关注人员</el-button>
      </div>
    </div>

    <div class="panel panel-tight">
      <div class="toolbar">
        <el-input v-model="filters.keyword" placeholder="姓名 / 人员标识 / 关注原因" clearable style="width: 240px" @keyup.enter="handleQuery" />
        <el-select v-model="filters.status" placeholder="全部状态" clearable style="width: 140px">
          <el-option label="生效中" value="ACTIVE" />
          <el-option label="已到期" value="EXPIRED" />
          <el-option label="已解除" value="REVOKED" />
        </el-select>
        <el-button type="primary" @click="handleQuery"><el-icon><Search /></el-icon>查询</el-button>
        <el-button @click="reset">重置</el-button>
      </div>
    </div>

    <div class="panel">
      <el-table :data="rows" v-loading="loading" border stripe size="small" style="width: 100%">
        <el-table-column prop="personName" label="人员" width="100" />
        <el-table-column prop="personNo" label="人员标识" width="120">
          <template #default="{ row }"><span class="mono">{{ row.personNo || '—' }}</span></template>
        </el-table-column>
        <el-table-column prop="deptName" label="院系" width="110">
          <template #default="{ row }">{{ row.deptName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="reason" label="关注原因" min-width="170" show-overflow-tooltip />
        <el-table-column prop="validFrom" label="生效时间" width="160" />
        <el-table-column label="失效时间" width="160">
          <template #default="{ row }">{{ row.validTo || '长期有效' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="88">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTag(row.status)">{{ statusName(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="110" show-overflow-tooltip />
        <el-table-column prop="createdBy" label="创建人" width="90" />
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" :disabled="row.status !== 'ACTIVE'" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" size="small" :disabled="row.status !== 'ACTIVE'" @click="revoke(row)">解除</el-button>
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

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑关注名单' : '新增关注人员'" width="540px" destroy-on-close>
      <el-form label-width="96px">
        <el-form-item label="人员" required>
          <el-select
            v-if="!form.id"
            v-model="form.personId"
            filterable
            remote
            :remote-method="searchPersons"
            :loading="personLoading"
            placeholder="搜索姓名 / 学号 / 工号 / 卡号"
            style="width: 100%"
          >
            <el-option v-for="p in personOptions" :key="p.id" :label="p.name + '（' + (p.personNo || '') + '）' + (p.deptName ? ' · ' + p.deptName : '')" :value="p.id" />
          </el-select>
          <span v-else>{{ form.personName }}（{{ form.personNo || '—' }}）</span>
        </el-form-item>
        <el-form-item label="关注原因" required>
          <el-input v-model="form.reason" type="textarea" :rows="2" maxlength="240" show-word-limit placeholder="请填写关注原因（必填）" />
        </el-form-item>
        <el-form-item label="生效时间" required>
          <el-date-picker v-model="form.validFrom" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" placeholder="选择生效时间" style="width: 100%" />
        </el-form-item>
        <el-form-item label="失效时间">
          <el-date-picker v-model="form.validTo" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" placeholder="不填表示长期有效" style="width: 100%" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" maxlength="200" placeholder="备注信息" />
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
import dayjs from 'dayjs'
import request from '@/api/request'

const filters = reactive({ keyword: '', status: '' })
const page = ref(1)
const size = ref(10)
const total = ref(0)
const rows = ref([])
const loading = ref(false)

function statusTag(s) {
  if (s === 'ACTIVE') return 'success'
  if (s === 'EXPIRED') return 'info'
  return 'warning'
}
function statusName(s) {
  if (s === 'ACTIVE') return '生效中'
  if (s === 'EXPIRED') return '已到期'
  if (s === 'REVOKED') return '已解除'
  return s
}

async function loadList() {
  loading.value = true
  try {
    const params = { page: page.value, size: size.value }
    if (filters.keyword.trim()) params.keyword = filters.keyword.trim()
    if (filters.status) params.status = filters.status
    const data = await request.get('/api/watchlist', { params })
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
  filters.status = ''
  handleQuery()
}

const dialogVisible = ref(false)
const saving = ref(false)
const personLoading = ref(false)
const personOptions = ref([])
const form = reactive({
  id: null,
  personId: null,
  personName: '',
  personNo: '',
  reason: '',
  validFrom: '',
  validTo: '',
  remark: ''
})

async function searchPersons(keyword) {
  personLoading.value = true
  try {
    personOptions.value = await request.get('/api/meta/persons', { params: { keyword: keyword || '', limit: 30 } })
  } finally {
    personLoading.value = false
  }
}

function openAdd() {
  form.id = null
  form.personId = null
  form.personName = ''
  form.personNo = ''
  form.reason = ''
  form.validFrom = dayjs().format('YYYY-MM-DD HH:mm:ss')
  form.validTo = ''
  form.remark = ''
  searchPersons('')
  dialogVisible.value = true
}

function openEdit(row) {
  form.id = row.id
  form.personId = row.personId
  form.personName = row.personName
  form.personNo = row.personNo
  form.reason = row.reason
  form.validFrom = row.validFrom
  form.validTo = row.validTo || ''
  form.remark = row.remark || ''
  dialogVisible.value = true
}

async function save() {
  if (!form.id && !form.personId) {
    ElMessage.warning('请选择关注人员')
    return
  }
  if (!form.reason.trim()) {
    ElMessage.warning('关注原因必填')
    return
  }
  if (!form.validFrom) {
    ElMessage.warning('生效时间必填')
    return
  }
  if (form.validTo && dayjs(form.validTo).isBefore(dayjs(form.validFrom))) {
    ElMessage.warning('失效时间必须晚于生效时间')
    return
  }
  saving.value = true
  try {
    const payload = {
      personId: form.personId,
      reason: form.reason.trim(),
      validFrom: form.validFrom,
      validTo: form.validTo || null,
      remark: form.remark
    }
    if (form.id) {
      // 契约中修改关注名单不含 personId（人员不可变更）
      const { personId, ...updatePayload } = payload
      await request.put('/api/watchlist/' + form.id, updatePayload)
      ElMessage.success('关注名单已更新')
    } else {
      await request.post('/api/watchlist', payload)
      ElMessage.success('已加入关注名单')
    }
    dialogVisible.value = false
    await loadList()
  } finally {
    saving.value = false
  }
}

async function revoke(row) {
  try {
    await ElMessageBox.confirm('确定解除对「' + row.personName + '」的关注吗？解除后不再触发黑名单命中。', '解除确认', { type: 'warning' })
  } catch (e) {
    return
  }
  await request.put('/api/watchlist/' + row.id + '/revoke')
  ElMessage.success('已解除关注')
  await loadList()
}

onMounted(loadList)
</script>
