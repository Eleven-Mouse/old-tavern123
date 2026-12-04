<template>
  <div class="member-page">
    <div class="page-heading"><h1>权益管理</h1></div>
    <ContentWrap>
      <el-form class="page-search" label-position="top" @submit.prevent="search">
        <el-form-item label="权益名称"
          ><el-input v-model="filters.name" clearable placeholder="在已加载的权益中查找"
        /></el-form-item>
        <el-form-item label="权益类型"
          ><el-select v-model="filters.type" clearable placeholder="全部类型"
            ><el-option
              v-for="(label, value) in labels"
              :key="value"
              :label="label"
              :value="Number(value)" /></el-select
        ></el-form-item>
        <el-form-item label="使用状态"
          ><el-select v-model="filters.status" clearable placeholder="全部状态"
            ><el-option label="启用" :value="1" /><el-option label="停用" :value="0" /></el-select
        ></el-form-item>
        <div class="search-actions"
          ><el-button type="primary" native-type="submit">查询</el-button
          ><el-button @click="reset">重置</el-button></div
        >
      </el-form>
    </ContentWrap>
    <ContentWrap>
      <div class="page-toolbar"
        ><div
          ><strong>权益配置</strong
          ><span class="muted ml-12px">{{
            loading ? '正在加载…' : error ? '加载未完成' : `共 ${filteredList.length} 项`
          }}</span></div
        ><div
          ><el-button :loading="loading" @click="getList">刷新</el-button
          ><el-button v-hasPermi="['member:benefit:save']" type="primary" @click="open()"
            >新增权益</el-button
          ></div
        ></div
      >
      <el-alert
        v-if="error"
        title="权益配置加载失败，请重试。"
        type="error"
        :closable="false"
        class="mb-16px"
        ><el-button link type="primary" @click="getList">重新加载</el-button></el-alert
      >
      <el-table v-loading="loading" :data="filteredList" row-key="id">
        <el-table-column
          label="权益名称"
          prop="name"
          min-width="170"
          fixed="left"
          show-overflow-tooltip
        />
        <el-table-column label="类型" min-width="100"
          ><template #default="{ row }">{{
            labels[row.benefitType] || '未知类型'
          }}</template></el-table-column
        >
        <el-table-column label="配置内容" prop="content" min-width="230" show-overflow-tooltip />
        <el-table-column label="使用条件" min-width="220"
          ><template #default="{ row }"
            ><span v-if="row.benefitType === 2"
              >赠饮商品 ID：{{ row.drinkProductId || '未配置' }}</span
            ><span v-else-if="row.benefitType === 3"
              >生日礼 ¥{{ formatMemberAmount(row.birthdayGiftAmount) }} ·
              {{ row.birthdayValidDays ?? '—' }} 天有效</span
            ><span v-else class="muted">以配置内容及订单规则为准</span></template
          ></el-table-column
        >
        <el-table-column label="状态" width="90"
          ><template #default="{ row }"
            ><el-tag :type="row.status === 1 ? 'success' : 'info'" effect="plain">{{
              row.status === 1 ? '启用' : '停用'
            }}</el-tag></template
          ></el-table-column
        >
        <el-table-column label="排序" prop="sort" width="80" align="right" />
        <el-table-column label="操作" width="90" fixed="right"
          ><template #default="{ row }"
            ><el-button v-hasPermi="['member:benefit:save']" link type="primary" @click="open(row)"
              >编辑</el-button
            ></template
          ></el-table-column
        >
        <template #empty
          ><el-empty
            :description="
              error ? '暂时无法读取权益' : hasFilter ? '没有匹配的权益' : '暂无会员权益配置'
            "
        /></template>
      </el-table>
    </ContentWrap>
    <Dialog
      v-model="visible"
      :title="form.id ? '编辑会员权益' : '新增会员权益'"
      width="min(720px, 94vw)"
      scroll
      max-height="65vh"
      :before-close="closeForm"
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        :disabled="saving"
        class="member-dialog"
      >
        <h3>基本配置</h3
        ><div class="form-grid">
          <el-form-item label="权益类型" prop="benefitType"
            ><el-select v-model="form.benefitType" :disabled="!!form.id" @change="clearValidation"
              ><el-option
                v-for="(label, value) in labels"
                :key="value"
                :label="label"
                :value="Number(value)" /></el-select
            ><div v-if="form.id" class="field-hint">已有权益的类型保持不变。</div></el-form-item
          >
          <el-form-item label="权益名称" prop="name"
            ><el-input v-model="form.name" placeholder="请输入权益名称"
          /></el-form-item>
        </div>
        <el-form-item label="配置内容" prop="content"
          ><el-input
            v-model="form.content"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="说明权益内容及使用条件"
        /></el-form-item>
        <template v-if="form.benefitType === 2"
          ><h3>赠饮规则</h3
          ><el-form-item label="赠饮商品" prop="drinkProductId"
            ><el-select v-model="form.drinkProductId" filterable :loading="productsLoading" placeholder="请选择商品" style="width: 100%">
              <el-option v-for="product in products" :key="product.id" :label="`${product.storeName}${product.isShow ? '' : '（已下架）'}`" :value="product.id" />
            </el-select><div v-if="productsError" class="field-hint">商品列表加载失败，请检查商品查询权限或重试。<el-button link type="primary" @click="loadProducts">重新加载</el-button></div><div
              class="field-hint"
              >每笔会员订单可核销一次，须与订单商品一致。</div
            ></el-form-item
          ></template
        >
        <template v-if="form.benefitType === 3"
          ><h3>生日礼规则</h3
          ><div class="form-grid"
            ><el-form-item label="生日礼额度（元）" prop="birthdayGiftAmount"
              ><el-input-number
                v-model="form.birthdayGiftAmount"
                :min="0.01"
                :precision="2" /></el-form-item
            ><el-form-item label="有效天数" prop="birthdayValidDays"
              ><el-input-number
                v-model="form.birthdayValidDays"
                :min="1"
                :max="365"
                :precision="0" /></el-form-item></div
        ></template>
        <h3>使用与展示</h3
        ><div class="form-grid">
          <el-form-item label="使用状态" prop="status"
            ><el-radio-group v-model="form.status"
              ><el-radio :label="1">启用</el-radio
              ><el-radio :label="0">停用</el-radio></el-radio-group
            ></el-form-item
          >
          <el-form-item label="排序" prop="sort"
            ><el-input-number v-model="form.sort" :min="0" :precision="0"
          /></el-form-item>
        </div>
      </el-form>
      <template #footer
        ><el-button :disabled="saving" @click="visible = false">取消</el-button
        ><el-button
          v-hasPermi="['member:benefit:save']"
          type="primary"
          :loading="saving"
          @click="save"
          >保存权益</el-button
        ></template
      >
    </Dialog>
  </div>
