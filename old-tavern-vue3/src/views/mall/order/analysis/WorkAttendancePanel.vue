<template>
  <el-alert v-if="!ratesOnly" title="登记实际已完成的上下班时间，确认后计薪。修改已确认记录会退回待确认并留痕。无需员工打卡或定位。" type="info" :closable="false" />
  <el-button v-if="!enabled" class="mt-12px" :disabled="busy" type="warning" @click="enable">启用新版工资（从现在生效，不重算历史）</el-button>
  <fieldset v-else :disabled="busy" class="attendance-fields">
    <template v-if="!ratesOnly">
    <section ref="editor" class="attendance-editor">
    <header class="attendance-title"><div><h3>{{ draft.id ? '修改出勤' : '登记一段实际出勤' }}</h3><p>选择员工，填写实际上下班时间，保存后到下方确认。</p></div><el-tag v-if="draft.id" type="warning">修改后需重新确认</el-tag></header>
    <el-form label-position="top" class="attendance-form" @submit.prevent="save">
      <el-form-item label="员工" required><EmployeeSelect v-model="draft.employeeId" :disabled="!!draft.id || busy" /></el-form-item>
      <el-form-item label="实际上班" required><div class="attendance-time-fields"><el-date-picker v-model="startDate" type="date" value-format="YYYY-MM-DD" placeholder="上班日期" aria-label="实际上班日期" :disabled-date="futureDate" /><el-time-picker v-model="startClock" format="HH:mm" value-format="HH:mm:ss" placeholder="上班时间" aria-label="实际上班时间" /></div></el-form-item>
      <el-form-item label="实际下班" required><div class="attendance-time-fields"><el-date-picker v-model="endDate" type="date" value-format="YYYY-MM-DD" placeholder="下班日期（可跨天）" aria-label="实际下班日期" :disabled-date="futureDate" /><el-time-picker v-model="endClock" format="HH:mm" value-format="HH:mm:ss" placeholder="下班时间" aria-label="实际下班时间" /></div></el-form-item>
      <div class="attendance-preview"><strong>{{ durationText }}</strong><span>{{ rateText }}</span><span>跨天请选实际日期；营业日由系统按06:00划分。</span></div>
      <el-form-item :label="draft.id ? '修改原因' : '登记说明'" required class="attendance-wide"><el-input v-model="draft.reason" maxlength="500" placeholder="请填写实际出勤或调整原因" /></el-form-item>
      <el-alert v-if="error" :title="error" type="error" :closable="false" class="attendance-wide mb-16px" />
      <el-form-item class="attendance-wide"><el-button type="primary" :loading="busy" @click="save">{{ draft.id ? '保存修改' : '保存出勤' }}</el-button><el-button :disabled="busy" @click="clearDraft">{{ draft.id ? '取消修改' : '清空表单' }}</el-button></el-form-item>
    </el-form>
    </section>
    <el-alert v-if="feedback" :title="feedback" type="success" :closable="false" class="mt-12px" />
    <div class="attendance-toolbar"><h3>已登记出勤</h3><div><el-input v-model="keyword" clearable placeholder="搜索员工姓名" aria-label="搜索出勤员工" /><el-select v-model="statusFilter" aria-label="出勤状态"><el-option label="全部状态" value="all" /><el-option :label="`待确认（${records.filter(row => row.status === 0).length}）`" value="pending" /><el-option label="已确认" value="confirmed" /></el-select><el-button :disabled="busy" @click="load">刷新</el-button></div></div>
    <el-table :data="filteredRecords" v-loading="busy" row-key="id" empty-text="当前条件下暂无出勤记录">
      <el-table-column label="员工" width="120"><template #default="{ row }">{{ employeeName(row.employeeId) }}</template></el-table-column><el-table-column prop="startTime" :formatter="dateFormatter" label="实际上班" min-width="170" /><el-table-column prop="endTime" :formatter="dateFormatter" label="实际下班" min-width="170" />
      <el-table-column prop="hourlyRate" label="时薪（元）" width="130" /><el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'warning'">{{ row.status === 1 ? '已确认' : '待确认' }}</el-tag></template></el-table-column>
      <el-table-column prop="reason" label="原因" min-width="160" />
      <el-table-column label="操作" width="210" fixed="right"><template #default="{ row }"><el-button link :disabled="busy" @click="edit(row)">修改</el-button><el-button v-if="row.status === 0" link type="primary" :disabled="busy" @click="confirm(row)">确认出勤</el-button><el-button link :disabled="busy" @click="history(row)">记录</el-button></template></el-table-column>
    </el-table>
    </template>
    <el-collapse><el-collapse-item title="员工时薪设置" name="rates">
    <p class="settings-note">直接在员工右侧设置；每次调整保留历史，已登记出勤的时薪不会被覆盖。</p>
    <el-alert v-if="ratesOnly && error" :title="error" type="error" :closable="false" />
    <el-alert v-if="ratesOnly && feedback" :title="feedback" type="success" :closable="false" />
    <el-table :data="rateRows" v-loading="busy" row-key="employeeId" empty-text="暂无员工或时薪记录">
      <el-table-column label="员工" min-width="110"><template #default="{ row }">{{ employeeName(row.employeeId) }}</template></el-table-column>
      <el-table-column label="当前时薪（元/小时）" min-width="160"><template #default="{ row }">{{ !ratesLoaded ? '待刷新' : row.current ? Number(row.current.hourlyRate).toFixed(2) : '未设置' }}</template></el-table-column>
      <el-table-column label="待生效调整" min-width="220"><template #default="{ row }">{{ row.next ? `${Number(row.next.hourlyRate).toFixed(2)}元/小时 · ${displayRateTime(row.next.effectiveFrom)}` : '—' }}</template></el-table-column>
      <el-table-column label="操作" width="180" fixed="right"><template #default="{ row }"><el-button link type="primary" :disabled="busy || !ratesLoaded" @click="openRate(row.employeeId)">设置时薪</el-button><el-button link :disabled="busy || !ratesLoaded" @click="rateHistoryEmployee = row.employeeId; rateHistoryVisible = true">调整记录</el-button></template></el-table-column>
    </el-table>
    </el-collapse-item></el-collapse>

  </fieldset>
  <el-alert v-if="error && !enabled" :title="error" type="error" :closable="false" class="mt-12px" />
  <el-dialog v-model="rateVisible" :title="`${employeeName(rate.employeeId || 0)} · 设置时薪`" width="min(480px, 94vw)" :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy">
    <el-form label-position="top" @submit.prevent="saveRate">
      <el-form-item label="时薪（元/小时）" required><el-input-number v-model="rate.hourlyRate" :min="0.01" :precision="2" :disabled="busy" /></el-form-item>
      <el-form-item label="生效时间" required><el-date-picker v-model="rate.effectiveFrom" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" :disabled="busy" /></el-form-item>
    </el-form>
    <p class="settings-note">沿用最近一次标准预填，默认带出可用的最早生效时间，可按需修改。历史出勤仍按上班时保存的时薪结算。</p>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <template #footer><el-button :disabled="busy" @click="rateVisible = false">取消</el-button><el-button type="primary" :loading="busy" @click="saveRate">保存时薪</el-button></template>
  </el-dialog>
  <el-dialog v-model="rateHistoryVisible" :title="`${employeeName(rateHistoryEmployee || 0)} · 时薪调整记录`" width="min(650px, 94vw)">
    <el-table :data="rates.filter(row => row.employeeId === rateHistoryEmployee)"><el-table-column prop="hourlyRate" label="时薪（元/小时）" /><el-table-column prop="effectiveFrom" :formatter="dateFormatter" label="生效时间" min-width="180" /></el-table>
  </el-dialog>
  <el-dialog v-model="historyVisible" title="出勤修改记录" width="min(900px, 96vw)">
    <el-table :data="audits"><el-table-column label="操作人"><template #default="{ row }">{{ employeeName(row.operatorId) }}</template></el-table-column><el-table-column label="动作"><template #default="{ row }">{{ row.action === 'CONFIRM' ? '确认' : '登记/修改' }}</template></el-table-column><el-table-column prop="reason" label="原因" /><el-table-column label="修改前" min-width="240"><template #default="{ row }">{{ describe(row.beforeData) }}</template></el-table-column><el-table-column label="修改后" min-width="240"><template #default="{ row }">{{ describe(row.afterData) }}</template></el-table-column></el-table>
  </el-dialog>
