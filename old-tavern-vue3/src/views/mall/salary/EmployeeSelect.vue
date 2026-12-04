<template>
  <el-select :model-value="modelValue" filterable clearable placeholder="选择员工" @update:model-value="emit('update:modelValue', $event || undefined)">
    <el-option v-for="u in employees" :key="u.id" :label="`${u.nickname}（${u.id}）`" :value="u.id" />
  </el-select>
</template>
<script setup lang="ts">
import { getSimpleUserList, type UserVO } from '@/api/system/user'
defineProps<{ modelValue?: number }>()
const emit = defineEmits<{ 'update:modelValue': [value: number | undefined] }>()
const employees = ref<UserVO[]>([])
onMounted(async () => { try { employees.value = await getSimpleUserList() } catch { useMessage().error('员工列表读取失败，请刷新') } })
</script>
