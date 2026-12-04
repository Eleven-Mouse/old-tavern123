<template>
  <Dialog
    v-model="visible"
    title="会员操作"
    width="min(820px, 96vw)"
    scroll
    max-height="65vh"
    :before-close="close"
    :close-on-click-modal="false"
  >
    <el-alert v-if="error" :title="error" type="error" :closable="false" class="mb-12px" />
    <template v-if="member">
      <div class="operation-summary"
        ><el-avatar :size="48" :src="member.avatar || undefined"><Icon icon="ep:user" /></el-avatar
        ><div
          ><h3>{{ member.nickname || '未设置昵称' }}</h3
          ><div class="operation-muted"
            >{{ member.memberCode }} · {{ member.levelName }} ·
            {{
              Number(member.discount) === 1 ? '无折扣' : `${Number(member.discount) * 10} 折`
            }}</div
          ><div class="operation-muted"
            >{{
              member.expireTime
                ? `资格到期：${member.expireTime}`
                : member.levelId
                  ? '资格长期有效'
                  : '普通会员'
            }}
            · 兑礼积分 {{ member.points }}</div
          ></div
        ></div
      >
      <el-alert
        v-if="pending"
        title="上次提交结果待核对，重试将沿用原请求和内容，避免重复发放。"
        type="warning"
        :closable="false"
        class="mb-12px"
      />
      <el-tabs v-model="tab" :before-leave="canChangeTab">
        <el-tab-pane label="会员资格" name="grant" />
        <el-tab-pane label="赠送权益" name="gift" />
        <el-tab-pane label="操作记录" name="history"
          ><el-table :data="history"
            ><el-table-column prop="id" label="编号" /><el-table-column
              prop="createTime"
              label="时间"
              min-width="180"
            /><el-table-column label="操作" min-width="110"
              ><template #default="{ row }">{{
                actionNames[row.action] || row.action
              }}</template></el-table-column
            ><el-table-column prop="operatorId" label="操作人" /><el-table-column label="退款／撤销"
              ><template #default="{ row }"
                ><el-button
                  v-if="['OPEN', 'RENEW', 'ADJUST', 'GIFT'].includes(row.action)"
                  v-hasPermi="['member:operation:refund']"
                  link
                  :disabled="busy"
                  @click="openRefund(row)"
                  >处理</el-button
                ></template
              ></el-table-column
            ><el-table-column label="操作内容" min-width="300" show-overflow-tooltip
              ><template #default="{ row }">{{ operationSummary(row) }}</template></el-table-column
            ></el-table
          ><Pagination
            :total="historyTotal"
            v-model:page="historyPage"
            v-model:limit="pageSize"
            @pagination="loadHistory"
        /></el-tab-pane>
      </el-tabs>
      <el-form v-if="tab !== 'history'" label-position="top" :disabled="busy || !!pending">
        <template v-if="tab === 'grant'">
          <el-alert :title="ownerText" type="info" :closable="false" class="mb-12px" />
          <div class="operation-section-title">资格设置<span>开通、续费或调整会员资格</span></div>
          <div class="operation-grid">
            <el-form-item label="本次操作"
              ><el-select v-model="form.action"
                ><el-option label="开通会员" value="OPEN" /><el-option
                  label="同等级续费"
                  value="RENEW" /><el-option label="调整等级／期限" value="ADJUST" /></el-select
            ></el-form-item>
            <el-form-item label="会员等级" required
              ><el-select v-model="form.levelId" @change="selectLevel"
                ><el-option
                  v-for="level in levels"
                  :key="level.id"
                  :value="level.id"
                  :label="level.name" /></el-select
            ></el-form-item>
            <el-form-item label="授予折扣系数"
              ><el-input-number
                v-model="form.discount"
                :min="0.01"
                :max="1"
                :precision="4"
                :step="0.05"
              /><span class="operation-muted mt-5px"
                >0.9 表示 9 折，1 表示无折扣</span
              ></el-form-item
            >
            <el-form-item label="资格有效期"
              ><el-checkbox v-model="form.permanent">长期有效</el-checkbox
              ><el-date-picker
                v-if="!form.permanent"
                v-model="form.expireTime"
                type="datetime"
                value-format="YYYY-MM-DD HH:mm:ss"
                placeholder="续费应晚于原到期时间"
            /></el-form-item>
          </div>
          <div class="operation-section-title">线下收款<span>会员费不形成可消费本金</span></div>
          <div class="operation-grid">
            <el-form-item label="本次实收（元）"
              ><el-input-number v-model="form.paidAmount" :min="0" :precision="2"
            /></el-form-item>
            <el-form-item v-if="form.paidAmount > 0" label="商户收款凭证引用" required
              ><el-input v-model="form.receipt" maxlength="100" placeholder="填写核账凭证"
            /></el-form-item>
          </div>
          <el-checkbox v-if="form.paidAmount > 0" v-model="form.receiptConfirmed" class="mb-16px"
            >已人工核对商户实际到账</el-checkbox
          >
          <div class="operation-benefit-toggle"
            ><el-checkbox v-model="attachBenefits" @change="toggleAttached"
              >同时赠送权益</el-checkbox
            ><span class="operation-muted">选填，随本次资格操作一并登记</span></div
          >
        </template>
        <template v-if="tab === 'gift' || attachBenefits">
          <div class="operation-section-title"
            >{{ tab === 'gift' ? '赠送权益' : '附赠权益'
            }}<span>只选择本次需要赠送的项目</span></div
          >
          <el-checkbox-group v-model="giftKinds" class="gift-options" @change="changeGiftKinds"
            ><el-checkbox-button label="amount">赠送额度</el-checkbox-button
            ><el-checkbox-button label="points">兑礼积分</el-checkbox-button
            ><el-checkbox-button label="drink">赠饮</el-checkbox-button></el-checkbox-group
          >
          <div v-if="giftKinds.includes('amount')" class="gift-block"
            ><h4>赠送额度<span>促销权益，不可充值或提现</span></h4
            ><div class="operation-grid"
              ><el-form-item label="赠送金额（元）" required
                ><el-input-number v-model="form.giftAmount" :min="0" :precision="2" /></el-form-item
              ><el-form-item label="额度到期时间" required
                ><el-date-picker
                  v-model="form.giftExpireTime"
                  type="datetime"
                  value-format="YYYY-MM-DD HH:mm:ss" /></el-form-item></div
          ></div>
          <div v-if="giftKinds.includes('points')" class="gift-block"
            ><h4>兑礼积分<span>仅到店兑换礼品，不可抵现</span></h4
            ><div class="operation-grid"
              ><el-form-item label="赠送积分" required
                ><el-input-number
                  v-model="form.points"
                  :min="0"
                  :max="100000000"
                  :precision="0" /></el-form-item
              ><el-form-item label="积分到期时间" required
                ><el-date-picker
                  v-model="form.pointsExpireTime"
                  type="datetime"
                  value-format="YYYY-MM-DD HH:mm:ss"
                  placeholder="每次赠送必须选择" /></el-form-item></div
          ></div>
          <div v-if="giftKinds.includes('drink')" class="gift-block"
            ><h4>赠饮<span>按指定酒水和杯数发放</span></h4
            ><div class="operation-grid"
              ><el-form-item label="赠饮配置" required
                ><el-select v-model="form.drinkConfigId" clearable placeholder="选择赠饮"
                  ><el-option
                    v-for="config in drinks"
                    :key="config.id"
                    :label="config.name"
                    :value="config.id" /></el-select></el-form-item
              ><el-form-item label="赠饮杯数" required
                ><el-input-number
                  v-model="form.drinkQuantity"
                  :min="0"
                  :max="10000"
                  :precision="0" /></el-form-item
              ><el-form-item label="赠饮到期时间" required
                ><el-date-picker
                  v-model="form.drinkExpireTime"
                  type="datetime"
                  value-format="YYYY-MM-DD HH:mm:ss" /></el-form-item></div
          ></div>
        </template>
        <div class="operation-reason"
          ><el-form-item label="操作原因" required
            ><el-input
              v-model="form.reason"
              type="textarea"
              :rows="2"
              maxlength="200"
              show-word-limit
              placeholder="记录本次操作原因，便于后续核对" /></el-form-item
        ></div>
      </el-form>
    </template>
    <Dialog
      v-model="refundVisible"
      title="会员费退款登记／权益撤销"
      width="min(620px, 94vw)"
      :before-close="closeRefund"
    >
      <el-alert
        title="仅登记已核对的商户退款，不发起转账。按约定填写实际退款金额，已用权益须人工核对。"
        type="warning"
        :closable="false"
      />
      <el-form label-position="top" :disabled="busy || !!refundPending">
        <el-form-item label="实际退款金额"
          ><el-input-number v-model="refundForm.amount" :min="0" :max="refundMax" :precision="2"
        /></el-form-item>
        <el-form-item label="退款凭证引用"
          ><el-input v-model="refundForm.receipt" maxlength="100"
        /></el-form-item>
        <el-checkbox v-model="refundForm.actualRefundConfirmed"
          >已核对商户实际退款；结果未知时请勿勾选</el-checkbox
        >
        <el-checkbox v-model="refundForm.cancelQualification">终止本笔授予的当前资格</el-checkbox>
        <el-checkbox v-model="refundForm.revokeUnused"
          >撤销本笔未使用权益；部分使用的额度／赠饮须先人工核对</el-checkbox
        >
        <el-form-item label="原因"
          ><el-input v-model="refundForm.reason" maxlength="200"
        /></el-form-item>
      </el-form>
      <el-button type="primary" :loading="busy" @click="refund">{{
        refundPending ? '重试原登记' : '确认登记'
      }}</el-button>
    </Dialog>
    <template #footer>
      <div class="operation-footer"
        ><span class="operation-muted">标签请在会员列表单独维护</span
        ><div
          ><el-button :disabled="busy || !!pending || !!refundPending" @click="visible = false"
            >关闭</el-button
          ><el-button
            v-if="member && tab !== 'history'"
            v-hasPermi="['member:operation:create']"
            type="primary"
            :loading="busy"
            @click="submit"
            >{{ pending ? '重试原操作' : '核对并提交' }}</el-button
          ></div
        ></div
      >
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import dayjs from 'dayjs'
import * as Api from '@/api/member/operation'
import { getMemberOwner } from '@/api/mall/order/customerAttribution'
import { useUserStore } from '@/store/modules/user'
import { getLevelList } from '@/api/member/level'
import { getBenefitConfigs } from '@/api/member/gift'
const ownerText = ref('')
const message = useMessage()
const actionNames: Record<string, string> = {
  OPEN: '开通会员',
  RENEW: '同级续费',
  ADJUST: '调整资格',
  GIFT: '赠送权益',
  REFUND: '退款／撤销',
  TAGS: '更新标签'
}
const operationSummary = (row: { action: string; payload: string }) => {
  if (row.action === 'TAGS') return '更新会员标签'
  try {
    const data = JSON.parse(row.payload)
    const parts: string[] = []
    if (row.action === 'REFUND') parts.push(`登记退款 ¥${Number(data.amount || 0).toFixed(2)}`)
    else {
      if (Number(data.paidAmount) > 0) parts.push(`实收 ¥${Number(data.paidAmount).toFixed(2)}`)
      if (Number(data.giftAmount) > 0) parts.push(`赠送额度 ¥${Number(data.giftAmount).toFixed(2)}`)
      if (Number(data.points) > 0) parts.push(`积分 ${data.points}`)
      if (Number(data.drinkQuantity) > 0) parts.push(`赠饮 ${data.drinkQuantity} 杯`)
    }
    if (data.reason) parts.push(data.reason)
    return parts.join(' · ') || '调整会员资格'
  } catch {
    return '历史记录无法解析，请联系管理员核对'
  }
}
const attachBenefits = ref(false)
const giftKinds = ref<string[]>([])
const pendingEndpoint = ref<'legacy' | 'independent'>('independent')
const canChangeTab = () => !busy.value && !pending.value && !refundPending.value
const changeGiftKinds = () => {
  if (!giftKinds.value.includes('amount')) {
    form.value.giftAmount = 0
    form.value.giftExpireTime = undefined
  }
  if (!giftKinds.value.includes('points')) {
    form.value.points = 0
    form.value.pointsExpireTime = undefined
  }
  if (!giftKinds.value.includes('drink')) {
    form.value.drinkQuantity = 0
    form.value.drinkConfigId = undefined
    form.value.drinkExpireTime = undefined
  }
}
const toggleAttached = () => {
  if (!attachBenefits.value) {
    giftKinds.value = []
    changeGiftKinds()
  }
}

