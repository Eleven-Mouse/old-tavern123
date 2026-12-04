<template>
  <article class="order" :class="{ overdue: timedOut }">
    <div class="section-heading"
      ><h3
        ><span v-if="tableCode" class="table-badge">{{ tableCode }}</span>订单 #{{ order.id
        }}<small class="elapsed">已用时 {{ elapsedText(order, serverNow) }}</small></h3
      ><span class="state-pill" :class="`pill-${order.orderState}`">{{
        orderStates[order.orderState] || '处理中'
      }}</span></div
    >
    <p class="muted">下单时间：{{ displayTime(order.createTime) }}</p>
    <p v-if="timedOut" class="timeout-label" role="alert">制作超时，请优先处理</p>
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
    <el-button v-if="staffToken" type="primary" class="open-table" @click="$emit('open-table')">查看该桌制作</el-button>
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
</template>

<script setup lang="ts" name="ProductionOrderCard">
import { computed } from 'vue'
import type { TabletOrder } from '@/api/mall/store/tablet'
import {
  displayTime,
  elapsedText,
  isTimeout,
  orderStates,
  pending,
  platforms,
  safeImage,
  steps,
  validImages,
  voucherText
} from './productionFormat'

// 订单流水只展示明细，写操作统一进入该桌制作区。
const props = defineProps<{
  order: TabletOrder
  tableCode?: string
  staffToken: string
  serverNow: number
  timeoutMinutes: number
}>()
defineEmits<{
  (e: 'open-table'): void
}>()
const timedOut = computed(() => isTimeout(props.order, props.serverNow, props.timeoutMinutes))
</script>

<style scoped lang="scss">
/* 基础排版：与出品屏页面层保持一致（页面 scoped 样式不会作用于本组件内部） */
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
.section-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.section-heading > span,
.muted {
  color: var(--t-text-secondary);
  font-size: 16px;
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
.tablet-actions { display: flex; gap: 8px; margin: 12px 0; }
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
.table-badge {
  display: inline-block;
  margin-right: 10px;
  padding: 2px 10px;
  border: 1px solid var(--t-gold);
  border-radius: 4px;
  background: var(--t-gold-soft);
  color: var(--t-gold-light);
  font-weight: 700;
  letter-spacing: 1px;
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
summary {
  min-height: 44px;
  align-content: center;
  cursor: pointer;
  color: var(--t-gold-light);
  overflow-wrap: anywhere;
}
summary:focus-visible {
  outline: 2px solid var(--t-gold-light);
  outline-offset: 2px;
}
</style>
