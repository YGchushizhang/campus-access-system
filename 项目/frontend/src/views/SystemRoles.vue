<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="page-title">角色权限配置</div>
        <div class="page-desc">为角色勾选可访问的菜单与操作按钮，再把角色分配给账号；权限变更在账号下次登录时生效，并记录操作日志</div>
      </div>
      <div>
        <el-button type="primary" :disabled="!canEdit" @click="openAdd"><el-icon><Plus /></el-icon>新增角色</el-button>
      </div>
    </div>

    <div class="panel">
      <el-table :data="roles" v-loading="loading" border stripe size="small" style="width: 100%">
        <el-table-column prop="roleCode" label="角色编码" width="130">
          <template #default="{ row }"><span class="mono">{{ row.roleCode }}</span></template>
        </el-table-column>
        <el-table-column prop="roleName" label="角色名称" width="180" />
        <el-table-column prop="description" label="职责说明" min-width="240" show-overflow-tooltip />
        <el-table-column prop="permCount" label="权限项" width="80" />
        <el-table-column prop="userCount" label="账号数" width="80" />
        <el-table-column label="类型" width="80">
          <template #default="{ row }">
            <el-tag size="small" :type="row.builtin === 1 ? 'primary' : 'info'" effect="plain">{{ row.builtin === 1 ? '内置' : '自定义' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openPerm(row)">配置权限</el-button>
            <el-button link type="primary" size="small" :disabled="!canEdit" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" size="small" :disabled="!canEdit || row.builtin === 1 || row.userCount > 0" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="muted" style="font-size: 12px; margin-top: 10px">
        说明：内置角色不可删除；已被账号使用的角色不可删除；修改权限后使用该角色的账号需重新登录才能生效。
      </div>
    </div>

    <!-- 角色编辑 -->
    <el-dialog v-model="roleDialog" :title="roleForm.id ? '编辑角色' : '新增角色'" width="460px" destroy-on-close>
      <el-form label-width="84px">
        <el-form-item label="角色编码" required>
          <el-input v-model="roleForm.roleCode" maxlength="32" :disabled="!!roleForm.id" placeholder="2-32位字母、数字或下划线，如 AUDITOR2" />
        </el-form-item>
        <el-form-item label="角色名称" required>
          <el-input v-model="roleForm.roleName" maxlength="60" />
        </el-form-item>
        <el-form-item label="职责说明">
          <el-input v-model="roleForm.description" type="textarea" :rows="3" maxlength="200" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="roleDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveRole">保存</el-button>
      </template>
    </el-dialog>

    <!-- 权限配置 -->
    <el-dialog v-model="permDialog" :title="'配置功能权限 - ' + (permTarget ? permTarget.roleName : '')" width="720px" destroy-on-close>
      <div class="muted" style="font-size: 12px; margin-bottom: 10px">
        勾选该角色可访问的菜单（MENU）与操作按钮（BUTTON）；未授权功能不显示，直接访问未授权地址将被拒绝并记录。
      </div>
      <div class="perm-scroll">
        <div v-for="g in permTree" :key="g.group" class="perm-group">
          <div class="perm-group-title">
            <el-checkbox :model-value="isGroupAll(g)" :indeterminate="isGroupIndeterminate(g)" @change="(v) => toggleGroup(g, v)">
              {{ g.group }}（全选）
            </el-checkbox>
          </div>
          <el-checkbox-group v-model="permModel[g.group]">
            <div class="perm-items">
              <el-checkbox v-for="it in g.items" :key="it.code" :value="it.code">
                {{ it.label }}
                <el-tag size="small" effect="plain" :type="it.type === 'MENU' ? 'primary' : 'info'" style="margin-left: 4px">
                  {{ it.type === 'MENU' ? '菜单' : '按钮' }}
                </el-tag>
              </el-checkbox>
            </div>
          </el-checkbox-group>
        </div>
      </div>
      <template #footer>
        <el-button @click="permDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="savePerm">保存权限（已选 {{ selectedCount }} 项）</el-button>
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
const canEdit = computed(() => store.hasPerm('system:role:edit'))
const roles = ref([])
const permTree = ref([])
const loading = ref(false)
const saving = ref(false)

async function loadRoles() {
  loading.value = true
  try {
    roles.value = await request.get('/api/roles')
  } finally {
    loading.value = false
  }
}

// 新增/编辑
const roleDialog = ref(false)
const roleForm = reactive({ id: null, roleCode: '', roleName: '', description: '' })
function openAdd() {
  Object.assign(roleForm, { id: null, roleCode: '', roleName: '', description: '' })
  roleDialog.value = true
}
function openEdit(row) {
  Object.assign(roleForm, { id: row.id, roleCode: row.roleCode, roleName: row.roleName, description: row.description || '' })
  roleDialog.value = true
}
async function saveRole() {
  if (!roleForm.id && !/^[A-Za-z0-9_]{2,32}$/.test(roleForm.roleCode.trim())) {
    ElMessage.warning('角色编码应为2-32位字母、数字或下划线')
    return
  }
  if (!roleForm.roleName.trim()) {
    ElMessage.warning('角色名称不能为空')
    return
  }
  saving.value = true
  try {
    if (roleForm.id) {
      await request.put('/api/roles/' + roleForm.id, { roleName: roleForm.roleName.trim(), description: roleForm.description })
      ElMessage.success('角色已更新')
    } else {
      await request.post('/api/roles', { roleCode: roleForm.roleCode.trim(), roleName: roleForm.roleName.trim(), description: roleForm.description, perms: [] })
      ElMessage.success('角色已新增，请继续配置权限')
    }
    roleDialog.value = false
    await loadRoles()
  } finally {
    saving.value = false
  }
}
async function remove(row) {
  try {
    await ElMessageBox.confirm('确定删除角色「' + row.roleName + '」吗？', '删除确认', { type: 'warning' })
  } catch (e) {
    return
  }
  await request.delete('/api/roles/' + row.id)
  ElMessage.success('角色已删除')
  await loadRoles()
}

// 权限配置
const permDialog = ref(false)
const permTarget = ref(null)
const permModel = reactive({})
const selectedCount = computed(() => Object.values(permModel).reduce((sum, arr) => sum + (arr ? arr.length : 0), 0))

function ensureModel() {
  permTree.value.forEach((g) => {
    if (!permModel[g.group]) permModel[g.group] = []
  })
}
function isGroupAll(g) {
  const arr = permModel[g.group] || []
  return g.items.length > 0 && arr.length === g.items.length
}
function isGroupIndeterminate(g) {
  const arr = permModel[g.group] || []
  return arr.length > 0 && arr.length < g.items.length
}
function toggleGroup(g, checked) {
  permModel[g.group] = checked ? g.items.map((it) => it.code) : []
}

async function openPerm(row) {
  permTarget.value = row
  ensureModel()
  Object.keys(permModel).forEach((k) => { permModel[k] = [] })
  try {
    const codes = await request.get('/api/roles/' + row.id + '/permissions')
    const set = new Set(codes || [])
    permTree.value.forEach((g) => {
      permModel[g.group] = g.items.filter((it) => set.has(it.code)).map((it) => it.code)
    })
  } catch (e) {
    // ignore
  }
  permDialog.value = true
}
async function savePerm() {
  if (!permTarget.value) return
  const perms = []
  Object.values(permModel).forEach((arr) => (arr || []).forEach((c) => perms.push(c)))
  saving.value = true
  try {
    await request.put('/api/roles/' + permTarget.value.id + '/permissions', { perms })
    ElMessage.success('角色权限已保存，使用该角色的账号下次登录时生效')
    permDialog.value = false
    await loadRoles()
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  permTree.value = await request.get('/api/meta/permissions')
  ensureModel()
  await loadRoles()
})
</script>

<style scoped>
.perm-scroll {
  max-height: 60vh;
  overflow: auto;
  padding-right: 4px;
}
</style>
