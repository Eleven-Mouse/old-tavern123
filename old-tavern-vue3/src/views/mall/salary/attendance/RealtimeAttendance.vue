<template>
  <section class="shift-page">
    <template v-if="enabled">
      <div class="shift-heading"><h3>员工列表 <small>（在岗{{ loaded ? active.length : '—' }}人）</small></h3><el-button :disabled="busy" @click="load">刷新</el-button></div>
      <p class="shift-note">直接在员工右侧记录上下班，系统自动保存当前时间。</p>
      <el-alert v-if="error" :title="error" type="error" :closable="false" class="mt-16px" />
      <el-alert v-if="feedback" :title="feedback" type="success" :closable="false" class="mt-16px" />
      <p class="shift-note">跨午夜仍保留在岗记录。若员工已提前离店但漏记下班，请先核对，勿把现在的时间当作实际下班时间。</p>
      <el-table :data="employeeRows" class="shift-table" v-loading="busy" row-key="employeeId" empty-text="暂无员工，请检查员工名录">
        <el-table-column prop="employeeId" label="用户编号" width="100" />
        <el-table-column prop="employeeName" label="员工" min-width="110" />
        <el-table-column label="当前状态" width="110"><template #default="{ row }"><el-tag :type="!loaded ? 'warning' : row.shift ? 'success' : 'info'">{{ !loaded ? '状态未知' : row.shift ? '在岗' : '未在岗' }}</el-tag></template></el-table-column>
        <el-table-column label="本次上班时间" min-width="170"><template #default="{ row }">{{ row.shift?.startTime || '—' }}</template></el-table-column>
        <el-table-column label="上班时薪（元）" min-width="130"><template #default="{ row }">{{ row.shift?.hourlyRate ?? '—' }}</template></el-table-column>
        <el-table-column label="操作" width="140" fixed="right"><template #default="{ row }"><el-button v-if="row.shift" type="primary" :disabled="busy || confirming || !loaded" @click="finish(row.shift)">记录下班</el-button><el-button v-else type="primary" :disabled="busy || confirming || !loaded" @click="start(row.employeeId)">记录上班</el-button></template></el-table-column>
      </el-table>
      <div class="shift-heading"><h3>已结束的出勤</h3></div>
      <slot name="filters"></slot>
      <el-table :data="records" v-loading="busy" empty-text="所选营业日内暂无已结束的出勤">
        <el-table-column label="员工" min-width="100"><template #default="{ row }">{{ employeeName(row.employeeId) }}</template></el-table-column>
        <el-table-column prop="startTime" label="上班时间" min-width="170" :formatter="dateFormatter" />
        <el-table-column prop="endTime" label="下班时间" min-width="170" :formatter="dateFormatter" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'warning'">{{ row.status === 1 ? '已确认' : '待确认' }}</el-tag></template></el-table-column>
        <el-table-column label="操作" width="180" fixed="right"><template #default="{ row }"><el-button v-if="row.status === 0" link type="primary" :disabled="busy || confirming" @click="confirm(row)">确认出勤</el-button><el-button link :disabled="busy" @click="history(row)">查看记录</el-button></template></el-table-column>
      </el-table>
    </template>
    <WorkAttendancePanel :shop-id="shopId" :query="query" :enabled="enabled" :effective-from="effectiveFrom" :employees="employees" rates-only @updated="settingsUpdated" />
    <el-dialog v-model="historyVisible" title="出勤操作记录" width="min(900px, 96vw)">
      <el-table :data="audits"><el-table-column label="操作人" min-width="100"><template #default="{ row }">{{ employeeName(row.operatorId) }}</template></el-table-column><el-table-column label="动作" min-width="130"><template #default="{ row }">{{ row.action === 'CONFIRM' ? '确认出勤' : row.action === 'SHIFT_COMPLETED' ? '实时班次结束' : '登记 / 修改' }}</template></el-table-column><el-table-column prop="reason" label="说明" min-width="160" /><el-table-column label="出勤内容" min-width="300"><template #default="{ row }">{{ describe(row.afterData) }}</template></el-table-column></el-table>
    </el-dialog>
  </section>
</template>
<script setup lang="ts">
import * as ShiftApi from '@/api/mall/order/workShift'
import * as WorkApi from '@/api/mall/order/workPayroll'
import type { ReportQuery } from '@/api/mall/order/reporting'
import { useUserStore } from '@/store/modules/user'
import { dateFormatter, formatDate } from '@/utils/formatTime'
import WorkAttendancePanel from '@/views/mall/order/analysis/WorkAttendancePanel.vue'