const visible = ref(false),
  busy = ref(false),
  error = ref(''),
  tab = ref('grant')
const member = ref<Api.OperationMember>(),
  levels = ref<any[]>([]),
  drinks = ref<any[]>([])
const form = ref<Api.OperationRequest>({} as Api.OperationRequest),
  pending = ref<Api.OperationRequest>()
const history = ref<any[]>([])
const historyPage = ref(1),
  pageSize = ref(10),
  historyTotal = ref(0)
const refundVisible = ref(false),
  refundMax = ref(0),
  refundForm = ref<any>({}),
  refundPending = ref<any>()
const emit = defineEmits(['success'])
const storageKey = () =>
  `member-operation-pending-${useUserStore().getUser.id}-${member.value!.memberId}`
const persist = () => {
  const stored = JSON.parse(sessionStorage.getItem(storageKey()) || '{}')
  sessionStorage.setItem(
    storageKey(),
    JSON.stringify({
      ...stored,
      pending: pending.value,
      pendingEndpoint: pendingEndpoint.value,
      refundPending: refundPending.value
    })
  )
}
const requestId = () => crypto.randomUUID().replace(/-/g, '')
const params = (pageNo: number) => ({
  memberId: member.value!.memberId,
  pageNo,
  pageSize: pageSize.value
})
const loadHistory = async () => {
  const data = await Api.getOperationHistory(params(historyPage.value))
  history.value = data.list
  historyTotal.value = data.total
}
const refresh = async () => {
  member.value = await Api.getOperationMember(member.value!.memberId)
  emit('success')
}
const resetForm = () => {
  attachBenefits.value = false
  giftKinds.value = []
  pendingEndpoint.value = 'independent'
  const m = member.value!
  form.value = {
    requestId: requestId(),
    memberId: m.memberId,
    version: m.version,
    action: tab.value === 'gift' ? 'GIFT' : 'OPEN',
    levelId: m.levelId,
    discount: Number(m.discount),
    permanent: !m.expireTime,
    expireTime: m.expireTime,
    paidAmount: 0,
    receipt: '',
    receiptConfirmed: false,
    giftAmount: 0,
    points: 0,
    drinkQuantity: 0,
    reason: '',
    tags: [],
    publicTags: []
  }
}
const selectLevel = (id: number) => {
  const level = levels.value.find((l) => l.id === id)
  if (level) form.value.discount = Number(level.discount)
}
const close = (done: () => void) => {
  if (!busy.value && !pending.value && !refundPending.value) done()
  else message.warning('请先重试原请求并核对结果，避免重复收款、赠送或兑换')
}
const run = async (action: () => Promise<void>) => {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    await action()
  } catch (e: any) {
    if (e !== 'cancel' && e !== 'close') error.value = e?.message || '操作未完成，请核对后重试'
  } finally {
    busy.value = false
  }
}
const submit = () =>
  run(async () => {
    if (!pending.value) {
      if (
        form.value.action === 'GIFT' &&
        !form.value.giftAmount &&
        !form.value.points &&
        !form.value.drinkQuantity
      )
        return message.warning('请填写本次赠送的额度、积分或杯数')
      if (!form.value.reason.trim()) return message.warning('请填写操作原因')
      if (form.value.action !== 'GIFT' && !form.value.levelId)
        return message.warning('请选择会员等级')
      if (form.value.action !== 'GIFT' && !form.value.permanent && !form.value.expireTime)
        return message.warning('请选择资格有效期')
      if (form.value.giftAmount > 0 && !form.value.giftExpireTime)
        return message.warning('请选择赠送额度有效期')
      if (
        form.value.points > 0 &&
        (!form.value.pointsExpireTime ||
          new Date(form.value.pointsExpireTime).getTime() <= Date.now())
      )
        return message.warning('请选择晚于当前时间的积分到期时间')
      if (
        form.value.drinkQuantity > 0 &&
        (!form.value.drinkConfigId || !form.value.drinkExpireTime)
      )
        return message.warning('请选择赠饮和有效期')
      if (
        form.value.action !== 'GIFT' &&
        form.value.paidAmount > 0 &&
        (!form.value.receiptConfirmed || !form.value.receipt.trim())
      )
        return message.warning('请核对商户到账并填写凭证引用')
      await message.confirm(
        `请核对：等级 ${form.value.action === 'GIFT' ? '保持原等级' : levels.value.find((l) => l.id === form.value.levelId)?.name}，赠送额度 ¥${form.value.giftAmount}，积分 ${form.value.points}，赠饮 ${form.value.drinkQuantity} 杯。`
      )
      pending.value = JSON.parse(
        JSON.stringify({
          ...form.value,
          ...(form.value.action === 'GIFT' ? { paidAmount: 0 } : {})
        })
      )
      for (const key of ['expireTime', 'giftExpireTime', 'pointsExpireTime', 'drinkExpireTime'] as const) {
        const value = pending.value![key]
        if (value && !/^\d+$/.test(String(value))) pending.value![key] = String(dayjs(value).valueOf())
      }
    }
    persist()
    try {
      await (
        pendingEndpoint.value === 'legacy' ? Api.submitOperation : Api.submitIndependentOperation
      )(pending.value!)
    } catch (e) {
      if (e === 'error') {
        pending.value = undefined
        pendingEndpoint.value = 'independent'
        form.value.tags = []
        form.value.publicTags = []
        persist()
        form.value.requestId = requestId()
      }
      throw e
    }
    pending.value = undefined
    persist()
    await refresh()
    resetForm()
    message.success('会员操作已登记')
  })
