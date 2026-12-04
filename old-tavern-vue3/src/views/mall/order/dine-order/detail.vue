<template>
  <ContentWrap>
    <el-form inline @submit.prevent="load"><el-form-item label="订单 ID"><el-input-number v-model="id" :min="1" :precision="0" :controls="false" /></el-form-item><el-button type="primary" :loading="loading" @click="load">查看详情</el-button></el-form>
  </ContentWrap>
  <ContentWrap v-loading="loading">
    <el-empty v-if="!detail" description="请从全部订单进入，或输入订单 ID 查询" />
    <template v-else>
      <el-descriptions title="堂食订单详情" :column="3" border>
        <el-descriptions-item label="订单号">{{ detail.order.orderId }}</el-descriptions-item><el-descriptions-item label="桌号">{{ detail.order.tableCode }}</el-descriptions-item><el-descriptions-item label="状态">{{ Api.stateLabel(detail.order.orderState) }}</el-descriptions-item>
        <el-descriptions-item label="订单金额">¥{{ detail.order.totalPrice }}（含改价、抹零）</el-descriptions-item><el-descriptions-item label="券 / 权益抵扣">¥{{ detail.order.voucherAmount || 0 }} / ¥{{ detail.order.giftAmount || 0 }}</el-descriptions-item><el-descriptions-item label="应收金额">¥{{ Number(detail.payable).toFixed(2) }}</el-descriptions-item>
        <el-descriptions-item label="下单时间">{{ formatDate(new Date(detail.order.createTime)) }}</el-descriptions-item><el-descriptions-item label="备注">{{ detail.order.mark || '—' }}</el-descriptions-item>
      </el-descriptions>
      <div class="my-16px"><el-button v-hasPermi="['order:dine-order:operate']" :disabled="!editable || !roundable" :title="roundable ? '' : '当前应收已为整元，无需抹零'" @click="open('ROUND')">{{ roundable ? '应收抹零至整元' : '应收已为整元' }}</el-button><el-button @click="router.push({ path: '/order/dine-operation-log', query: { id: detail.order.id } })">操作日志</el-button><el-button @click="exit">退出</el-button></div>
      <el-table v-if="detail.batches.length" :data="detail.batches" class="my-16px">
        <el-table-column label="点单批次"><template #default="{ row }">{{ row.batchNo === 0 ? '首次下单' : `第 ${row.batchNo} 次加单` }}</template></el-table-column>
        <el-table-column prop="createTime" label="提交时间" /><el-table-column prop="remark" label="本次备注" />
        <el-table-column label="进度"><template #default="{ row }">{{ Api.stateLabel(row.state) }}</template></el-table-column>
        <el-table-column label="操作"><template #default="{ row }"><el-button v-if="[10,40].includes(row.state)" v-hasPermi="['order:dine-order:operate']" link type="primary" :disabled="saving || loading" @click="advanceBatch(row)">{{ row.state === 10 ? '确认本次点单' : '本批已上桌' }}</el-button></template></el-table-column>
        <el-table-column prop="originalAmount" label="本次商品原价" /><el-table-column prop="payableAmount" label="本次应收" />
      </el-table>
      <el-table :data="detail.items"><el-table-column prop="title" label="商品" /><el-table-column prop="spec" label="规格" /><el-table-column prop="price" label="单价" /><el-table-column prop="number" label="数量（0 为已退）" />
        <el-table-column label="操作" width="260"><template #default="{ row }"><el-button v-hasPermi="['order:dine-order:operate']" link type="danger" :disabled="!editable || row.number <= 0" @click="open('REFUND', row)">退单</el-button><el-button v-hasPermi="['order:dine-order:operate']" link type="primary" :disabled="!editable || row.number <= 0" @click="open('GIFT', row)">赠饮</el-button><el-button v-hasPermi="['order:dine-order:operate']" link type="primary" :disabled="!editable || row.number <= 0" @click="open('PRICE', row)">改价</el-button></template></el-table-column>
      </el-table>
    </template>
  </ContentWrap>
  <el-dialog v-model="visible" :title="titles[form.op]" width="480px" :close-on-click-modal="false">
    <el-alert v-if="form.op === 'REFUND'" title="退回该明细全部数量；仅减少未结账应收，不执行资金退款。" type="warning" :closable="false" /><el-alert v-if="form.op === 'ROUND'" title="将当前应收金额向下取整到元，例如 28.80 → 28.00。" :closable="false" />
    <el-form class="mt-16px" label-width="90px"><el-form-item v-if="form.op === 'PRICE'" label="新单价"><el-input-number v-model="form.price" :min="0" :max="999999.99" :precision="2" /></el-form-item><el-form-item label="操作原因" required><el-input v-model="form.reason" type="textarea" maxlength="200" show-word-limit /></el-form-item></el-form>
    <template #footer><el-button :disabled="saving" @click="visible = false">取消</el-button><el-button type="primary" :loading="saving" @click="submit">确认</el-button></template>
  </el-dialog>
</template>
<script setup lang="ts" name="DineOrderDetail">
import * as Api from '@/api/mall/order/dineOrder/manage'
import { formatDate } from '@/utils/formatTime'
const route = useRoute(); const router = useRouter(); const message = useMessage()
const id = ref<number>(); const loading = ref(false); const saving = ref(false); const visible = ref(false); const detail = ref<Awaited<ReturnType<typeof Api.detailV2>>>()
const editable = computed(() => detail.value && [10, 20, 30, 40, 50, 60].includes(detail.value.order.orderState) && detail.value.order.paid !== 1)
const roundable = computed(() => !!detail.value && Math.round(Number(detail.value.payable) * 100) % 100 !== 0)
const titles = { REFUND: '明细退单', GIFT: '赠饮', PRICE: '修改明细单价', ROUND: '应收抹零' }
const form = reactive<Api.OperationRequest>({ op: 'REFUND', reason: '', expectedVersion: 0, requestId: '' })
const load = async () => { detail.value = undefined; if (!id.value) return; loading.value = true; try { detail.value = await Api.detailV2(id.value) } finally { loading.value = false } }
const advanceBatch = async (batch: Api.Batch) => { if (!detail.value || saving.value) return; saving.value = true; try { await Api.advanceBatch(detail.value.order.id, batch.id, { targetState: batch.state === 10 ? 20 : 50, expectedVersion: detail.value.order.stateVersion, requestId: crypto.randomUUID() }); await load() } finally { saving.value = false } }
const exit = () => router.push('/order/dine-order')
const open = (op: Api.Operation, item?: Api.Item) => { if (!detail.value) return; Object.assign(form, { op, itemId: item?.id, price: item ? Number(item.price) : undefined, reason: '', expectedVersion: detail.value.order.stateVersion, requestId: crypto.randomUUID() }); visible.value = true }
const submit = async () => { if (!form.reason.trim()) { message.warning('请填写操作原因'); return }; if (!detail.value) return; saving.value = true; try { await Api.operate(detail.value.order.id, { ...form, reason: form.reason.trim() }); visible.value = false; message.success('操作成功'); await load() } finally { saving.value = false } }
watch(() => route.query.id, (value) => { id.value = Number(value) || undefined; load() }, { immediate: true })
</script>
