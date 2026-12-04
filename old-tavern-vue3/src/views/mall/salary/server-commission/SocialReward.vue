<template>
  <ContentWrap class="salary-workspace">
    <header class="salary-heading"><h2>社媒奖励</h2><p>员工上传截图，管理员审核通过后自动计奖。</p></header>
    <div class="salary-toolbar"><span>每人每活动每营业日最多奖励一次，不自动转账。</span><el-button v-if="canManage" :disabled="loading || changed || !!error" @click="settingsVisible = true">活动设置</el-button></div>
    <el-form inline class="salary-filters" @submit.prevent="load">
      <template v-if="canQuery">
        <el-form-item label="提交营业日"><el-date-picker v-model="form.dates" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始营业日" end-placeholder="结束营业日" /></el-form-item>
        <el-form-item label="员工"><EmployeeSelect v-model="form.employeeId" /></el-form-item>
        <el-form-item label="活动"><el-select v-model="form.activityId" clearable placeholder="全部活动"><el-option v-for="activity in activityOptions" :key="activity.id" :label="activity.title" :value="activity.id" /></el-select></el-form-item>
        <el-form-item label="状态"><el-select v-model="form.status" clearable placeholder="全部" style="width: 130px"><el-option v-for="(label, index) in statuses" :key="index" :label="label" :value="index" /></el-select></el-form-item>
      </template>
      <el-form-item><el-button type="primary" :loading="loading" @click="load">查询</el-button><el-button :disabled="loading" @click="reset">重置筛选</el-button></el-form-item>
    </el-form>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-alert v-else-if="changed" title="条件已修改，请重新查询后审核或导出。" type="warning" :closable="false" />
    <el-alert v-if="loading" title="正在读取活动与奖励，请稍候…" type="info" :closable="false" />
    <el-dialog v-if="canManage" v-model="settingsVisible" title="活动设置" width="min(900px, 94vw)">
      <div class="salary-toolbar"><h3>活动配置</h3><el-button :disabled="!applied || changed || loading || !!error" @click="editActivity()">新增活动</el-button></div>
      <el-table :data="activities" v-loading="loading" border empty-text="暂无活动配置">
        <el-table-column prop="title" label="活动" min-width="160" />
        <el-table-column label="每次奖励（元）" align="right" width="140"><template #default="{ row }">{{ money(row.rewardAmount) }}</template></el-table-column><el-table-column prop="startDate" label="起始营业日" width="130" /><el-table-column prop="endDate" label="结束营业日" width="130" />
        <el-table-column label="状态" width="90"><template #default="{ row }">{{ row.enabled ? '开放' : '停用' }}</template></el-table-column>
        <el-table-column label="操作" width="90"><template #default="{ row }"><el-button link :disabled="loading || changed" @click="editActivity(row)">编辑</el-button></template></el-table-column>
      </el-table>
    </el-dialog>
    <template v-if="canQuery">
      <div class="salary-toolbar"><el-radio-group v-model="view" @change="changeView"><el-radio-button label="summary">已通过奖励汇总</el-radio-button><el-radio-button label="detail">截图审核</el-radio-button></el-radio-group><el-button v-if="canExport" :loading="exporting" :disabled="!applied || changed || loading || !!error" @click="exportCurrent">导出当前{{ view === 'summary' ? '汇总' : '明细' }}全部记录</el-button></div>
      <p>按提交营业日统计，06:00切分；汇总仅覆盖当前筛选。待审核、驳回不计奖，金额沿用提交快照。</p>
      <el-table v-if="view === 'summary'" :data="data?.employees || []" v-loading="loading" empty-text="当前条件下暂无奖励记录" border>
        <el-table-column label="员工"><template #default="{ row }">{{ employeeName(row.employeeId) }}</template></el-table-column><el-table-column prop="pendingCount" label="待审核" /><el-table-column prop="approvedCount" label="已通过" /><el-table-column prop="rejectedCount" label="已驳回" />
        <el-table-column label="已通过奖励（元）" align="right"><template #default="{ row }">{{ money(row.rewardAmount) }}</template></el-table-column>
      </el-table>
      <el-table v-else :data="data?.lines || []" v-loading="loading" empty-text="当前条件下暂无提交记录" border>
        <el-table-column label="员工" min-width="120"><template #default="{ row }">{{ employeeName(row.employeeId) }}</template></el-table-column><el-table-column prop="activityTitle" label="提交时活动" min-width="160" /><el-table-column prop="businessDate" label="提交营业日" width="130" />
        <el-table-column label="奖励金额（元）" align="right" width="135"><template #default="{ row }">{{ money(row.rewardAmount) }}</template></el-table-column><el-table-column label="状态" width="95"><template #default="{ row }">{{ statuses[row.status] }}</template></el-table-column>
        <el-table-column prop="reviewReason" label="审核说明" min-width="150" /><el-table-column label="操作" width="160"><template #default="{ row }"><el-button link :disabled="loading || changed" @click="openDetail(row.id)">查看截图 / 审核</el-button></template></el-table-column>
      </el-table>
    </template>
  </ContentWrap>
  <el-dialog v-model="activityVisible" title="活动配置（日期为营业日）" width="min(640px, 94vw)" :close-on-click-modal="false">
    <el-form label-position="top">
      <el-form-item label="活动名称"><el-input v-model="editing.title" maxlength="100" /></el-form-item>
      <el-form-item label="参与要求"><el-input v-model="editing.requirements" type="textarea" maxlength="1000" show-word-limit /></el-form-item>
      <el-form-item label="单次奖励（元）"><el-input-number v-model="editing.rewardAmount" :min="0.01" :max="999999.99" :precision="2" /></el-form-item>
      <el-form-item label="起止营业日"><el-date-picker v-model="activityDates" type="daterange" value-format="YYYY-MM-DD" /></el-form-item>
      <el-form-item label="开放活动"><el-switch v-model="editing.enabled" /></el-form-item>
    </el-form>
    <p>修改不影响历史提交的金额和要求；停用后不能新提交，原提交仍可审核。</p>
    <template #footer><el-button :disabled="saving" @click="activityVisible = false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存</el-button></template>
  </el-dialog>
  <el-dialog v-model="detailVisible" title="提交证据与人工审核" width="min(720px, 94vw)" :close-on-click-modal="false">
    <div v-if="detail">
      <p>{{ employeeName(detail.submission.employeeId) }} · {{ detail.submission.activityTitle }} · {{ detail.submission.businessDate }}</p>
      <p>提交时要求：{{ detail.submission.requirements }}</p><p>奖励快照：¥ {{ Number(detail.submission.rewardAmount).toFixed(2) }} · {{ statuses[detail.submission.status] }}</p>
      <p>员工说明：{{ detail.submission.note || '无' }}</p>
      <el-image v-if="detail.fileUrl" class="evidence" :src="detail.fileUrl" :preview-src-list="[detail.fileUrl]" fit="contain" /><el-alert v-else title="截图不可用，请勿直接通过" type="warning" />
      <p v-if="detail.submission.reviewerId">审核人 {{ detail.submission.reviewerId }} · {{ detail.submission.reviewTime }} · {{ detail.submission.reviewReason }}</p>
      <template v-if="canReview && detail.submission.status === 0">
        <el-input v-model="reason" type="textarea" maxlength="500" placeholder="审核说明；驳回时必填" />
        <p>请核对截图真实性和重复参与情况。不能审核自己的提交。</p>
        <el-button :loading="reviewing" @click="decide(false)">驳回</el-button><el-button type="primary" :disabled="!detail.fileUrl || reviewing" @click="decide(true)">审核通过</el-button>
      </template>
    </div>
  </el-dialog>
