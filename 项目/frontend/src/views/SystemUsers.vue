<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="page-title">用户管理</div>
        <div class="page-desc">维护系统账号、所属角色、数据范围（全校 / 本院系）与脱敏规则；权限与数据范围变更在账号下次登录时生效，变更均记录操作日志</div>
      </div>
      <div>
        <el-button type="primary" :disabled="!canEdit" @click="openAdd"><el-icon><Plus /></el-icon>新增账号</el-button>
      </div>
    </div>

    <div class="panel panel-tight">
      <div class="toolbar">
        <el-input v-model="filters.keyword" placeholder="账号 / 姓名" clearable style="width: 190px" @keyup.enter="handleQuery" />
        <el-select v-model="filters.roleId" placeholder="全部角色" clearable style="width: 180px">
          <el-option v-for="r in roles" :key="r.id" :label="r.roleName" :value="r.id" />
        </el-select>
        <el-select v-model="filters.status" placeholder="账号状态" clearable style="width: 120px">
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
        <el-button type="primary" @click="handleQuery"><el-icon><Search /></el-icon>查询</el-button>
        <el-button @click="reset">重置</el-button>
      </div>
    </div>

    <div class="panel">
      <el-table :data="rows" v-loading="loading" border stripe size="small" style="width: 100%">
        <el-table-column prop="id" label="ID" width="56" />
        <el-table-column prop="username" label="账号" width="120" />
        <el-table-column prop="realName" label="姓名" width="130" />
        <el-table-column prop="roleName" label="角色" width="160" />
        <el-table-column prop="deptName" label="所属院系" width="140">
          <template #default="{ row }">{{ row.deptName || '—' }}</template>
        </el-table-column>
        <el-table-column label="数据范围" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="row.dataScope === 'ALL' ? 'success' : 'warning'" effect="plain">
              {{ row.dataScope === 'ALL' ? '全校' : '本院系' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="敏感字段脱敏" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="row.maskEnabled === 1 ? 'info' : 'danger'" effect="plain">
              {{ row.maskEnabled === 1 ? '脱敏' : '明文' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="150">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : 'danger'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
            <el-tag v-if="row.lockUntil" size="small" type="warning" style="margin-left: 4px">锁定中</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="lastLoginTime" label="最近登录" width="160">
          <template #default="{ row }">{{ row.lastLoginTime || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" :disabled="!canEdit" @click="openEdit(row)">编辑</el-button>
            <el-button link :type="row.status === 1 ? 'warning' : 'success'" size="small" :disabled="!canEdit" @click="toggleStatus(row)">
              {{ row.status === 1 ? '停用' : '启用' }}
            </el-button>
            <el-button link type="primary" size="small" :disabled="!canEdit" @click="openReset(row)">重置口令</el-button>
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

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑账号' : '新增账号'" width="540px" destroy-on-close>
      <el-form label-width="100px">
        <el-form-item label="账号" required>
          <el-input v-model="form.username" maxlength="32" :disabled="!!form.id" placeholder="登录账号" />
        </el-form-item>
        <el-form-item :label="form.id ? '新口令' : '口令'" :required="!form.id">
          <el-input v-model="form.password" type="password" show-password maxlength="32" :placeholder="form.id ? '留空表示不修改口令' : '不少于6位'" />
        </el-form-item>
        <el-form-item label="姓名" required><el-input v-model="form.realName" maxlength="32" /></el-form-item>
        <el-form-item label="角色" required>
          <el-select v-model="form.roleId" style="width: 100%">
            <el-option v-for="r in roles" :key="r.id" :label="r.roleName + '（' + r.roleCode + '）'" :value="r.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="数据范围" required>
          <el-radio-group v-model="form.dataScope">
            <el-radio value="ALL">全校</el-radio>
            <el-radio value="DEPT">本院系</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="所属院系" :required="form.dataScope === 'DEPT'">
          <el-select v-model="form.deptId" placeholder="数据范围为“本院系”时必选" clearable style="width: 100%">
            <el-option v-for="d in depts" :key="d.id" :label="d.deptName" :value="d.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="敏感字段脱敏">
          <el-switch v-model="form.maskEnabled" :active-value="1" :inactive-value="0" active-text="脱敏" inactive-text="明文" />
        </el-form-item>
        <el-form-item label="状态" v-if="!form.id">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <div class="muted" style="font-size: 12px; padding-left: 100px">权限与数据范围变更在账号下次登录时生效。</div>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="resetDialog" title="重置口令" width="420px">
      <el-form label-width="84px">
        <el-form-item label="账号">{{ resetForm.username }}（{{ resetForm.realName }}）</el-form-item>
        <el-form-item label="新口令" required>
          <el-input v-model="resetForm.password" type="password" show-password maxlength="32" placeholder="不少于6位，重置后该账号需重新登录" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="resetDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="doReset">确认重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/api/request'
import { useUserStore } from '@/stores/user'

const store = useUserStore()
const canEdit = computed(() => store.hasPerm('system:user:edit'))
const roles = ref([])
const depts = ref([])

const filters = reactive({ keyword: '', roleId: null, status: null })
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
    if (filters.roleId) params.roleId = filters.roleId
    if (filters.status !== null && filters.status !== '') params.status = filters.status
    const data = await request.get('/api/users', { params })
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
  filters.roleId = null
  filters.status = null
  handleQuery()
}

const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive({
  id: null, username: '', password: '', realName: '', roleId: null, deptId: null, dataScope: 'ALL', maskEnabled: 1, status: 1
})

function openAdd() {
  Object.assign(form, { id: null, username: '', password: '', realName: '', roleId: null, deptId: null, dataScope: 'ALL', maskEnabled: 1, status: 1 })
  dialogVisible.value = true
}
function openEdit(row) {
  Object.assign(form, {
    id: row.id, username: row.username, password: '', realName: row.realName, roleId: row.roleId,
    deptId: row.deptId, dataScope: row.dataScope, maskEnabled: row.maskEnabled, status: row.status
  })
  dialogVisible.value = true
}

async function save() {
  if (!form.id && !form.username.trim()) {
    ElMessage.warning('账号必填')
    return
  }
  if (!form.realName.trim()) {
    ElMessage.warning('姓名必填')
    return
  }
  if (!form.roleId) {
    ElMessage.warning('请选择角色')
    return
  }
  if (!form.id && (!form.password || form.password.length < 6)) {
    ElMessage.warning('口令长度不能少于6位')
    return
  }
  if (form.password && form.password.length > 0 && form.password.length < 6) {
    ElMessage.warning('口令长度不能少于6位')
    return
  }
  if (form.dataScope === 'DEPT' && !form.deptId) {
    ElMessage.warning('数据范围为“本院系”时必须选择所属院系')
    return
  }
  saving.value = true
  try {
    const payload = {
      username: form.username.trim(), password: form.password, realName: form.realName.trim(), roleId: form.roleId,
      deptId: form.deptId, dataScope: form.dataScope, maskEnabled: form.maskEnabled, status: form.status
    }
    if (form.id) await request.put('/api/users/' + form.id, payload)
    else await request.post('/api/users', payload)
    ElMessage.success(form.id ? '账号已更新（权限/数据范围下次登录生效）' : '账号已创建')
    dialogVisible.value = false
    await loadList()
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row) {
  const next = row.status === 1 ? 0 : 1
  try {
    await ElMessageBox.confirm((next === 0 ? '停用' : '启用') + '账号「' + row.username + '」吗？', '确认', { type: 'warning' })
  } catch (e) {
    return
  }
  await request.put('/api/users/' + row.id + '/status', { status: next })
  ElMessage.success(next === 0 ? '账号已停用并强制下线' : '账号已启用（如锁定已一并解除）')
  await loadList()
}

const resetDialog = ref(false)
const resetForm = reactive({ id: null, username: '', realName: '', password: '' })
function openReset(row) {
  resetForm.id = row.id
  resetForm.username = row.username
  resetForm.realName = row.realName
  resetForm.password = ''
  resetDialog.value = true
}
async function doReset() {
  if (!resetForm.password || resetForm.password.length < 6) {
    ElMessage.warning('口令长度不能少于6位')
    return
  }
  saving.value = true
  try {
    await request.put('/api/users/' + resetForm.id + '/reset-password', { password: resetForm.password })
    ElMessage.success('口令已重置，该账号需使用新口令重新登录')
    resetDialog.value = false
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  const opt = await store.loadOptions().catch(() => null)
  depts.value = (opt && opt.depts) || []
  const r = await request.get('/api/roles').catch(() => [])
  roles.value = r || []
  await loadList()
})
</script>
