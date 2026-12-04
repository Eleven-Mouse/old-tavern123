<template>
  <div>
    <div class="catalog-toolbar">
      <el-input v-model="keyword" clearable placeholder="搜索标签名称" class="catalog-search" />
      <el-button v-if="canManage" type="primary" @click="edit()"
        ><Icon icon="ep:plus" class="mr-5px" />新建标签</el-button
      >
    </div>
    <p class="catalog-note">先维护标签，再到会员列表给会员贴标签。店内标签仅供员工服务时查看。</p>
    <el-alert v-if="error" title="标签库加载失败，请重试" type="error" :closable="false"
      ><el-button link @click="load">重新加载</el-button></el-alert
    >
    <el-table v-loading="loading" :data="filtered" row-key="id">
      <el-table-column label="标签名称" min-width="170"
        ><template #default="{ row }"
          ><el-tag effect="plain">{{ row.name }}</el-tag></template
        ></el-table-column
      >
      <el-table-column label="可见范围" min-width="145"
        ><template #default="{ row }">{{
          row.customerVisible ? '顾客可见' : '仅店内可见'
        }}</template></el-table-column
      >
      <el-table-column label="状态" width="100"
        ><template #default="{ row }"
          ><el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{
            row.enabled ? '启用' : '停用'
          }}</el-tag></template
        ></el-table-column
      >
      <el-table-column v-if="canManage" label="操作" width="100"
        ><template #default="{ row }"
          ><el-button link type="primary" @click="edit(row)">编辑</el-button></template
        ></el-table-column
      >
      <template #empty
        ><el-empty
          :description="
            error ? '暂时无法读取标签' : keyword ? '没有匹配的标签' : '暂无标签，先新建一个吧'
          "
      /></template>
    </el-table>
    <Dialog
      v-model="editing"
      :title="form.id ? '编辑标签' : '新建标签'"
      width="min(480px, 94vw)"
      :before-close="closeEditor"
      :close-on-click-modal="false"
    >
      <el-form label-position="top" :disabled="saving">
        <el-form-item label="标签名称" required
          ><el-input
            v-model="form.name"
            maxlength="30"
            show-word-limit
            placeholder="例如：常客、偏好清爽"
        /></el-form-item>
        <el-form-item label="可见范围"
          ><el-radio-group v-model="form.customerVisible"
            ><el-radio :label="false">仅店内可见</el-radio
            ><el-radio :label="true">顾客可见</el-radio></el-radio-group
          ></el-form-item
        >
        <p class="catalog-note">已被会员使用的标签不能修改可见范围，可另建标签。</p>
        <el-form-item label="使用状态"
          ><el-switch v-model="form.enabled" active-text="启用" inactive-text="停用"
        /></el-form-item>
        <p class="catalog-note">停用后不能新增绑定，会员已有的标签仍保留。</p>
      </el-form>
      <template #footer
        ><el-button :disabled="saving" @click="editing = false">取消</el-button
        ><el-button type="primary" :loading="saving" @click="save">保存</el-button></template
      >
    </Dialog>
  </div>
</template>
<script setup lang="ts">
import * as TagApi from '@/api/member/tagCatalog'
import { checkPermi, checkRole } from '@/utils/permission'
const message = useMessage()
const emit = defineEmits(['success'])
const keyword = ref(''),
  loading = ref(false),
  error = ref(false),
  saving = ref(false),
  editing = ref(false)
const catalog = ref<TagApi.TagDefinition[]>([])
const form = ref<Omit<TagApi.TagDefinition, 'id'> & { id?: number }>({
  name: '',
  customerVisible: false,
  enabled: true,
  version: 0
})
const canManage = computed(
  () => checkPermi(['member:tag:manage']) && checkRole(['super_admin', 'manager'])
)
const filtered = computed(() =>
  catalog.value.filter((tag) => tag.name.includes(keyword.value.trim()))
)
const load = async () => {
  loading.value = true
  error.value = false
  try {
    catalog.value = await TagApi.getTagCatalog()
  } catch {
    error.value = true
    catalog.value = []
  } finally {
    loading.value = false
  }
}
const edit = (tag?: TagApi.TagDefinition) => {
  form.value = tag ? { ...tag } : { name: '', customerVisible: false, enabled: true, version: 0 }
  editing.value = true
}
const closeEditor = (done: () => void) => {
  if (!saving.value) done()
}
const save = async () => {
  if (saving.value || !canManage.value) return
  if (!form.value.name.trim()) return message.warning('请填写标签名称')
  saving.value = true
  try {
    await TagApi.saveTagDefinition({ ...form.value, name: form.value.name.trim() })
    editing.value = false
    message.success('标签已保存')
    emit('success')
    await load()
  } catch {
    /* 保留输入，便于核对或重试。 */
  } finally {
    saving.value = false
  }
}
onMounted(load)
</script>
<style scoped>
.catalog-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
.catalog-search {
  max-width: 300px;
}
.catalog-note {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.7;
}
</style>
