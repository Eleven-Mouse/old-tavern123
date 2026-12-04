<template>
  <div ref="screen" class="production">
    <header class="screen-header">
      <div><h1>旧约酒馆 · 出品屏</h1><span>OLD TAVERN · 吧台工作台</span></div>
      <div class="connection" :class="{ offline: token && (!connected || error) }" role="status">
        {{ token && (!connected || error) && snapshot ? '连接异常 · 当前为缓存数据' : syncText
        }}<small v-if="lastUpdated">最近更新 {{ clock(lastUpdated) }}</small>
      </div>
      <div class="view-toggle" role="tablist" aria-label="视图切换">
        <button
          type="button"
          role="tab"
          :aria-selected="viewMode === 'table'"
          :class="{ active: viewMode === 'table' }"
          @click="switchView('table')"
          >按桌台</button
        >
        <button
          type="button"
          role="tab"
          :aria-selected="viewMode === 'flow'"
          :class="{ active: viewMode === 'flow' }"
          @click="switchView('flow')"
          >订单流水</button
        >
      </div>
      <el-button @click="toggleFullscreen">{{ fullscreen ? '退出全屏' : '全屏展示' }}</el-button>
      <el-button v-if="token" :loading="manualRefreshing" @click="manualRefresh">立即刷新</el-button>
      <span v-if="token && staffToken">调酒师：{{ staffName }}</span>
      <el-button v-if="token && staffToken" :disabled="staffBusy" @click="logoutStaff">退出员工</el-button>
    </header>
    <el-card v-if="!token" class="login-card" shadow="never">
      <template #header
        ><div class="login-heading"
          ><span class="eyebrow">OLD TAVERN</span><h2>员工登录</h2
          ><p>请使用个人员工账号登录。</p></div
        ></template
      >
      <el-alert
        v-if="error"
        :title="error"
        type="warning"
        :closable="false"
        show-icon
      />
      <el-form label-position="top" @submit.prevent="loginStaff">
        <el-form-item label="员工账号">
          <el-input
            v-model.trim="staffUsername"
            placeholder="请输入员工账号"
            autocomplete="off"
            autocapitalize="none"
            :spellcheck="false"
            :disabled="staffBusy"
          />
        </el-form-item>
        <el-form-item label="密码">
          <el-input
            v-model="staffPassword"
            type="password"
            show-password
            placeholder="请输入密码"
            autocomplete="off"
            autocapitalize="none"
            :spellcheck="false"
            :disabled="staffBusy"
          />
        </el-form-item>
        <el-button class="pair-submit" type="primary" :loading="staffBusy" native-type="submit"
          >进入出品屏</el-button
        >
      </el-form>
    </el-card>
    <el-alert v-if="token && staffToken && pendingProduction" type="warning" :closable="false" title="上一次制作操作结果尚未确认，请重试原请求">
      <el-button :loading="staffBusy" @click="retryProduction">重试确认结果</el-button>
    </el-alert>
    <el-alert v-if="token && changeNotice" type="info" :title="changeNotice" show-icon />
    <el-alert v-if="token && staffToken && pendingBulk" type="warning" :closable="false" title="上一次整桌制作操作结果待核实，请使用原请求重试">
      <el-button :loading="staffBusy" @click="tableProduction.retry">核对整桌操作结果</el-button>
    </el-alert>
    <main v-if="token && viewMode === 'table'" class="workspace">
      <section class="overview" aria-label="桌台总览">
        <div v-if="!connected || error" class="cache-notice" role="status"
          >{{
            snapshot
              ? '连接异常，当前显示缓存数据，请核对最近更新时间。'
              : '正在连接，尚未读取到桌台数据。'
          }}<el-button text @click="refresh">重试同步</el-button></div
        >
        <div class="section-heading"
          ><h2>桌台状态总览</h2
          ><span>{{ snapshot?.tables.length ?? 0 }} 桌 · {{ timeoutCount }} 笔超时</span></div
        >
        <div class="legend"
          ><span v-for="(label, state) in tableStates" :key="state" :class="`state-${state}`"
            >● {{ label }}</span
          ></div
        >
        <div class="table-filters" aria-label="筛选桌台">
          <button
            v-for="option in filters"
            :key="option.value"
            type="button"
            :aria-pressed="tableFilter === option.value"
            :class="{ active: tableFilter === option.value }"
            @click="tableFilter = option.value"
            >{{ option.label }}</button
          >
          <label class="area-filter"
            >分区<select v-model="areaFilter"
              ><option value="">全部分区</option
              ><option v-for="area in areas" :key="area" :value="area">{{ area }}</option></select
            ></label
          >
        </div>
        <el-empty v-if="!snapshot" description="正在获取桌台数据" />
        <el-empty v-else-if="!snapshot.tables.length" description="尚未配置桌台，请联系管理员" />
        <el-empty
          v-else-if="!visibleTables.length"
          description="暂无符合条件的桌台，试试其他筛选"
        />
        <div v-else class="table-grid">
          <button
            v-for="table in visibleTables"
            :key="table.id"
            class="table-card"
            :class="[
              `state-${table.status}`,
              { selected: selectedId === table.id, overdue: table.orders.some(isTimeout) }
            ]"
            :aria-pressed="selectedId === table.id"
            @click="selectedId = table.id"
          >
            <span class="table-name">{{ table.tableCode }}</span
            ><span class="muted">{{ table.areaName || '未分区' }}</span>
            <strong>{{ tableStates[table.status] || '未知状态' }}</strong
            ><span class="table-meta">{{
              table.orders.length
                ? `${table.orders.length} 单 · 待出品 ${pendingCups(table)} 份`
                : '暂无进行中订单'
            }}</span>
            <span v-if="table.orders.some(isTimeout)" class="timeout-label"
              >制作超时 {{ table.orders.filter(isTimeout).length }} 笔</span
            >
          </button>
        </div>
      </section>
      <aside v-if="selectedTable" class="detail" aria-label="桌台订单详情">
        <div class="section-heading"
          ><div
            ><h2>{{ selectedTable.tableCode }} · 订单详情</h2
            ><span
              >{{ tableStates[selectedTable.status] }} · 待出品
              {{ pendingCups(selectedTable) }} 份</span
            ></div
          ><el-button @click="selectedId = undefined">返回桌台</el-button></div
        >
        <TableProductionActions
          :context="tableProduction.context.value"
          :table-code="selectedTable.tableCode"
          :employee="staffName"
          :busy="staffBusy"
          :active-action="pendingBulk?.data.action"
          :disabled="tableProduction.disabled.value"
          :loading="tableProduction.loading.value"
          :syncing="tableProduction.syncing.value"
          :error="tableProduction.contextError.value || (!connected || error ? '连接异常，暂停制作操作' : '')"
          @submit="tableProduction.submit"
          @refresh="tableProduction.load"
          @partial="producePartial"
        />
        <details class="bill-summary" aria-label="整桌账单"
          ><summary>整桌账单 · 查看金额与完整已点清单</summary>
          <template v-if="bill">
            <h3>整桌账单 · {{ bill.quantity }} 份 / {{ bill.orders.length }} 笔</h3>
            <p>已付 ¥{{ billMoney(bill.paidAmount) }} · 待付 ¥{{ billMoney(bill.unpaidAmount) }}</p>
            <p class="muted"
              >商品合计 ¥{{ billMoney(bill.originalAmount) }} · 优惠 ¥{{
                billMoney(bill.discountAmount)
              }}</p
            >
            <p class="muted"
              >待付含线上待确认 ¥{{ billMoney(bill.onlinePendingAmount) }}；请核对整桌账单后结账。</p
            >
            <details v-if="bill.batches.length">
              <summary>点单批次 · {{ bill.batches.length }} 次</summary>
              <div v-for="batch in bill.batches" :key="batch.batchId" class="order">
                <h4>{{ batch.batchNo === 0 ? '首次下单' : `第 ${batch.batchNo} 次加单` }} · {{ orderStates[batch.state] || '已取消' }}</h4>
                <p v-for="line in batch.submittedItems || batch.items" :key="line.id">{{ line.title }} {{ line.spec }} ×{{ line.number }}<span v-if="line.remark"> · {{ line.remark }}</span></p>
                <p v-if="batch.remark" class="muted">本次备注：{{ batch.remark }}</p>
              </div>
            </details>
            <details>
              <summary>完整已点清单（含已付）</summary>
              <div v-for="entry in bill.orders" :key="entry.orderNo" class="order">
                <h4
                  >订单 {{ entry.orderNo }} ·
                  {{
                    entry.onlinePending
                      ? '线上待确认'
                      : entry.paid
                        ? '已付'
                        : orderStates[entry.state]
                  }}
                  · ¥{{ billMoney(entry.payableAmount) }}</h4
                >
                <p v-for="line in entry.items" :key="line.id"
                  >{{ line.title }} {{ line.spec }} ×{{ line.number }} · ¥{{
                    billMoney(line.lineAmount)
                  }}<span v-if="line.remark"> · {{ line.remark }}</span></p
                >
                <p v-if="entry.remark" class="muted">整单备注：{{ entry.remark }}</p>
              </div>
            </details>
          </template>
          <p v-else>{{ billError || '正在读取整桌账单…' }}</p>
          <el-button v-if="billError" @click="loadBill">重试账单</el-button>
        </details>
        <el-empty v-if="!selectedTable.orders.length" description="该桌暂无进行中订单" />
        <article
          v-for="order in selectedTable.orders"
          :key="order.id"
          class="order"
          :class="{ overdue: isTimeout(order) }"
        >
          <div class="section-heading"
            ><h3
              >订单 #{{ order.id
              }}<small class="elapsed">已用时 {{ elapsedText(order) }}</small></h3
            ><span class="state-pill" :class="`pill-${order.orderState}`">{{
              orderStates[order.orderState] || '处理中'
            }}</span></div
          >
          <p class="muted">下单时间：{{ displayTime(order.createTime) }}</p>
          <p v-if="order.items.some(item => item.batchState === 10)" class="muted">历史待确认批次，请联系店长核对处理。</p>
          <p v-if="isTimeout(order)" class="timeout-label" role="alert">制作超时，请优先处理</p>
          <section
            v-if="order.mark || order.items.some((item) => item.remark)"
            class="remarks"
            role="note"
          >
            <h4>顾客备注 · 制作前请核对</h4><p v-if="order.mark">整单：{{ order.mark }}</p>
            <p v-for="item in order.items.filter((item) => item.remark)" :key="item.id"
              >{{ item.title }} {{ item.spec }}：{{ item.remark }}</p
            >
          </section>
          <section
            ><h4>已点清单与出品进度</h4>
            <div v-for="item in order.items" :key="item.id" :data-order-timing-batch="item.batchId" class="item">
              <div class="item-summary">
                <el-image
                  v-if="safeImage(item.image)"
                  :src="item.image"
                  :preview-src-list="validImages([item.image || ''])"
                  preview-teleported
                  fit="cover"
                  class="finished-image"
                  ><template #error
                    ><span class="image-placeholder">图片加载失败</span></template
                  ></el-image
                >
                <div v-else class="finished-image image-placeholder">暂无成品图</div>
                <div
                  ><h4>{{ item.title }} × {{ item.number }}</h4
                  ><p v-if="item.serviceTags" class="item-remark">服务标签：{{ item.serviceTags }}</p
                  ><p class="muted">{{ item.spec || '默认规格' }}</p
                  ><p v-if="item.remark" class="item-remark"
                    ><span class="remark-label">备注</span>{{ item.remark }}</p
                  ></div
                >
              </div>
              <div class="counts" :aria-label="`${item.title}制作进度`"
                ><div class="progress" aria-hidden="true"
                  ><span
                    class="progress__ready"
                    :style="{
                      width: `${Math.min(100, ((item.ready || 0) / Math.max(1, item.number)) * 100)}%`
                    }"
                  ></span
                  ><span
                    class="progress__making"
                    :style="{
                      width: `${Math.min(100, ((item.making || 0) / Math.max(1, item.number)) * 100)}%`
                    }"
                  ></span></div
                ><span>待制作 {{ pending(item) }}</span
                ><span>制作中 {{ item.making || 0 }}</span
                ><strong>已出品 {{ item.ready || 0 }} / {{ item.number }}</strong></div
              >
              <details class="materials"
                ><summary>查看配料与调制步骤</summary><h5>主要配料</h5
                ><p>{{ item.ingredients || '暂无配料说明' }}</p>
                <div class="image-strip"
                  ><el-image
                    v-for="(src, index) in validImages(item.ingredientImages)"
                    :key="`${index}-${src}`"
                    :src="src"
                    :preview-src-list="validImages(item.ingredientImages)"
                    :initial-index="index"
                    preview-teleported
                    fit="cover"
                    ><template #error>图片加载失败</template></el-image
                  ></div
                >
                <h5>调制过程</h5><p v-if="!steps(item).length" class="muted">暂无调制资料</p>
                <ol v-else class="process-list"
                  ><li v-for="(step, index) in steps(item)" :key="index"
                    ><p
                      >步骤 {{ index + 1 }}<span v-if="step.text">：{{ step.text }}</span></p
                    ><el-image
                      v-if="step.image"
                      :src="step.image"
                      :preview-src-list="validImages(item.processImages)"
                      :initial-index="index"
                      preview-teleported
                      fit="contain"
                      ><template #error>图片加载失败</template></el-image
                    ></li
                  ></ol
                >
              </details>
            </div>
          </section>
          <details class="voucher-section"
            ><summary>团购券核销状态</summary
            ><p v-if="!order.vouchers?.length" class="muted">暂无团购券记录</p
            ><p v-for="voucher in order.vouchers" :key="voucher.id"
              >{{ platforms[voucher.platform] || '其他平台' }} ·
              <strong :class="{ special: voucher.action === 5 || voucher.verifyStatus !== 1 }">{{
                voucherText(voucher)
              }}</strong
              ><span v-if="voucher.usedAmount">
                · {{ voucher.action === 5 ? '登记' : '金额' }} ¥{{ voucher.usedAmount }}</span
              ></p
            ></details
          >
          <details v-if="order.gifts?.length || order.coupons?.length" class="expiry"
            ><summary>会员到期提醒</summary
            ><p v-for="gift in order.gifts" :key="`gift-${gift.id}`"
              >促销权益{{ gift.days === 0 ? '今天' : `${gift.days} 天内` }}到期</p
            ><p v-for="coupon in order.coupons" :key="`coupon-${coupon.id}`"
              >会员优惠券{{ coupon.days === 0 ? '今天' : `${coupon.days} 天内` }}到期</p
            ></details
          >
        </article>
      </aside>
      <aside v-else class="selection-hint">点击桌台查看已点清单、出杯进度及调制资料</aside>
    </main>
    <main v-else-if="token" class="flow-view" aria-label="订单流水">
      <div v-if="!connected || error" class="cache-notice" role="status"
        >{{
          snapshot
            ? '连接异常，当前显示缓存数据，请核对最近更新时间。'
            : '正在连接，尚未读取到订单数据。'
        }}<el-button text @click="refresh">重试同步</el-button></div
      >
      <div class="section-heading"
        ><h2>订单流水</h2
        ><span
          >{{ flowOrders.length }} 笔 · 待出品 {{ flowPendingCups }} 份 ·
          {{ flowTimeoutCount }} 笔超时</span
        ></div
      >
      <div class="table-filters" aria-label="筛选订单">
        <button
          v-for="option in filters"
          :key="option.value"
          type="button"
          :aria-pressed="flowFilter === option.value"
          :class="{ active: flowFilter === option.value }"
          @click="flowFilter = option.value"
          >{{ option.label }}</button
        >
      </div>
      <el-empty v-if="!snapshot" description="正在获取订单数据" />
      <el-empty v-else-if="!visibleFlowOrders.length" description="当前没有符合条件的进行中订单" />
      <div v-else class="flow-list">
        <ProductionOrderCard
          v-for="entry in visibleFlowOrders"
          :key="entry.order.id"
          :order="entry.order"
          :table-code="entry.table.tableCode"
          :staff-token="staffToken"
          :server-now="serverNow"
          :timeout-minutes="timeoutMinutes"
          @open-table="openTable(entry.table.id)"
        />
      </div>
    </main>
  </div>
