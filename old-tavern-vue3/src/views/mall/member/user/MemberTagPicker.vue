<template>
  <Dialog
    v-model="visible"
    title="给会员贴标签"
    width="min(580px, 94vw)"
    :before-close="close"
    :close-on-click-modal="false"
  >
    <p class="picker-member"
      >{{ memberName }}<span class="picker-note"> · 可选择一个或多个标签</span></p
    >
    <el-alert v-if="error" title="标签读取失败，重新加载后再保存" type="error" :closable="false"
      ><el-button link @click="load">重新加载</el-button></el-alert
    >
    <el-alert
      v-if="pending"
      title="上次保存结果待核对，重试会沿用原请求。"
      type="warning"
      :closable="false"
      class="mb-16px"
    />
    <div v-loading="loading">
      <el-select
        v-model="selectedIds"
        multiple
        filterable
        placeholder="选择预设标签"
        class="w-full"
        :disabled="loading || error || saving || !!pending || !canSetTags"
      >
        <el-option
          v-for="tag in options"
          :key="tag.id"
          :value="tag.id"
          :label="`${tag.name} · ${tag.customerVisible ? '顾客可见' : '店内'}${tag.enabled ? '' : '（已停用）'}`"
        />
      </el-select>
      <p class="picker-note">可取消已有标签。需要新标签时，由店长／管理员在“标签管理”中创建。</p>
      <el-empty
        v-if="!loading && !error && !options.length"
        description="暂无可用标签，请先到标签管理创建"
        :image-size="65"
      />
    </div>
    <template #footer
      ><el-button :disabled="saving || !!pending" @click="visible = false">取消</el-button
      ><el-button
        v-if="canSetTags"
        type="primary"
        :loading="saving"
        :disabled="loading || (error && !pending)"
        @click="save"
        >{{ pending ? '核对原保存' : '保存标签' }}</el-button
      ></template
    >
  </Dialog>
</template>
<script setup lang="ts">
import * as TagApi from '@/api/member/tagCatalog'
import { checkPermi, checkRole } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
const message = useMessage()
const emit = defineEmits(['success'])
const visible = ref(false),
  loading = ref(false),
  error = ref(false),
  saving = ref(false)
const memberId = ref<number>(),
  memberName = ref(''),
  version = ref(0)
const selectedIds = ref<number[]>([]),
  originalIds = ref<number[]>([])
const catalog = ref<TagApi.TagDefinition[]>([])
const pending = ref<TagApi.TagBinding>()
const canSetTags = computed(
  () => checkPermi(['member:tag:set']) && checkRole(['super_admin', 'manager'])
)
const options = computed(() =>
  catalog.value.filter((tag) => tag.enabled || originalIds.value.includes(tag.id))
)
const storageKey = () => `member-tags-pending-${useUserStore().getUser.id}-${memberId.value}`
let requestVersion = 0
const load = async () => {
  if (memberId.value == null || saving.value || pending.value) return
  const current = ++requestVersion
  loading.value = true
  error.value = false
  selectedIds.value = []
  originalIds.value = []
  try {
    const [tags, selection] = await Promise.all([
      TagApi.getTagCatalog(),
      TagApi.getTagSelection(memberId.value)
    ])
    if (current !== requestVersion) return
    catalog.value = tags
    version.value = selection.version
    originalIds.value = [...selection.tagIds]
    selectedIds.value = [...selection.tagIds]
  } catch {
    if (current === requestVersion) error.value = true
  } finally {
    if (current === requestVersion) loading.value = false
  }
}
const open = async (id: number, name: string) => {
  if (saving.value || pending.value) return
  memberId.value = id
  memberName.value = name || '未设置昵称'
  visible.value = true
  await load()
  if (memberId.value !== id) return
  const stored = sessionStorage.getItem(storageKey())
  if (stored) {
    pending.value = JSON.parse(stored)
    selectedIds.value = [...pending.value!.tagIds]
  }
}
const close = (done: () => void) => {
  if (!saving.value && !pending.value) done()
  else message.warning('请先核对原保存结果')
}
const save = async () => {
  if (saving.value || loading.value || error.value || !canSetTags.value || memberId.value == null)
    return
  if (selectedIds.value.length > 20) return message.warning('每位会员最多选择 20 个标签')
  saving.value = true
  try {
    if (!pending.value)
      pending.value = {
        memberId: memberId.value,
        version: version.value,
        tagIds: [...new Set(selectedIds.value)],
        tagVersions: Object.fromEntries(
          catalog.value
            .filter((tag) => selectedIds.value.includes(tag.id))
            .map((tag) => [tag.id, tag.version])
        ),
        requestId: crypto.randomUUID().replace(/-/g, '')
      }
    sessionStorage.setItem(storageKey(), JSON.stringify(pending.value))
    await TagApi.bindMemberTags(pending.value)
    pending.value = undefined
    sessionStorage.removeItem(storageKey())
    visible.value = false
    message.success('会员标签已保存')
    emit('success')
  } catch (e) {
    if (e === 'error') {
      pending.value = undefined
      sessionStorage.removeItem(storageKey())
      error.value = true
    }
  } finally {
    saving.value = false
  }
}
defineExpose({ open })
</script>
<style scoped>
.picker-member {
  margin-top: 0;
  font-weight: 600;
}
.picker-note {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.7;
  font-weight: normal;
}
</style>
