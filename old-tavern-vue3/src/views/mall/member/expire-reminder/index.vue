<template>
  <div class="member-page">
    <div class="page-heading"
      ><h1>到期提醒</h1><p>查看即将到期的会员权益，及时安排服务提醒。</p></div
    >
    <ContentWrap>
      <div v-loading="configLoading" class="channel-status">
        <strong>对客通知</strong>
        <template v-if="noticeConfig"
          ><el-tag :type="noticeConfig.smsEnabled ? 'success' : 'info'" effect="plain"
            >短信{{ noticeConfig.smsEnabled ? '已启用' : '未启用' }}</el-tag
          ><el-tag :type="noticeConfig.wechatEnabled ? 'success' : 'info'" effect="plain"
            >微信订阅{{ noticeConfig.wechatEnabled ? '已启用' : '未启用' }}</el-tag
          ></template
        >
        <span v-else class="muted">{{
          configError ? '未能读取渠道状态' : '正在读取渠道状态…'
        }}</span>
        <el-button v-if="configError" link type="primary" @click="loadConfig">重试读取</el-button>
        <span class="muted">渠道由部署配置启用，顾客须主动订阅。</span>
      </div>
      <el-form label-position="top">
        <el-form-item label="权益范围"
          ><el-radio-group v-model="kind" @change="getList"
            ><el-radio-button label="GIFT">促销权益额度</el-radio-button
            ><el-radio-button label="COUPON">会员优惠券</el-radio-button><el-radio-button label="OPERATION">会员资格／赠饮</el-radio-button></el-radio-group
          ></el-form-item
        >
        <el-form-item label="到期日"
          ><div class="filter-options"
            ><el-radio-group v-model="days" @change="getList"
              ><el-radio-button :label="-1">全部（7 天内）</el-radio-button
              ><el-radio-button :label="0">今天</el-radio-button
              ><el-radio-button :label="1">明天</el-radio-button
              ><el-radio-button :label="3">3 天后</el-radio-button
              ><el-radio-button :label="7">7 天后</el-radio-button></el-radio-group
            ><el-button @click="reset">重置</el-button></div
          ></el-form-item
        >
      </el-form>
    </ContentWrap>
    <ContentWrap>
      <div class="page-toolbar"
        ><div
          ><strong>{{ kind === 'COUPON' ? '优惠券到期明细' : '促销权益到期明细' }}</strong
          ><span class="muted ml-12px">{{
            loading ? '正在查询…' : error ? '查询未完成' : `共 ${list.length} 笔`
          }}</span></div
        ><div
          ><el-button :loading="loading" @click="getList">刷新</el-button
          ><el-button v-hasPermi="['member:gift:query']" @click="openLogs"
            >查看通知记录</el-button
          ></div
        ></div
      >
      <el-alert
        v-if="error"
        title="到期明细加载失败，请重试。"
        type="error"
        :closable="false"
        class="mb-16px"
        ><el-button link type="primary" @click="getList">重新加载</el-button></el-alert
      >
      <el-table v-loading="loading" :data="list">
        <el-table-column prop="memberId" label="会员 ID" min-width="110" />
        <el-table-column label="到期提示" min-width="130"
          ><template #default="{ row }"
            ><el-tag :type="row.days === 0 ? 'danger' : 'warning'" effect="plain">{{
              row.days === 0 ? '今天到期' : `${row.days} 天后到期`
            }}</el-tag></template
          ></el-table-column
        >
        <el-table-column
          v-if="kind !== 'OPERATION'"
          :label="kind === 'COUPON' ? '券面额（元）' : '发放额度（元）'"
          min-width="145"
          align="right"
          ><template #default="{ row }">{{
            formatMemberAmount(row.amount)
          }}</template></el-table-column
        >
        <el-table-column v-if="kind === 'GIFT'" label="剩余额度（元）" min-width="145" align="right"
          ><template #default="{ row }">{{
            formatMemberAmount(row.remainAmount)
          }}</template></el-table-column
        >
        <el-table-column label="到期时间" min-width="175"
          ><template #default="{ row }">{{
            formatMemberTime(row.expireTime)
          }}</template></el-table-column
        >
        <el-table-column
          prop="reason"
          :label="kind === 'COUPON' ? '优惠券名称' : '登记原因'"
          min-width="240"
          show-overflow-tooltip
        />
        <template #empty
          ><el-empty :description="error ? '暂时无法读取到期明细' : '所选范围内暂无即将到期的权益'"
        /></template>
      </el-table>
    </ContentWrap>
    <Dialog
      v-model="logsVisible"
      title="到期通知处理记录"
      width="min(1150px, 96vw)"
      scroll
      max-height="65vh"
    >
      <div class="member-page">
        <p class="page-note"
          >已提交渠道不代表送达。短信送达结果可按日志 ID
          查询系统短信日志；失败或处理中记录不会自动重发。</p
        >
        <div class="page-toolbar"
          ><strong>处理记录</strong
          ><el-button :loading="logsLoading" @click="loadLogs">刷新记录</el-button></div
        >
        <el-alert
          v-if="logsError"
          title="通知记录加载失败，请重试。"
          type="error"
          :closable="false"
          class="mb-16px"
          ><el-button link type="primary" @click="loadLogs">重新加载</el-button></el-alert
        >
        <el-table :data="logs" v-loading="logsLoading">
          <el-table-column prop="memberId" label="会员 ID" min-width="95" />
          <el-table-column label="类型" min-width="100"
            ><template #default="{ row }">{{
              row.kind === 'COUPON' ? '优惠券' : row.kind === 'GIFT' ? '促销权益' : row.kind
            }}</template></el-table-column
          >
          <el-table-column prop="benefitId" label="权益 ID" min-width="90" />
          <el-table-column prop="reminderDays" label="提前天数" min-width="95" align="right" />
          <el-table-column label="渠道" min-width="105"
            ><template #default="{ row }">{{
              channelLabels[row.channel] || row.channel
            }}</template></el-table-column
          >
          <el-table-column label="处理状态" min-width="125"
            ><template #default="{ row }"
              ><el-tag
                :type="row.status === 2 ? 'danger' : row.status === 1 ? 'success' : 'info'"
                effect="plain"
                >{{ noticeStates[row.status] || '未知状态' }}</el-tag
              ></template
            ></el-table-column
          >
          <el-table-column label="短信日志 ID" min-width="110"
            ><template #default="{ row }">{{ row.channelLogId ?? '—' }}</template></el-table-column
          >
          <el-table-column label="错误类型" min-width="160" show-overflow-tooltip
            ><template #default="{ row }">{{ row.errorCode || '—' }}</template></el-table-column
          >
          <el-table-column label="处理时间" min-width="175"
            ><template #default="{ row }">{{
              formatMemberTime(row.createTime)
            }}</template></el-table-column
          >
          <template #empty
            ><el-empty
              :description="logsError ? '暂时无法读取通知记录' : '暂无通知处理记录'"
              :image-size="72"
          /></template>
        </el-table>
        <div class="pagination-wrap"
          ><Pagination
            v-if="!logsError"
            v-model:page="logQuery.pageNo"
            v-model:limit="logQuery.pageSize"
            :total="logTotal"
            @pagination="loadLogs"
        /></div>
      </div>
      <template #footer><el-button @click="logsVisible = false">关闭记录</el-button></template>
    </Dialog>
  </div>
