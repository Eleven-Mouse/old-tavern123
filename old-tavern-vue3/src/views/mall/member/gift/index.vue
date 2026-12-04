<template>
  <div class="member-page">
    <div class="page-heading"
      ><h1>赠送金额</h1><p>登记和查询会员促销权益额度，保留每笔赠送原因与使用记录。</p></div
    >
    <ContentWrap>
      <el-form
        class="page-search"
        label-position="top"
        :model="queryParams"
        @submit.prevent="search"
      >
        <el-form-item label="会员 ID"
          ><el-input-number
            v-model="queryParams.memberId"
            :min="1"
            :precision="0"
            :controls="false"
            placeholder="输入会员 ID"
        /></el-form-item>
        <el-form-item label="权益状态"
          ><el-select v-model="queryParams.status" clearable placeholder="全部状态"
            ><el-option label="生效" :value="0" /><el-option label="已用完" :value="1" /><el-option
              label="已过期"
              :value="2" /></el-select
        ></el-form-item>
        <el-form-item label="到期时间"
          ><el-date-picker
            v-model="queryParams.expireTime"
            type="daterange"
            value-format="YYYY-MM-DD HH:mm:ss"
            :default-time="rangeDefaultTime"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
        /></el-form-item>
        <div class="search-actions"
          ><el-button type="primary" native-type="submit">查询</el-button
          ><el-button @click="reset">重置</el-button></div
        >
      </el-form>
    </ContentWrap>
    <ContentWrap>
      <p class="page-note">促销权益额度仅用于订单优惠，不可充值、提现、转赠或兑换现金。</p>
      <div class="page-toolbar"
        ><div
          ><strong>促销权益记录</strong
          ><span class="muted ml-12px">{{
            loading ? '正在查询…' : error ? '查询未完成' : `共 ${total} 笔`
          }}</span></div
        ><div
          ><el-button v-hasPermi="['member:gift:query']" @click="openLogs">权益流水</el-button
          ><el-button v-hasPermi="['member:gift:create']" type="primary" @click="open"
            >登记促销权益</el-button
          ></div
        ></div
      >
      <el-alert
        v-if="error"
        title="促销权益加载失败，请重试。"
        type="error"
        :closable="false"
        class="mb-16px"
        ><el-button link type="primary" @click="getList">重新加载</el-button></el-alert
      >
      <el-table v-loading="loading" :data="list" row-key="id">
        <el-table-column prop="id" label="记录 ID" width="95" />
        <el-table-column prop="memberId" label="会员 ID" min-width="110" />
        <el-table-column label="来源" min-width="100"
          ><template #default="{ row }">{{ sourceLabel(row.source) }}</template></el-table-column
        >
        <el-table-column label="发放额度（元）" min-width="140" align="right"
          ><template #default="{ row }">{{
            formatMemberAmount(row.amount)
          }}</template></el-table-column
        >
        <el-table-column label="剩余额度（元）" min-width="140" align="right"
          ><template #default="{ row }">{{
            formatMemberAmount(row.remainAmount)
          }}</template></el-table-column
        >
        <el-table-column label="状态" width="100"
          ><template #default="{ row }"
            ><el-tag :type="row.status === 0 ? 'success' : 'info'" effect="plain">{{
              statusLabel(row.status)
            }}</el-tag></template
          ></el-table-column
        >
        <el-table-column label="到期时间" min-width="175"
          ><template #default="{ row }">{{
            row.expireTime ? formatMemberTime(row.expireTime) : '永久有效'
          }}</template></el-table-column
        >
        <el-table-column prop="reason" label="登记原因" min-width="220" show-overflow-tooltip />
        <template #empty
          ><el-empty
            :description="
              error
                ? '暂时无法读取促销权益'
                : hasSearch
                  ? '没有匹配的促销权益记录'
                  : '暂无促销权益登记'
            "
        /></template>
      </el-table>
      <div class="pagination-wrap"
        ><Pagination
          v-if="!error"
          :total="total"
          v-model:page="queryParams.pageNo"
          v-model:limit="queryParams.pageSize"
          @pagination="getList"
      /></div>
    </ContentWrap>
    <Dialog
      v-model="visible"
      title="登记促销权益额度"
      width="min(680px, 94vw)"
      scroll
      max-height="65vh"
      :before-close="closeForm"
    >
      <el-form
        ref="formRef"
        :model="formData"
        :rules="rules"
        label-position="top"
        :disabled="saving"
        class="member-dialog"
      >
        <h3>会员与来源</h3
        ><div class="form-grid">
          <el-form-item label="会员 ID" prop="memberId"
            ><el-input-number
              v-model="formData.memberId"
              :min="1"
              :precision="0"
              :controls="false"
              placeholder="输入会员 ID"
          /></el-form-item>
          <el-form-item label="权益来源" prop="source"
            ><el-select v-model="formData.source"
              ><el-option label="活动赠送" :value="1" /><el-option
                label="老板赠送"
                :value="2" /><el-option label="消费回馈" :value="3" /></el-select
          ></el-form-item> </div
        ><h3>额度与有效期</h3
        ><div class="form-grid">
          <el-form-item label="权益额度（元）" prop="amount"
            ><el-input-number
              v-model="formData.amount"
              :min="0.01"
              :precision="2"
              placeholder="输入赠送额度"
          /></el-form-item>
          <el-form-item label="到期时间" prop="expireTime"
            ><el-date-picker
              v-model="formData.expireTime"
              type="datetime"
              value-format="YYYY-MM-DD HH:mm:ss"
              placeholder="选择未来的到期时间"
          /></el-form-item>
        </div>
        <el-form-item label="登记原因" prop="reason"
          ><el-input
            v-model="formData.reason"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="说明本次赠送原因，便于后续核对"
        /></el-form-item>
        <p class="field-hint">确认会员及额度后再登记。本次登记为促销优惠，不是现金入账。</p>
      </el-form>
      <template #footer
        ><el-button :disabled="saving" @click="visible = false">取消</el-button
        ><el-button
          v-hasPermi="['member:gift:create']"
          type="primary"
          :loading="saving"
          @click="submit"
          >确认登记</el-button
        ></template
      >
    </Dialog>
    <Dialog
      v-model="logVisible"
      title="权益使用流水"
      width="min(1100px, 96vw)"
      scroll
      max-height="65vh"
    >
      <div class="member-page">
        <el-form
          class="page-search"
          label-position="top"
          :model="logQuery"
          @submit.prevent="searchLogs"
        >
          <el-form-item label="会员 ID"
            ><el-input-number
              v-model="logQuery.memberId"
              :min="1"
              :precision="0"
              :controls="false"
              placeholder="全部会员"
          /></el-form-item>
          <el-form-item label="订单 ID"
            ><el-input-number
              v-model="logQuery.orderId"
              :min="1"
              :precision="0"
              :controls="false"
              placeholder="全部订单"
          /></el-form-item>
          <el-form-item label="发生时间"
            ><el-date-picker
              v-model="logQuery.createTime"
              type="daterange"
              value-format="YYYY-MM-DD HH:mm:ss"
              :default-time="rangeDefaultTime"
              start-placeholder="开始日期"
              end-placeholder="结束日期"
          /></el-form-item>
          <div class="search-actions"
            ><el-button type="primary" native-type="submit">查询</el-button
            ><el-button @click="resetLogs">重置</el-button></div
          >
        </el-form>
        <el-alert
          v-if="logError"
          title="权益流水加载失败，请重试。"
          type="error"
          :closable="false"
          class="my-16px"
          ><el-button link type="primary" @click="getLogs">重新加载</el-button></el-alert
        >
        <el-table v-loading="logLoading" :data="logs" class="mt-16px">
          <el-table-column prop="memberId" label="会员 ID" min-width="100" />
          <el-table-column prop="orderId" label="订单 ID" min-width="100" />
          <el-table-column label="权益类型" min-width="175"
            ><template #default="{ row }">{{
              logTypeLabel(row.benefitType)
            }}</template></el-table-column
          >
          <el-table-column
            prop="value"
            label="权益内容 / 金额"
            min-width="150"
            show-overflow-tooltip
          />
          <el-table-column prop="operatorId" label="操作人 ID" min-width="100" />
          <el-table-column prop="remark" label="来源与说明" min-width="200" show-overflow-tooltip />
          <el-table-column label="发生时间" min-width="175"
            ><template #default="{ row }">{{
              formatMemberTime(row.createTime)
            }}</template></el-table-column
          >
          <template #empty
            ><el-empty
              :description="logError ? '暂时无法读取权益流水' : '暂无匹配的权益使用流水'"
              :image-size="72"
          /></template>
        </el-table>
        <div class="pagination-wrap"
          ><Pagination
            v-if="!logError"
            :total="logTotal"
            v-model:page="logQuery.pageNo"
            v-model:limit="logQuery.pageSize"
            @pagination="getLogs"
        /></div>
      </div>
      <template #footer><el-button @click="logVisible = false">关闭流水</el-button></template>
    </Dialog>
  </div>
