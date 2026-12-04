<template>
  <Dialog
    v-model="dialogVisible"
    :title="dialogTitle"
    width="min(720px, 94vw)"
    scroll
    max-height="65vh"
    :before-close="closeForm"
  >
    <el-alert
      v-if="loadError"
      title="会员资料加载失败，请重新加载后编辑。"
      type="error"
      :closable="false"
      class="mb-16px"
      ><el-button link type="primary" @click="loadMember">重新加载</el-button></el-alert
    >
    <el-form
      ref="formRef"
      v-loading="formLoading"
      :model="formData"
      :rules="formRules"
      label-position="top"
      :disabled="formLoading || saving || loadError"
      class="member-form"
    >
      <h3>基础信息</h3>
      <div class="form-grid">
        <el-form-item label="用户账户" prop="username"
          ><el-input v-model="formData.username" placeholder="请输入用户账户"
        /></el-form-item>
        <el-form-item label="会员昵称" prop="nickname"
          ><el-input v-model="formData.nickname" placeholder="请输入会员昵称"
        /></el-form-item>
        <el-form-item label="手机号码" prop="mobile"
          ><el-input v-model="formData.mobile" type="tel" placeholder="请输入手机号码" /><div
            class="field-hint"
            >沿用现有后台资料维护规则，不影响顾客微信登录和人工点单。</div
          ></el-form-item
        >
        <el-form-item label="真实姓名" prop="realName"
          ><el-input v-model="formData.realName" placeholder="选填"
        /></el-form-item>
        <el-form-item label="生日" prop="birthday">
          <el-date-picker
            v-if="!legacyBirthday"
            v-model="formData.birthday"
            type="date"
            value-format="YYYY-MM-DD"
            format="YYYY-MM-DD"
            placeholder="选择生日"
            class="!w-full"
            :disabled-date="isFutureDate"
          />
          <template v-else
            ><el-input v-model="formData.birthday" placeholder="YYYY-MM-DD" /><div
              class="field-hint"
              >原生日格式不标准，保留原值；如需修改请使用 YYYY-MM-DD。</div
            ></template
          >
        </el-form-item>
      </div>
      <h3>补充信息</h3>
      <el-form-item label="详细地址" prop="addres"
        ><el-input v-model="formData.addres" placeholder="选填，仅记录服务所需信息"
      /></el-form-item>
      <el-form-item label="会员备注" prop="mark"
        ><el-input
          v-model="formData.mark"
          type="textarea"
          :rows="3"
          placeholder="记录服务偏好或需要注意的事项（选填）"
        /><div class="field-hint">备注为选填，请仅记录服务所需信息。</div></el-form-item
      >
      <el-collapse>
        <el-collapse-item title="存量数值字段 · 积分与佣金" name="legacy">
          <p class="field-hint"
            >保留原有编辑能力，修改前请核对业务记录。此处不是充值或员工薪酬入口。</p
          >
          <div class="form-grid">
            <el-form-item label="佣金金额" prop="brokeragePrice"
              ><el-input
                v-model="formData.brokeragePrice"
                inputmode="decimal"
                placeholder="沿用原值"
            /></el-form-item>
            <el-form-item label="用户积分" prop="integral"
              ><el-input v-model="formData.integral" disabled placeholder="通过会员经营专用操作赠送或冲正"
            /></el-form-item>
          </div>
        </el-collapse-item>
      </el-collapse>
    </el-form>
    <template #footer>
      <el-button :disabled="saving" @click="dialogVisible = false">取消</el-button>
      <el-button
        type="primary"
        :loading="saving"
        :disabled="formLoading || loadError"
        @click="submitForm"
        >保存会员</el-button
      >
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import * as UserApi from '@/api/member/user'
import type { FormInstance, FormRules } from 'element-plus'
import type { MemberProfile } from './memberProfile'
import dayjs from 'dayjs'

// 保留数值原值，不自动取整或截断精度。
type MemberForm = Omit<MemberProfile, 'brokeragePrice' | 'integral'> & {
  brokeragePrice?: number | string
  integral?: number | string
}
const message = useMessage()
const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const saving = ref(false)
const loadError = ref(false)
const formType = ref('')
const editingId = ref<number>()
const formData = ref<MemberForm>({})
const legacyBirthday = ref(false)
const formRef = ref<FormInstance>()
let formRequestId = 0
const isFutureDate = (date: Date) => dayjs(date).isAfter(dayjs(), 'day')
const numericValidator = (_rule: unknown, value: unknown, callback: (error?: Error) => void) => {
  if (
    value == null ||
    value === '' ||
    (typeof value === 'string' && value.trim() === '') ||
    Number.isFinite(Number(value))
  )
    callback()
  else callback(new Error('请输入有效数字，原有正负及小数规则不变'))
}
const formRules: FormRules = {
  username: [{ required: true, message: '请输入用户账户', trigger: 'blur' }],
  nickname: [{ required: true, message: '请输入会员昵称', trigger: 'blur' }],
  mobile: [{ required: true, message: '请输入手机号码', trigger: 'blur' }],
  brokeragePrice: [{ validator: numericValidator, trigger: 'blur' }],
  integral: [{ validator: numericValidator, trigger: 'blur' }]
}
const closeForm = (done: () => void) => {
  if (!saving.value) done()
}
const loadMember = async () => {
  if (editingId.value == null) return
  const requestId = ++formRequestId
  formLoading.value = true
  loadError.value = false
  try {
    const data: MemberProfile = await UserApi.getUser(editingId.value)
    if (requestId !== formRequestId || !dialogVisible.value) return
    formData.value = { ...data }
    legacyBirthday.value =
      !!data.birthday &&
      (!/^\d{4}-\d{2}-\d{2}$/.test(data.birthday) ||
        dayjs(data.birthday).format('YYYY-MM-DD') !== data.birthday)
  } catch {
    if (requestId === formRequestId) loadError.value = true
  } finally {
    if (requestId === formRequestId) formLoading.value = false
  }
}
const open = async (type: string, id?: number) => {
  ++formRequestId
  dialogVisible.value = true
  dialogTitle.value = type === 'create' ? '新增会员' : '编辑会员'
  formType.value = type
  editingId.value = id
  formData.value = {}
  legacyBirthday.value = false
  loadError.value = false
  formLoading.value = false
  await nextTick()
  formRef.value?.clearValidate()
  if (type === 'update') await loadMember()
}
defineExpose({ open })
const emit = defineEmits(['success'])
const submitForm = async () => {
  if (!formRef.value || saving.value || formLoading.value || loadError.value) return
  // 校验期间同样锁定保存，避免快速双击重复提交。
  saving.value = true
  try {
    if (!(await formRef.value.validate().catch(() => false))) return
    const data = { ...formData.value } as unknown as UserApi.UserVO
    delete (data as Partial<UserApi.UserVO>).integral
    delete data.levelId
    delete data.giftRemain
    if (formType.value === 'create') await UserApi.createUser(data)
    else await UserApi.updateUser(data)
    message.success(formType.value === 'create' ? '会员已新增' : '会员资料已保存')
    dialogVisible.value = false
    emit('success')
  } catch {
    // 保存失败保留输入，统一请求层展示接口错误。
  } finally {
    saving.value = false
  }
}
</script>
<style scoped lang="scss">
.member-form h3 {
  padding-bottom: 10px;
  margin: 0 0 18px;
  font-size: 15px;
  border-bottom: 1px solid var(--el-border-color-light);
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 20px;
}

.field-hint {
  margin-top: 6px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}

@media (width <= 600px) {
  .form-grid {
    grid-template-columns: 1fr;
  }
}
</style>
