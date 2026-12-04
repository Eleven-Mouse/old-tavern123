<template>
  <ContentWrap>
    <h2>出勤与时薪</h2>
    <p class="attendance-note">上班时记一次，下班时再记一次。时间由系统自动保存，零出杯也正常计工时工资。</p>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <template v-if="shopId">
      <RealtimeAttendance :employees="employees" :key="policy?.effectiveFrom || 'inactive'" :shop-id="shopId" :query="query" :enabled="!!policy" :effective-from="policy?.effectiveFrom" @updated="load">
        <template #filters><el-form inline><el-form-item label="历史记录营业日"><el-date-picker v-model="dates" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始营业日" end-placeholder="结束营业日" /></el-form-item></el-form></template>
      </RealtimeAttendance>
      <template v-if="policy">
        <el-collapse><el-collapse-item title="员工计薪项目设置" name="profiles">
        <p class="attendance-note">直接在员工右侧设置，不按账号角色自动分配。调整保留历史，不覆盖已确认工资。</p>
        <el-alert v-if="profileFeedback" :title="profileFeedback" type="success" :closable="false" />
        <el-table :data="profileRows" row-key="employeeId" empty-text="暂无员工或计薪项目记录">
          <el-table-column label="员工" min-width="110"><template #default="{ row }">{{ employeeName(row.employeeId) }}</template></el-table-column>
          <el-table-column label="当前计薪项目" min-width="180"><template #default="{ row }">{{ profilesLoaded ? profileLabel(row.current) : '待刷新' }}</template></el-table-column>
          <el-table-column label="待生效调整" min-width="220"><template #default="{ row }">{{ row.next ? `${profileLabel(row.next)} · ${row.next.effectiveFrom}` : '—' }}</template></el-table-column>
          <el-table-column label="操作" width="180" fixed="right"><template #default="{ row }"><el-button link type="primary" :disabled="busy || !profilesLoaded" @click="openProfile(row.employeeId)">设置项目</el-button><el-button link :disabled="busy || !profilesLoaded" @click="profileHistoryEmployee = row.employeeId; profileHistoryVisible = true">调整记录</el-button></template></el-table-column>
        </el-table>
        </el-collapse-item></el-collapse>
      </template>
    </template>
    <el-dialog v-model="profileVisible" :title="`${employeeName(draft.employeeId || 0)} · 设置计薪项目`" width="min(500px, 94vw)" :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy">
      <el-form label-position="top" @submit.prevent="saveProfile">
        <el-form-item label="计薪项目" required><el-radio-group v-model="profilePreset" :disabled="busy" class="profile-options"><el-radio label="hourly">工时工资</el-radio><el-radio label="bartender">工时工资 ＋ 主调阶梯奖金</el-radio><el-radio label="reward">仅社媒奖励（不计工时工资）</el-radio></el-radio-group></el-form-item>
        <el-form-item label="生效营业日" required><el-date-picker v-model="draft.effectiveFrom" value-format="YYYY-MM-DD" :disabled="busy" /></el-form-item>
        <el-form-item label="调整说明" required><el-input v-model="draft.reason" type="textarea" :rows="2" maxlength="500" placeholder="例如：担任主调，增加阶梯奖金" :disabled="busy" /></el-form-item>
      </el-form>
      <p class="attendance-note">沿用最近一次标准预填；已有同日或更晚标准时，默认带出其后第一个营业日。已确认工资期间不能回刷配置，需选择之后允许调整的营业日。</p>
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <template #footer><el-button :disabled="busy" @click="profileVisible = false">取消</el-button><el-button type="primary" :loading="busy" @click="saveProfile">保存项目</el-button></template>
    </el-dialog>
    <el-dialog v-model="profileHistoryVisible" :title="`${employeeName(profileHistoryEmployee || 0)} · 计薪项目调整记录`" width="min(760px, 94vw)">
      <el-table :data="profiles.filter(row => row.employeeId === profileHistoryEmployee)"><el-table-column prop="effectiveFrom" label="生效营业日" min-width="130" /><el-table-column label="计薪项目" min-width="200"><template #default="{ row }">{{ profileLabel(row) }}</template></el-table-column><el-table-column prop="reason" label="调整说明" min-width="200" /></el-table>
    </el-dialog>
  </ContentWrap>
