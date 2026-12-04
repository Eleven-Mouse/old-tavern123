<template>
  <Dialog :title="dialogTitle" v-model="dialogVisible" width="720px">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-width="92px"
      v-loading="formLoading"
    >
      <el-form-item label="规格名称" prop="ruleName">
        <el-input v-model="formData.ruleName" placeholder="如 酒水规格" />
      </el-form-item>
      <el-form-item label="规格列表" prop="ruleValue">
        <div class="spec-list">
          <div v-for="(item, index) in formData.ruleValue" :key="index" class="spec-card">
            <div class="spec-card__header">
              <span class="spec-card__name">{{ item.value }}</span>
              <el-button link type="danger" @click="handleRemove(index)">
                <Icon icon="ep:delete" class="mr-5px" />删除规格
              </el-button>
            </div>
            <div class="spec-card__body">
              <div class="spec-card__tags">
                <el-tag
                  v-for="(j, indexn) in item.detail"
                  :key="indexn"
                  closable
                  @close="handleRemove2(item.detail, indexn)"
                >
                  {{ j }}
                </el-tag>
                <span v-if="!item.detail.length" class="spec-card__empty">暂无规格值</span>
              </div>
              <el-input
                v-model="item.detail.attrsVal"
                placeholder="多个规格值用逗号或、分隔"
                class="spec-card__input"
                @keyup.enter="createAttr(item.detail, index)"
              >
                <template #append>
                  <el-button type="primary" @click="createAttr(item.detail, index)">添加</el-button>
                </template>
              </el-input>
            </div>
          </div>
          <div v-if="!formData.ruleValue.length" class="spec-empty">
            暂无规格，点击下方按钮添加第一个规格
          </div>
        </div>
      </el-form-item>
      <el-form-item v-if="isBtn" label="新规格">
        <div class="spec-add-form">
          <el-row :gutter="12">
            <el-col :span="12">
              <el-input v-model="attrsName" placeholder="规格名，如 容量 / 组合" />
            </el-col>
            <el-col :span="12">
              <el-input v-model="attrsVal" placeholder="规格值，多个用逗号或、分隔" />
            </el-col>
          </el-row>
          <div class="spec-add-form__actions">
            <el-button type="primary" @click="createAttrName">确定</el-button>
            <el-button @click="offAttrName">取消</el-button>
          </div>
        </div>
      </el-form-item>
      <el-form-item v-if="!isBtn" label=" ">
        <el-button plain type="primary" @click="addBtn">
          <Icon icon="ep:plus" class="mr-5px" />添加新规格
        </el-button>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="submitForm" type="primary" :disabled="formLoading">确 定</el-button>
      <el-button @click="dialogVisible = false">取 消</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import * as StoreProductRuleApi from '@/api/mall/shop/storeProductRule'

const { t } = useI18n() // 国际化
const message = useMessage() // 消息弹窗

const isBtn = ref(false)
const attrsName = ref('')
const attrsVal = ref('')

const dialogVisible = ref(false) // 弹窗的是否展示
const dialogTitle = ref('') // 弹窗的标题
const formLoading = ref(false) // 表单的加载中：1）修改时的数据加载；2）提交的按钮禁用
const formType = ref('') // 表单的类型：create - 新增；update - 修改
interface SpecDefinition { value: string; detail: string[] & { attrsVal?: string } }
const formData = ref<{ id?: number; ruleName?: string; ruleValue: SpecDefinition[] }>({
  id: 0,
  ruleName: '',
  ruleValue: []
})
const formRules = reactive({
  ruleName: [{ required: true, message: '规格名称不能为空', trigger: 'blur' }],
  ruleValue: [{ required: true, message: '规格值不能为空', trigger: 'blur' }]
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
      formData.value = await StoreProductRuleApi.getStoreProductRule(id)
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
    const data = formData.value as unknown as StoreProductRuleApi.StoreProductRuleVO
    if (formType.value === 'create') {
      await StoreProductRuleApi.createStoreProductRule(data,0)
      message.success(t('common.createSuccess'))
    } else {
      await StoreProductRuleApi.createStoreProductRule(data,data.id)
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
    ruleName: undefined,
    ruleValue: []
  }
  formRef.value?.resetFields()
}
var arr = []
const handleRemove = (index) => {
  formData.value.ruleValue.splice(index, 1);
  arr.splice(index, 1);
}
const handleRemove2 = (item, index) => {
  item.splice(index, 1);
}
const createAttr = (detail, idx) => {
    const values = String(detail?.attrsVal || '')
      .split(/[,，、\s]+/)
      .map((s) => s.trim())
      .filter(Boolean)
    if (values.length) {
        values.forEach((v) => detail.push(v));
        var hash = {};
        formData.value.ruleValue[idx].detail = formData.value.ruleValue[idx].detail.reduce<string[]>(function (item, next) {
          hash[next] ? '' : hash[next] = true && item.push(next);
          return item
        }, [])
        detail.attrsVal = '';
    } else {
        message.success(t('shop.productRuleAttrAdd'))
      }
}
const addBtn = () => {
  isBtn.value = true
}

const createAttrName = () => {
  const values = attrsVal.value
    .split(/[,，、\s]+/)
    .map((s) => s.trim())
    .filter(Boolean)
  if (attrsName.value && values.length) {
    let data = {
      value: attrsName.value,
      detail: values
    }
    
    //arr.push(data)
    formData.value.ruleValue.push(data)
    var hash = {}
    formData.value.ruleValue = formData.value.ruleValue.reduce<SpecDefinition[]>(function (item, next) {
            /* eslint-disable */
            hash[next.value] ? '' : hash[next.value] = true && item.push(next);
            return item
    }, [])

     attrsName.value = ''
     attrsVal.value = ''
     isBtn.value = false
          
  } else {
    message.success(t('shop.productRuleAdd'))
  }
  
}
const offAttrName = () => {
  isBtn.value = false
}

</script>

<style scoped>
.spec-list {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.spec-card {
  width: 100%;
  padding: 12px 16px;
  border: 1px solid var(--gothic-border-light);
  border-radius: 8px;
  background-color: var(--gothic-card-sub-bg);
  transition:
    border-color var(--transition-time-02),
    box-shadow var(--transition-time-02);
}
.spec-card:hover {
  border-color: var(--gothic-border-dark);
}
.spec-card__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}
.spec-card__name {
  font-weight: 600;
  color: var(--el-text-color-primary);
}
.spec-card__body {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.spec-card__tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.spec-card__empty {
  font-size: 12px;
  color: var(--gothic-text-secondary);
}
.spec-card__input {
  width: 280px;
}
.spec-empty {
  padding: 24px 0;
  border: 1px dashed var(--gothic-border-dark);
  border-radius: 8px;
  text-align: center;
  font-size: 13px;
  color: var(--gothic-text-secondary);
}
.spec-add-form {
  width: 100%;
}
.spec-add-form__actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 12px;
}
</style>
