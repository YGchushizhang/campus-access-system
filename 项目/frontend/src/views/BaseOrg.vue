<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="page-title">院系与门禁点位</div>
        <div class="page-desc">维护院系、校区、楼宇与门禁点位（校门 / 教学楼 / 宿舍 / 实验室）；已存在通行记录的点位不得删除，仅可停用</div>
      </div>
    </div>

    <div class="panel">
      <el-tabs v-model="tab" @tab-change="onTabChange">
        <!-- 院系 -->
        <el-tab-pane label="院系" name="dept">
          <div class="tab-toolbar">
            <el-button type="primary" :disabled="!canEdit" @click="openDept()"><el-icon><Plus /></el-icon>新增院系</el-button>
          </div>
          <el-table :data="depts" v-loading="loading" border stripe size="small" style="width: 100%">
            <el-table-column prop="deptCode" label="院系编码" width="140" />
            <el-table-column prop="deptName" label="院系名称" min-width="180" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="createdAt" label="创建时间" width="170" />
            <el-table-column label="操作" width="140" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" :disabled="!canEdit" @click="openDept(row)">编辑</el-button>
                <el-button link type="danger" size="small" :disabled="!canEdit" @click="remove('dept', row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- 校区 -->
        <el-tab-pane label="校区" name="campus">
          <div class="tab-toolbar">
            <el-button type="primary" :disabled="!canEdit" @click="openCampus()"><el-icon><Plus /></el-icon>新增校区</el-button>
          </div>
          <el-table :data="campuses" v-loading="loading" border stripe size="small" style="width: 100%">
            <el-table-column prop="campusCode" label="校区编码" width="140" />
            <el-table-column prop="campusName" label="校区名称" min-width="160" />
            <el-table-column prop="sort" label="排序" width="80" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="140" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" :disabled="!canEdit" @click="openCampus(row)">编辑</el-button>
                <el-button link type="danger" size="small" :disabled="!canEdit" @click="remove('campus', row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- 楼宇 -->
        <el-tab-pane label="楼宇" name="building">
          <div class="tab-toolbar">
            <el-button type="primary" :disabled="!canEdit" @click="openBuilding()"><el-icon><Plus /></el-icon>新增楼宇</el-button>
          </div>
          <el-table :data="buildings" v-loading="loading" border stripe size="small" style="width: 100%">
            <el-table-column prop="buildingCode" label="楼宇编码" width="140" />
            <el-table-column prop="buildingName" label="楼宇名称" min-width="180" />
            <el-table-column prop="campusName" label="所属校区" width="140" />
            <el-table-column prop="sort" label="排序" width="80" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="140" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" :disabled="!canEdit" @click="openBuilding(row)">编辑</el-button>
                <el-button link type="danger" size="small" :disabled="!canEdit" @click="remove('building', row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- 点位 -->
        <el-tab-pane label="门禁点位" name="point">
          <div class="tab-toolbar">
            <el-button type="primary" :disabled="!canEdit" @click="openPoint()"><el-icon><Plus /></el-icon>新增点位</el-button>
          </div>
          <el-table :data="points" v-loading="loading" border stripe size="small" style="width: 100%">
            <el-table-column prop="pointCode" label="点位编码" width="110" />
            <el-table-column prop="pointName" label="点位名称" min-width="150" />
            <el-table-column label="点位类型" width="110">
              <template #default="{ row }">
                <el-tag size="small" effect="plain">{{ store.dictName('point_type', row.pointType) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="buildingName" label="所属楼宇" min-width="140" />
            <el-table-column prop="campusName" label="所属校区" width="110" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="140" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" :disabled="!canEdit" @click="openPoint(row)">编辑</el-button>
                <el-button link type="danger" size="small" :disabled="!canEdit" @click="remove('point', row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <!-- 院系弹窗 -->
    <el-dialog v-model="deptDialog" :title="deptForm.id ? '编辑院系' : '新增院系'" width="440px">
      <el-form label-width="84px">
        <el-form-item label="院系编码" required><el-input v-model="deptForm.deptCode" maxlength="32" placeholder="如 CS" /></el-form-item>
        <el-form-item label="院系名称" required><el-input v-model="deptForm.deptName" maxlength="60" /></el-form-item>
        <el-form-item label="状态"><el-switch v-model="deptForm.status" :active-value="1" :inactive-value="0" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="deptDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveDept">保存</el-button>
      </template>
    </el-dialog>

    <!-- 校区弹窗 -->
    <el-dialog v-model="campusDialog" :title="campusForm.id ? '编辑校区' : '新增校区'" width="440px">
      <el-form label-width="84px">
        <el-form-item label="校区编码" required><el-input v-model="campusForm.campusCode" maxlength="32" placeholder="如 MAIN" /></el-form-item>
        <el-form-item label="校区名称" required><el-input v-model="campusForm.campusName" maxlength="60" /></el-form-item>
        <el-form-item label="排序"><el-input-number v-model="campusForm.sort" :min="0" :max="999" /></el-form-item>
        <el-form-item label="状态"><el-switch v-model="campusForm.status" :active-value="1" :inactive-value="0" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="campusDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveCampus">保存</el-button>
      </template>
    </el-dialog>

    <!-- 楼宇弹窗 -->
    <el-dialog v-model="buildingDialog" :title="buildingForm.id ? '编辑楼宇' : '新增楼宇'" width="460px">
      <el-form label-width="84px">
        <el-form-item label="楼宇编码" required><el-input v-model="buildingForm.buildingCode" maxlength="32" placeholder="如 B01" /></el-form-item>
        <el-form-item label="楼宇名称" required><el-input v-model="buildingForm.buildingName" maxlength="60" /></el-form-item>
        <el-form-item label="所属校区" required>
          <el-select v-model="buildingForm.campusId" style="width: 100%">
            <el-option v-for="c in campuses" :key="c.id" :label="c.campusName" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序"><el-input-number v-model="buildingForm.sort" :min="0" :max="999" /></el-form-item>
        <el-form-item label="状态"><el-switch v-model="buildingForm.status" :active-value="1" :inactive-value="0" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="buildingDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveBuilding">保存</el-button>
      </template>
    </el-dialog>

    <!-- 点位弹窗 -->
    <el-dialog v-model="pointDialog" :title="pointForm.id ? '编辑门禁点位' : '新增门禁点位'" width="480px">
      <el-form label-width="90px">
        <el-form-item label="点位编码" required><el-input v-model="pointForm.pointCode" maxlength="32" placeholder="如 P001" /></el-form-item>
        <el-form-item label="点位名称" required><el-input v-model="pointForm.pointName" maxlength="60" /></el-form-item>
        <el-form-item label="所属楼宇" required>
          <el-select v-model="pointForm.buildingId" style="width: 100%">
            <el-option v-for="b in buildings" :key="b.id" :label="b.campusName + ' / ' + b.buildingName" :value="b.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="点位类型" required>
          <el-select v-model="pointForm.pointType" style="width: 100%">
            <el-option v-for="i in dict('point_type')" :key="i.itemCode" :label="i.itemName" :value="i.itemCode" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态"><el-switch v-model="pointForm.status" :active-value="1" :inactive-value="0" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pointDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="savePoint">保存</el-button>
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
const canEdit = computed(() => store.hasPerm('base:point:edit'))
const tab = ref('dept')
const loading = ref(false)
const saving = ref(false)
const depts = ref([])
const campuses = ref([])
const buildings = ref([])
const points = ref([])
const dicts = ref({})
const dict = (code) => dicts.value[code] || []

async function loadAll() {
  loading.value = true
  try {
    const opt = await store.loadOptions(true).catch(() => null)
    dicts.value = (opt && opt.dicts) || {}
    const [d, c, b, p] = await Promise.all([
      request.get('/api/org/depts'),
      request.get('/api/org/campuses'),
      request.get('/api/org/buildings'),
      request.get('/api/org/points')
    ])
    depts.value = d
    campuses.value = c
    buildings.value = b
    points.value = p
  } finally {
    loading.value = false
  }
}

function onTabChange() {
  loadAll()
}

// 院系
const deptDialog = ref(false)
const deptForm = reactive({ id: null, deptCode: '', deptName: '', status: 1 })
function openDept(row) {
  deptForm.id = row ? row.id : null
  deptForm.deptCode = row ? row.deptCode : ''
  deptForm.deptName = row ? row.deptName : ''
  deptForm.status = row ? row.status : 1
  deptDialog.value = true
}
async function saveDept() {
  if (!deptForm.deptCode.trim() || !deptForm.deptName.trim()) {
    ElMessage.warning('院系编码与名称必填')
    return
  }
  saving.value = true
  try {
    const payload = { deptCode: deptForm.deptCode.trim(), deptName: deptForm.deptName.trim(), status: deptForm.status }
    if (deptForm.id) await request.put('/api/org/depts/' + deptForm.id, payload)
    else await request.post('/api/org/depts', payload)
    ElMessage.success('保存成功')
    deptDialog.value = false
    await loadAll()
  } finally {
    saving.value = false
  }
}

// 校区
const campusDialog = ref(false)
const campusForm = reactive({ id: null, campusCode: '', campusName: '', sort: 0, status: 1 })
function openCampus(row) {
  campusForm.id = row ? row.id : null
  campusForm.campusCode = row ? row.campusCode : ''
  campusForm.campusName = row ? row.campusName : ''
  campusForm.sort = row ? row.sort : campuses.value.length + 1
  campusForm.status = row ? row.status : 1
  campusDialog.value = true
}
async function saveCampus() {
  if (!campusForm.campusCode.trim() || !campusForm.campusName.trim()) {
    ElMessage.warning('校区编码与名称必填')
    return
  }
  saving.value = true
  try {
    const payload = { campusCode: campusForm.campusCode.trim(), campusName: campusForm.campusName.trim(), sort: campusForm.sort, status: campusForm.status }
    if (campusForm.id) await request.put('/api/org/campuses/' + campusForm.id, payload)
    else await request.post('/api/org/campuses', payload)
    ElMessage.success('保存成功')
    campusDialog.value = false
    await loadAll()
  } finally {
    saving.value = false
  }
}

// 楼宇
const buildingDialog = ref(false)
const buildingForm = reactive({ id: null, buildingCode: '', buildingName: '', campusId: null, sort: 0, status: 1 })
function openBuilding(row) {
  buildingForm.id = row ? row.id : null
  buildingForm.buildingCode = row ? row.buildingCode : ''
  buildingForm.buildingName = row ? row.buildingName : ''
  buildingForm.campusId = row ? row.campusId : (campuses.value[0] && campuses.value[0].id) || null
  buildingForm.sort = row ? row.sort : 0
  buildingForm.status = row ? row.status : 1
  buildingDialog.value = true
}
async function saveBuilding() {
  if (!buildingForm.buildingCode.trim() || !buildingForm.buildingName.trim()) {
    ElMessage.warning('楼宇编码与名称必填')
    return
  }
  if (!buildingForm.campusId) {
    ElMessage.warning('请选择所属校区')
    return
  }
  saving.value = true
  try {
    const payload = { buildingCode: buildingForm.buildingCode.trim(), buildingName: buildingForm.buildingName.trim(), campusId: buildingForm.campusId, sort: buildingForm.sort, status: buildingForm.status }
    if (buildingForm.id) await request.put('/api/org/buildings/' + buildingForm.id, payload)
    else await request.post('/api/org/buildings', payload)
    ElMessage.success('保存成功')
    buildingDialog.value = false
    await loadAll()
  } finally {
    saving.value = false
  }
}

// 点位
const pointDialog = ref(false)
const pointForm = reactive({ id: null, pointCode: '', pointName: '', buildingId: null, pointType: 'GATE', status: 1 })
function openPoint(row) {
  pointForm.id = row ? row.id : null
  pointForm.pointCode = row ? row.pointCode : ''
  pointForm.pointName = row ? row.pointName : ''
  pointForm.buildingId = row ? row.buildingId : (buildings.value[0] && buildings.value[0].id) || null
  pointForm.pointType = row ? row.pointType : 'GATE'
  pointForm.status = row ? row.status : 1
  pointDialog.value = true
}
async function savePoint() {
  if (!pointForm.pointCode.trim() || !pointForm.pointName.trim()) {
    ElMessage.warning('点位编码与名称必填')
    return
  }
  if (!pointForm.buildingId) {
    ElMessage.warning('请选择所属楼宇')
    return
  }
  saving.value = true
  try {
    const payload = { pointCode: pointForm.pointCode.trim(), pointName: pointForm.pointName.trim(), buildingId: pointForm.buildingId, pointType: pointForm.pointType, status: pointForm.status }
    if (pointForm.id) await request.put('/api/org/points/' + pointForm.id, payload)
    else await request.post('/api/org/points', payload)
    ElMessage.success('保存成功')
    pointDialog.value = false
    await loadAll()
  } finally {
    saving.value = false
  }
}

async function remove(kind, row) {
  const urlMap = { dept: '/api/org/depts/', campus: '/api/org/campuses/', building: '/api/org/buildings/', point: '/api/org/points/' }
  const nameMap = { dept: row.deptName, campus: row.campusName, building: row.buildingName, point: row.pointName }
  try {
    await ElMessageBox.confirm('确定删除「' + nameMap[kind] + '」吗？删除前请确认无下级或引用数据。', '删除确认', { type: 'warning' })
  } catch (e) {
    return
  }
  await request.delete(urlMap[kind] + row.id)
  ElMessage.success('删除成功')
  await loadAll()
}

onMounted(loadAll)
</script>

<style scoped>
.tab-toolbar {
  margin-bottom: 10px;
}
</style>