</template>
<script setup lang="ts">
import request from '@/config/axios'
import { getSimpleUserList, type UserVO } from '@/api/system/user'
import RealtimeAttendance from './RealtimeAttendance.vue'
import { formatDate } from '@/utils/formatTime'
import * as Api from '@/api/mall/order/payrollStatements'
const employees = ref<UserVO[]>([])
const shopId = ref<number>(), policy = ref<{ effectiveFrom: string } | null>(), error = ref(''), busy = ref(false)
const today = new Date()
if (today.getHours() < 6) today.setDate(today.getDate() - 1)
const businessDate = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-${String(today.getDate()).padStart(2, '0')}`
const dates = ref<[string, string] | undefined>([businessDate, businessDate]), profiles = ref<Api.Profile[]>([])
const query = computed(() => ({ shopId: shopId.value, startDate: dates.value?.[0], endDate: dates.value?.[1], period: 'month' as const }))
const draft = reactive({ employeeId: undefined as number | undefined, effectiveFrom: '', hourlyPay: true, cupBonus: false, reason: '' })
const profilesLoaded = ref(false), profileVisible = ref(false), profileFeedback = ref(''), profileHistoryVisible = ref(false), profileHistoryEmployee = ref<number>()
const employeeName = (id: number) => employees.value.find(row => row.id === id)?.nickname || `员工${id}`
const currentBusinessDate = () => { const now = new Date(); if (now.getHours() < 6) now.setDate(now.getDate() - 1); return formatDate(now, 'YYYY-MM-DD') }
const profileLabel = (row?: Api.Profile) => !row ? '未设置' : row.hourlyPay ? row.cupBonus ? '工时工资 ＋ 主调阶梯奖金' : '工时工资' : '仅社媒奖励'
const profilePreset = computed({ get: () => draft.hourlyPay ? draft.cupBonus ? 'bartender' : 'hourly' : 'reward', set: (value: string) => { draft.hourlyPay = value !== 'reward'; draft.cupBonus = value === 'bartender' } })
const profileRows = computed(() => {
  const day = currentBusinessDate()
  return [...new Set([...employees.value.map(row => row.id), ...profiles.value.map(row => row.employeeId)])].map(employeeId => {
    const standards = profiles.value.filter(row => row.employeeId === employeeId).sort((a, b) => a.effectiveFrom.localeCompare(b.effectiveFrom))
    return { employeeId, current: standards.filter(row => row.effectiveFrom <= day).pop(), next: standards.find(row => row.effectiveFrom > day) }
  })
})
const openProfile = (employeeId: number) => {
  if (busy.value || !profilesLoaded.value) return
  error.value = ''; profileFeedback.value = ''
  const row = profileRows.value.find(row => row.employeeId === employeeId)
  const standards = profiles.value.filter(row => row.employeeId === employeeId).sort((a, b) => b.effectiveFrom.localeCompare(a.effectiveFrom))
  let effectiveFrom = currentBusinessDate()
  if (standards[0]?.effectiveFrom >= effectiveFrom) {
    const next = new Date(`${standards[0].effectiveFrom}T12:00:00`); next.setDate(next.getDate() + 1); effectiveFrom = formatDate(next, 'YYYY-MM-DD')
  }
  const standard = standards[0] || row?.current
  Object.assign(draft, { employeeId, effectiveFrom, hourlyPay: standard?.hourlyPay ?? true, cupBonus: standard?.cupBonus ?? false, reason: '' })
  profileVisible.value = true
}
const load = async () => {
  error.value = ''; profilesLoaded.value = false; profiles.value = []
  try {
    const config = await request.get<{ shopId: number; policy: { effectiveFrom: string } | null }>({ url: '/order/payroll-statements/policy' })
    shopId.value = config.shopId; policy.value = config.policy
    if (policy.value) { profiles.value = await Api.profiles(); profilesLoaded.value = true }
  } catch { error.value = '读取出勤配置失败，请检查权限后刷新' }
}
const saveProfile = async () => {
  if (busy.value) return
  if (!draft.employeeId || !draft.effectiveFrom || !draft.reason.trim()) return useMessage().warning('请填写生效营业日和调整说明')
  if (profiles.value.some(row => row.employeeId === draft.employeeId && row.effectiveFrom >= draft.effectiveFrom)) return useMessage().warning('生效营业日必须晚于该员工已有标准，包括待生效调整')
  busy.value = true
  try { await Api.addProfile({ ...draft, employeeId: draft.employeeId, reason: draft.reason.trim() }); profileVisible.value = false; profileFeedback.value = '计薪项目已保存，将按所选营业日生效。'; await load() }
  catch { error.value = '资格保存失败，请核对员工、生效日与已冻结期间' }
  finally { busy.value = false }
}
onMounted(() => { load(); getSimpleUserList().then(rows => { employees.value = rows }).catch(() => { error.value = '员工名单读取失败，请刷新后重试' }) })
</script>
<style scoped>
.attendance-note { color: var(--el-text-color-secondary); font-size: 13px; line-height: 1.8; }
.profile-options { display: grid; gap: 8px; }
</style>
