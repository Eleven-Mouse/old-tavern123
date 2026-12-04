<template>
  <Dialog :title="dialogTitle" v-model="dialogVisible">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-width="120px"
      v-loading="formLoading"
    >
      <el-form-item label="订单号" prop="orderId">
        <el-input disabled v-model="formData.orderId" placeholder="请输入订单号" />
      </el-form-item>
      <el-form-item label="订单总价" prop="totalPrice">
        <el-input disabled v-model="formData.totalPrice" placeholder="请输入订单总价" />
      </el-form-item>
      <el-form-item label="退款金额" prop="payPrice">
        <el-input-number v-model="formData.payPrice" :min="0.01" :max="formData.totalPrice" :precision="2" class="!w-100%" />
      </el-form-item>
     
    </el-form>
    <template #footer>
      <el-button @click="submitForm" type="primary" :disabled="formLoading">确 定</el-button>
      <el-button @click="dialogVisible = false">取 消</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import * as StoreOrderApi from '@/api/mall/order/storeOrder'

const { t } = useI18n() // 国际化
const message = useMessage() // 消息弹窗

const dialogVisible = ref(false) // 弹窗的是否展示
const dialogTitle = ref('') // 弹窗的标题
const formLoading = ref(false) // 表单的加载中：1）修改时的数据加载；2）提交的按钮禁用
const formType = ref('') // 表单的类型：create - 新增；update - 修改
const formData = ref<{
  id?: number
  orderId?: string
  totalPrice: number
  payPrice?: number
}>({ id: undefined, orderId: undefined, totalPrice: 0, payPrice: undefined })
const formRules = reactive({
  totalPrice: [{ required: true, message: '订单总价不能为空', trigger: 'blur' }],
  payPrice: [{ required: true, message: '退款金额不能为空', trigger: 'blur' }]
})
const formRef = ref() // 表单 Ref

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
      const order = await StoreOrderApi.getStoreOrder(id)
      formData.value = {
        id: order.id,
        orderId: order.orderId,
        totalPrice: Number(order.payPrice || 0),
        payPrice: Number(order.payPrice || 0)
      }
    } finally {
      formLoading.value = false
    }
  }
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
    await StoreOrderApi.refundStoreOrder({ id: formData.value.id!, payPrice: formData.value.payPrice! })
    message.success(t('common.updateSuccess'))
    dialogVisible.value = false
    // 发送操作成功的事件
    emit('success')
  } finally {
    formLoading.value = false
  }
}

/** 重置表单 */
const resetForm = () => {
  formData.value = { id: undefined, orderId: undefined, totalPrice: 0, payPrice: undefined }
  formRef.value?.resetFields()
}
</script>