const closeRefund = (done: () => void) => {
  if (!busy.value && !refundPending.value) done()
  else message.warning('请先重试原退款登记并核对结果')
}
const openRefund = (row: any) => run(async () => {
  refundMax.value = Number(await Api.getRefundRemaining(row.id))
  refundForm.value = {
    operationId: row.id,
    version: member.value!.version,
    requestId: requestId(),
    amount: refundMax.value,
    receipt: '',
    actualRefundConfirmed: false,
    cancelQualification: false,
    revokeUnused: false,
    reason: ''
  }
  refundVisible.value = true
})
const refund = () =>
  run(async () => {
    if (!refundPending.value) {
      if (!refundForm.value.reason.trim()) return message.warning('请填写处理原因')
      if (
        refundForm.value.amount > 0 &&
        (!refundForm.value.actualRefundConfirmed || !refundForm.value.receipt.trim())
      )
        return message.warning('请先核对实际退款和凭证，不能把未知结果记为成功')
      await message.confirm('请核对原单、已用权益及实际退款；本次只登记结果，不再次退款。')
      refundPending.value = JSON.parse(JSON.stringify(refundForm.value))
    }
    persist()
    try {
      await Api.refundOperation(refundPending.value)
    } catch (e) {
      if (e === 'error') {
        refundPending.value = undefined
        persist()
        refundForm.value.requestId = requestId()
      }
      throw e
    }
    refundPending.value = undefined
    persist()
    refundVisible.value = false
    await refresh()
    await loadHistory()
    message.success('会员退款／撤销已登记')
  })
