<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { systemApi } from '@/api/erp'
import { dateTimeText } from '@/utils/format'
import { usePager } from '@/composables/usePager'
import PageHeader from '@/components/PageHeader.vue'
import PagerBar from '@/components/PagerBar.vue'

interface RoleOption {
  code: string
  label: string
  permissions: string[]
}

interface UserRow {
  id: number
  username: string
  displayName: string
  role: string
  roleName: string
  department?: string
  email?: string
  phone?: string
  enabled: boolean
  lastLoginAt?: string
  createdAt?: string
}

const loading = ref(false)
const saving = ref(false)
const users = ref<UserRow[]>([])
const roles = ref<RoleOption[]>([])
const keyword = ref('')

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return users.value.filter((u) => {
    if (!kw) return true
    return [u.username, u.displayName, u.roleName, u.department || '', u.email || ''].some((v) => String(v).toLowerCase().includes(kw))
  })
})

const { page, pageSize, total, paged } = usePager(filtered, { resetOn: [keyword] })

const stats = computed(() => ({
  total: users.value.length,
  enabled: users.value.filter((u) => u.enabled).length,
  roles: roles.value.length,
  online7d: users.value.filter((u) => u.lastLoginAt && Date.now() - new Date(u.lastLoginAt).getTime() < 7 * 24 * 3600 * 1000).length
}))

const ROLE_TONES: Record<string, string> = {
  ADMIN: 'primary',
  SALES: 'info',
  PURCHASE: 'violet',
  WAREHOUSE: 'warning',
  FINANCE: 'success',
  PRODUCTION: 'warning',
  VIEWER: 'neutral'
}

const PERMISSION_LABELS: Record<string, string> = {
  'dashboard:view': '经营驾驶舱',
  'master:view': '基础资料查看',
  'master:manage': '基础资料维护',
  'sales:view': '销售查看',
  'sales:manage': '销售操作',
  'purchase:view': '采购查看',
  'purchase:manage': '采购操作',
  'inventory:view': '库存查看',
  'inventory:manage': '库存操作',
  'production:view': '生产查看',
  'production:manage': '生产操作',
  'finance:view': '财务查看',
  'finance:manage': '财务操作',
  'ai:use': 'AI 智能能力',
  'system:manage': '系统管理'
}

function permLabel(p: string) {
  return PERMISSION_LABELS[p] || p
}

/* ---------- 新建用户 ---------- */
const dialogVisible = ref(false)
const form = reactive({
  username: '',
  displayName: '',
  role: 'SALES',
  password: 'Leen@2026',
  department: '',
  email: '',
  phone: ''
})

function openCreate() {
  form.username = ''
  form.displayName = ''
  form.role = 'SALES'
  form.password = 'Leen@2026'
  form.department = ''
  form.email = ''
  form.phone = ''
  dialogVisible.value = true
}

