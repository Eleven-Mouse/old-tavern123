<template>
  <view class="staff-page order-create">
    <view class="page-intro"
      ><text class="staff-kicker">TABLESIDE ORDERING</text
      ><text class="staff-heading">{{ addMode ? '为这桌加单' : '代客点单' }}</text
      ><text class="staff-caption">先选桌台，再选饮品；口味在选规格时备注。</text></view
    >
    <view class="table-selector staff-card">
      <view class="step-number">1</view
      ><view class="table-selector-main"
        ><text class="field-label">{{ addMode ? '当前桌台' : '送到哪一桌' }}</text
        ><picker
          :range="tableOptions"
          range-key="tableCode"
          :value="table ? tables.indexOf(table) + 1 : 0"
          :disabled="submitting || goodsLoading || addMode"
          @change="selectTable"
          ><view class="table-picker"
            >{{ table ? `${table.tableCode} · ${table.areaName || '未分区'}` : '请选择桌台' }}
            <text v-if="!addMode">⌄</text></view
          ></picker
        ></view
      >
    </view>
    <view class="member-section staff-card">
      <button
        class="member-toggle staff-plain"
        :disabled="submitting"
        @tap="showMember = !showMember"
      >
        <text>{{
          member
            ? `已识别 · ${member.nickname || '会员'}`
            : memberKeyword
              ? '会员待识别'
              : '绑定会员'
        }}</text
        ><text class="staff-caption"
          >{{ member ? '查看权益' : memberKeyword ? '请完成识别或清空' : '选填，不影响下单' }}
          {{ showMember ? '⌃' : '⌄' }}</text
        >
      </button>
      <view v-if="showMember" class="member-content"
        ><input
          v-model.trim="memberKeyword"
          class="staff-input"
          placeholder="会员码或手机号"
          :disabled="submitting || findingMember"
          @input="member = null"
        /><view class="member-actions"
          ><button
            class="staff-secondary"
            :disabled="submitting || findingMember"
            @tap="scanMember"
          >
            扫会员码</button
          ><button
            class="staff-primary"
            :loading="findingMember"
            :disabled="submitting || findingMember"
            @tap="findMember"
          >
            识别会员</button
          ><button v-if="member" class="staff-plain" :disabled="submitting" @tap="clearMember">
            取消绑定
          </button></view
        ><text v-if="member" class="staff-caption"
          >{{ member.levelName || '普通会员' }} · {{ member.mobile }} · 可用促销权益 ¥{{
            member.giftRemain
          }}；优惠以订单为准。</text
        ><text v-if="member" class="staff-caption">标签：{{ member.tags?.join('、') || '暂无' }} · 兑礼积分 {{ member.points || 0 }}（仅到店兑礼）</text></view
      >
    </view>
    <view class="menu-toolbar"
      ><view class="staff-section-head"
        ><text class="staff-section-title">选择饮品</text
        ><text class="staff-caption">{{
          totalQuantity ? `已选 ${totalQuantity} 份` : '按分类快速找饮品'
        }}</text></view
      ><input
        v-model.trim="productKeyword"
        class="staff-input"
        placeholder="搜索饮品名称"
        confirm-type="search"
      /><scroll-view scroll-x class="category-scroll"
        ><view class="category-tabs"
          ><button :class="{ selected: selectedCategory === '' }" @tap="selectedCategory = ''">
            全部</button
          ><button
            v-for="category in goods"
            :key="category.id"
            :class="{ selected: selectedCategory === String(category.id) }"
            @tap="selectedCategory = String(category.id)"
          >
            {{ category.name }}
          </button></view
        ></scroll-view
      ></view
    >
    <view v-if="goodsLoading" class="staff-empty">正在加载菜单…</view>
    <view v-else-if="goodsError" class="staff-empty">
      <text>{{ goodsError }}</text>
      <button class="staff-secondary" @tap="loadGoods">重试加载</button>
    </view>
    <view v-else-if="!table" class="staff-empty">先选择桌台，再为顾客点一杯。</view>
    <view v-else-if="!filteredGoods.length" class="staff-empty"
      >没有找到饮品，请更换分类或搜索词。</view
    >
    <view v-for="category in filteredGoods" :key="category.id" class="menu-category"
      ><text class="category-title">{{ category.name }}</text
      ><view class="product-list"
        ><view v-for="product in category.goodsList" :key="product.id" class="product staff-card"
          ><view class="product-cover"
            ><image v-if="product.image" :src="product.image" mode="aspectFill" /><text v-else>{{
              product.storeName?.slice(0, 1) || '饮'
            }}</text></view
          ><view class="product-info"
            ><text class="product-name">{{ product.storeName }}</text
            ><text class="product-price">{{ priceLabel(product) }}</text
            ><text v-if="quantity(product)" class="product-selected"
              >已选 {{ quantity(product) }} 份</text
            ></view
          ><button
            class="staff-secondary select-product"
            :disabled="submitting || goodsLoading || !canSelectProduct(product)"
            @tap="openProduct(product)"
          >
            选规格
          </button></view
        ></view
      ></view
    >
    <view class="order-note staff-card"
      ><text class="field-label">整单备注</text
      ><textarea
        v-model.trim="remark"
        :disabled="submitting"
        maxlength="200"
        auto-height
        placeholder="如：分两批上桌；单杯口味请在选规格时填写"
      />
    </view>
    <view v-if="cartExpanded" class="sheet-mask" @tap.self="cartExpanded = false"
      ><view class="cart-panel staff-sheet"
        ><view class="sheet-heading"
          ><view
            ><text class="staff-section-title">已选清单</text
            ><text class="staff-caption"
              >{{ table?.tableCode }} · {{ totalQuantity }} 份 · 优惠前 ¥{{ totalPrice }}</text
            ></view
          ><button class="staff-plain" @tap="cartExpanded = false">收起</button></view
        ><scroll-view scroll-y class="cart-scroll"
          ><view v-if="!cart.length" class="staff-empty">还没有选择饮品</view
          ><view v-for="item in cart" :key="item.lineId" class="cart-line"
            ><view
              ><text class="product-name">{{ item.name }}</text
              ><text class="staff-caption"
                >{{ item.spec.replace(/[,|]/g, ' / ') }} · ¥{{
                  Number(item.price).toFixed(2)
                }}</text
              ><text v-if="item.itemRemark" class="special-remark"
                >备注：{{ item.itemRemark }}</text
              ></view
            ><view class="stepper"
              ><button
                class="staff-secondary"
                :disabled="submitting"
                @tap="changeCartQuantity(item, -1)"
              >
                −</button
              ><text>{{ item.number }}</text
              ><button
                class="staff-secondary"
                :disabled="submitting"
                @tap="changeCartQuantity(item, 1)"
              >
                ＋
              </button></view
            ></view
          ></scroll-view
        ><button class="staff-primary" @tap="cartExpanded = false">继续选饮品</button></view
      ></view
    >
    <view v-if="selectedProduct" class="sheet-mask selection-mask"
      ><view class="selection-panel staff-sheet"
        ><view class="sheet-heading"
          ><view
            ><text class="staff-section-title">{{ selectedProduct.storeName }}</text
            ><text class="staff-caption">选好规格，再加入清单</text></view
          ><button class="staff-plain" @tap="selectedProduct = null">取消</button></view
        ><text class="field-label">规格 / 口味</text
        ><picker
          :range="specPickerOptions"
          range-key="label"
          :value="selectedSpecIndex + 1"
          @change="selectSpec"
          ><view class="spec-picker"
            >{{ selectedSku ? selectedSku.label : '请选择规格' }} <text>⌄</text></view
          ></picker
        ><view class="quantity-row"
          ><text class="field-label">数量</text
          ><view class="stepper"
            ><button
              class="staff-secondary"
              :disabled="selectedNumber <= 1"
              @tap="selectedNumber = Math.max(1, selectedNumber - 1)"
            >
              −</button
            ><text>{{ selectedNumber }}</text
            ><button class="staff-secondary" @tap="selectedNumber += 1">＋</button></view
          ></view
        ><text class="field-label">这份饮品的特殊要求</text
        ><textarea
          v-model.trim="selectedRemark"
          maxlength="200"
          placeholder="如少冰、无酒精或过敏要求，请与顾客核对"
        /><text class="staff-caption">同一条目多份共用备注；口味不同请分次加入。</text
        ><button class="staff-primary" :disabled="!selectedSku?.available" @tap="addSelected">
          加入清单{{
            selectedSku ? ` · ¥${(Number(selectedSku.price) * selectedNumber).toFixed(2)}` : ''
          }}
        </button></view
      ></view
    >
    <view class="footer"
      ><button
        class="footer-info"
        :disabled="submitting || !!selectedProduct"
        @tap="cartExpanded = !cartExpanded"
      >
        <text class="footer-count">已选 {{ totalQuantity }} 份 <text>⌃</text></text
        ><text class="footer-total">商品预估 ¥{{ totalPrice }}</text
        ><text class="staff-caption"
          >{{ table?.tableCode || '未选桌台' }} · 优惠后金额以订单为准</text
        ></button
      ><button
        class="staff-primary submit-btn"
        :loading="submitting"
        :disabled="
          submitting || findingMember || goodsLoading || !!selectedProduct || !cart.length || !table
        "
        @tap="submit"
      >
        {{ addMode ? '提交加单' : '提交订单' }}
      </button></view
    >
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import {
  staffGoods,
  staffTableList,
  staffFindMember,
} from '@/api/staff'
import { offlineContext } from '@/api/offline-order'
import { queue } from '@/utils/offline-queue'
import { productOptions } from '@/utils/product-options'
import { resolveImageUrl } from '@/utils/image'

