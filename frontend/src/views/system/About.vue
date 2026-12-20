<script setup lang="ts">
import BrandMark from '@/components/BrandMark.vue'

const contactEmail = 'leen_wh@163.com'
const repoUrl = 'https://github.com/LiGWen/leen_erp'

const features = [
  { icon: 'Connection', bg: '#eef2ff', color: '#4f46e5', title: '全业务闭环', desc: '客户 → 销售订单 → 库存预占 → 发货 → 应收 → 回款；供应商 → 采购 → 入库 → 应付 → 付款；BOM → 工单 → 领料 → 完工 → 成本。单据状态机驱动，环环相扣。' },
  { icon: 'Coin', bg: '#ecfdf5', color: '#0e9f6e', title: '业财一体复式记账', desc: '每笔业务自动生成借贷平衡的会计凭证，科目余额、账龄、现金流实时汇总；无需二次录入，账实始终一致。' },
  { icon: 'MagicStick', bg: '#f5f3ff', color: '#7c3aed', title: 'AI 原生经营副驾', desc: 'AI 洞察、自然语言问数、销售预测、智能补货、AI 文书生成，全部基于真实业务数据；未配置大模型密钥也能离线使用本地引擎。' },
  { icon: 'Lock', bg: '#fff7ed', color: '#d97706', title: '多租户与权限矩阵', desc: '行级租户隔离、7 类预置角色、15 项权限码，前后端一致鉴权；关键操作全量审计留痕，满足企业内控要求。' },
  { icon: 'SetUp', bg: '#ecfeff', color: '#0891b2', title: '模块化单体架构', desc: '按业务域划分包结构，模块边界清晰、可独立演进；优先模块化单体降低复杂度，业务增长后可按域平滑拆分微服务。' },
  { icon: 'Box', bg: '#fef2f2', color: '#e11d48', title: '开箱即用的演示数据', desc: '首次启动自动生成 7 个账号、6 个月经营数据、19 张销售单、7 张采购单、6 张工单与对应凭证，五分钟即可完整演示。' }
]

const versions = [
  {
    version: 'v1.0.1',
    date: '2026-12-20',
    tag: '体验修订',
    current: true,
    notes: [
      '全部 15 个列表页接入统一分页：页码跳转、每页条数切换、筛选后自动回到第 1 页',
      '统计卡与合计金额始终按完整筛选结果计算，不受翻页影响；移动端分页条自适应不溢出'
    ]
  },
  {
    version: 'v1.0.0',
    date: '2026-12-20',
    tag: '正式版',
    current: false,
    notes: [
      '全业务模块：销售、采购、库存、生产、财务、基础资料、系统管理、经营驾驶舱',
      'AI 智能中枢：AI 助手（SSE 流式对话）、经营洞察、销售预测、智能补货、AI 文书',
      '多租户、RBAC 权限矩阵、审计日志、单据编号、复式记账凭证',
      'Vue 3 + Element Plus 设计系统前端，30+ 业务页面与图表',
      '内置 6 个月演示数据与全部产品 / 安装 / 使用 / 扩展文档'
    ]
  },
  {
    version: 'v0.9.0',
    date: '2026-11-28',
    tag: '候选版',
    current: false,
    notes: [
      '完成 AI 洞察引擎、线性回归销售预测与智能补货模型',
      '新增 AI 文书（催款函、客户跟进、采购催货、订单摘要）与多语气模板',
      '完善库存移动加权平均成本、盘点调整与调拨业务'
    ]
  },
  {
    version: 'v0.5.0',
    date: '2026-11-10',
    tag: '里程碑版',
    current: false,
    notes: [
      '打通销售 — 库存 — 财务与采购 — 库存 — 财务两条核心业务闭环',
      '上线复式记账凭证、应收应付、收款付款与账龄分析',
      '新增生产 BOM 与工单（下达、开工、分批完工）'
    ]
  },
  {
    version: 'v0.1.0',
    date: '2026-10-22',
    tag: '初始版本',
    current: false,
    notes: [
      '搭建 Spring Boot 3 模块化单体脚手架与 Vue 3 前端工程',
      '实现多租户基类、统一响应体、JWT 认证与 RBAC 权限模型',
      '完成基础资料（客户、供应商、商品、仓库）管理'
    ]
  }
]