async function submitCreate() {
  if (!form.username.trim()) return ElMessage.warning('请输入用户名')
  if (!form.displayName.trim()) return ElMessage.warning('请输入姓名')
  if (!form.role) return ElMessage.warning('请选择角色')
  if ((form.password || '').length < 6) return ElMessage.warning('初始密码至少 6 位')
  saving.value = true
  try {
    await systemApi.createUser({ ...form, username: form.username.trim(), displayName: form.displayName.trim() })
    ElMessage.success(`用户 ${form.username} 已创建`)
    dialogVisible.value = false
    await load()
  } catch (_) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

/* ---------- 启停 ---------- */
async function toggleUser(row: UserRow) {
  try {
    await ElMessageBox.confirm(
      row.enabled ? `停用账号「${row.displayName}（${row.username}）」后将无法登录系统，是否继续？` : `启用账号「${row.displayName}（${row.username}）」后即可重新登录，是否继续？`,
      row.enabled ? '停用账号' : '启用账号',
      { type: 'warning', confirmButtonText: row.enabled ? '停用' : '启用', cancelButtonText: '取消' }
    )
  } catch (_) {
    return
  }
  try {
    await systemApi.toggleUser(row.id, !row.enabled)
    ElMessage.success(row.enabled ? '账号已停用' : '账号已启用')
    await load()
  } catch (_) {
    // 拦截器已提示
  }
}

/* ---------- 重置密码 ---------- */
const pwdVisible = ref(false)
const pwdTarget = ref<UserRow | null>(null)
const newPassword = ref('Leen@2026')
const pwdSaving = ref(false)

function openReset(row: UserRow) {
  pwdTarget.value = row
  newPassword.value = 'Leen@2026'
  pwdVisible.value = true
}

async function submitReset() {
  if (!pwdTarget.value) return
  if ((newPassword.value || '').length < 6) return ElMessage.warning('新密码至少 6 位')
  pwdSaving.value = true
  try {
    await systemApi.resetPassword(pwdTarget.value.id, newPassword.value)
    ElMessage.success(`已重置 ${pwdTarget.value.displayName} 的登录密码`)
    pwdVisible.value = false
  } catch (_) {
    // 拦截器已提示
  } finally {
    pwdSaving.value = false
  }
}

async function load() {
  loading.value = true
  try {
    const [u, r] = await Promise.all([systemApi.users(), systemApi.roles()])
    users.value = u
    roles.value = r
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <PageHeader title="用户与角色" subtitle="基于 RBAC 的权限矩阵：7 类预置角色覆盖管理层与业务部门，按菜单与操作权限精细授权">
      <el-button @click="load"><el-icon><Refresh /></el-icon> 刷新</el-button>
      <el-button type="primary" @click="openCreate"><el-icon><Plus /></el-icon> 新建用户</el-button>
    </PageHeader>

    <div class="summary-strip">
      <div class="mini-stat">
        <div class="l">用户总数</div>
        <div class="v">{{ stats.total }} <span class="unit">人</span></div>
        <div class="s">启用中 {{ stats.enabled }} 人</div>
      </div>
      <div class="mini-stat">
        <div class="l">角色数量</div>
        <div class="v">{{ stats.roles }} <span class="unit">类</span></div>
        <div class="s">管理员、销售、采购、仓储、财务、生产、访客</div>
      </div>
      <div class="mini-stat">
        <div class="l">近 7 天活跃用户</div>
        <div class="v" style="color: #047857">{{ stats.online7d }} <span class="unit">人</span></div>
        <div class="s">按最近登录时间统计</div>
      </div>
      <div class="mini-stat">
        <div class="l">审计留痕</div>
        <div class="v" style="color: #4f46e5">全量</div>
        <div class="s">登录、建档、单据流转、结算等操作均记录审计日志</div>
      </div>
    </div>

    <div class="app-card flush mb-16">
      <div class="toolbar" style="padding: 16px 20px 0; margin-bottom: 12px">
        <span class="card-title" style="font-size: 14px"><el-icon color="#4f46e5"><UserFilled /></el-icon> 用户列表</span>
        <div class="spacer"></div>
        <el-input v-model="keyword" class="search" placeholder="搜索用户名 / 姓名 / 角色 / 部门" clearable>
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
      </div>
      <el-table :data="paged" v-loading="loading" size="large" style="width: 100%" empty-text="暂无用户">
        <el-table-column label="用户" min-width="220">
          <template #default="{ row }">
            <div class="flex gap-12">
              <span class="avatar">{{ row.displayName.slice(0, 1) }}</span>
              <div>
                <div class="strong" style="font-size: 13.5px">{{ row.displayName }}</div>
                <div class="faint money" style="font-size: 12px; margin-top: 2px">{{ row.username }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="角色" width="130">
          <template #default="{ row }">
            <span class="pill" :class="ROLE_TONES[row.role] || 'neutral'">{{ row.roleName }}</span>
          </template>
        </el-table-column>
        <el-table-column label="部门" width="120">
          <template #default="{ row }"><span class="muted">{{ row.department || '—' }}</span></template>
        </el-table-column>
        <el-table-column label="联系方式" min-width="200">
          <template #default="{ row }">
            <div style="font-size: 12.5px; color: var(--ink-2)">{{ row.email || '—' }}</div>
            <div class="faint money" style="font-size: 12px; margin-top: 2px">{{ row.phone || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="最近登录" width="150">
          <template #default="{ row }"><span class="faint" style="font-size: 12.5px">{{ dateTimeText(row.lastLoginAt) }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="86">
          <template #default="{ row }">
            <span class="pill" :class="row.enabled ? 'success' : 'neutral'">{{ row.enabled ? '启用' : '停用' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right">
          <template #default="{ row }">
            <div class="op-cell">
              <button class="link-btn" type="button" @click="openReset(row)">重置密码</button>
              <button class="link-btn" type="button" :style="{ color: row.enabled ? 'var(--rose)' : '' }" @click="toggleUser(row)">{{ row.enabled ? '停用' : '启用' }}</button>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <PagerBar v-model:page="page" v-model:page-size="pageSize" :total="total" unit="人" />
    </div>

    <div class="app-card">
      <div class="card-head">
        <div>
          <div class="card-title"><el-icon color="#7c3aed"><Lock /></el-icon> 角色权限矩阵</div>
          <div class="card-sub">后端接口使用 @PreAuthorize 校验权限码，前端菜单与路由按同一权限码控制可见性</div>
        </div>
      </div>
      <div class="grid-3">
        <div v-for="r in roles" :key="r.code" style="border: 1px solid var(--line); border-radius: 13px; padding: 14px 16px; background: #fff">
          <div class="flex-between mb-12">
            <span class="strong" style="font-size: 13.5px">{{ r.label }}</span>
            <span class="chip soft-primary">{{ r.code }}</span>
          </div>
          <div class="flex gap-4" style="flex-wrap: wrap">
            <span v-for="p in r.permissions" :key="p" class="chip" :title="p">{{ permLabel(p) }}</span>
          </div>
        </div>
      </div>
    </div>

    <!-- 新建用户 -->
    <el-dialog v-model="dialogVisible" title="新建用户" width="600px" :close-on-click-modal="false">
      <el-form label-position="top">
        <div class="two-col-form">
          <el-form-item label="用户名（登录账号）" required>
            <el-input v-model="form.username" placeholder="如 sales02" />
          </el-form-item>
          <el-form-item label="姓名" required>
            <el-input v-model="form.displayName" placeholder="真实姓名" />
          </el-form-item>
          <el-form-item label="角色" required>
            <el-select v-model="form.role" style="width: 100%">
              <el-option v-for="r in roles" :key="r.code" :label="`${r.label}（${r.code}）`" :value="r.code" />
            </el-select>
          </el-form-item>
          <el-form-item label="初始密码" required>
            <el-input v-model="form.password" placeholder="至少 6 位" show-password />
          </el-form-item>
          <el-form-item label="部门">
            <el-input v-model="form.department" placeholder="如 销售部" />
          </el-form-item>
          <el-form-item label="手机号">
            <el-input v-model="form.phone" placeholder="选填" />
          </el-form-item>
          <el-form-item label="邮箱" class="full-span">
            <el-input v-model="form.email" placeholder="选填" />
          </el-form-item>
        </div>
      </el-form>
      <div class="faint" style="font-size: 12px; line-height: 1.7">新用户创建后即启用，可使用用户名与初始密码登录；建议首次登录后立即修改密码。</div>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitCreate">创建用户</el-button>
      </template>
    </el-dialog>

    <!-- 重置密码 -->
    <el-dialog v-model="pwdVisible" title="重置登录密码" width="460px" :close-on-click-modal="false">
      <template v-if="pwdTarget">
        <div class="mb-16" style="padding: 11px 14px; border-radius: 11px; background: #f8faff; border: 1px solid var(--line); font-size: 13px">
          账号 <b>{{ pwdTarget.displayName }}</b>（<span class="money">{{ pwdTarget.username }}</span>）· {{ pwdTarget.roleName }}
        </div>
        <el-form label-position="top">
          <el-form-item label="新密码" required>
            <el-input v-model="newPassword" placeholder="至少 6 位" show-password />
          </el-form-item>
        </el-form>
      </template>
      <template #footer>
        <el-button @click="pwdVisible = false">取消</el-button>
        <el-button type="primary" :loading="pwdSaving" @click="submitReset">确认重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>