const tables = ref([])
const tableOptions = computed(() => [{ tableCode: '请选择桌台' }, ...tables.value])
const table = ref(null)
const goods = ref([])
const showMember = ref(false),
  productKeyword = ref(''),
  selectedCategory = ref(''),
  cartExpanded = ref(false)
const filteredGoods = computed(() =>
  goods.value
    .filter((category) => !selectedCategory.value || String(category.id) === selectedCategory.value)
    .map((category) => ({
      ...category,
      goodsList: (category.goodsList || []).filter(
        (product) =>
          !productKeyword.value ||
          String(product.storeName || '')
            .toLowerCase()
            .includes(productKeyword.value.toLowerCase())
      )
    }))
    .filter((category) => category.goodsList.length)
)
const canSelectProduct = (product) => productOptions(product).some((option) => option.available)
const priceLabel = (product) => {
  const options = productOptions(product).filter((option) => option.available)
  if (!options.length) return '暂不可售'
  const prices = options.map((option) => Number(option.price))
  return `¥${Math.min(...prices).toFixed(2)}${new Set(prices).size > 1 ? ' 起' : ''}`
}
const cart = ref([])
const remark = ref('')
const submitting = ref(false)
const addMode = ref(false)
const goodsLoading = ref(false)
const goodsError = ref('')
const selectedProduct = ref(null)
const selectedSpecIndex = ref(-1)
const selectedNumber = ref(1)
const selectedRemark = ref('')
const specOptions = computed(() => productOptions(selectedProduct.value))
const specPickerOptions = computed(() => [{ label: '请选择规格' }, ...specOptions.value])
const selectedSku = computed(() => specOptions.value[selectedSpecIndex.value])
const memberKeyword = ref('')
const member = ref(null)
const findingMember = ref(false)
let pendingId = ''
const context = ref(null)
const cacheKey = () => `staff-menu-${uni.getStorageSync('staffUserId')}-${table.value.tableId}`
const clearMember = () => {
  member.value = null
  memberKeyword.value = ''
}
const findMember = async () => {
  if (submitting.value || findingMember.value) return
  member.value = null
  const value = memberKeyword.value.trim()
  if (!value) return uni.showToast({ title: '请输入会员码或手机号', icon: 'none' })
  findingMember.value = true
  try {
    member.value = await staffFindMember(
      /^\d{11}$/.test(value) ? { mobile: value } : { memberCode: value }
    )
  } finally {
    findingMember.value = false
  }
}
const scanMember = () =>
  uni.scanCode({
    success: async ({ result }) => {
      memberKeyword.value = result
      await findMember()
    }
  })
