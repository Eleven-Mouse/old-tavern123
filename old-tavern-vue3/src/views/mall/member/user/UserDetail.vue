<template>
  <el-drawer v-model="drawer" title="会员详情" size="min(860px, 96vw)" @close="invalidateRequests">
    <div v-loading="profileLoading" class="member-summary">
      <el-avatar :size="56" :src="detail.avatar || undefined" class="shrink-0"
        ><Icon icon="ep:user"
      /></el-avatar>
      <div class="summary-text">
        <h2>{{
          profileLoading
            ? '正在读取会员…'
            : profileError
              ? '会员资料暂不可用'
              : detail.nickname || '未设置昵称'
        }}</h2>
        <div class="secondary"
          >会员 ID：{{ memberId }} · 会员码：<span class="member-code">{{
            detail.memberCode || '—'
          }}</span></div
        >
        <el-tag v-if="benefitSummary?.levelName" class="mt-8px" effect="plain">{{
          benefitSummary.levelName
        }}</el-tag>
        <span v-else-if="detail.level != null" class="secondary"
          >原等级字段：{{ detail.level }}</span
        >
      </div>
    </div>
    <el-tabs v-model="activeName" @tab-change="loadActiveSection">
      <el-tab-pane label="基础资料" name="profile">
        <el-alert v-if="profileError" title="基础资料加载失败" type="error" :closable="false"
          ><el-button link type="primary" @click="loadProfile">重新加载</el-button></el-alert
        >
        <template v-else-if="!profileLoading">
          <el-descriptions title="基础资料" :column="2" border class="detail-section">
            <el-descriptions-item label="用户账户">{{
              detail.username || '—'
            }}</el-descriptions-item>
            <el-descriptions-item label="手机号码">{{
              detail.mobile || '未绑定'
            }}</el-descriptions-item>
            <el-descriptions-item label="真实姓名">{{
              detail.realName || '未填写'
            }}</el-descriptions-item>
            <el-descriptions-item label="生日">{{
              detail.birthday || '未填写'
            }}</el-descriptions-item>
            <el-descriptions-item label="注册时间">{{
              detail.createTime ? formatDate(detail.createTime) : '—'
            }}</el-descriptions-item>
            <el-descriptions-item label="登录来源">{{
              loginTypeNames[detail.loginType || ''] || '未知'
            }}</el-descriptions-item>
            <el-descriptions-item label="详细地址" :span="2">{{
              detail.addres || '未填写'
            }}</el-descriptions-item>
            <el-descriptions-item label="备注" :span="2">{{
              detail.mark || '暂无返回内容'
            }}</el-descriptions-item>
          </el-descriptions>
          <el-collapse class="mt-20px">
            <el-collapse-item title="补充资料 · 存量积分与推广字段" name="legacy">
              <p class="secondary"
                >保留历史字段供核对，不作为本店会员等级、促销权益或员工薪酬依据。</p
              >
              <el-descriptions :column="2" border>
                <el-descriptions-item label="积分">{{
                  detail.integral ?? '—'
                }}</el-descriptions-item>
                <el-descriptions-item label="佣金金额">{{
                  detail.brokeragePrice ?? '—'
                }}</el-descriptions-item>
                <el-descriptions-item label="连续签到天数">{{
                  detail.signNum ?? '—'
                }}</el-descriptions-item>
                <el-descriptions-item label="购买次数">{{
                  detail.payCount ?? '—'
                }}</el-descriptions-item>
                <el-descriptions-item label="推广 ID">{{
                  detail.spreadUid ?? '—'
                }}</el-descriptions-item>
                <el-descriptions-item label="下级人数">{{
                  detail.spreadCount ?? '—'
                }}</el-descriptions-item>
                <el-descriptions-item label="登录 IP">{{
                  detail.loginIp || '—'
                }}</el-descriptions-item>
                <el-descriptions-item label="绑定会员卡">{{
                  detail.cardName || '暂无返回内容'
                }}</el-descriptions-item>
              </el-descriptions>
            </el-collapse-item>
          </el-collapse>
        </template>
      </el-tab-pane>
      <el-tab-pane label="会员权益" name="benefits">
        <el-empty v-if="!canReadGifts" description="暂无会员权益查看权限" />
        <div v-else v-loading="benefitLoading" class="detail-section">
          <el-alert v-if="benefitError" title="会员权益加载失败" type="error" :closable="false"
            ><el-button link type="primary" @click="loadBenefits">重新加载</el-button></el-alert
          >
          <template v-else-if="benefitSummary">
            <div class="benefit-amount"
              ><span class="secondary">可用促销权益</span
              ><strong>¥{{ Number(benefitSummary.giftRemain).toFixed(2) }}</strong
              ><p class="secondary">仅用于订单优惠抵扣，不可充值、提现、转赠或兑换现金。</p></div
            >
            <el-descriptions :column="2" border>
              <el-descriptions-item label="会员等级">{{
                benefitSummary.levelName || '未配置'
              }}</el-descriptions-item>
              <el-descriptions-item label="等级折扣系数">{{
                Number(benefitSummary.discount).toFixed(2)
              }}</el-descriptions-item>
              <el-descriptions-item label="会员标签" :span="2"
                ><div class="member-tags"
                  ><el-tag v-for="tag in benefitSummary.tags" :key="tag" effect="plain">{{
                    tag
                  }}</el-tag
                  ><span v-if="!benefitSummary.tags.length" class="secondary">暂无标签</span></div
                ></el-descriptions-item
              >
              <el-descriptions-item label="即将到期" :span="2"
                ><div v-for="(gift, i) in benefitSummary.expiringGifts" :key="i"
                  >¥{{ Number(gift.remainAmount).toFixed(2) }} ·
                  {{ formatDate(gift.expireTime) }} 到期</div
                ><span v-if="!benefitSummary.expiringGifts.length">暂无</span></el-descriptions-item
              >
              <el-descriptions-item label="可用生日礼" :span="2"
                ><div v-for="(gift, i) in benefitSummary.birthdayGifts" :key="i"
                  >{{ gift.reason }} · ¥{{ Number(gift.remainAmount).toFixed(2) }} ·
                  {{ formatDate(gift.expireTime) }} 到期</div
                ><span v-if="!benefitSummary.birthdayGifts.length">暂无</span></el-descriptions-item
              >
            </el-descriptions>
            <h3 class="mt-24px">已配置权益</h3>
            <div v-for="(benefit, i) in benefitSummary.benefits" :key="i" class="configured-benefit"
              ><strong>{{ benefit.name }}</strong
              ><p class="secondary">{{ benefit.content || '暂无说明' }}</p></div
            >
            <el-empty
              v-if="!benefitSummary.benefits.length"
              description="暂无配置权益"
              :image-size="64"
            />
          </template>
        </div>
      </el-tab-pane>
      <el-tab-pane label="消费记录" name="consumption">
        <el-empty v-if="!canReadGifts" description="暂无消费记录查看权限" />
        <template v-else>
          <p class="secondary consumption-note"
            >仅展示已结账的会员堂食订单。出杯数含赠饮、不含已退明细；金额沿用结账口径，不代表退款后净收入。</p
          >
          <el-alert
            v-if="consumptionError"
            title="消费记录加载失败"
            type="error"
            :closable="false"
            class="mb-16px"
            ><el-button link type="primary" @click="getList">重新加载</el-button></el-alert
          >
          <el-table
            v-loading="loading"
            :data="list"
            :empty-text="consumptionError ? '暂时无法读取消费记录' : '暂无已结账的堂食消费记录'"
          >
            <el-table-column label="订单号" prop="order.orderNo" min-width="185" />
            <el-table-column label="桌号" prop="order.tableCode" min-width="80" />
            <el-table-column label="结账金额" min-width="145" align="right"
              ><template #default="{ row }"
                >¥{{ Number(row.order.paidAmount).toFixed(2)
                }}<div class="secondary">{{ row.order.amountSource }}</div></template
              ></el-table-column
            >
            <el-table-column label="出杯数" prop="order.cupCount" min-width="80" align="right" />
            <el-table-column label="使用权益" min-width="220"
              ><template #default="{ row }">{{ benefitText(row) }}</template></el-table-column
            >
            <el-table-column label="结账时间" min-width="175"
              ><template #default="{ row }">{{
                row.order.consumedAt ? formatDate(row.order.consumedAt) : '—'
              }}</template></el-table-column
            >
          </el-table>
          <div class="detail-pagination"
            ><Pagination
              v-if="!consumptionError"
              :total="total"
              v-model:page="queryParams.pageNo"
              v-model:limit="queryParams.pageSize"
              @pagination="getList"
          /></div>
        </template>
      </el-tab-pane>
    </el-tabs>
    <template #footer><el-button @click="drawer = false">关闭详情</el-button></template>
  </el-drawer>
