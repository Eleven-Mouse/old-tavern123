<template>
  <ContentWrap>
    <el-alert class="mb-16px" type="warning" :closable="false" title="登记金额不等于抵扣。现有记录未留存独立的平台核销回执，本地请求追踪号不代表平台确认。真实核销抵扣尚未开放；历史流水不能仅在本地撤销。" />
    <el-form :model="form" inline @submit.prevent="search">
      <el-form-item label="平台">
        <el-select v-model="form.platform" clearable class="!w-140px" placeholder="全部平台">
          <el-option v-for="(label, value) in platforms" :key="value" :label="label" :value="value" />
        </el-select>
      </el-form-item>
      <el-form-item label="流水时间">
        <el-date-picker v-model="form.dateRange" type="datetimerange" value-format="YYYY-MM-DD HH:mm:ss" start-placeholder="开始时间" end-placeholder="结束时间" />
      </el-form-item>
      <el-form-item label="本次操作员工ID"><el-input-number v-model="form.operatorId" :min="1" :precision="0" :controls="false" placeholder="全部员工" /></el-form-item>
      <el-form-item label="桌号"><el-input v-model="form.tableCode" clearable maxlength="50" placeholder="精确桌号，如 A01" @keyup.enter="search" /></el-form-item>
      <el-form-item label="流水动作">
        <el-select v-model="form.action" clearable class="!w-200px" placeholder="全部动作">
          <el-option v-for="(label, value) in actions" :key="value" :label="label" :value="Number(value)" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="reset">重置</el-button>
        <el-button v-hasPermi="['voucher:export']" type="success" :loading="exporting" :disabled="loading || filtersChanged || !!errorMessage" @click="exportData">导出全部匹配记录</el-button>
        <el-upload v-hasPermi="['voucher:import']" class="ml-12px" :show-file-list="false" accept=".xls,.xlsx" :http-request="importFile"><el-button>导入券码</el-button></el-upload>
      </el-form-item>
    </el-form>
    <el-alert v-if="filtersChanged && appliedFilters" type="info" :closable="false" title="筛选条件已修改，请先查询再导出。" />
    <el-alert v-if="errorMessage" type="error" :closable="false" :title="errorMessage" />
    <div v-if="appliedFilters" v-loading="loading" class="summary-grid mt-16px">
      <el-statistic title="匹配流水笔数（全部页）" :value="summary.recordCount" />
      <el-statistic title="待核对登记额（未抵扣）" :value="summary.pendingAmount" :precision="2" />
      <el-statistic title="核销流水额（非平台确认）" :value="summary.redeemLogAmount" :precision="2" />
      <el-statistic title="撤销流水额（非平台确认）" :value="summary.cancelLogAmount" :precision="2" />
    </div>
    <p class="report-note">日期按本次流水时间，员工按本次操作人筛选；桌号优先营业会话，缺失时回退当前订单或券主档并标注来源。平台和券信息来自当前主档。列表券码脱敏，有导出权限可下载完整券码。</p>
  </ContentWrap>
  <ContentWrap>
    <el-table v-loading="loading" :data="list" row-key="id">
      <el-table-column prop="id" label="流水ID" width="100" />
      <el-table-column label="平台 / 券码" min-width="180"><template #default="{ row }">{{ platforms[row.platform] || row.platform || '主档缺失' }}<div>{{ row.voucherCodeMasked }}</div></template></el-table-column>
      <el-table-column prop="orderNo" label="业务订单号" min-width="190" />
      <el-table-column label="桌号 / 来源" min-width="140"><template #default="{ row }">{{ row.tableCode || '缺失' }}<div class="report-note">{{ row.tableSource }}</div></template></el-table-column>
      <el-table-column label="本次金额" width="120"><template #default="{ row }">¥{{ Number(row.amount || 0).toFixed(2) }}</template></el-table-column>
      <el-table-column label="结果口径" min-width="250"><template #default="{ row }"><el-tag :type="row.action === 5 ? 'warning' : 'info'">{{ row.resultLabel }}</el-tag></template></el-table-column>
      <el-table-column prop="operatorId" label="本次操作员工ID" width="130" />
      <el-table-column prop="platformRequestId" label="本地请求追踪号" min-width="180" />
      <el-table-column prop="createTime" label="流水时间" width="180" :formatter="dateFormatter" />
      <el-table-column prop="reason" label="原因" min-width="180" />
      <el-table-column prop="associationNote" label="关联信息说明" min-width="180" />
      <el-table-column label="操作" width="130" fixed="right"><template #default="{ row }"><el-tag v-if="row.action === 2" type="warning">需平台核对</el-tag></template></el-table-column>
    </el-table>
    <Pagination :total="total" v-model:page="queryParams.pageNo" v-model:limit="queryParams.pageSize" @pagination="getList" />
  </ContentWrap>
