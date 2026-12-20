<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { productionApi, warehouseApi, type ProductionOverview } from '@/api/erp'
import type { Bom, Warehouse, WorkOrder } from '@/types'
import { dateText, dateTimeText, percent, qty, todayIso, yuan, toNumber } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import { usePager } from '@/composables/usePager'
import PageHeader from '@/components/PageHeader.vue'
import PagerBar from '@/components/PagerBar.vue'
import StatCard from '@/components/StatCard.vue'
import StatusTag from '@/components/StatusTag.vue'

const auth = useAuthStore()
const canManage = computed(() => auth.can('production:manage'))

const loading = ref(false)
const saving = ref(false)
const rows = ref<WorkOrder[]>([])
const overview = ref<ProductionOverview | null>(null)
const boms = ref<Bom[]>([])
const warehouses = ref<Warehouse[]>([])
const statusFilter = ref('ALL')
const keyword = ref('')

const statuses = [
  { key: 'ALL', label: '全部' },
  { key: 'DRAFT', label: '草稿' },
  { key: 'RELEASED', label: '已下达' },
  { key: 'IN_PROGRESS', label: '生产中' },
  { key: 'COMPLETED', label: '已完工' },
  { key: 'CANCELLED', label: '已取消' }
]

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return rows.value.filter((r) => {
    if (statusFilter.value !== 'ALL' && r.status !== statusFilter.value) return false
    if (!kw) return true
    return [r.orderNo, r.sku, r.productName, r.bomCode, r.remark || ''].some((v) => String(v).toLowerCase().includes(kw))
  })
})

const { page, pageSize, total, paged } = usePager(filtered, { resetOn: [statusFilter, keyword] })

const activeBoms = computed(() => boms.value.filter((b) => b.active))

/* ---------- 详情 ---------- */
const detailVisible = ref(false)
const detail = ref<WorkOrder | null>(null)
const detailLoading = ref(false)

async function openDetail(row: WorkOrder) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = row
  try {
    detail.value = await productionApi.workOrders({ keyword: row.orderNo }).then((list) => list.find((x) => x.id === row.id) || row)
  } finally {
    detailLoading.value = false
  }
}

async function refreshDetail(id: number) {
  if (detailVisible.value && detail.value?.id === id) {
    await load()
    detail.value = rows.value.find((x) => x.id === id) || detail.value
  }
}

/* ---------- 新建工单 ---------- */
const dialogVisible = ref(false)
const form = reactive({ bomId: null as number | null, plannedQty: 1, warehouseId: null as number | null, plannedStart: todayIso(), plannedEnd: '', remark: '' })
const selectedBom = computed(() => boms.value.find((b) => b.id === form.bomId) || null)
const estimatedMaterialCost = computed(() => toNumber(selectedBom.value?.unitCost) * toNumber(form.plannedQty))

function openCreate(presetBomId?: number) {
  form.bomId = presetBomId || activeBoms.value[0]?.id || null
  form.plannedQty = 10
  form.warehouseId = warehouses.value.find((w) => w.defaultFlag)?.id || warehouses.value[0]?.id || null
  form.plannedStart = todayIso()
  form.plannedEnd = ''
  form.remark = ''
  dialogVisible.value = true
}