</template>
<script setup lang="ts" name="MemberExpireReminder">
import * as GiftApi from '@/api/member/gift'
import { getOperationReminders } from '@/api/member/operation'
import { formatMemberAmount, formatMemberTime } from '../management'
const days = ref(-1)
const kind = ref('GIFT')
const loading = ref(false)
const error = ref(false)
const list = ref<GiftApi.GiftExpiryReminderVO[]>([])
const noticeConfig = ref<{ smsEnabled: boolean; wechatEnabled: boolean }>()
const configLoading = ref(false)
const configError = ref(false)
const logsVisible = ref(false)
const logsLoading = ref(false)
const logsError = ref(false)
const logs = ref<GiftApi.ExpiryNoticeLogVO[]>([])
const logTotal = ref(0)
const logQuery = reactive({ pageNo: 1, pageSize: 10 })
const noticeStates: Record<number, string> = {
  0: '处理中',
  1: '已提交渠道',
  2: '失败',
  3: '无可用授权'
}
const channelLabels: Record<string, string> = {
  SMS: '短信',
  WECHAT: '微信订阅',
  sms: '短信',
  wechat: '微信订阅'
}
let listRequest = 0
const getList = async () => {
  const current = ++listRequest
  const queryKind = kind.value
  const queryDays = days.value < 0 ? undefined : days.value
  loading.value = true
  error.value = false
  list.value = []
  try {
    const data = queryKind === 'OPERATION' ? (await getOperationReminders(queryDays)).map(entry => entry.benefit) : await (
      queryKind === 'COUPON' ? GiftApi.getCouponExpiryReminders : GiftApi.getGiftExpiryReminders
    )(queryDays)
    if (current === listRequest) list.value = data
  } catch {
    if (current === listRequest) error.value = true
  } finally {
    if (current === listRequest) loading.value = false
  }
}
const reset = () => {
  kind.value = 'GIFT'
  days.value = -1
  getList()
}
const loadConfig = async () => {
  if (configLoading.value) return
  configLoading.value = true
  configError.value = false
  noticeConfig.value = undefined
  try {
    noticeConfig.value = await GiftApi.getExpiryNoticeConfig()
  } catch {
    configError.value = true
  } finally {
    configLoading.value = false
  }
}
let logRequest = 0
const loadLogs = async () => {
  const current = ++logRequest
  logsLoading.value = true
  logsError.value = false
  logs.value = []
  try {
    const data = await GiftApi.getExpiryNoticeLog({ ...logQuery })
    if (current !== logRequest) return
    logs.value = data.list
    logTotal.value = data.total
  } catch {
    if (current === logRequest) logsError.value = true
  } finally {
    if (current === logRequest) logsLoading.value = false
  }
}
const openLogs = () => {
  logsVisible.value = true
  loadLogs()
}
onMounted(() => {
  getList()
  loadConfig()
})
</script>
<style scoped lang="scss" src="../member-workspace.scss"></style>
