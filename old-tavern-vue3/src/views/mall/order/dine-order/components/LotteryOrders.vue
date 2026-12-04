<template>
  <el-form inline @submit.prevent="search">
    <el-form-item label="订单号"><el-input v-model="query.orderNo" clearable /></el-form-item>
    <el-form-item label="顾客 ID"><el-input v-model="query.memberId" clearable /></el-form-item>
    <el-form-item label="到账时间"><el-date-picker v-model="dates" type="datetimerange" value-format="YYYY-MM-DD HH:mm:ss" /></el-form-item>
    <el-form-item label="抽奖状态"><el-select v-model="query.status" clearable class="!w-120px"><el-option label="待抽奖" value="PENDING" /><el-option label="已中奖" value="WON" /><el-option label="已过期" value="EXPIRED" /><el-option label="未达门槛" value="INELIGIBLE" /></el-select></el-form-item>
    <el-button type="primary" @click="search">查询</el-button>
  </el-form>
  <el-alert v-if="error" title="抽奖订单加载失败，请重试" type="error" :closable="false" />
  <el-table v-loading="loading" :data="rows" stripe>
    <el-table-column prop="orderNo" label="订单编号" min-width="180" />
    <el-table-column label="顾客" min-width="140"><template #default="{ row }">{{ row.nickname || '顾客' }} #{{ row.memberId }}</template></el-table-column>
    <el-table-column prop="receivedAmount" label="实际到账" width="105" />
    <el-table-column prop="customerCount" label="有效人数" width="90" />
    <el-table-column prop="thresholdAmount" label="抽奖门槛" width="100" />
    <el-table-column label="到账时间" min-width="170"><template #default="{ row }">{{ formatDate(row.confirmedAt) }}</template></el-table-column>
    <el-table-column label="截止时间" min-width="170"><template #default="{ row }">{{ formatDate(row.deadlineAt) }}</template></el-table-column>
    <el-table-column label="状态" width="90"><template #default="{ row }">{{ status(row) }}</template></el-table-column>
    <el-table-column prop="prizeAmount" label="中奖金额" width="100" />
    <el-table-column label="抽奖时间" min-width="170"><template #default="{ row }">{{ row.drawnAt ? formatDate(row.drawnAt) : '—' }}</template></el-table-column>
    <el-table-column label="权益发放" width="100"><template #default="{ row }">{{ row.grantStatus === 'DONE' ? '已发放' : row.grantStatus === 'PENDING' ? '发放中' : '—' }}</template></el-table-column>
    <el-table-column prop="grantError" label="失败原因" min-width="160" show-overflow-tooltip />
  </el-table>
  <Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="load" />
</template>
<script setup lang="ts">
import { lotteryPage } from '@/api/mall/order/dineOrder/lottery'
import { formatDate } from '@/utils/formatTime'
const query = reactive({ pageNo: 1, pageSize: 10, orderNo: '', memberId: '', status: '' })
const dates = ref<[string, string]>()
const rows = ref<any[]>([]), total = ref(0), loading = ref(false), error = ref(false)
const load = async () => {
  loading.value = true; error.value = false
  try {
    const data = await lotteryPage({ ...query, memberId: query.memberId || undefined, start: dates.value?.[0], end: dates.value?.[1] })
    rows.value = data.list; total.value = data.total
  } catch { error.value = true; rows.value = []; total.value = 0 } finally { loading.value = false }
}
const search = () => { query.pageNo = 1; load() }
const status = (row: any) => ({ WON: '已中奖', INELIGIBLE: '未达门槛', EXPIRED: '已过期', PENDING: '待抽奖' } as Record<string, string>)[row.status] || '—'
onMounted(load)
</script>
