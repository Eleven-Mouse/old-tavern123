<template>
  <ContentWrap>
    <el-form inline @submit.prevent="search">
      <el-form-item label="会员 ID">
        <el-input-number
          v-model="query.memberId"
          :min="1"
          :precision="0"
          :controls="false"
          class="!w-180px"
          placeholder="请输入会员 ID"
          @keyup.enter="search"
        />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.status" clearable placeholder="全部状态" class="!w-140px" @change="search">
          <el-option label="待确认" :value="0" />
          <el-option label="已确认" :value="1" />
          <el-option label="已到店" :value="2" />
          <el-option label="已取消" :value="3" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="reset">重置</el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>
  <ContentWrap>
    <el-table v-loading="loading" :data="list" stripe>
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="memberId" label="会员 ID" width="100" />
      <el-table-column label="优先级" width="90">
        <template #default="{ row }">
          <el-tag v-if="row.priority" type="warning">会员优先</el-tag>
          <span v-else>普通</span>
        </template>
      </el-table-column>
      <el-table-column label="预订内容" min-width="110" show-overflow-tooltip>
        <template #default="{ row }">{{ Api.typeLabel(row.reservationType) }}</template>
      </el-table-column>
      <el-table-column prop="tableId" label="桌台 ID" width="90">
        <template #default="{ row }">{{ row.tableId ?? '--' }}</template>
      </el-table-column>
      <el-table-column label="预计到店" min-width="170">
        <template #default="{ row }">{{ formatDate(row.arriveTime) }}</template>
      </el-table-column>
      <el-table-column prop="partySize" label="人数" width="70" align="center" />
      <el-table-column label="酒品 / 套餐" min-width="180" show-overflow-tooltip>
        <template #default="{ row }">{{ products(row.productItems) }}</template>
      </el-table-column>
      <el-table-column label="联系方式" min-width="120" show-overflow-tooltip>
        <template #default="{ row }">{{ row.contactMobile || '--' }}</template>
      </el-table-column>
      <el-table-column label="提交时间" min-width="170">
        <template #default="{ row }">{{ formatDate(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="tagType(row.status)">{{ Api.statusLabel(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="180" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 0"
            v-hasPermi="['store:reservation:operate']"
            link
            type="primary"
            @click="confirm(row.id)"
          >
            确认
          </el-button>
          <el-button
            v-if="row.status === 1"
            v-hasPermi="['store:reservation:operate']"
            link
            type="success"
            @click="arrive(row.id)"
          >
            到店
          </el-button>
          <el-button
            v-if="row.status === 0"
            v-hasPermi="['store:reservation:operate']"
            link
            type="danger"
            @click="cancel(row.id)"
          >
            取消
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <Pagination :total="total" v-model:page="query.pageNo" v-model:limit="query.pageSize" @pagination="load" />
  </ContentWrap>
</template>

<script setup lang="ts" name="StoreReservation">
import * as Api from '@/api/mall/store/reservation'
import { formatDate } from '@/utils/formatTime'
const message = useMessage()
const loading = ref(false)
const total = ref(0)
const list = ref<Api.Reservation[]>([])
const query = reactive<Api.Query>({ pageNo: 1, pageSize: 10 })
const load = async () => { loading.value = true; try { const data = await Api.page(query); list.value = data.list; total.value = data.total } finally { loading.value = false } }
const search = () => { query.pageNo = 1; load() }
const reset = () => { Object.assign(query, { memberId: undefined, status: undefined }); search() }
const products = (items?: string) => { if (!items) return '--'; try { return JSON.parse(items).map((item: { name: string; count: number }) => `${item.name} ×${item.count}`).join('；') } catch { return items } }
const tagType = (status: number) => ({ 0: 'warning', 1: 'primary', 2: 'success', 3: 'info' })[status] as 'warning' | 'primary' | 'success' | 'info'
const confirm = async (id: number) => { await message.confirm('确认该会员的预约意向？'); await Api.confirm(id); message.success('已确认'); load() }
const arrive = async (id: number) => { await message.confirm('确认会员已到店？'); await Api.arrive(id); message.success('已登记到店'); load() }
const cancel = async (id: number) => { const { value } = await ElMessageBox.prompt('请填写取消原因', '取消预订', { inputPattern: /\S+/, inputErrorMessage: '取消原因不能为空' }); await Api.cancel(id, value); message.success('已取消'); load() }
onMounted(load)
</script>