const totalQuantity = computed(() => cart.value.reduce((total, item) => total + item.number, 0))
const totalPrice = computed(() =>
  (
    cart.value.reduce(
      (total, item) => total + Math.round(Number(item.price) * 100) * item.number,
      0
    ) / 100
  ).toFixed(2)
)
const quantity = (product) =>
  cart.value
    .filter((item) => item.id === product.id)
    .reduce((total, item) => total + item.number, 0)
const loadGoods = async () => {
  if (!table.value || goodsLoading.value) return
  const token = uni.getStorageSync('staffAccessToken')
  let stage = '获取桌台会话'
  goodsLoading.value = true
  goodsError.value = ''
  goods.value = []
  context.value = null
  try {
    const nextContext = await offlineContext(table.value.tableId)
    if (token !== uni.getStorageSync('staffAccessToken')) return
    if (!uni.getStorageSync('staffUserId')) uni.setStorageSync('staffUserId', nextContext.staffId)
    stage = '加载菜单'
    const nextGoods = ((await staffGoods(table.value.shopId)) || []).map((item) => ({
      ...item,
      image: resolveImageUrl(item.image)
    }))
    if (token !== uni.getStorageSync('staffAccessToken')) return
    context.value = nextContext
    goods.value = nextGoods
    try {
      uni.setStorageSync(cacheKey(), { context: nextContext, goods: nextGoods })
    } catch { /* 缓存写入失败不影响本次在线点单。 */ }
  } catch (error) {
    if (token !== uni.getStorageSync('staffAccessToken')) return
    // 只有请求传输失败才尝试离线缓存，权限和业务拒绝必须保留真实原因。
    const networkFailure = !error.auth && !error.business && (error.cause || error.errMsg)
    if (networkFailure) {
      let cached
      try { cached = uni.getStorageSync(cacheKey()) } catch { /* 缓存不可读时保留人工点单入口。 */ }
      if (cached?.context && cached.goods?.length) {
        context.value = cached.context
        goods.value = cached.goods
        return
      }
      goodsError.value = '网络请求失败，且没有缓存菜单或桌台会话，请重试或人工点单'
    } else {
      goodsError.value = `${stage}失败：${error.message || '服务暂不可用，请重试'}`
    }
    uni.showToast({ title: goodsError.value, icon: 'none' })
  } finally {
    goodsLoading.value = false
  }
}
const selectTable = async ({ detail }) => {
  if (submitting.value || goodsLoading.value) return
  table.value = tables.value[Number(detail.value) - 1] || null
  cart.value = []
  goods.value = []
  selectedCategory.value = ''
  productKeyword.value = ''
  cartExpanded.value = false
  selectedProduct.value = null
  if (table.value) await loadGoods()
}
const openProduct = (product) => {
  if (submitting.value || goodsLoading.value) return
  const options = productOptions(product)
  if (!options.some((option) => option.available))
    return uni.showToast({ title: '暂无可售规格，请刷新商品', icon: 'none' })
  selectedProduct.value = product
  selectedSpecIndex.value = options.length === 1 ? 0 : -1
  selectedNumber.value = 1
  selectedRemark.value = ''
}
const selectSpec = ({ detail }) => {
  selectedSpecIndex.value = Number(detail.value) - 1
}
const skuQuantity = (id, spec) =>
  cart.value
    .filter((item) => item.id === id && item.spec === spec)
    .reduce((sum, item) => sum + item.number, 0)
