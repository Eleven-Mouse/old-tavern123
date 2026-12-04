<template>
  <el-row :gutter="20">
  <!-- 左侧部门树 -->
  <el-col :span="4" :xs="24">
    <ContentWrap class="h-1/1">
      <CateTree @node-click="handleDeptNodeClick" />
    </ContentWrap>
  </el-col>
  <el-col :span="20" :xs="24">
    <ContentWrap>
      <!-- 搜索工作栏 -->
      <el-form
        class="-mb-15px"
        :model="queryParams"
        ref="queryFormRef"
        :inline="true"
        label-width="68px"
      >
        <el-form-item label="商品名称" prop="storeName">
          <el-input
            v-model="queryParams.storeName"
            placeholder="请输入商品名称"
            clearable
            @keyup.enter="handleQuery"
            class="!w-240px"
          />
        </el-form-item>
        <el-form-item label="店铺名称" prop="shopName">
        <el-input
          v-model="queryParams.shopName"
          placeholder="请输入店铺名称"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <!-- <router-link :to="{ path: '/product/store-product/product-crreate' }"> -->
          <el-button
            type="primary"
            plain
            @click="openForm('create')"
            v-hasPermi="['shop:store-product:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新增
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <!-- 列表 -->
    <ContentWrap>
      <el-tabs v-model="activeName" type="card" @tab-click="handleClick">
        <el-tab-pane v-for="item in tableTabs" :label="item.title" :key="item.name" :name="item.name">
          <el-table v-loading="loading" :data="list">
            <el-table-column label="商品图片" align="center" prop="image" >
              <template #default="scope">
                <el-image
                  style="width: 100px; height: 100px"
                  :src="productThumbnailUrl(scope.row.id, scope.row.image, scope.row.isShow)"
                  :zoom-rate="1.2"
                  :preview-src-list="[scope.row.image]"
                  :initial-index="0"
                  :z-index="900"
                  :hide-on-click-modal="true"
                  :preview-teleported="true"
                  fit="cover"
                >
                  <template #error><el-image :src="scope.row.image" fit="cover" style="width: 100%; height: 100%" :preview-src-list="[scope.row.image]" preview-teleported /></template>
                </el-image>
              </template>
            </el-table-column>
            <el-table-column label="商品名称" align="center" prop="storeName" />
            <el-table-column label="商品分类" min-width="180">
              <template #default="scope">{{ categoryPath(scope.row.cateId) }}</template>
            </el-table-column>
            <el-table-column label="商品标签" align="center" prop="recommendTags" min-width="110">
              <template #default="scope">
                <template v-if="scope.row.recommendTags">
                  <el-tag
                    v-for="tag in scope.row.recommendTags.split(',')"
                    :key="tag"
                    size="small"
                    class="mr-4px"
                  >
                    {{ tag }}
                  </el-tag>
                </template>
                <span v-else>—</span>
              </template>
            </el-table-column>
            <el-table-column label="商品价格" align="center" prop="price" />
            <el-table-column label="销量" align="center"  width="80" prop="sales" />
            <el-table-column label="状态" align="center" prop="isShow" >
              <template #default="scope">
                <div @click="onSale(scope.row.id,scope.row.isShow)">
                  <el-tag v-if="scope.row.isShow === 1" style="cursor: pointer" type="success">已上架</el-tag>
                  <el-tag v-else style="cursor: pointer" type="danger">已下架</el-tag>
                </div>
              </template>
            </el-table-column>
            <el-table-column
              label="添加时间"
              align="center"
              prop="createTime"
              :formatter="dateFormatter"
            />
            <el-table-column label="操作" align="center">
              <template #default="scope">
                <el-button link type="primary" v-hasPermi="['shop:store-product:update']" @click="preparationRef?.open(scope.row.id, scope.row.storeName)">出品资料</el-button>
                <el-button
                  link
                  type="primary"
                  @click="openForm('update', scope.row.id)"
                  v-hasPermi="['shop:store-product:update']"
                >
                  编辑
                </el-button>
                <el-button
                  link
                  type="danger"
                  @click="handleDelete(scope.row.id)"
                  v-hasPermi="['shop:store-product:delete']"
                >
                  删除
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
      <!-- 分页 -->
      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>
   </el-col>
  </el-row>
  <!-- 表单弹窗：添加/修改 -->
  <StoreProductForm ref="formRef" @success="getList" />
  <PreparationForm ref="preparationRef" />
</template>

<script setup lang="ts" name="StoreProduct">
import { dateFormatter } from '@/utils/formatTime'
import { productThumbnailUrl } from '@/utils/productThumbnail'
import * as StoreProductApi from '@/api/mall/product/product'
import { getCategoryProductPage } from '@/api/mall/product/categoryProducts'
import * as ProductCategoryApi from '@/api/mall/product/category'
import StoreProductForm from './StoreProductForm.vue'
import PreparationForm from './PreparationForm.vue'
import CateTree from './CateTree.vue'
import type { TabsPaneContext } from 'element-plus'
const message = useMessage() // 消息弹窗
const { t } = useI18n() // 国际化

const loading = ref(true) // 列表的加载中
const total = ref(0) // 列表的总页数
const list = ref([]) // 列表的数据
const categories = ref<any[]>([])
const categoryPath = (id) => {
  const category = categories.value.find((item) => String(item.id) === String(id))
  const parent = categories.value.find((item) => item.id === category?.parentId)
  return category ? [parent?.name, category.name].filter(Boolean).join(' / ') : '未分类'
}
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  storeName: null,
  isPostage: null,
  isShow: 1,
  cateId: null,
  shopName: null
})
const queryFormRef = ref() // 搜索的表单

const activeName = ref('1')
const tableTabs = ref([
    {
    title: '出售中产品',
    name: '1',
  },
   {
    title: '待上架产品',
    name: '2',
  },
  
])



/** 查询列表 */
const getList = async () => {
  loading.value = true
  try {
    const data = await getCategoryProductPage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

/** 分类点击 */
const handleDeptNodeClick = async (row) => {
  queryParams.cateId = row.id
  queryParams.pageNo = 1
  await getList()
}

const handleClick = (tab: TabsPaneContext, event: Event) => {
  console.log(tab.paneName, event)
  if (tab.paneName == '1') {
    queryParams.isShow = 1
    getList()
  }
  
  if (tab.paneName == '2') {
    queryParams.isShow = 0
    getList()
  }

}

/** 搜索按钮操作 */
const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

/** 重置按钮操作 */
const resetQuery = () => {
  queryFormRef.value.resetFields()
  queryParams.cateId = null
  handleQuery()
}

/** 添加/修改操作 */
const formRef = ref()
const preparationRef = ref<InstanceType<typeof PreparationForm>>()
const openForm = (type: string, id?: number) => {
  formRef.value.open(type, id)
}
/** 上下架按钮操作 */
const onSale = async (id,isShow) => {
  try {
    // 删除的二次确认
    await message.confirm('确定要上下架？')
    // 发起删除
    await StoreProductApi.saleStoreProduct(id,isShow)
    message.success('操作成功')
    // 刷新列表
    await getList()
  } catch {}
}

/** 删除按钮操作 */
const handleDelete = async (id: number) => {
  try {
    // 删除的二次确认
    await message.delConfirm()
    // 发起删除
    await StoreProductApi.deleteStoreProduct(id)
    message.success(t('common.delSuccess'))
    // 刷新列表
    await getList()
  } catch {}
}

/** 导出按钮操作 */


/** 初始化 **/
onMounted(async () => {
  categories.value = await ProductCategoryApi.getCategoryList({})
  await getList()
})


</script>
