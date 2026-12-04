<template><span></span></template>
<script setup lang="ts">
import { useUserStore } from '@/store/modules/user'

defineOptions({ name: 'ProductionCupStatistics' })
const router = useRouter()
const user = useUserStore()
// 兼容尚未刷新菜单缓存的旧组件入口，不再加载独立出杯页面。
onMounted(() => {
  const canQueryPayroll = user.getPermissions.some(p => p === '*:*:*' || p === 'salary:report:query')
  router.replace(canQueryPayroll ? '/salary-report/bartender-cups' : '/403')
})
</script>