</template>
<script setup lang="ts" name="Voucher">
import * as VoucherApi from '@/api/mall/voucher'
import download from '@/utils/download'
import { dateFormatter } from '@/utils/formatTime'
const message = useMessage()
const loading = ref(false)
const exporting = ref(false)
const errorMessage = ref('')
const list = ref<VoucherApi.VoucherReconciliationRow[]>([])
const total = ref(0)
const summary = reactive<VoucherApi.VoucherReconciliationSummary>({ recordCount: 0, pendingCount: 0, pendingAmount: 0, redeemLogCount: 0, redeemLogAmount: 0, cancelLogCount: 0, cancelLogAmount: 0 })
const platforms: Record<string, string> = { douyin: '抖音', dianping: '大众点评', meituan: '美团', other: '其他平台' }
const actions: Record<number, string> = { 1: '预校验', 2: '核销流水（凭证待核验）', 3: '撤销流水', 4: '补验证流水', 5: '待核对登记（未抵扣）' }
const form = reactive({ platform: undefined as string | undefined, tableCode: '', operatorId: undefined as number | undefined, action: undefined as number | undefined, dateRange: undefined as [string, string] | undefined })
const queryParams = reactive({ pageNo: 1, pageSize: 10 })
const appliedFilters = ref<VoucherApi.VoucherReconciliationFilters>()
const filters = (): VoucherApi.VoucherReconciliationFilters => ({ platform: form.platform || undefined, operatorId: form.operatorId || undefined, tableCode: form.tableCode.trim() || undefined, action: form.action || undefined, startTime: form.dateRange?.[0], endTime: form.dateRange?.[1] })
const filtersChanged = computed(() => !appliedFilters.value || JSON.stringify(filters()) !== JSON.stringify(appliedFilters.value))
let generation = 0
let disposed = false
const getList = async () => {
  const request = ++generation
  const selected = filters()
  loading.value = true
  errorMessage.value = ''
  try {
    const data = await VoucherApi.getVoucherReconciliationPage({ ...selected, ...queryParams })
    if (request !== generation || disposed) return
    list.value = data.list; total.value = data.total; Object.assign(summary, data.summary)
    appliedFilters.value = selected
  } catch {
    if (request === generation && !disposed) {
      list.value = []; total.value = 0; appliedFilters.value = undefined
      errorMessage.value = '对账读取失败，请重新查询；当前不能导出。'
    }
  } finally { if (request === generation) loading.value = false }
}
const search = () => { queryParams.pageNo = 1; return getList() }
const reset = () => {
  Object.assign(form, { platform: undefined, tableCode: '', operatorId: undefined, action: undefined, dateRange: undefined })
  return search()
}
const importFile = async ({ file }: { file: File }) => {
  const data = new FormData(); data.append('file', file)
  await VoucherApi.importVoucher(data); message.success('导入完成'); await getList()
}
const exportData = async () => {
  if (exporting.value || loading.value || filtersChanged.value || errorMessage.value) return
  exporting.value = true
  try {
    const data = await VoucherApi.exportVoucherReconciliation({ ...appliedFilters.value })
    if (!disposed) download.excel(data, '验券对账.xlsx')
  } catch { if (!disposed) message.error('导出失败，请重试') }
  finally { exporting.value = false }
}
onMounted(getList)
onBeforeUnmount(() => { disposed = true; generation++ })
</script>
<style scoped>
.summary-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(210px, 1fr)); gap: 20px; }
.report-note { color: var(--el-text-color-secondary); font-size: 12px; line-height: 1.6; }
</style>
