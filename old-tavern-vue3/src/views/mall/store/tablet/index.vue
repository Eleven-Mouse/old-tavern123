<template>
  <ContentWrap>
    <div class="page-heading">
      <div><h2>平板设备</h2><p>管理吧台展示设备及其访问凭证，平板仅用于只读展示。</p></div>
      <div class="actions">
        <el-button @click="openProduction">打开出品屏</el-button>
        <el-button
          type="primary"
          :disabled="loading || !!loadError || shops.length !== 1"
          @click="createVisible = true"
          >添加设备</el-button
        >
      </div>
    </div>
    <el-alert v-if="loadError" :title="loadError" type="error" :closable="false" show-icon>
      <el-button link type="primary" @click="load">重新加载</el-button>
    </el-alert>
    <el-alert
      v-else-if="!loading && shops.length !== 1"
      title="店铺关联异常，请先检查店铺配置后再添加设备。"
      type="warning"
      :closable="false"
    />
    <div class="list-heading"
      ><h3
        >设备列表 <span>{{ devices.length }} 台</span></h3
      ><el-button :loading="loading" @click="load">刷新列表</el-button></div
    >
    <el-table v-loading="loading" :data="devices" empty-text="暂无设备，点击「添加设备」开始配对">
      <el-table-column prop="name" label="设备名称" min-width="150" />
      <el-table-column label="设备码" min-width="230"
        ><template #default="{ row }">
          <div class="device-code"
            ><el-tooltip :content="row.deviceCode"
              ><code
                >{{ row.deviceCode.slice(0, 8) }}…{{ row.deviceCode.slice(-4) }}</code
              ></el-tooltip
            ><el-button link type="primary" @click="copyValue(row.deviceCode)">复制</el-button></div
          >
        </template></el-table-column
      >
      <el-table-column label="凭证状态" min-width="150"
        ><template #default="{ row }"
          ><el-tag :type="row.revoked || isExpired(row.expires) ? 'info' : 'success'">{{
            row.revoked ? '已撤销 / 待配对' : isExpired(row.expires) ? '凭证已过期' : '已启用'
          }}</el-tag></template
        ></el-table-column
      >
      <el-table-column label="凭证有效至" min-width="180"
        ><template #default="{ row }">{{
          row.revoked ? '—' : formatTime(row.expires)
        }}</template></el-table-column
      >
      <el-table-column label="操作" width="100"
        ><template #default="{ row }"
          ><el-button link type="danger" :disabled="revoking !== undefined" @click="disable(row.id)"
            >撤销</el-button
          ></template
        ></el-table-column
      >
    </el-table>
    <div class="page-footer"
      ><span>凭证已启用不代表设备当前在线。重新配对或撤销会使旧凭证失效。</span></div
    >

    <el-dialog
      v-model="createVisible"
      title="添加平板设备"
      width="min(480px, 92vw)"
      :close-on-click-modal="!creating"
      :close-on-press-escape="!creating"
      :show-close="!creating"
    >
      <p class="dialog-hint">为设备起一个容易辨认的名称，生成后在平板出品屏完成配对。</p>
      <el-form label-position="top" @submit.prevent="create">
        <el-form-item label="设备名称"
          ><el-input
            v-model="deviceName"
            maxlength="50"
            show-word-limit
            placeholder="例如：吧台平板"
            :disabled="creating"
        /></el-form-item>
        <p class="dialog-hint">关联店铺：{{ shops[0]?.name || '未关联' }}</p>
        <el-button type="primary" native-type="submit" :loading="creating">生成配对码</el-button>
      </el-form>
    </el-dialog>

    <section v-if="pairing" class="pairing-panel" aria-label="设备配对凭据">
      <div class="page-heading"
        ><div
          ><h3>在平板上完成配对 · {{ pairing.name }}</h3
          ><p>① 打开平板出品屏　② 复制并填写两项凭据　③ 点击进入出品屏</p></div
        ><el-tag :type="remaining > 0 ? 'warning' : 'info'">{{
          remaining > 0 ? `剩余 ${countdown}` : '配对码已到期'
        }}</el-tag></div
      >
      <div class="credential"
        ><span>设备码</span><code>{{ pairing.deviceCode }}</code
        ><el-button @click="copyValue(pairing.deviceCode)">复制</el-button></div
      >
      <div class="credential"
        ><span>配对码</span
        ><code class="pairing-code">{{ revealCode ? groupedCode : '•••• •••• •••• ••••' }}</code
        ><div class="actions"
          ><el-button :disabled="remaining <= 0" @click="revealCode = !revealCode">{{
            revealCode ? '隐藏' : '显示'
          }}</el-button
          ><el-button :disabled="remaining <= 0" @click="copyPairing">复制</el-button></div
        ></div
      >
      <p class="dialog-hint"
        >有效至 {{ formatTime(pairing.expires) }}，成功使用一次后失效。请勿分享给无关人员。</p
      >
      <p v-if="remaining <= 0" role="status"
        >配对码已到期。如尚未配对，可在设备列表撤销该设备的待配对凭据，再添加设备生成新凭据。</p
      >
      <el-button type="primary" plain @click="openProduction">打开出品屏</el-button>
    </section>
  </ContentWrap>
