<template>
  <ContentWrap>
    <el-form inline>
      <el-form-item label="状态"><el-select v-model="query.status" clearable class="!w-160px"><el-option label="未读" :value="0" /><el-option label="已读" :value="1" /><el-option label="已处理" :value="2" /><el-option label="已关闭" :value="3" /></el-select></el-form-item>
      <el-button type="primary" @click="load">查询</el-button>
    </el-form>
    <el-table v-loading="loading" :data="rows">
      <el-table-column prop="title" label="提醒" width="130" />
      <el-table-column prop="content" label="内容" min-width="260" />
      <el-table-column prop="orderId" label="订单 ID" width="100" />
      <el-table-column prop="triggerTime" label="触发时间" width="180" />
      <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="tagType(row.status)">{{ statusText(row.status) }}</el-tag></template></el-table-column>
      <el-table-column prop="handleRemark" label="处理说明" min-width="180" />
      <el-table-column label="操作" width="160"><template #default="{ row }"><el-button v-if="row.status === 0" link type="primary" @click="markRead(row)">已读</el-button><el-button v-if="row.status !== 2 && row.status !== 3" link type="success" @click="markHandle(row)">处理</el-button></template></el-table-column>
    </el-table>
    <Pagination v-model:limit="query.pageSize" v-model:page="query.pageNo" :total="total" @pagination="load" />
  </ContentWrap>
</template>

<script setup lang="ts" name="StoreOperationReminder">
import * as Api from '@/api/mall/store/operationReminder'

const message = useMessage()
const loading = ref(false)
const rows = ref<Api.Reminder[]>([])
const total = ref(0)
const query = reactive({ pageNo: 1, pageSize: 10, status: undefined as number | undefined })
const statusText = (value: number) => ['未读', '已读', '已处理', '已关闭'][value] || '未知'
const tagType = (value: number) => (value === 0 ? 'danger' : value === 1 ? 'warning' : value === 2 ? 'success' : 'info')
const load = async () => {
  loading.value = true
  try { const result = await Api.page(query); rows.value = result.list; total.value = result.total } finally { loading.value = false }
}
const markRead = async (row: Api.Reminder) => { await Api.read(row.id); await load() }
const markHandle = async (row: Api.Reminder) => {
  const { value } = await ElMessageBox.prompt('填写处理说明', '处理提醒', { inputPattern: /\S+/, inputErrorMessage: '处理说明不能为空' })
  await Api.handle(row.id, value)
  message.success('已记录处理结果')
  await load()
}
onMounted(load)
</script>
