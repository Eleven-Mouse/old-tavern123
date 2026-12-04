<template>
  <ContentWrap class="salary-workspace">
    <header class="salary-heading"><h2>客户业绩</h2><p>首次绑定后永久归属；后续营业日的有效消费计个人复购。</p></header>
    <el-form :model="form" inline class="salary-filters" @submit.prevent="load">
      <el-form-item label="营业日"><el-date-picker v-model="form.dates" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始" end-placeholder="结束" /></el-form-item>
      <el-form-item label="归属员工"><el-select v-model="form.employeeId" clearable filterable placeholder="全部员工"><el-option v-for="employee in employeeOptions" :key="employee.employeeId" :value="employee.employeeId" :label="employee.employeeName" /></el-select></el-form-item>
      <el-form-item><el-button type="primary" :loading="loading" @click="load">查询</el-button><el-button :disabled="loading" @click="reset">重置筛选</el-button></el-form-item>
    </el-form>
    <div class="salary-toolbar"><el-radio-group v-model="view"><el-radio-button label="summary">员工汇总</el-radio-button><el-radio-button label="detail">有效消费明细</el-radio-button></el-radio-group><el-button v-if="canExport" :loading="exporting" :disabled="!applied || changed || loading || !!error" @click="exportCurrent">{{ view === 'summary' ? '导出消费业绩汇总' : '导出有效消费明细' }}</el-button></div>
    <details class="salary-rules"><summary>查看归属与复购统计口径</summary><p class="note">统一06:00营业日，按原始下单时间归属，已支付、已结账且实收大于0才计消费和复购。零元单不计，金额缺失待核对不计人数/订单数。后续营业日消费计个人复购，同一营业日重复消费不算跨日复购。取消、非零退款状态和删除订单不纳入，未提供退款流水净额核算。</p></details>
    <p v-if="data" class="note">实际区间：{{ data.startDate }} 至 {{ data.endDate }}。新客数按本店首次绑定计，消费业绩按本店订单计；分桌继承原下单营业日，订单数包含分桌订单。金额是消费业绩，不是提成或实际发薪。</p>
    <el-alert v-if="changed && applied" title="筛选已修改，请先查询，导出使用已查询条件。" type="warning" :closable="false" />
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-alert v-if="rosterWarning" :title="rosterWarning" type="warning" :closable="false" />
    <p class="note">复购金额已包含在归属消费金额中，不重复相加。消费提成比例未定，暂不计算提成。导出仅含实际业务记录。</p>
    <el-alert v-if="loading" title="正在读取归属业绩，请稍候…" type="info" :closable="false" />
    <el-table v-if="view === 'summary'" :data="employeeRows" v-loading="loading" empty-text="暂无员工或归属业绩记录" row-key="employeeId">
      <el-table-column label="归属员工" min-width="160"><template #default="{ row }">{{ row.employeeName }}<small class="employee-reference">{{ row.hasPerformance || memberPerformance.some(item => item.employeeId === row.employeeId) ? '有业绩记录' : '暂无业绩' }}</small></template></el-table-column><el-table-column prop="newClients" label="新绑定客户" width="130" />
      <el-table-column label="归属消费金额" align="right" width="150"><template #default="{ row }">{{ money(row.amount) }}</template></el-table-column>
      <el-table-column prop="repeatMembers" label="复购人数" width="180" />
      <el-table-column label="复购金额" align="right" width="150"><template #default="{ row }">{{ money(row.repeatAmount) }}</template></el-table-column>
      <el-table-column label="操作" width="120"><template #default="{ row }"><el-button link type="primary" :disabled="loading || changed" @click="showEmployee(row.employeeId)">查看客户消费</el-button></template></el-table-column>
    </el-table>
    <h3>会员办理业绩</h3>
    <p class="note">按办理及退款确认营业日统计，退款显示负数；会员办理业绩不计入消费金额或工资。</p>
    <el-table :data="memberPerformance" v-loading="loading" empty-text="当前区间暂无会员办理业绩">
      <el-table-column label="归属员工" min-width="140"><template #default="{ row }">{{ row.employeeName || employeeName(row.employeeId) }}</template></el-table-column>
      <el-table-column prop="memberId" label="会员编号" width="120" />
      <el-table-column prop="businessDate" label="本次营业日" width="150" />
      <el-table-column prop="sourceDate" label="原办理营业日" width="150" />
      <el-table-column prop="sourceOperationId" label="原办理编号" width="130" />
      <el-table-column label="办理／退款金额" align="right" width="160"><template #default="{ row }">{{ money(row.amount) }}</template></el-table-column>
    </el-table>
    <p v-if="applied && !error && !loading" class="note">本区间会员办理净业绩：{{ money(memberTotal) }}</p>
    <el-table v-if="view === 'detail'" :data="data?.lines || []" v-loading="loading" empty-text="当前区间暂无归属消费记录">
      <el-table-column prop="orderNo" label="业务订单号" min-width="190" /><el-table-column prop="memberReference" label="顾客代号" width="120" />
      <el-table-column label="归属员工" min-width="140"><template #default="{ row }">{{ employeeName(row.employeeId) }}</template></el-table-column><el-table-column label="本单服务员工" min-width="145"><template #default="{ row }">{{ employeeName(row.actualServerId) }}</template></el-table-column>
      <el-table-column prop="businessDate" label="原始下单营业日" width="150" /><el-table-column prop="boundDate" label="首次绑定营业日" width="150" />
      <el-table-column label="有效消费金额" align="right" width="145"><template #default="{ row }">{{ money(row.amount) }}</template></el-table-column>
      <el-table-column label="个人跨日复购" width="140"><template #default="{ row }">{{ row.amount == null ? '待核对' : row.repeatPurchase ? '是' : '否' }}</template></el-table-column><el-table-column prop="amountSource" label="金额来源" min-width="180" />
    </el-table>
  </ContentWrap>