</template>
<script setup lang="ts" name="MemberGift">
import * as GiftApi from '@/api/member/gift'
import { generateUUID } from '@/utils'
import dayjs from 'dayjs'
import type { FormInstance, FormRules } from 'element-plus'
import {
  formatMemberAmount,
  formatMemberTime,
  rangeDefaultTime,
  type GiftRecord,
  type BenefitLog
} from '../management'
const message = useMessage()
const loading = ref(false)
const error = ref(false)
const saving = ref(false)
const visible = ref(false)
const total = ref(0)
const list = ref<GiftRecord[]>([])
const hasSearch = ref(false)
const formRef = ref<FormInstance>()
const queryParams = reactive<
  Omit<GiftApi.GiftPageReqVO, 'expireTime'> & { expireTime?: [string, string] }
>({ pageNo: 1, pageSize: 10 })
const formData = reactive<
  Omit<GiftApi.GiftCreateReqVO, 'memberId' | 'amount'> & { memberId?: number; amount?: number }
>({ source: 1, expireTime: '', reason: '' })
const logVisible = ref(false)
const logLoading = ref(false)
const logError = ref(false)
const logs = ref<BenefitLog[]>([])
const logTotal = ref(0)
const logQuery = reactive<{
  pageNo: number
  pageSize: number
  memberId?: number
  orderId?: number
  createTime?: [string, string]
}>({ pageNo: 1, pageSize: 10 })
const rules: FormRules = {
  memberId: [{ required: true, message: '请输入会员 ID', trigger: 'blur' }],
  source: [{ required: true, message: '请选择权益来源', trigger: 'change' }],
  amount: [{ required: true, message: '请输入权益额度', trigger: 'blur' }],
  expireTime: [
    { required: true, message: '请选择到期时间', trigger: 'change' },
    {
      validator: (_rule, value, callback) => {
        if (!value || dayjs(value).valueOf() > Date.now()) callback()
        else callback(new Error('到期时间必须晚于当前时间'))
      },
      trigger: 'change'
    }
  ],
  reason: [{ required: true, whitespace: true, message: '请输入登记原因', trigger: 'blur' }]
}
const sourceLabel = (value: number) =>
  ({ 1: '活动赠送', 2: '老板赠送', 3: '消费回馈', 4: '生日礼', 5: '消费抽奖' })[value] || '未知'