watch(tab, (value) => {
  if (value === 'history') void run(loadHistory)
  else if (!pending.value && !busy.value) form.value.action = value === 'gift' ? 'GIFT' : 'OPEN'
})
const open = (memberId: number) =>
  run(async () => {
    visible.value = true
    member.value = undefined
    ownerText.value = '正在读取会员归属'
    tab.value = 'grant'
    historyPage.value = 1
    history.value = []
    historyTotal.value = 0
    member.value = await Api.getOperationMember(memberId)
    try {
      const owner = await getMemberOwner(memberId)
      ownerText.value = owner.bound ? `当前会员归属：${owner.employeeName}；提交时以最新归属为准` : '当前未绑定员工；提交时仍未绑定则本次办理不归属任何员工'
    } catch { ownerText.value = '会员归属读取失败，请刷新后核对' }
    const [levelData, configData] = await Promise.all([getLevelList(), getBenefitConfigs()])
    levels.value = levelData
    drinks.value = configData.filter((c) => c.benefitType === 2 && c.status === 1)
    resetForm()
    const saved = sessionStorage.getItem(storageKey())
    pending.value = undefined
    refundPending.value = undefined
    refundVisible.value = false
    if (saved) {
      const stored = JSON.parse(saved)
      pending.value = stored.pending
      refundPending.value = stored.refundPending
      if (refundPending.value) {
        refundForm.value = { ...refundPending.value }
        refundMax.value = Number(refundPending.value.amount)
        refundVisible.value = true
      }
      if (pending.value) {
        pendingEndpoint.value = stored.pendingEndpoint || 'legacy'
        form.value = { ...pending.value }
        tab.value = pending.value.action === 'GIFT' ? 'gift' : 'grant'
        giftKinds.value = [
          pending.value.giftAmount > 0 ? 'amount' : '',
          pending.value.points > 0 ? 'points' : '',
          pending.value.drinkQuantity > 0 ? 'drink' : ''
        ].filter(Boolean)
        attachBenefits.value = giftKinds.value.length > 0
      }
    }
  })
