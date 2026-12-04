<template>
  <div :class="{ 'salary-workspace': isSalaryModule }">
  <ContentWrap>
    <header v-if="isSalaryModule" class="salary-heading">
      <h2>{{ workspaceTitle }}</h2>
      <p>旧约酒馆 · 按营业日查询与核对，报表试算不作为实际发薪凭证。</p>
    </header>
    <el-alert v-if="!isSalaryModule" title="实收按整单原价占比分摊后再筛选；历史成本缺失时毛利显示未知。薪酬按管理员确认工时与实际出品试算，不重算历史或覆盖已发工资。" type="info" :closable="false" class="mb-16px" />
    <el-form :model="form" inline :class="{ 'salary-filters': isSalaryModule }" @submit.prevent="load">
      <el-form-item label="营业日"><el-date-picker v-model="form.dates" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始营业日" end-placeholder="结束营业日" /></el-form-item>
      <template v-if="!isPayroll">
        <el-form-item label="品类ID"><el-input v-model="form.categoryId" clearable placeholder="按销售快照筛选" /></el-form-item>
        <el-form-item label="单品ID"><el-input-number v-model="form.productId" :min="1" :controls="false" /></el-form-item>
        <el-form-item label="桌台ID"><el-input-number v-model="form.tableId" :min="1" :controls="false" /></el-form-item>
        <el-form-item v-if="props.mode === 'server'" label="服务员工"><el-select v-model="form.serverId" filterable clearable placeholder="全部员工"><el-option v-for="employee in employees" :key="employee.id" :value="employee.id" :label="`${employee.nickname}（${employee.id}）`" /></el-select></el-form-item>
        <el-form-item v-else label="服务员ID"><el-input-number v-model="form.serverId" :min="1" :controls="false" /></el-form-item>
      </template>
      <el-form-item>
        <el-button type="primary" :loading="loading" @click="load">查询</el-button><el-button @click="reset">重置筛选</el-button>
        <el-button v-if="canExport && !isSalaryModule" type="success" :loading="exporting" :disabled="loading || changed || !!errorMessage || isPayroll && !payroll?.enabled" @click="exportCurrent">导出当前报表全部记录</el-button>
      </el-form-item>
    </el-form>
    <p v-if="!isSalaryModule" class="report-note">已自动关联本店；薪酬无月封顶，历史旧规则单独保留。空日期：周统计默认本周、月统计和薪酬默认本月，其他默认最近30个营业日。填写日期时使用完整选定区间，最多366天。</p>
    <p v-else class="report-note">空日期：周统计默认本周，月统计和薪酬默认本月，其他默认最近30个营业日；手动选择按完整区间查询，最多366天。</p>
    <el-alert v-if="changed && applied" title="条件已修改，请先查询；导出使用已查询的条件。" type="warning" :closable="false" />
    <el-alert v-if="errorMessage" :title="errorMessage" type="error" :closable="false" />
    <el-alert v-if="rosterWarning" :title="rosterWarning" type="warning" :closable="false" />
  </ContentWrap>
  <ContentWrap>
    <div :class="{ 'salary-toolbar': isSalaryModule }">
    <el-tabs v-model="active" @tab-change="load"><el-tab-pane v-for="tab in tabs" :key="tab.name" :name="tab.name" :label="tab.label" /></el-tabs>
    <el-button v-if="isSalaryModule && canExport" :loading="exporting" :disabled="!applied || loading || changed || !!errorMessage || isPayroll && !payroll?.enabled" @click="exportCurrent">导出当前报表全部记录</el-button>
    </div>
    <el-alert v-if="isSalaryModule && loading" title="正在读取报表，请稍候…" type="info" :closable="false" />
    <p v-if="sales || payroll" class="report-note">实际营业日区间：{{ (sales || payroll)?.startDate }} 至 {{ (sales || payroll)?.endDate }}<template v-if="sales">；当前门店分界 {{ sales.dayStart }}，按下单时间统计已结账堂食订单，非收款日统计。</template></p>
    <template v-if="sales && !isPayroll">
      <el-descriptions :column="3" border class="mb-16px">
        <el-descriptions-item label="匹配订单 / 份数">{{ sales.summary.orderCount }} / {{ sales.summary.quantity }}</el-descriptions-item>
        <el-descriptions-item label="分摊实收">{{ money(sales.summary.salesAmount) }}</el-descriptions-item>
        <el-descriptions-item label="参考销售毛利">{{ money(sales.summary.grossProfit) }}</el-descriptions-item>
        <el-descriptions-item label="计杯商品数量">{{ sales.summary.cupCount }}（非实际出品数）</el-descriptions-item>
        <el-descriptions-item label="成本缺失明细">{{ sales.summary.missingCostLines }}</el-descriptions-item>
        <el-descriptions-item label="单位待核对份数">{{ sales.summary.unknownUnitQuantity }}</el-descriptions-item>
      </el-descriptions>
      <el-alert v-if="sales.summary.unallocatedLines" :title="`${sales.summary.unallocatedLines} 条明细实收无法分摊，已知可分摊金额 ${money(sales.summary.knownSalesAmount)}；请核对原始数据。`" type="warning" :closable="false" />
      <el-alert v-if="sales.excludedUnknownCategoryLines" :title="`${sales.excludedUnknownCategoryLines} 条历史明细缺少品类快照，无法归属当前品类筛选；不能据此认定历史零销量。`" type="warning" :closable="false" />
      <p class="report-note">成本仅含当前有效销售/赠饮明细的原料成本，不包含租金、人工、报废或换酒损耗；缺少快照的旧明细不使用当前商品成本补算。</p>
      <p v-if="active === 'server'" class="report-note">引导订单按订单所属服务员，绑定次数按实际绑定操作人；仅计本区间匹配订单中的 BIND_MEMBER 事件，不把消费会员去重数当作新增绑定数，未配置提成比例则不计算提成金额。员工页面按启用名录补充零业绩行；导出保留服务端实际业务记录，不含名录补充行。</p>
      <p v-if="active === 'product'" class="report-note">在售零销量商品按当前商品目录补零；已有销量按销售快照分类，历史品类缺失时需核对。</p>
      <el-radio-group v-if="active === 'product'" v-model="productOrder" class="mb-16px"><el-radio-button label="hot">销量降序</el-radio-button><el-radio-button label="slow">销量升序（含在售零销量）</el-radio-button></el-radio-group>
      <el-table v-if="active === 'detail' || active === 'month'" :data="sales.lines" v-loading="loading">
        <el-table-column prop="orderNo" label="业务订单号" min-width="190" />
        <el-table-column prop="createTime" label="下单时间" width="180" :formatter="dateFormatter" />
        <el-table-column prop="title" label="商品" min-width="140" /><el-table-column prop="spec" label="规格" min-width="120" />
        <el-table-column prop="quantity" label="份数" width="80" /><el-table-column prop="unitName" label="单位快照" width="100" />
        <el-table-column label="分摊实收" width="130"><template #default="{ row }">{{ money(row.salesAmount) }}</template></el-table-column>
        <el-table-column label="成本" width="130"><template #default="{ row }">{{ money(row.costAmount) }}</template></el-table-column>
        <el-table-column label="参考毛利" width="130"><template #default="{ row }">{{ money(row.grossProfit) }}</template></el-table-column>
        <el-table-column prop="amountSource" label="金额来源" min-width="180" /><el-table-column prop="dataNote" label="数据说明" min-width="220" />
      </el-table>
      <el-table v-else :data="groups" v-loading="loading" row-key="id">
        <el-table-column prop="id" label="对象ID" width="100" /><el-table-column prop="name" label="名称" min-width="140" />
        <el-table-column prop="summary.orderCount" label="匹配订单数" width="110" />
        <el-table-column prop="summary.quantity" label="份数" width="90" sortable />
        <el-table-column v-if="active === 'week'" label="前7日对应区间份数" width="160"><template #default="{ row }">{{ previousQuantity(row.id) }}</template></el-table-column>
        <el-table-column v-if="active === 'week'" label="同比较区间变化" width="150"><template #default="{ row }">{{ previousQuantity(row.id) ? `${((row.summary.quantity / previousQuantity(row.id) - 1) * 100).toFixed(2)}%` : '无可比基数' }}</template></el-table-column>
        <el-table-column label="分摊实收" width="140"><template #default="{ row }">{{ money(row.summary.salesAmount) }}</template></el-table-column>
        <el-table-column label="参考毛利" width="140"><template #default="{ row }">{{ money(row.summary.grossProfit) }}</template></el-table-column>
        <el-table-column prop="summary.cupCount" label="计杯商品数量" width="130" />
        <el-table-column v-if="active === 'table'" label="匹配订单均额" width="140"><template #default="{ row }">{{ money(row.averageAmount) }}</template></el-table-column>
        <el-table-column v-if="active === 'table'" prop="peakHour" label="下单高峰小时" width="130" />
        <el-table-column v-if="active === 'server'" prop="customerCount" label="消费会员数（去重）" width="170" />
        <el-table-column v-if="active === 'server'" prop="bindingEventCount" label="实际绑定操作次数" width="170" />
        <el-table-column prop="summary.missingCostLines" label="成本缺失明细" width="130" />
      </el-table>
    </template>
    <template v-if="payroll && isPayroll">
      <el-alert v-if="!payroll.enabled" title="新版工资尚未启用；请由有出勤管理权限的管理员启用，历史不自动重算。" type="warning" :closable="false" />
      <p v-else class="report-note">新版生效时间：{{ payroll.effectiveFrom }}，仅计此后新事实。未配置或未确认的工时不当作零工资。</p>
      <el-alert v-if="payroll.legacyQuantity" type="warning" :closable="false" :title="`旧分界出品事件 ${payroll.legacyQuantity} 份，须人工核对，不自动改归属或计入新版奖金。`" class="mb-16px" />
      <details v-if="isSalaryModule" class="salary-rules"><summary>计算口径与日期说明</summary><p>空日期默认本月；选定日期后按完整区间统计，最多366天。历史旧规则单独保留。</p><p>统一06:00营业日。基础工资=管理员确认的实际工时×实际上班时有效时薪快照；零杯照常计工时工资。30/60/100杯取最高档100/200/300元，不叠加，无月封顶。实际出品后退菜或取消保留劳动记录；工时待核对时合计显示未知。</p></details>
      <p v-else class="report-note">统一06:00营业日。基础工资=管理员确认的实际工时×实际上班时有效时薪快照；零杯照常计工时工资。30/60/100杯取最高档100/200/300元，不叠加，无月封顶。已实际出品后退菜/取消保留劳动记录；工时待核对时合计显示未知。</p>
      <div v-if="isSalaryModule && payroll.enabled" class="salary-metrics">
        <div><span>当前{{ active === 'daily' ? '每日' : '月度' }}记录</span><strong>{{ (active === 'daily' ? payroll.daily : payroll.monthly).length }}</strong></div>
        <div><span>缺少单位出品（已计杯）</span><strong>{{ payroll.unknownUnitQuantity }}</strong></div>
        <div><span>旧分界出品（份）</span><strong>{{ payroll.legacyQuantity }}</strong></div>
      </div>
      <el-table :data="active === 'daily' ? payroll.daily : payroll.monthly" v-loading="loading" empty-text="当前区间暂无薪酬记录">
        <el-table-column prop="month" label="营业月" width="110" /><el-table-column v-if="active === 'daily'" prop="statDate" label="营业日" width="110" />
        <el-table-column prop="makerId" label="主调ID" width="95" /><el-table-column prop="workDays" label="确认出勤晚数" width="125" /><el-table-column prop="cupCount" label="实际完成杯数" width="125" />
        <el-table-column prop="workedHours" label="确认工时（小时）" width="155" />
        <el-table-column label="工时工资" align="right" width="130"><template #default="{ row }">{{ money(row.baseAmount) }}</template></el-table-column><el-table-column label="奖金试算" align="right" width="130"><template #default="{ row }">{{ money(row.tierAmount) }}</template></el-table-column><el-table-column label="合计（无封顶）" align="right" width="150"><template #default="{ row }">{{ money(row.totalAmount) }}</template></el-table-column>
        <el-table-column prop="pendingRecords" label="待确认记录" width="120" /><el-table-column prop="missingAttendanceDays" label="工时待核对晚数" width="145" />
      </el-table>
      <WorkAttendancePanel v-if="permits('salary:attendance:manage') && applied && !changed && payroll.shopId" :key="JSON.stringify(applied) + payroll.enabled" :shop-id="payroll.shopId" :query="applied.query" :enabled="payroll.enabled" :effective-from="payroll.effectiveFrom" @updated="load" />
    </template>
  </ContentWrap>
  </div>
