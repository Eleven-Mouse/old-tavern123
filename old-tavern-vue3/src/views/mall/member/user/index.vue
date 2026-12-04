<template>
  <div class="member-workbench">
    <div class="member-heading"
      ><div><h1>会员列表</h1><p>找到会员，了解偏好，维护每一次到店服务。</p></div
      ><el-button v-hasPermi="['member:tag:query']" @click="tagCatalogVisible = true"
        ><Icon icon="ep:collection-tag" class="mr-5px" />标签管理</el-button
      ></div
    >
    <ContentWrap>
      <el-form
        ref="queryFormRef"
        :model="queryParams"
        label-position="top"
        @submit.prevent="handleQuery"
      >
        <div class="member-search">
          <el-form-item label="会员昵称" prop="nickname"
            ><el-input v-model="queryParams.nickname" placeholder="输入会员昵称" clearable
          /></el-form-item>
          <el-form-item label="手机号码" prop="phone"
            ><el-input v-model="queryParams.phone" placeholder="输入完整或部分号码" clearable
          /></el-form-item>
          <div class="search-actions"
            ><el-button type="primary" native-type="submit"
              ><Icon icon="ep:search" class="mr-5px" />查询</el-button
            ><el-button @click="resetQuery">重置</el-button
            ><el-button link type="primary" @click="showFilters = !showFilters"
              >{{ showFilters ? '收起筛选' : '更多筛选'
              }}<Icon
                :icon="showFilters ? 'ep:arrow-up' : 'ep:arrow-down'"
                class="ml-5px" /></el-button
          ></div>
        </div>
        <div v-show="showFilters" class="advanced-search">
          <el-form-item label="会员等级"
            ><el-select v-model="queryParams.levelId" clearable placeholder="全部等级"
              ><el-option
                v-for="level in levels"
                :key="level.id"
                :label="level.name"
                :value="level.id" /></el-select
          ></el-form-item>
          <el-form-item v-if="checkPermi(['member:tag:query'])" label="会员标签"
            ><el-select v-model="queryParams.tag" clearable filterable placeholder="选择标签"
              ><el-option
                v-for="tag in tagFilterOptions"
                :key="tag"
                :label="tag"
                :value="tag" /></el-select
          ></el-form-item>
          <el-form-item label="注册时间" prop="createTime"
            ><el-date-picker
              v-model="queryParams.createTime"
              value-format="YYYY-MM-DD HH:mm:ss"
              type="daterange"
              start-placeholder="开始日期"
              end-placeholder="结束日期"
              :default-time="[new Date(2000, 0, 1, 0, 0, 0), new Date(2000, 0, 1, 23, 59, 59)]"
              class="!w-full"
          /></el-form-item>
          <el-form-item label="资格提醒"
            ><el-checkbox v-model="queryParams.expiring">仅看 7 天内到期</el-checkbox></el-form-item
          >
        </div>
      </el-form>
    </ContentWrap>
    <ContentWrap>
      <div class="member-toolbar"
        ><div
          ><strong>全部会员</strong
          ><span class="member-muted ml-12px">{{
            loading ? '正在查询…' : listError ? '查询未完成' : `共 ${total} 位`
          }}</span></div
        ><el-button v-hasPermi="['member:user:create']" type="primary" @click="openForm('create')"
          ><Icon icon="ep:plus" class="mr-5px" />新增会员</el-button
        ></div
      >
      <el-alert
        v-if="listError"
        title="会员列表加载失败，请重试。"
        type="error"
        :closable="false"
        class="mb-16px"
        ><el-button link @click="getList">重新加载</el-button></el-alert
      >
      <el-table v-loading="loading" :data="list" row-key="id">
        <el-table-column label="会员" min-width="240" fixed="left"
          ><template #default="{ row }"
            ><div class="member-identity"
              ><el-avatar :size="42" :src="row.avatar || undefined"
                ><Icon icon="ep:user" /></el-avatar
              ><div class="identity-text"
                ><div class="member-name">{{ row.nickname || '未设置昵称' }}</div
                ><div class="member-muted member-code">{{ row.memberCode || `ID ${row.id}` }}</div
                ><div class="member-muted">{{ row.mobile || '未绑定手机号' }}</div></div
              ></div
            ></template
          ></el-table-column
        >
        <el-table-column label="会员资格" min-width="190"
          ><template #default="{ row }"
            ><el-tag effect="plain">{{ row.levelName }}</el-tag
            ><span class="ml-8px">{{
              Number(row.discount) === 1 ? '无折扣' : `${Number(row.discount) * 10} 折`
            }}</span
            ><div class="member-muted mt-8px">{{
              row.expireTime
                ? `到期：${row.expireTime.slice(0, 10)}`
                : row.levelId
                  ? '长期有效'
                  : '基础资格'
            }}</div></template
          ></el-table-column
        >
        <el-table-column label="可用权益" min-width="175"
          ><template #default="{ row }"
            ><div
              >赠送额度
              <strong
                >¥{{ row.giftRemain == null ? '—' : Number(row.giftRemain).toFixed(2) }}</strong
              ></div
            ><div class="member-muted mt-8px">兑礼积分 {{ row.points }}</div></template
          ></el-table-column
        >
        <el-table-column label="会员标签" min-width="200"
          ><template #default="{ row }"
            ><div class="member-tags"
              ><el-tag
                v-for="(tag, index) in row.tags"
                :key="`${tag}-${index}`"
                size="small"
                type="info"
                effect="plain"
                >{{ tag }}</el-tag
              ><span v-if="!row.tags.length" class="member-muted">暂无标签</span></div
            ></template
          ></el-table-column
        >
        <el-table-column label="操作" width="240" fixed="right"
          ><template #default="{ row }"
            ><el-button
              v-hasPermi="['member:user:query']"
              link
              type="primary"
              @click="detailRef.open('userDetail', row.id)"
              >详情</el-button
            ><el-button
              v-hasPermi="['member:user:query']"
              link
              type="primary"
              @click="operationRef.open(row.id)"
              >会员操作</el-button
            ><el-button
              v-if="canSetTags && checkPermi(['member:tag:query'])"
              link
              type="primary"
              @click="tagPickerRef.open(row.id, row.nickname)"
              >贴标签</el-button
            ><el-dropdown class="ml-8px"
              ><el-button link aria-label="更多会员操作"><Icon icon="ep:more-filled" /></el-button
              ><template #dropdown
                ><el-dropdown-menu
                  ><el-dropdown-item
                    v-hasPermi="['member:user:update']"
                    @click="openForm('update', row.id)"
                    >编辑资料</el-dropdown-item
                  ></el-dropdown-menu
                ></template
              ></el-dropdown
            ></template
          ></el-table-column
        >
        <template #empty
          ><el-empty
            :description="
              listError
                ? '暂时无法读取会员'
                : hasSearch
                  ? '没有匹配的会员，请调整查询条件'
                  : '暂无会员，可新增会员资料'
            "
        /></template>
      </el-table>
      <div class="member-pagination"
        ><Pagination
          v-if="!listError"
          :total="total"
          v-model:page="queryParams.pageNo"
          v-model:limit="queryParams.pageSize"
          @pagination="getList"
      /></div>
    </ContentWrap>
    <UserForm ref="formRef" @success="getList" /><UserDetail ref="detailRef" /><MemberOperationPanel
      ref="operationRef"
      @success="getList"
    /><MemberTagPicker ref="tagPickerRef" @success="getList" />
    <Dialog
      v-model="tagCatalogVisible"
      title="会员标签管理"
      width="min(820px, 96vw)"
      scroll
      max-height="60vh"
      @closed="loadTags"
      ><TagCatalogPanel v-if="tagCatalogVisible" @success="getList"
    /></Dialog>
  </div>
