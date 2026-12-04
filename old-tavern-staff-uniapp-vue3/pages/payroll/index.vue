<template>
  <view class="staff-page">
    <text class="staff-heading">我的业绩与薪酬</text>
    <text class="staff-caption">业绩按06:00营业日统计；消费提成规则未定，未纳入工资。社媒奖励审核通过后结算。</text>
    <view class="staff-card">
      <picker mode="date" fields="month" :value="month" @change="month = $event.detail.value; memberPerformanceLoaded = false; memberPerformance = []"><button class="staff-secondary">业绩月份：{{ month }}</button></picker>
      <button class="staff-primary" :disabled="busy || loading" @tap="refresh">查询 / 刷新</button>
      <text v-if="performance" class="staff-caption">新客 {{ performance.newClients }} · 有效消费 {{ performance.amount == null ? '待核对' : '¥' + performance.amount }} · 个人复购 {{ performance.repeatMembers }} 人 · 复购金额 {{ performance.repeatAmount == null ? '待核对' : '¥' + performance.repeatAmount }}</text>
      <text v-else class="staff-caption">所选月份暂无归属业绩</text>
      <text v-if="memberPerformanceLoaded" class="staff-caption">会员办理净业绩：¥{{ memberTotal.toFixed(2) }}（含退款冲减）</text>
      <view v-for="item in memberPerformance" :key="item.operationId"><text class="staff-caption">{{ item.businessDate }} · 原办理 {{ item.sourceDate }} · ¥{{ item.amount }}</text></view>
    </view>
    <text v-if="error" class="staff-caption">{{ error }}</text>
    <view v-for="row in rows" :key="row.id" class="staff-card" @tap="open(row.id)">
      <text>{{ row.month }} · 第{{ row.revision }}版 · {{ statuses[row.status] }}</text>
      <text>本单应结算 ¥{{ row.totalAmount }}（含补差）</text>
      <text class="staff-caption">工时 ¥{{ row.baseAmount }} · 杯量奖金 ¥{{ row.tierAmount }} · 活动奖励 ¥{{ row.rewardAmount }}</text>
    </view>
    <text v-if="!loading && !rows.length" class="staff-caption">暂无已提交核对的工资单</text>
    <view v-if="detail" class="staff-card">
      <text class="staff-section-title">{{ detail.statement.month }} 工资明细</text>
      <text>本单已登记发放 ¥{{ detail.paidAmount }} · 该月待发 ¥{{ detail.periodOutstanding }}</text>
      <text class="staff-caption">支付记录由管理人员人工登记；请核对实际收款，有疑问可提交异议。</text>
      <view v-for="day in snapshot.daily || []" :key="day.statDate">
        <text>{{ day.statDate }} · {{ day.workedHours }}小时 · {{ day.cupCount }}杯</text>
        <text class="staff-caption">工时工资 ¥{{ day.baseAmount }} · 最高档奖金 ¥{{ day.tierAmount }}</text>
      </view>
      <view v-for="reward in snapshot.rewards || []" :key="reward.id"><text>{{ reward.businessDate }} · {{ reward.activityTitle }} · ¥{{ reward.rewardAmount }}</text></view>
      <text class="staff-caption">来源截止营业日 {{ snapshot.cutoff }}。已冻结工资单 {{ (snapshot.previousStatements || []).join('、') || '无' }}；本单为累计金额减此前已冻结金额，不重复计薪。</text>
      <textarea v-model="reason" class="staff-input" maxlength="500" placeholder="填写核对说明或具体异议" :disabled="busy" />
      <button class="staff-secondary" :disabled="busy || loading" @tap="feedback(false)">记录已核对</button>
      <button class="staff-secondary" :disabled="busy || loading" @tap="feedback(true)">提交异议</button>
      <view v-for="entry in detail.entries" :key="entry.id">
        <text>{{ actions[entry.action] || entry.action }}：{{ entry.reason }}</text>
        <text v-if="entry.amount != null" class="staff-caption">¥{{ entry.amount }} · {{ entry.paidDate || '' }} · {{ entry.reference || '' }}</text>
      </view>
    </view>
  </view>
