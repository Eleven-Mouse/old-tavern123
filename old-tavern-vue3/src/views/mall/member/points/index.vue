<template>
  <ContentWrap title="积分管理">
    <el-alert
      title="积分仅用于到店兑换礼品，不可抵现。选择会员后可查看流水及办理兑礼；礼品配置无需选择会员。"
      type="info"
      :closable="false"
      class="mb-16px"
    />
    <el-form label-position="top" class="points-search" @submit.prevent="search(true)">
      <el-form-item label="会员昵称"
        ><el-input v-model="query.nickname" clearable placeholder="输入会员昵称"
      /></el-form-item>
      <el-form-item label="手机号码"
        ><el-input v-model="query.phone" clearable placeholder="输入手机号码"
      /></el-form-item>
      <el-form-item class="points-search-action"
        ><el-button type="primary" native-type="submit" :loading="searching"
          >查找会员</el-button
        ></el-form-item
      >
    </el-form>
    <el-alert v-if="searchError" :title="searchError" type="error" :closable="false" />
    <el-table
      v-loading="searching"
      :data="members"
      row-key="memberId"
      empty-text="请查找并选择需要办理积分业务的会员"
    >
      <el-table-column prop="nickname" label="会员昵称" />
      <el-table-column prop="memberCode" label="会员码" min-width="160" />
      <el-table-column prop="mobile" label="手机号码" />
      <el-table-column prop="points" label="兑礼积分" />
      <el-table-column label="操作" width="100"
        ><template #default="{ row }"
          ><el-button
            link
            type="primary"
            :disabled="busy || !!redeemPending"
            @click="selectMember(row.memberId)"
            >选择</el-button
          ></template
        ></el-table-column
      >
    </el-table>
    <Pagination
      v-if="membersTotal"
      :total="membersTotal"
      v-model:page="query.pageNo"
      v-model:limit="query.pageSize"
      @pagination="search()"
    />
  </ContentWrap>
  <ContentWrap>
    <el-alert v-if="error" :title="error" type="error" :closable="false" class="mb-12px" />
    <p v-if="member"
      >当前会员：{{ member.nickname || '未设置昵称' }} · {{ member.memberCode }} · 可用兑礼积分：{{
        member.points
      }}</p
    >
    <el-alert
      v-if="redeemPending"
      title="上次兑换结果待核对，请重试原兑换，勿重复扣分或发礼。"
      type="warning"
      :closable="false"
      class="mb-12px"
    />
    <el-tabs v-model="tab">
      <el-tab-pane label="积分流水" name="points" :disabled="!member">
        <el-alert
          v-if="member?.pendingPoints"
          :title="`有 ${member.pendingPoints} 分待管理员补设期限，暂不可兑换。补录不会新增或重复赠送积分。`"
          type="warning"
          :closable="false"
          class="mb-12px"
        />
        <el-button
          v-if="member?.pendingPoints"
          v-hasRole="['super_admin']"
          :disabled="busy"
          class="mb-12px"
          @click="prepareHistory"
          >整理历史来源</el-button
        >
        <el-table v-loading="busy" :data="pointLogs"
          ><el-table-column prop="createTime" label="时间" min-width="170" /><el-table-column
            prop="delta"
            label="变动"
          /><el-table-column prop="afterPoints" label="变动后" /><el-table-column
            prop="remaining"
            label="来源剩余"
          /><el-table-column label="到期时间" min-width="170"
            ><template #default="{ row }">{{
              row.expireTime || (row.remaining > 0 ? '待补期限，暂不可兑换' : '—')
            }}</template></el-table-column
          >
          <el-table-column prop="expiryReason" label="补录原因" min-width="140" />
          <el-table-column prop="reason" label="原因" min-width="180" /><el-table-column
            label="纠错"
            ><template #default="{ row }"
              ><el-button
                v-if="row.delta > 0 && row.remaining > 0 && !row.expireTime"
                v-hasRole="['super_admin']"
                link
                :disabled="busy || !!redeemPending"
                @click="openPointExpiry(row)"
                >补设期限</el-button
              >
              <el-button
                v-if="row.delta > 0 && row.remaining > 0 && row.operatorId"
                v-hasPermi="['member:point:revoke']"
                link
                :disabled="busy"
                @click="revoke(row)"
                >冲正</el-button
              ></template
            ></el-table-column
          ></el-table
        >
        <Pagination
          :total="pointsTotal"
          v-model:page="pointsPage"
          v-model:limit="pageSize"
          @pagination="loadPoints"
        />
      </el-tab-pane>
      <el-tab-pane label="到店积分兑礼" name="redeem" :disabled="!member">
        <el-alert
          title="请核实本人兑换意愿，备好实物；扣分成功后另行确认交付，勿重复发礼。"
          type="info"
          :closable="false"
        />
        <el-form label-position="top" :disabled="busy || !!redeemPending">
          <el-form-item label="礼品"
            ><el-select v-model="selectedGift" placeholder="选择礼品"
              ><el-option
                v-for="gift in gifts"
                :key="gift.id"
                :value="gift.id"
                :label="`${gift.title} · ${gift.score} 积分 · 库存 ${gift.stock}`" /></el-select
          ></el-form-item>
          <el-form-item label="数量"
            ><el-input-number v-model="quantity" :min="1" :max="10000" :precision="0"
          /></el-form-item>
          <p>本次需 {{ (gifts.find((g) => g.id === selectedGift)?.score || 0) * quantity }} 积分</p>
          <el-checkbox v-model="memberConfirmed">已当面核实本人兑换意愿</el-checkbox>
        </el-form>
        <el-button
          v-hasPermi="['member:point:redeem']"
          class="mt-12px"
          type="primary"
          :loading="busy"
          @click="redeem"
          >{{ redeemPending ? '重试原兑换' : '确认扣分并登记兑换' }}</el-button
        >
        <Pagination
          :total="giftsTotal"
          v-model:page="giftsPage"
          v-model:limit="pageSize"
          @pagination="loadGifts"
        />
        <el-table :data="redemptions" class="mt-16px"
          ><el-table-column prop="id" label="兑换单" /><el-table-column
            prop="title"
            label="礼品"
          /><el-table-column prop="quantity" label="数量" /><el-table-column
            prop="totalPoints"
            label="积分"
          /><el-table-column label="状态"
            ><template #default="{ row }">{{
              ['待交付', '已交付', '已撤销', '已退礼'][row.status]
            }}</template></el-table-column
          ><el-table-column label="操作" min-width="180"
            ><template #default="{ row }"
              ><el-button
                v-if="row.status === 0"
                v-hasPermi="['member:point:redeem']"
                link
                :disabled="busy"
                @click="deliver(row)"
                >确认交付</el-button
              ><el-button
                v-if="row.status === 0 || row.status === 1"
                v-hasPermi="['member:point:revoke']"
                link
                :disabled="busy"
                @click="cancel(row)"
                >{{ row.status === 0 ? '撤销' : '实物退礼' }}</el-button
              ></template
            ></el-table-column
          ></el-table
        >
        <Pagination
          :total="redemptionsTotal"
          v-model:page="redemptionsPage"
          v-model:limit="pageSize"
          @pagination="loadRedemptions"
        />
      </el-tab-pane>
      <el-tab-pane label="礼品配置" name="gifts">
        <section class="gift-editor">
          <div class="gift-section-heading">
            <h3>{{ giftForm.id ? '编辑礼品' : '新建礼品' }}</h3>
            <p>填写礼品资料、兑换积分和可用库存，保存后生效。</p>
          </div>
          <el-form label-position="top" :disabled="busy" class="gift-form">
            <el-form-item label="礼品图片（选填）" class="gift-image">
              <UploadImg v-model="giftForm.image" :disabled="busy" width="180px" height="180px">
                <template #empty>
                  <Icon icon="ep:upload-filled" />
                  <span>点击或拖拽上传</span>
                </template>
                <template #tip>支持 JPG、PNG、GIF<br />图片小于 5MB</template>
              </UploadImg>
            </el-form-item>
            <div class="gift-fields">
              <el-form-item label="礼品名称" class="gift-field-wide">
                <el-input
                  v-model="giftForm.title"
                  maxlength="100"
                  placeholder="请输入礼品名称"
                  show-word-limit
                />
              </el-form-item>
              <el-form-item label="单件所需积分">
                <el-input-number
                  v-model="giftForm.score"
                  :min="1"
                  :max="100000000"
                  :precision="0"
                  controls-position="right"
                />
              </el-form-item>
              <el-form-item label="库存">
                <el-input-number
                  v-model="giftForm.stock"
                  :min="0"
                  :max="1000000"
                  :precision="0"
                  controls-position="right"
                />
              </el-form-item>
              <el-form-item label="上架状态" class="gift-field-wide">
                <div class="gift-status">
                  <el-switch v-model="giftForm.isSwitch" :active-value="1" :inactive-value="0" />
                  <span>{{
                    giftForm.isSwitch === 1 ? '已上架，可用于到店兑换' : '已下架，暂停新增兑换'
                  }}</span>
                </div>
              </el-form-item>
              <el-form-item label="调整原因" class="gift-field-wide">
                <el-input
                  v-model="giftForm.reason"
                  type="textarea"
                  :rows="2"
                  maxlength="200"
                  placeholder="请填写新增或调整原因"
                  show-word-limit
                />
              </el-form-item>
              <div class="gift-actions gift-field-wide">
                <el-button
                  v-hasPermi="['member:point:gift']"
                  type="primary"
                  :loading="busy"
                  @click="saveGift"
                  >保存礼品</el-button
                >
                <el-button :disabled="busy" @click="resetGift">新建礼品</el-button>
              </div>
            </div>
          </el-form>
        </section>
        <div class="gift-section-heading gift-list-heading">
          <h3>礼品列表</h3>
          <span>共 {{ managedTotal }} 件礼品</span>
        </div>
        <el-table v-loading="busy" :data="managedGifts" row-key="id">
          <el-table-column label="图片" width="88">
            <template #default="{ row }">
              <el-image
                v-if="row.image"
                :src="row.image"
                :preview-src-list="[row.image]"
                preview-teleported
                fit="cover"
                class="gift-thumbnail"
              >
                <template #error
                  ><div class="gift-image-placeholder"><Icon icon="ep:picture" /></div
                ></template>
              </el-image>
              <div v-else class="gift-image-placeholder"><Icon icon="ep:picture" /></div>
            </template>
          </el-table-column>
          <el-table-column prop="title" label="礼品名称" min-width="180" show-overflow-tooltip />
          <el-table-column prop="score" label="所需积分" min-width="110" align="right" />
          <el-table-column prop="stock" label="库存" min-width="100" align="right" />
          <el-table-column label="状态" width="110" align="center">
            <template #default="{ row }"
              ><el-tag :type="row.isSwitch === 1 ? 'success' : 'info'">{{
                row.isSwitch === 1 ? '已上架' : '已下架'
              }}</el-tag></template
            >
          </el-table-column>
          <el-table-column label="操作" width="90" align="center" fixed="right">
            <template #default="{ row }"
              ><el-button
                v-hasPermi="['member:point:gift']"
                link
                type="primary"
                :disabled="busy"
                @click="editGift(row)"
                >编辑</el-button
              ></template
            >
          </el-table-column>
        </el-table>
        <Pagination
          :total="managedTotal"
          v-model:page="managedPage"
          v-model:limit="pageSize"
          @pagination="loadManaged"
        />
      </el-tab-pane>
    </el-tabs>
  </ContentWrap>
  <el-dialog
    v-model="pointExpiryVisible"
    title="补设历史积分期限"
    width="480px"
    :close-on-click-modal="false"
    :before-close="closePointExpiry"
  >
    <p>本次处理 {{ pointExpiryGrant?.remaining }} 分，确认后按所选期限生效。</p>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-alert v-if="pointExpiryPending" title="原补录结果待核对，请重试原补录。" type="warning" :closable="false" />
    <el-form label-position="top" :disabled="busy || !!pointExpiryPending">
      <el-form-item label="到期时间" required
        ><el-date-picker
          v-model="pointExpiryTime"
          type="datetime"
          value-format="YYYY-MM-DD HH:mm:ss"
      /></el-form-item>
      <el-form-item label="补录原因" required
        ><el-input v-model="pointExpiryReason" type="textarea" maxlength="200"
      /></el-form-item>
    </el-form>
    <template #footer
      ><el-button type="primary" :loading="busy" @click="savePointExpiry"
        >{{ pointExpiryPending ? '重试原补录' : '确认生效' }}</el-button
      ></template
    >
  </el-dialog>