</template>

<script setup lang="ts">
import * as UserApi from '@/api/member/user'
import * as GiftApi from '@/api/member/gift'
import { formatDate as formatDateTime } from '@/utils/formatTime'
import { checkPermi } from '@/utils/permission'
import type { MemberProfile } from './memberProfile'

const formatDate = (value: string) => formatDateTime(new Date(value))
const drawer = ref(false)
const memberId = ref(0)
const detail = ref<MemberProfile>({})
const benefitSummary = ref<GiftApi.MemberBenefitSummaryVO>()
const activeName = ref('profile')
const profileLoading = ref(false)
const profileError = ref(false)
const benefitLoading = ref(false)
const benefitError = ref(false)
const consumptionError = ref(false)
const consumptionLoaded = ref(false)
const loading = ref(false)
const total = ref(0)
const list = ref<GiftApi.MemberConsumptionVO[]>([])
const queryParams = reactive({ pageNo: 1, pageSize: 10, memberId: 0 })
const canReadGifts = computed(() => checkPermi(['member:gift:query']))
const loginTypeNames: Record<string, string> = { routine: '小程序', wechat: '公众号', h5: 'H5' }
let profileRequestId = 0
let benefitRequestId = 0
let consumptionRequestId = 0
const invalidateRequests = () => {
  ++profileRequestId
  ++benefitRequestId
  ++consumptionRequestId
}
const loadProfile = async () => {
  const requestId = ++profileRequestId
  profileLoading.value = true
  profileError.value = false
  detail.value = {}
  try {
    const data = await UserApi.getUser(memberId.value)
    if (requestId === profileRequestId) detail.value = data
  } catch {
    if (requestId === profileRequestId) profileError.value = true
  } finally {
    if (requestId === profileRequestId) profileLoading.value = false
  }
}
const loadBenefits = async () => {
  if (!canReadGifts.value) return
  const requestId = ++benefitRequestId
  benefitLoading.value = true
  benefitError.value = false
  benefitSummary.value = undefined
  try {
    const data = await GiftApi.getMemberBenefitSummary(memberId.value)
    if (requestId === benefitRequestId) benefitSummary.value = data
  } catch {
    if (requestId === benefitRequestId) benefitError.value = true
  } finally {
    if (requestId === benefitRequestId) benefitLoading.value = false
  }
}
const getList = async () => {
  if (!canReadGifts.value) return
  const requestId = ++consumptionRequestId
  loading.value = true
  consumptionError.value = false
  list.value = []
  try {
    const data = await GiftApi.getMemberConsumptionPage({ ...queryParams })
    if (requestId !== consumptionRequestId) return
    list.value = data.list
    total.value = data.total
    consumptionLoaded.value = true
  } catch {
    if (requestId === consumptionRequestId) consumptionError.value = true
  } finally {
    if (requestId === consumptionRequestId) loading.value = false
  }
}
const loadActiveSection = () => {
  if (
    activeName.value === 'consumption' &&
    !consumptionLoaded.value &&
    !loading.value &&
    !consumptionError.value
  )
    getList()
}
const open = (_type: string, id?: number) => {
  if (id == null) return
  invalidateRequests()
  memberId.value = id
  detail.value = {}
  benefitSummary.value = undefined
  profileLoading.value = false
  benefitLoading.value = false
  loading.value = false
  profileError.value = false
  benefitError.value = false
  consumptionError.value = false
  consumptionLoaded.value = false
  activeName.value = 'profile'
  list.value = []
  total.value = 0
  Object.assign(queryParams, { memberId: id, pageNo: 1, pageSize: 10 })
  drawer.value = true
  loadProfile()
  loadBenefits()
}
defineExpose({ open })
const benefitNames: Record<number, string> = {
  1: '折扣',
  2: '赠饮',
  3: '生日礼',
  4: '优先预订',
  5: '促销抵扣'
}
const benefitText = (row: GiftApi.MemberConsumptionVO) => {
  const values = row.benefits.map(
    (item) => `${benefitNames[item.type] || '权益'} ${item.value || ''}`
  )
  const snapshots: [string, number][] = [
    ['订单优惠', row.order.discountAmount],
    ['会员券', row.order.couponAmount],
    ['平台券', row.order.voucherAmount]
  ]
  if (!row.benefits.some((item) => item.type === 5))
    snapshots.push(['促销抵扣', row.order.promotionAmount])
  for (const [name, amount] of snapshots)
    if (Number(amount) > 0) values.push(`${name} ¥${Number(amount).toFixed(2)}`)
  return values.join('；') || '无关联权益流水'
}
</script>

