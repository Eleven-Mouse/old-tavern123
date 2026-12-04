<template>
  <ContentWrap><el-form inline @submit.prevent="search">
    <el-form-item label="订单 ID"><el-input-number v-model="query.oid" :min="1" :precision="0" :controls="false" /></el-form-item><el-form-item label="操作类型"><el-select v-model="query.changeType" clearable class="!w-150px"><el-option v-for="(label, key) in Api.operationLabels" :key="key" :label="label" :value="key" /></el-select></el-form-item><el-form-item label="操作人"><el-select v-model="query.operatorId" clearable filterable class="!w-160px"><el-option v-for="user in users" :key="user.id" :label="user.nickname" :value="user.id" /></el-select></el-form-item><el-form-item label="操作时间"><el-date-picker v-model="dates" type="datetimerange" value-format="YYYY-MM-DD HH:mm:ss" /></el-form-item><el-button type="primary" @click="search">查询</el-button><el-button @click="reset">重置</el-button>
  </el-form></ContentWrap>
  <ContentWrap><el-table v-loading="loading" :data="list"><el-table-column prop="oid" label="订单 ID" width="100" /><el-table-column label="操作类型" width="130"><template #default="{ row }">{{ label(row.changeType) }}</template></el-table-column><el-table-column label="操作人" width="140"><template #default="{ row }">{{ operator(row.operatorId) }}</template></el-table-column><el-table-column label="操作时间" width="180"><template #default="{ row }">{{ formatDate(row.changeTime) }}</template></el-table-column><el-table-column label="原因" min-width="160"><template #default="{ row }">{{ cleanReason(row.reason) }}</template></el-table-column><el-table-column label="操作明细" min-width="300"><template #default="{ row }">{{ cleanDetail(row) }}</template></el-table-column></el-table><Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="load" /></ContentWrap>
</template>
<script setup lang="ts" name="DineOrderLog">
import * as Api from '@/api/mall/order/dineOrder/manage'
import * as UserApi from '@/api/system/user'
import { formatDate } from '@/utils/formatTime'
const route = useRoute(); const query = reactive<Api.Query>({ pageNo: 1, pageSize: 10 }); const dates = ref<[string, string]>(); const loading = ref(false); const total = ref(0); const list = ref<Api.Log[]>([]); const users = ref<UserApi.UserVO[]>([])
const label = (type: string) => (Api.operationLabels as Record<string, string>)[type] || type
/** 操作人 ID 转姓名；匹配不到（如已删除账号或会员操作）时回退显示编号 */
const operator = (id?: number | null) => {
  if (!id) return '系统'
  const user = users.value.find((u) => u.id === id)
  return user?.nickname || `员工 #${id}`
}
/** 原因列：系统写入的 SHA-256 签名不是给人看的，显示为 “—” */
const UUID_RE = /^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$/
const HASH_RE = /^[0-9a-fA-F]{64}$/
const cleanReason = (value?: string | null) => {
  const text = (value ?? '').trim()
  return text && !HASH_RE.test(text) ? text : '—'
}
/** 明细列：剔除请求编号/签名等机器字段，状态数字翻译成中文 */
const cleanDetail = (row: Api.Log) => {
  let text = (row.changeMessage ?? '').replace(/^requestId=[a-zA-Z0-9-]+;\s*/, '').trim()
  if (!text || UUID_RE.test(text) || text.startsWith('gift-request-id=')) return '—'
  if (text.startsWith('{')) {
    try {
      const data = JSON.parse(text)
      if (data && data.itemId != null) return `赠饮商品明细 #${data.itemId}`
    } catch {}
  }
  return text.replace(/状态推进至\s*(-?\d+)/, (_m, state: string) => `状态推进至 ${Api.stateLabel(Number(state))}`)
}
const load = async () => { loading.value = true; try { const data = await Api.logs({ ...query, startTime: dates.value?.[0], endTime: dates.value?.[1] }); list.value = data.list; total.value = data.total } finally { loading.value = false } }
const search = () => { query.pageNo = 1; load() }
const reset = () => { query.oid = undefined; query.operatorId = undefined; query.changeType = undefined; dates.value = undefined; search() }
watch(() => route.query.id, (id) => { query.oid = Number(id) || undefined; search() }, { immediate: true })
onMounted(async () => { users.value = await UserApi.getSimpleUserList() })
</script>