</template>
<script setup lang="ts">
import * as Api from '@/api/member/operation'
import { UploadImg } from '@/components/UploadFile'
import { useUserStore } from '@/store/modules/user'
import { onBeforeRouteLeave } from 'vue-router'
defineOptions({ name: 'MemberPoints' })
const message = useMessage()
const route = useRoute()
const router = useRouter()
const busy = ref(false),
  error = ref(''),
  tab = ref('gifts')
const member = ref<Api.OperationMember>()
const pointExpiryVisible = ref(false)
const pointExpiryGrant = ref<Api.PointLog>()
const pointExpiryTime = ref('')
const pointExpiryReason = ref('')
const pointExpiryPending = ref<Parameters<typeof Api.setPointExpiry>[0]>()
const query = reactive({ nickname: '', phone: '', pageNo: 1, pageSize: 10 })
const members = ref<Api.OperationMember[]>([]),
  membersTotal = ref(0),
  searching = ref(false)
const searchError = ref('')
const search = async (reset = false) => {
  if (reset) query.pageNo = 1
  searching.value = true
  searchError.value = ''
  try {
    const data = await Api.getOperationPage(query)
    members.value = data.list
    membersTotal.value = data.total
  } catch {
    members.value = []
    membersTotal.value = 0
    searchError.value = '会员查询失败，请重试'
  } finally {
    searching.value = false
  }
}
const pointLogs = ref<Api.PointLog[]>([]),
  gifts = ref<Api.OfflineGift[]>([]),
  redemptions = ref<Api.Redemption[]>([])