</template>
<script setup lang="ts" name="StoreTablet">
import dayjs from 'dayjs'
import { useClipboard, useNow } from '@vueuse/core'
import * as Api from '@/api/mall/store/tablet'
import { getShopList, type ShopVO } from '@/api/mall/store/shop'
import router from '@/router'
const message = useMessage()
const { copy } = useClipboard({ legacy: true })
const now = useNow({ interval: 1000 })
const devices = ref<Api.Device[]>([])
const shops = ref<ShopVO[]>([])
const loading = ref(false)
const loadError = ref('')
const creating = ref(false)
const createVisible = ref(false)
const revoking = ref<number>()
const deviceName = ref('吧台平板')
const revealCode = ref(false)
const pairing = ref<Api.Pairing & { deviceCode: string; name: string }>()
const remaining = computed(() =>
  pairing.value
    ? Math.max(0, Math.ceil((dayjs(pairing.value.expires).valueOf() - now.value.getTime()) / 1000))
    : 0
)
const countdown = computed(
  () =>
    `${String(Math.floor(remaining.value / 60)).padStart(2, '0')}:${String(remaining.value % 60).padStart(2, '0')}`
)
watch(remaining, (seconds) => {
  if (seconds === 0) revealCode.value = false
})
const groupedCode = computed(() => pairing.value?.pairingCode.match(/.{1,4}/g)?.join(' ') || '')
const formatTime = (value?: string) => (value ? dayjs(value).format('YYYY-MM-DD HH:mm:ss') : '—')
const isExpired = (value?: string) => !!value && dayjs(value).valueOf() <= now.value.getTime()
const copyValue = async (value: string) => {
  try {
    await copy(value)
    message.success('已复制')
  } catch {
    message.error('复制失败，请手动选择并复制')
  }
}
const copyPairing = () => {
  if (pairing.value && remaining.value > 0) void copyValue(pairing.value.pairingCode)
}
const load = async () => {
  if (loading.value) return
  loading.value = true
  loadError.value = ''
  try {
    ;[devices.value, shops.value] = await Promise.all([Api.listActive(), getShopList()])
  } catch {
    loadError.value = '设备列表加载失败，请重试'
  } finally {
    loading.value = false
  }
}
const create = async () => {
  if (creating.value) return
  if (!deviceName.value.trim()) return message.warning('请填写设备名称')
  if (shops.value.length !== 1) return message.warning('店铺关联异常，请检查配置')
  creating.value = true
  try {
    const deviceCode = crypto.randomUUID()
    const name = deviceName.value.trim()
    const data = await Api.pair({ name, shopId: shops.value[0].id, deviceCode })
    pairing.value = { ...data, deviceCode, name }
    revealCode.value = false
    createVisible.value = false
    await load()
  } catch {
    message.error('生成配对码失败，请重试')
  } finally {
    creating.value = false
  }
}
const disable = async (id: number) => {
  if (revoking.value !== undefined) return
  try {
    await message.confirm('撤销后该平板不能继续读取订单，未使用的配对码也将失效。确认撤销？')
  } catch {
    return
  }
  revoking.value = id
  try {
    await Api.revoke(id)
    if (devices.value.find((device) => device.id === id)?.deviceCode === pairing.value?.deviceCode)
      pairing.value = undefined
    devices.value = devices.value.filter((device) => device.id !== id)
    message.success('设备凭证已撤销')
    await load()
  } catch {
    message.error('撤销失败，请重试')
  } finally {
    revoking.value = undefined
  }
}
const openProduction = () => window.open(router.resolve('/tablet/production').href, '_blank', 'noopener')
onMounted(load)
</script>
<style scoped lang="scss">
.page-heading,
.list-heading,
.page-footer,
.actions,
.device-code {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.page-heading {
  flex-wrap: wrap;
  margin-bottom: 24px;
}
h2,
h3 {
  margin: 0;
}
p,
.page-footer {
  color: var(--el-text-color-secondary);
  line-height: 1.7;
}
.list-heading {
  margin: 24px 0 16px;
}
.list-heading span {
  margin-left: 8px;
  font-size: 14px;
  font-weight: normal;
  color: var(--el-text-color-secondary);
}
.actions {
  flex-wrap: wrap;
  justify-content: flex-start;
}
.actions :deep(.el-button + .el-button) {
  margin-left: 0;
}
.device-code {
  justify-content: flex-start;
}
code {
  font-family: ui-monospace, SFMono-Regular, Consolas, monospace;
  overflow-wrap: anywhere;
}
.page-footer {
  margin-top: 16px;
  flex-wrap: wrap;
  font-size: 13px;
}
.pairing-panel {
  margin-top: 24px;
  padding: 24px;
  border: 1px solid var(--el-color-primary-light-5);
  border-radius: 8px;
  background: var(--el-fill-color-light);
}
.credential {
  display: grid;
  grid-template-columns: 64px minmax(0, 1fr) auto;
  align-items: center;
  gap: 16px;
  padding: 16px 0;
  border-top: 1px solid var(--el-border-color);
}
.pairing-code {
  font-size: 22px;
  letter-spacing: 1px;
}
.dialog-hint {
  font-size: 14px;
}
@media (max-width: 600px) {
  .credential {
    grid-template-columns: 1fr;
    gap: 8px;
  }
  .pairing-panel {
    padding: 16px;
  }
}
</style>
