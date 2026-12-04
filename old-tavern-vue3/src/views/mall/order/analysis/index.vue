<template>
  <SalesAnalysis v-if="canSales" />
  <ContentWrap v-if="canPayroll">
    <el-button v-if="canSales" @click="showPayroll = !showPayroll">{{ showPayroll ? '收起薪酬试算' : '查看主调薪酬试算' }}</el-button>
    <ReportWorkspace v-if="showPayroll || !canSales" mode="daily" />
  </ContentWrap>
  <el-empty v-if="!canSales && !canPayroll" description="当前账号没有经营分析查询权限" />
</template>
<script setup lang="ts">
import ReportWorkspace from '@/views/mall/order/analysis/ReportWorkspace.vue'
import SalesAnalysis from './SalesAnalysis.vue'
import { useUserStore } from '@/store/modules/user'
const user = useUserStore()
const has = (permission: string) => user.getPermissions.some(value => value === '*:*:*' || value === permission)
const canSales = computed(() => has('order:analysis:query'))
const canPayroll = computed(() => has('salary:report:query'))
const showPayroll = ref(false)
</script>
