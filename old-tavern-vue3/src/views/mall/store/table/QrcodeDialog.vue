<template>
  <Dialog v-model="dialogVisible" :title="`桌码 · ${table?.tableCode ?? ''}`" width="460px">
    <div v-loading="loading" class="qrcode-panel">
      <div class="qrcode-panel__meta"
        ><span>{{ table?.areaName || '未分区' }}</span
        ><strong>{{ table?.tableCode }}</strong
        ><small>请将此码张贴在对应桌台</small></div
      >
      <div class="qrcode-panel__image">
        <img v-if="qrcodeBase64" :src="qrcodeBase64" alt="桌码" />
        <template v-else-if="!loading && qrcodeLoaded"
          ><Qrcode
            :key="h5Url"
            :text="h5Url"
            :width="260"
            tag="canvas"
            @done="h5Image = $event"
          /><span class="qrcode-panel__fallback">小程序码不可用，已使用 H5 点单链接</span></template
        >
        <span v-else-if="!loading" class="qrcode-panel__fallback">桌码获取失败，请重新打开后重试</span>
      </div>
      <p class="qrcode-panel__tip"
        ><Icon icon="ep:info-filled" />重置后原桌码立即失效，请重新打印并张贴。</p
      >
    </div>
    <template #footer>
      <el-button :disabled="loading || resetLoading || !printImage" @click="handlePrint"
        ><Icon icon="ep:printer" />打印桌码</el-button
      >
      <el-button
        type="warning"
        :disabled="loading"
        :loading="resetLoading"
        @click="handleReset"
        v-hasPermi="['store:table:qrcode']"
        >重置桌码</el-button
      >
      <el-button type="primary" @click="dialogVisible = false">完成</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import * as TableApi from '@/api/mall/store/table'
import { Qrcode } from '@/components/Qrcode'

const message = useMessage()
const dialogVisible = ref(false)
const loading = ref(false)
const resetLoading = ref(false)
const table = ref<TableApi.TableVO>()
const qrcodeBase64 = ref('')
const h5Image = ref('')
const qrcodeLoaded = ref(false)
const printImage = computed(() => qrcodeBase64.value || h5Image.value)
const applyQrcode = (qrcode: TableApi.TableQrcodeVO) => {
  if (table.value) table.value.qrToken = qrcode.qrToken
  qrcodeBase64.value = qrcode.qrcodeBase64 ? `data:image/png;base64,${qrcode.qrcodeBase64}` : ''
}
const h5Url = computed(
  () => `${window.location.origin}/h5/#/pages/menu/menu?qrToken=${table.value?.qrToken ?? ''}`
)
const loadQrcode = async () => {
  if (!table.value) return
  loading.value = true
  qrcodeLoaded.value = false
  h5Image.value = ''
  try {
    const qrcode = await TableApi.getTableQrcode(table.value.id)
    if (!qrcode.qrToken) throw new Error('桌码令牌为空')
    applyQrcode(qrcode)
    qrcodeLoaded.value = true
  } catch {
    qrcodeBase64.value = ''
  } finally {
    loading.value = false
  }
}
const open = async (row: TableApi.TableVO) => {
  dialogVisible.value = true
  table.value = { ...row }
  qrcodeBase64.value = ''
  h5Image.value = ''
  await loadQrcode()
}
defineExpose({ open })
const handlePrint = () => {
  if (!printImage.value) return
  const win = window.open('', '_blank')
  if (!win) return message.error('浏览器拦截了打印窗口，请允许弹出窗口')
  win.document.title = `桌码 - ${table.value?.tableCode ?? ''}`
  win.document.body.style.cssText = 'text-align:center;font-family:Arial;padding:24px'
  const title = win.document.createElement('h1')
  title.textContent = table.value?.tableCode ?? ''
  const description = win.document.createElement('p')
  description.textContent = `${table.value?.areaName ?? ''} · 扫码点单`
  const image = win.document.createElement('img')
  image.width = 300
  image.height = 300
  image.onload = () => {
    win.focus()
    win.print()
  }
  image.onerror = () => message.error('桌码图片加载失败，请重新生成')
  win.document.body.append(title, description, image)
  image.src = printImage.value
}
const emit = defineEmits(['success'])
const handleReset = async () => {
  if (!table.value) return
  await message.confirm('重置后原桌码立即失效，需重新打印张贴，确认重置？')
  resetLoading.value = true
  try {
    table.value.qrToken = await TableApi.resetQrcode(table.value.id)
    qrcodeBase64.value = ''
    h5Image.value = ''
    emit('success')
    message.success('桌码已重置')
    await loadQrcode()
  } finally {
    resetLoading.value = false
  }
}
</script>
<style scoped>
.qrcode-panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 4px 0 12px;
}
.qrcode-panel__meta {
  display: grid;
  gap: 2px;
  width: 100%;
  text-align: center;
}
.qrcode-panel__meta span {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.qrcode-panel__meta strong {
  color: #173f5f;
  font-size: 28px;
}
.qrcode-panel__meta small {
  color: var(--el-text-color-secondary);
}
.qrcode-panel__image {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 280px;
  margin: 14px 0;
  padding: 10px;
  border-radius: 16px;
  background: #f3f9fc;
}
.qrcode-panel__image img {
  width: 260px;
  height: 260px;
  mix-blend-mode: multiply;
}
.qrcode-panel__fallback {
  max-width: 260px;
  margin-top: 8px;
  color: var(--el-color-warning);
  font-size: 12px;
  text-align: center;
}
.qrcode-panel__tip {
  display: flex;
  align-items: center;
  gap: 5px;
  margin: 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
</style>
