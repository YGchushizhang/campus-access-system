<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="page-title">数据字典与查询参数</div>
        <div class="page-desc">维护人员类别、通行方式、方向、结果、异常类型等字典项，以及默认查询跨度、最长查询跨度、导出条数门槛等全局参数；保存后全局生效</div>
      </div>
    </div>

    <div class="panel">
      <el-tabs v-model="tab">
        <el-tab-pane label="数据字典" name="dict">
          <div class="dict-grid" v-loading="loading">
            <div v-for="d in dicts" :key="d.dictCode" class="dict-card">
              <div class="dict-head">
                <div>
                  <span class="dict-name">{{ d.dictName }}</span>
                  <span class="dict-code mono">{{ d.dictCode }}</span>
                  <span class="muted" style="font-size: 12px; margin-left: 8px">{{ d.remark }}</span>
                </div>
                <el-button size="small" type="primary" plain :disabled="!canEdit" @click="openItem(d, null)">
                  <el-icon><Plus /></el-icon>新增字典项
                </el-button>
              </div>
              <el-table :data="d.items" size="small" border>
                <el-table-column prop="itemCode" label="编码" width="110">
                  <template #default="{ row }"><span class="mono">{{ row.itemCode }}</span></template>
                </el-table-column>
                <el-table-column prop="itemName" label="名称" min-width="120" />
                <el-table-column prop="sort" label="排序" width="64" />
                <el-table-column label="状态" width="80">
                  <template #default="{ row }">
                    <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
                  </template>
                </el-table-column>
                <el-table-column prop="remark" label="备注" min-width="100" show-overflow-tooltip />
                <el-table-column label="操作" width="120">
                  <template #default="{ row }">
                    <el-button link type="primary" size="small" :disabled="!canEdit" @click="openItem(d, row)">编辑</el-button>
                    <el-button link type="danger" size="small" :disabled="!canEdit" @click="removeItem(d, row)">删除</el-button>
                  </template>
                </el-table-column>
              </el-table>
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane label="查询参数" name="param">
          <el-alert type="info" :closable="false" title="查询参数保存后全局生效：默认查询时间跨度、最长查询跨度、轨迹最长天数、统计最长天数、同步导出条数门槛、设备在线判定阈值、日志保留天数、每日汇总开关、对账缺失判定间隔、单次批量上报上限。" style="margin-bottom: 12px" />
          <el-table :data="params" v-loading="loading" border stripe size="small" style="width: 100%">
            <el-table-column prop="paramKey" label="参数键" width="200">
              <template #default="{ row }"><span class="mono">{{ row.paramKey }}</span></template>
            </el-table-column>
            <el-table-column prop="paramName" label="参数名称" width="190" />
            <el-table-column prop="paramValue" label="当前值" width="120">
              <template #default="{ row }"><b>{{ row.paramValue }}</b></template>
            </el-table-column>
            <el-table-column label="类型" width="90">
              <template #default="{ row }">{{ row.valueType === 'NUMBER' ? '数值' : row.valueType }}</template>
            </el-table-column>
            <el-table-column prop="remark" label="说明" min-width="220" show-overflow-tooltip />
            <el-table-column prop="updatedAt" label="更新时间" width="160" />
            <el-table-column label="操作" width="90" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" :disabled="!canEdit" @click="openParam(row)">修改</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <!-- 字典项弹窗 -->
    <el-dialog v-model="itemDialog" :title="itemForm.id ? '编辑字典项' : '新增字典项'" width="460px">
      <el-form label-width="84px">
        <el-form-item label="字典类别">
          <span>{{ itemForm.dictName }}（{{ itemForm.dictCode }}）</span>
        </el-form-item>
        <el-form-item label="字典项编码" required>
          <el-input v-model="itemForm.itemCode" maxlength="32" :disabled="!!itemForm.id" placeholder="如 STUDENT" />
        </el-form-item>
        <el-form-item label="字典项名称" required>
          <el-input v-model="itemForm.itemName" maxlength="60" placeholder="如 学生" />
        </el-form-item>
        <el-form-item label="排序"><el-input-number v-model="itemForm.sort" :min="0" :max="999" /></el-form-item>
        <el-form-item label="状态"><el-switch v-model="itemForm.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="itemForm.remark" maxlength="200" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="itemDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveItem">保存</el-button>
      </template>
    </el-dialog>

    <!-- 参数弹窗 -->
    <el-dialog v-model="paramDialog" title="修改查询参数" width="440px">
      <el-form label-width="110px">
        <el-form-item label="参数">{{ paramForm.paramName }}（{{ paramForm.paramKey }}）</el-form-item>
        <el-form-item label="参数值" required>
          <el-input v-model="paramForm.value" :placeholder="paramForm.oldValue" />
        </el-form-item>
        <div class="muted" style="font-size: 12px; padding-left: 110px">{{ paramForm.remark }}</div>
      </el-form>
      <template #footer>
        <el-button @click="paramDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveParam">保存</el-button>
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
const canEdit = computed(() => store.hasPerm('base:dict:edit'))
const tab = ref('dict')
const loading = ref(false)
const saving = ref(false)
const dicts = ref([])
const params = ref([])