const addSelected = () => {
  if (submitting.value || goodsLoading.value) return
  const product = selectedProduct.value,
    sku = selectedSku.value,
    count = Number(selectedNumber.value)
  if (!product || !sku?.available) return uni.showToast({ title: '请选择可售规格', icon: 'none' })
  if (!Number.isInteger(count) || count < 1)
    return uni.showToast({ title: '请输入有效数量', icon: 'none' })
  if (sku.stock !== null && skuQuantity(product.id, sku.spec) + count > sku.stock)
    return uni.showToast({ title: '该规格库存不足', icon: 'none' })
  const itemRemark = selectedRemark.value.trim()
  const item = cart.value.find(
    (line) => line.id === product.id && line.spec === sku.spec && line.itemRemark === itemRemark
  )
  if (item) item.number += count
  else
    cart.value.push({
      lineId: `${Date.now()}-${Math.random().toString(36).slice(2)}`,
      id: product.id,
      name: product.storeName,
      price: sku.price,
      spec: sku.spec,
      stock: sku.stock,
      number: count,
      itemRemark
    })
  selectedProduct.value = null
}
const changeCartQuantity = (item, delta) => {
  if (submitting.value) return
  const index = cart.value.findIndex((line) => line.lineId === item.lineId)
  if (index < 0) return
  if (delta > 0 && item.stock !== null && skuQuantity(item.id, item.spec) + delta > item.stock) {
    return uni.showToast({ title: '该规格库存不足', icon: 'none' })
  }
  cart.value[index].number += delta
  if (cart.value[index].number <= 0) cart.value.splice(index, 1)
}
const submit = async () => {
  if (submitting.value || findingMember.value || goodsLoading.value || selectedProduct.value) return
  if (memberKeyword.value && !member.value) {
    showMember.value = true
    return uni.showToast({ title: '请先识别会员或清空会员输入', icon: 'none' })
  }
  if (!table.value) return uni.showToast({ title: '请选择桌台', icon: 'none' })
  if (addMode.value && !table.value.currentOrderId) return uni.showToast({ title: '缺少原订单，无法离线加单', icon: 'none' })
  if (!cart.value.length) return uni.showToast({ title: '请选择商品', icon: 'none' })
  submitting.value = true
  try {
    const data = {
      tableId: table.value.tableId,
      shopId: String(table.value.shopId),
      orderType: 'desk',
      gettime: 0,
      remark: remark.value,
      productId: cart.value.map((item) => String(item.id)),
      spec: cart.value.map((item) => item.spec.replace(/,/g, '|')),
      number: cart.value.map((item) => String(item.number)),
      itemRemark: cart.value.map((item) => item.itemRemark),
      ...(member.value ? { memberId: member.value.memberId } : {})
    }
    if (!context.value) throw new Error('没有原桌台会话，无法保存请求，请人工点单')
    if (pendingId) {
      uni.navigateTo({ url: '/pages/order/pending' })
      return
    }
    const requestId = `${Date.now()}-${Math.random().toString(36).slice(2)}-${Math.random().toString(36).slice(2)}`
    const entry = queue.enqueue({ orderModel: 2, requestId, staffId: context.value.staffId, memberId: member.value?.memberId || 0,
      sessionToken: context.value.sessionToken, expectedTotal: totalPrice.value, expectedPrices: cart.value.map(i => String(i.price)),
      targetOrderId: addMode.value ? table.value.currentOrderId : null, order: data
    }, { tableCode: table.value.tableCode, items: cart.value.map(i => `${i.name}×${i.number}`).join('、') })
    pendingId = entry.id
    await queue.flush(entry.id)
    const saved = queue.list().find(e => e.id === pendingId)
    uni.showToast({ title: saved?.state === 'DELIVERED' ? '已送达门店' : '已保存本机，尚未送达吧台', icon: 'none' })
    setTimeout(() => uni.navigateBack(), 600)
  } catch (e) {
    uni.showToast({ title: e.message || '保存失败，未发送请求', icon: 'none' })
  } finally {
    submitting.value = false
  }
}
onLoad(async (option) => {
  const key = `staff-tables-${uni.getStorageSync('staffUserId')}`
  try { tables.value = (await staffTableList()) || []; uni.setStorageSync(key, tables.value) }
  catch { tables.value = uni.getStorageSync(key) || [] }
  addMode.value = option.mode === 'add'
  const tableId = Number(option.tableId)
  if (tableId) {
    table.value = tables.value.find((item) => item.tableId === tableId)
    if (table.value) await loadGoods()
  }
})
</script>

