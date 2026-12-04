<template>
  <ContentWrap class="salary-workspace">
    <header class="salary-heading"><h2>导出报表</h2><p>选择报表和时间，导出实际业务记录。</p></header>
    <el-radio-group v-model="kind" class="mb-20px" :disabled="busy" @change="resetDates">
      <el-radio-button label="salary">主调工资与出杯</el-radio-button>
      <el-radio-button label="performance">员工业绩与奖励</el-radio-button>
      <el-radio-button label="week">每周单品销量</el-radio-button>
    </el-radio-group>
    <el-form inline @submit.prevent>
      <el-form-item v-if="kind === 'salary'" label="营业月"><el-date-picker v-model="month" type="month" value-format="YYYY-MM" :clearable="false" :disabled="busy" /></el-form-item>
      <el-form-item v-else label="营业日"><el-date-picker v-model="dates" type="daterange" value-format="YYYY-MM-DD" :clearable="false" :disabled="busy" /></el-form-item>
      <el-form-item v-if="kind !== 'week'" label="员工"><EmployeeSelect v-model="employeeId" :disabled="busy" /></el-form-item>
    </el-form>
    <template v-if="kind === 'salary'">
      <p>导出已保存工资单及逐晚核算明细，包含补差和状态；草稿、待核对金额不能当作已确认工资。</p>
      <el-button v-if="has('salary:report:query') && has('salary:report:export')" type="primary" :loading="busy" @click="exportFile('salary')">导出工资与出杯表</el-button>
      <el-empty v-else description="当前账号没有工资查询及导出权限" />
    </template>
    <template v-else-if="kind === 'performance'">
      <p>客户业绩、已通过社媒奖励分别导出，采用相同营业日范围。消费提成比例未定，不自动计算提成。</p>
      <el-button v-if="has('customer:attribution:export')" type="primary" :loading="busy" @click="exportFile('performance')">导出客户业绩表</el-button>
      <el-button v-if="has('social:reward:export')" :loading="busy" @click="exportFile('reward')">导出社媒奖励表</el-button>
      <el-empty v-if="!has('customer:attribution:export') && !has('social:reward:export')" description="当前账号没有员工业绩或奖励导出权限" />
    </template>
    <template v-else>
      <p>默认本周，统计所选营业日内的单品销量与销售金额，包含在售零销量商品。</p>
      <el-button v-if="has('order:analysis:export')" type="primary" :loading="busy" @click="exportFile('week')">导出单品销量表</el-button>
      <el-empty v-else description="当前账号没有经营报表导出权限" />
    </template>
    <el-alert v-if="error" :title="error" type="error" :closable="false" class="mt-16px" />
  </ContentWrap>
</template>
<script setup lang="ts">
import * as PayrollApi from '@/api/mall/order/payrollStatements'
import * as AttributionApi from '@/api/mall/order/customerAttribution'
import * as SocialApi from '@/api/mall/order/socialReward'
import * as ReportApi from '@/api/mall/order/reporting'
import { resolveReportShop } from '../reportShop'
import EmployeeSelect from '../EmployeeSelect.vue'
import { useUserStore } from '@/store/modules/user'
import download from '@/utils/download'
import '../salary-workspace.scss'
const user = useUserStore()
const has = (permission: string) => user.getPermissions.some(value => value === '*:*:*' || value === permission)
const kind = ref('salary'), employeeId = ref<number>(), busy = ref(false), error = ref('')
const date = (value: Date) => `${value.getFullYear()}-${String(value.getMonth() + 1).padStart(2, '0')}-${String(value.getDate()).padStart(2, '0')}`
const today = new Date()
if (today.getHours() < 6) today.setDate(today.getDate() - 1)
const month = ref(date(today).slice(0, 7)), dates = ref<[string, string]>()
const resetDates = () => {
  const start = new Date(today), end = new Date(today)
  if (kind.value === 'week') { start.setDate(start.getDate() - (start.getDay() + 6) % 7); end.setTime(start.getTime()); end.setDate(end.getDate() + 6) }
  else { start.setDate(1); end.setMonth(end.getMonth() + 1, 0) }
  dates.value = [date(start), date(end)]; error.value = ''
}
resetDates()
let disposed = false
const exportFile = async (report: 'salary' | 'performance' | 'reward' | 'week') => {
  if (busy.value) return
  if ((report === 'salary' && (!has('salary:report:query') || !has('salary:report:export'))) ||
      (report === 'performance' && !has('customer:attribution:export')) ||
      (report === 'reward' && !has('social:reward:export')) ||
      (report === 'week' && !has('order:analysis:export'))) return
  if (report === 'salary' ? !month.value : dates.value?.length !== 2) { error.value = '请选择完整时间范围'; return }
  const selectedMonth = month.value, selectedEmployee = employeeId.value, selectedDates = dates.value && [...dates.value]
  busy.value = true; error.value = ''
  try {
    if (report === 'salary') {
      const file = await PayrollApi.exportStatements({ month: selectedMonth, employeeId: selectedEmployee })
      if (!disposed) download.excel(file, `工资与出杯-${selectedMonth}.xlsx`)
      return
    }
    const scope = await resolveReportShop()
    if (disposed) return
    if (scope.error) { error.value = scope.error; return }
    const query = { shopId: scope.shopId, startDate: selectedDates![0], endDate: selectedDates![1], employeeId: selectedEmployee }
    const file = report === 'performance'
      ? await AttributionApi.exportAttributionReport({ ...query, period: 'range', view: 'summary' })
      : report === 'reward' ? await SocialApi.exportReport({ ...query, status: 1, view: 'summary' })
      : await ReportApi.exportSalesReport({ shopId: scope.shopId, startDate: query.startDate, endDate: query.endDate, period: 'week', view: 'product' })
    if (!disposed) download.excel(file, `${report === 'performance' ? '客户业绩' : report === 'reward' ? '已通过社媒奖励' : '每周单品销量'}-${query.startDate}-${query.endDate}.xlsx`)
  } catch { if (!disposed) error.value = '导出失败，请核对时间与权限后重试' }
  finally { busy.value = false }
}
onBeforeUnmount(() => { disposed = true })
</script>
