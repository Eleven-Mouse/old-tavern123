<template>
  <view class="staff-nav">
    <button
      v-for="item in items"
      :key="item.key"
      class="staff-nav__item"
      :class="{ 'staff-nav__item--active': active === item.key }"
      @tap="open(item)"
    >
      <image class="staff-nav__symbol" :src="item.icon" />
      <text>{{ item.label }}</text>
    </button>
  </view>
</template>
<script setup>
const props = defineProps({ active: { type: String, required: true } })
const items = [
  { key: 'tables', label: '桌台', icon: '/static/tavern/crest.png', url: '/pages/workbench/index' },
  { key: 'orders', label: '桌台任务', icon: '/static/tavern/goblet.png', url: '/pages/order/list' },
  { key: 'members', label: '会员', icon: '/static/tavern/rose.png', url: '/pages/member/find' }
]
const open = (item) => {
  if (item.key !== props.active) uni.reLaunch({ url: item.url })
}
</script>
<style scoped>
.staff-nav {
  position: fixed;
  z-index: 10;
  bottom: 0;
  left: 0;
  right: 0;
  display: flex;
  justify-content: space-around;
  padding: 12rpx 20rpx calc(12rpx + env(safe-area-inset-bottom));
  border-top: 1rpx solid var(--gothic-border-light);
  background: var(--gothic-card-bg);
}
.staff-nav .staff-nav__item {
  flex: 1;
  min-height: max(88rpx, 44px);
  max-width: 240rpx;
  display: flex;
  flex-direction: column;
  gap: 4rpx;
  margin: 0;
  padding: 4rpx 16rpx;
  border-radius: 16rpx;
  background: transparent;
  color: var(--gothic-text-secondary);
  font-size: 22rpx;
  line-height: 1.3;
}
.staff-nav__item::after {
  border: none;
}
.staff-nav .staff-nav__item--active {
  color: var(--staff-primary);
  background: var(--staff-primary-soft);
  font-weight: 600;
}
.staff-nav__symbol {
  width: 40rpx;
  height: 40rpx;
}
</style>
