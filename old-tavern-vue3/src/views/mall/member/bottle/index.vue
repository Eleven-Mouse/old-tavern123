<template>
  <ContentWrap title="存酒管理">
    <el-alert title="线下核实付款后登记存酒；取酒前请核对本人身份及实物。已到期存酒请线下处理。" type="info" :closable="false" />
    <el-alert v-if="pending" class="mt-12px" type="warning" :closable="false" title="上次提交结果待核对，请重试原请求；确认流水及实物前不要重复办理。" />
    <el-form class="mt-16px" inline @submit.prevent="search">
      <el-form-item label="会员编号"><el-input v-model="keyword" placeholder="输入完整或部分编号" clearable /></el-form-item>
      <el-button native-type="submit" type="primary" :loading="busy" :disabled="!!pending">搜索</el-button>
    </el-form>
    <el-table :data="members" empty-text="请输入会员编号搜索">
      <el-table-column label="头像" width="80"><template #default="{ row }"><el-avatar :src="row.avatar" /></template></el-table-column>
      <el-table-column label="名称"><template #default="{ row }">{{ row.nickname || '未设置昵称' }}</template></el-table-column>
      <el-table-column prop="memberCode" label="会员编号" /><el-table-column label="手机号"><template #default="{ row }">{{ row.mobile || '未绑定手机号' }}</template></el-table-column>
      <el-table-column label="操作"><template #default="{ row }"><el-button link type="primary" :disabled="!!pending" @click="select(row)">选择</el-button></template></el-table-column>
    </el-table>
  </ContentWrap>
  <ContentWrap v-if="member" :title="`当前会员：${member.nickname || '未设置昵称'} · ${member.memberCode}`">
    <el-button type="primary" :disabled="!!pending" @click="openCreate">新增存酒</el-button>
    <el-button v-if="pending" type="warning" :loading="busy" @click="submitPending">重试原请求</el-button>
    <el-button v-if="pending" :disabled="busy" @click="resolvePending">已核对，解除待确认</el-button>
    <el-table v-loading="loading" :data="items">
      <el-table-column label="照片" width="100"><template #default="{ row }"><el-image v-if="photoLists[row.id]?.length" :src="photoLists[row.id][0]" fit="cover" class="bottle-photo" :preview-src-list="photoLists[row.id]" preview-teleported /><span v-else>图片加载中</span></template></el-table-column>
      <el-table-column prop="name" label="酒品" /><el-table-column prop="specification" label="规格" />
      <el-table-column prop="initialQuantity" label="初始瓶数" /><el-table-column prop="remainingQuantity" label="剩余瓶数" />
      <el-table-column label="到期时间" min-width="170"><template #default="{ row }">{{ time(row.expireTime) }} <el-tag v-if="row.expired" type="danger">已到期</el-tag></template></el-table-column>
      <el-table-column prop="remark" label="备注" /><el-table-column prop="operatorId" label="登记人 ID" />
      <el-table-column label="登记时间" min-width="170"><template #default="{ row }">{{ time(row.createTime) }}</template></el-table-column>
      <el-table-column label="操作" width="160"><template #default="{ row }"><el-button link @click="openHistory(row)">取酒记录</el-button><el-button link type="primary" :disabled="!!pending || row.expired || !row.remainingQuantity" @click="openWithdraw(row)">登记取出</el-button></template></el-table-column>
    </el-table>
    <Pagination v-if="total" v-model:page="page" :limit="10" :total="total" @pagination="load" />
  </ContentWrap>
  <el-dialog v-model="createVisible" title="新增存酒" width="560px" :close-on-click-modal="false">
    <el-form label-width="100px" :disabled="busy || !!pending">
      <el-form-item label="酒品名称" required><el-input v-model="form.name" maxlength="100" /></el-form-item>
      <el-form-item label="规格" required><el-input v-model="form.specification" maxlength="100" placeholder="例如 700ml/瓶" /></el-form-item>
      <el-form-item label="存入瓶数" required><el-input-number v-model="form.quantity" :min="1" :max="10000" :precision="0" /> 瓶</el-form-item>
      <el-form-item label="存酒照片" required>
        <el-upload v-model:file-list="uploadFiles" action="#" list-type="picture-card" multiple accept="image/*" :http-request="httpRequest" :before-upload="beforeUpload" :on-error="uploadError">
          <span>上传</span>
        </el-upload>
        <div>可选择多张，每张小于 5 MB、最多 2500 万像素；暂支持 JPEG 和 PNG 图片内容</div>
      </el-form-item>
      <el-form-item label="到期时间" required><el-date-picker v-model="form.expireTime" type="datetime" format="YYYY-MM-DD HH:00" value-format="YYYY-MM-DD HH:00" placeholder="选择到期整点" /></el-form-item>
      <el-form-item label="备注" required><el-input v-model="form.remark" type="textarea" maxlength="500" show-word-limit /></el-form-item>
    </el-form>
    <template #footer><el-button @click="createVisible = false">关闭</el-button><el-button type="primary" :loading="busy" :disabled="!!pending" @click="beginCreate">确认登记</el-button></template>
  </el-dialog>
  <el-dialog v-model="withdrawVisible" title="登记取出" width="480px" :close-on-click-modal="false">
    <p>{{ selected?.name }} · 剩余 {{ selected?.remainingQuantity }} 瓶</p>
    <el-input-number v-model="quantity" :min="1" :max="selected?.remainingQuantity || 1" :precision="0" :disabled="!!pending" /> 瓶
    <template #footer><el-button @click="withdrawVisible = false">关闭</el-button><el-button type="primary" :loading="busy" :disabled="!!pending" @click="beginWithdraw">确认取出</el-button></template>
  </el-dialog>
  <el-dialog v-model="historyVisible" title="取酒记录" width="600px">
    <el-table :data="logs"><el-table-column prop="quantity" label="取出瓶数" /><el-table-column prop="operatorId" label="操作人 ID" /><el-table-column label="操作时间"><template #default="{ row }">{{ time(row.createTime) }}</template></el-table-column></el-table>
    <Pagination v-if="logTotal" v-model:page="logPage" :limit="10" :total="logTotal" @pagination="loadHistory" />
  </el-dialog>
