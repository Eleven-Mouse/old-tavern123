<template>
  <view class="page staff-page">
    <text class="staff-kicker">MEMBER SERVICE</text>
    <text class="staff-heading">{{ bindingOrderId ? '为订单绑定会员' : '会员服务' }}</text>
    <text class="staff-caption member-intro">手机号或会员码，任选一种识别会员身份。</text>
    <button v-if="!bindingOrderId" class="btn-ghost invitation-link" @tap="openInvitation">
      ＋ 新客引导绑定 <text>›</text>
    </button>
    <view class="card">
      <input
        v-model="keyword"
        placeholder="输入会员码或手机号"
        placeholder-class="placeholder"
        :disabled="binding || loading || consumptionLoading"
        @input="member = null"
      />
      <view class="actions">
        <button size="mini" class="btn-ghost" @tap="scan">扫码识别</button>
        <button
          size="mini"
          class="btn-primary"
          :loading="loading"
          :disabled="loading || consumptionLoading"
          @tap="find"
        >
          查询会员
        </button>
      </view>
    </view>
    <view v-if="member" class="card">
      <view class="member-head">
        <text class="title">{{ member.nickname || '会员' }}</text>
        <text class="member-code">{{ member.memberCode || '--' }}</text>
      </view>
      <button
        v-if="bindingOrderId"
        size="mini"
        class="btn-primary"
        :loading="binding"
        :disabled="binding || loading"
        @tap="bindOrder"
      >
        {{ bindingBatchId ? '仅绑定本次点单并应用权益' : '绑定当前订单并应用会员权益' }}
      </button>
      <view class="info-row"
        ><text class="info-label">等级</text
        ><text class="info-value">{{ member.levelName || '普通会员' }}</text></view
      >
      <view class="info-row"
        ><text class="info-label">标签</text
        ><text>{{ member.tags?.join('、') || '暂无' }}</text></view
      >
      <view class="info-row"
        ><text class="info-label">手机号</text><text>{{ member.mobile || '--' }}</text></view
      >
      <view class="info-row"><text class="info-label">兑礼积分</text><text>{{ member.points ?? '—' }}（仅到店兑换礼品）</text></view>
      <view class="info-row"><text class="info-label">资格期限</text><text>{{ member.expireTime || '长期有效／普通会员' }}</text></view>
      <view class="info-row">
        <text class="info-label">可用促销权益</text>
        <text class="info-highlight">¥{{ member.giftRemain }}</text>
      </view>
      <view class="info-row">
        <text class="info-label">即将到期</text>
        <text class="info-value" :class="{ 'info-warn': member.expiringGifts.length > 0 }"
          >{{ member.expiringGifts.length }} 笔</text
        >
      </view>
      <view
        v-for="gift in member.expiringGifts.filter((item) => item.source !== 4)"
        :key="gift.id"
        class="expire-item"
        >{{ gift.reason }}：¥{{ gift.remainAmount }} · {{ gift.expireTime }} 到期</view
      >
      <view v-for="(gift, index) in birthdayGifts" :key="index" class="expire-item"
        >{{ gift.reason }}：¥{{ gift.remainAmount }} · {{ gift.expireTime }} 到期</view
      >
      <text class="title">消费记录</text>
      <text class="info-label"
        >仅统计已结账堂食订单；出杯数按商品份数计，含赠饮、不含已退明细。</text
      >
      <view
        v-for="record in consumptionRecords"
        :key="record.order.orderId"
        class="consumption-item"
      >
        <text>订单 #{{ record.order.orderNo }}</text>
        <text
          >结账 ¥{{ record.order.paidAmount }} · 出杯数 {{ record.order.cupCount }} ·
          {{ record.order.amountSource }}</text
        >
        <text class="info-label">{{ record.order.consumedAt || '未记录结账时间' }}</text>
        <text class="info-label">{{ benefitText(record) }}</text>
      </view>
      <text v-if="!consumptionLoading && !consumptionRecords.length" class="info-label"
        >暂无已结账消费记录</text
      >
      <button
        v-if="consumptionRecords.length < consumptionTotal"
        size="mini"
        class="btn-ghost"
        :loading="consumptionLoading"
        :disabled="consumptionLoading"
        @tap="loadConsumption(false)"
      >
        加载更多
      </button>
    </view>
    <view v-if="!member && !loading" class="staff-empty"
      >扫描会员码或输入信息，查看等级、权益与消费记录。</view
    >
    <StaffNav v-if="!bindingOrderId" active="members" />
  </view>
