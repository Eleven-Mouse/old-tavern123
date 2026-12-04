<template>
  <ContentWrap>
    <el-form :inline="true" @submit.prevent="search">
      <el-form-item label="商品名称">
        <el-input v-model="query.storeName" clearable placeholder="搜索酒 / 特调 / 小吃 / 套餐" @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="商品状态">
        <el-select v-model="query.isShow" class="!w-120px" @change="search">
          <el-option label="已上架" value="1" />
          <el-option label="已下架" value="0" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button @click="search">搜索</el-button>
        <el-button @click="reset">重置</el-button>
      </el-form-item>
    </el-form>
    <el-table v-loading="loading" :data="list" row-key="id">
      <el-table-column label="商品" min-width="200">
        <template #default="{ row }">
          <div class="flex items-center gap-12px">
            <el-image :src="productThumbnailUrl(row.id, row.image, row.isShow)" class="w-50px h-50px" fit="cover" :preview-src-list="[row.image]" preview-teleported>
              <template #error><el-image :src="row.image" class="w-50px h-50px" fit="cover" :preview-src-list="[row.image]" preview-teleported /></template>
            </el-image>
            <span>{{ row.storeName }}</span>
          </div>
        </template>
      </el-table-column>
      <template v-if="mode === 'images'">
        <el-table-column label="成品图" align="center">
          <template #default="{ row }">{{ row.finishedImages.length }} 张</template>
        </el-table-column>
        <el-table-column label="配料图" align="center">
          <template #default="{ row }">{{ row.ingredientImages.length }} 张</template>
        </el-table-column>
        <el-table-column label="调制过程图" align="center">
          <template #default="{ row }">{{ row.processImages.length }} 张</template>
        </el-table-column>
      </template>
      <template v-else-if="mode === 'costs'">
        <el-table-column label="起售价（元）" prop="price" />
        <el-table-column label="最低规格成本（元）" prop="cost" min-width="180" />
      </template>
      <el-table-column v-else label="推荐标签" min-width="260">
        <template #default="{ row }">
          <el-tag v-for="tag in row.tags" :key="tag" class="mr-8px">{{ tag }}</el-tag>
          <span v-if="!row.tags.length">未设置</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="140">
        <template #default="{ row }">
          <el-button v-hasPermi="['shop:store-product:update']" link type="primary" :disabled="opening" @click="edit(row.id)">
            {{ actionLabel }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="load" />
  </ContentWrap>

  <Dialog v-model="visible" :title="actionLabel + ' · ' + (current?.storeName || '')" width="850px">
    <el-form v-if="current" label-width="120px" :disabled="saving">
      <template v-if="mode === 'images'">
        <el-form-item label="商品封面">
          <Materials v-model="coverImages" :num="1" type="image" />
        </el-form-item>
        <el-form-item label="成品图">
          <Materials v-model="current.finishedImages" :num="5" type="image" />
        </el-form-item>
        <el-form-item label="配料图">
          <Materials v-model="current.ingredientImages" :num="9" type="image" />
        </el-form-item>
        <el-form-item label="调制过程图">
          <Materials v-model="current.processImages" :num="9" type="image" />
        </el-form-item>
      </template>
      <template v-else-if="mode === 'costs'">
        <el-alert title="按销售规格记录原料成本；参考毛利按当前售价计算，不包含其他经营费用。" :closable="false" class="mb-16px" />
        <el-table :data="current.skus" row-key="id">
          <el-table-column label="规格" prop="sku" />
          <el-table-column label="售价（元）" prop="price" />
          <el-table-column label="原料成本（元）" width="190">
            <template #default="{ row }">
              <el-input-number v-model="row.cost" :min="0" :max="999999.99" :precision="2" :step="0.1" controls-position="right" />
            </template>
          </el-table-column>
          <el-table-column label="参考毛利率">
            <template #default="{ row }">{{ margin(row) }}</template>
          </el-table-column>
        </el-table>
      </template>
      <el-form-item v-else label="推荐标签">
        <el-select v-model="current.tags" multiple class="w-full" placeholder="请选择，可多选或清空">
          <el-option v-for="tag in availableTags" :key="tag" :label="tag" :value="tag" />
        </el-select>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      <el-button :disabled="saving" @click="visible = false">取消</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import * as CatalogApi from '@/api/mall/product/catalog'
import { productThumbnailUrl } from '@/utils/productThumbnail'
import type { CatalogProduct, CatalogSku } from '@/api/mall/product/catalog'

const props = defineProps<{ mode: 'images' | 'costs' | 'tags' }>()
const message = useMessage()
const actionLabel = computed(() => ({ images: '管理图片', costs: '记录成本', tags: '设置标签' })[props.mode])
const query = reactive({ pageNo: 1, pageSize: 10, storeName: '', isShow: '1' })
const loading = ref(false)
const opening = ref(false)
const saving = ref(false)
const visible = ref(false)
const list = ref<CatalogProduct[]>([])
const total = ref(0)
const current = ref<CatalogProduct>()
const coverImages = ref<string[]>([])
const availableTags = computed(() => [...new Set([...CatalogApi.productTags, ...(current.value?.tags || [])])])
let loadVersion = 0

const load = async () => {
  const version = ++loadVersion
  loading.value = true
  try {
    const data = await CatalogApi.getCatalogPage({ ...query })
    if (version === loadVersion) {
      list.value = data.list
      total.value = data.total
    }
  } finally {
    if (version === loadVersion) loading.value = false
  }
}
const search = () => {
  query.pageNo = 1
  load()
}
const reset = () => {
  query.storeName = ''
  query.isShow = '1'
  search()
}
const edit = async (id: number) => {
  opening.value = true
  try {
    current.value = await CatalogApi.getCatalogProduct(id)
    coverImages.value = current.value.image ? [current.value.image] : []
    visible.value = true
  } finally {
    opening.value = false
  }
}
const margin = (sku: CatalogSku) =>
  Number(sku.price) > 0 && sku.cost != null
    ? (((Number(sku.price) - Number(sku.cost)) / Number(sku.price)) * 100).toFixed(2) + '%'
    : '—'

const save = async () => {
  const product = current.value
  if (!product || saving.value) return
  if (props.mode === 'images' && (!coverImages.value.length || !product.finishedImages.length)) {
    message.warning('请保留商品封面和至少一张成品图')
    return
  }
  if (props.mode === 'costs' && (!product.skus.length || product.skus.some(sku => sku.cost == null || !Number.isFinite(Number(sku.cost)) || Number(sku.cost) < 0))) {
    message.warning('请为每个规格填写有效成本')
    return
  }
  saving.value = true
  try {
    if (props.mode === 'images') {
      await CatalogApi.saveProductImages({
        id: product.id, image: coverImages.value[0],
        finishedImages: product.finishedImages,
        ingredientImages: product.ingredientImages,
        processImages: product.processImages
      })
    } else if (props.mode === 'costs') {
      await CatalogApi.saveProductCosts({
        id: product.id,
        skus: product.skus.map(sku => ({ id: sku.id, cost: Number(sku.cost) }))
      })
    } else {
      await CatalogApi.saveProductTags({ id: product.id, tags: product.tags })
    }
    visible.value = false
    message.success('保存成功')
    await load()
  } finally {
    saving.value = false
  }
}
onMounted(load)
</script>

