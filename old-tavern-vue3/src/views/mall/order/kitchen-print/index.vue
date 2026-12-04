<template>
  <ContentWrap>
    <el-alert title="提交打印系统不代表纸单已出；状态未知时请先核对纸单并通知后厨。" type="warning" :closable="false" />
    <el-alert v-if="list.some(item => item.state === 'UNKNOWN')" class="mt-8px" title="有打印任务需要人工核对，请确认纸单并通知后厨。" type="error" :closable="false" />
    <el-alert v-if="list.some(item => item.state === 'PENDING' && item.createTime && Date.now() - item.createTime > 60000)" class="mt-8px" title="有任务等待超过一分钟，请检查打印客户端、网络和打印机。" type="error" :closable="false" />
    <el-form inline class="mt-16px" @submit.prevent="search">
      <el-form-item label="状态">
        <el-select v-model="query.state" clearable class="!w-160px">
          <el-option v-for="item in states" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-button type="primary" @click="search">查询</el-button>
    </el-form>
    <el-table v-loading="loading" :data="list" stripe>
      <el-table-column prop="id" label="任务编号" />
      <el-table-column prop="orderId" label="订单编号" />
      <el-table-column prop="batchId" label="批次编号" />
      <el-table-column label="状态">
        <template #default="{ row }">{{ states.find(item => item.value === row.state)?.label || row.state }}</template>
      </el-table-column>
      <el-table-column label="类型"><template #default="{ row }">{{ row.originalTaskId ? '补打' : '首次' }}</template></el-table-column>
      <el-table-column prop="operatorId" label="补打操作人" />
      <el-table-column prop="reason" label="补打原因" show-overflow-tooltip />
      <el-table-column label="创建时间" min-width="160"><template #default="{ row }">{{ row.createTime ? formatDate(new Date(row.createTime)) : '—' }}</template></el-table-column>
      <el-table-column label="更新时间" min-width="160"><template #default="{ row }">{{ row.updateTime ? formatDate(new Date(row.updateTime)) : '—' }}</template></el-table-column>
      <el-table-column label="操作" width="100">
        <template #default="{ row }">
          <el-button v-if="['UNKNOWN', 'SUBMITTED'].includes(row.state)" v-hasPermi="['order:kitchen-print:reprint']"
            link type="primary" :disabled="acting" @click="reprint(row)">补打</el-button>
        </template>
      </el-table-column>
    </el-table>
    <Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="load" />
  </ContentWrap>
</template>

<script setup lang="ts">
import * as Api from '@/api/mall/order/kitchenPrint'
import { ElMessageBox, ElMessage } from 'element-plus'
import { formatDate } from '@/utils/formatTime'

const states = [
  { value: 'PENDING', label: '待打印' }, { value: 'CLAIMED', label: '处理中' },
  { value: 'SUBMITTED', label: '已提交打印系统' }, { value: 'UNKNOWN', label: '需人工核对' },
  { value: 'CANCELLED', label: '已取消' }
]
const query = reactive<{ pageNo: number; pageSize: number; state?: string }>({ pageNo: 1, pageSize: 10 })
const loading = ref(false)
const acting = ref(false)
const list = ref<Api.KitchenPrintTask[]>([])
const total = ref(0)
let loadVersion = 0
const load = async () => {
  const version = ++loadVersion
  loading.value = true
  try {
    const result = await Api.getKitchenPrintTasks({ ...query })
    if (version === loadVersion) { list.value = result.list; total.value = result.total }
  } catch {
    if (version === loadVersion) { list.value = []; total.value = 0 }
  } finally {
    if (version === loadVersion) loading.value = false
  }
}
const search = () => { query.pageNo = 1; void load() }
const reprint = async (task: Api.KitchenPrintTask) => {
  if (acting.value) return
  const key = `kitchen-print-retry-${task.id}`
  let saved: { requestId: string; reason: string } | undefined
  const previous = sessionStorage.getItem(key)
  if (previous) saved = JSON.parse(previous)
  else {
    let result
    try {
      result = await ElMessageBox.prompt('请先核对纸单并通知后厨。补打会打印当前批次内容，请填写原因。', '确认补打', {
        inputPattern: /\S+/, inputErrorMessage: '请填写补打原因', inputValidator: value => value.length <= 200 || '原因不能超过 200 字'
      })
    } catch { return }
    saved = { requestId: crypto.randomUUID(), reason: result.value.trim() }
    sessionStorage.setItem(key, JSON.stringify(saved))
  }
  if (!saved) return
  acting.value = true
  try {
    await Api.reprintKitchenTask(task.id, saved)
    sessionStorage.removeItem(key)
    ElMessage.success('补打任务已创建，请查看打印状态')
    await load()
  } finally { acting.value = false }
}
let timer: ReturnType<typeof setInterval> | undefined
onMounted(() => {
  void load()
  timer = setInterval(() => { if (!acting.value) void load() }, 10000)
})
onUnmounted(() => { loadVersion++; if (timer) clearInterval(timer) })
</script>
