<template>
			<view class="table-receipt">
				<view class="receipt-head"><text class="receipt-table">{{ bill.tableCode }} 桌</text><text class="receipt-tag">{{ hasUnpaid ? '用餐中' : '已结清' }}</text></view>
				<text class="receipt-caption">本次已点 {{ bill.quantity }} 份 · {{ records.length }} 次点单</text>
				<view class="receipt-total"><text class="receipt-caption">本桌待付</text><text class="receipt-amount">¥{{ billMoney(bill.unpaidAmount) }}</text></view>
				<view class="receipt-row receipt-caption"><text>已付 ¥{{ billMoney(bill.paidAmount) }}</text><text>优惠 ¥{{ billMoney(bill.discountAmount) }}</text></view>
				<view v-if="Number(bill.onlinePendingAmount) > 0" class="receipt-notice">有付款正在确认，请勿重复支付</view>
				<view class="receipt-section">
					<view class="receipt-row receipt-heading"><text>已点酒水</text><text class="receipt-caption">共 {{ bill.quantity }} 份</text></view>
					<view v-for="line in visibleBillItems" :key="line.key" class="receipt-goods">
						<table-item-thumbnail v-if="line.image && line.id" :item-id="line.id" :image="line.image" class="receipt-thumb" />
						<view class="receipt-goods-info"><text class="receipt-goods-name">{{ line.title }}</text><text v-if="line.spec" class="receipt-caption">{{ line.spec }}</text><text v-if="line.remark" class="receipt-caption">{{ line.remark }}</text><text class="receipt-progress">{{ line.progress }}</text></view>
						<view class="receipt-goods-price"><text>¥{{ billMoney(line.lineAmount) }}</text><text class="receipt-caption">×{{ line.number }}</text></view>
					</view>
					<button v-if="billItems.length > 4" class="receipt-expand" @tap="showAllItems = !showAllItems">{{ showAllItems ? '收起酒水' : `展开全部 ${billItems.length} 款酒水` }} {{ showAllItems ? '⌃' : '⌄' }}</button>
				</view>
				<view class="receipt-section">
					<view class="receipt-row receipt-heading" @tap="showBatches = !showBatches"><text>点单记录</text><text class="receipt-caption">{{ records.length }} 次 · {{ showBatches ? '收起 ⌃' : '展开 ⌄' }}</text></view>
					<text v-if="!showBatches" class="receipt-caption">首次下单与后续加单均已计入本桌账单</text>
					<view v-for="(item, index) in showBatches ? records : []" :key="item.batchId || item.orderNo" class="receipt-batch" @tap="$emit('detail', item.orderNo)">
						<view class="receipt-row"><text>{{ (item.batchNo ?? index) === 0 ? '首次下单' : `第 ${item.batchNo ?? index} 次加单` }}</text><text class="receipt-caption">{{ billState(item) }} ›</text></view>
						<text class="receipt-caption">{{ formatDateTime(item.createTime) }}</text>
						<text class="receipt-caption">{{ batchSummary(item) }}</text>
						<text v-if="item.remark" class="receipt-caption">备注：{{ item.remark }}</text>
						<text>{{ item.batchId ? '本次新增' : item.paid ? '已付' : '应付' }} ¥{{ billMoney(item.payableAmount) }}</text>
					</view>
				</view>
				<view class="receipt-section"><view class="receipt-row receipt-caption"><text>商品合计</text><text>¥{{ billMoney(bill.originalAmount) }}</text></view><view class="receipt-row receipt-caption"><text>优惠合计</text><text>−¥{{ billMoney(bill.discountAmount) }}</text></view></view>
			</view>
</template>
<script setup>
import { ref, computed } from 'vue'
import TableItemThumbnail from '@/components/table-item-thumbnail/table-item-thumbnail.vue'
import { groupBillItems } from '@/utils/table-bill'
import { formatDateTime } from '@/utils/util'
const props = defineProps({ bill: { type: Object, required: true } })
defineEmits(['detail'])
const showAllItems = ref(true)
const showBatches = ref(true)
const records = computed(() => props.bill.batches?.length ? props.bill.batches : props.bill.orders)
const billItems = computed(() => groupBillItems(records.value))
const visibleBillItems = computed(() => showAllItems.value ? billItems.value : billItems.value.slice(0, 4))
const hasUnpaid = computed(() => props.bill.orders.some(order => !order.paid))
const billMoney = value => Number(value || 0).toFixed(2)
const batchSummary = item => (item.submittedItems || item.items || []).map(line => `${line.title} ×${line.number}`).join('、')
const billState = order => order.onlinePending ? '线上支付待确认' : order.paid ? '已结账' : ({ '-10': '已取消', 10: '历史待核对', 20: '待制作', 30: '制作中', 40: '已出品', 50: '已上桌', 60: '待结账' }[order.state] || '处理中')
</script>
<style lang="scss" scoped>
.table-receipt { padding: 32rpx; border: 1rpx solid $border-color; border-top: 3rpx solid $color-primary; border-radius: 20rpx; background: linear-gradient(155deg, #30251e, $bg-color 40%); color: $text-color-base; }
.receipt-head, .receipt-row { display: flex; justify-content: space-between; align-items: center; gap: 16rpx; }
.receipt-table { font-size: 38rpx; font-family: $font-heading; }
.receipt-tag { color: #d4ae57; font-size: 22rpx; padding: 6rpx 16rpx; border-radius: 20rpx; background: $color-primary-bg; }
.receipt-caption { color: $text-color-assist; font-size: 23rpx; line-height: 1.7; }
.receipt-total { display: flex; flex-direction: column; margin: 36rpx 0 20rpx; }
.receipt-amount { margin-top: 8rpx; font-size: 68rpx; font-weight: 600; }
.receipt-notice { margin-top: 20rpx; color: $color-warning; font-size: 24rpx; }
.receipt-section { margin-top: 28rpx; padding-top: 28rpx; border-top: 1rpx dashed $border-color-strong; }
.receipt-heading { font-size: 29rpx; margin-bottom: 18rpx; }
.receipt-goods { display: flex; gap: 20rpx; padding: 20rpx 0; }
.receipt-thumb { width: 88rpx; height: 88rpx; border-radius: 12rpx; flex-shrink: 0; background: $bg-color-grey; }
.receipt-goods-info { display: flex; flex-direction: column; flex: 1; min-width: 0; gap: 4rpx; }
.receipt-goods-name { font-size: 28rpx; overflow-wrap: break-word; }
.receipt-progress { color: #d4ae57; font-size: 22rpx; line-height: 1.7; }
.receipt-goods-price { display: flex; flex-direction: column; align-items: flex-end; font-size: 26rpx; flex-shrink: 0; }
.receipt-expand { margin-top: 12rpx; padding: 8rpx; background: transparent; color: $text-color-assist; font-size: 24rpx; }
.receipt-expand::after, .receipt-footer button::after { border: 0; }
.receipt-batch { display: flex; flex-direction: column; gap: 8rpx; padding: 24rpx 0; border-top: 1rpx solid $border-color; font-size: 25rpx; }
</style>
