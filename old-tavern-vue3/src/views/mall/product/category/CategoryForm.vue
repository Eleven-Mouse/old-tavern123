<template>
  <Dialog :title="dialogTitle" v-model="dialogVisible">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-width="80px"
      v-loading="formLoading"
    >
      <el-form-item label="分类名称" prop="name">
        <el-select v-model="formData.name" filterable allow-create default-first-option placeholder="选择酒单分类或输入自定义分类">
          <el-option v-for="name in categoryPresets" :key="name" :label="name" :value="name" />
        </el-select>
      </el-form-item>
      <el-form-item label="上级分类" prop="parentId">
        <el-select v-model="formData.parentId" placeholder="选择上级分类">
          <el-option label="无（一级分类）" :value="0" />
          <el-option
            v-for="item in parentCategories"
            :key="item.id"
            :label="item.name"
            :value="item.id"
            :disabled="formData.id != null && categories.some((category) => category.parentId === formData.id)"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="分类排序" prop="sort">
        <el-input-number v-model="formData.sort" controls-position="right" :min="0" />
      </el-form-item>
      <el-form-item label="开启状态" prop="status">
        <el-radio-group v-model="formData.status">
          <el-radio
            v-for="dict in getIntDictOptions(DICT_TYPE.COMMON_STATUS)"
            :key="dict.value"
            :label="dict.value"
          >
            {{ dict.label }}
          </el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="分类描述">
        <el-input v-model="formData.description" type="textarea" placeholder="请输入分类描述" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="submitForm" type="primary" :disabled="formLoading">确 定</el-button>
      <el-button @click="dialogVisible = false">取 消</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts" name="ProductCategory">
import { DICT_TYPE, getIntDictOptions } from '@/utils/dict'
import { CommonStatusEnum } from '@/utils/constants'
// import { handleTree } from '@/utils/tree'
import * as ProductCategoryApi from '@/api/mall/product/category'
import * as ShopApi from '@/api/mall/store/shop'
const { t } = useI18n() // 国际化
const message = useMessage() // 消息弹窗

const menuPresets: Record<string, string[]> = {
  入门之约: ['啤酒', '清爽特调', '无酒精'],
  暗红之约: ['莓果特调', '玫瑰特调', '红酒基酒'],
  黑金之约: ['威士忌', '咖啡特调', '烟熏系列'],
  失约之痛: ['酸烈特调', '苦精系列', '高酒精度'],
  复约之甜: ['奶香特调', '果香特调', '甜酒'],
  七罪特调: ['暴食', '妒忌', '色欲', '傲慢', '愤怒', '懒惰', '贪婪'],
  小吃配酒: ['冷盘', '热食', '坚果', '芝士']
}
const categoryPresets = computed(() => {
  const parent = categories.value.find((item) => item.id === formData.value.parentId)
  return parent ? menuPresets[parent.name] || [] : Object.keys(menuPresets)
})


const dialogVisible = ref(false) // 弹窗的是否展示
const dialogTitle = ref('') // 弹窗的标题
const formLoading = ref(false) // 表单的加载中：1）修改时的数据加载；2）提交的按钮禁用
const formType = ref('') // 表单的类型：create - 新增；update - 修改
const formData = ref({
  id: undefined,
  shopId: null as number | null,
  parentId: 0,
  sort: 0,
  name: '',
  picUrl: '',
  status: CommonStatusEnum.ENABLE,
  description: ''
})
const formRules = reactive({
  //parentId: [{ required: true, message: '请选择上级分类', trigger: 'blur' }],
  name: [{ required: true, message: '分类名称不能为空', trigger: 'blur' }],
  //picUrl: [{ required: true, message: '分类图片不能为空', trigger: 'blur' }],
  sort: [{ required: true, message: '分类排序不能为空', trigger: 'blur' }],
  status: [{ required: true, message: '开启状态不能为空', trigger: 'blur' }]
})
const formRef = ref() // 表单 Ref
// const categoryTree = ref<any[]>([]) // 分类树
const categories = ref<any[]>([])
const parentCategories = computed(() => categories.value.filter((item) =>
  !item.parentId && item.id !== formData.value.id
))

/** 打开弹窗 */
const open = async (type: string, id?: number) => {
  dialogVisible.value = true
  dialogTitle.value = t('action.' + type)
  formType.value = type
  getList()
  resetForm()
  // 修改时，设置数据
  if (id) {
    formLoading.value = true
    try {
      formData.value = await ProductCategoryApi.getCategory(id)
      formData.value.parentId = formData.value.parentId || 0
    } finally {
      formLoading.value = false
    }
  }
}
defineExpose({ open }) // 提供 open 方法，用于打开弹窗

const getList = async () => {
  try {
    categories.value = await ProductCategoryApi.getCategoryList({})
  } finally {

  }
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
    if (!formData.value.shopId) {
      const parent = categories.value.find((item) => item.id === formData.value.parentId)
      if (parent?.shopId) {
        formData.value.shopId = Number(parent.shopId)
      } else {
        const shops = await ShopApi.getShopList()
        if (shops.length !== 1 || !shops[0].id) {
          message.error('无法确定本店归属，请检查店铺配置后重试')
          return
        }
        formData.value.shopId = Number(shops[0].id)
      }
    }
    const data = formData.value as ProductCategoryApi.CategoryVO
    if (formType.value === 'create') {
      await ProductCategoryApi.createCategory(data)
      message.success(t('common.createSuccess'))
    } else {
      await ProductCategoryApi.updateCategory(data)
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
    shopId: null,
    parentId: 0,
    sort: 0,
    name: '',
    picUrl: '',
    status: CommonStatusEnum.ENABLE,
    description: ''
  }
  formRef.value?.resetFields()
}


</script>
