<template>
  <el-tabs v-model="active">
    <el-tab-pane v-if="has('customer:attribution:query')" label="客户业绩" name="attribution"><CustomerPerformance v-if="active === 'attribution'" /></el-tab-pane>
    <el-tab-pane v-if="has('social:reward:query') || has('social:reward:activity')" label="社媒奖励" name="social"><SocialReward v-if="active === 'social'" /></el-tab-pane>
  </el-tabs>
  <el-alert v-if="!has('customer:attribution:query') && !has('social:reward:query') && !has('social:reward:activity')" title="当前账号没有员工业绩查询权限" type="warning" :closable="false" />
</template>
<script setup lang="ts">
import CustomerPerformance from './CustomerPerformance.vue'
import SocialReward from './SocialReward.vue'
import { useUserStore } from '@/store/modules/user'
const user = useUserStore()
const has = (permission: string) => user.getPermissions.includes('*:*:*') || user.getPermissions.includes(permission)
const active = ref(has('customer:attribution:query') ? 'attribution' : 'social')
</script>
