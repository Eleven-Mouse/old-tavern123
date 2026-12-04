<template>
  <div class="workbench">
    <section aria-labelledby="overview-title">
      <h2 id="overview-title" class="section-title">今日概览</h2>
      <el-row :gutter="20">
        <el-col v-for="item in overview" :key="item.title" :xs="24" :sm="12" :lg="6">
          <el-card shadow="never" class="workbench-card">
            <template #header>{{ item.title }}</template>
            <div class="metric-value" :class="{ 'is-pending': item.pending }">
              {{ item.value }}
            </div>
          </el-card>
        </el-col>
      </el-row>
    </section>
    <section aria-labelledby="todo-title">
      <h2 id="todo-title" class="section-title">待办事项</h2>
      <el-row :gutter="20">
        <el-col v-for="item in todos" :key="item.title" :xs="24" :sm="8">
          <el-card shadow="never" class="workbench-card">
            <template #header>{{ item.title }}</template>
            <div class="metric-value">{{ item.value }}</div>
          </el-card>
        </el-col>
      </el-row>
    </section>
  </div>
</template>

<script setup lang="ts">
import { ElMessage } from 'element-plus'
import * as DineManageApi from '@/api/mall/order/dineOrder/manage'
import { useWebSocket } from '@vueuse/core'
import { getAccessToken } from '@/utils/auth'

const dashboard = ref<DineManageApi.Dashboard>()

const loading = ref(true)
const failed = ref(false)
const todos = computed(() => [
  { title: '制作中订单', value: `${dashboard.value?.producingCount ?? 0} 单` },
  { title: '待结账订单', value: `${dashboard.value?.waitSettlementCount ?? 0} 单` },
  { title: '活跃桌台', value: `${dashboard.value?.activeTableCount ?? 0} 桌` }
])

const overview = computed(() => {
  const unavailable = loading.value ? '加载中…' : failed.value ? '加载失败' : '—'
  return [
    {
      title: '今日营业额',
      value:
        dashboard.value?.turnover == null ? unavailable : `¥ ${Number(dashboard.value.turnover).toFixed(2)}`,
      pending: dashboard.value?.turnover == null
    },
    {
      title: '堂食订单数',
      value: dashboard.value?.orderCount == null ? unavailable : `${dashboard.value.orderCount} 单`,
      pending: dashboard.value?.orderCount == null
    },
    { title: '活跃桌台', value: dashboard.value?.activeTableCount == null ? unavailable : `${dashboard.value.activeTableCount} 桌`, pending: dashboard.value?.activeTableCount == null },
    { title: '制作中', value: dashboard.value?.producingCount == null ? unavailable : `${dashboard.value.producingCount} 单`, pending: dashboard.value?.producingCount == null }
  ]
})

const load = async () => {
  try {
    dashboard.value = await DineManageApi.dashboard()
    failed.value = false
  } catch {
    failed.value = true
  } finally {
    loading.value = false
  }
}

const server = (import.meta.env.VITE_BASE_URL + '/infra/ws').replace('http', 'ws') + '?token=' + getAccessToken()
const { data } = useWebSocket(server, { autoReconnect: { retries: 3, delay: 2000 }, heartbeat: true })
watch(data, (raw) => {
  if (!raw || raw === 'pong') return
  try {
    const event = JSON.parse(raw)
    if (event.type === 'order-sync') load()
    if (event.type === 'operation-alert') {
      const alert = typeof event.content === 'string' ? JSON.parse(event.content) : event.content
      ElMessage.warning({ message: alert.message || alert.title, duration: 8000 })
    }
    if (event.type === 'gift-expire' || event.type === 'coupon-expire') {
      const gift = typeof event.content === 'string' ? JSON.parse(event.content) : event.content
      ElMessage.warning({
        message: `会员 #${gift.memberId} 的 ¥${gift.amount} ${event.type === 'coupon-expire' ? '优惠券' : '促销权益'}${gift.days === 0 ? '今天到期' : `将在 ${gift.days} 天后到期`}，请到「会员 / 到期提醒」处理。`,
        duration: 10000
      })
    }
  } catch {
    // 非业务消息由其他页面自行处理。
  }
})
onMounted(() => {
  load()
})
</script>

<style lang="scss" scoped>
.section-title {
  margin: 0 0 16px;
  font-size: 18px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.workbench-card {
  margin-bottom: 20px;
}

.metric-value {
  min-height: 44px;
  font-size: 30px;
  line-height: 44px;
  color: var(--el-text-color-primary);
}

.is-pending {
  font-size: 20px;
  color: var(--el-text-color-secondary);
}
</style>
