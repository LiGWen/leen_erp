<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { partnerApi } from '@/api/erp'
import type { Partner } from '@/types'
import { compactMoney, yuan, toNumber } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import { usePager } from '@/composables/usePager'
import PageHeader from '@/components/PageHeader.vue'
import PagerBar from '@/components/PagerBar.vue'
import StatusTag from '@/components/StatusTag.vue'

const props = defineProps<{ type: string }>()
const auth = useAuthStore()
const canManage = computed(() => auth.can('master:manage'))

const isCustomer = computed(() => props.type === 'CUSTOMER')
const pageTitle = computed(() => (isCustomer.value ? '客户管理' : '供应商管理'))
const pageDesc = computed(() =>
  isCustomer.value
    ? '维护客户档案、授信额度与结算账期；销售订单确认时自动校验授信并控制赊销风险'
    : '维护供应商档案、账期与评级；采购订单确认与到货入库自动形成应付账款'
)

const loading = ref(false)
const saving = ref(false)
const rows = ref<Partner[]>([])
const keyword = ref('')
const statusFilter = ref('ALL')

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return rows.value.filter((p) => {
    if (statusFilter.value !== 'ALL' && p.status !== statusFilter.value) return false
    if (!kw) return true
    return [p.code, p.name, p.contactName || '', p.phone || ''].some((v) => String(v).toLowerCase().includes(kw))
  })
})

const { page, pageSize, total, paged } = usePager(filtered, { resetOn: [statusFilter, keyword, () => props.type] })

const stats = computed(() => {
  const list = rows.value
  const active = list.filter((p) => p.status === 'ACTIVE')
  const credit = active.reduce((s, p) => s + toNumber(p.creditLimit), 0)
  const avgDays = active.length ? active.reduce((s, p) => s + toNumber(p.settlementDays), 0) / active.length : 0
  return { total: list.length, active: active.length, credit, avgDays }
})

/* ---------- 新建 / 编辑 ---------- */
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const form = reactive({
  type: 'CUSTOMER',
  code: '',
  name: '',
  shortName: '',
  contactName: '',
  phone: '',
  email: '',
  address: '',
  taxNo: '',
  creditLimit: 0,
  settlementDays: 30,
  rating: 'B',
  status: 'ACTIVE',
  remark: ''
})

const ratingOptions = [
  { value: 'A', label: 'A 级 · 优质' },
  { value: 'B', label: 'B 级 · 良好' },
  { value: 'C', label: 'C 级 · 一般' }
]

function openCreate() {
  editingId.value = null
  form.type = props.type
  form.code = `${props.type === 'CUSTOMER' ? 'CUS' : 'SUP'}${String(rows.value.length + 1).padStart(3, '0')}`
  form.name = ''
  form.shortName = ''
  form.contactName = ''
  form.phone = ''
  form.email = ''
  form.address = ''
  form.taxNo = ''
  form.creditLimit = isCustomer.value ? 200000 : 0
  form.settlementDays = 30
  form.rating = 'B'
  form.status = 'ACTIVE'
  form.remark = ''
  dialogVisible.value = true
}

function openEdit(row: Partner) {
  editingId.value = row.id
  form.type = row.type
  form.code = row.code
  form.name = row.name
  form.shortName = row.shortName || ''
  form.contactName = row.contactName || ''
  form.phone = row.phone || ''
  form.email = row.email || ''
  form.address = row.address || ''
  form.taxNo = row.taxNo || ''
  form.creditLimit = toNumber(row.creditLimit)
  form.settlementDays = toNumber(row.settlementDays)
  form.rating = row.rating || 'B'
  form.status = row.status
  form.remark = row.remark || ''
  dialogVisible.value = true
}