</template>
<script setup>
import StaffNav from '@/components/StaffNav.vue'
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import {
  staffFindMember,
  staffBirthdayGifts,
  staffMemberConsumption,
  staffBindOrderMember,
  staffBindBatchMember
} from '@/api/staff'
const openInvitation = () => uni.navigateTo({ url: '/pages/member/invite' })
const bindingOrderId = ref('')
const bindingBatchId = ref('')
const bindingVersion = ref(0)
const binding = ref(false)
const bindingRequestId = `${Date.now()}-${Math.random().toString(36).slice(2)}`
onLoad((option) => {
  bindingOrderId.value = option.orderId || ''
  bindingBatchId.value = option.batchId || ''
  bindingVersion.value = Number(option.expectedVersion)
})
const bindOrder = async () => {
  if (binding.value || !member.value) return
  const { confirm } = await new Promise((resolve) =>
    uni.showModal({
      title: '绑定会员',
      content:
        '请与顾客核对身份。绑定后将应用会员等级折扣，并自动消耗可用促销权益抵扣本单；本单不可更换会员。',
      success: resolve,
      fail: () => resolve({ confirm: false })
    })
  )
  if (!confirm) return
  binding.value = true
  try {
    const bind = data => bindingBatchId.value ? staffBindBatchMember(bindingOrderId.value, bindingBatchId.value, data) : staffBindOrderMember(bindingOrderId.value, data)
    const preview = await bind({
      memberId: member.value.memberId,
      expectedVersion: bindingVersion.value,
      requestId: bindingRequestId
    })
    uni.showToast({ title: `已绑定，应付 ¥${preview.payableAmount}`, icon: 'none' })
    setTimeout(() => uni.navigateBack(), 800)
  } finally {
    binding.value = false
  }
}
const keyword = ref('')
const loading = ref(false)
const member = ref(null)
const birthdayGifts = ref([])
const consumptionRecords = ref([])
const consumptionTotal = ref(0)
const consumptionPage = ref(1)
const consumptionLoading = ref(false)
const loadConsumption = async (reset = false) => {
  if (!member.value || consumptionLoading.value) return
  if (reset) {
    consumptionRecords.value = []
    consumptionTotal.value = 0
    consumptionPage.value = 1
  }
  consumptionLoading.value = true
  try {
    const data = await staffMemberConsumption(member.value.memberCode, consumptionPage.value)
    consumptionRecords.value.push(...data.list)
    consumptionTotal.value = data.total
    consumptionPage.value++
  } finally {
    consumptionLoading.value = false
  }
}
const find = async () => {
  if (binding.value || loading.value || consumptionLoading.value) return
  if (!keyword.value.trim()) return uni.showToast({ title: '请输入会员码或手机号', icon: 'none' })
  loading.value = true
  member.value = null
  birthdayGifts.value = []
  consumptionRecords.value = []
  consumptionTotal.value = 0
  try {
    const value = keyword.value.trim()
    member.value = await staffFindMember(
      /^\d{11}$/.test(value) ? { mobile: value } : { memberCode: value }
    )
    const [gifts] = await Promise.all([
      staffBirthdayGifts(member.value.memberCode),
      loadConsumption(true)
    ])
    birthdayGifts.value = gifts
  } finally {
    loading.value = false
  }
}
const benefitNames = { 1: '折扣', 2: '赠饮', 3: '生日礼', 4: '优先预订', 5: '促销抵扣' }
const benefitText = (record) => {
  const values = record.benefits.map(
    (item) => `${benefitNames[item.type] || '权益'} ${item.value || ''}`
  )
  for (const [label, key] of [
    ['订单优惠', 'discountAmount'],
    ['会员券', 'couponAmount'],
    ['平台券', 'voucherAmount']
  ])
    if (Number(record.order[key]) > 0) values.push(`${label} ¥${record.order[key]}`)
  if (Number(record.order.promotionAmount) > 0 && !record.benefits.some((item) => item.type === 5))
    values.push(`促销抵扣 ¥${record.order.promotionAmount}`)
  return values.join('；') || '无关联权益流水'
}
const scan = () =>
  uni.scanCode({
    success: ({ result }) => {
      keyword.value = result
      find()
    }
  })
