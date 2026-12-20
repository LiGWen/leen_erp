<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { productionApi, productApi } from '@/api/erp'
import type { Bom, Product } from '@/types'
import { percent, qty, yuan, toNumber } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import { usePager } from '@/composables/usePager'
import PageHeader from '@/components/PageHeader.vue'
import PagerBar from '@/components/PagerBar.vue'
import StatCard from '@/components/StatCard.vue'

const auth = useAuthStore()
const canManage = computed(() => auth.can('production:manage'))

const loading = ref(false)
const saving = ref(false)
const rows = ref<Bom[]>([])
const products = ref<Product[]>([])

const goods = computed(() => products.value.filter((p) => p.productType === 'GOODS' && p.status === 'ACTIVE'))

const { page, pageSize, total, paged } = usePager(rows)

const stats = computed(() => {
  const list = rows.value
  const active = list.filter((b) => b.active)
  const avgMargin = list.length ? list.reduce((s, b) => s + toNumber(b.grossMargin), 0) / list.length : 0
  return { total: list.length, active: active.length, withOrders: list.filter((b) => b.workOrderCount > 0).length, avgMargin }
})

/* ---------- 详情 ---------- */
const detailVisible = ref(false)
const detail = ref<Bom | null>(null)

function openDetail(row: Bom) {
  detail.value = row
  detailVisible.value = true
}

/* ---------- 新建 / 编辑 ---------- */
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const form = reactive({
  code: '',
  productId: null as number | null,
  version: 'V1',
  active: true,
  remark: '',
  lines: [] as { productId: number | null; quantity: number }[]
})

const selectedProduct = computed(() => products.value.find((p) => p.id === form.productId) || null)
const componentOptions = computed(() => goods.value.filter((p) => p.id !== form.productId))
const estimatedUnitCost = computed(() =>
  form.lines.reduce((s, l) => {
    const p = products.value.find((x) => x.id === l.productId)
    return s + toNumber(p?.standardCost) * toNumber(l.quantity)
  }, 0)
)
const estimatedMargin = computed(() => {
  const price = toNumber(selectedProduct.value?.salePrice)
  if (!price) return 0
  return ((price - estimatedUnitCost.value) / price) * 100
})

const isReferenced = computed(() => {
  if (!editingId.value) return false
  const b = rows.value.find((x) => x.id === editingId.value)
  return !!b && b.workOrderCount > 0
})

function addLine() {
  form.lines.push({ productId: null, quantity: 1 })
}

function removeLine(index: number) {
  form.lines.splice(index, 1)
}

function openCreate() {
  editingId.value = null
  form.code = `BOM-${String(rows.value.length + 1).padStart(3, '0')}`
  form.productId = null
  form.version = 'V1'
  form.active = true
  form.remark = ''
  form.lines = [{ productId: null, quantity: 1 }]
  dialogVisible.value = true
}

function openEdit(row: Bom) {
  editingId.value = row.id
  form.code = row.code
  form.productId = row.productId
  form.version = row.version
  form.active = row.active
  form.remark = row.remark || ''
  form.lines = row.lines.map((l) => ({ productId: l.productId, quantity: toNumber(l.quantity) }))
  dialogVisible.value = true
}