</template>
<script setup lang="ts">
import * as Api from '@/api/mall/order/workPayroll'
import { dateFormatter, formatDate } from '@/utils/formatTime'
import EmployeeSelect from '@/views/mall/salary/EmployeeSelect.vue'
import type { ReportQuery } from '@/api/mall/order/reporting'

const props = defineProps<{ shopId: number; query: ReportQuery; enabled: boolean; effectiveFrom?: string; employees?: { id: number; nickname: string }[]; ratesOnly?: boolean }>()
const employeeName = (id: number) => props.employees?.find(row => row.id === id)?.nickname || `员工${id}`
const emit = defineEmits<{ updated: [] }>()
const message = useMessage()
const busy = ref(false), error = ref(''), feedback = ref(''), historyVisible = ref(false), confirming = ref(false)
const editor = ref<HTMLElement>(), keyword = ref(''), statusFilter = ref('all')
const rates = ref<Api.HourlyRate[]>([]), records = ref<Api.Attendance[]>([]), audits = ref<Api.AttendanceAudit[]>([])
const draft = reactive({ id: undefined as number | undefined, employeeId: undefined as number | undefined, expectedVersion: undefined as number | undefined, reason: '实际出勤登记' })
const times = ref<[string, string]>()
const startTime = computed({ get: () => times.value?.[0] || '', set: (value: string) => { times.value = [value || '', times.value?.[1] || ''] } })
const endTime = computed({ get: () => times.value?.[1] || '', set: (value: string) => { times.value = [times.value?.[0] || '', value || ''] } })
const timePart = (source: typeof startTime, part: 0 | 1) => computed({
  get: () => source.value.split(' ')[part] || '',
  set: (value: string) => {
    const parts = source.value.split(' ')
    parts[part] = value || ''
    source.value = `${parts[0] || ''} ${parts[1] || ''}`
  }
})
const startDate = timePart(startTime, 0), startClock = timePart(startTime, 1)
const endDate = timePart(endTime, 0), endClock = timePart(endTime, 1)
const completeTimes = computed(() => times.value?.every(value => /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/.test(value)))
const milliseconds = (value?: string | number) => value ? new Date(value).getTime() : NaN
const duration = computed(() => completeTimes.value ? (milliseconds(times.value?.[1]) - milliseconds(times.value?.[0])) / 3600000 : NaN)
const durationText = computed(() => !completeTimes.value ? '补全日期和时间后显示实际时长' : !Number.isFinite(duration.value) || duration.value <= 0 ? '下班时间须晚于上班时间' : `实际时长 ${duration.value.toFixed(2)} 小时`)
const applicableRate = computed(() => rates.value.filter(row => row.employeeId === draft.employeeId && milliseconds(row.effectiveFrom) <= milliseconds(times.value?.[0])).sort((a, b) => milliseconds(b.effectiveFrom) - milliseconds(a.effectiveFrom))[0])
const rateText = computed(() => !draft.employeeId || !times.value?.[0] ? '选好员工和上班时间后，自动匹配时薪。' : applicableRate.value ? `适用时薪 ¥${Number(applicableRate.value.hourlyRate).toFixed(2)} / 小时，以服务端保存结果为准` : '未找到有效时薪，请先在下方设置后刷新。')
const filteredRecords = computed(() => records.value.filter(row => (!keyword.value.trim() || employeeName(row.employeeId).includes(keyword.value.trim())) && (statusFilter.value === 'all' || row.status === (statusFilter.value === 'pending' ? 0 : 1))))
const futureDate = (value: Date) => value.getTime() > Date.now()
const rate = reactive({ employeeId: undefined as number | undefined, hourlyRate: undefined as number | undefined, effectiveFrom: props.effectiveFrom || '' })
const ratesLoaded = ref(false), rateVisible = ref(false), rateHistoryVisible = ref(false), rateHistoryEmployee = ref<number>()
const displayRateTime = (value: string) => formatDate(new Date(value))
const rateRows = computed(() => {
  const now = Date.now()
  return [...new Set([...(props.employees || []).map(row => row.id), ...rates.value.map(row => row.employeeId)])].map(employeeId => {
    const standards = rates.value.filter(row => row.employeeId === employeeId).sort((a, b) => milliseconds(a.effectiveFrom) - milliseconds(b.effectiveFrom))
    return { employeeId, current: standards.filter(row => milliseconds(row.effectiveFrom) <= now).pop(), next: standards.find(row => milliseconds(row.effectiveFrom) > now) }
  })
})
const openRate = (employeeId: number) => {
  if (busy.value || !ratesLoaded.value) return
  error.value = ''; feedback.value = ''
  const latest = rates.value.filter(row => row.employeeId === employeeId).sort((a, b) => milliseconds(b.effectiveFrom) - milliseconds(a.effectiveFrom))[0]
  Object.assign(rate, { employeeId, hourlyRate: latest ? Number(latest.hourlyRate) : undefined, effectiveFrom: formatDate(new Date(Math.max(Date.now(), milliseconds(props.effectiveFrom) || 0, latest ? milliseconds(latest.effectiveFrom) + 1000 : 0))) })
  rateVisible.value = true
}
let generation = 0, disposed = false
const clearDraft = () => { Object.assign(draft, { id: undefined, employeeId: undefined, expectedVersion: undefined, reason: '实际出勤登记' }); times.value = undefined }
const load = async () => {
  const request = ++generation
  rates.value = []; records.value = []; ratesLoaded.value = false; error.value = ''
  if (!props.enabled) { busy.value = false; return }
  busy.value = true
  try {
    const [a, b] = await Promise.all([Api.getRates(props.shopId), props.ratesOnly ? Promise.resolve([]) : Api.getAttendance({ ...props.query, shopId: props.shopId })])
    if (request !== generation || disposed) return
    rates.value = a; records.value = b; ratesLoaded.value = true
  } catch { if (request === generation && !disposed) error.value = '出勤或时薪读取失败，请刷新后再操作。' }
  finally { if (request === generation) busy.value = false }
}
const run = async (action: () => Promise<unknown>, successText: string, afterSave?: () => void) => {
  if (busy.value || disposed) return
  const request = generation
  busy.value = true; error.value = ''; feedback.value = ''
  try { await action(); if (disposed || request !== generation) return; afterSave?.(); feedback.value = successText; await load(); if (!disposed) emit('updated') }
  catch { if (!disposed && request === generation) error.value = '操作未完成，请核对时间、有效时薪、重叠出勤或记录版本后重试。' }
  finally { if (request === generation) busy.value = false }
}
const enable = async () => {
  if (busy.value) return
  const request = generation
  try { await message.confirm('启用后从当前时间生效，历史不自动重算。请在启用后配置员工时薪标准，再登记实际出勤。') } catch { return }
  if (disposed || request !== generation) return
  return run(() => Api.activate(props.shopId), '新版工资已启用，请先设置员工时薪。')
}
const saveRate = () => {
  if (!rate.employeeId || !rate.hourlyRate || !rate.effectiveFrom) return message.warning('请填写员工、时薪和生效时间')
  const latest = rates.value.filter(row => row.employeeId === rate.employeeId).sort((a, b) => milliseconds(b.effectiveFrom) - milliseconds(a.effectiveFrom))[0]
  if (latest && milliseconds(rate.effectiveFrom) <= milliseconds(latest.effectiveFrom)) return message.warning('生效时间必须晚于该员工已有标准，包括待生效调整')
  return run(() => Api.addRate({ ...rate, shopId: props.shopId, employeeId: rate.employeeId!, hourlyRate: rate.hourlyRate! }), '时薪已保存，不影响原有出勤快照。', () => { rateVisible.value = false })
}
const save = () => {
  const selectedTimes = times.value
  if (!draft.employeeId || selectedTimes?.length !== 2 || !draft.reason.trim()) return message.warning('请填写员工、实际起止时间及原因')
  if (!completeTimes.value) return message.warning('请完整选择上班、下班的日期和时间')
  if (!Number.isFinite(duration.value) || duration.value <= 0) return message.warning('下班时间必须晚于上班时间，跨天请选次日日期')
  if (milliseconds(selectedTimes[1]) > Date.now()) return message.warning('只能登记已完成的实际出勤，请核对下班时间')
  return run(() => Api.saveAttendance({ ...draft, shopId: props.shopId, employeeId: draft.employeeId!, startTime: selectedTimes[0], endTime: selectedTimes[1], reason: draft.reason.trim() }), '出勤已保存为待确认，请在下方核对并确认后计薪。', () => { clearDraft(); keyword.value = ''; statusFilter.value = 'pending' })
}
const edit = (row: Api.Attendance) => { feedback.value = ''; Object.assign(draft, { id: row.id, employeeId: row.employeeId, expectedVersion: row.version, reason: '' }); times.value = [formatDate(new Date(row.startTime)), formatDate(new Date(row.endTime))]; editor.value?.scrollIntoView({ behavior: 'smooth', block: 'start' }) }
const confirm = async (row: Api.Attendance) => {
  if (busy.value || confirming.value) return
  const request = generation
  confirming.value = true
  try {
    await message.confirm(`确认${employeeName(row.employeeId)}的实际出勤：${formatDate(new Date(row.startTime))} 至 ${formatDate(new Date(row.endTime))}？确认后计入工资。`)
    if (disposed || request !== generation) return
    return await run(() => Api.confirmAttendance(row.id!, { shopId: props.shopId, expectedVersion: row.version! }), '出勤已确认，将按有效时薪计薪。', () => { statusFilter.value = 'all' })
  } catch { return }
  finally { confirming.value = false }
}
const history = async (row: Api.Attendance) => {
  if (busy.value) return
  const request = generation
  busy.value = true; audits.value = []
  try { const data = await Api.getHistory(row.id!, props.shopId); if (request !== generation || disposed) return; audits.value = data; historyVisible.value = true }
  catch { if (!disposed && request === generation) error.value = '修改记录读取失败，请重试。' }
  finally { if (request === generation) busy.value = false }
}
const describe = (value?: string) => {
  if (!value) return '新建'
  try { const row = JSON.parse(value); return `${formatDate(new Date(row.startTime))} 至 ${formatDate(new Date(row.endTime))}；时薪${row.hourlyRate}元；${row.status === 1 ? '已确认' : '待确认'}` } catch { return '记录需核对' }
}
watch(() => JSON.stringify([props.shopId, props.query, props.enabled]), () => { clearDraft(); historyVisible.value = false; rateVisible.value = false; rateHistoryVisible.value = false; rate.effectiveFrom = props.effectiveFrom || ''; busy.value = false; load() }, { immediate: true })
onBeforeUnmount(() => { disposed = true; generation++ })
</script>
<style scoped>
.attendance-fields { border: 0; padding: 0; margin: 0; min-width: 0; }
.settings-note { color: var(--el-text-color-secondary); font-size: 13px; line-height: 1.8; }
.attendance-editor { padding: 20px; margin-top: 16px; border: 1px solid var(--el-border-color-light); border-radius: 8px; scroll-margin-top: 16px; }
.attendance-title, .attendance-toolbar, .attendance-toolbar > div { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.attendance-title h3, .attendance-toolbar h3 { margin: 0; }
.attendance-title p, .attendance-preview { color: var(--el-text-color-secondary); font-size: 13px; line-height: 1.7; }
.attendance-form { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 20px; margin-top: 16px; }
.attendance-form :deep(.el-select), .attendance-form :deep(.el-date-editor) { width: 100%; }
.attendance-time-fields { display: grid; grid-template-columns: minmax(0, 1.25fr) minmax(0, 1fr); gap: 8px; width: 100%; }
.attendance-wide { grid-column: 1 / -1; }
.attendance-preview { display: flex; flex-direction: column; justify-content: center; padding-bottom: 18px; }
.attendance-preview strong { color: var(--el-text-color-primary); }
.attendance-toolbar { margin: 24px 0 16px; }
.attendance-toolbar .el-input { width: 180px; }
.attendance-toolbar .el-select { width: 150px; }
@media (max-width: 600px) { .attendance-form { grid-template-columns: 1fr; } .attendance-editor { padding: 14px; } .attendance-toolbar > div { width: 100%; } .attendance-toolbar .el-input { flex: 1; min-width: 140px; } }
</style>