</template>
<script setup lang="ts">
import type { UploadFile, UploadProps } from 'element-plus'
import { useUpload } from '@/components/UploadFile/src/useUpload'
import { formatDate } from '@/utils/formatTime'
import { useUserStore } from '@/store/modules/user'
import * as Api from '@/api/member/bottle'

defineOptions({ name: 'MemberBottleStorage' })
type Pending = { kind: 'create'; data: Api.Create; member: Api.Member } | { kind: 'create-v2'; data: Api.CreateWithPhotos; member: Api.Member } | { kind: 'withdraw'; data: Api.Withdraw; member: Api.Member }
const message = useMessage(), user = useUserStore()
const key = `bottle-pending-${user.getUser.id}`
const pending = ref<Pending | null>(null), keyword = ref(''), members = ref<Api.Member[]>([]), member = ref<Api.Member | null>(null)
const items = ref<Api.Bottle[]>([]), total = ref(0), page = ref(1), busy = ref(false), loading = ref(false)
const createVisible = ref(false), withdrawVisible = ref(false), historyVisible = ref(false), selected = ref<Api.Bottle | null>(null)
const logs = ref<Api.Withdrawal[]>([]), logTotal = ref(0), logPage = ref(1), quantity = ref(1)
const form = reactive({ name: '', specification: '', quantity: 1, expireTime: '', remark: '' })
const photoLists = ref<Record<number, string[]>>({}), uploadFiles = ref<UploadFile[]>([])
const { httpRequest } = useUpload()
const beforeUpload: UploadProps['beforeUpload'] = file => { if (!file.type.startsWith('image/') || file.size >= 5 * 1024 * 1024) { message.warning('请选择小于 5 MB 的图片'); return false } return true }
const uploadError = () => message.error('图片上传失败，请删除失败的图片后重试')
const time = (value: number) => value ? formatDate(new Date(value), 'YYYY-MM-DD HH:mm') : '—'
try { const saved = localStorage.getItem(key); if (saved) { pending.value = JSON.parse(saved); member.value = pending.value!.member } } catch { message.error('无法读取待核对请求，请检查浏览器存储') }
const search = async () => { if (!keyword.value.trim()) return; busy.value = true; try { members.value = await Api.searchMembers(keyword.value.trim()) } finally { busy.value = false } }
const load = async () => { if (!member.value) return; const id = member.value.id; loading.value = true; try { const result = await Api.list(id, page.value); if (member.value?.id !== id) return; items.value = result.list; total.value = result.total; photoLists.value = {}; await Promise.all(result.list.map(async row => { const photos = await Api.listPhotos(id, row.id); if (member.value?.id === id) photoLists.value[row.id] = photos.map(photo => photo.url) })) } finally { loading.value = false } }
const select = (row: Api.Member) => { member.value = row; page.value = 1; void load() }
const openCreate = () => { Object.assign(form, { name: '', specification: '', quantity: 1, expireTime: '', remark: '' }); uploadFiles.value = []; createVisible.value = true }
const openWithdraw = (row: Api.Bottle) => { selected.value = row; quantity.value = 1; withdrawVisible.value = true }
const openHistory = (row: Api.Bottle) => { selected.value = row; logPage.value = 1; historyVisible.value = true; void loadHistory() }
const loadHistory = async () => { if (!member.value || !selected.value) return; const result = await Api.history(member.value.id, selected.value.id, logPage.value); logs.value = result.list; logTotal.value = result.total }
const savePending = (value: Pending) => { localStorage.setItem(key, JSON.stringify(value)); pending.value = value }
const beginCreate = async () => {
  if (uploadFiles.value.some(file => file.status !== 'success')) return message.warning('请等待图片上传完成，或删除上传失败的图片')
  const photos = uploadFiles.value.map(file => (file.response as { data?: string })?.data).filter((url): url is string => !!url)
  if (!member.value || !form.name.trim() || !form.specification.trim() || !photos.length || !form.expireTime || !form.remark.trim() || !Number.isInteger(form.quantity) || form.quantity < 1) return message.warning('请完整填写存酒信息')
  await message.confirm('请确认已线下核实付款及会员身份，确定登记存酒？')
  savePending({ kind: 'create-v2', member: member.value, data: { ...form, photos, memberId: member.value.id, requestId: crypto.randomUUID().replace(/-/g, '') } }); await submitPending()
}
const beginWithdraw = async () => {
  if (!member.value || !selected.value || !Number.isInteger(quantity.value) || quantity.value < 1 || quantity.value > selected.value.remainingQuantity) return message.warning('请填写有效的取出瓶数')
  await message.confirm(`请核对会员与实物，确认登记取出 ${quantity.value} 瓶？`)
  savePending({ kind: 'withdraw', member: member.value, data: { memberId: member.value.id, storageId: selected.value.id, quantity: quantity.value, requestId: crypto.randomUUID().replace(/-/g, '') } }); await submitPending()
}
const submitPending = async () => {
  if (!pending.value || busy.value) return
  busy.value = true
  try {
    if (pending.value.kind === 'create') await Api.create(pending.value.data); else if (pending.value.kind === 'create-v2') await Api.createWithPhotos(pending.value.data); else await Api.withdraw(pending.value.data)
    localStorage.removeItem(key); pending.value = null; createVisible.value = false; withdrawVisible.value = false; message.success('登记成功'); await load()
  } catch { message.warning('提交结果未确认，请核对后重试原请求') } finally { busy.value = false }
}
const resolvePending = async () => {
  await message.confirm('请先核对该会员存酒、取酒流水和现场实物。解除后才可发起新操作，确定已核对？')
  localStorage.removeItem(key); pending.value = null; createVisible.value = false; withdrawVisible.value = false; await load()
}
if (member.value) void load()
</script>
<style scoped>.bottle-photo { width: 60px; height: 60px; }</style>
