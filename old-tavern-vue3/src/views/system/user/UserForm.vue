<template>
  <Dialog v-model="dialogVisible" :title="dialogTitle">
    <el-form
      ref="formRef"
      v-loading="formLoading"
      :model="formData"
      :rules="formRules"
      label-width="80px"
    >
      <el-row>
        <el-col :span="12">
          <el-form-item label="用户名称" prop="username">
            <el-input v-model="formData.username" placeholder="请输入用户名称" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="手机号码" prop="mobile">
            <el-input v-model="formData.mobile" maxlength="11" placeholder="请输入手机号码" />
          </el-form-item>
        </el-col>
      </el-row>
      <el-row>
        <el-col :span="12">
          <el-form-item v-if="formData.id === undefined" label="用户密码" prop="password">
            <el-input
              v-model="formData.password"
              placeholder="请输入用户密码"
              show-password
              type="password"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="角色">
            <el-select v-model="formData.roleIds" multiple placeholder="请选择角色">
              <el-option
                v-for="item in roleList"
                :key="item.id"
                :label="item.name"
                :value="item.id"
              />
            </el-select>
          </el-form-item>
        </el-col>
      </el-row>
      <el-row>
        <el-col :span="24">
          <el-form-item label="备注">
            <el-input v-model="formData.remark" placeholder="请输入内容" type="textarea" />
          </el-form-item>
        </el-col>
      </el-row>
    </el-form>
    <template #footer>
      <el-button :disabled="formLoading" type="primary" @click="submitForm">确 定</el-button>
      <el-button @click="dialogVisible = false">取 消</el-button>
    </template>
  </Dialog>
</template>
<script lang="ts" setup>
import { checkPermi } from '@/utils/permission'
import { CommonStatusEnum } from '@/utils/constants'
import * as RoleApi from '@/api/system/role'
import * as PermissionApi from '@/api/system/permission'
import * as UserApi from '@/api/system/user'
import { FormRules } from 'element-plus'

defineOptions({ name: 'SystemUserForm' })

const { t } = useI18n() // 国际化
const message = useMessage() // 消息弹窗

const dialogVisible = ref(false) // 弹窗的是否展示
const dialogTitle = ref('') // 弹窗的标题
const formLoading = ref(false) // 表单的加载中：1）修改时的数据加载；2）提交的按钮禁用
const formType = ref('') // 表单的类型：create - 新增；update - 修改
const formData = ref({
  username: '',
  mobile: '',
  id: undefined,
  password: '',
  roleIds: [],
  remark: '',
  status: CommonStatusEnum.ENABLE
})
const formRules = reactive<FormRules>({
  username: [
    { required: true, message: '用户名称不能为空', trigger: 'blur' },
    {
      pattern: /^[a-zA-Z0-9]{4,30}$/,
      message: '用户名称由 数字、字母 组成，长度为 4-30 个字符',
      trigger: 'blur'
    }
  ],
  password: [{ required: true, message: '用户密码不能为空', trigger: 'blur' }],
  mobile: [
    {
      pattern: /^(?:(?:\+|00)86)?1(?:3[\d]|4[5-79]|5[0-35-9]|6[5-7]|7[0-8]|8[\d]|9[189])\d{8}$/,
      message: '请输入正确的手机号码',
      trigger: 'blur'
    }
  ]
})
const formRef = ref() // 表单 Ref
const roleList = ref([] as RoleApi.RoleVO[]) // 角色列表

/** 打开弹窗 */
const open = async (type: string, id?: number) => {
  dialogVisible.value = true
  dialogTitle.value = t('action.' + type)
  formType.value = type
  resetForm()
  // 修改时，设置数据
  if (id) {
    formLoading.value = true
    try {
      formData.value = await UserApi.getUser(id)
      if (checkPermi(['system:permission:assign-user-role'])) {
        formData.value.roleIds = await PermissionApi.getUserRoleList(id)
      }
    } finally {
      formLoading.value = false
    }
  }
  // 加载角色列表
  roleList.value = await RoleApi.getSimpleRoleList()
}
defineExpose({ open }) // 提供 open 方法，用于打开弹窗

/** 提交表单 */
const emit = defineEmits(['success']) // 定义 success 事件，用于操作成功后的回调
const submitForm = async () => {
  // 校验表单
  if (!formRef) return
  const valid = await formRef.value.validate()
  if (!valid) return
  // 提交请求
  formLoading.value = true
  try {
    const data = { ...formData.value } as unknown as UserApi.UserVO
    delete data.deptId
    // 角色不在用户接口字段内，单独通过分配角色接口保存
    const roleIds = [...(formData.value.roleIds ?? [])]
    delete (data as Recordable).roleIds
    if (formType.value === 'create') {
      // 表单不再填写用户昵称，后端昵称必填，自动取用户名称
      const userId = await UserApi.createUser({
        ...data,
        nickname: formData.value.username
      } as UserApi.UserVO)
      if (checkPermi(['system:permission:assign-user-role']) && roleIds.length > 0) {
        await PermissionApi.assignUserRole({ userId, roleIds })
      }
      message.success(t('common.createSuccess'))
    } else {
      await UserApi.updateUser(data)
      if (checkPermi(['system:permission:assign-user-role'])) {
        await PermissionApi.assignUserRole({ userId: data.id, roleIds })
      }
      message.success(t('common.updateSuccess'))
    }
    dialogVisible.value = false
    // 发送操作成功的事件
    emit('success')
  } finally {
    formLoading.value = false
  }
}

/** 重置表单 */
const resetForm = () => {
  formData.value = {
    username: '',
    mobile: '',
    id: undefined,
    password: '',
    roleIds: [],
    remark: '',
    status: CommonStatusEnum.ENABLE
  }
  formRef.value?.resetFields()
}
</script>