<style lang="scss" scoped>
.order-create {
  padding-bottom: calc(210rpx + env(safe-area-inset-bottom));
}
.page-intro {
  margin-bottom: 28rpx;
}
.page-intro .staff-caption {
  margin-top: 12rpx;
}
.table-selector {
  display: flex;
  align-items: center;
  gap: 20rpx;
  padding: 24rpx;
}
.step-number {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 72rpx;
  height: 72rpx;
  flex-shrink: 0;
  border-radius: 18rpx;
  color: var(--staff-primary);
  background: var(--staff-primary-soft);
  font-size: 32rpx;
  font-weight: 700;
}
.table-selector-main {
  flex: 1;
  min-width: 0;
}
.field-label {
  display: block;
  font-size: 26rpx;
  font-weight: 600;
}
.table-selector .field-label {
  color: var(--gothic-text-secondary);
  font-size: 22rpx;
}
.table-picker {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 64rpx;
  font-size: 32rpx;
  font-weight: 600;
}
.member-section {
  margin-top: 16rpx;
  overflow: hidden;
}
.staff-page .member-toggle {
  justify-content: space-between;
  width: 100%;
  color: var(--gothic-text);
  padding: 20rpx 24rpx;
}
.member-toggle .staff-caption {
  font-size: 22rpx;
}
.member-content {
  display: flex;
  flex-direction: column;
  gap: 20rpx;
  padding: 0 24rpx 24rpx;
}
.member-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
}
.member-actions button {
  flex: 1;
  font-size: 24rpx;
  padding: 0 12rpx;
}
.menu-toolbar {
  position: sticky;
  top: 0;
  z-index: 3;
  padding-top: 1rpx;
  background: var(--gothic-page-bg);
}
.category-scroll {
  width: 100%;
  white-space: nowrap;
}
.category-tabs {
  display: flex;
  gap: 12rpx;
  padding: 18rpx 0;
}
.category-tabs button {
  flex-shrink: 0;
  min-height: max(76rpx, 44px);
  padding: 0 24rpx;
  background: var(--gothic-card-bg);
  color: var(--gothic-text-secondary);
  font-size: 24rpx;
  border: 1rpx solid var(--gothic-border-light);
  border-radius: 14rpx;
}
.category-tabs .selected {
  color: var(--staff-on-primary);
  background: var(--staff-primary);
  border-color: var(--staff-primary);
}
.category-title {
  display: block;
  margin: 24rpx 0 16rpx;
  font-size: 28rpx;
  font-weight: 600;
}
.product-list {
  display: grid;
  gap: 16rpx;
}
.product {
  display: flex;
  align-items: center;
  gap: 20rpx;
  padding: 22rpx;
}
.product-cover {
  width: 104rpx;
  height: 112rpx;
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  border-radius: 16rpx;
  color: var(--gothic-gold-text);
  background: var(--gothic-card-sub-bg);
  font-size: 42rpx;
  font-family: serif;
}
.product-cover image {
  width: 100%;
  height: 100%;
}
.product-info {
  flex: 1;
  min-width: 0;
}
.product-name {
  display: block;
  font-size: 28rpx;
  line-height: 1.5;
  font-weight: 600;
  overflow-wrap: anywhere;
}
.product-price {
  display: block;
  margin-top: 8rpx;
  font-size: 26rpx;
  font-weight: 600;
  color: var(--staff-primary);
}
.product-selected {
  display: block;
  margin-top: 6rpx;
  color: var(--gothic-gold-text);
  font-size: 22rpx;
}
.staff-page .select-product {
  flex-shrink: 0;
  min-height: max(80rpx, 44px);
  padding: 0 18rpx;
  font-size: 24rpx;
}
.order-note {
  display: flex;
  flex-direction: column;
  gap: 16rpx;
  padding: 24rpx;
  margin: 28rpx 0;
}
.order-note textarea,
.staff-sheet textarea {
  width: 100%;
  min-height: 128rpx;
  padding: 20rpx;
  border-radius: 14rpx;
  background: var(--gothic-card-sub-bg);
  font-size: 26rpx;
  line-height: 1.5;
}
.sheet-mask {
  position: fixed;
  inset: 0;
  z-index: 30;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  background: rgba(20, 30, 25, 0.5);
}
.staff-sheet {
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  gap: 24rpx;
  width: 100%;
  max-width: 680px;
  max-height: 88vh;
  padding: 24rpx 28rpx calc(28rpx + env(safe-area-inset-bottom));
  overflow-y: auto;
  border-radius: 32rpx 32rpx 0 0;
  background: var(--gothic-card-bg);
}
.sheet-heading,
.quantity-row,
.stepper {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
}
.spec-picker {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: max(96rpx, 44px);
  padding: 16rpx 24rpx;
  border: 1rpx solid var(--gothic-border);
  border-radius: 16rpx;
  font-size: 28rpx;
}
.stepper {
  justify-content: flex-start;
  flex-shrink: 0;
}
.stepper button {
  width: 80rpx;
  min-height: max(80rpx, 44px);
  padding: 0;
  font-size: 32rpx;
}
.stepper > text {
  min-width: 36rpx;
  text-align: center;
  font-size: 28rpx;
}
.cart-scroll {
  height: 48vh;
}
.cart-line {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 20rpx;
  padding: 24rpx 0;
  border-top: 1rpx solid var(--gothic-border-light);
}
.cart-line > view:first-child {
  flex: 1;
  min-width: 220rpx;
}
.special-remark {
  display: block;
  margin-top: 12rpx;
  padding: 12rpx 16rpx;
  border-radius: 10rpx;
  color: var(--gothic-warning);
  background: var(--staff-warning-bg);
  font-size: 24rpx;
}
.footer {
  position: fixed;
  bottom: 0;
  left: 0;
  right: 0;
  z-index: 8;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
  padding: 20rpx 28rpx calc(20rpx + env(safe-area-inset-bottom));
  border-top: 1rpx solid var(--gothic-border-light);
  background: var(--gothic-card-bg);
}
.staff-page .footer-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4rpx;
  padding: 0;
  border-radius: 0;
  background: transparent;
  color: var(--gothic-text);
  text-align: left;
}
.footer-count {
  font-size: 22rpx;
  color: var(--gothic-text-secondary);
}
.footer-total {
  font-size: 30rpx;
  font-weight: 700;
}
.footer-info .staff-caption {
  font-size: 20rpx;
}
.staff-page .submit-btn {
  flex-shrink: 0;
  min-width: 200rpx;
  min-height: max(96rpx, 44px);
}
@media (min-width: 768px) {
  .product-list {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .footer {
    max-width: 1200px;
    margin: auto;
  }
}
@media (min-width: 768px) {
  .product {
    gap: 12px;
    padding: 16px;
  }
  .product-cover {
    width: 64px;
    height: 72px;
    font-size: 28px;
  }
  .product-name {
    font-size: 16px;
  }
  .product-price {
    font-size: 15px;
  }
  .product-selected {
    font-size: 12px;
  }
  .staff-page .select-product {
    min-height: 44px;
    padding: 0 12px;
    font-size: 14px;
  }
}
</style>