</template>

<script setup lang="ts" name="User">
import { checkPermi, checkRole } from '@/utils/permission'
import * as UserApi from '@/api/member/user'
import UserForm from './UserForm.vue'
import UserDetail from './UserDetail.vue'
import * as OperationApi from '@/api/member/operation'
import { getLevelList } from '@/api/member/level'
import MemberOperationPanel from './MemberOperationPanel.vue'
import MemberTagPicker from './MemberTagPicker.vue'
import TagCatalogPanel from '../tag/TagCatalogPanel.vue'
import { getTagCatalog, type TagDefinition } from '@/api/member/tagCatalog'

const loading = ref(false)
const listError = ref(false)
const total = ref(0)
const list = ref<OperationApi.OperationMember[]>([])
const levels = ref<any[]>([])
const operationRef = ref()
const queryParams = reactive<
  Omit<UserApi.UserPageReqVO, 'createTime'> & {
    createTime?: [string, string]
    levelId?: number
    tag?: string
    expiring?: boolean
  }
>({
  pageNo: 1,
  pageSize: 10,
  nickname: undefined,
  phone: undefined,
  createTime: undefined
})
const hasSearch = ref(false)
const queryFormRef = ref()
const formRef = ref()
const detailRef = ref()
const showFilters = ref(false)
const tagCatalogVisible = ref(false)
const tagPickerRef = ref()
const tagOptions = ref<TagDefinition[]>([])
const tagFilterOptions = computed(() => [...new Set(tagOptions.value.map((tag) => tag.name))])
const canSetTags = computed(
  () => checkPermi(['member:tag:set']) && checkRole(['super_admin', 'manager'])
)
const loadTags = async () => {
  if (checkPermi(['member:tag:query'])) tagOptions.value = await getTagCatalog()
}
let listRequestId = 0
const getList = async () => {
  const requestId = ++listRequestId
  const query = {
    ...queryParams,
    createTime: queryParams.createTime ? [...queryParams.createTime] : undefined
  }
  loading.value = true
  listError.value = false
  list.value = []
  hasSearch.value = !!(
    query.nickname ||
    query.phone ||
    query.createTime?.length ||
    query.levelId ||
    query.tag ||
    query.expiring
  )
  try {
    const data = await OperationApi.getOperationPage(query)
    if (requestId !== listRequestId) return
    list.value = data.list
    total.value = data.total
  } catch {
    if (requestId === listRequestId) listError.value = true
  } finally {
    if (requestId === listRequestId) loading.value = false
  }
}
const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}
const resetQuery = () => {
  queryFormRef.value.resetFields()
  queryParams.levelId = undefined
  queryParams.tag = undefined
  queryParams.expiring = false
  handleQuery()
}
const openForm = (type: string, id?: number) => formRef.value.open(type, id)

