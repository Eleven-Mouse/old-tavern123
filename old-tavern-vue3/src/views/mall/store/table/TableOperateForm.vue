<template>
  <Dialog :title="dialogTitle" v-model="dialogVisible" width="500px">
    <el-form ref="formRef" :model="formData" :rules="formRules" label-width="110px">
      <el-form-item :label="currentTableLabel">
        <el-tag>{{ currentTable?.tableCode }}</el-tag>
        <span class="ml-2 text-12px text-gray-400">{{ actionTipMap[formData.action] }}</span>
      </el-form-item>
      <el-form-item :label="targetLabel" prop="targetTableId">
        <el-select
          v-model="formData.targetTableId"
          :placeholder="candidatePlaceholder"
          class="!w-1/1"
          filterable
          @change="loadTargetPreview"
        >
          <el-option
            v-for="table in candidateTables"
            :key="table.id"
            :label="table.tableCode + (table.areaName ? '（' + table.areaName + '）' : '')"
            :value="table.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item v-if="formData.action === 'SPLIT'" label="待拆订单" prop="orderId">
        <el-select v-model="formData.orderId" class="!w-1/1" @change="resetAllocations">
          <el-option
            v-for="order in preview?.orders"
            :key="order.id"
            :label="`${order.orderId}（¥${order.totalPrice}）`"
            :value="order.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item v-if="formData.action === 'SPLIT'" label="拆分明细" prop="itemAllocations">
        <div class="w-1/1">
          <div
            v-for="item in activeOrder?.items"
            :key="item.id"
            class="mb-8px flex items-center gap-8px"
          >
            <span class="min-w-140px">{{ item.title }} {{ item.spec }}</span>
            <span class="text-gray-400">可拆 {{ item.number }}，已上桌 {{ item.served }}</span>
            <el-input-number
              v-model="allocations[item.id]"
              :min="0"
              :max="item.number"
              :precision="0"
              @change="clampServed(item.id, item.served)"
            />
            <span class="whitespace-nowrap text-gray-500">其中已上桌</span>
            <el-input-number
              v-model="servedAllocations[item.id]"
              :min="0"
              :max="Math.min(item.served, allocations[item.id] || 0)"
              :precision="0"
            />
          </div>
        </div>
      </el-form-item>
      <el-form-item label="原因" prop="reason">
        <el-input
          type="textarea"
          v-model="formData.reason"
          placeholder="操作原因（选填，会记入桌台操作日志）"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">确 定</el-button>
      <el-button @click="dialogVisible = false">取 消</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import * as TableApi from '@/api/mall/store/table'
import * as DineOrderApi from '@/api/mall/order/dineOrder'

const message = useMessage() // 消息弹窗

/** 操作定义（与后端 TableActionEnum 对齐）：2换桌/3并桌/4分桌 */
const actionTitleMap: Record<string, string> = { CHANGE: '换桌', MERGE: '并桌', SPLIT: '分桌' }
const actionTipMap: Record<string, string> = {
  CHANGE: '将本桌全部未结订单移到目标空桌',
  MERGE: '将本桌全部未结订单并入目标有单桌',
  SPLIT: '按菜品数量拆为一张目标桌新订单'
}

const dialogVisible = ref(false) // 弹窗的是否展示
const dialogTitle = computed(() => actionTitleMap[formData.action] ?? '桌台操作')
const formLoading = ref(false)
const currentTable = ref<TableApi.TableVO>() // 当前操作桌
const allTables = ref<TableApi.TableVO[]>([]) // 候选桌列表

const formData = reactive({
  action: 'CHANGE' as DineOrderApi.TableOperationRequest['action'],
  targetTableId: undefined as number | undefined,
  orderId: undefined as number | undefined,
  reason: undefined as string | undefined
})
const formRules = reactive({
  targetTableId: [{ required: true, message: '请选择目标桌台', trigger: 'change' }],
  orderId: [{ required: true, message: '请选择待拆订单', trigger: 'change' }],
  reason: [{ required: true, message: '请填写操作原因', trigger: 'blur' }]
})
const formRef = ref() // 表单 Ref
const preview = ref<DineOrderApi.TableOperationPreview>()
const targetPreview = ref<DineOrderApi.TableOperationPreview>()
const allocations = reactive<Record<number, number>>({})
const servedAllocations = reactive<Record<number, number>>({})
const activeOrder = computed(() =>
  preview.value?.orders.find((order) => order.id === formData.orderId)
)

