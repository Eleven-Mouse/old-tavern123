<template>
  <section class="table-production-actions" aria-label="整桌制作操作">
    <div class="action-heading"><strong>{{ context?.tableCode || tableCode }} · 整桌制作</strong><span>调酒师：{{ employee }}</span></div>
    <p v-if="context" class="quantities">
      历史待核对 {{ context.waitingConfirmation }} 份 · 待制作 {{ context.pending }} 份 ·
      制作中 {{ context.making }} 份 · 待上桌 {{ context.waitingToServe == null ? '待核对' : `${context.waitingToServe} 份` }}
    </p>
    <p v-if="syncing" role="status">正在同步最新数据，核对完成后可继续操作…</p>
    <p v-else-if="busy" role="status">正在提交操作，请稍候…</p>
    <p v-else-if="loading" role="status">正在同步制作进度…</p>
    <p v-if="error || context?.disabledReason" class="action-error" role="alert">
      {{ error || context?.disabledReason }} <el-button text @click="$emit('refresh')">重新同步</el-button>
    </p>
    <p v-if="draftChanged && open" class="action-error" role="status">商品或制作进度已变化，已保留本次选择，请核对数量后再次确认。</p>
    <div class="main-actions">
      <el-button :loading="busy && activeAction === 'START'" :disabled="disabled || !context?.pending" @click="$emit('submit', 'START')">整桌开始制作 · {{ context?.pending ?? '—' }} 份</el-button>
      <el-button type="primary" :loading="busy && activeAction === 'READY'" :disabled="disabled || !context?.making" @click="$emit('submit', 'READY')">全部出品 · {{ context?.making ?? '—' }} 份</el-button>
    </div>
    <el-button text :disabled="disabled || !available.length" @click="open = !open">{{ open ? '收起部分出品' : '部分出品' }}</el-button>
    <div v-if="open" class="partial-output">
      <p>本次完成数量计入当前调酒师：{{ employee }}</p>
      <el-select v-model="selectedItem" placeholder="选择已做好的商品" aria-label="部分出品商品" :disabled="disabled">
        <el-option v-for="line in available" :key="line.itemId" :value="line.itemId"
          :label="`${line.title} · ${line.spec || '默认规格'}${line.remark ? ` · ${line.remark}` : ''} · 制作中 ${line.making} 份`" />
      </el-select>
      <p v-if="selected?.remark">备注：{{ selected.remark }}</p>
      <div class="quantity-editor">
        <el-button aria-label="减少出品数量" :disabled="disabled || quantity <= 1" @click="quantity--">－</el-button>
        <strong aria-live="polite">{{ quantity }} 份</strong>
        <el-button aria-label="增加出品数量" :disabled="disabled || !selected || quantity >= selected.making" @click="quantity++">＋</el-button>
        <el-button :disabled="disabled || !selected" @click="quantity = selected!.making">该项全部</el-button>
      </div>
      <el-button type="primary" :disabled="disabled || !selected || quantity < 1 || quantity > selected.making" @click="complete">{{ draftChanged ? '已核对，' : '' }}本次出品 {{ quantity }} 份</el-button>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { ProductionAction, TableProductionContext, TableProductionLine } from '@/api/mall/store/tablet/tableProduction'

const props = defineProps<{ context?: TableProductionContext; tableCode: string; employee: string; busy: boolean; activeAction?: ProductionAction; disabled: boolean; loading: boolean; syncing: boolean; error: string }>()
const emit = defineEmits<{
  (event: 'submit', action: ProductionAction): void
  (event: 'refresh'): void
  (event: 'partial', line: TableProductionLine, quantity: number): void
}>()
const open = ref(false)
const selectedItem = ref<number>()
const quantity = ref(1)
const available = computed(() => props.context?.lines.filter(line => line.eligible && line.making > 0) || [])
const selected = computed(() => available.value.find(line => line.itemId === selectedItem.value))
let partialContext = ''
let partialTable: number | undefined
const draftChanged = ref(false)
watch(() => props.context, next => {
  if (!next) return
  const key = `${next.tableId}:${next.contextRevision}`
  if (next.tableId !== partialTable) {
    selectedItem.value = undefined; quantity.value = 1; open.value = false; draftChanged.value = false
  } else if (key !== partialContext && open.value) draftChanged.value = true
  partialTable = next.tableId
  partialContext = key
}, { immediate: true })
watch(selectedItem, () => { quantity.value = 1; draftChanged.value = false })
const complete = () => {
  if (props.disabled || !selected.value || quantity.value < 1 || quantity.value > selected.value.making) return
  emit('partial', selected.value, quantity.value)
  open.value = false
  draftChanged.value = false
}
</script>

<style scoped lang="scss">
.table-production-actions { position: sticky; top: 0; z-index: 4; padding: 16px; border: 1px solid var(--t-border); border-radius: 12px; background: var(--t-panel); }
.action-heading { display: flex; flex-wrap: wrap; justify-content: space-between; gap: 12px; }
.quantities { line-height: 1.8; }
.main-actions { display: flex; flex-wrap: wrap; gap: 12px; }
.table-production-actions .main-actions :deep(.el-button) { flex: 1; min-width: 180px; margin: 0; min-height: 56px; font-size: 18px; }
.action-error { color: var(--t-gold-light); }
.partial-output { border-top: 1px solid var(--t-border); padding-top: 12px; }
.partial-output .el-select { width: 100%; }
.quantity-editor { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; margin: 12px 0; }
.table-production-actions .quantity-editor :deep(.el-button), .table-production-actions .partial-output > :deep(.el-button) { min-height: 56px; margin: 0; min-width: 64px; font-size: 18px; }
.table-production-actions :deep(.el-button.is-disabled) { --el-button-disabled-bg-color: var(--t-panel-sub); --el-button-disabled-border-color: var(--t-border); --el-button-disabled-text-color: var(--t-muted); }
</style>