</template>
<script setup lang="ts">
import * as Api from '@/api/mall/order/socialReward'
import EmployeeSelect from '../EmployeeSelect.vue'
import { getSimpleUserList, type UserVO } from '@/api/system/user'
import { resolveReportShop } from '../reportShop'
import '../salary-workspace.scss'
import { useUserStore } from '@/store/modules/user'
import download from '@/utils/download'
const user = useUserStore(), message = useMessage()
const has = (p: string) => user.getPermissions.includes('*:*:*') || user.getPermissions.includes(p)
const canQuery = has('social:reward:query'), canManage = has('social:reward:activity'), canReview = has('social:reward:review'), canExport = canQuery && has('social:reward:export')
const statuses = ['待审核', '已通过', '已驳回']
const money = (value: number | null | undefined) => value == null ? '待核对' : Number(value).toFixed(2)
const form = reactive({ shopId: undefined as number | undefined, employeeId: undefined as number | undefined, activityId: undefined as number | undefined, status: 0 as number | undefined, dates: undefined as [string, string] | undefined })
const activities = ref<Api.Activity[]>([]), data = ref<Api.Report>(), applied = ref<Api.Query>()
const loading = ref(false), exporting = ref(false), error = ref(''), view = ref<'summary' | 'detail'>('detail')
const settingsVisible = ref(false), employees = ref<UserVO[]>([])
const employeeName = (id: number) => employees.value.find(row => row.id === id)?.nickname || `员工${id}`
const activityOptions = computed(() => [...new Map([...activities.value.map(row => ({ id: row.id!, title: row.title })), ...(data.value?.lines || []).map(row => ({ id: row.activityId, title: row.activityTitle }))].map(row => [row.id, row])).values()])
const changeView = () => { form.status = view.value === 'summary' ? 1 : 0; return load() }
const query = (): Api.Query => ({ shopId: form.shopId || undefined, employeeId: form.employeeId || undefined, activityId: form.activityId || undefined, status: form.status, startDate: form.dates?.[0], endDate: form.dates?.[1] })
const changed = computed(() => JSON.stringify(query()) !== JSON.stringify(applied.value))
let generation = 0, detailGeneration = 0, disposed = false
const load = async () => {
  const run = ++generation; detailGeneration++; detailVisible.value = false; detail.value = undefined
  loading.value = true; error.value = ''; data.value = undefined; applied.value = undefined; activities.value = []
  try {
    if (!form.shopId) {
      const scope = await resolveReportShop()
      if (disposed || run !== generation) return
      if (scope.error) { error.value = scope.error; return }
      form.shopId = scope.shopId
    }
    const selected = query()
    const [list, report] = await Promise.all([canManage ? Api.getActivities(selected.shopId) : Promise.resolve([]), canQuery ? Api.getReport(selected) : Promise.resolve(undefined)])
    if (disposed || run !== generation) return
    activities.value = list; data.value = report; applied.value = selected
  } catch { if (!disposed && run === generation) error.value = '社媒活动或奖励读取失败，请核对门店、日期与权限后重试。' }
  finally { if (run === generation) loading.value = false }
}
const reset = () => { Object.assign(form, { employeeId: undefined, activityId: undefined, status: view.value === 'summary' ? 1 : 0, dates: undefined }); return load() }
const activityVisible = ref(false), saving = ref(false), activityDates = ref<[string, string]>()
const empty = (): Api.Activity => ({ title: '', requirements: '', rewardAmount: 1, startDate: '', endDate: '', enabled: false })
const editing = ref<Api.Activity>(empty())
const editActivity = (row?: Api.Activity) => {
  if (!applied.value || changed.value || loading.value || !canManage) return
  editing.value = row ? { ...row } : { ...empty(), shopId: applied.value?.shopId }
  activityDates.value = row ? [row.startDate, row.endDate] : undefined; activityVisible.value = true
}
const save = async () => {
  if (saving.value) return
  if (!editing.value.title.trim() || !editing.value.requirements.trim() || activityDates.value?.length !== 2 || !editing.value.rewardAmount) return message.error('请完整填写活动要求、金额及日期')
  const selected = { ...editing.value, shopId: editing.value.shopId || applied.value?.shopId, startDate: activityDates.value[0], endDate: activityDates.value[1], expectedVersion: editing.value.version }
  saving.value = true
  try { await Api.saveActivity(selected); if (!disposed) { activityVisible.value = false; await load() } }
  catch { if (!disposed) message.error('保存失败，请核对日期、门店或刷新活动版本后重试') }
  finally { saving.value = false }
}
const detailVisible = ref(false), detail = ref<Awaited<ReturnType<typeof Api.getDetail>>>(), reason = ref(''), reviewing = ref(false)
const openDetail = async (id: number) => {
  if (!applied.value || changed.value || loading.value) return
  const run = ++detailGeneration, selected = { ...applied.value }; detail.value = undefined; reason.value = ''
  try { const result = await Api.getDetail(id, selected.shopId); if (!disposed && run === detailGeneration && !changed.value) { detail.value = result; detailVisible.value = true } }
  catch { if (!disposed && run === detailGeneration) message.error('读取截图失败，请重试') }
}
const decide = async (approved: boolean) => {
  if (!detail.value || reviewing.value || !canReview || changed.value) return
  if (!approved && !reason.value.trim()) return message.error('驳回请填写原因')
  const selected = { id: detail.value.submission.id, shopId: applied.value?.shopId, reason: reason.value, approved }
  try { await message.confirm(approved ? '确认截图符合提交时的活动要求，并按快照金额计奖？' : '确认驳回？员工可重新提交。') } catch { return }
  if (disposed || changed.value || detail.value?.submission.id !== selected.id || reviewing.value) return
  reviewing.value = true
  try { await Api.review(selected.id, selected); if (!disposed) { detailVisible.value = false; await load() } }
  catch { if (!disposed) message.error('审核失败，请核对是否本人提交或记录已被审核，并刷新后重试') }
  finally { reviewing.value = false }
}
const exportCurrent = async () => {
  if (!applied.value || changed.value || loading.value || exporting.value || !canExport) return
  const selected = { ...applied.value, view: view.value }; exporting.value = true
  try { const file = await Api.exportReport(selected); if (!disposed) download.excel(file, `社媒奖励${selected.view === 'summary' ? '汇总' : '明细'}.xlsx`) }
  catch { if (!disposed) message.error('导出失败，请重试') } finally { exporting.value = false }
}
onMounted(() => { if (canQuery || canManage) { load(); getSimpleUserList().then(rows => { employees.value = rows }).catch(() => { message.error('员工姓名读取失败，暂显示员工编号') }) } })
onBeforeUnmount(() => { disposed = true; generation++; detailGeneration++ })
</script>
<style scoped>
.evidence { width: 100%; height: 360px; margin-bottom: 16px; }
p { line-height: 1.7; overflow-wrap: anywhere; }
</style>
