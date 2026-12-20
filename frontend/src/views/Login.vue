<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import BrandMark from '@/components/BrandMark.vue'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

const loading = ref(false)
const form = reactive({
  tenant: auth.tenant || 'leen',
  username: 'admin',
  password: 'Leen@2026'
})

const demoAccounts = [
  { role: '管理员', username: 'admin', name: '林知远' },
  { role: '销售', username: 'sales', name: '苏晚晴' },
  { role: '采购', username: 'buyer', name: '周启明' },
  { role: '财务', username: 'finance', name: '沈清禾' },
  { role: '仓储', username: 'warehouse', name: '陈野' },
  { role: '生产', username: 'planner', name: '顾南舟' },
  { role: '访客', username: 'viewer', name: '方知行' }
]

const features = [
  { icon: 'MagicStick', title: 'AI 经营副驾', desc: '自然语言问数、智能洞察、销售预测与补货建议，直接嵌入业务流程。' },
  { icon: 'Connection', title: '全链路业务闭环', desc: '销售、采购、库存、生产、财务五流合一，单据流转自动过账。' },
  { icon: 'Coin', title: '业财一体复式记账', desc: '发货确认收入、入库确认应付、收付款自动核销，凭证借贷必平。' },
  { icon: 'Lock', title: '多租户与精细化权限', desc: '行级租户隔离、7 类角色权限矩阵、关键操作全量审计留痕。' }
]

function pick(account: { username: string }) {
  form.username = account.username
  form.password = 'Leen@2026'
}

async function submit() {
  if (!form.username.trim() || !form.password) {
    ElMessage.warning('请输入账号与密码')
    return
  }
  loading.value = true
  try {
    const user = await auth.login(form.username.trim(), form.password, form.tenant)
    ElMessage.success(`欢迎回来，${user.displayName}`)
    const redirect = (route.query.redirect as string) || ''
    await router.push(redirect && redirect !== '/login' ? redirect : '/dashboard')
  } catch (error: any) {
    ElMessage.error(error?.message || '登录失败，请检查账号密码')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <section class="login-visual">
      <div class="login-brand">
        <BrandMark :size="42" />
        <div>
          <div class="n">Leen ERP</div>
          <div class="s">AI NATIVE ENTERPRISE SUITE</div>
        </div>
      </div>

      <div class="login-hero">
        <span class="tag"><el-icon><MagicStick /></el-icon> AI 原生 · 全业务覆盖 · 开箱即用</span>
        <h1>让每一家企业<br />都拥有自己的<em>智能经营中枢</em></h1>
        <p>
          Leen ERP 是一套精巧、现代、可扩展的大型企业资源计划脚手架：从客户、订单、库存到生产与财务，
          让业务数据自然流动为经营洞察，并用 AI 助手、智能预测与 AI 文书，把决策速度提升一个数量级。
        </p>
        <div class="login-features">
          <div v-for="f in features" :key="f.title" class="login-feature">
            <span class="i"><el-icon><component :is="f.icon" /></el-icon></span>
            <div>
              <div class="t">{{ f.title }}</div>
              <div class="d">{{ f.desc }}</div>
            </div>
          </div>
        </div>
      </div>

      <div class="login-foot">
        <span>© 2026 Leen ERP · v1.0.1</span>
        <span>商务合作：leen_wh@163.com</span>
      </div>
    </section>

    <section class="login-panel">
      <div class="login-card">
        <h2>登录工作台</h2>
        <p class="sub">使用企业账号进入你的经营驾驶舱；演示账号可一键填充。</p>

        <el-form label-position="top" @submit.prevent="submit">
          <el-form-item label="租户编码">
            <el-input v-model="form.tenant" placeholder="leen" size="large">
              <template #prefix><el-icon><OfficeBuilding /></el-icon></template>
            </el-input>
          </el-form-item>
          <el-form-item label="账号">
            <el-input v-model="form.username" placeholder="请输入账号" size="large" autocomplete="username">
              <template #prefix><el-icon><User /></el-icon></template>
            </el-input>
          </el-form-item>
          <el-form-item label="密码">
            <el-input
              v-model="form.password"
              type="password"
              show-password
              placeholder="请输入密码"
              size="large"
              autocomplete="current-password"
              @keyup.enter="submit"
            >
              <template #prefix><el-icon><Lock /></el-icon></template>
            </el-input>
          </el-form-item>
          <el-button type="primary" class="login-btn" :loading="loading" @click="submit">
            进入 Leen ERP
          </el-button>
        </el-form>

        <div class="demo-box">
          <div class="h">
            <span>演示账号（密码均为 Leen@2026）</span>
            <span class="chip soft-primary">点击填充</span>
          </div>
          <div class="demo-accounts">
            <div
              v-for="a in demoAccounts"
              :key="a.username"
              class="demo-account"
              :class="{ active: form.username === a.username }"
              @click="pick(a)"
            >
              <div class="r">{{ a.role }}</div>
              <div class="u">{{ a.username }} · {{ a.name }}</div>
            </div>
          </div>
        </div>

        <div class="login-tip">
          演示环境首次启动会自动生成 6 个月经营数据；切换不同角色登录，可体验权限矩阵下的差异化工作台。
        </div>
      </div>
    </section>
  </div>
</template>
