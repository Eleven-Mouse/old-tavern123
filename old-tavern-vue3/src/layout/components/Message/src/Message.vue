<script lang="ts" setup>
import { formatDate } from '@/utils/formatTime'
import * as NotifyMessageApi from '@/api/system/notify/message'
import * as ReminderApi from '@/api/mall/store/operationReminder'
import { useUserStore } from '@/store/modules/user'
import { useIntervalFn, useWebSocket } from '@vueuse/core'
import { getAccessToken } from '@/utils/auth'

defineOptions({ name: 'Message' })

const { push } = useRouter()
const route = useRoute()
const userStore = useUserStore()
const canViewReminders = computed(() => userStore.permissions.some(
  (permission) => permission === '*:*:*' || permission === 'order:dine-order:query'
))
const activeName = ref('notice')
const unreadCount = ref<number | null>(null)
const reminderCount = ref<number | null>(null)
const list = ref<NotifyMessageApi.NotifyMessageVO[]>([])
const reminders = ref<ReminderApi.Reminder[]>([])
const noticeError = ref(false)
const reminderError = ref(false)
const visible = ref(false)
let noticeRequest = 0
let reminderRequest = 0

const loadNotice = async () => {
  const request = ++noticeRequest
  try {
    const [count, messages] = await Promise.all([
      NotifyMessageApi.getUnreadNotifyMessageCount(), NotifyMessageApi.getUnreadNotifyMessageList()
    ])
    if (request !== noticeRequest) return
    unreadCount.value = count
    list.value = messages
    noticeError.value = false
  } catch { if (request === noticeRequest) noticeError.value = true }
}
const loadReminders = async () => {
  if (!canViewReminders.value) return
  const request = ++reminderRequest
  try {
    const [count, result] = await Promise.all([
      ReminderApi.unreadCount(), ReminderApi.page({ pageNo: 1, pageSize: 10, status: 0 })
    ])
    if (request !== reminderRequest || !canViewReminders.value) return
    reminderCount.value = count
    reminders.value = result.list
    reminderError.value = false
  } catch { if (request === reminderRequest) reminderError.value = true }
}
const refresh = () => { void loadNotice(); void loadReminders() }
const goList = () => {
  visible.value = false
  push(activeName.value === 'reminder' ? '/store/operation-reminder' : { name: 'MyNotifyMessage' })
}

const server = (import.meta.env.VITE_BASE_URL + '/infra/ws').replace('http', 'ws') + '?token=' + getAccessToken()
const { data } = useWebSocket(server, { autoReconnect: { retries: 3, delay: 2000 }, heartbeat: true })
watch(data, (raw) => {
  if (!raw || raw === 'pong') return
  try {
    if (JSON.parse(raw).type === 'operation-alert') void loadReminders()
  } catch { /* 忽略非业务消息 */ }
})
watch(() => route.fullPath, refresh)
watch(canViewReminders, (allowed) => {
  if (allowed) void loadReminders()
  else { reminderRequest++; reminders.value = []; reminderCount.value = null; activeName.value = 'notice' }
})
useIntervalFn(refresh, 1000 * 60 * 2)
onMounted(refresh)
</script>
<template>
  <div class="message">
    <ElPopover v-model:visible="visible" :width="400" placement="bottom" trigger="click" @show="refresh">
      <template #reference>
        <ElBadge :is-dot="(unreadCount ?? 0) > 0 || (canViewReminders && (reminderCount ?? 0) > 0)" class="item">
          <Icon :size="18" class="cursor-pointer" icon="ep:bell" color="var(--top-header-text-color)" />
        </ElBadge>
      </template>
      <ElTabs v-model="activeName">
        <ElTabPane :label="`我的站内信（${noticeError || unreadCount === null ? '—' : unreadCount}）`" name="notice">
          <el-scrollbar class="message-list">
            <div v-if="noticeError" class="message-empty">加载失败，请重试</div>
            <div v-else-if="unreadCount !== null && !list.length" class="message-empty">暂无未读消息</div>
            <template v-for="item in list" :key="item.id">
              <div v-if="!noticeError" class="message-item">
                <img alt="" class="message-icon" src="@/assets/imgs/avatar.gif" />
                <div class="message-content">
                  <span class="message-title">
                    {{ item.templateNickname }}：{{ item.templateContent }}
                  </span>
                  <span class="message-date">
                    {{ formatDate(item.createTime) }}
                  </span>
                </div>
              </div>
            </template>
          </el-scrollbar>
        </ElTabPane>
        <ElTabPane v-if="canViewReminders" :label="`运营提醒（${reminderError || reminderCount === null ? '—' : reminderCount}）`" name="reminder">
          <el-scrollbar class="message-list">
            <div v-if="reminderError" class="message-empty">加载失败，请重试</div>
            <div v-else-if="reminderCount !== null && !reminders.length" class="message-empty">暂无未读消息</div>
            <div v-for="item in reminders" v-show="!reminderError" :key="item.id" class="message-item">
              <div class="message-content">
                <span class="message-title">{{ item.title }}：{{ item.content }}</span>
                <span class="message-date">{{ formatDate(new Date(item.triggerTime)) }}</span>
              </div>
            </div>
          </el-scrollbar>
        </ElTabPane>
      </ElTabs>
      <!-- 更多 -->
      <div style="margin-top: 10px; text-align: right">
        <XButton preIcon="ep:view" title="查看全部" type="primary" @click="goList" />
      </div>
    </ElPopover>
  </div>
</template>
<style lang="scss" scoped>
.message-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 260px;
  line-height: 45px;
}

.message-list {
  display: flex;
  height: 400px;
  flex-direction: column;

  .message-item {
    display: flex;
    align-items: center;
    padding: 20px 0;
    border-bottom: 1px solid var(--el-border-color-light);

    &:last-child {
      border: none;
    }

    .message-icon {
      width: 40px;
      height: 40px;
      margin: 0 20px 0 5px;
    }

    .message-content {
      display: flex;
      flex-direction: column;

      .message-title {
        margin-bottom: 5px;
      }

      .message-date {
        font-size: 12px;
        color: var(--el-text-color-secondary);
      }
    }
  }
}
</style>