</template>
<script setup lang="ts">
import * as Api from '@/api/mall/order/customerAttribution'
import { resolveReportShop } from '../reportShop'
import '../salary-workspace.scss'
import { useUserStore } from '@/store/modules/user'
import download from '@/utils/download'
import { getSimpleUserList, type UserVO } from '@/api/system/user'
import { performanceRoster } from '../employeeRoster'
const user = useUserStore()
const canExport = computed(() => user.getPermissions.includes('*:*:*') || user.getPermissions.includes('customer:attribution:export'))
const now = new Date()
if (now.getHours() < 6) now.setDate(now.getDate() - 1)
const currentMonth = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
const defaultDates = (): [string, string] => [`${currentMonth}-01`, `${currentMonth}-${new Date(now.getFullYear(), now.getMonth() + 1, 0).getDate()}`]
const form = reactive({ shopId: undefined as number | undefined, employeeId: undefined as number | undefined, dates: defaultDates() as [string, string] | undefined })
const data = ref<Api.AttributionReport>(), applied = ref<Api.AttributionQuery>()
const memberPerformance = ref<Api.MemberPerformance[]>([])
const memberTotal = computed(() => memberPerformance.value.reduce((sum, row) => sum + Math.round(Number(row.amount) * 100), 0) / 100)
const employees = ref<UserVO[]>([]), rosterWarning = ref('')
const employeeOptions = computed(() => performanceRoster(employees.value, data.value?.employees || []))
const employeeRows = computed(() => !data.value ? [] : employeeOptions.value.filter(row => !applied.value?.employeeId || row.employeeId === applied.value.employeeId))
const employeeName = (id?: number) => id == null ? '未记录服务员工' : employeeOptions.value.find(row => row.employeeId === id)?.employeeName || `员工${id}`
const loading = ref(false), exporting = ref(false), error = ref(''), view = ref<'summary' | 'detail'>('summary')
const query = (): Api.AttributionQuery => ({ shopId: form.shopId || undefined, employeeId: form.employeeId || undefined, startDate: form.dates?.[0], endDate: form.dates?.[1], period: 'range' })
const changed = computed(() => JSON.stringify(query()) !== JSON.stringify(applied.value))
const money = (value: number | null) => value == null ? '未知' : `¥ ${Number(value).toFixed(2)}`
let generation = 0, disposed = false
const load = async () => {
  const request = ++generation
  loading.value = true; data.value = undefined; applied.value = undefined; error.value = ''; employees.value = []; rosterWarning.value = ''; memberPerformance.value = []
  try {
    if (!form.shopId) {
      const scope = await resolveReportShop()
      if (disposed || request !== generation) return
      if (scope.error) { error.value = scope.error; return }
      form.shopId = scope.shopId
    }
    const selected = query()
    const [reportResult, employeeResult, memberResult] = await Promise.allSettled([Api.getAttributionReport(selected), getSimpleUserList(), Api.getMemberPerformance(selected)])
    if (disposed || request !== generation) return
    if (employeeResult.status === 'fulfilled') employees.value = employeeResult.value
    else rosterWarning.value = '员工名录读取失败，仅显示已有业绩记录及员工编号，请刷新重试。'
    if (reportResult.status === 'rejected') throw reportResult.reason
    if (memberResult.status === 'rejected') throw memberResult.reason
    memberPerformance.value = memberResult.value
    data.value = reportResult.value; applied.value = selected }
  catch { if (!disposed && request === generation) error.value = '归属业绩读取失败，请核对门店、日期及权限后重试。' }
  finally { if (request === generation) loading.value = false }
}
const reset = () => { Object.assign(form, { employeeId: undefined, dates: defaultDates() }); view.value = 'summary'; return load() }
const showEmployee = (id: number) => { form.employeeId = id; view.value = 'detail'; return load() }
const exportCurrent = async () => {
  if (!applied.value || changed.value || !canExport.value || loading.value || exporting.value) return
  const selected = { ...applied.value, view: view.value }
  exporting.value = true
  try { const file = await Api.exportAttributionReport(selected); if (!disposed) download.excel(file, `个人归属${selected.view === 'summary' ? '汇总' : '明细'}.xlsx`) }
  catch { if (!disposed) useMessage().error('导出失败，请重试') }
  finally { exporting.value = false }
}
onMounted(() => { if (user.getPermissions.includes('*:*:*') || user.getPermissions.includes('customer:attribution:query')) load(); else error.value = '当前账号无归属业绩查询权限' })
onBeforeUnmount(() => { disposed = true; generation++ })
</script>
<style scoped>
.note { color: var(--el-text-color-secondary); font-size: 12px; line-height: 1.8; }
.employee-reference { display: block; margin-top: 4px; color: var(--el-text-color-secondary); font-size: 12px; }
</style>