const logTypeLabel = (value: number) =>
  ({
    1: '等级折扣',
    2: '人工赠饮',
    3: '生日礼',
    4: '优先预订',
    5: '权益额度抵扣',
    6: '取消返还（含过期部分）',
    7: '取消返还待人工核对'
  })[value] || '未知'
const statusLabel = (value: number) => ({ 0: '生效', 1: '已用完', 2: '已过期', 3: '已撤销' })[value] || '未知'
let listRequest = 0
const getList = async () => {
  const current = ++listRequest
  const query = { ...queryParams }
  loading.value = true
  error.value = false
  list.value = []
  hasSearch.value = query.memberId != null || query.status != null || !!query.expireTime?.length
  try {
    const data = await GiftApi.getGiftPage(query)
    if (current !== listRequest) return
    list.value = data.list
    total.value = data.total
  } catch {
    if (current === listRequest) error.value = true
  } finally {
    if (current === listRequest) loading.value = false
  }
}
const search = () => {
  queryParams.pageNo = 1
  getList()
}
const reset = () => {
  Object.assign(queryParams, { memberId: undefined, status: undefined, expireTime: undefined })
  search()
}
const open = async () => {
  Object.assign(formData, {
    requestId: generateUUID(),
    memberId: undefined,
    source: 1,
    amount: undefined,
    expireTime: '',
    reason: ''
  })
  visible.value = true
  await nextTick()
  formRef.value?.clearValidate()
}
const closeForm = (done: () => void) => {
  if (!saving.value) done()
}
const submit = async () => {
  if (saving.value || !formRef.value) return
  saving.value = true
  try {
    if (!(await formRef.value.validate().catch(() => false))) return
    // 后端 JSON 日期按毫秒时间戳解析，查询参数仍沿用日期字符串。
    await GiftApi.createGift({
      ...formData,
      expireTime: String(dayjs(formData.expireTime).valueOf())
    } as GiftApi.GiftCreateReqVO)
    message.success('促销权益已登记')
    visible.value = false
    getList()
  } catch {
    /* 失败保留登记内容。 */
  } finally {
    saving.value = false
  }
}
let logRequest = 0
const getLogs = async () => {
  const current = ++logRequest
  logLoading.value = true
  logError.value = false
  logs.value = []
  try {
    const data = await GiftApi.getBenefitLogPage({ ...logQuery })
    if (current !== logRequest) return
    logs.value = data.list
    logTotal.value = data.total
  } catch {
    if (current === logRequest) logError.value = true
  } finally {
    if (current === logRequest) logLoading.value = false
  }
}
const openLogs = () => {
  logVisible.value = true
  getLogs()
}
const searchLogs = () => {
  logQuery.pageNo = 1
  getLogs()
}
const resetLogs = () => {
  Object.assign(logQuery, { memberId: undefined, orderId: undefined, createTime: undefined })
  searchLogs()
}
onMounted(getList)
</script>
<style scoped lang="scss" src="../member-workspace.scss"></style>
