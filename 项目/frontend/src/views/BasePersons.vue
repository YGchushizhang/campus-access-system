<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="page-title">人员信息管理</div>
        <div class="page-desc">维护学生 / 教职工 / 访客人员信息，用于通行记录匹配与查询；证件号、手机号默认脱敏显示（前 3 后 4 位）</div>
      </div>
      <div class="toolbar">
        <el-button v-if="store.hasPerm('base:person:import')" @click="openImport"><el-icon><Upload /></el-icon>批量导入</el-button>
        <el-button v-if="store.hasPerm('base:person:export')" @click="exportPersons"><el-icon><Download /></el-icon>导出</el-button>
        <el-button type="primary" :disabled="!canEdit" @click="openAdd"><el-icon><Plus /></el-icon>新增人员</el-button>
      </div>
    </div>

    <div class="panel panel-tight">
      <div class="toolbar">
        <el-input v-model="filters.keyword" placeholder="姓名 / 学号 / 工号 / 卡号 / 证件号" clearable style="width: 240px" @keyup.enter="handleQuery" />
        <el-select v-model="filters.personType" placeholder="人员类别" clearable style="width: 130px">
          <el-option v-for="i in dict('person_type')" :key="i.itemCode" :label="i.itemName" :value="i.itemCode" />
        </el-select>
        <el-select v-model="filters.deptId" placeholder="全部院系" clearable style="width: 150px" :disabled="deptLocked">
          <el-option v-for="d in options.depts" :key="d.id" :label="d.deptName" :value="d.id" />
        </el-select>
        <el-select v-model="filters.status" placeholder="状态" clearable style="width: 110px">
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
        <el-button type="primary" @click="handleQuery"><el-icon><Search /></el-icon>查询</el-button>
        <el-button @click="reset">重置</el-button>
      </div>
    </div>

    <div class="panel">
      <el-table :data="rows" v-loading="loading" border stripe size="small" style="width: 100%">
        <el-table-column prop="name" label="姓名" width="86" />
        <el-table-column label="人员类别" width="80">
          <template #default="{ row }">{{ store.dictName('person_type', row.personType) }}</template>
        </el-table-column>
        <el-table-column prop="personNo" label="人员标识" width="120">
          <template #default="{ row }"><span class="mono">{{ row.personNo || '—' }}</span></template>
        </el-table-column>
        <el-table-column prop="idCard" label="证件号（脱敏）" width="150" show-overflow-tooltip>
          <template #default="{ row }"><span class="mono">{{ row.idCard || '—' }}</span></template>
        </el-table-column>
        <el-table-column prop="phone" label="手机号（脱敏）" width="120">
          <template #default="{ row }">{{ row.phone || '—' }}</template>
        </el-table-column>
        <el-table-column prop="cardNo" label="门禁卡号" width="120">
          <template #default="{ row }"><span class="mono">{{ row.cardNo || '—' }}</span></template>
        </el-table-column>
        <el-table-column prop="deptName" label="院系" width="110">
          <template #default="{ row }">{{ row.deptName || '—' }}</template>
        </el-table-column>
        <el-table-column label="有效期" width="180">
          <template #default="{ row }">{{ (row.validFrom || '—') + ' ~ ' + (row.validTo || '—') }}</template>
        </el-table-column>
        <el-table-column label="状态" width="76">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" :disabled="!canEdit" @click="openEdit(row)">编辑</el-button>
            <el-button link :type="row.status === 1 ? 'warning' : 'success'" size="small" :disabled="!canEdit" @click="toggleStatus(row)">
              {{ row.status === 1 ? '停用' : '启用' }}
            </el-button>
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
          @current-change="loadList"
        />
      </div>
    </div>

    <!-- 新增/编辑 -->
    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑人员' : '新增人员'" width="560px" destroy-on-close>
      <el-form label-width="94px">
        <el-form-item label="姓名" required><el-input v-model="form.name" maxlength="32" /></el-form-item>
        <el-form-item label="人员类别" required>
          <el-select v-model="form.personType" style="width: 100%">
            <el-option v-for="i in dict('person_type')" :key="i.itemCode" :label="i.itemName" :value="i.itemCode" />
          </el-select>
        </el-form-item>
        <el-form-item label="学号"><el-input v-model="form.studentNo" maxlength="32" placeholder="学生填写学号" /></el-form-item>
        <el-form-item label="工号"><el-input v-model="form.staffNo" maxlength="32" placeholder="教职工填写工号" /></el-form-item>
        <el-form-item label="证件号">
          <el-input v-model="form.idCard" maxlength="32" :placeholder="form.id ? '留空表示保持不变（列表为脱敏显示）' : '证件号（学号、工号、证件号至少填写一个）'" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="form.phone" maxlength="20" :placeholder="form.id ? '留空表示保持不变（列表为脱敏显示）' : '手机号'" />
        </el-form-item>
        <el-form-item label="门禁卡号"><el-input v-model="form.cardNo" maxlength="32" placeholder="如 C100100001" /></el-form-item>
        <el-form-item label="所属院系">
          <el-select v-model="form.deptId" placeholder="访客可留空" clearable style="width: 100%">
            <el-option v-for="d in options.depts" :key="d.id" :label="d.deptName" :value="d.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="有效期起">
          <el-date-picker v-model="form.validFrom" type="date" value-format="YYYY-MM-DD" placeholder="选择日期" style="width: 100%" />
        </el-form-item>
        <el-form-item label="有效期止">
          <el-date-picker v-model="form.validTo" type="date" value-format="YYYY-MM-DD" placeholder="选择日期" style="width: 100%" />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <!-- 批量导入 -->
    <el-dialog v-model="importVisible" title="人员批量导入" width="680px" destroy-on-close>
      <div class="muted" style="margin-bottom: 12px; font-size: 13px">
        步骤：下载模板 → 填写后上传预校验 → 查看校验结果 → 确认导入。支持 xlsx / xls / csv，单次最多 10000 条；错误行不写入并按行号列出原因。
      </div>
      <div class="toolbar">
        <el-button @click="download('/api/persons/import/template', { fallbackName: '人员导入模板.xlsx' })"><el-icon><Download /></el-icon>下载模板</el-button>
        <el-upload :show-file-list="false" :http-request="handleUpload" accept=".xlsx,.xls,.csv">
          <el-button type="primary" :loading="uploading"><el-icon><Upload /></el-icon>上传并预校验</el-button>
        </el-upload>
      </div>
      <div v-if="preResult" class="pre-box">
        <div class="pre-summary">
          <span>文件：{{ preResult.fileName }}</span>
          <span>总行数 <b>{{ preResult.total }}</b></span>
          <span class="text-success">可导入 <b>{{ preResult.validCount }}</b></span>
          <span class="text-danger">错误 <b>{{ preResult.invalidCount }}</b></span>
        </div>
        <el-table v-if="preResult.errors && preResult.errors.length" :data="preResult.errors" size="small" border max-height="200">
          <el-table-column prop="row" label="行号" width="70" />
          <el-table-column prop="reason" label="错误原因" />
        </el-table>
        <div style="margin-top: 10px">
          <el-button type="success" :loading="confirming" :disabled="preResult.validCount === 0" @click="confirmImport">
            确认导入（{{ preResult.validCount }} 条有效数据）
          </el-button>
          <el-button @click="preResult = null">放弃本批次</el-button>
        </div>
      </div>
      <div v-if="importResult" style="margin-top: 12px">
        <el-alert
          :type="importResult.failCount === 0 ? 'success' : 'warning'"
          :closable="false"
          :title="'导入完成：总数 ' + importResult.total + '，成功 ' + importResult.successCount + '，失败 ' + importResult.failCount"
        />
        <el-table v-if="importResult.errors && importResult.errors.length" :data="importResult.errors" size="small" border max-height="200" style="margin-top: 8px">
          <el-table-column prop="row" label="行号" width="70" />
          <el-table-column prop="reason" label="失败原因" />
        </el-table>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request, { download } from '@/api/request'
