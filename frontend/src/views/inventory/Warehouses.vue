<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { warehouseApi } from '@/api/erp'
import type { Warehouse } from '@/types'
import { useAuthStore } from '@/stores/auth'
import PageHeader from '@/components/PageHeader.vue'
import StatusTag from '@/components/StatusTag.vue'

const auth = useAuthStore()
const canManage = computed(() => auth.can('master:manage'))

const loading = ref(false)
const saving = ref(false)
const rows = ref<Warehouse[]>([])

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const form = reactive({
  code: '',
  name: '',
  location: '',
  manager: '',
  phone: '',
  defaultFlag: false,
  status: 'ACTIVE',
  remark: ''
})

const stats = computed(() => ({
  total: rows.value.length,
  active: rows.value.filter((w) => w.status === 'ACTIVE').length,
  defaults: rows.value.filter((w) => w.defaultFlag).length
}))

async function load() {
  loading.value = true
  try {
    rows.value = await warehouseApi.list()
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  form.code = `WH${String(rows.value.length + 1).padStart(2, '0')}`
  form.name = ''
  form.location = ''
  form.manager = ''
  form.phone = ''
  form.defaultFlag = false
  form.status = 'ACTIVE'
  form.remark = ''
  dialogVisible.value = true
}

function openEdit(row: Warehouse) {
  editingId.value = row.id
  form.code = row.code
  form.name = row.name
  form.location = row.location || ''
  form.manager = row.manager || ''
  form.phone = row.phone || ''
  form.defaultFlag = row.defaultFlag
  form.status = row.status
  form.remark = row.remark || ''
  dialogVisible.value = true
}

async function submitForm() {
  if (!form.code.trim()) return ElMessage.warning('请填写仓库编码')
  if (!form.name.trim()) return ElMessage.warning('请填写仓库名称')
  saving.value = true
  try {
    const payload = { ...form, code: form.code.trim(), name: form.name.trim() }
    if (editingId.value) {
      await warehouseApi.update(editingId.value, payload)
      ElMessage.success('仓库信息已更新')
    } else {
      await warehouseApi.create(payload)
      ElMessage.success('仓库已创建')
    }
    dialogVisible.value = false
    await load()
  } catch (_) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function setDefault(row: Warehouse) {
  try {
    await ElMessageBox.confirm(`将「${row.name}」设为默认发货仓 / 入库仓？后续新建单据将默认带出该仓库。`, '设为默认仓库', {
      type: 'info',
      confirmButtonText: '设为默认',
      cancelButtonText: '取消'
    })
  } catch (_) {
    return
  }
  try {
    const payload = {
      code: row.code,
      name: row.name,
      location: row.location || '',
      manager: row.manager || '',
      phone: row.phone || '',
      defaultFlag: true,
      status: row.status,
      remark: row.remark || ''
    }
    await warehouseApi.update(row.id, payload)
    ElMessage.success('已设为默认仓库')
    await load()
  } catch (_) {
    // 拦截器已提示
  }
}

onMounted(load)
</script>

<template>
  <div>
    <PageHeader title="仓库管理" subtitle="维护发货仓、原料仓等仓储节点，设置默认仓库以简化开单流程">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
      <el-button v-if="canManage" type="primary" @click="openCreate"><el-icon><Plus /></el-icon> 新建仓库</el-button>
    </PageHeader>

    <div class="summary-strip" style="grid-template-columns: repeat(3, minmax(0, 1fr))">
      <div class="mini-stat">
        <div class="l">仓库总数</div>
        <div class="v">{{ stats.total }} <span class="unit">个</span></div>
        <div class="s">覆盖成品、原材料与中转存储</div>
      </div>
      <div class="mini-stat">
        <div class="l">启用中</div>
        <div class="v" style="color: #047857">{{ stats.active }} <span class="unit">个</span></div>
        <div class="s">停用仓库不参与新建单据选择</div>
      </div>
      <div class="mini-stat">
        <div class="l">默认仓库</div>
        <div class="v" style="color: #4f46e5">{{ stats.defaults }} <span class="unit">个</span></div>
        <div class="s">新建销售单 / 采购单默认带出</div>
      </div>
    </div>

    <div class="app-card flush">
      <el-table :data="rows" v-loading="loading" size="large" style="width: 100%" empty-text="暂无仓库">
        <el-table-column label="仓库" min-width="220">
          <template #default="{ row }">
            <div class="flex gap-12">
              <span class="sku-badge"><el-icon><House /></el-icon></span>
              <div>
                <div class="strong" style="font-size: 13.5px">
                  {{ row.name }}
                  <span v-if="row.defaultFlag" class="chip soft-primary" style="margin-left: 6px">默认</span>
                </div>
                <div class="faint" style="font-size: 12px; margin-top: 2px">{{ row.code }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="所在地点" min-width="180">
          <template #default="{ row }"><span class="muted">{{ row.location || '—' }}</span></template>
        </el-table-column>
        <el-table-column label="负责人" min-width="130">
          <template #default="{ row }">
            <div class="strong" style="font-size: 13px">{{ row.manager || '—' }}</div>
            <div class="faint" style="font-size: 12px">{{ row.phone || '' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }"><StatusTag :status="row.status" /></template>
        </el-table-column>
        <el-table-column label="备注" min-width="180">
          <template #default="{ row }"><span class="muted" style="font-size: 12.5px">{{ row.remark || '—' }}</span></template>
        </el-table-column>
        <el-table-column v-if="canManage" label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <div class="op-cell">
              <button class="link-btn" type="button" @click="openEdit(row)">编辑</button>
              <button v-if="!row.defaultFlag && row.status === 'ACTIVE'" class="link-btn" type="button" @click="setDefault(row)">设为默认</button>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑仓库' : '新建仓库'" width="620px" :close-on-click-modal="false">
      <el-form label-position="top">
        <div class="two-col-form">
          <el-form-item label="仓库编码" required>
            <el-input v-model="form.code" placeholder="如 WH03" />
          </el-form-item>
          <el-form-item label="仓库名称" required>
            <el-input v-model="form.name" placeholder="如 华南成品仓" />
          </el-form-item>
          <el-form-item label="所在地点">
            <el-input v-model="form.location" placeholder="如 深圳市宝安区" />
          </el-form-item>
          <el-form-item label="负责人">
            <el-input v-model="form.manager" placeholder="仓库负责人姓名" />
          </el-form-item>
          <el-form-item label="联系电话">
            <el-input v-model="form.phone" placeholder="选填" />
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="form.status" style="width: 100%">
              <el-option label="启用" value="ACTIVE" />
              <el-option label="停用" value="INACTIVE" />
            </el-select>
          </el-form-item>
          <el-form-item label="设为默认仓库">
            <el-switch v-model="form.defaultFlag" active-text="默认" inactive-text="普通" />
          </el-form-item>
          <el-form-item label="备注" class="full-span">
            <el-input v-model="form.remark" placeholder="选填" />
          </el-form-item>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">{{ editingId ? '保存修改' : '创建仓库' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>