const currentTableLabel = computed(() => {
  if (formData.action === 'MERGE') return '源桌'
  return '当前桌'
})
const targetLabel = computed(() => {
  if (formData.action === 'MERGE') return '并入目标（有单）'
  return formData.action === 'SPLIT' ? '分桌目标（空桌）' : '换桌目标（空桌）'
})
const candidatePlaceholder = computed(() =>
  formData.action === 'MERGE' ? '请选择有单桌台' : '请选择目标桌台'
)

/** 候选桌：换桌/分桌选空台（排除自身）；并桌选有单的桌（排除自身） */
const candidateTables = computed(() => {
  const currentId = currentTable.value?.id
  return allTables.value.filter((item) => {
    if (item.id === currentId) return false
    return formData.action === 'MERGE' ? item.status !== 0 : item.status === 0
  })
})

/** 打开弹窗 */
const open = async (
  action: DineOrderApi.TableOperationRequest['action'],
  table: TableApi.TableVO
) => {
  dialogVisible.value = true
  formData.action = action
  formData.targetTableId = undefined
  formData.orderId = undefined
  formData.reason = undefined
  Object.keys(allocations).forEach((key) => delete allocations[Number(key)])
  Object.keys(servedAllocations).forEach((key) => delete servedAllocations[Number(key)])
  targetPreview.value = undefined
  currentTable.value = table
  try {
    const [tables, data] = await Promise.all([
      TableApi.getTableList(),
      DineOrderApi.getTableOperationPreview(table.id)
    ])
    allTables.value = tables
    preview.value = data
    if (action === 'SPLIT' && data.orders.length === 1) {
      formData.orderId = data.orders[0].id
      resetAllocations()
    }
  } catch {
    allTables.value = []
  }
  formRef.value?.resetFields()
}
defineExpose({ open }) // 提供 open 方法，用于打开弹窗

/** 提交 */
const emit = defineEmits(['success'])
const submitForm = async () => {
  if (!currentTable.value) return
  const valid = await formRef.value.validate()
  if (!valid) return
  formLoading.value = true
  try {
    if (formData.action === 'MERGE' && !targetPreview.value) {
      await loadTargetPreview(formData.targetTableId)
    }
    const itemAllocations = Object.entries(allocations)
      .filter(([, quantity]) => quantity > 0)
      .map(([itemId, quantity]) => ({
        itemId: Number(itemId),
        quantity,
        servedQuantity: servedAllocations[Number(itemId)] || 0
      }))
    await DineOrderApi.operateTableByItems({
      action: formData.action,
      sourceTableId: currentTable.value.id,
      targetTableId: formData.targetTableId!,
      orderId: formData.orderId,
      itemAllocations,
      expectedVersions: Object.fromEntries(
        [...(preview.value?.orders ?? []), ...(targetPreview.value?.orders ?? [])].map((order) => [
          order.id,
          order.stateVersion
        ])
      ),
      requestId: crypto.randomUUID(),
      reason: formData.reason!
    })
    message.success(actionTitleMap[formData.action] + '成功')
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}

const resetAllocations = () => {
  Object.keys(allocations).forEach((key) => delete allocations[Number(key)])
  Object.keys(servedAllocations).forEach((key) => delete servedAllocations[Number(key)])
  activeOrder.value?.items.forEach((item) => {
    allocations[item.id] = 0
    servedAllocations[item.id] = 0
  })
}

const clampServed = (itemId: number, served: number) => {
  servedAllocations[itemId] = Math.min(servedAllocations[itemId] || 0, served, allocations[itemId] || 0)
}

const loadTargetPreview = async (tableId?: number) => {
  targetPreview.value = undefined
  if (formData.action === 'MERGE' && tableId) {
    targetPreview.value = await DineOrderApi.getTableOperationPreview(tableId)
  }
}
</script>