</script>
<style lang="scss" scoped>
.page {
  min-height: 100vh;
  padding: 32rpx;
  color: var(--gothic-text);
  background: var(--gothic-page-bg);
}
.consumption-item {
  display: flex;
  flex-direction: column;
  gap: 12rpx;
  padding-bottom: 24rpx;
  border-bottom: 1rpx solid var(--gothic-border-light);
  font-size: 26rpx;
}
.card {
  display: flex;
  flex-direction: column;
  gap: 24rpx;
  margin-bottom: 24rpx;
  padding: 32rpx;
  border: 1rpx solid var(--gothic-border);
  border-radius: 12rpx;
  background: var(--gothic-card-bg);
}
input {
  height: 88rpx;
  padding: 0 24rpx;
  color: var(--gothic-text);
  border: 1rpx solid var(--gothic-border);
  border-radius: 8rpx;
  background: var(--gothic-card-sub-bg);
  transition: border-color 0.2s;

  &:focus {
    border-color: var(--gothic-gold);
  }
}
.placeholder {
  color: var(--gothic-text-disabled);
}
.actions {
  display: flex;
  gap: 24rpx;
}
.btn-ghost,
.btn-primary {
  margin: 0;
  height: 72rpx;
  line-height: 70rpx;
  padding: 0 40rpx;
  border-radius: 999rpx;
  font-size: 24rpx;
  &::after {
    border: none;
  }
}
.btn-ghost {
  color: var(--gothic-gold-text);
  border: 1rpx solid var(--gothic-gold-border-soft);
  background: var(--gothic-gold-soft);

  &:active {
    color: var(--gothic-gold-text-hover);
    background: rgba(184, 146, 74, 0.2);
  }
}
.btn-primary {
  color: var(--gothic-on-gold);
  background: var(--gothic-gold);
  font-weight: 600;

  &:active {
    background: var(--gothic-gold-active);
  }
}
.member-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 16rpx;
  padding-bottom: 20rpx;
  border-bottom: 1rpx solid var(--gothic-border-light);
}
.title {
  font-size: 32rpx;
  font-weight: 600;
  letter-spacing: 1rpx;
}
.member-code {
  color: var(--gothic-text-secondary);
  font-size: 24rpx;
}
.info-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
  padding-bottom: 16rpx;
  border-bottom: 1rpx solid var(--gothic-border-light);
  font-size: 28rpx;
}
.info-label {
  color: var(--gothic-text-secondary);
  font-size: 26rpx;
  letter-spacing: 0.5rpx;
}
.info-highlight {
  color: var(--gothic-warning);
  font-size: 30rpx;
  font-weight: 600;
}
.info-warn {
  color: var(--gothic-warning);
}
.expire-item {
  color: var(--gothic-warning);
  font-size: 24rpx;
}

.page.staff-page {
  padding: 32rpx 28rpx calc(180rpx + env(safe-area-inset-bottom));
}
.member-intro {
  margin: 12rpx 0 24rpx;
}
.page .card {
  padding: 26rpx;
  gap: 24rpx;
  border-radius: 24rpx;
  border-color: var(--gothic-border-light);
  box-shadow: var(--staff-shadow);
}
.page .actions {
  gap: 16rpx;
}
.page .actions button {
  flex: 1;
}
.page input {
  box-sizing: border-box;
  width: 100%;
  height: 96rpx;
  padding: 0 22rpx;
  border-radius: 16rpx;
  font-size: 28rpx;
}
.page .btn-primary {
  background: var(--staff-primary);
  color: var(--staff-on-primary);
  border: none;
}
.page .btn-ghost {
  color: var(--staff-primary);
  background: var(--staff-primary-soft);
  border: none;
}
.page .invitation-link {
  width: 100%;
  margin-bottom: 24rpx;
  justify-content: space-between;
  padding: 0 24rpx;
}
.page .info-highlight {
  color: var(--staff-primary);
}
.page .consumption-item {
  padding: 20rpx;
  border-radius: 16rpx;
  background: var(--gothic-card-sub-bg);
}
</style>