<style scoped lang="scss">
.member-summary {
  display: flex;
  align-items: center;
  gap: 16px;
  min-height: 80px;
  padding: 16px;
  margin-bottom: 16px;
  background: var(--el-fill-color-light);
  border-radius: var(--el-border-radius-base);
}

.summary-text {
  min-width: 0;

  h2 {
    margin: 0 0 8px;
    font-size: 20px;
    overflow-wrap: anywhere;
  }
}

.secondary {
  font-size: 12px;
  line-height: 1.7;
  color: var(--el-text-color-secondary);
}

.member-code {
  overflow-wrap: anywhere;
}

.detail-section {
  min-height: 180px;
}

:deep(.el-descriptions__table) {
  table-layout: fixed;
}

:deep(.el-descriptions__content) {
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

.member-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;

  :deep(.el-tag) {
    height: auto;
    white-space: normal;
    overflow-wrap: anywhere;
  }
}

.benefit-amount {
  padding: 16px;
  margin-bottom: 20px;
  border: 1px solid var(--el-border-color-light);
  border-radius: var(--el-border-radius-base);

  strong {
    display: block;
    margin: 6px 0;
    font-size: 26px;
    color: var(--el-color-primary);
  }

  p {
    margin: 0;
  }
}

.configured-benefit {
  margin: 12px 0;

  p {
    margin: 4px 0;
    overflow-wrap: anywhere;
  }
}

.consumption-note {
  padding: 12px;
  background: var(--el-fill-color-light);
  border-radius: var(--el-border-radius-base);
}

.detail-pagination {
  display: flow-root;
  overflow-x: auto;
}
</style>
