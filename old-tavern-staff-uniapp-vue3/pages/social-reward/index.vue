<template>
  <view class="page staff-page">
    <text class="title">社媒活动与奖励</text>
    <text class="note">人工审核 · 每人每活动每营业日最多一次 · 06:00切分</text>
    <text class="note"
      >奖励按提交时金额保存，通过后计奖，不自动转账。请勿上传含顾客手机号等无关个人信息的截图。</text
    >
    <text v-if="error" class="error">{{ error }}</text>
    <button :disabled="busy || loading" @tap="refresh">
      {{ loading ? '读取中…' : '刷新活动与记录' }}
    </button>
    <view v-for="activity in activities" :key="activity.id" class="card">
      <text class="subtitle">{{ activity.title }}</text
      ><text>每次奖励 ¥{{ Number(activity.rewardAmount).toFixed(2) }}</text>
      <text class="requirements">{{ activity.requirements }}</text
      ><text class="note">营业日 {{ activity.startDate }} 至 {{ activity.endDate }}</text>
      <button :disabled="busy || loading" @tap="selectActivity(activity)">
        {{ selected?.id === activity.id ? '已选择此活动' : '参加此活动' }}
      </button>
    </view>
    <text v-if="!loading && !activities.length">当前没有可参加的活动</text>
    <view v-if="selected" class="card">
      <text class="subtitle">提交：{{ selected.title }}</text>
      <text class="note"
        >上传一张PNG/JPEG截图，不超过5MB；审核将按提交时服务端活动要求和金额快照执行。</text
      >
      <image
        v-if="proof"
        class="preview"
        :src="proof.fileUrl"
        mode="aspectFit"
        @tap="preview(proof.fileUrl)"
      />
      <button :disabled="busy || loading" @tap="choose">
        {{ busy ? '处理中…' : proof ? '重新选择截图' : '选择并上传截图' }}
      </button>
      <textarea
        v-model="note"
        class="note-input"
        maxlength="500"
        :disabled="busy"
        placeholder="参与说明（选填，最多500字）"
      />
      <button type="primary" :disabled="!proof || busy || loading" @tap="submit">
        确认要求并提交审核
      </button>
    </view>
    <text class="subtitle">我的提交（最近30个营业日）</text>
    <view v-for="record in records" :key="record.id" class="card">
      <text>{{ record.activityTitle }} · {{ statuses[record.status] }}</text
      ><text class="note"
        >提交营业日 {{ record.businessDate }} · 奖励快照 ¥{{
          Number(record.rewardAmount).toFixed(2)
        }}</text
      >
      <text v-if="record.reviewReason" class="requirements"
        >审核说明：{{ record.reviewReason }}</text
      >
      <text v-if="record.status === 2" class="note">活动仍开放时可重新提交，驳回记录会保留。</text>
      <button size="mini" :disabled="busy || loading" @tap="showRecord(record.id)">
        查看提交截图与要求
      </button>
    </view>
    <text v-if="!loading && !records.length">暂无提交记录；未通过的提交不计奖。</text>
  </view>
</template>
<script setup>
import { ref } from 'vue'
import { onShow, onHide, onUnload } from '@dcloudio/uni-app'
import {
  socialActivities,
  socialRecords,
  socialUpload,
  socialSubmit,
  socialDetail
} from '@/api/social-reward'
const activities = ref([]),
  records = ref([]),
  selected = ref(),
  proof = ref(),
  note = ref('')
const busy = ref(false),
  loading = ref(false),
  error = ref(''),
  statuses = ['待审核', '已通过', '已驳回']
let generation = 0,
  visible = false,
  picking = false,
  identity