const props = defineProps<{ shopId: number; query: ReportQuery; enabled: boolean; effectiveFrom?: string; employees: { id: number; nickname: string }[] }>()
const emit = defineEmits<{ updated: [] }>()
const user = useUserStore(), message = useMessage()
const active = ref<ShiftApi.WorkShift[]>([]), records = ref<WorkApi.Attendance[]>([])
const busy = ref(false), loaded = ref(false), confirming = ref(false), error = ref(''), feedback = ref('')
const historyVisible = ref(false), audits = ref<WorkApi.AttendanceAudit[]>([])
const employeeName = (id: number) => props.employees.find(row => row.id === id)?.nickname || `员工${id}`
const employeeRows = computed(() => {
  const shifts = new Map(active.value.map(row => [row.employeeId, row]))
  return [...new Set([...props.employees.map(row => row.id), ...shifts.keys()])].map(id => ({
    employeeId: id, employeeName: employeeName(id), shift: shifts.get(id)
  }))
})
let generation = 0, disposed = false
const load = async () => {
  const request = ++generation
  active.value = []; records.value = []; loaded.value = false; error.value = ''; historyVisible.value = false
  if (!props.enabled) { busy.value = false; return }
  busy.value = true
  try {
    const [shifts, completed] = await Promise.all([ShiftApi.active(), WorkApi.getAttendance({ ...props.query, shopId: props.shopId })])
    if (disposed || request !== generation) return
    active.value = shifts; records.value = completed; loaded.value = true
  } catch { if (!disposed && request === generation) error.value = '出勤读取失败，请刷新重试。未能读取在岗状态时暂停登记。' }
  finally { if (request === generation) busy.value = false }
}
const execute = async (action: () => Promise<string>) => {
  if (busy.value || disposed) return
  const request = generation
  busy.value = true; error.value = ''; feedback.value = ''
  try {
    const result = await action()
    if (disposed || request !== generation) return
    feedback.value = result; await load(); if (!disposed) emit('updated')
  } catch { if (!disposed && request === generation) error.value = '登记未完成或结果待核对，请先刷新；重试上班登记会沿用原编号，不重复创建班次。' }
  finally { if (request === generation) busy.value = false }
}
const start = (employee: number) => {
  if (!employee || !loaded.value || active.value.some(row => row.employeeId === employee) || busy.value || confirming.value) return
  const shop = props.shopId
  return execute(async () => {
    const key = `work-shift-start:${user.getUser.id}:${shop}:${employee}`
    let requestId = localStorage.getItem(key)
    if (!requestId) { requestId = crypto.randomUUID(); localStorage.setItem(key, requestId) }
    const result = await ShiftApi.start({ employeeId: employee, requestId })
    localStorage.removeItem(key)
    return result.attendanceId ? '原上班登记已经完成且已下班，本次未重复创建班次。' : `已记录${employeeName(employee)}上班，时间：${result.startTime}。`
  })
}
const finish = async (row: ShiftApi.WorkShift) => {
  if (busy.value || confirming.value || !loaded.value) return
  const request = generation
  confirming.value = true
  try {
    await message.confirm(`确认${employeeName(row.employeeId)}现在下班？系统将按服务端当前时间结束班次，不能指定历史时间。`)
    if (disposed || request !== generation) return
    await execute(async () => { const result = await ShiftApi.finish(row.id, row.version); return `已记录下班，时间：${result.endTime}。请核对并确认出勤后计薪。` })
  } catch { return }
  finally { confirming.value = false }
}
const confirm = async (row: WorkApi.Attendance) => {
  if (busy.value || confirming.value) return
  const request = generation
  confirming.value = true
  try {
    await message.confirm(`确认${employeeName(row.employeeId)}的出勤：${row.startTime} 至 ${row.endTime}？确认后计薪。`)
    if (disposed || request !== generation) return
    await execute(async () => { await WorkApi.confirmAttendance(row.id!, { shopId: props.shopId, expectedVersion: row.version! }); return '出勤已确认。' })
  } catch { return }
  finally { confirming.value = false }
}
const history = async (row: WorkApi.Attendance) => {
  if (busy.value) return
  const request = generation
  busy.value = true; audits.value = []
  try { const data = await WorkApi.getHistory(row.id!, props.shopId); if (!disposed && request === generation) { audits.value = data; historyVisible.value = true } }
  catch { if (!disposed && request === generation) error.value = '出勤操作记录读取失败，请重试。' }
  finally { if (request === generation) busy.value = false }
}
const describe = (value: string) => {
  try { const row = JSON.parse(value); return `${formatDate(new Date(row.startTime))} 至 ${formatDate(new Date(row.endTime))}，时薪${row.hourlyRate}元` } catch { return '记录需核对' }
}
const settingsUpdated = () => { load(); emit('updated') }
watch(() => JSON.stringify([props.shopId, props.query, props.enabled]), load, { immediate: true })
onBeforeUnmount(() => { disposed = true; generation++ })
</script>
<style scoped>
.shift-heading h3 { margin: 0; }
.shift-note { color: var(--el-text-color-secondary); font-size: 13px; line-height: 1.8; }
.shift-heading { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.shift-heading { justify-content: space-between; margin: 24px 0 12px; }
.shift-heading small { font-weight: normal; color: var(--el-text-color-secondary); }
</style>
