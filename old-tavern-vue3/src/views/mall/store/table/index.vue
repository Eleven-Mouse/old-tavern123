<template>
  <ContentWrap>
    <!-- 搜索工作栏 -->
    <el-form :model="queryParams" ref="queryFormRef" :inline="true">
      <el-form-item label="区域名" prop="areaName">
        <el-input
          v-model="queryParams.areaName"
          placeholder="请输入区域名"
          clearable
          @keyup.enter="handleQuery"
        />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="全部状态" clearable class="!w-240px">
          <el-option
            v-for="item in statusOptions"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button @click="handleQuery"><Icon icon="ep:search" />搜索</el-button>
        <el-button @click="resetQuery"><Icon icon="ep:refresh" />重置</el-button>
        <el-button
          type="primary"
          plain
          @click="openForm('create')"
          v-hasPermi="['store:table:create']"
        >
          <Icon icon="ep:plus" />新增
        </el-button>
        <el-button
          type="success"
          plain
          :loading="exportLoading"
          @click="handleBatchExport"
          v-hasPermi="['store:table:qrcode']"
        >
          <Icon icon="ep:download" />批量导出桌码
        </el-button>
      </el-form-item>
    </el-form>

    <!-- 网格视图：按区域分组 -->
    <div v-loading="loading">
      <div v-for="(tables, area) in groupedList" :key="area" class="area-block">
        <div class="area-title">{{ area }}（{{ tables.length }}桌）</div>
        <el-row :gutter="12">
          <el-col v-for="table in tables" :key="table.id" :xs="12" :sm="8" :md="6" :lg="4">
            <el-card
              shadow="hover"
              class="table-card"
              :body-style="{ padding: '12px' }"
              :class="'status-' + table.status"
            >
              <div class="table-head">
                <div class="table-code">{{ table.tableCode }}</div>
                <el-tag effect="dark" :type="statusTagType(table.status)">
                  {{ statusLabel(table.status) }}
                </el-tag>
              </div>
              <div class="table-actions">
                <el-button link type="primary" @click="openQrcode(table)">桌码</el-button>
                <el-button
                  link
                  type="warning"
                  @click="openOperate('CHANGE', table)"
                  v-hasPermi="['store:table:operate']"
                >
                  换桌
                </el-button>
                <el-button
                  link
                  type="warning"
                  disabled
                  v-hasPermi="['store:table:operate']"
                >
                  并桌
                </el-button>
                <el-button
                  link
                  type="warning"
                  disabled
                  v-hasPermi="['store:table:operate']"
                >
                  分桌
                </el-button>
                <el-button
                  link
                  type="danger"
                  @click="handleClear(table)"
                  v-hasPermi="['store:table:operate']"
                >
                  清台
                </el-button>
                <el-button link @click="openForm('update', table.id)">编辑</el-button>
                <el-button
                  link
                  type="danger"
                  @click="handleDelete(table.id)"
                  v-hasPermi="['store:table:delete']"
                >
                  删除
                </el-button>
              </div>
            </el-card>
          </el-col>
        </el-row>
      </div>
      <el-empty v-if="!loading && list.length === 0" description="暂无桌台，请先新增" />
    </div>
  </ContentWrap>

  <!-- 表单弹窗：新增/编辑 -->
  <TableForm ref="formRef" @success="getList" />
  <!-- 桌台操作弹窗：换桌/并桌/分桌 -->
  <TableOperateForm ref="operateFormRef" @success="getList" />
  <!-- 桌码弹窗 -->
  <QrcodeDialog ref="qrcodeDialogRef" @success="getList" />
</template>

<script setup lang="ts" name="StoreTable">
import * as TableApi from '@/api/mall/store/table'
import download from '@/utils/download'
import { ElMessageBox } from 'element-plus'
import TableForm from './TableForm.vue'
import TableOperateForm from './TableOperateForm.vue'
import QrcodeDialog from './QrcodeDialog.vue'

const message = useMessage() // 消息弹窗
const { t } = useI18n() // 国际化

const loading = ref(true)
const exportLoading = ref(false)
const list = ref<TableApi.TableVO[]>([])
const queryParams = reactive({
  areaName: undefined,
  status: undefined
})
const queryFormRef = ref()

