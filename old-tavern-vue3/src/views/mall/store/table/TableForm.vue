<template>
  <Dialog :title="dialogTitle" v-model="dialogVisible" width="500px">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-width="100px"
      v-loading="formLoading"
    >
      <el-form-item label="所属门店" prop="shopId">
        <el-select v-model="formData.shopId" placeholder="请选择门店" class="!w-1/1">
          <el-option
            v-for="shop in shopList"
            :key="shop.id"
            :label="shop.name"
            :value="shop.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="桌号" prop="tableCode">
        <el-input v-model="formData.tableCode" placeholder="区域字母+两位序号，如 A01" />
      </el-form-item>
      <el-form-item label="区域名" prop="areaName">
        <el-input v-model="formData.areaName" placeholder="请输入区域名，如 大厅" />
      </el-form-item>
      <el-form-item label="排序" prop="sort">
        <el-input-number v-model="formData.sort" :min="0" controls-position="right" />
      </el-form-item>
      <el-form-item label="备注" prop="remark">
        <el-input type="textarea" v-model="formData.remark" placeholder="请输入备注" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="submitForm" type="primary" :disabled="formLoading">确 定</el-button>
      <el-button @click="dialogVisible = false">取 消</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import * as TableApi from '@/api/mall/store/table'
import * as ShopApi from '@/api/mall/store/shop'

const { t } = useI18n() // 国际化
const message = useMessage() // 消息弹窗

const dialogVisible = ref(false) // 弹窗的是否展示
const dialogTitle = ref('') // 弹窗的标题
const formLoading = ref(false) // 表单的加载中：1）修改时的数据加载；2）提交的按钮禁用
const formType = ref('') // 表单的类型：create - 新增；update - 修改
const shopList = ref<ShopApi.ShopVO[]>([])
const formData = ref({
  id: undefined,
  shopId: undefined,
  tableCode: undefined,
  areaName: undefined,
  sort: 0,
  remark: undefined
})
const formRules = reactive({
  shopId: [{ required: true, message: '所属门店不能为空', trigger: 'blur' }],
  tableCode: [
    { required: true, message: '桌号不能为空', trigger: 'blur' },
    {
      pattern: /^[A-Za-z]\d{2}$/,
      message: '桌号格式为区域字母+两位序号，如 A01',
      trigger: 'blur'
    }
  ]
})
const formRef = ref() // 表单 Ref

/** 打开弹窗 */
const open = async (type: string, id?: number) => {
  dialogVisible.value = true
  dialogTitle.value = t('action.' + type)
  formType.value = type
  resetForm()
  await getShopList()
  // 修改时，设置数据
  if (id) {
    formLoading.value = true
    try {
      formData.value = await TableApi.getTable(id)
    } finally {
      formLoading.value = false
    }
  }
}
defineExpose({ open }) // 提供 open 方法，用于打开弹窗

/** 门店列表 */
const getShopList = async () => {
  shopList.value = (await ShopApi.getShopList()) as unknown as ShopApi.ShopVO[]
}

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
    const data = formData.value as unknown as TableApi.TableVO
    if (formType.value === 'create') {
      await TableApi.createTable(data)
      message.success(t('common.createSuccess'))
    } else {
      await TableApi.updateTable(data)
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
    id: undefined,
    shopId: undefined,
    tableCode: undefined,
    areaName: undefined,
    sort: 0,
    remark: undefined
  }
  formRef.value?.resetFields()
}
</script>
