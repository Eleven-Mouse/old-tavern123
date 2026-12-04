<template>
  <el-dialog
    v-model="visible"
    :title="`出品资料 · ${name}`"
    width="720px"
    :close-on-click-modal="false"
  >
    <el-form v-if="form" label-position="top" v-loading="loading">
      <el-form-item label="主要配料"
        ><el-input v-model="form.ingredients" type="textarea" maxlength="500" show-word-limit
      /></el-form-item>
      <el-form-item label="配料图片"
        ><UploadImgs v-model="form.ingredientImages" :limit="9" width="90px" height="90px"
      /></el-form-item>
      <el-form-item label="调制图片（按步骤顺序上传）"
        ><UploadImgs v-model="form.processImages" :limit="9" width="90px" height="90px"
      /></el-form-item>
      <el-form-item label="调制步骤（每行一步，与图片顺序对应）"
        ><el-input
          v-model="form.steps"
          type="textarea"
          :rows="7"
          maxlength="4000"
          show-word-limit
          placeholder="每行填写一个真实调制步骤；可仅提供文字"
      /></el-form-item>
    </el-form>
    <template #footer
      ><el-button @click="visible = false">取消</el-button
      ><el-button type="primary" :loading="loading" :disabled="!form" @click="save"
        >保存</el-button
      ></template
    >
  </el-dialog>
</template>
<script setup lang="ts">
import { UploadImgs } from '@/components/UploadFile'
import { getPreparation, savePreparation, type Preparation } from '@/api/mall/product/preparation'
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const name = ref('')
const form = ref<Preparation>()
const open = async (id: number, title: string) => {
  visible.value = true
  loading.value = true
  name.value = title
  form.value = undefined
  try {
    form.value = await getPreparation(id)
  } finally {
    loading.value = false
  }
}
const save = async () => {
  if (!form.value) return
  loading.value = true
  try {
    await savePreparation(form.value)
    message.success('出品资料已保存')
    visible.value = false
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>