const token = () => uni.getStorageSync('staffAccessToken')
const current = (run) => (visible || picking) && run === generation && identity === token()
const reset = () => {
  activities.value = []
  records.value = []
  selected.value = undefined
  proof.value = undefined
  note.value = ''
}
const refresh = async () => {
  if (busy.value) return
  const run = ++generation
  identity = token()
  reset()
  error.value = ''
  loading.value = true
  if (!identity) {
    error.value = '请先登录员工账号'
    loading.value = false
    return
  }
  try {
    const [list, history] = await Promise.all([socialActivities(), socialRecords()])
    if (current(run)) {
      activities.value = list
      records.value = history
    }
  } catch (e) {
    if (current(run)) error.value = e.message || '读取失败，请重试'
  } finally {
    if (run === generation) loading.value = false
  }
}
const selectActivity = (activity) => {
  if (busy.value || loading.value) return
  selected.value = activity
  proof.value = undefined
  note.value = ''
  error.value = ''
}
const choose = () => {
  if (busy.value || loading.value || !selected.value) return
  const run = generation,
    activity = selected.value.id,
    login = token()
  picking = true
  uni.chooseImage({
    count: 1,
    sizeType: ['original'],
    sourceType: ['album', 'camera'],
    success: async (result) => {
      if (!current(run) || activity !== selected.value?.id || token() !== login) return
      if (result.tempFiles?.[0]?.size > 5 * 1024 * 1024) {
        error.value = '截图不能超过5MB'
        return
      }
      busy.value = true
      proof.value = undefined
      error.value = ''
      try {
        const uploaded = await socialUpload(result.tempFilePaths[0])
        if (current(run)) proof.value = uploaded
      } catch (e) {
        if (current(run)) error.value = e.message || '上传失败'
      } finally {
        if (run === generation) busy.value = false
      }
    },
    complete: () => {
      picking = false
    }
  })
}
const submit = async () => {
  if (busy.value || loading.value || !selected.value || !proof.value || identity !== token()) return
  const run = generation,
    data = { activityId: selected.value.id, evidenceId: proof.value.id, note: note.value }
  busy.value = true
  error.value = ''
  try {
    const result = await new Promise((resolve) =>
      uni.showModal({
        title: '确认提交',
        content: `确认符合“${selected.value.title}”的活动要求？按提交时金额计奖，每营业日限一次。`,
        success: resolve,
        fail: () => resolve({ confirm: false })
      })
    )
    if (!result.confirm || !current(run)) return
    await socialSubmit(data)
    if (current(run)) {
      uni.showToast({ title: '已提交，等待人工审核', icon: 'none' })
      busy.value = false
      await refresh()
    }
  } catch (e) {
    if (current(run)) error.value = e.message || '提交失败，请先刷新记录再重试'
  } finally {
    if (run === generation) busy.value = false
  }
}
const preview = (url) => {
  if (url) uni.previewImage({ urls: [url] })
}
const showRecord = async (id) => {
  if (busy.value || loading.value) return
  const run = generation
  busy.value = true
  try {
    const result = await socialDetail(id)
    if (current(run))
      uni.showModal({
        title: '提交时活动要求',
        content: result.submission.requirements,
        showCancel: false,
        success: () => {
          if (current(run)) preview(result.fileUrl)
        }
      })
  } catch (e) {
    if (current(run)) error.value = e.message || '读取截图失败'
  } finally {
    if (run === generation) busy.value = false
  }
}
onShow(() => {
  visible = true
  if (identity !== token()) {
    generation++
    reset()
    busy.value = false
    picking = false
    refresh()
    return
  }
  if (!picking && !busy.value) refresh()
})
onHide(() => {
  if (!picking) visible = false
})
onUnload(() => {
  visible = false
  generation++
  reset()
})
</script>
<style scoped>
.page {
  padding: 28rpx;
  color: #2c2437;
}
.title {
  display: block;
  font-size: 40rpx;
  font-weight: bold;
  margin-bottom: 16rpx;
}
.subtitle {
  display: block;
  font-size: 32rpx;
  font-weight: bold;
  margin: 20rpx 0;
}
.note {
  display: block;
  color: #655c70;
  font-size: 25rpx;
  line-height: 1.7;
  margin: 12rpx 0;
}
.card {
  background: #fff;
  border: 1rpx solid #ddd7e4;
  border-radius: 16rpx;
  padding: 24rpx;
  margin: 24rpx 0;
}
.requirements {
  display: block;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.7;
  margin: 16rpx 0;
}
.preview {
  width: 100%;
  height: 400rpx;
}
.note-input {
  width: 100%;
  box-sizing: border-box;
  height: 180rpx;
  background: #f5f2f8;
  padding: 16rpx;
  margin: 20rpx 0;
}
.error {
  display: block;
  color: #a32828;
  padding: 20rpx 0;
}
button {
  margin-top: 16rpx;
}

.page.staff-page {
  padding: 32rpx 28rpx 48rpx;
}
.page .title {
  font-size: 40rpx;
  font-weight: 700;
}
.page .note {
  font-size: 24rpx;
  line-height: 1.7;
  color: var(--gothic-text-secondary);
}
.page .card {
  padding: 26rpx;
  border-radius: 24rpx;
  border-color: var(--gothic-border-light);
  box-shadow: var(--staff-shadow);
}
.page button {
  color: var(--staff-primary);
  background: var(--staff-primary-soft);
  min-height: 44px;
}
.page button[type='primary'] {
  color: var(--staff-on-primary);
  background: var(--staff-primary);
}
.page .note-input {
  box-sizing: border-box;
  width: 100%;
  padding: 20rpx;
  border-radius: 16rpx;
  font-size: 26rpx;
}
.page .requirements {
  padding: 20rpx;
  border-radius: 16rpx;
  background: var(--gothic-card-sub-bg);
  font-size: 26rpx;
  line-height: 1.7;
}
</style>