import { useUserStore } from '@/stores/user'

const store = useUserStore()
const canEdit = computed(() => store.hasPerm('base:person:edit'))
const deptLocked = computed(() => store.user && store.user.dataScope === 'DEPT')
const options = reactive({ depts: [], dicts: {} })
const dict = (code) => options.dicts[code] || []

const filters = reactive({ keyword: '', personType: '', deptId: null, status: null })
const rows = ref([])
const loading = ref(false)
const page = ref(1)
const size = ref(10)
const total = ref(0)

function filterParams() {
  const p = {}
  if (filters.keyword.trim()) p.keyword = filters.keyword.trim()
  if (filters.personType) p.personType = filters.personType
  if (filters.deptId) p.deptId = filters.deptId
  if (filters.status !== null && filters.status !== '') p.status = filters.status
  return p
}

async function loadList() {
  loading.value = true
  try {
    const data = await request.get('/api/persons', { params: { ...filterParams(), page: page.value, size: size.value } })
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
  filters.personType = ''
  filters.deptId = deptLocked.value ? store.user.deptId : null
  filters.status = null
  handleQuery()
}

const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive({
  id: null, name: '', personType: 'STUDENT', studentNo: '', staffNo: '', idCard: '', phone: '', cardNo: '',
  deptId: null, validFrom: '', validTo: '', status: 1
})

function openAdd() {
  Object.assign(form, {
    id: null, name: '', personType: 'STUDENT', studentNo: '', staffNo: '', idCard: '', phone: '', cardNo: '',
    deptId: deptLocked.value ? store.user.deptId : null, validFrom: '2024-09-01', validTo: '2028-08-31', status: 1
  })
  dialogVisible.value = true
}
function openEdit(row) {
  Object.assign(form, {
    id: row.id,
    name: row.name,
    personType: row.personType,
    studentNo: row.studentNo || '',
    staffNo: row.staffNo || '',
    idCard: '',
    phone: '',
    cardNo: row.cardNo || '',
    deptId: row.deptId,
    validFrom: row.validFrom || '',
    validTo: row.validTo || '',
    status: row.status
  })
  dialogVisible.value = true
}

async function save() {
  if (!form.name.trim()) {
    ElMessage.warning('姓名必填')
    return
  }
  if (!form.studentNo.trim() && !form.staffNo.trim() && !form.idCard.trim()) {
    // 编辑时列表证件号为脱敏值不回填，仅持证件号的人员需重新填写完整证件号（DIF-05）
    ElMessage.warning(form.id
      ? '该人员仅以证件号标识，列表中的证件号为脱敏值，请重新填写完整证件号后再保存'
      : '学号、工号、证件号至少填写一个')
    return
  }
  saving.value = true
  try {
    // 契约中人员请求体不含 id，主键通过路径传递
    const { id, ...payload } = form
    if (form.id) await request.put('/api/persons/' + form.id, payload)
    else await request.post('/api/persons', payload)
    ElMessage.success(form.id ? '人员信息已更新' : '人员已新增')
    dialogVisible.value = false
    await loadList()
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row) {
  const next = row.status === 1 ? 0 : 1
  await request.put('/api/persons/' + row.id + '/status', { status: next })
  ElMessage.success(next === 1 ? '人员已启用' : '人员已停用')
  await loadList()
}

async function exportPersons() {
  await download('/api/persons/export', { params: filterParams(), fallbackName: '人员信息.xlsx' })
  ElMessage.success('人员信息已导出')
}

// 导入
const importVisible = ref(false)
const uploading = ref(false)
const confirming = ref(false)
const preResult = ref(null)
const importResult = ref(null)

function openImport() {
  preResult.value = null
  importResult.value = null
  importVisible.value = true
}

async function handleUpload(opt) {
  const formData = new FormData()
  formData.append('file', opt.file)
  uploading.value = true
  importResult.value = null
  try {
    preResult.value = await request.post('/api/persons/import/precheck', formData)
    ElMessage.success('预校验完成：有效 ' + preResult.value.validCount + ' 条，错误 ' + preResult.value.invalidCount + ' 条')
  } finally {
    uploading.value = false
  }
}

async function confirmImport() {
  if (!preResult.value) return
  confirming.value = true
  try {
    importResult.value = await request.post('/api/persons/import/confirm', { batchId: preResult.value.batchId })
    preResult.value = null
    ElMessage.success('导入完成：成功 ' + importResult.value.successCount + ' 条，失败 ' + importResult.value.failCount + ' 条')
    await loadList()
  } finally {
    confirming.value = false
  }
}

onMounted(async () => {
  const opt = await store.loadOptions().catch(() => null)
  if (opt) {
    options.depts = opt.depts || []
    options.dicts = opt.dicts || {}
  }
  if (deptLocked.value) {
    filters.deptId = store.user.deptId
  }
  await loadList()
})
</script>

<style scoped>
.pre-box {
  margin-top: 12px;
  padding: 10px;
  border: 1px dashed #cbd5e1;
  border-radius: 8px;
  background: #fbfcfe;
}

.pre-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
  font-size: 13px;
  margin-bottom: 8px;
  color: #334155;
}
</style>
