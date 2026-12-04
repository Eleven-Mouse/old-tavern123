<template>
  <ContentWrap>
    <el-tabs v-model="activeTab" @tab-change="changeTab">
      <el-tab-pane label="堂食订单" name="dine" />
      <el-tab-pane label="预约订单" name="reservation" />
      <el-tab-pane v-if="checkPermi(['order:dine-order:query-all']) && checkPermi(['member:user:query'])" label="抽奖订单" name="lottery" />
    </el-tabs>
    <el-form v-if="activeTab === 'dine'" inline @submit.prevent="search">
      <el-form-item label="订单号">
        <el-input v-model="query.orderId" clearable @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="桌号">
        <el-input v-model="query.tableCode" clearable @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.orderState" clearable class="!w-140px">
          <el-option v-for="s in Api.states" :key="s.value" :label="s.label" :value="s.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="下单时间">
        <el-date-picker v-model="dates" type="datetimerange" value-format="YYYY-MM-DD HH:mm:ss" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="reset">重置</el-button>
        <el-button v-hasPermi="['order:dine-order:export']" :loading="exporting" @click="exportData">导出</el-button>
        <el-button v-hasPermi="['order:dine-order:query']" @click="receiptsVisible = true">收款记录</el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>
  <ContentWrap>
    <el-table
      v-if="activeTab === 'dine'"
      v-loading="loading"
      :data="list"
      stripe
      :row-class-name="rowClassName"
    >
      <el-table-column label="用户" min-width="160">
        <template #default="{ row }"><div class="member"><el-avatar :size="32" :src="members[row.uid]?.avatar" /><span>{{ members[row.uid]?.nickname || '—' }}</span></div></template>
      </el-table-column>
      <el-table-column prop="orderId" label="订单号" min-width="190" show-overflow-tooltip />
      <el-table-column prop="tableCode" label="桌号" width="90">
        <template #default="{ row }">
          <span class="table-code">{{ row.tableCode }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="stateTag(row.orderState).type" :effect="stateTag(row.orderState).effect">
            {{ Api.stateLabel(row.orderState) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="订单金额" prop="totalPrice" align="right" width="110">
        <template #default="{ row }">{{ money(row.totalPrice) }}</template>
      </el-table-column>
      <el-table-column label="应收金额" align="right" width="110">
        <template #default="{ row }">
          <span class="amount-strong">{{ payable(row) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="下单时间" min-width="170">
        <template #default="{ row }">{{ formatDate(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="230" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="goDetail(row)">详情</el-button>
          <el-button
            v-if="nextFor(row)"
            v-hasPermi="['order:dine-order:operate']"
            link
            type="primary"
            :disabled="acting"
            @click="advance(row)"
          >
            {{ nextFor(row)?.label }}
          </el-button>
          <el-button
            v-if="row.orderState === 60 && !row.payType?.startsWith('online_pending_')"
            v-hasPermi="['order:dine-order:settle']"
            link
            type="success"
            :disabled="acting"
            @click="settleTable(row)"
          >
            整桌结账
          </el-button>
          <el-dropdown trigger="click" @command="(cmd: string) => cmd === 'log' && goLog(row)">
            <el-button link type="primary" class="ml-8px">更多</el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="log">操作日志</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
      </el-table-column>
    </el-table>
    <el-table v-else-if="isReservationTab" v-loading="loading" :data="reservations" stripe>
      <el-table-column label="用户" min-width="160">
        <template #default="{ row }"><div class="member"><el-avatar :size="32" :src="members[row.memberId]?.avatar" /><span>{{ members[row.memberId]?.nickname || '—' }}</span></div></template>
      </el-table-column>
      <el-table-column prop="memberId" label="会员 ID" width="100" />
      <el-table-column label="预订内容">
        <template #default="{ row }">{{ ReservationApi.typeLabel(row.reservationType) }}</template>
      </el-table-column>
      <el-table-column label="预计到店" min-width="170">
        <template #default="{ row }">{{ formatDate(row.arriveTime) }}</template>
      </el-table-column>
      <el-table-column prop="partySize" label="人数" width="80" />
      <el-table-column label="酒品 / 套餐" min-width="220">
        <template #default="{ row }">{{ reservationProducts(row.productItems) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="reservationTagType(row.status)">{{ ReservationApi.statusLabel(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" min-width="170">
        <template #default="{ row }">{{ formatDate(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <el-button v-if="row.status === 0" v-hasPermi="['store:reservation:operate']" link type="primary" :disabled="acting" @click="reservationAction(row.id, 'confirm')">确认</el-button>
          <el-button v-if="row.status === 1" v-hasPermi="['store:reservation:operate']" link type="success" :disabled="acting" @click="reservationAction(row.id, 'arrive')">到店</el-button>
          <el-button v-if="row.status === 0" v-hasPermi="['store:reservation:operate']" link type="danger" :disabled="acting" @click="reservationAction(row.id, 'cancel')">取消</el-button>
        </template>
      </el-table-column>
    </el-table>
    <LotteryOrders v-else />
    <Pagination v-if="activeTab !== 'lottery'" v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="getList" />
  </ContentWrap>
  <DineReceiptDialog v-model="receiptsVisible" />
  <Dialog v-model="settlementVisible" title="整桌线下收款" width="420px">
    <div v-if="settlementPreview" class="settlement-content">
      <div>桌台 {{ settlementTable?.tableCode }} · 应收 ¥{{ money(settlementPreview.payableAmount) }}</div>
      <div v-if="settlementUsableCodes.length" class="payment-code-list">
        <img
          v-for="(code, index) in settlementUsableCodes"
          :key="code"
          :src="code"
          alt="商户收款码"
          class="payment-code"
          title="点击放大"
          @click="previewSettlementCode(index)"
          @error="markSettlementCodeFailed(index)"
        />
      </div>
      <div v-if="settlementUsableCodes.length > 1" class="payment-code-index">共 {{ settlementUsableCodes.length }} 张收款码，点击图片可放大</div>
      <el-alert v-if="!settlementUsableCodes.length" title="商户收款码未配置或无法加载，请在门店基础配置中处理" type="warning" :closable="false" />
      <div>请核实商户账户实际到账金额与上方应收金额一致，再确认结账；金额不一致时请先人工核对。</div>
      <el-image-viewer v-if="settlementViewerVisible" :url-list="settlementUsableCodes" :initial-index="settlementViewerIndex" @close="settlementViewerVisible = false" />
    </div>
    <template #footer>
      <el-button @click="settlementVisible = false">取消</el-button>
      <el-button type="primary" :loading="acting" :disabled="!settlementUsableCodes.length" @click="confirmSettlement">确认实际到账</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts" name="DineOrder">
import * as Api from '@/api/mall/order/dineOrder/manage'
import * as StateApi from '@/api/mall/order/dineOrder'
import * as ReservationApi from '@/api/mall/store/reservation'
import { getUser, type UserVO } from '@/api/member/user'
import { checkPermi } from '@/utils/permission'
import * as PaymentCodeApi from '@/api/mall/store/offlinePaymentCode'
import DineReceiptDialog from './components/DineReceiptDialog.vue'
import LotteryOrders from './components/LotteryOrders.vue'
import { formatDate } from '@/utils/formatTime'
import download from '@/utils/download'
const router = useRouter()
const message = useMessage()
const query = reactive<Api.Query>({ pageNo: 1, pageSize: 10 })
const dates = ref<[string, string]>(); const list = ref<Api.Order[]>([]); const total = ref(0); const loading = ref(false); const exporting = ref(false); const acting = ref(false)
const settlementVisible = ref(false)
const receiptsVisible = ref(false)
const settlementTable = ref<Api.Order | null>(null)
const settlementPreview = ref<StateApi.TableSettlementPreview | null>(null)
const settlementCodes = ref<string[]>([])
const settlementFailedUrls = ref<string[]>([])
const settlementViewerVisible = ref(false)
const settlementViewerIndex = ref(0)
const settlementUsableCodes = computed(() => settlementCodes.value.filter((url) => !settlementFailedUrls.value.includes(url)))
const markSettlementCodeFailed = (index: number) => {
  const failed = settlementUsableCodes.value[index]
  if (failed) settlementFailedUrls.value.push(failed)
}
const previewSettlementCode = (index: number) => {
  settlementViewerIndex.value = index
  settlementViewerVisible.value = true
}
const activeTab = ref('dine'); const reservations = ref<ReservationApi.Reservation[]>([]); const isReservationTab = computed(() => activeTab.value === 'reservation')
const members = ref<Record<number, Pick<UserVO, 'nickname' | 'avatar'>>>({})
const loadMembers = async (ids: number[]) => {
  if (!checkPermi(['member:user:query'])) return
  const users = await Promise.all([...new Set(ids.filter((id) => id > 0))].map(async (id) => {
    try { return [id, await getUser(id)] as const } catch { return [id, null] as const }
  }))
  for (const [id, user] of users) if (user) members.value[id] = { nickname: user.nickname, avatar: user.avatar }
}
const params = () => ({ ...query, startTime: dates.value?.[0], endTime: dates.value?.[1] })
const payable = (row: Api.Order) => Math.max(0, Number(row.totalPrice) - Number(row.deductionPrice || 0) - Number(row.couponPrice || 0) - Number(row.voucherAmount || 0) - Number(row.giftAmount || 0)).toFixed(2)
const money = (value?: number | string) => Number(value || 0).toFixed(2)
const getList = async () => {
  loading.value = true
  try {
    if (isReservationTab.value) {
      const data = await ReservationApi.page({ pageNo: query.pageNo, pageSize: query.pageSize })
      reservations.value = data.list
      total.value = data.total
      await loadMembers(data.list.map((row) => row.memberId))
    } else {
      const data = await Api.page(params())
      list.value = data.list
      total.value = data.total
      await loadMembers(data.list.map((row) => row.uid))
    }
  } finally {
    loading.value = false
  }
}
const changeTab = () => { query.pageNo = 1; if (activeTab.value !== 'lottery') getList() }
const reservationAction = async (id: number, action: 'confirm' | 'arrive' | 'cancel') => {
  let reason = ''
  if (action === 'cancel') {
    const result = await ElMessageBox.prompt('请填写取消原因', '取消预订', { inputPattern: /\S+/, inputErrorMessage: '取消原因不能为空' })
    reason = result.value
  } else await message.confirm(action === 'confirm' ? '确认该会员的预约意向？' : '确认会员已到店？')
  acting.value = true
  try {
    if (action === 'cancel') await ReservationApi.cancel(id, reason)
    else if (action === 'confirm') await ReservationApi.confirm(id)
    else await ReservationApi.arrive(id)
    message.success(action === 'cancel' ? '已取消' : action === 'confirm' ? '已确认' : '已登记到店')
    await getList()
  } finally { acting.value = false }
}
const reservationProducts = (items?: string) => { if (!items) return '--'; try { return JSON.parse(items).map((item: { name: string; count: number }) => `${item.name} ×${item.count}`).join('；') } catch { return items } }
const reservationTagType = (status: number) => ({ 0: 'warning', 1: 'primary', 2: 'success', 3: 'info' })[status] as 'warning' | 'primary' | 'success' | 'info'
const stateTag = (state: number): { type: 'primary' | 'success' | 'info' | 'warning' | 'danger'; effect?: 'light' | 'plain' } =>
  ({
    10: { type: 'warning' },
    20: { type: 'info' },
    30: { type: 'primary' },
    40: { type: 'success', effect: 'plain' },
    50: { type: 'primary', effect: 'plain' },
    60: { type: 'danger' },
    70: { type: 'success' },
    [-10]: { type: 'info', effect: 'plain' },
    [-20]: { type: 'danger', effect: 'plain' }
  } as const)[state as 10 | 20 | 30 | 40 | 50 | 60 | 70 | -10 | -20] ?? { type: 'info' }
const rowClassName = ({ row }: { row: Api.Order }) =>
  row.orderState === 10 || row.orderState === 60 ? 'pending-row' : ''
const search = () => { query.pageNo = 1; getList() }
const reset = () => { query.orderId = undefined; query.tableCode = undefined; query.orderState = undefined; dates.value = undefined; search() }
const exportData = async () => { await message.exportConfirm(); exporting.value = true; try { download.excel(await Api.exportOrders(params()), '堂食订单.xlsx') } finally { exporting.value = false } }
const next = (state: number) => ({ 10: { value: 20, label: '确认' }, 20: { value: 30, label: '制作' }, 30: { value: 40, label: '出品' }, 40: { value: 50, label: '上桌' }, 50: { value: 60, label: '结账' } } as Record<number, { value: number; label: string }>)[state]
const nextFor = (row: Api.Order) => row.dineModel === 2 && row.orderState === 60 && row.payType === 'offline' && row.paid !== 1
  ? { value: 50, label: '撤销待结账' } : row.dineModel === 2 && [20, 30].includes(row.orderState) ? undefined : next(row.orderState)
const advance = async (row: Api.Order) => { const target = nextFor(row); if (!target) return; if (row.orderState === 60 && target.value === 50) await message.confirm('请确认尚未收款；已付款请先核账，避免再次收款。'); acting.value = true; try { await StateApi.advanceState(row.id, { targetState: target.value, expectedVersion: row.stateVersion, requestId: crypto.randomUUID() }); await getList() } finally { acting.value = false } }
const settleTable = async (row: Api.Order) => {
  const preview = await StateApi.getTableSettlementPreview(row.tableId)
  if (!preview.settleable) { message.warning('本桌仍有未完成订单，全部进入待结账后才能整桌结账'); return }
  settlementCodes.value = PaymentCodeApi.parseCodes(await StateApi.getOfflinePaymentCode(row.id))
  settlementFailedUrls.value = []
  settlementViewerVisible.value = false
  settlementTable.value = row
  settlementPreview.value = preview
  settlementVisible.value = true
}
const confirmSettlement = async () => {
  const row = settlementTable.value
  const preview = settlementPreview.value
  if (!row || !preview || !settlementUsableCodes.value.length) return
  await message.confirm(`请确认商户账户实际到账 ¥${money(preview.payableAmount)}；金额不一致时请先人工核对。`)
  acting.value = true
  try {
    await StateApi.confirmTableOfflinePayment(row.tableId, { requestId: crypto.randomUUID(), expectedVersions: Object.fromEntries(preview.orders.map((item) => [item.id, item.expectedVersion])) })
    settlementVisible.value = false
    await getList()
  } finally { acting.value = false }
}
const goDetail = (row: Api.Order) => router.push({ path: '/order/dine-order-detail', query: { id: row.id } })
const goLog = (row: Api.Order) => router.push({ path: '/order/dine-operation-log', query: { id: row.id } })
onMounted(getList); onActivated(getList)
</script>
<style lang="scss" scoped>
.member { display: flex; align-items: center; gap: 8px; }
.table-code {
  font-weight: 600;
  color: var(--el-color-primary);
}
.amount-strong {
  font-weight: 600;
  color: var(--el-text-color-primary);
}
.settlement-content { display: flex; flex-direction: column; align-items: center; gap: 16px; }
.payment-code { width: 240px; height: 240px; object-fit: contain; cursor: zoom-in; }
.payment-code-list { display: flex; flex-direction: column; align-items: center; gap: 12px; max-height: 460px; overflow-y: auto; }
.payment-code-index { color: var(--el-text-color-secondary); font-size: 12px; text-align: center; }
:deep(.el-table__row.pending-row > td.el-table__cell) {
  background: var(--el-color-warning-light-9);
}
</style>