onMounted(async () => {
  await getList()
  await Promise.allSettled([
    getLevelList().then((data) => {
      levels.value = data
    }),
    loadTags()
  ])
})
</script>

<style scoped lang="scss">
.member-heading,
.member-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 20px;
}
.member-heading h1 {
  margin: 0 0 8px;
  font-size: 22px;
  font-weight: 600;
}
.member-heading p {
  margin: 0;
  color: var(--el-text-color-secondary);
}
.member-search {
  display: grid;
  grid-template-columns: minmax(160px, 1fr) minmax(180px, 1fr) auto;
  gap: 20px;
  align-items: end;
}
.search-actions {
  display: flex;
  align-items: center;
  padding-bottom: 18px;
}
.advanced-search {
  display: grid;
  grid-template-columns: 1fr 1fr 1.5fr;
  gap: 0 20px;
  border-top: 1px solid var(--el-border-color-lighter);
  padding-top: 18px;
}
.member-identity {
  display: flex;
  align-items: center;
  gap: 12px;
}
.identity-text {
  min-width: 0;
}
.member-name {
  overflow: hidden;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.member-muted {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  line-height: 1.8;
}
.member-code {
  overflow-wrap: anywhere;
  font-variant-numeric: tabular-nums;
}
.member-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.member-pagination {
  display: flow-root;
  overflow-x: auto;
}
@media (width <= 1100px) {
  .member-search,
  .advanced-search {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .search-actions {
    grid-column: 1 / -1;
    padding-bottom: 12px;
  }
}
@media (width <= 640px) {
  .member-search,
  .advanced-search {
    grid-template-columns: minmax(0, 1fr);
  }
  .member-heading {
    align-items: start;
  }
}
</style>
