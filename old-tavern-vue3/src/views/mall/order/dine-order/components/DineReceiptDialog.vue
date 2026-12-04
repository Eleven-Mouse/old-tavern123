<template>
  <Dialog v-model="visible" title="堂食收款记录" width="1100px">
    <el-form inline @submit.prevent="search">
      <el-form-item label="到账时间">
        <el-date-picker v-model="dates" type="datetimerange" value-format="YYYY-MM-DD HH:mm:ss" />
      </el-form-item>
      <el-form-item label="支付方式">
        <el-select v-model="query.payType" clearable class="!w-130px">
          <el-option label="线下支付" value="offline" />
          <el-option label="微信支付" value="weixin" />
          <el-option label="支付宝支付" value="alipay" />
        </el-select>
      </el-form-item>
      <el-form-item label="订单号">
        <el-input v-model="query.orderId" clearable class="!w-180px" @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="桌号">
        <el-input v-model="query.tableCode" clearable class="!w-100px" @keyup.enter="search" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="loading" @click="search">查询</el-button>
        <el-button @click="reset">重置</el-button>
        <el-button v-hasPermi="['order:dine-order:export']" :loading="exporting" @click="exportData">导出收款记录</el-button>
      </el-form-item>
    </el-form>
    <div v-if="summary" class="receipt-summary">
      <span>共 {{ summary.count }} 笔 · 已确认收款 ¥{{ money(summary.amount) }}</span>
      <span>线下 ¥{{ money(summary.offlineAmount) }}</span>
      <span>微信 ¥{{ money(summary.wechatAmount) }}</span>
      <span>支付宝 ¥{{ money(summary.alipayAmount) }}</span>
    </div>
    <el-table v-loading="loading" :data="list" stripe max-height="420">
      <el-table-column prop="orderId" label="订单号" min-width="185" show-overflow-tooltip />
      <el-table-column prop="shopName" label="门店" min-width="110" show-overflow-tooltip />
      <el-table-column prop="tableCode" label="桌号" width="80" />
      <el-table-column label="收款金额" width="110" align="right">
        <template #default="{ row }">¥{{ money(row.amount) }}</template>
      </el-table-column>
      <el-table-column prop="payTypeLabel" label="支付方式" width="110" />
      <el-table-column label="到账时间" min-width="170">
        <template #default="{ row }">{{ row.paidTime ? formatDate(row.paidTime) : '未记录' }}</template>
      </el-table-column>
      <el-table-column label="线下确认人" width="110">
        <template #default="{ row }">{{ row.operatorId ?? '—' }}</template>
      </el-table-column>
      <el-table-column prop="amountSource" label="金额来源" width="120" />
    </el-table>
    <Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="load" />
  </Dialog>
</template>

<script setup lang="ts">
import dayjs from 'dayjs'
import { computed, reactive, ref, watch } from 'vue'
import * as Api from '@/api/mall/order/dineOrder/receipts'
import { formatDate } from '@/utils/formatTime'
import download from '@/utils/download'

const props = defineProps<{ modelValue: boolean }>()
const emit = defineEmits<{ (event: 'update:modelValue', value: boolean): void }>()
const visible = computed({ get: () => props.modelValue, set: value => emit('update:modelValue', value) })
const message = useMessage()
const today = (): [string, string] => [dayjs().startOf('day').format('YYYY-MM-DD HH:mm:ss'), dayjs().endOf('day').format('YYYY-MM-DD HH:mm:ss')]
const dates = ref<[string, string] | undefined>(today())
const query = reactive<Api.ReceiptQuery>({ pageNo: 1, pageSize: 10 })
const list = ref<Api.Receipt[]>([])
const summary = ref<Api.ReceiptSummary>()
const total = ref(0)
const loading = ref(false)
const exporting = ref(false)
const money = (value: number | string) => Number(value || 0).toFixed(2)
const params = (): Api.ReceiptQuery => ({
  ...query,
  payType: query.payType || undefined,
  startTime: dates.value?.[0],
  endTime: dates.value?.[1]
})
const load = async () => {
  loading.value = true
  try {
    const data = await Api.page(params())
    list.value = data.list
    total.value = data.total
    summary.value = data.summary
  } finally { loading.value = false }
}
const search = () => { query.pageNo = 1; load() }
const reset = () => {
  query.orderId = undefined
  query.tableCode = undefined
  query.payType = undefined
  dates.value = today()
  search()
}
const exportData = async () => {
  await message.exportConfirm()
  exporting.value = true
  try { download.excel(await Api.exportReceipts(params()), '堂食收款记录.xlsx') }
  finally { exporting.value = false }
}
watch(() => props.modelValue, value => { if (value) search() })
</script>

<style scoped>
.receipt-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 24px;
  margin-bottom: 16px;
  color: var(--el-text-color-regular);
}
</style>