const pointsPage = ref(1),
  giftsPage = ref(1),
  redemptionsPage = ref(1),
  pageSize = ref(10)
const pointsTotal = ref(0),
  giftsTotal = ref(0),
  redemptionsTotal = ref(0)
const selectedGift = ref<number>(),
  quantity = ref(1),
  memberConfirmed = ref(false),
  redeemPending = ref<any>()
const managedGifts = ref<Api.OfflineGift[]>([]),
  managedPage = ref(1),
  managedTotal = ref(0)
const newGift = () => ({
  requestId: crypto.randomUUID().replace(/-/g, ''),
  id: undefined as number | undefined,
  title: '',
  score: 100,
  stock: 0,
  image: '',
  isSwitch: 1,
  expectedStock: undefined as number | undefined,
  reason: ''
})
const giftForm = ref(newGift())
const storageKey = () =>
  `member-operation-pending-${useUserStore().getUser.id}-${member.value!.memberId}`
const persist = () => {
  const stored = JSON.parse(sessionStorage.getItem(storageKey()) || '{}')
  sessionStorage.setItem(
    storageKey(),
    JSON.stringify({ ...stored, redeemPending: redeemPending.value })
  )
}
const requestId = () => crypto.randomUUID().replace(/-/g, '')
const params = (pageNo: number) => ({
  memberId: member.value!.memberId,
  pageNo,
  pageSize: pageSize.value
})
const loadPoints = async () => {
  const data = await Api.getPointLogs(params(pointsPage.value))
  pointLogs.value = data.list
  pointsTotal.value = data.total
}
const loadGifts = async () => {
  const data = await Api.getOfflineGifts({ pageNo: giftsPage.value, pageSize: pageSize.value })
  gifts.value = data.list
  giftsTotal.value = data.total
}
const loadManaged = async () => {
  const data = await Api.getOfflineGifts({
    pageNo: managedPage.value,
    pageSize: pageSize.value,
    manage: true
  })
  managedGifts.value = data.list
  managedTotal.value = data.total
}
const loadRedemptions = async () => {
  const data = await Api.getRedemptions(params(redemptionsPage.value))
  redemptions.value = data.list
  redemptionsTotal.value = data.total
}
const refresh = async () => {
  member.value = await Api.getOperationMember(member.value!.memberId)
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
const prepareHistory = () =>
  run(async () => {
    if (redeemPending.value) return message.warning('请先核对原兑换结果')
    await Api.preparePointHistory(member.value!.memberId)
    await refresh()
    await loadPoints()
  })
const openPointExpiry = (row: Api.PointLog) => {
  if (busy.value || redeemPending.value) return
  pointExpiryGrant.value = row
  pointExpiryTime.value = ''
  pointExpiryReason.value = ''
  pointExpiryPending.value = undefined
  pointExpiryVisible.value = true
}
const closePointExpiry = (done: () => void) => {
  if (!busy.value && !pointExpiryPending.value) done()
  else message.warning('请重试原补录并核对结果')
}
const savePointExpiry = () =>
  run(async () => {
    if (!pointExpiryPending.value) {
      if (
        !pointExpiryTime.value ||
        new Date(pointExpiryTime.value).getTime() <= Date.now() ||
        !pointExpiryReason.value.trim()
      )
        return message.warning('请选择未来到期时间并填写原因')
      await message.confirm('确认已逐笔核对来源和剩余积分，按此期限生效？')
      pointExpiryPending.value = {
        memberId: member.value!.memberId,
        grantId: pointExpiryGrant.value!.id,
        expireTime: pointExpiryTime.value,
        reason: pointExpiryReason.value.trim()
      }
    }
    try {
      await Api.setPointExpiry(pointExpiryPending.value)
    } catch (e) {
      if (e === 'error') pointExpiryPending.value = undefined
      throw e
    }
    pointExpiryPending.value = undefined
    pointExpiryVisible.value = false
    await refresh()
    await loadPoints()
    message.success('期限已补录，积分已生效')
  })
const redeem = () =>
  run(async () => {
    if (!redeemPending.value) {
      if (!selectedGift.value || !memberConfirmed.value)
        return message.warning('请选择礼品并核实本人兑换意愿')
      redeemPending.value = {
        requestId: requestId(),
        memberId: member.value!.memberId,
        productId: selectedGift.value,
        quantity: quantity.value,
        reason: '到店当面兑换礼品',
        memberConfirmed: true
      }
    }
    persist()
    try {
      await Api.redeemGift(redeemPending.value)
    } catch (e) {
      if (e === 'error') {
        redeemPending.value = undefined
        persist()
      }
      throw e
    }
    redeemPending.value = undefined
    persist()
    await refresh()
    await Promise.all([loadGifts(), loadRedemptions(), loadPoints()])
    message.success('兑换已登记，请交付实物后确认交付')
  })
const deliver = (row: Api.Redemption) =>
  run(async () => {
    await message.confirm('确认该礼品已实际交给本人？')
    await Api.deliverGift({ id: row.id, reason: '当面交付', confirmed: true })
    await loadRedemptions()
  })
const cancel = (row: Api.Redemption) =>
  run(async () => {
    const result = await message.prompt(
      row.status === 0 ? '填写撤销原因，积分和库存将原路恢复' : '确认实物已经收回，并填写退礼原因',
      '兑换处理'
    )
    let restock = true
    if (row.status === 1)
      restock = await message
        .confirm('收回的礼品是否完好且可以重新入库？确认表示入库，取消表示不入库。')
        .then(
          () => true,
          () => false
        )
    const data = { id: row.id, reason: result.value, confirmed: true, restock }
    if (row.status === 0) await Api.cancelRedemption(data)
    else await Api.returnGift(data)
    await refresh()
    await Promise.all([loadRedemptions(), loadGifts(), loadPoints()])
  })
const revoke = (row: Api.PointLog) =>
  run(async () => {
    const result = await message.prompt(
      `冲正本笔尚未使用的 ${row.remaining} 积分，请填写原因`,
      '积分冲正'
    )
    await Api.revokePoints({
      memberId: member.value!.memberId,
      grantId: row.id,
      points: row.remaining,
      requestId: `revoke_${row.id}`,
      reason: result.value
    })
    await refresh()
    await loadPoints()
  })
const resetGift = () => {
  giftForm.value = newGift()
}
const editGift = (gift: Api.OfflineGift) => {
  giftForm.value = { ...newGift(), ...gift, image: gift.image || '', expectedStock: gift.stock }
}
const saveGift = () =>
  run(async () => {
    if (!giftForm.value.title.trim() || !giftForm.value.reason.trim())
      return message.warning('请填写礼品名称和原因')
    await Api.saveOfflineGift(giftForm.value)
    resetGift()
    await Promise.all([loadGifts(), loadManaged()])
    message.success('礼品已保存')
  })
const canSwitch = () => {
  if (busy.value || redeemPending.value || pointExpiryVisible.value || pointExpiryPending.value) {
    message.warning('请先重试原兑换并核对结果，再切换会员或离开页面')
    return false
  }
  return true
}
onBeforeRouteLeave(canSwitch)
const selectMember = async (memberId: number) => {
  if (!canSwitch()) return
  await run(async () => {
    const selected = await Api.getOperationMember(memberId)
    member.value = selected
    pointLogs.value = []
    redemptions.value = []
    pointsPage.value = redemptionsPage.value = giftsPage.value = 1
    selectedGift.value = undefined
    quantity.value = 1
    memberConfirmed.value = false
    const stored = JSON.parse(sessionStorage.getItem(storageKey()) || '{}')
    redeemPending.value = stored.redeemPending
    if (redeemPending.value) {
      selectedGift.value = redeemPending.value.productId
      quantity.value = redeemPending.value.quantity
      memberConfirmed.value = true
    }
    await router.replace({ query: { ...route.query, memberId } })
    tab.value = redeemPending.value ? 'redeem' : 'points'
    await Promise.all([loadPoints(), loadGifts(), loadRedemptions()])
  })
}
watch(tab, (value) => {
  void run(async () => {
    if (value === 'points' && member.value) await loadPoints()
    if (value === 'redeem' && member.value) await Promise.all([loadGifts(), loadRedemptions()])
    if (value === 'gifts') await loadManaged()
  })
})
onMounted(async () => {
  await run(loadManaged)
  const memberId = Number(route.query.memberId)
  if (Number.isSafeInteger(memberId) && memberId > 0) await selectMember(memberId)
})
</script>
<style scoped>
.points-search {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 280px)) auto;
  gap: 0 20px;
  align-items: end;
}