async function submitCreate() {
  if (!form.bomId) return ElMessage.warning('请选择 BOM')
  if (toNumber(form.plannedQty) <= 0) return ElMessage.warning('计划数量必须大于 0')
  if (!form.warehouseId) return ElMessage.warning('请选择生产仓库')
  if (form.plannedStart && form.plannedEnd && form.plannedEnd < form.plannedStart) return ElMessage.warning('计划完工日期不能早于计划开工日期')
  saving.value = true
  try {
    const created = await productionApi.createWorkOrder({
      bomId: form.bomId,
      plannedQty: form.plannedQty,
      warehouseId: form.warehouseId,
      plannedStart: form.plannedStart || null,
      plannedEnd: form.plannedEnd || null,
      remark: form.remark || null
    })
    ElMessage.success(`生产工单 ${created.orderNo} 已创建`)
    dialogVisible.value = false
    await load()
  } catch (_) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

/* ---------- 状态流转 ---------- */
async function releaseOrder(row: WorkOrder) {
  try {
    await ElMessageBox.confirm(
      `下达工单 ${row.orderNo}？系统将按 BOM 单位用量为全部组件预占库存（需满足齐套），下达后即可开工。`,
      '下达生产工单',
      { type: 'info', confirmButtonText: '下达工单', cancelButtonText: '取消' }
    )
  } catch (_) {
    return
  }
  try {
    await productionApi.release(row.id)
    ElMessage.success('工单已下达，组件库存已预占')
    await load()
    refreshDetail(row.id)
  } catch (_) {
    // 拦截器已提示（如组件库存不足）
  }
}

async function startOrder(row: WorkOrder) {
  try {
    await productionApi.start(row.id)
    ElMessage.success('工单已开工')
    await load()
    refreshDetail(row.id)
  } catch (_) {
    // 拦截器已提示
  }
}

const completeVisible = ref(false)
const completeTarget = ref<WorkOrder | null>(null)
const completeQty = ref(0)
const completeSaving = ref(false)

function openComplete(row: WorkOrder) {
  completeTarget.value = row
  completeQty.value = Math.max(0, toNumber(row.plannedQty) - toNumber(row.completedQty))
  completeVisible.value = true
}

async function submitComplete() {
  const target = completeTarget.value
  if (!target) return
  const remaining = toNumber(target.plannedQty) - toNumber(target.completedQty)
  if (toNumber(completeQty.value) <= 0) return ElMessage.warning('完工数量必须大于 0')
  if (toNumber(completeQty.value) > remaining) return ElMessage.warning(`完工数量不能超过剩余计划数量 ${qty(remaining)}`)
  completeSaving.value = true
  try {
    await productionApi.complete(target.id, completeQty.value)
    ElMessage.success('完工入库成功，已按比例领料并结转材料成本')
    completeVisible.value = false
    await load()
    refreshDetail(target.id)
  } catch (_) {
    // 拦截器已提示
  } finally {
    completeSaving.value = false
  }
}

async function cancelOrder(row: WorkOrder) {
  try {
    await ElMessageBox.confirm(
      row.status === 'DRAFT' ? `确定取消草稿工单 ${row.orderNo} 吗？` : `取消工单 ${row.orderNo} 将释放已预占但尚未领用的组件库存，是否继续？`,
      '取消生产工单',
      { type: 'warning', confirmButtonText: '取消工单', cancelButtonText: '再想想' }
    )
  } catch (_) {
    return
  }
  try {
    await productionApi.cancel(row.id)
    ElMessage.success('工单已取消')
    await load()
    refreshDetail(row.id)
  } catch (_) {
    // 拦截器已提示
  }
}

async function load() {
  loading.value = true
  try {
    const [list, ov] = await Promise.all([productionApi.workOrders(), productionApi.overview()])
    rows.value = list
    overview.value = ov
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  await Promise.all([
    load(),
    productionApi.boms().then((b) => (boms.value = b)).catch(() => undefined),
    warehouseApi.list().then((w) => (warehouses.value = w.filter((x) => x.status === 'ACTIVE'))).catch(() => undefined)
  ])
})
</script>

<template>
  <div>
    <PageHeader title="生产工单" subtitle="从 BOM 展开需求、齐套预占组件、按完工比例领料与完工入库，自动归集材料成本并生成凭证">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
      <el-button v-if="canManage" type="primary" @click="openCreate()"><el-icon><Plus /></el-icon> 新建生产工单</el-button>
    </PageHeader>

    <div class="grid-12 mb-16">
      <div class="col-3">
        <StatCard label="本月完工工单" :value="`${overview?.completedThisMonth || 0} 单`" icon="CircleCheck" tone="emerald" :sub="`本月完工入库 ${qty(overview?.completedQtyThisMonth || 0)} 件`" />
      </div>
      <div class="col-3">
        <StatCard label="在制工单" :value="`${(overview?.released || 0) + (overview?.inProgress || 0)} 单`" icon="SetUp" tone="indigo" :sub="`已下达 ${overview?.released || 0} 单 · 生产中 ${overview?.inProgress || 0} 单`" />
      </div>
      <div class="col-3">
        <StatCard label="草稿待下达" :value="`${overview?.draft || 0} 单`" icon="EditPen" tone="amber" sub="下达时校验组件齐套并预占库存" />
      </div>
      <div class="col-3">
        <StatCard label="工单累计 / BOM" :value="`${overview?.total || 0} / ${overview?.bomCount || 0}`" icon="Files" tone="cyan" :sub="`启用中 BOM ${overview?.activeBomCount || 0} 个 · 已完工 ${overview?.completed || 0} 单`" />
      </div>
    </div>

    <div class="app-card flush">
      <div class="toolbar" style="padding: 16px 20px 0; margin-bottom: 12px">
        <div class="filter-pills">
          <button
            v-for="s in statuses"
            :key="s.key"
            type="button"
            class="filter-pill"
            :class="{ active: statusFilter === s.key }"
            @click="statusFilter = s.key"
          >
            {{ s.label }}
          </button>
        </div>
        <div class="spacer"></div>
        <el-input v-model="keyword" class="search" placeholder="搜索工单号 / 成品 / BOM 编码" clearable>
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
      </div>

      <el-table :data="paged" v-loading="loading" size="large" style="width: 100%" empty-text="暂无生产工单">
        <el-table-column label="工单号 / 计划起止" min-width="190">
          <template #default="{ row }">
            <div class="strong money" style="font-size: 13px; color: var(--ink)">{{ row.orderNo }}</div>
            <div class="faint" style="font-size: 12px; margin-top: 2px">{{ dateText(row.plannedStart) }} ~ {{ dateText(row.plannedEnd) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="生产成品" min-width="230">
          <template #default="{ row }">
            <div class="table-product">
              <span class="sku-badge">{{ row.sku.slice(0, 2) }}</span>
              <div class="grow">
                <div class="strong" style="font-size: 13px">{{ row.productName }}</div>
                <div class="faint" style="font-size: 11.5px">{{ row.sku }} · BOM {{ row.bomCode }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="完工进度" width="190">
          <template #default="{ row }">
            <div class="flex gap-8">
              <span class="money strong" style="font-size: 13px">{{ qty(row.completedQty) }}</span>
              <span class="faint" style="font-size: 12px">/ {{ qty(row.plannedQty) }}</span>
              <span class="faint" style="font-size: 12px; margin-left: auto">{{ percent(row.plannedQty ? (row.completedQty / row.plannedQty) * 100 : 0, 0) }}</span>
            </div>
            <div class="rank-bar"><i :style="{ width: `${Math.min(100, row.plannedQty ? (row.completedQty / row.plannedQty) * 100 : 0)}%` }"></i></div>
          </template>
        </el-table-column>
        <el-table-column label="生产仓库" min-width="110">
          <template #default="{ row }"><span class="muted">{{ row.warehouseName }}</span></template>
        </el-table-column>
        <el-table-column label="材料成本" width="120" align="right">
          <template #default="{ row }">
            <span v-if="toNumber(row.materialCost) > 0" class="money strong">{{ yuan(row.materialCost) }}</span>
            <span v-else class="faint">完工后归集</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="96">
          <template #default="{ row }"><StatusTag :status="row.status" /></template>
        </el-table-column>
        <el-table-column label="操作" width="260" fixed="right">
          <template #default="{ row }">
            <div class="op-cell">
              <button class="link-btn" type="button" @click="openDetail(row)">详情</button>
              <template v-if="canManage">
                <button v-if="row.status === 'DRAFT'" class="link-btn" type="button" @click="releaseOrder(row)">下达</button>
                <button v-if="row.status === 'RELEASED'" class="link-btn" type="button" @click="startOrder(row)">开工</button>
                <button v-if="row.status === 'RELEASED' || row.status === 'IN_PROGRESS'" class="link-btn" type="button" @click="openComplete(row)">完工</button>
                <button v-if="row.status !== 'COMPLETED' && row.status !== 'CANCELLED'" class="link-btn" type="button" style="color: var(--rose)" @click="cancelOrder(row)">取消</button>
              </template>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <PagerBar v-model:page="page" v-model:page-size="pageSize" :total="total" unit="单" />
    </div>

    <!-- 详情抽屉 -->
    <el-drawer v-model="detailVisible" size="720px" :title="detail ? `生产工单 ${detail.orderNo}` : '生产工单详情'">
      <div v-if="detail" v-loading="detailLoading">
        <div class="flex-between mb-16">
          <div class="flex gap-8">
            <StatusTag :status="detail.status" />
            <span class="chip">{{ detail.bomCode }}</span>
            <span class="chip">{{ detail.warehouseName }}</span>
          </div>
          <div v-if="canManage" class="flex gap-8">
            <el-button v-if="detail.status === 'DRAFT'" size="small" type="primary" @click="releaseOrder(detail)">下达工单</el-button>
            <el-button v-if="detail.status === 'RELEASED'" size="small" type="primary" @click="startOrder(detail)">开工</el-button>
            <el-button v-if="detail.status === 'RELEASED' || detail.status === 'IN_PROGRESS'" size="small" type="primary" @click="openComplete(detail)">登记完工</el-button>
            <el-button v-if="detail.status !== 'COMPLETED' && detail.status !== 'CANCELLED'" size="small" type="danger" plain @click="cancelOrder(detail)">取消</el-button>
          </div>
        </div>

        <div class="detail-kv">
          <div><div class="k">生产成品</div><div class="v">{{ detail.productName }}（{{ detail.sku }}）</div></div>
          <div><div class="k">BOM 版本</div><div class="v">{{ detail.bomCode }}</div></div>
          <div><div class="k">计划数量</div><div class="v money">{{ qty(detail.plannedQty) }}</div></div>
          <div><div class="k">已完工数量</div><div class="v money" style="color: #047857">{{ qty(detail.completedQty) }}</div></div>
          <div><div class="k">计划开工 / 完工</div><div class="v">{{ dateText(detail.plannedStart) }} ~ {{ dateText(detail.plannedEnd) }}</div></div>
          <div><div class="k">累计材料成本</div><div class="v money">{{ yuan(detail.materialCost) }}</div></div>
          <div><div class="k">下达时间</div><div class="v">{{ dateTimeText(detail.releasedAt) }}</div></div>
          <div><div class="k">最近完工日期</div><div class="v">{{ dateText(detail.completedDate) }}</div></div>
          <div style="grid-column: 1 / -1"><div class="k">备注</div><div class="v" style="font-weight: 500">{{ detail.remark || '—' }}</div></div>
        </div>

        <div class="timeline-box">
          <div class="timeline-item"><b>创建工单</b> · {{ dateTimeText(detail.createdAt) }}</div>
          <div v-if="detail.releasedAt" class="timeline-item"><b>下达工单</b> · {{ dateTimeText(detail.releasedAt) }}（校验齐套并预占组件库存）</div>
          <div v-if="detail.completedAt" class="timeline-item"><b>完工入库</b> · {{ dateTimeText(detail.completedAt) }}（按比例领料、成品入库并归集材料成本）</div>
        </div>

        <div class="card-title" style="font-size: 13.5px; margin-bottom: 8px">组件需求与领用情况</div>
        <el-table :data="detail.requirements || []" size="small" border>
          <el-table-column label="组件物料" min-width="180">
            <template #default="{ row }">
              <div class="strong" style="font-size: 12.5px">{{ row.productName }}</div>
              <div class="faint" style="font-size: 11.5px">{{ row.sku }}</div>
            </template>
          </el-table-column>
          <el-table-column label="单位用量" width="86" align="right">
            <template #default="{ row }"><span class="money">{{ qty(row.unitQuantity) }}</span></template>
          </el-table-column>
          <el-table-column label="需求总量" width="92" align="right">
            <template #default="{ row }"><span class="money strong">{{ qty(row.requiredQty) }}</span></template>
          </el-table-column>
          <el-table-column label="已领料" width="86" align="right">
            <template #default="{ row }"><span class="money" style="color: #047857">{{ qty(row.issuedQty) }}</span></template>
          </el-table-column>
          <el-table-column label="库存可用" width="90" align="right">
            <template #default="{ row }"><span class="money">{{ qty(row.availableQty) }}</span></template>
          </el-table-column>
          <el-table-column label="已预占" width="86" align="right">
            <template #default="{ row }"><span class="money" style="color: #b45309">{{ qty(row.reservedQty) }}</span></template>
          </el-table-column>
        </el-table>
        <div class="faint" style="font-size: 12px; margin-top: 10px; line-height: 1.7">
          下达工单时按需求总量预占组件库存；每登记一次完工，系统按本次完工数量占总计划数量的比例领用组件并释放对应预占，同时将完工成品入库。
        </div>
      </div>
    </el-drawer>

    <!-- 新建工单 -->
    <el-dialog v-model="dialogVisible" title="新建生产工单" width="700px" :close-on-click-modal="false">
      <el-form label-position="top">
        <div class="two-col-form">
          <el-form-item label="BOM 物料清单" required class="full-span">
            <el-select v-model="form.bomId" placeholder="请选择 BOM" filterable style="width: 100%">
              <el-option v-for="b in activeBoms" :key="b.id" :label="`${b.code} · ${b.productName}（单位成本 ${yuan(b.unitCost)}）`" :value="b.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="计划生产数量" required>
            <el-input-number v-model="form.plannedQty" :min="0.0001" :precision="2" :controls="false" style="width: 100%" />
          </el-form-item>
          <el-form-item label="生产入库仓库" required>
            <el-select v-model="form.warehouseId" placeholder="请选择仓库" style="width: 100%">
              <el-option v-for="w in warehouses" :key="w.id" :label="`${w.name}（${w.code}）`" :value="w.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="计划开工日期">
            <el-date-picker v-model="form.plannedStart" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
          </el-form-item>
          <el-form-item label="计划完工日期">
            <el-date-picker v-model="form.plannedEnd" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
          </el-form-item>
          <el-form-item label="备注" class="full-span">
            <el-input v-model="form.remark" placeholder="选填，如销售订单号、工艺要求" />
          </el-form-item>
        </div>

        <div v-if="selectedBom" style="padding: 14px 16px; border-radius: 12px; background: #f8faff; border: 1px solid var(--line)">
          <div class="flex-between mb-12">
            <span class="strong" style="font-size: 13px">组件需求预览</span>
            <span class="faint" style="font-size: 12px">预计材料成本 <b class="money strong" style="color: var(--ink)">{{ yuan(estimatedMaterialCost) }}</b></span>
          </div>
          <div v-for="l in selectedBom.lines" :key="l.productId" class="flex-between" style="padding: 5px 0; font-size: 12.5px">
            <span>{{ l.productName }} <span class="faint">（{{ l.sku }}）</span></span>
            <span class="money">单位用量 {{ qty(l.quantity) }} → 需求 <b>{{ qty(l.quantity * form.plannedQty) }}</b> · 可用 {{ qty(l.availableQty) }}</span>
          </div>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitCreate">创建工单</el-button>
      </template>
    </el-dialog>

    <!-- 登记完工 -->
    <el-dialog v-model="completeVisible" title="登记完工入库" width="480px" :close-on-click-modal="false">
      <template v-if="completeTarget">
        <div class="mb-16" style="padding: 12px 14px; border-radius: 12px; background: #f8faff; border: 1px solid var(--line); font-size: 13px">
          <div class="flex-between"><span class="muted">工单</span><b class="money">{{ completeTarget.orderNo }}</b></div>
          <div class="flex-between mt-8"><span class="muted">成品</span><b>{{ completeTarget.productName }}</b></div>
          <div class="flex-between mt-8"><span class="muted">计划 / 已完工</span><b class="money">{{ qty(completeTarget.plannedQty) }} / {{ qty(completeTarget.completedQty) }}</b></div>
        </div>
        <el-form label-position="top">
          <el-form-item label="本次完工数量" required>
            <el-input-number v-model="completeQty" :min="0.0001" :max="Math.max(0.0001, toNumber(completeTarget.plannedQty) - toNumber(completeTarget.completedQty))" :precision="2" :controls="false" style="width: 100%" />
          </el-form-item>
        </el-form>
        <div class="faint" style="font-size: 12px; line-height: 1.7">
          支持分批完工：本次将按完工比例领用组件、释放预占、成品入库，并结转相应材料成本；剩余 <b>{{ qty(Math.max(0, toNumber(completeTarget.plannedQty) - toNumber(completeTarget.completedQty) - toNumber(completeQty))) }}</b> 件可稍后继续完工。
        </div>
      </template>
      <template #footer>
        <el-button @click="completeVisible = false">取消</el-button>
        <el-button type="primary" :loading="completeSaving" @click="submitComplete">确认完工入库</el-button>
      </template>
    </el-dialog>
  </div>
</template>