</template>

<script setup lang="ts" name="TabletProduction">
import dayjs from 'dayjs'
import { TabletStaffError, tabletStaffLogin, tabletStaffLogout, tabletStaffPermissions, tabletStaffProduce, tabletStaffBill } from '@/api/mall/store/tablet/staff'
import { useFullscreen } from '@vueuse/core'
import type { TabletItem, TabletOrder } from '@/api/mall/store/tablet'
import { useTabletSync } from './useTabletSync'
import type { TableBillV2 as TableBill } from '@/api/mall/store/tablet/tableBill'
import ProductionOrderCard from './ProductionOrderCard.vue'
import TableProductionActions from './TableProductionActions.vue'
import { useTableProduction } from './useTableProduction'
import { productionStorageKey, restoreProductionRequest } from './productionRequestStorage'
import type { PendingTableProduction, TableProductionLine } from '@/api/mall/store/tablet/tableProduction'
import {
  displayTime,
  elapsedText as orderElapsed,
  isTimeout as orderTimeout,
  orderStates,
  orderPendingCups,
  pendingCups,
  pending,
  platforms,
  safeImage,
  steps,
  validImages,
  voucherText
} from './productionFormat'

const message = useMessage()
const screen = ref<HTMLElement>()
const { isFullscreen: fullscreen, toggle: toggleFullscreen } = useFullscreen(screen)
const { token, snapshot, connected, lastUpdated, now, syncText, error, start, logout, refresh } =
  useTabletSync()