const modules = [
  { name: '经营驾驶舱', desc: '营收、毛利、库存、应收、现金流、排行榜、漏斗与 AI 洞察' },
  { name: 'AI 智能中枢', desc: 'AI 助手、智能预测、智能补货、AI 文书' },
  { name: '销售管理', desc: '销售订单、审核、库存预占、发货确认收入' },
  { name: '采购管理', desc: '采购订单、审核、到货入库确认应付' },
  { name: '库存管理', desc: '库存余额、流水、盘点调整、调拨、低库存预警' },
  { name: '生产制造', desc: 'BOM 物料清单、生产工单、领料、分批完工' },
  { name: '财务管理', desc: '应收、应付、收付款、总账凭证、科目余额、账龄、现金流' },
  { name: '基础资料', desc: '客户、供应商、商品、仓库主数据' },
  { name: '系统与扩展', desc: '用户角色、权限矩阵、操作审计、开放 API' }
]
</script>

<template>
  <div>
    <div class="about-hero">
      <div class="flex gap-12" style="align-items: center">
        <BrandMark :size="44" />
        <div>
          <div style="font-weight: 800; font-size: 17px; letter-spacing: 0.02em">Leen ERP</div>
          <div style="font-size: 11px; color: #a5b4fc; letter-spacing: 0.14em">AI NATIVE ENTERPRISE SUITE</div>
        </div>
      </div>
      <h1>精巧、现代、AI 原生的<br />企业资源计划脚手架</h1>
      <p>
        Leen ERP 是一套面向成长型企业的全业务 ERP 脚手架：模块化单体架构、多租户隔离、业财一体复式记账，
        并把 AI 助手、经营洞察、智能预测、智能补货与 AI 文书深度嵌入业务流程，让每一家企业都能以极低门槛拥有自己的智能经营中枢。
      </p>
      <div class="flex gap-12" style="flex-wrap: wrap">
        <a class="hero-btn solid" :href="repoUrl" target="_blank" rel="noopener" style="text-decoration: none">
          <el-icon><Link /></el-icon> GitHub 仓库
        </a>
        <a class="hero-btn" :href="`mailto:${contactEmail}`" style="text-decoration: none">
          <el-icon><Message /></el-icon> 商务合作：{{ contactEmail }}
        </a>
      </div>
    </div>

    <div class="feature-grid mb-16">
      <div v-for="f in features" :key="f.title" class="feature-card">
        <span class="fi" :style="{ background: f.bg, color: f.color }"><el-icon><component :is="f.icon" /></el-icon></span>
        <h4>{{ f.title }}</h4>
        <p>{{ f.desc }}</p>
      </div>
    </div>

    <div class="grid-12">
      <div class="col-7">
        <div class="app-card mb-16">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#4f46e5"><Histogram /></el-icon> 版本历程</div>
              <div class="card-sub">每一个版本都有清晰的定位与变更说明，详细文档见仓库 docs/versions 目录</div>
            </div>
            <span class="chip soft-success">当前 v1.0.1</span>
          </div>
          <div class="version-list">
            <div v-for="v in versions" :key="v.version" class="version-item" :class="{ current: v.current }">
              <div class="vh">
                <span class="vn">{{ v.version }}</span>
                <span class="pill" :class="v.current ? 'success' : 'neutral'">{{ v.tag }}</span>
                <span class="vd">{{ v.date }}</span>
              </div>
              <ul>
                <li v-for="note in v.notes" :key="note">{{ note }}</li>
              </ul>
            </div>
          </div>
        </div>

        <div class="app-card">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#0891b2"><Grid /></el-icon> 功能模块全景</div>
              <div class="card-sub">九大业务域、30+ 页面，覆盖企业核心经营流程</div>
            </div>
          </div>
          <div class="grid-2" style="gap: 10px 18px">
            <div v-for="(m, i) in modules" :key="m.name" class="flex gap-12" style="align-items: flex-start; padding: 6px 0">
              <span class="rank-no" :class="{ top: i < 3 }">{{ String(i + 1).padStart(2, '0') }}</span>
              <div>
                <div class="strong" style="font-size: 13.5px">{{ m.name }}</div>
                <div class="faint" style="font-size: 12px; margin-top: 2px; line-height: 1.55">{{ m.desc }}</div>
              </div>
            </div>
          </div>
        </div>
      </div>

      <div class="col-5">
        <div class="app-card mb-16">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#7c3aed"><Cpu /></el-icon> 技术架构</div>
              <div class="card-sub">成熟、主流、易招聘、易扩展的技术选型</div>
            </div>
          </div>
          <div class="two-col-form" style="gap: 12px 16px">
            <div class="mini-stat">
              <div class="l">后端</div>
              <div class="v" style="font-size: 14px; margin-top: 6px">Java 21 · Spring Boot 3.3</div>
              <div class="s" style="margin-top: 4px; line-height: 1.6">Spring Security + JWT · Spring Data JPA · 虚拟线程 · H2 / MySQL / PostgreSQL</div>
            </div>
            <div class="mini-stat">
              <div class="l">前端</div>
              <div class="v" style="font-size: 14px; margin-top: 6px">Vue 3.5 · TypeScript · Vite 6</div>
              <div class="s" style="margin-top: 4px; line-height: 1.6">Element Plus · Pinia · Vue Router · ECharts · SSE 流式渲染</div>
            </div>
            <div class="mini-stat">
              <div class="l">AI 引擎</div>
              <div class="v" style="font-size: 14px; margin-top: 6px">OpenAI 兼容协议</div>
              <div class="s" style="margin-top: 4px; line-height: 1.6">DeepSeek / 通义 / OpenAI 等一键切换；未配置密钥自动降级本地规则引擎</div>
            </div>
            <div class="mini-stat">
              <div class="l">交付与扩展</div>
              <div class="v" style="font-size: 14px; margin-top: 6px">单 JAR 启动 · 开放 API</div>
              <div class="s" style="margin-top: 4px; line-height: 1.6">OpenAPI 文档（/swagger-ui）· 事件与审计 · 模块化包结构</div>
            </div>
          </div>
        </div>

        <div class="app-card mb-16">
          <div class="card-head">
            <div>
              <div class="card-title"><el-icon color="#0e9f6e"><Document /></el-icon> 文档与资源</div>
              <div class="card-sub">仓库 docs 目录提供完整交付文档</div>
            </div>
          </div>
          <div style="display: flex; flex-direction: column; gap: 9px; font-size: 13px">
            <div class="flex gap-8"><span class="chip soft-primary">README.md</span><span class="muted">项目总览与快速开始</span></div>
            <div class="flex gap-8"><span class="chip soft-primary">docs/PRODUCT.md</span><span class="muted">产品介绍与价值主张</span></div>
            <div class="flex gap-8"><span class="chip soft-primary">docs/INSTALL.md</span><span class="muted">安装部署说明（本地 / Docker / 生产库）</span></div>
            <div class="flex gap-8"><span class="chip soft-primary">docs/USAGE.md</span><span class="muted">使用说明与典型业务剧本</span></div>
            <div class="flex gap-8"><span class="chip soft-primary">docs/EXTEND.md</span><span class="muted">扩展开发指南与架构约定</span></div>
            <div class="flex gap-8"><span class="chip soft-primary">docs/versions/</span><span class="muted">各版本发布说明</span></div>
            <div class="flex gap-8"><span class="chip soft-primary">docs/video/</span><span class="muted">产品宣传视频与分镜脚本</span></div>
          </div>
        </div>

        <div class="contact-card">
          <span class="ci"><el-icon><Message /></el-icon></span>
          <div class="grow">
            <div class="cl">商务合作 · 私有化部署 · 二次开发 · 培训交付</div>
            <div class="ce">{{ contactEmail }}</div>
          </div>
          <el-button type="primary" tag="a" :href="`mailto:${contactEmail}`">
            <el-icon><Promotion /></el-icon> 发送邮件
          </el-button>
        </div>

        <div class="faint" style="font-size: 11.5px; line-height: 1.7; margin-top: 14px; padding: 0 4px">
          © 2026 Leen ERP · v1.0.1 · 本系统为通用企业资源计划脚手架，演示数据均为虚构，仅用于产品展示与功能体验。
        </div>
      </div>
    </div>
  </div>
</template>
