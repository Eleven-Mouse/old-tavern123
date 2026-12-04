<template>
  <div class="member-page">
    <div class="page-heading"><h1>等级管理</h1></div>
    <ContentWrap>
      <el-form class="page-search" label-position="top" @submit.prevent="applyFilter">
        <el-form-item label="等级名称或序号"
          ><el-input v-model="keyword" clearable placeholder="在已加载的等级中查找"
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
          ><strong>会员等级</strong
          ><span class="muted ml-12px">{{
            loading ? '正在加载…' : error ? '加载未完成' : `共 ${filteredList.length} 项`
          }}</span></div
        ><div
          ><el-button :loading="loading" @click="load">刷新</el-button
          ><el-button v-hasPermi="['member:level:save']" type="primary" @click="open()"
            >新增等级</el-button
          ></div
        ></div
      >
      <el-alert
        v-if="error"
        type="error"
        title="等级加载失败，请重试。"
        :closable="false"
        class="mb-16px"
        ><el-button link type="primary" @click="load">重新加载</el-button></el-alert
      >
      <el-table v-loading="loading" :data="filteredList" row-key="id">
        <el-table-column label="等级" prop="level" width="90" />
        <el-table-column label="等级名称" prop="name" min-width="160" show-overflow-tooltip />
        <el-table-column label="折扣系数" min-width="130" align="right"
          ><template #default="{ row }">{{
            formatMemberAmount(row.discount)
          }}</template></el-table-column
        >
        <el-table-column label="累计实付门槛（元）" min-width="180" align="right"
          ><template #default="{ row }">{{
            formatMemberAmount(row.upgradeCondition)
          }}</template></el-table-column
        >
        <el-table-column label="说明" prop="remark" min-width="220" show-overflow-tooltip />
        <el-table-column label="操作" fixed="right" width="90"
          ><template #default="{ row }"
            ><el-button v-hasPermi="['member:level:save']" link type="primary" @click="open(row)"
              >编辑</el-button
            ></template
          ></el-table-column
        >
        <template #empty
          ><el-empty
            :description="
              error
                ? '暂时无法读取等级'
                : appliedKeyword
                  ? '没有匹配的等级'
                  : '暂无等级，可新增等级配置'
            "
        /></template>
      </el-table>
    </ContentWrap>
    <Dialog
      v-model="visible"
      :title="form.id ? '编辑会员等级' : '新增会员等级'"
      width="min(680px, 94vw)"
      scroll
      max-height="60vh"
      :before-close="closeForm"
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        :disabled="saving"
        class="member-dialog"
      >
        <h3>等级信息</h3
        ><div class="form-grid">
          <el-form-item label="等级序号" prop="level"
            ><el-input-number v-model="form.level" :min="1" :precision="0" /><div class="field-hint"
              >数值越大代表等级越高。</div
            ></el-form-item
          >
          <el-form-item label="等级名称" prop="name"
            ><el-input v-model="form.name" placeholder="请输入等级名称"
          /></el-form-item>
        </div>
        <h3>升级与优惠</h3
        ><div class="form-grid">
          <el-form-item label="折扣系数" prop="discount"
            ><el-input-number
              v-model="form.discount"
              :min="0.01"
              :max="1"
              :precision="2"
              :step="0.01"
            /><div class="field-hint">0.95 表示九五折，1.00 表示不打折。</div></el-form-item
          >
          <el-form-item label="累计实付门槛（元）" prop="upgradeCondition"
            ><el-input
              v-model="form.upgradeCondition"
              inputmode="decimal"
              placeholder="例如 1000.00"
            /><div class="field-hint">非负金额，最多两位小数。</div></el-form-item
          >
        </div>
        <el-form-item label="说明" prop="remark"
          ><el-input
            v-model="form.remark"
            type="textarea"
            :rows="3"
            placeholder="选填，记录等级说明"
        /></el-form-item>
      </el-form>
      <template #footer
        ><el-button :disabled="saving" @click="visible = false">取消</el-button
        ><el-button
          v-hasPermi="['member:level:save']"
          type="primary"
          :loading="saving"
          @click="save"
          >保存等级</el-button
        ></template
      >
    </Dialog>
  </div>
</template>
<script setup lang="ts" name="MemberLevel">
import * as Api from '@/api/member/level'
import type { FormInstance, FormRules } from 'element-plus'
import { formatMemberAmount, type MemberLevel } from '../management'
const message = useMessage()
const loading = ref(false)
const error = ref(false)
const saving = ref(false)
const visible = ref(false)
const list = ref<MemberLevel[]>([])
const keyword = ref('')
const appliedKeyword = ref('')
const filteredList = computed(() =>
  list.value.filter(
    (row) =>
      !appliedKeyword.value ||
      row.name.includes(appliedKeyword.value) ||
      String(row.level).includes(appliedKeyword.value)
  )
)
const applyFilter = () => {
  appliedKeyword.value = keyword.value.trim()
}
const reset = () => {
  keyword.value = ''
  applyFilter()
}
const formRef = ref<FormInstance>()
const form = reactive<MemberLevel>({ name: '' })
const rules: FormRules = {
  level: [{ required: true, message: '请输入等级序号', trigger: 'blur' }],
  name: [{ required: true, whitespace: true, message: '请输入等级名称', trigger: 'blur' }],
  discount: [{ required: true, message: '请输入折扣系数', trigger: 'blur' }],
  upgradeCondition: [
    { required: true, message: '请输入累计实付门槛', trigger: 'blur' },
    { pattern: /^\d+(\.\d{1,2})?$/, message: '请输入非负金额，最多两位小数', trigger: 'blur' }
  ]
}
let requestId = 0
const load = async () => {
  const current = ++requestId
  loading.value = true
  error.value = false
  list.value = []
  try {
    const data = await Api.getLevelList()
    if (current === requestId) list.value = data
  } catch {
    if (current === requestId) error.value = true
  } finally {
    if (current === requestId) loading.value = false
  }
}
const open = async (row?: MemberLevel) => {
  Object.assign(
    form,
    {
      id: undefined,
      icon: undefined,
      level: undefined,
      name: '',
      discount: 1,
      upgradeCondition: '0',
      remark: ''
    },
    row
  )
  if (form.upgradeCondition != null) form.upgradeCondition = String(form.upgradeCondition)
  visible.value = true
  await nextTick()
  formRef.value?.clearValidate()
}
const closeForm = (done: () => void) => {
  if (!saving.value) done()
}
const save = async () => {
  if (saving.value || !formRef.value) return
  saving.value = true
  try {
    if (!(await formRef.value.validate().catch(() => false))) return
    await Api.saveLevel({ ...form })
    message.success('等级已保存')
    visible.value = false
    load()
  } catch {
    /* 失败保留输入，统一请求层展示错误。 */
  } finally {
    saving.value = false
  }
}
onMounted(load)
</script>
<style scoped lang="scss" src="../member-workspace.scss"></style>