const manualRefreshing = ref(false)
const manualRefresh = async () => {
  if (manualRefreshing.value) return
  manualRefreshing.value = true
  const identity = token.value
  try {
    await refresh()
    if (identity !== token.value) return
    if (error.value) message.warning(error.value)
    else message.success('已更新')
  } finally { manualRefreshing.value = false }
}
const productionEnvironment = import.meta.env.VITE_BASE_URL || window.location.origin
const staffToken = ref('')
const staffName = ref('')
const staffUsername = ref('')
const staffPassword = ref('')
const staffBusy = ref(false)
const staffUserId = ref<number>()
const changeNotice = ref('')
watch(snapshot, (next, previous) => {
  if (!previous || !next) return
  const content = (value: typeof next) => JSON.stringify(value.tables.map(table => ({ id: table.id, tableCode: table.tableCode,
    orders: table.orders.map(order => ({ id: order.id, mark: order.mark, items: order.items.map(item => ({ id: item.id, title: item.title, spec: item.spec, number: item.number, remark: item.remark })) })) })))
  if (content(next) !== content(previous)) changeNotice.value = '点单、桌台或商品信息已更新，请核对清单与备注。'
})
type PendingProduction = { orderId: number; data: { itemId: number; action: 'START' | 'READY'; quantity: number; expectedVersion: number; requestId: string } }
const pendingProduction = ref<PendingProduction>()
const pendingBulk = ref<PendingTableProduction>()
const pendingProductionKey = () => productionStorageKey(productionEnvironment, staffUserId.value, 'item')
const pendingBulkKey = () => productionStorageKey(productionEnvironment, staffUserId.value, 'bulk')
const clearStaff = () => { staffToken.value = ''; staffName.value = ''; staffPassword.value = ''; staffUserId.value = undefined; pendingProduction.value = undefined; pendingBulk.value = undefined; changeNotice.value = '' }
const logoutStaff = async () => {
  const previous = staffToken.value
  clearStaff()
  logout()
  selectedId.value = undefined
  if (previous) {
    try { await tabletStaffLogout(previous) } catch { message.warning('本机已退出，服务端退出未确认，请联系管理员核对') }
  }
}
const loginStaff = async () => {
  if (staffBusy.value || !staffUsername.value || !staffPassword.value) return
  staffBusy.value = true
  try {
    const name = staffUsername.value
    const result = await tabletStaffLogin(name, staffPassword.value)
    staffPassword.value = ''
    try {
      const permissions = await tabletStaffPermissions(result.accessToken)
      if (!permissions.production || !permissions.viewAll) throw new Error('该员工缺少出品或订单查看权限')
      staffToken.value = result.accessToken
      staffUserId.value = result.userId
      try {
        pendingProduction.value = restoreProductionRequest<PendingProduction>(pendingProductionKey(), `tablet-pending-production:${result.userId}`)
        pendingBulk.value = restoreProductionRequest<PendingTableProduction>(pendingBulkKey())
      } catch (failure) { throw new Error(failure instanceof Error ? failure.message : '无法读取未完成的出品请求，请联系管理员核对') }
      staffName.value = name
      staffUsername.value = ''
      await start(result.accessToken)
    } catch (failure) {
      clearStaff()
      try { await tabletStaffLogout(result.accessToken) } catch { /* 登录未启用，令牌未确认撤销。 */ }
      throw failure
    }
  } catch (failure) {
    staffPassword.value = ''
    message.error(failure instanceof Error ? failure.message : '员工登录失败')
  } finally { staffBusy.value = false }
}
const refreshAfterWrite = async () => {
  try { await tableProduction.synchronize() } catch { message.warning('操作结果已处理，数据同步待恢复') }
}
const sendPendingProduction = async () => {
  const pending = pendingProduction.value
  if (!pending || !staffToken.value || !token.value) return
  const identity = staffToken.value
  const key = pendingProductionKey()
  try {
    await tabletStaffProduce(identity, pending.orderId, pending.data)
    if (staffToken.value !== identity) return
    localStorage.removeItem(key)
    pendingProduction.value = undefined
    message.success('制作进度已确认')
  } catch (failure) {
    if (staffToken.value !== identity) return
    if (failure instanceof TabletStaffError && failure.code === 409) {
      localStorage.removeItem(key)
      pendingProduction.value = undefined
      message.warning('订单已变化，请刷新核对')
    } else {
      if (failure instanceof TabletStaffError && (failure.code === 401 || failure.code === 403)) { clearStaff(); logout() }
      message.warning('请求结果未确认，请使用原身份重试')
    }
  }
  if (staffToken.value === identity) void refreshAfterWrite()
}
const retryProduction = async () => {
  if (staffBusy.value || !pendingProduction.value || pendingBulk.value || !staffToken.value || !token.value) return
  staffBusy.value = true
  try { await sendPendingProduction() } finally { staffBusy.value = false }
}
const produceItem = async (order: TabletOrder, item: TabletItem, action: 'START' | 'READY', quantity = 1) => {
  if (staffBusy.value || tableProduction.syncing.value || pendingProduction.value || pendingBulk.value || !staffToken.value || !token.value || !connected.value || error.value) return
  const identity = staffToken.value
  const device = token.value
  const employee = staffUserId.value
  const max = action === 'START' ? pending(item) : item.making
  if (!employee || !Number.isInteger(max) || max < 1 || !Number.isInteger(order.stateVersion)) return
  staffBusy.value = true
  try {
    if (!Number.isSafeInteger(quantity) || quantity < 1 || quantity > max) { message.warning('操作数量超出范围'); return }
    const current = snapshot.value?.tables.flatMap(table => table.orders).find(row => row.id === order.id)
    if (!connected.value || error.value || staffToken.value !== identity || token.value !== device
        || staffUserId.value !== employee || !current || current.stateVersion !== order.stateVersion) {
      message.warning('订单已变化，请刷新后重试'); return
    }
    const pending: PendingProduction = { orderId: order.id, data: {
      itemId: item.id, action, quantity, expectedVersion: order.stateVersion, requestId: crypto.randomUUID()
    } }
    try { localStorage.setItem(pendingProductionKey(), JSON.stringify(pending)) } catch {
      message.error('无法保存请求，请检查设备存储后重试'); return
    }
    pendingProduction.value = pending
    await sendPendingProduction()
  } finally { staffBusy.value = false }
}
watch(token, value => { if (!value && staffToken.value) void logoutStaff() })
// 视图模式：按桌台 / 订单流水（按下单时间从早到晚），仅本页展示层切换，数据源相同。
const VIEW_MODE_KEY = 'tablet-production-view'
const viewMode = ref<'table' | 'flow'>(
  sessionStorage.getItem(VIEW_MODE_KEY) === 'flow' ? 'flow' : 'table'
)
const switchView = (mode: 'table' | 'flow') => {
  viewMode.value = mode
  try { sessionStorage.setItem(VIEW_MODE_KEY, mode) } catch { /* 存储不可用时仅当前会话生效 */ }
}
const flowFilter = ref('all')
const flowOrders = computed(() =>
  (snapshot.value?.tables || [])
    .flatMap((table) => table.orders.map((order) => ({ order, table })))
    .sort(
      (a, b) =>
        dayjs(a.order.createTime).valueOf() - dayjs(b.order.createTime).valueOf() ||
        a.order.id - b.order.id
    )
)
const visibleFlowOrders = computed(() =>
  flowOrders.value.filter(({ order }) =>
    flowFilter.value === 'all'
      ? true
      : flowFilter.value === 'timeout'
        ? isTimeout(order)
        : orderPendingCups(order) > 0
  )
)
const selectedId = ref<number>()
const tableProduction = useTableProduction({
  selectedId, staffToken, staffUserId, staffBusy, connected, error, lastUpdated, pending: pendingBulk,
  hasOtherPending: () => !!pendingProduction.value,
  matchesSnapshot: context => {
    const visible = snapshot.value?.tables.find(table => table.id === context.tableId)?.orders
    return !!visible && visible.length === context.orders.length && context.orders.every(expected =>
      visible.some(order => order.id === expected.orderId && order.stateVersion === expected.stateVersion))
  },
  storageKey: pendingBulkKey, refresh, expire: () => { clearStaff(); logout() }, message
})
watch(() => tableProduction.context.value?.tableId, tableId => {
  if (tableId != null && tableId !== selectedId.value && snapshot.value?.tables.some(table => table.id === tableId)) {
    selectedId.value = tableId
    message.warning('本桌已并桌，已切换到共同点单的主桌，请核对商品')
  }
})
const openTable = (tableId: number) => { selectedId.value = tableId; switchView('table') }
const producePartial = async (line: TableProductionLine, quantity: number) => {
  if (tableProduction.disabled.value) return
  const order = snapshot.value?.tables.flatMap(table => table.orders).find(order => order.id === line.orderId)
  const item = order?.items.find(item => item.id === line.itemId)
  if (!order || !item || order.stateVersion !== line.stateVersion) {
    message.warning('商品内容已变化，请同步后重试'); await tableProduction.load(); return
  }
  await produceItem(order, item, 'READY', quantity)
}
const bill = ref<TableBill>()
const billError = ref('')
const billMoney = (value: number) => Number(value || 0).toFixed(2)
let billRequest = 0
let billAbort: AbortController | undefined
let billContext = ''
let billRunning = false
let billDirty = false
const loadBill = async () => {
  const context = `${token.value}:${selectedId.value}`
  if (billRunning && context === billContext) {
    billDirty = true
    return
  }
  billAbort?.abort()
  const request = ++billRequest
  const id = selectedId.value
  if (context !== billContext) bill.value = undefined
  billContext = context
  billRunning = false
  billDirty = false
  billError.value = ''
  if (
    !token.value ||
    id === undefined ||
    !snapshot.value?.tables.some((table) => table.id === id)
  ) {
    bill.value = undefined
    return
  }
  const controller = new AbortController()
  billAbort = controller
  billRunning = true
  try {
    const data = await tabletStaffBill(token.value, id, controller.signal)
    if (request === billRequest) bill.value = data
  } catch (failure) {
    if (request !== billRequest || controller.signal.aborted) return
    billError.value = bill.value ? '账单暂未更新，当前为上次数据，请重试' : '整桌账单暂不可用，请重试'
    if (failure instanceof TabletStaffError && (failure.code === 401 || failure.code === 403)) logout()
  } finally {
    if (request === billRequest) {
      billRunning = false
      if (billDirty) void loadBill()
    }
  }
}
// 金额变化可能不改变制作快照 revision，每次成功同步都刷新账单。
watch([selectedId, token, lastUpdated], loadBill)
onBeforeUnmount(() => {
  void logoutStaff()
  billRequest += 1
  billAbort?.abort()
})
const tableStates: Record<number, string> = {
  0: '空台',
  1: '已开台',
  2: '已下单',
  3: '制作中',
  4: '已出品／上桌',
  5: '待结账',
  6: '已结账'
}
const tableFilter = ref('all')
const areaFilter = ref('')
const filters = [
  { value: 'all', label: '全部桌台' },
  { value: 'pending', label: '待出品' },
  { value: 'timeout', label: '有超时' }
]
const areas = computed(() => [
  ...new Set(snapshot.value?.tables.map((table) => table.areaName || '未分区') || [])
])
const visibleTables = computed(() =>
  (snapshot.value?.tables || []).filter(
    (table) =>
      (!areaFilter.value || (table.areaName || '未分区') === areaFilter.value) &&
      (tableFilter.value === 'all' ||
        (tableFilter.value === 'pending' ? pendingCups(table) > 0 : table.orders.some(isTimeout)))
  )
)
const selectedTable = computed(() =>
  snapshot.value?.tables.find((table) => table.id === selectedId.value)
)
const serverNow = computed(() =>
  snapshot.value
    ? snapshot.value.generatedAt + Math.max(0, now.value - lastUpdated.value)
    : now.value
)
const timeoutMinutes = computed(() => snapshot.value?.timeoutMinutes ?? 15)
const isTimeout = (order: TabletOrder) => orderTimeout(order, serverNow.value, timeoutMinutes.value)
const elapsedText = (order: TabletOrder) => orderElapsed(order, serverNow.value)
const timeoutCount = computed(
  () =>
    snapshot.value?.tables.reduce(
      (count, table) => count + table.orders.filter(isTimeout).length,
      0
    ) ?? 0
)
const flowPendingCups = computed(() =>
  flowOrders.value.reduce((sum, entry) => sum + orderPendingCups(entry.order), 0)
)
const flowTimeoutCount = computed(
  () => flowOrders.value.filter((entry) => isTimeout(entry.order)).length
)
const clock = (value: number) => dayjs(value).format('HH:mm:ss')
</script>