</template>
<script setup>
import { ref, computed } from 'vue'
import { onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { staffPayrollList, staffPayrollDetail, staffPayrollPerformance, staffPayrollFeedback, staffMemberPerformance } from '@/api/staff'
const now = new Date()
const month = ref(`${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`)
const rows = ref([]), detail = ref(), performance = ref(), error = ref(''), reason = ref(''), busy = ref(false), loading = ref(false)
const memberPerformance = ref([])
const memberPerformanceLoaded = ref(false)
const memberTotal = computed(() => memberPerformance.value.reduce((sum, item) => sum + Math.round(Number(item.amount) * 100), 0) / 100)
const statuses = { REVIEW: '待核对', FROZEN: '已审核冻结' }
const actions = { GENERATE: '生成快照', SUBMIT: '提交核对', RETURN: '退回', APPROVE: '审核冻结', ISSUE: '我的异议', CHECKED: '我的核对', RESOLVE: '异议处理', PAY: '人工发放登记', REVERSE: '发放冲正', CANCEL_PAY: '撤销未入账登记请求' }
const snapshot = computed(() => { try { return JSON.parse(detail.value?.statement.snapshot || '{}') } catch { return {} } })
let generation = 0, visible = false, identity
const token = () => uni.getStorageSync('staffAccessToken')
const current = run => visible && run === generation && identity === token()
const refresh = async () => {
  if (busy.value || loading.value) return
  const run = ++generation; identity = token(); rows.value = []; detail.value = undefined; performance.value = undefined; memberPerformance.value = []; memberPerformanceLoaded.value = false; error.value = ''; loading.value = true
  if (!identity) { loading.value = false; error.value = '请先登录员工账号'; return }
  const [year, m] = month.value.split('-').map(Number)
  const end = `${month.value}-${new Date(year, m, 0).getDate()}`
  try {
    const [statements, report, memberReport] = await Promise.all([staffPayrollList(), staffPayrollPerformance({ startDate: `${month.value}-01`, endDate: end }), staffMemberPerformance({ startDate: `${month.value}-01`, endDate: end })])
    if (current(run)) { rows.value = statements; performance.value = report.employees[0]; memberPerformance.value = memberReport; memberPerformanceLoaded.value = true }
  } catch (e) { if (current(run)) error.value = e.message || '读取失败，请刷新' }
  finally { if (run === generation) loading.value = false }
}
const open = async id => {
  if (busy.value || loading.value) return
  const run = ++generation; identity = token(); loading.value = true; detail.value = undefined; reason.value = ''; error.value = ''
  try { const data = await staffPayrollDetail(id); if (current(run)) detail.value = data }
  catch (e) { if (current(run)) error.value = e.message || '工资单读取失败' }
  finally { if (run === generation) loading.value = false }
}
const feedback = async issue => {
  if (busy.value || loading.value || !detail.value || !reason.value.trim()) return
  const run = generation, row = detail.value.statement; busy.value = true; error.value = ''
  try {
    await staffPayrollFeedback(row.id, issue, { version: row.version, reason: reason.value.trim() })
    if (current(run)) { const updated = await staffPayrollDetail(row.id); if (current(run)) { detail.value = updated; reason.value = '' } }
  } catch (e) { if (current(run)) error.value = e.message || '提交失败，请刷新核对后再操作' }
  finally { if (run === generation) busy.value = false }
}
const invalidate = () => { visible = false; generation++; loading.value = false; busy.value = false; rows.value = []; detail.value = undefined; performance.value = undefined; memberPerformance.value = []; memberPerformanceLoaded.value = false; reason.value = '' }
onShow(() => { visible = true; refresh() })
onHide(invalidate)
onUnload(invalidate)
</script>
<style scoped>
.staff-card { margin: 20rpx 0; padding: 24rpx; }
.staff-card text { display: block; margin: 12rpx 0; }
</style>