</template>
<script setup lang="ts" name="MemberBenefit">
import * as GiftApi from '@/api/member/gift'
import * as ProductApi from '@/api/mall/product/product'
import type { FormInstance, FormRules } from 'element-plus'
import { formatMemberAmount } from '../management'
const message = useMessage()
const loading = ref(false)
const error = ref(false)
const saving = ref(false)
const visible = ref(false)
const formRef = ref<FormInstance>()
const list = ref<GiftApi.BenefitConfigVO[]>([])
const products = ref<ProductApi.StoreProductVO[]>([])
const productsLoading = ref(false)
const productsError = ref(false)
const labels: Record<number, string> = { 1: '折扣', 2: '赠饮', 3: '生日礼', 4: '优先预订' }
const filters = reactive<{ name: string; type?: number; status?: number }>({ name: '' })
const applied = ref({ ...filters })
const hasFilter = computed(
  () => !!applied.value.name || applied.value.type != null || applied.value.status != null
)
const filteredList = computed(() =>
  list.value.filter(
    (row) =>
      row.name.includes(applied.value.name) &&
      (applied.value.type == null || row.benefitType === applied.value.type) &&
      (applied.value.status == null || row.status === applied.value.status)
  )
)
const search = () => {
  applied.value = { ...filters, name: filters.name.trim() }
}
const reset = () => {
  Object.assign(filters, { name: '', type: undefined, status: undefined })
  search()
}
const form = reactive<GiftApi.BenefitConfigVO>({
  benefitType: 1,
  name: '',
  content: '',
  status: 1,
  sort: 0
})
const rules: FormRules = {
  benefitType: [{ required: true, message: '请选择权益类型', trigger: 'change' }],
  name: [{ required: true, whitespace: true, message: '请输入权益名称', trigger: 'blur' }],
  content: [{ required: true, whitespace: true, message: '请输入配置内容', trigger: 'blur' }],
  drinkProductId: [{ required: true, message: '请选择赠饮商品', trigger: 'change' }],
  birthdayGiftAmount: [{ required: true, message: '请输入生日礼额度', trigger: 'blur' }],
  birthdayValidDays: [{ required: true, message: '请输入有效天数', trigger: 'blur' }],
  status: [{ required: true, message: '请选择使用状态', trigger: 'change' }],
  sort: [{ required: true, message: '请输入排序', trigger: 'blur' }]
}
let requestId = 0
const getList = async () => {
  const current = ++requestId
  loading.value = true
  error.value = false
  list.value = []
  try {
    const data = await GiftApi.getBenefitConfigs()
    if (current === requestId) list.value = data
  } catch {
    if (current === requestId) error.value = true
  } finally {
    if (current === requestId) loading.value = false
  }
}
const clearValidation = () => nextTick(() => formRef.value?.clearValidate())
let productRequestId = 0
const loadProducts = async () => {
  const current = ++productRequestId
  productsLoading.value = true
  productsError.value = false
  products.value = []
  try {
    const items: ProductApi.StoreProductVO[] = []
    for (const isShow of ['1', '0']) {
      let pageNo = 1
      let loaded = 0
      let total = 0
      do {
        const page = await ProductApi.getStoreProductPage({ pageNo: pageNo++, pageSize: 100, isShow })
        items.push(...page.list)
        loaded += page.list.length
        total = page.total
        if (!page.list.length) break
      } while (loaded < total)
    }
    if (form.drinkProductId && !items.some((item) => String(item.id) === String(form.drinkProductId))) {
      const selected = await ProductApi.getStoreProduct(form.drinkProductId)
      if (selected) items.push(selected)
    }
    if (current === productRequestId) products.value = items
  } catch {
    if (current === productRequestId) {
      products.value = []
      productsError.value = true
    }
  } finally {
    if (current === productRequestId) productsLoading.value = false
  }
}
const open = async (row?: GiftApi.BenefitConfigVO) => {
  Object.assign(
    form,
    {
      id: undefined,
      benefitType: 1,
      name: '',
      content: '',
      drinkProductId: undefined,
      birthdayGiftAmount: undefined,
      birthdayValidDays: undefined,
      status: 1,
      sort: 0
    },
    row
  )
  visible.value = true
  void loadProducts()
  await clearValidation()
}
const closeForm = (done: () => void) => {
  if (!saving.value) done()
}
const save = async () => {
  if (saving.value || !formRef.value) return
  saving.value = true
  try {
    if (!(await formRef.value.validate().catch(() => false))) return
    const data = { ...form }
    if (data.benefitType === 2) {
      const product = await ProductApi.getStoreProduct(data.drinkProductId!)
      if (!product?.id) return message.error('赠饮商品不存在，请核对商品 ID')
      await GiftApi.saveDrinkBenefitConfig(data)
    } else await GiftApi.saveBenefitConfig(data)
    message.success('权益已保存')
    visible.value = false
    getList()
  } catch {
    /* 保存失败保留输入。 */
  } finally {
    saving.value = false
  }
}
onMounted(getList)
</script>
<style scoped lang="scss" src="../member-workspace.scss"></style>