<style scoped lang="scss">
.staff-login { display: flex; align-items: center; gap: 12px; padding: 12px; }
.staff-login .el-input { max-width: 200px; }
.tablet-actions { display: flex; gap: 8px; margin: 12px 0; }
/* 视图切换（按桌台 / 订单流水） */
.view-toggle {
  display: flex;
  button {
    min-height: 44px;
    padding: 8px 16px;
    border: 1px solid var(--t-border);
    color: var(--t-text);
    background: var(--t-panel-sub);
    font: inherit;
    cursor: pointer;
    &:focus-visible {
      outline: 2px solid var(--t-gold-light);
      outline-offset: 2px;
      z-index: 1;
    }
  }
  button:first-child {
    border-radius: 6px 0 0 6px;
  }
  button:last-child {
    margin-left: -1px;
    border-radius: 0 6px 6px 0;
  }
  button.active {
    color: var(--t-gold-light);
    border-color: var(--t-gold);
    background: var(--t-gold-soft);
    z-index: 1;
  }
}
/* ============================================================
   出品屏使用固定深色配色，适应吧台低照度环境，不随后台明暗切换
   ============================================================ */
.production {
  --t-page: #141414;
  --t-panel: #1d1e20;
  --t-panel-sub: #252628;
  --t-border: #414246;
  --t-border-light: #36373b;
  --t-text: #e8e2d6;
  --t-text-secondary: #b4b0a8;
  --t-gold: #b8924a;
  --t-gold-light: #c4a66c;
  --t-on-gold: #16121f;
  --t-gold-soft: rgba(184, 146, 74, 0.12);
  --t-success: #8ac7a0;
  --t-warning: #c2963f;
  --t-danger: #ff8a88;
  --t-info: #b4b0a8;

  position: fixed;
  inset: 0;
  display: flex;
  flex-direction: column;
  padding: 24px;
  color: var(--t-text);
  background: var(--t-page);
  overflow: hidden;
  box-sizing: border-box;
  font-size: 16px;
  font-family:
    system-ui,
    -apple-system,
    'Segoe UI',
    'Microsoft YaHei',
    sans-serif;
}
.screen-header,
.section-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.screen-header {
  flex: 0 0 auto;
  flex-wrap: wrap;
  margin-bottom: 24px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--t-border);
}
h1 {
  margin: 0 0 4px;
  font-size: 25px;
  color: var(--t-gold-light);
  letter-spacing: 2px;
}
h2 {
  position: relative;
  margin: 0;
  padding-left: 14px;
  font-size: 20px;
  letter-spacing: 1px;

  &::before {
    position: absolute;
    top: 50%;
    left: 0;
    width: 4px;
    height: 60%;
    background: var(--t-gold);
    border-radius: 2px;
    transform: translateY(-50%);
    content: '';
  }
}
h3,
h4,
h5 {
  margin: 0 0 10px;
}
h5 {
  font-size: 16px;
  color: var(--t-text-secondary);
  letter-spacing: 0.5px;
}
p {
  margin: 8px 0;
  overflow-wrap: anywhere;
}
.connection {
  margin-left: auto;
  color: var(--t-success);
}
.connection small {
  display: block;
  color: var(--t-text-secondary);
}
.connection.offline {
  color: var(--t-warning);
}
.login-card {
  width: min(100%, 520px);
  flex-shrink: 0;
  margin: auto;
  border-color: var(--t-border);
  background: var(--t-panel);
  color: var(--t-text);
}
.workspace {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: minmax(280px, 2fr) minmax(360px, 3fr);
  gap: 24px;
  align-items: stretch;
}
/* 订单流水视图：单列纵向滚动，最老订单在最上 */
.flow-view {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.flow-view > .section-heading {
  flex: 0 0 auto;
  margin-bottom: 16px;
}
.flow-list {
  display: flex;
  flex-direction: column;
  align-items: stretch;
}
.flow-view .flow-list {
  flex: 1;
  min-height: 0;
  padding-bottom: 8px;
}
.overview,
.detail,
.flow-list {
  min-width: 0;
  min-height: 0;
  overflow-y: auto;
  scrollbar-width: thin;
  scrollbar-color: #332c44 transparent;

  &::-webkit-scrollbar {
    width: 8px;
  }

  &::-webkit-scrollbar-thumb {
    background-color: #332c44;
    border-radius: 4px;

    &:hover {
      background-color: #4a3d29;
    }
  }

  &::-webkit-scrollbar-track {
    background-color: transparent;
  }
}
.section-heading > span,
.muted {
  color: var(--t-text-secondary);
  font-size: 16px;
}
.legend {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin: 20px 0;

  span {
    display: inline-flex;
    gap: 6px;
    align-items: center;
    padding: 4px 12px;
    border: 1px solid var(--t-border);
    border-radius: 999px;
    background: var(--t-panel);
    font-size: 16px;
  }
}
.table-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 180px), 1fr));
  gap: 12px;
}
.table-card {
  display: flex;
  flex-direction: column;
  gap: 9px;
  min-height: 155px;
  padding: 16px;
  border: 1px solid var(--t-border);
  border-top: 4px solid currentcolor;
  border-radius: 6px;
  text-align: left;
  font: inherit;
  background: var(--t-panel);
  cursor: pointer;
  transition:
    border-color 0.2s,
    box-shadow 0.2s;

  &:hover {
    border-color: rgba(184, 146, 74, 0.45);
  }
}
.table-card.selected {
  outline: 2px solid var(--t-gold);
  outline-offset: 2px;
  background: var(--t-panel-sub);
  box-shadow: 0 0 12px rgba(184, 146, 74, 0.25);
}
.table-card:focus-visible {
  outline: 3px solid var(--t-gold-light);
}
.table-card.overdue {
  border-color: rgba(186, 68, 83, 0.6);
}
.table-card > span:last-child {
  font-size: 16px;
}
.table-name {
  font-size: 26px;
  font-weight: 700;
  color: var(--t-text);
  letter-spacing: 1px;
}
/* 桌台状态色：对齐后台暗黑语义梯度（主色/语义色 dark-2 取值） */
.state-0 {
  color: var(--t-text-secondary);
}
.state-1 {
  color: var(--t-gold-light);
}
.state-2 {
  color: var(--t-gold);
}
.state-3 {
  color: var(--t-warning);
}
.state-4 {
  color: var(--t-success);
}
.state-5 {
  color: var(--t-warning);
}
.state-6 {
  color: var(--t-info);
}
/* 订单状态 pill */
.state-pill {
  padding: 4px 14px;
  border-radius: 999px;
  font-size: 16px;
  background: rgba(154, 146, 168, 0.14);
}
.pill-10 {
  color: var(--t-warning);
  background: rgba(194, 150, 63, 0.14);
}
.pill-20 {
  color: var(--t-gold);
  background: var(--t-gold-soft);
}
.pill-30 {
  color: var(--t-warning);
  background: rgba(194, 150, 63, 0.14);
}
.pill-40 {
  color: var(--t-success);
  background: rgba(92, 148, 110, 0.14);
}
.pill-50 {
  color: var(--t-gold-light);
  background: var(--t-gold-soft);
}
.pill-60 {
  color: var(--t-warning);
  background: rgba(194, 150, 63, 0.14);
}
.detail {
  padding: 20px;
  border: 1px solid var(--t-border);
  border-radius: 6px;
  background: var(--t-panel);
}
.order {
  margin-top: 18px;
  padding: 18px;
  border: 1px solid var(--t-border-light);
  border-radius: 6px;
  background: var(--t-panel-sub);
}
.overdue {
  border: 2px solid var(--t-danger);
}
.timeout-label {
  color: var(--t-danger);
  font-weight: 700;
}
.remarks {
  margin: 16px 0;
  padding: 16px;
  border-left: 4px solid var(--t-gold);
  border-radius: 4px;
  background: var(--t-gold-soft);
  color: var(--t-text);
  font-size: 18px;
  font-weight: 600;
  line-height: 1.7;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.remarks h4 {
  color: #d6ba8a;
}
.item-remark {
  padding: 10px 14px;
  border-left: 4px solid var(--t-gold);
  border-radius: 4px;
  background: var(--t-gold-soft);
  color: var(--t-text);
  font-size: 18px;
  font-weight: 600;
  line-height: 1.7;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.remark-label {
  display: block;
  margin-bottom: 4px;
  color: #d6ba8a;
  font-size: 16px;
}
.special,
.expiry {
  color: #d6ba8a;
}
.item {
  margin: 14px 0;
  padding-top: 14px;
  border-top: 1px solid var(--t-border-light);
}
.item-summary {
  display: flex;
  align-items: center;
  gap: 14px;
  > div:last-child {
    min-width: 0;
    overflow-wrap: anywhere;
  }
}
.finished-image {
  width: 96px;
  height: 96px;
  flex: 0 0 96px;
  border-radius: 6px;
}
.image-placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  background: #221d30;
  color: var(--t-text-secondary);
  font-size: 12px;
}
.counts {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 14px;
  margin: 14px 0;
  font-size: 16px;
}
.counts strong {
  color: var(--t-success);
}
/* 出杯进度条：绿=已出品，金=制作中，剩余为待制作 */
.progress {
  display: flex;
  flex-basis: 100%;
  height: 8px;
  overflow: hidden;
  border-radius: 4px;
  background: rgba(154, 146, 168, 0.18);

  span {
    transition: width 0.3s;
  }
}
.progress__ready {
  background: var(--t-success);
}
.progress__making {
  background: var(--t-gold);
}
.elapsed {
  margin-left: 10px;
  font-size: 16px;
  font-weight: normal;
  color: var(--t-text-secondary);
  letter-spacing: 0;
}
.order.overdue .elapsed {
  color: var(--t-danger);
}
.materials {
  padding: 12px;
  border: 1px solid var(--t-border-light);
  border-radius: 6px;
  background: var(--t-panel);
}
.materials h5:not(:first-child) {
  margin-top: 20px;
}
.image-strip {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.image-strip .el-image {
  width: 88px;
  height: 88px;
  border-radius: 4px;
}
.process-list {
  list-style: none;
  padding: 0;
}
.process-list .el-image {
  width: 100%;
  max-width: 300px;
  height: 180px;
  border-radius: 4px;
}
.voucher-section,
.expiry {
  border-top: 1px solid var(--t-border-light);
  padding-top: 14px;
  margin-top: 14px;
}
.selection-hint {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 80px 20px;
  border: 1px dashed var(--t-border);
  border-radius: 6px;
  color: var(--t-text-secondary);
  text-align: center;
}
@media (max-width: 900px) {
  .production {
    padding: 16px;
    overflow-y: auto;
  }
  .workspace {
    display: block;
  }
  .overview {
    overflow: visible;
  }
  .flow-view,
  .flow-list {
    overflow: visible;
  }
  .detail {
    position: fixed;
    inset: 0;
    z-index: 20;
    overflow-y: auto;
    border: 1px solid var(--t-gold);
    box-shadow: 0 16px 48px rgba(0, 0, 0, 0.6);
  }
  .selection-hint {
    display: none;
  }
}
.production :deep(.el-button) {
  min-height: 44px;
  font-size: 16px;
}
.production :deep(.el-button:not(.el-button--primary):not(.el-button--danger)) {
  --el-button-bg-color: var(--t-panel-sub);
  --el-button-text-color: var(--t-text);
  --el-button-border-color: var(--t-border);
  --el-button-hover-bg-color: #353638;
  --el-button-hover-text-color: var(--t-gold-light);
  --el-button-hover-border-color: var(--t-gold);
}
.production :deep(.el-button--primary) {
  --el-button-bg-color: #d6b678;
  --el-button-text-color: #191919;
  --el-button-border-color: #d6b678;
  --el-button-hover-bg-color: #e5c991;
  --el-button-hover-text-color: #191919;
  --el-button-hover-border-color: #e5c991;
}
.production :deep(.el-input__wrapper) {
  min-height: 44px;
  background: var(--t-panel-sub);
  box-shadow: 0 0 0 1px var(--t-border) inset;
}
.production :deep(.el-input__inner) {
  color: var(--t-text);
  font-family: ui-monospace, Consolas, monospace;
  font-size: 16px;
}
.production :deep(.el-form-item__label) {
  font-size: 16px;
  color: var(--t-text);
}
.production :deep(.el-empty__description p) {
  color: var(--t-text-secondary);
}
.production :deep(.el-alert) {
  margin-bottom: 16px;
  --el-alert-bg-color: #382e20;
  --el-alert-text-color: #f0d49f;
}
.login-heading h2 {
  margin: 12px 0;
}
.login-heading p,
.login-note {
  color: var(--t-text-secondary);
  line-height: 1.7;
  font-size: 16px;
}
.eyebrow {
  letter-spacing: 3px;
  color: var(--t-gold-light);
}
.input-hint {
  display: flex;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  width: 100%;
  color: var(--t-text-secondary);
  font-size: 14px;
  line-height: 1.7;
  margin-top: 8px;
}
.validation-error {
  color: var(--t-danger);
  font-size: 14px;
}
.pair-submit {
  width: 100%;
}
.table-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 20px;
}
.table-filters button,
.area-filter select {
  min-height: 44px;
  padding: 8px 12px;
  border: 1px solid var(--t-border);
  border-radius: 6px;
  color: var(--t-text);
  background: var(--t-panel);
  font: inherit;
  cursor: pointer;
}
.table-filters button.active {
  color: var(--t-gold-light);
  border-color: var(--t-gold);
  background: var(--t-gold-soft);
}
.table-filters button:focus-visible,
summary:focus-visible {
  outline: 2px solid var(--t-gold-light);
  outline-offset: 2px;
}
.area-filter {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--t-text-secondary);
}
.cache-notice {
  padding: 12px;
  margin-bottom: 16px;
  border: 1px solid var(--t-warning);
  border-radius: 6px;
  color: #f0d49f;
  line-height: 1.7;
}
summary {
  min-height: 44px;
  align-content: center;
  cursor: pointer;
  color: var(--t-gold-light);
  overflow-wrap: anywhere;
}
.bill-summary {
  margin-top: 20px;
  padding: 12px;
  border: 1px solid var(--t-border);
  border-radius: 6px;
}
.detail {
  display: flex;
  flex-direction: column;
}
.detail > * {
  flex-shrink: 0;
}
.bill-summary {
  order: 2;
}
.detail > .section-heading {
  position: sticky;
  top: -20px;
  z-index: 2;
  padding: 12px 0;
  background: var(--t-panel);
}
.login-card :deep(.el-card__header) {
  border-color: var(--t-border);
}
.login-card :deep(.el-card__body) {
  padding: 24px;
}
@media (max-height: 700px) {
  .production:has(.login-card) {
    overflow-y: auto;
  }
  .login-card {
    margin: 0 auto;
  }
}
</style>