</template>
<script setup lang="ts">
import * as Api from '@/api/mall/order/reporting'
import * as WorkApi from '@/api/mall/order/workPayroll'
import WorkAttendancePanel from './WorkAttendancePanel.vue'
import { resolveReportShop } from '@/views/mall/salary/reportShop'
import '@/views/mall/salary/salary-workspace.scss'
import { dateFormatter } from '@/utils/formatTime'
import download from '@/utils/download'
import { useUserStore } from '@/store/modules/user'
import { getSimpleUserList, type UserVO } from '@/api/system/user'
import { serviceRoster } from '@/views/mall/salary/employeeRoster'

const props = withDefaults(defineProps<{ mode?: 'all' | 'daily' | 'server' | 'export' }>(), { mode: 'all' })
const isSalaryModule = computed(() => props.mode !== 'all')
const workspaceTitle = computed(() => props.mode === 'daily' ? '调酒师薪酬' : props.mode === 'server' ? '本单服务与绑定操作' : '报表查询与导出')
type View = 'week' | 'month' | 'product' | 'table' | 'server' | 'salary' | 'daily' | 'detail'
const user = useUserStore()
const permits = (permission: string) => user.getPermissions.includes('*:*:*') || user.getPermissions.includes(permission)
const allTabs: { name: View; label: string }[] = [{ name: 'week', label: '周销量' }, { name: 'month', label: '月销量' }, { name: 'product', label: '单品统计' }, { name: 'table', label: '桌台统计' }, { name: 'server', label: '服务员引导订单' }, { name: 'salary', label: '主调月试算' }, { name: 'daily', label: '主调每日薪酬' }, { name: 'detail', label: '经营明细' }]
const tabs = computed(() => allTabs.filter(tab => props.mode === 'daily' ? ['salary', 'daily'].includes(tab.name) : props.mode === 'server' ? tab.name === 'server' : true).filter(tab => permits(['salary', 'daily'].includes(tab.name) ? 'salary:report:query' : 'order:analysis:query')))
const active = ref<View>(props.mode === 'daily' ? 'daily' : props.mode === 'server' ? 'server' : props.mode === 'export' ? 'detail' : 'week')
const isPayroll = computed(() => active.value === 'salary' || active.value === 'daily')
const canExport = computed(() => permits(isPayroll.value ? 'salary:report:export' : 'order:analysis:export'))
const form = reactive({ shopId: undefined as number | undefined, dates: undefined as [string, string] | undefined, categoryId: '', productId: undefined as number | undefined, tableId: undefined as number | undefined, serverId: undefined as number | undefined })
const loading = ref(false), exporting = ref(false), errorMessage = ref('')
const sales = ref<Api.SalesReport>(), payroll = ref<WorkApi.PayrollReport>()
const employees = ref<UserVO[]>([]), rosterWarning = ref('')
const productOrder = ref('hot')
const applied = ref<{ query: Api.ReportQuery; view: View }>()
const query = (): Api.ReportQuery => ({ shopId: form.shopId || undefined, startDate: form.dates?.[0], endDate: form.dates?.[1], period: active.value === 'week' ? 'week' : active.value === 'month' || isPayroll.value ? 'month' : 'range', ...(!isPayroll.value ? { categoryId: form.categoryId.trim() || undefined, productId: form.productId || undefined, tableId: form.tableId || undefined, serverId: form.serverId || undefined } : {}) })
const changed = computed(() => JSON.stringify(applied.value) !== JSON.stringify({ query: query(), view: active.value }))
const groups = computed(() => !sales.value ? [] : active.value === 'table' ? sales.value.tables : active.value === 'server' ? props.mode === 'server' ? serviceRoster(employees.value, sales.value.servers).filter(row => !applied.value?.query.serverId || row.id === applied.value.query.serverId) : sales.value.servers : active.value === 'product' && productOrder.value === 'slow' ? [...sales.value.products].sort((a, b) => a.summary.quantity - b.summary.quantity || a.id - b.id) : sales.value.products)
const previousQuantity = (id: number) => sales.value?.previousProducts.find(group => group.id === id)?.summary.quantity || 0
const money = (value: number | null | undefined) => value == null ? '未知' : `¥ ${Number(value).toFixed(2)}`
let generation = 0, disposed = false
const load = async () => {
  const request = ++generation, salary = isPayroll.value
  loading.value = true; errorMessage.value = ''; sales.value = undefined; payroll.value = undefined; applied.value = undefined; employees.value = []; rosterWarning.value = ''
  try {
    if (!form.shopId) {
      const scope = await resolveReportShop()
      if (request !== generation || disposed) return
      if (scope.error) { errorMessage.value = scope.error; return }
      form.shopId = scope.shopId
    }
    const selected = { query: query(), view: active.value }
    if (salary) { const data = await WorkApi.getPayrollReport(selected.query); if (request !== generation || disposed) return; payroll.value = data }
    else {
      const [reportResult, employeeResult] = await Promise.allSettled([Api.getSalesReport(selected.query), props.mode === 'server' ? getSimpleUserList() : Promise.resolve([])])
      if (request !== generation || disposed) return
      if (employeeResult.status === 'fulfilled') employees.value = employeeResult.value
      else rosterWarning.value = '员工名录读取失败，仅显示已有服务业绩，请刷新重试。'
      if (reportResult.status === 'rejected') throw reportResult.reason
      sales.value = reportResult.value
    }
    applied.value = selected
  } catch { if (request === generation && !disposed) errorMessage.value = '报表读取失败，请检查门店、日期和权限后重新查询。' }
  finally { if (request === generation) loading.value = false }
}
const reset = () => { Object.assign(form, { dates: undefined, categoryId: '', productId: undefined, tableId: undefined, serverId: undefined }); return load() }
const exportCurrent = async () => {
  if (!applied.value || changed.value || loading.value || exporting.value || !canExport.value || isPayroll.value && !payroll.value?.enabled) return
  const selected = applied.value
  exporting.value = true
  try {
    const data = selected.view === 'salary' || selected.view === 'daily'
      ? await WorkApi.exportPayrollReport({ ...selected.query, view: selected.view === 'daily' ? 'daily' : 'monthly' })
      : await Api.exportSalesReport({ ...selected.query, view: selected.view === 'table' ? 'table' : selected.view === 'server' ? 'server' : ['week', 'product'].includes(selected.view) ? 'product' : 'detail' })
    if (!disposed) download.excel(data, `${selected.view === 'salary' || selected.view === 'daily' ? '主调薪酬试算' : '经营统计'}.xlsx`)
  } catch { if (!disposed) useMessage().error('导出失败，请重试') }
  finally { exporting.value = false }
}
onMounted(() => { if (!tabs.value.some(tab => tab.name === active.value) && tabs.value[0]) active.value = tabs.value[0].name; if (tabs.value.length) load(); else errorMessage.value = '当前账号没有报表查询权限。' })
onBeforeUnmount(() => { disposed = true; generation++ })
</script>
<style scoped>
.report-note { color: var(--el-text-color-secondary); font-size: 12px; line-height: 1.8; }
</style>
