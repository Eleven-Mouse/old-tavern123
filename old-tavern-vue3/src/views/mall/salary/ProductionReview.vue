<template>
  <el-drawer :model-value="true" :title="`${employeeName} · 出品核对`" size="min(980px, 96vw)" :close-on-click-modal="!busy" :close-on-press-escape="!busy" :show-close="!busy" @close="emit('close')">
    <p>查看 {{ month }} 营业月的出品。完成数量自动计杯；营业日按出品时间和 06:00 分界计算。旧营业日分界仍需核对。</p>
    <el-alert v-if="error" :title="error" type="warning" :closable="false" show-icon />
    <el-alert v-if="feedback" :title="feedback" type="success" :closable="false" show-icon />
    <el-button :disabled="busy" @click="load">刷新明细</el-button>
    <el-table :data="rows" v-loading="busy" empty-text="该营业月暂无出品记录">
      <el-table-column label="订单 / 商品" min-width="175"><template #default="{ row }">{{ row.orderNo || `订单#${row.event.orderId}` }}<br />{{ row.title }} · {{ row.event.spec || '默认规格' }}</template></el-table-column>
      <el-table-column label="员工 / 数量" min-width="110"><template #default="{ row }">{{ row.employeeName }}（{{ row.event.makerId }}）<br />{{ row.event.quantity }} {{ row.event.unitName || '单位缺失' }}</template></el-table-column>
      <el-table-column label="出品时间 / 营业日" min-width="170"><template #default="{ row }">{{ row.completedTime }}<br />{{ row.businessDate }} · 分界 {{ row.event.dayStart }}</template></el-table-column>
      <el-table-column label="核对状态" min-width="140"><template #default="{ row }"><template v-if="row.correction">已更正<br />操作人 {{ row.correction.operatorId }} · {{ row.correctionTime }}<br />原因：{{ row.correction.reason }}<br />原单位：{{ original(row).unitName || '缺失' }}；原分界：{{ original(row).dayStart || '缺失' }}；原营业日：{{ original(row).businessDate || '缺失' }}</template><template v-else>{{ row.event.dayStart === '06:00' ? '已计杯' : '营业日分界待核对' }}</template></template></el-table-column>
      <el-table-column label="操作" width="100" fixed="right"><template #default="{ row }"><template v-if="!row.correction && row.event.dayStart !== '06:00'"><el-button v-if="canCorrect" link type="primary" :disabled="busy" @click="select(row)">核对更正</el-button><span v-else>无更正权限</span></template></template></el-table-column>
    </el-table>
    <el-dialog v-model="editing" title="确认出品记录" width="min(540px, 94vw)" append-to-body :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy">
      <template v-if="selected">
        <el-alert v-if="error" :title="error" type="warning" :closable="false" show-icon />
        <p>{{ selected.title }} · {{ selected.event.quantity }}份 · 制作员工 {{ selected.employeeName }}（{{ selected.event.makerId }}）</p>
        <p>出品时间：{{ selected.completedTime }}；原营业日：{{ selected.businessDate }}；按 06:00 分界更正为：{{ selected.correctedBusinessDate }}。</p>
        <p v-if="selected.businessDate !== selected.correctedBusinessDate">更正后记录将归入 {{ selected.correctedBusinessDate }} 所属营业月，请先核对时间。</p>
        <el-form label-position="top" @submit.prevent="submit">
          <el-form-item label="实际单位（依据当时记录核实）"><el-input v-model="unitName" maxlength="64" :disabled="busy || !!selected.event.unitName?.trim()" placeholder="例如：杯、瓶、份" /></el-form-item>
          <el-form-item label="核对依据及原因"><el-input v-model="reason" type="textarea" :rows="3" maxlength="255" show-word-limit :disabled="busy" placeholder="填写核对依据，不能只凭当前商品配置推断" /></el-form-item>
        </el-form>
      </template>
      <template #footer><el-button :disabled="busy" @click="editing = false">取消</el-button><el-button type="primary" :loading="busy" @click="submit">确认更正</el-button></template>
    </el-dialog>
  </el-drawer>
</template>
<script setup lang="ts">
import * as ReviewApi from '@/api/mall/order/productionReview'
import { useUserStore } from '@/store/modules/user'

const props = defineProps<{ employeeId: number; employeeName: string; month: string }>()
const emit = defineEmits<{ close: []; corrected: [] }>()
const user = useUserStore()
const canCorrect = user.getPermissions.some(p => p === '*:*:*' || p === 'order:production-cups:correct')
const rows = ref<ReviewApi.ProductionReviewRow[]>([]), selected = ref<ReviewApi.ProductionReviewRow>()
const busy = ref(false), editing = ref(false), error = ref(''), feedback = ref(''), unitName = ref(''), reason = ref('')
let generation = 0, disposed = false
const original = (row: ReviewApi.ProductionReviewRow): { unitName?: string; dayStart?: string; businessDate?: string } => {
  try { return JSON.parse(row.correction?.beforeData || '{}') } catch { return {} }
}
const load = async () => {
  if (busy.value) return
  const current = ++generation; rows.value = []; error.value = ''; busy.value = true
  const [year, month] = props.month.split('-').map(Number)
  const endDate = `${props.month}-${new Date(year, month, 0).getDate()}`
  try {
    const data = await ReviewApi.getProductionDetails({ makerId: props.employeeId, startDate: `${props.month}-01`, endDate })
    if (!disposed && current === generation) rows.value = data
  } catch { if (!disposed && current === generation) error.value = '出品明细读取失败，请刷新重试。' }
  finally { if (!disposed && current === generation) busy.value = false }
}
const select = (row: ReviewApi.ProductionReviewRow) => {
  selected.value = row; unitName.value = row.event.unitName || ''; reason.value = ''; editing.value = true; error.value = ''; feedback.value = ''
}
const submit = async () => {
  const row = selected.value
  if (!row || busy.value || !canCorrect) return
  if (!unitName.value.trim() || !reason.value.trim()) { error.value = '请填写实际单位和核对依据。'; return }
  const current = generation; busy.value = true; error.value = ''
  try {
    await ReviewApi.correctProduction(row.event.id, { requestId: crypto.randomUUID(), sourceVersion: row.sourceVersion, unitName: unitName.value.trim(), reason: reason.value.trim() })
    if (disposed || current !== generation) return
    editing.value = false; feedback.value = '更正已保存；如营业日发生变化，请查看对应营业月。'; emit('corrected')
  } catch { if (!disposed && current === generation) error.value = '更正未完成或结果待核对，请刷新明细确认，不能重复计杯。' }
  finally { if (!disposed && current === generation) busy.value = false }
  if (!disposed && current === generation && !editing.value) await load()
}
onMounted(load)
onBeforeUnmount(() => { disposed = true; generation++ })
</script>