async function submitForm() {
  if (!form.code.trim()) return ElMessage.warning('请填写 BOM 编码')
  if (!form.productId) return ElMessage.warning('请选择成品')
  if (!form.lines.length) return ElMessage.warning('请至少添加一个组件物料')
  for (let i = 0; i < form.lines.length; i++) {
    const l = form.lines[i]
    if (!l.productId) return ElMessage.warning(`第 ${i + 1} 行尚未选择组件物料`)
    if (toNumber(l.quantity) <= 0) return ElMessage.warning(`第 ${i + 1} 行单位用量必须大于 0`)
  }
  const ids = form.lines.map((l) => l.productId)
  if (new Set(ids).size !== ids.length) return ElMessage.warning('存在重复的组件物料，请合并为一行')
  saving.value = true
  try {
    const payload = {
      code: form.code.trim(),
      productId: form.productId,
      version: form.version.trim() || 'V1',
      active: form.active,
      remark: form.remark || null,
      lines: form.lines.map((l) => ({ productId: l.productId, quantity: l.quantity }))
    }
    if (editingId.value) {
      await productionApi.updateBom(editingId.value, payload)
      ElMessage.success('BOM 已更新')
    } else {
      const created = await productionApi.createBom(payload)
      ElMessage.success(`BOM ${created.code} ${created.version} 已创建`)
    }
    dialogVisible.value = false
    await load()
  } catch (_) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function toggleBom(row: Bom) {
  try {
    await ElMessageBox.confirm(
      row.active ? `停用 BOM ${row.code} 后，将不能再基于它创建新的生产工单，是否继续？` : `启用 BOM ${row.code} 后，可基于它创建生产工单，是否继续？`,
      row.active ? '停用 BOM' : '启用 BOM',
      { type: 'warning', confirmButtonText: row.active ? '停用' : '启用', cancelButtonText: '取消' }
    )
  } catch (_) {
    return
  }
  try {
    await productionApi.toggleBom(row.id)
    ElMessage.success(row.active ? 'BOM 已停用' : 'BOM 已启用')
    await load()
  } catch (_) {
    // 拦截器已提示
  }
}

async function load() {
  loading.value = true
  try {
    rows.value = await productionApi.boms()
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  await Promise.all([load(), productApi.list().then((p) => (products.value = p)).catch(() => undefined)])
})
</script>

<template>
  <div>
    <PageHeader title="BOM 物料清单" subtitle="定义成品的组件构成与单位用量，实时估算单位成本与毛利率，一处维护、多处复用">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
      <el-button v-if="canManage" type="primary" @click="openCreate"><el-icon><Plus /></el-icon> 新建 BOM</el-button>
    </PageHeader>

    <div class="grid-12 mb-16">
      <div class="col-3">
        <StatCard label="BOM 总数" :value="`${stats.total} 个`" icon="Files" tone="indigo" :sub="`启用中 ${stats.active} 个 · 已投产 ${stats.withOrders} 个`" />
      </div>
      <div class="col-3">
        <StatCard label="平均毛利率（估算）" :value="percent(stats.avgMargin)" icon="PieChart" tone="emerald" sub="按组件标准成本与成品销售价测算" />
      </div>
      <div class="col-3">
        <StatCard label="组件物料" :value="`${goods.length} 种`" icon="Goods" tone="cyan" sub="可作为 BOM 组件的启用中实物商品" />
      </div>
      <div class="col-3">
        <StatCard label="已投产 BOM" :value="`${stats.withOrders} 个`" icon="SetUp" tone="amber" sub="已被生产工单引用的 BOM 不可直接修改，需新建版本" />
      </div>
    </div>

    <div class="app-card flush">
      <el-table :data="paged" v-loading="loading" size="large" style="width: 100%" empty-text="暂无 BOM，点击右上角新建">
        <el-table-column label="BOM 编码 / 成品" min-width="250">
          <template #default="{ row }">
            <div class="table-product">
              <span class="sku-badge">{{ row.sku.slice(0, 2) }}</span>
              <div class="grow">
                <div class="strong" style="font-size: 13px">{{ row.productName }}</div>
                <div class="faint" style="font-size: 11.5px">{{ row.code }} · {{ row.version }} · {{ row.sku }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="组件构成" min-width="260">
          <template #default="{ row }">
            <div class="flex gap-4" style="flex-wrap: wrap">
              <span v-for="l in row.lines" :key="l.productId" class="chip">{{ l.productName }} × {{ qty(l.quantity) }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="估算单位成本" width="130" align="right">
          <template #default="{ row }">
            <div class="money strong">{{ yuan(row.unitCost) }}</div>
            <div class="faint" style="font-size: 11.5px">标准 {{ yuan(row.standardCost) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="销售价" width="110" align="right">
          <template #default="{ row }"><span class="money">{{ yuan(row.salePrice) }}</span></template>
        </el-table-column>
        <el-table-column label="估算毛利率" width="110" align="right">
          <template #default="{ row }">
            <span class="money strong" :style="{ color: row.grossMargin >= 30 ? '#047857' : row.grossMargin >= 15 ? '#b45309' : '#be123c' }">{{ percent(row.grossMargin) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="工单引用" width="90" align="center">
          <template #default="{ row }"><span class="chip" :class="row.workOrderCount > 0 ? 'soft-primary' : ''">{{ row.workOrderCount }} 单</span></template>
        </el-table-column>
        <el-table-column label="状态" width="86">
          <template #default="{ row }">
            <span class="pill" :class="row.active ? 'success' : 'neutral'">{{ row.active ? '启用' : '停用' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="{ row }">
            <div class="op-cell">
              <button class="link-btn" type="button" @click="openDetail(row)">详情</button>
              <template v-if="canManage">
                <button class="link-btn" type="button" @click="openEdit(row)">编辑</button>
                <button class="link-btn" type="button" :style="{ color: row.active ? 'var(--rose)' : '' }" @click="toggleBom(row)">{{ row.active ? '停用' : '启用' }}</button>
              </template>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <PagerBar v-model:page="page" v-model:page-size="pageSize" :total="total" unit="个" />
    </div>

    <!-- 详情抽屉 -->
    <el-drawer v-model="detailVisible" size="640px" :title="detail ? `BOM ${detail.code} · ${detail.version}` : 'BOM 详情'">
      <div v-if="detail">
        <div class="flex-between mb-16">
          <div class="flex gap-8">
            <span class="pill" :class="detail.active ? 'success' : 'neutral'">{{ detail.active ? '启用中' : '已停用' }}</span>
            <span class="chip">{{ detail.productName }}</span>
            <span class="chip">{{ detail.lines.length }} 个组件</span>
          </div>
        </div>
        <div class="detail-kv">
          <div><div class="k">成品</div><div class="v">{{ detail.productName }}（{{ detail.sku }}）</div></div>
          <div><div class="k">BOM 编码 / 版本</div><div class="v">{{ detail.code }} · {{ detail.version }}</div></div>
          <div><div class="k">估算单位成本</div><div class="v money">{{ yuan(detail.unitCost) }}</div></div>
          <div><div class="k">标准成本</div><div class="v money">{{ yuan(detail.standardCost) }}</div></div>
          <div><div class="k">成品销售价</div><div class="v money">{{ yuan(detail.salePrice) }}</div></div>
          <div><div class="k">估算毛利率</div><div class="v money" style="color: #047857">{{ percent(detail.grossMargin) }}</div></div>
          <div><div class="k">已被工单引用</div><div class="v">{{ detail.workOrderCount }} 次</div></div>
          <div><div class="k">备注</div><div class="v" style="font-weight: 500">{{ detail.remark || '—' }}</div></div>
        </div>
        <div class="card-title" style="font-size: 13.5px; margin: 6px 0 8px">组件明细</div>
        <el-table :data="detail.lines" size="small" border>
          <el-table-column label="组件物料" min-width="180">
            <template #default="{ row }">
              <div class="strong" style="font-size: 12.5px">{{ row.productName }}</div>
              <div class="faint" style="font-size: 11.5px">{{ row.sku }}</div>
            </template>
          </el-table-column>
          <el-table-column label="单位用量" width="90" align="right">
            <template #default="{ row }"><span class="money">{{ qty(row.quantity) }}</span></template>
          </el-table-column>
          <el-table-column label="平均成本" width="100" align="right">
            <template #default="{ row }"><span class="money">{{ yuan(row.unitCost) }}</span></template>
          </el-table-column>
          <el-table-column label="行成本" width="105" align="right">
            <template #default="{ row }"><span class="money strong">{{ yuan(row.lineCost) }}</span></template>
          </el-table-column>
          <el-table-column label="当前可用库存" width="110" align="right">
            <template #default="{ row }"><span class="money" :style="{ color: row.availableQty > 0 ? 'var(--ink-2)' : '#be123c' }">{{ qty(row.availableQty) }}</span></template>
          </el-table-column>
        </el-table>
        <div class="faint" style="font-size: 12px; margin-top: 10px; line-height: 1.7">
          单位成本按组件当前移动平均成本实时估算；已被生产工单引用的 BOM 不可直接修改，如需调整请新建版本或新建编码。
        </div>
      </div>
    </el-drawer>

    <!-- 新建 / 编辑 -->
    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑 BOM' : '新建 BOM'" width="820px" top="6vh" :close-on-click-modal="false">
      <el-form label-position="top">
        <div v-if="isReferenced" class="mb-12" style="padding: 10px 12px; border-radius: 10px; background: #fff7ed; border: 1px solid #fed7aa; color: #9a3412; font-size: 12.5px">
          <b>提示：</b>该 BOM 已被生产工单引用，保存修改时后端会拒绝；请改为新建 BOM 版本。
        </div>
        <div class="three-col-form">
          <el-form-item label="BOM 编码" required>
            <el-input v-model="form.code" placeholder="如 BOM-004" />
          </el-form-item>
          <el-form-item label="成品" required>
            <el-select v-model="form.productId" placeholder="请选择成品" filterable style="width: 100%">
              <el-option v-for="p in goods" :key="p.id" :label="`${p.name}（${p.sku}）`" :value="p.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="版本">
            <el-input v-model="form.version" placeholder="如 V1" />
          </el-form-item>
          <el-form-item label="状态">
            <el-switch v-model="form.active" active-text="启用" inactive-text="停用" />
          </el-form-item>
          <el-form-item label="备注" style="grid-column: span 2">
            <el-input v-model="form.remark" placeholder="选填，如工艺说明、替代料说明" />
          </el-form-item>
        </div>

        <div class="line-editor">
          <div class="line-editor-head">
            <span>组件清单（{{ form.lines.length }} 行）</span>
            <el-button size="small" type="primary" plain @click="addLine"><el-icon><Plus /></el-icon> 添加组件</el-button>
          </div>
          <div v-if="!form.lines.length" class="empty-note" style="padding: 18px">请点击「添加组件」</div>
          <div
            v-for="(line, idx) in form.lines"
            :key="idx"
            class="line-row"
            style="grid-template-columns: minmax(220px, 2.4fr) 120px 130px 34px"
          >
            <el-select v-model="line.productId" placeholder="选择组件物料" filterable>
              <el-option
                v-for="p in componentOptions"
                :key="p.id"
                :label="`${p.name}（${p.sku}）`"
                :value="p.id"
                :disabled="form.lines.some((x, i) => i !== idx && x.productId === p.id)"
              />
            </el-select>
            <el-input-number v-model="line.quantity" :min="0.0001" :precision="4" :controls="false" placeholder="单位用量" />
            <div class="amt">
              {{ yuan(toNumber(products.find((x) => x.id === line.productId)?.standardCost) * toNumber(line.quantity)) }}
            </div>
            <el-icon style="cursor: pointer; color: var(--faint)" @click="removeLine(idx)"><Delete /></el-icon>
          </div>
          <div class="line-total">
            <span>标准单位成本（按标准成本估算）<b>{{ yuan(estimatedUnitCost) }}</b></span>
            <span>成品售价 <b>{{ yuan(selectedProduct?.salePrice || 0) }}</b></span>
            <span>估算毛利率 <b style="color: var(--primary-700)">{{ percent(estimatedMargin) }}</b></span>
          </div>
        </div>
        <div class="faint" style="font-size: 11.5px; margin-top: 8px">
          组件仅可选择启用中的实物商品；保存后系统按组件移动平均成本重新计算 BOM 单位成本与毛利率。
        </div>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">{{ editingId ? '保存修改' : '创建 BOM' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>