async function loadAll() {
  loading.value = true
  try {
    const [d, p] = await Promise.all([request.get('/api/dicts'), request.get('/api/params')])
    dicts.value = d
    params.value = p
  } finally {
    loading.value = false
  }
}

const itemDialog = ref(false)
const itemForm = reactive({ id: null, dictCode: '', dictName: '', itemCode: '', itemName: '', sort: 0, status: 1, remark: '' })
function openItem(dict, row) {
  itemForm.id = row ? row.id : null
  itemForm.dictCode = dict.dictCode
  itemForm.dictName = dict.dictName
  itemForm.itemCode = row ? row.itemCode : ''
  itemForm.itemName = row ? row.itemName : ''
  itemForm.sort = row ? row.sort : (dict.items ? dict.items.length + 1 : 1)
  itemForm.status = row ? row.status : 1
  itemForm.remark = row ? row.remark || '' : ''
  itemDialog.value = true
}
async function saveItem() {
  if (!itemForm.itemCode.trim() || !itemForm.itemName.trim()) {
    ElMessage.warning('字典项编码与名称必填')
    return
  }
  saving.value = true
  try {
    if (itemForm.id) {
      await request.put('/api/dicts/items/' + itemForm.id, {
        dictCode: itemForm.dictCode, itemCode: itemForm.itemCode, itemName: itemForm.itemName.trim(),
        sort: itemForm.sort, status: itemForm.status, remark: itemForm.remark
      })
    } else {
      await request.post('/api/dicts/items', {
        dictCode: itemForm.dictCode, itemCode: itemForm.itemCode.trim(), itemName: itemForm.itemName.trim(),
        sort: itemForm.sort, status: itemForm.status, remark: itemForm.remark
      })
    }
    ElMessage.success('保存成功，字典已生效')
    itemDialog.value = false
    await loadAll()
    store.loadOptions(true).catch(() => {})
  } finally {
    saving.value = false
  }
}
async function removeItem(dict, row) {
  try {
    await ElMessageBox.confirm('确定删除字典项「' + row.itemName + '」吗？被已有记录引用的字典项不可删除，仅可停用。', '删除确认', { type: 'warning' })
  } catch (e) {
    return
  }
  await request.delete('/api/dicts/items/' + row.id)
  ElMessage.success('字典项已删除')
  await loadAll()
  store.loadOptions(true).catch(() => {})
}

const paramDialog = ref(false)
const paramForm = reactive({ paramKey: '', paramName: '', oldValue: '', value: '', remark: '' })
function openParam(row) {
  paramForm.paramKey = row.paramKey
  paramForm.paramName = row.paramName
  paramForm.oldValue = row.paramValue
  paramForm.value = row.paramValue
  paramForm.remark = row.remark || ''
  paramDialog.value = true
}
async function saveParam() {
  if (!paramForm.value || !String(paramForm.value).trim()) {
    ElMessage.warning('参数值不能为空')
    return
  }
  saving.value = true
  try {
    await request.put('/api/params/' + paramForm.paramKey, { value: String(paramForm.value).trim() })
    ElMessage.success('参数已保存并全局生效')
    paramDialog.value = false
    await loadAll()
    store.loadOptions(true).catch(() => {})
  } finally {
    saving.value = false
  }
}

onMounted(loadAll)
</script>

<style scoped>
.dict-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.dict-card {
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 12px;
  background: #fbfcfe;
}

.dict-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}

.dict-name {
  font-weight: 700;
  color: #16304f;
  font-size: 14px;
}

.dict-code {
  font-size: 12px;
  color: #64748b;
  margin-left: 6px;
  background: #eef2f7;
  padding: 1px 6px;
  border-radius: 4px;
}

@media (max-width: 1100px) {
  .dict-grid {
    grid-template-columns: 1fr;
  }
}
</style>
