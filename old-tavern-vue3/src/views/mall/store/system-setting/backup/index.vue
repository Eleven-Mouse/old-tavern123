<template>
  <ContentWrap>
    <el-alert title="恢复会覆盖整库数据，须停业并由管理员启用隔离维护环境。自动备份不能代替恢复演练。" type="error" :closable="false" class="mb-16px" />
    <el-descriptions v-if="status" :column="2" border class="mb-16px">
      <el-descriptions-item label="自动备份">{{ status.enabled ? '已启用' : '未启用，请配置后重启服务' }}</el-descriptions-item>
      <el-descriptions-item label="下次计划">{{ status.nextRun ? formatDate(new Date(status.nextRun)) : '暂无计划' }}（北京时间）</el-descriptions-item>
      <el-descriptions-item label="保留策略">普通备份 {{ status.retentionDays }} 天，保留最近成功一份；恢复前副本单独保留</el-descriptions-item>
      <el-descriptions-item label="运行状态">{{ status.running ? '正在执行，请等待' : '空闲' }}</el-descriptions-item>
      <el-descriptions-item label="最近成功">{{ lastSuccess ? formatDate(new Date(lastSuccess.finishedAt)) : '尚无成功记录' }}</el-descriptions-item>
      <el-descriptions-item label="异机副本">尚未配置，不具备异机灾备能力</el-descriptions-item>
    </el-descriptions>
    <el-alert v-if="failure" :title="`最近失败：${failure.error}；请到运营提醒登记处理结果。`" type="warning" :closable="false" class="mb-16px" />
    <el-button type="primary" :loading="creating" :disabled="busy" v-hasPermi="['system:backup:create']" @click="createBackup">立即备份</el-button>
    <el-button :disabled="loading" @click="refresh">刷新状态</el-button>
  </ContentWrap>
  <ContentWrap>
    <el-table v-loading="loading" :data="list">
      <el-table-column label="备份文件" prop="name" min-width="300" />
      <el-table-column label="来源" width="130"><template #default="{ row }">{{ sourceText(row.source) }}</template></el-table-column>
      <el-table-column label="大小" width="130"><template #default="{ row }">{{ formatSize(row.size) }}</template></el-table-column>
      <el-table-column label="完成时间" width="190"><template #default="{ row }">{{ formatDate(row.createTime) }}</template></el-table-column>
      <el-table-column label="文件校验" width="140"><template #default="{ row }">{{ row.verified ? 'SHA-256通过' : '校验失败' }}</template></el-table-column>
      <el-table-column label="操作" width="120"><template #default="{ row }"><el-button link type="danger" :disabled="busy || !row.verified" v-hasPermi="['system:backup:restore']" @click="restoreBackup(row.name)">恢复</el-button></template></el-table-column>
    </el-table>
    <el-table v-if="status?.history.length" :data="status.history" class="mt-16px">
      <el-table-column label="执行记录" prop="name" min-width="300" />
      <el-table-column label="状态" prop="status" width="130" />
      <el-table-column label="脱敏说明" prop="error" min-width="260" />
    </el-table>
  </ContentWrap>
</template>
<script setup lang="ts" name="SystemSettingBackup">
import { formatDate } from '@/utils/formatTime'
import * as Api from '@/api/mall/store/databaseBackup'
const message = useMessage()
const loading = ref(false), creating = ref(false), restoring = ref(false)
const list = ref<Api.BackupFile[]>([]), status = ref<Api.BackupStatus>()
const busy = computed(() => creating.value || restoring.value || !!status.value?.running)
const lastSuccess = computed(() => status.value?.history.find(r => r.status === 'SUCCESS' && r.source !== 'RESTORE' && !r.deleted))
const failure = computed(() => status.value?.history.find(r => r.status === 'FAILED'))
const sourceText = (source: string) => ({ MANUAL: '手动', AUTO: '自动', BEFORE_RESTORE: '恢复前安全副本' })[source] || source
const formatSize = (size: number) => `${(size / 1024 / 1024).toFixed(2)} MB`
let timer: ReturnType<typeof setTimeout> | undefined
let active = false
let epoch = 0
const refresh = async () => {
  if (loading.value) return
  loading.value = true
  try { const [files, state] = await Promise.all([Api.getList(), Api.getStatus()]); list.value = files; status.value = state }
  finally { loading.value = false }
}
const poll = async (generation: number) => {
  try { await refresh() } catch { /* 请求层已展示错误，下一轮继续获取。 */ }
  if (active && generation === epoch) timer = setTimeout(() => poll(generation), 10000)
}
const stop = () => { active = false; epoch++; if (timer) clearTimeout(timer); timer = undefined }
const start = () => { if (!active) { active = true; void poll(++epoch) } }
onMounted(start); onActivated(start); onDeactivated(stop); onBeforeUnmount(stop)
const createBackup = async () => {
  if (busy.value) return
  creating.value = true
  try { await Api.create(); message.success('备份完成，文件完整性校验通过'); await refresh() }
  finally { creating.value = false }
}
const restoreBackup = async (fileName: string) => {
  if (busy.value) return
  try {
    const { value } = await ElMessageBox.prompt(`目标文件：${fileName}。恢复将覆盖当前数据库及新增订单；必须先停业、核对目标环境和最新备份。请输入“恢复”继续：`, '整库覆盖风险', { confirmButtonText: '确认目标并恢复', cancelButtonText: '取消', inputPattern: /^恢复$/, inputErrorMessage: '请输入“恢复”确认' })
    restoring.value = true
    await Api.restore(fileName, value)
    message.success('数据库已恢复，请完成一致性核验后再营业')
    await refresh()
  } catch {} finally { restoring.value = false }
}
</script>
