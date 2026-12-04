<template>
  <ContentWrap>
    <div class="mb-16px flex items-center gap-12px">
      <el-select v-model="status" clearable placeholder="全部状态" class="!w-150px">
        <el-option
          v-for="item in statusOptions"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-button :loading="loading" @click="getList"><Icon icon="ep:refresh" />刷新</el-button>
      <span class="text-13px text-gray-400">状态更新后自动刷新；断线重连会重新获取快照。</span>
    </div>
    <div v-loading="loading">
      <el-row :gutter="12">
        <el-col v-for="table in filteredList" :key="table.id" :xs="12" :sm="8" :md="6" :lg="4">
          <el-card class="mb-12px" shadow="hover" :class="`status-${table.status}`">
            <div class="table-head">
              <div class="text-20px font-700">{{ table.tableCode }}</div>
              <el-tag effect="dark" :type="tagType(table.status)">
                {{ statusLabel(table.status) }}
              </el-tag>
            </div>
            <div class="text-12px text-gray-400">{{ table.areaName || '未分区' }}</div>
            <div class="mt-10px flex flex-wrap gap-4px">
              <el-button
                link
                type="primary"
                :disabled="table.status === 0"
                @click="open('CHANGE', table)"
                >换桌</el-button
              >
              <el-button
                link
                type="warning"
                disabled
                >并桌</el-button
              >
              <el-button
                link
                type="warning"
                disabled
                >分桌</el-button
              >
            </div>
          </el-card>
        </el-col>
      </el-row>
      <el-empty v-if="!loading && filteredList.length === 0" description="暂无桌台" />
    </div>
  </ContentWrap>
  <TableOperateForm ref="operateFormRef" @success="getList" />
</template>

<script setup lang="ts" name="StoreTableStatus">
import * as TableApi from '@/api/mall/store/table'
import TableOperateForm from './TableOperateForm.vue'

const loading = ref(false)
const list = ref<TableApi.TableVO[]>([])
const status = ref<number>()
const statusOptions = [
  { value: 0, label: '空台' },
  { value: 1, label: '已开台' },
  { value: 2, label: '已下单' },
  { value: 3, label: '制作中' },
  { value: 4, label: '部分上桌' },
  { value: 5, label: '待结账' },
  { value: 6, label: '已结账' }
]
const filteredList = computed(() =>
  list.value.filter((table) => status.value === undefined || table.status === status.value)
)
const statusLabel = (value: number) =>
  statusOptions.find((item) => item.value === value)?.label ?? '未知'
const tagType = (value: number) =>
  value === 0 ? 'info' : value === 5 ? 'danger' : value === 3 ? 'warning' : 'success'
const getList = async () => {
  loading.value = true
  try {
    list.value = await TableApi.getTableList()
  } finally {
    loading.value = false
  }
}
const operateFormRef = ref<InstanceType<typeof TableOperateForm>>()
const open = (action: 'CHANGE' | 'MERGE' | 'SPLIT', table: TableApi.TableVO) =>
  operateFormRef.value?.open(action, table)
onMounted(getList)
</script>

<style scoped>
.table-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}
.status-0 {
  border-top: 3px solid var(--el-color-info);
}
.status-2,
.status-3 {
  border-top: 3px solid var(--el-color-warning);
}
.status-4,
.status-6 {
  border-top: 3px solid var(--el-color-success);
}
.status-5 {
  border-top: 3px solid var(--el-color-danger);
}
</style>
