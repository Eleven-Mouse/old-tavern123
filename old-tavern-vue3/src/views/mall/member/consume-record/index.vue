<template>
  <div class="member-page">
    <div class="page-heading"
      ><h1>消费记录</h1><p>按会员与时间查找堂食订单，核对消费明细与优惠金额。</p></div
    >
    <ContentWrap>
      <el-form :model="query" class="page-search" label-position="top" @submit.prevent="search">
        <el-form-item label="会员 ID"
          ><el-input-number
            v-model="query.memberId"
            :min="1"
            :precision="0"
            :controls="false"
            placeholder="输入会员 ID，留空查询全部"
        /></el-form-item>
        <el-form-item label="订单创建时间"
          ><el-date-picker
            v-model="range"
            type="daterange"
            value-format="YYYY-MM-DD HH:mm:ss"
            :default-time="rangeDefaultTime"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
        /></el-form-item>
        <div class="search-actions"
          ><el-button type="primary" native-type="submit">查询</el-button
          ><el-button @click="reset">重置</el-button></div
        >
      </el-form>
    </ContentWrap>
    <ContentWrap>
      <div class="page-toolbar"
        ><div
          ><strong>堂食消费记录</strong
          ><span class="muted ml-12px">{{
            loading ? '正在查询…' : error ? '查询未完成' : `共 ${total} 笔`
          }}</span></div
        ><el-button :loading="loading" @click="getList">刷新</el-button></div
      >
      <el-alert
        v-if="error"
        title="消费记录加载失败，请重试。"
        type="error"
        :closable="false"
        class="mb-16px"
        ><el-button link type="primary" @click="getList">重新加载</el-button></el-alert
      >
      <el-table v-loading="loading" :data="list" row-key="id">
        <el-table-column label="订单号" min-width="205" fixed="left"
          ><template #default="{ row }"
            ><span class="cell-wrap">{{ row.orderId || '—' }}</span></template
          ></el-table-column
        >
        <el-table-column label="会员 ID" min-width="105"
          ><template #default="{ row }">{{ row.uid ?? '—' }}</template></el-table-column
        >
        <el-table-column label="订单状态" min-width="110"
          ><template #default="{ row }"
            ><el-tag
              :type="row.orderState === 70 ? 'success' : row.orderState < 0 ? 'info' : 'warning'"
              effect="plain"
              >{{ DineOrderApi.stateLabel(row.orderState) }}</el-tag
            ></template
          ></el-table-column
        >
        <el-table-column prop="totalNum" label="出杯数" width="90" align="right" />
        <el-table-column label="原价金额（元）" min-width="145" align="right"
          ><template #default="{ row }">{{
            formatMemberAmount(row.totalPrice)
          }}</template></el-table-column
        >
        <el-table-column label="等级优惠（元）" min-width="145" align="right"
          ><template #default="{ row }">{{
            formatMemberAmount(row.deductionPrice)
          }}</template></el-table-column
        >
        <el-table-column label="权益抵扣（元）" min-width="145" align="right"
          ><template #default="{ row }">{{
            formatMemberAmount(row.giftAmount)
          }}</template></el-table-column
        >
        <el-table-column label="应付金额（元）" min-width="145" align="right"
          ><template #default="{ row }">{{
            formatMemberAmount(row.payableAmount)
          }}</template></el-table-column
        >
        <el-table-column label="创建时间" min-width="175"
          ><template #default="{ row }">{{
            formatMemberTime(row.createTime)
          }}</template></el-table-column
        >
        <template #empty
          ><el-empty
            :description="
              error
                ? '暂时无法读取消费记录'
                : hasSearch
                  ? '没有匹配的堂食消费记录'
                  : '暂无堂食消费记录'
            "
        /></template>
      </el-table>
      <div class="pagination-wrap"
        ><Pagination
          v-if="!error"
          :total="total"
          v-model:page="query.pageNo"
          v-model:limit="query.pageSize"
          @pagination="getList"
      /></div>
    </ContentWrap>
  </div>
</template>
<script setup lang="ts" name="MemberConsumeRecord">
import * as DineOrderApi from '@/api/mall/order/dineOrder/manage'
import { formatMemberAmount, formatMemberTime, rangeDefaultTime } from '../management'
const loading = ref(false)
const error = ref(false)
const hasSearch = ref(false)
const total = ref(0)
const list = ref<DineOrderApi.Order[]>([])
const range = ref<[string, string]>()
const query = reactive<DineOrderApi.Query>({ pageNo: 1, pageSize: 10 })
let requestId = 0
const getList = async () => {
  const current = ++requestId
  const params = { ...query, startTime: range.value?.[0], endTime: range.value?.[1] }
  loading.value = true
  error.value = false
  list.value = []
  hasSearch.value = params.memberId != null || !!params.startTime
  try {
    const data = await DineOrderApi.page(params)
    if (current !== requestId) return
    list.value = data.list
    total.value = data.total
  } catch {
    if (current === requestId) error.value = true
  } finally {
    if (current === requestId) loading.value = false
  }
}
const search = () => {
  query.pageNo = 1
  getList()
}
const reset = () => {
  query.memberId = undefined
  range.value = undefined
  search()
}
onMounted(getList)
</script>
<style scoped lang="scss" src="../member-workspace.scss"></style>