defineExpose({ open })
</script>
<style scoped>
.operation-summary {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px;
  margin-bottom: 20px;
  border-radius: 8px;
  background: var(--el-fill-color-light);
}
.operation-summary h3 {
  margin: 0 0 6px;
  font-size: 17px;
}
.operation-muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.8;
}
.operation-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 24px;
}
.operation-grid :deep(.el-select),
.operation-grid :deep(.el-date-editor),
.operation-grid :deep(.el-input-number) {
  width: 100%;
}
.operation-grid :deep(.el-form-item__content) {
  flex-direction: column;
  align-items: stretch;
}
.operation-section-title {
  font-size: 15px;
  font-weight: 600;
  margin: 16px 0;
}
.operation-section-title span,
.gift-block h4 span {
  display: inline-block;
  margin-left: 12px;
  font-size: 12px;
  font-weight: normal;
  color: var(--el-text-color-secondary);
}
.operation-benefit-toggle {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 0;
  border-top: 1px solid var(--el-border-color-lighter);
}
.gift-options {
  margin: 0 0 16px;
}
.gift-block {
  padding: 16px 18px 0;
  margin-bottom: 14px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}
.gift-block h4 {
  margin: 0 0 18px;
  font-size: 14px;
}
.operation-reason {
  border-top: 1px solid var(--el-border-color-lighter);
  padding-top: 20px;
  margin-top: 16px;
}
.operation-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
}
@media (width <= 600px) {
  .operation-grid {
    grid-template-columns: minmax(0, 1fr);
  }
  .operation-section-title span {
    display: block;
    margin-left: 0;
    margin-top: 4px;
  }
  .operation-footer {
    flex-wrap: wrap;
  }
}
</style>