async function submitForm() {
  if (!form.code.trim()) return ElMessage.warning('请填写单位编码')
  if (!form.name.trim()) return ElMessage.warning('请填写单位名称')
  saving.value = true
  try {
    const payload = {
      ...form,
      code: form.code.trim().toUpperCase(),
      name: form.name.trim(),
      creditLimit: toNumber(form.creditLimit),
      settlementDays: Math.max(0, Math.round(toNumber(form.settlementDays)))
    }
    if (editingId.value) {
      await partnerApi.update(editingId.value, payload)
      ElMessage.success('档案已更新')
    } else {
      await partnerApi.create(payload)
      ElMessage.success(isCustomer.value ? '客户已创建' : '供应商已创建')
    }
    dialogVisible.value = false
    await load()
  } catch (_) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function load() {
  loading.value = true
  try {
    rows.value = await partnerApi.list({ type: props.type })
  } finally {
    loading.value = false
  }
}

watch(
  () => props.type,
  () => {
    keyword.value = ''
    statusFilter.value = 'ALL'
    load()
  }
)

onMounted(load)
</script>

<template>
  <div>
    <PageHeader :title="pageTitle" :subtitle="pageDesc">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
      <el-button v-if="canManage" type="primary" @click="openCreate">
        <el-icon><Plus /></el-icon> {{ isCustomer ? '新建客户' : '新建供应商' }}
      </el-button>
    </PageHeader>

    <div class="summary-strip">
      <div class="mini-stat">
        <div class="l">{{ isCustomer ? '客户总数' : '供应商总数' }}</div>
        <div class="v">{{ stats.total }} <span class="unit">家</span></div>
        <div class="s">启用中 {{ stats.active }} 家</div>
      </div>
      <div class="mini-stat">
        <div class="l">{{ isCustomer ? '授信额度合计' : '合作评级分布' }}</div>
        <div class="v">{{ isCustomer ? compactMoney(stats.credit) : `${rows.filter((r) => r.rating === 'A').length} 家 A 级` }}</div>
        <div class="s">{{ isCustomer ? '仅统计启用中客户的授信额度' : `B 级 ${rows.filter((r) => r.rating === 'B').length} 家 · C 级 ${rows.filter((r) => r.rating === 'C').length} 家` }}</div>
      </div>
      <div class="mini-stat">
        <div class="l">平均结算账期</div>
        <div class="v">{{ stats.avgDays.toFixed(0) }} <span class="unit">天</span></div>
        <div class="s">{{ isCustomer ? '发货生成应收后按此账期计算到期日' : '入库生成应付后按此账期计算到期日' }}</div>
      </div>
      <div class="mini-stat">
        <div class="l">当前筛选结果</div>
        <div class="v">{{ filtered.length }} <span class="unit">家</span></div>
        <div class="s">支持按名称、编码、联系人、电话搜索</div>
      </div>
    </div>

    <div class="app-card flush">
      <div class="toolbar" style="padding: 16px 20px 0; margin-bottom: 12px">
        <div class="filter-pills">
          <button type="button" class="filter-pill" :class="{ active: statusFilter === 'ALL' }" @click="statusFilter = 'ALL'">全部</button>
          <button type="button" class="filter-pill" :class="{ active: statusFilter === 'ACTIVE' }" @click="statusFilter = 'ACTIVE'">启用</button>
          <button type="button" class="filter-pill" :class="{ active: statusFilter === 'INACTIVE' }" @click="statusFilter = 'INACTIVE'">停用</button>
        </div>
        <div class="spacer"></div>
        <el-input v-model="keyword" class="search" placeholder="搜索名称 / 编码 / 联系人" clearable>
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
      </div>

      <el-table :data="paged" v-loading="loading" size="large" style="width: 100%" :empty-text="isCustomer ? '暂无客户档案' : '暂无供应商档案'">
        <el-table-column :label="isCustomer ? '客户' : '供应商'" min-width="240">
          <template #default="{ row }">
            <div class="flex gap-12">
              <span class="sku-badge"><el-icon><component :is="isCustomer ? 'User' : 'OfficeBuilding'" /></el-icon></span>
              <div>
                <div class="strong" style="font-size: 13.5px">{{ row.name }}</div>
                <div class="faint" style="font-size: 12px; margin-top: 2px">
                  <span class="money">{{ row.code }}</span> · {{ row.shortName || '—' }}
                  <span v-if="row.type === 'BOTH'" class="chip soft-primary" style="margin-left: 6px">兼供应商 / 客户</span>
                </div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="联系人" min-width="140">
          <template #default="{ row }">
            <div class="strong" style="font-size: 13px">{{ row.contactName || '—' }}</div>
            <div class="faint money" style="font-size: 12px; margin-top: 2px">{{ row.phone || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="邮箱 / 地址" min-width="200">
          <template #default="{ row }">
            <div style="font-size: 12.5px; color: var(--ink-2)">{{ row.email || '—' }}</div>
            <div class="faint" style="font-size: 12px; margin-top: 2px">{{ row.address || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column v-if="isCustomer" label="授信额度" width="135" align="right">
          <template #default="{ row }"><span class="money strong">{{ yuan(row.creditLimit, 0) }}</span></template>
        </el-table-column>
        <el-table-column label="结算账期" width="95" align="right">
          <template #default="{ row }"><span class="money">{{ row.settlementDays }} 天</span></template>
        </el-table-column>
        <el-table-column label="评级" width="80" align="center">
          <template #default="{ row }">
            <span class="pill" :class="row.rating === 'A' ? 'success' : row.rating === 'B' ? 'info' : 'warning'">{{ row.rating }} 级</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="80">
          <template #default="{ row }"><StatusTag :status="row.status" /></template>
        </el-table-column>
        <el-table-column v-if="canManage" label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <button class="link-btn" type="button" @click="openEdit(row)">编辑</button>
          </template>
        </el-table-column>
      </el-table>
      <PagerBar v-model:page="page" v-model:page-size="pageSize" :total="total" unit="家" />
    </div>

    <el-dialog v-model="dialogVisible" :title="editingId ? `编辑${isCustomer ? '客户' : '供应商'}` : `新建${isCustomer ? '客户' : '供应商'}`" width="760px" top="6vh" :close-on-click-modal="false">
      <el-form label-position="top">
        <div class="three-col-form">
          <el-form-item label="单位编码" required>
            <el-input v-model="form.code" placeholder="如 CUS011" />
          </el-form-item>
          <el-form-item label="单位名称" required>
            <el-input v-model="form.name" placeholder="企业全称" />
          </el-form-item>
          <el-form-item label="简称">
            <el-input v-model="form.shortName" placeholder="选填" />
          </el-form-item>
          <el-form-item label="单位类型">
            <el-select v-model="form.type" style="width: 100%">
              <el-option label="客户" value="CUSTOMER" />
              <el-option label="供应商" value="SUPPLIER" />
              <el-option label="客户 / 供应商" value="BOTH" />
            </el-select>
          </el-form-item>
          <el-form-item label="联系人">
            <el-input v-model="form.contactName" placeholder="联系人姓名" />
          </el-form-item>
          <el-form-item label="联系电话">
            <el-input v-model="form.phone" placeholder="手机或座机" />
          </el-form-item>
          <el-form-item label="邮箱">
            <el-input v-model="form.email" placeholder="选填" />
          </el-form-item>
          <el-form-item label="税号">
            <el-input v-model="form.taxNo" placeholder="选填" />
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="form.status" style="width: 100%">
              <el-option label="启用" value="ACTIVE" />
              <el-option label="停用" value="INACTIVE" />
            </el-select>
          </el-form-item>
          <el-form-item label="授信额度（元）">
            <el-input-number v-model="form.creditLimit" :min="0" :precision="2" :controls="false" style="width: 100%" />
          </el-form-item>
          <el-form-item label="结算账期（天）">
            <el-input-number v-model="form.settlementDays" :min="0" :max="365" :precision="0" :controls="false" style="width: 100%" />
          </el-form-item>
          <el-form-item label="合作评级">
            <el-select v-model="form.rating" style="width: 100%">
              <el-option v-for="r in ratingOptions" :key="r.value" :label="r.label" :value="r.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="联系地址" class="full-span">
            <el-input v-model="form.address" placeholder="选填" />
          </el-form-item>
          <el-form-item label="备注" class="full-span">
            <el-input v-model="form.remark" placeholder="选填，如合作背景、特殊约定" />
          </el-form-item>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">{{ editingId ? '保存修改' : '创建档案' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>