.gift-editor {
  padding: 24px;
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color-light);
  border-radius: 8px;
}

.gift-section-heading h3 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.gift-section-heading p {
  margin: 8px 0 24px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.gift-form {
  display: grid;
  grid-template-columns: 220px minmax(0, 680px);
  gap: 32px;
}

.gift-image {
  margin-bottom: 0;
}

.gift-image :deep(.el-upload__tip) {
  line-height: 1.8;
}

.gift-fields {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 24px;
}

.gift-field-wide {
  grid-column: 1 / -1;
}

.gift-fields :deep(.el-input-number) {
  width: 100%;
}

.gift-status {
  display: flex;
  gap: 12px;
  align-items: center;
  color: var(--el-text-color-regular);
}

.gift-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  padding-top: 4px;
}

.gift-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.gift-list-heading {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin: 28px 0 12px;
}

.gift-list-heading span {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.gift-thumbnail,
.gift-image-placeholder {
  display: flex;
  width: 48px;
  height: 48px;
  color: var(--el-text-color-placeholder);
  background: var(--el-fill-color-light);
  border-radius: 6px;
  align-items: center;
  justify-content: center;
}

@media (width <= 900px) {
  .gift-form {
    grid-template-columns: 180px minmax(0, 1fr);
    gap: 24px;
  }
}

@media (width <= 640px) {
  .points-search,
  .gift-form,
  .gift-fields {
    grid-template-columns: minmax(0, 1fr);
  }

  .gift-editor {
    padding: 16px;
  }

  .points-search-action :deep(.el-form-item__content) {
    margin-left: 0;
  }
}
</style>