/** 状态定义：0空台/1已开台/2已下单/3制作中/4已出品部分上桌/5待结账/6已结账 */
const statusOptions = [
  { value: 0, label: '空台' },
  { value: 1, label: '已开台' },
  { value: 2, label: '已下单' },
  { value: 3, label: '制作中' },
  { value: 4, label: '部分上桌' },
  { value: 5, label: '待结账' },
  { value: 6, label: '已结账' }
]
const statusLabel = (status: number) =>
  statusOptions.find((i) => i.value === status)?.label ?? '未知'
const statusTagType = (status: number) => {
  if (status === 0) return 'info'
  if (status === 1) return 'primary'
  if (status === 2 || status === 3) return 'warning'
  if (status === 4) return 'success'
  if (status === 5) return 'danger'
  return 'success'
}

/** 按区域分组 */
const groupedList = computed(() => {
  const groups: Record<string, TableApi.TableVO[]> = {}
  list.value
    .filter((item) => !queryParams.status || item.status === queryParams.status)
    .forEach((item) => {
      const area = item.areaName || '未分区'
      if (!groups[area]) groups[area] = []
      groups[area].push(item)
    })
  return groups
})

/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    list.value = await TableApi.getTableList()
  } finally {
    loading.value = false
  }
}

/** 搜索（区域名走后端筛选，状态前端过滤，这里统一重新拉取） */
const handleQuery = async () => {
  loading.value = true
  try {
    const filters = {
      pageNo: 1,
      pageSize: 100,
      areaName: queryParams.areaName,
      status: queryParams.status
    }
    const data = await TableApi.getTablePage(filters)
    list.value = data.list
  } finally {
    loading.value = false
  }
}

/** 重置 */
const resetQuery = () => {
  queryFormRef.value.resetFields()
  getList()
}

/** 新增/编辑 */
const formRef = ref()
const openForm = (type: string, id?: number) => {
  formRef.value.open(type, id)
}

/** 删除 */
const handleDelete = async (id: number) => {
  try {
    await message.delConfirm()
    await TableApi.deleteTable(id)
    message.success(t('common.delSuccess'))
    await getList()
  } catch {}
}

/** 清台 */
const handleClear = async (table: TableApi.TableVO) => {
  if (table.status === 0) {
    message.warning('该桌台已是空台')
    return
  }
  const { value } = await ElMessageBox.prompt(
    `确认清台 ${table.tableCode}？如有未结订单请填写原因`,
    '清台',
    { confirmButtonText: '确定', cancelButtonText: '取消', inputPlaceholder: '原因（选填）' }
  )
  await TableApi.operateTable({ action: 5, tableId: table.id, reason: value || '管理员清台' })
  message.success('清台成功')
  await getList()
}

/** 换桌（并桌/分桌在弹窗内切换） */
const operateFormRef = ref()
const openOperate = (action: 'CHANGE' | 'MERGE' | 'SPLIT', table: TableApi.TableVO) => {
  operateFormRef.value.open(action, table)
}

/** 桌码 */
const qrcodeDialogRef = ref()
const openQrcode = (table: TableApi.TableVO) => {
  qrcodeDialogRef.value.open(table)
}

/** 批量导出桌码 zip */
const handleBatchExport = async () => {
  try {
    await message.exportConfirm()
    exportLoading.value = true
    const data = await TableApi.batchExportQrcode()
    download.zip(data, '桌码.zip')
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 */
onMounted(() => {
  getList()
})
</script>

<style scoped>
.area-block {
  margin-bottom: 16px;
}
.area-title {
  font-weight: 600;
  margin-bottom: 8px;
}
.table-card {
  margin-bottom: 12px;
  border-top: 3px solid var(--el-color-info);
}
.table-card.status-1 {
  border-top-color: var(--el-color-primary);
}
.table-card.status-2,
.table-card.status-3 {
  border-top-color: var(--el-color-warning);
}
.table-card.status-4 {
  border-top-color: var(--el-color-success);
}
.table-card.status-5 {
  border-top-color: var(--el-color-danger);
}
.table-card.status-6 {
  border-top-color: var(--el-color-success);
}
.table-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}
.table-code {
  font-size: 20px;
  font-weight: 700;
}
.table-actions {
  margin-top: 8px;
  display: flex;
  flex-wrap: wrap;
  gap: 2px;
}
</style>
