<template>
  <Dialog :title="dialogTitle" append-to-body="true" v-model="dialogVisible" width="70%">
    <el-form
      ref="formRef"
      :model="formValidate"
      :rules="formRules"
      label-width="100px"
      v-loading="formLoading"
    >
      <el-tabs v-model="activeName" type="border-card" @tab-click="handleClick">
        <el-tab-pane label="基本信息" name="one">
          <el-form-item label="商品名称" prop="store_name">
            <el-input
              v-model="formValidate.store_name"
              class="input-width"
              placeholder="请输入酒 / 特调 / 小吃 / 套餐名称"
            />
          </el-form-item>
          <el-form-item label="商品分类" prop="cate_id">
            <el-cascader
              v-model="formValidate.cate_id"
              :options="categoryTree"
              :props="{ label: 'name', value: 'id', emitPath: false, checkStrictly: true }"
              placeholder="选择一级 / 二级分类"
              filterable
            />
          </el-form-item>
          <el-form-item label="酒精度" prop="alcohol_degree">
            <el-input
              v-model="formValidate.alcohol_degree"
              class="input-width"
              placeholder="如 12%vol、无酒精"
            />
          </el-form-item>
          <el-form-item label="风味介绍" prop="store_info">
            <el-input
              v-model="formValidate.store_info"
              class="input-width"
              type="textarea"
              :rows="3"
              maxlength="256"
              show-word-limit
              placeholder="请输入风味介绍，如清爽果香、酸甜适中、回味微苦"
            />
          </el-form-item>
          <el-form-item label="标签" prop="recommend_tags">
            <el-select
              v-model="selectedTags"
              multiple
              class="input-width"
              placeholder="请选择推荐标签"
            >
              <el-option v-for="tag in productTags" :key="tag" :label="tag" :value="tag" />
            </el-select>
          </el-form-item>
          <el-form-item label="商品图片" prop="image">
            <Materials v-model="formValidate.image" :num="1" type="image" />
          </el-form-item>
          <el-form-item label="上下架状态" prop="is_show">
            <el-radio-group v-model="formValidate.is_show">
              <el-radio :label="1">上架</el-radio>
              <el-radio :label="0">下架</el-radio>
            </el-radio-group>
          </el-form-item>
        </el-tab-pane>
        <el-tab-pane label="价格与规格" name="two">
          <el-form-item label="商品规格" prop="spec_type">
            <el-radio-group v-model="formValidate.spec_type" @change="changeSpec">
              <el-radio :label="0">单规格</el-radio>
              <el-radio :label="1">多规格</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="价格设置" prop="price">
            <div class="price-settings">
              <el-input-number
                v-model="formValidate.price"
                :min="0"
                :precision="2"
                controls-position="right"
              />
              <span>售价（元）</span>
              <el-input-number
                v-model="formValidate.cost"
                :min="0"
                :precision="2"
                controls-position="right"
              />
              <span>成本价（元）</span>
              <el-input-number
                v-model="formValidate.stock"
                :min="0"
                :precision="0"
                controls-position="right"
              />
              <span>商品总库存</span>
              <span class="spec-hint">所有规格共用此价格和库存，不单独加价</span>
            </div>
          </el-form-item>
          <!-- 多规格添加-->
          <el-col :span="24" v-if="formValidate.spec_type === 1" class="noForm">
            <el-col :span="24">
              <el-form-item label="常用规格：">
                <div class="acea-row row-middle">
                  <el-select
                    v-model="formValidate.selectRule"
                    clearable
                    placeholder="可选：套用已有规格模板"
                    @change="applyRule"
                  >
                    <el-option
                      v-for="(item, index) in ruleList"
                      :value="item.ruleName"
                      :key="index"
                      >{{ item.ruleName }}</el-option
                    >
                  </el-select>
                  <span class="spec-hint">套用模板会替换当前规格</span>
                </div>
              </el-form-item>
            </el-col>
            <el-col :span="24">
              <el-form-item label="规格设置：">
                <div class="spec-editor">
                  <div
                    v-for="(item, index) in attrs"
                    :key="`${item.value}-${index}`"
                    class="spec-card"
                  >
                    <div class="spec-card__header">
                      <el-input
                        v-model="item.value"
                        maxlength="20"
                        placeholder="如：容量"
                        @change="rebuildSkuRows()"
                      />
                      <el-popconfirm
                        title="删除该规格及其 SKU？"
                        confirm-button-text="删除"
                        @confirm="removeSpec(index)"
                      >
                        <template #reference>
                          <el-button link type="danger">删除规格</el-button>
                        </template>
                      </el-popconfirm>
                    </div>
                    <div class="spec-card__values">
                      <el-tag
                        closable
                        v-for="(j, indexn) in item.detail"
                        :key="indexn"
                        class="mr5 mb5"
                        @close="removeSpecValue(index, indexn)"
                        >{{ j }}</el-tag
                      >
                      <el-input
                        placeholder="输入规格值后回车"
                        v-model="specValueInputs[index]"
                        class="spec-value-input"
                        @keyup.enter="addSpecValue(index)"
                      >
                        <template #append>
                          <el-button type="primary" @click="addSpecValue(index)">添加</el-button>
                        </template>
                      </el-input>
                    </div>
                  </div>
                </div>
              </el-form-item>
            </el-col>
            <el-col :span="24">
              <el-form-item>
                <el-button plain type="primary" @click="addSpec">添加规格</el-button>
                <span class="spec-hint">{{ skuSummary }}</span>
              </el-form-item>
            </el-col>
          </el-col>
        </el-tab-pane>
      </el-tabs>
    </el-form>
    <template #footer>
      <el-button v-if="activeName !== 'one'" @click="upTab">上一步</el-button>
      <el-button type="primary" v-if="activeName !== 'two'" @click="downTab">下一步</el-button>
      <el-button
        v-if="activeName == 'two'"
        @click="submitForm"
        type="primary"
        :disabled="formLoading"
        >保 存</el-button
      >
      <el-button @click="dialogVisible = false">取 消</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import { productTags } from '@/api/mall/product/catalog'
import { handleTree } from '@/utils/tree'
import * as StoreProductApi from '@/api/mall/product/product'
import * as ProductCategoryApi from '@/api/mall/product/category'
import { ElMessageBox, type TabsPaneContext, type FormRules } from 'element-plus'
import * as ShopApi from '@/api/mall/store/shop'

interface SpecDefinition { value: string; detail: string[] }
interface SkuRow {
  pic: string; price: number; cost: number; ot_price: number; stock: number; bar_code: string; integral: number
  imageArr?: string[]; sku?: string; detail?: Record<string, string>
  seckill_stock?: number; seckill_price?: number; pink_stock?: number; pink_price?: number
  weight?: number; volume?: number; brokerage?: number; brokerage_two?: number
}
const { t } = useI18n() // 国际化
const message = useMessage() // 消息弹窗

const dialogVisible = ref(false) // 弹窗的是否展示
const dialogTitle = ref('') // 弹窗的标题
const formLoading = ref(false) // 表单的加载中：1）修改时的数据加载；2）提交的按钮禁用
const formType = ref('') // 表单的类型：create - 新增；update - 修改
const formData = ref({
  id: undefined,
  image: undefined,
  sliderImage: undefined,
  storeName: undefined,
  storeInfo: undefined,
  keyword: undefined,
  barCode: undefined,
  cateId: undefined,
  price: undefined,
  vipPrice: undefined,
  otPrice: undefined,
  postage: undefined,
  unitName: undefined,
  sort: undefined,
  sales: undefined,
  stock: undefined,
  isShow: 1 as number | undefined,
  isHot: undefined,
  isBenefit: undefined,
  isBest: undefined,
  isNew: 0 as number | undefined,
  description: undefined,
  isPostage: undefined,
  merUse: undefined,
  giveIntegral: undefined,
  cost: undefined,
  isSeckill: undefined,
  isBargain: undefined,
  isGood: undefined,
  ficti: undefined,
  browse: undefined,
  codePath: undefined,
  isSub: undefined,
  tempId: undefined,
  specType: 0 as number | undefined,
  isIntegral: undefined,
  integral: undefined
})
const formValidate = ref({
  shopId: null as number | null,
  imageArr: [],
  sliderImageArr: [],
  store_name: '',
  cate_id: 0 as number | string,
  keyword: '',
  unit_name: '',
  alcohol_degree: '',
  ingredients: '',
  recommend_tags: '',
  make_pics: '',
  make_video: '',
  store_info: '',
  image: '',
  slider_image: [],
  description: '',
  ficti: 0,
  give_integral: 0,
  sort: 0,
  is_show: 1,
  price: 0,
  cost: 0,
  otPrice: 0,
  stock: 0,
  is_new: 0,
  postage: 0,
  is_postage: 0,
  is_sub: 0,
  is_integral: 0,
  id: 0,
  spec_type: 0,
  temp_id: '',
  attrs: [] as SkuRow[],
  items: [
    {
      pic: '',
      price: 0,
      cost: 0,
      ot_price: 0,
      stock: 0,
      bar_code: '',
      integral: 0
    }
  ] as Array<SkuRow | SpecDefinition>,
  header: [] as string[],
  selectRule: ''
})

const manyFormValidate = ref<SkuRow[]>([])
const oneFormValidate = ref<SkuRow[]>([
  {
    imageArr: [],
    pic: '',
    price: 2,
    cost: 0,
    ot_price: 0,
    stock: 0,
    seckill_stock: 0,
    seckill_price: 0,
    pink_stock: 0,
    pink_price: 0,
    bar_code: '',
    weight: 0,
    volume: 0,
    brokerage: 0,
    brokerage_two: 0,
    integral: 0
  }
])

const formRules = reactive<FormRules>({
  image: [{ required: true, message: '商品图片不能为空', trigger: 'blur' }],
  store_name: [{ required: true, message: '商品名称不能为空', trigger: 'blur' }],
  cate_id: [{ required: true, message: '分类不能为空', trigger: 'blur' }],
  price: [{ type: 'number', min: 0.01, message: '请填写大于 0 的售价', trigger: 'change' }]
})
const ruleList = ref<Array<{ ruleName: string; ruleValue: SpecDefinition[] }>>([])
const attrs = ref<SpecDefinition[]>([])
const specValueInputs = ref<Record<number, string>>({})
const skuSummary = computed(() => {
  if (!attrs.value.length) return '请添加至少一个规格'
  const count = attrs.value.reduce((total, item) => total * item.detail.length, 1)
  return count ? `将保存 ${count} 个规格组合` : '请为每个规格添加至少一个规格值'
})
// 图片控件使用数组，既有接口以逗号分隔的字符串保存调制过程图。
const processImages = computed({
  get: () => {
    const value = formValidate.value.make_pics || ''
    return value.trim().startsWith('[') ? JSON.parse(value) : value.split(',').filter(Boolean)
  },
  set: (images: string[]) => {
    formValidate.value.make_pics = images.join(',')
  }
})

const selectedTags = computed({
  get: () => (formValidate.value.recommend_tags || '').split(',').filter(Boolean),
  set: (tags: string[]) => {
    formValidate.value.recommend_tags = tags.join(',')
  }
})

const postageSet = ref(false) //false -固定  true 运费模板
const templateList = ref([])

const formRef = ref() // 表单 Ref
const categoryTree = ref<any[]>([]) // 分类树

const activeName = ref('one')
/** 打开弹窗 */
const open = async (type: string, id?: number) => {
  dialogVisible.value = true
  dialogTitle.value = t('action.' + type)
  formType.value = type
  activeName.value = 'one'
  const shops = await getList()
  resetForm()

  // 修改时，设置数据
  if (id) {
    formLoading.value = false
  } else {
    id = 0
  }
  formLoading.value = true
  try {
    await getInfo(id)
    if (!formValidate.value.shopId && shops[0]?.id) {
      formValidate.value.shopId = shops[0].id
      await getTree(shops[0].id)
    }
  } finally {
    formLoading.value = false
  }
}
defineExpose({ open }) // 提供 open 方法，用于打开弹窗

const getList = async () => {
  return ShopApi.getShopList()
}

/** 提交表单 */
const emit = defineEmits(['success']) // 定义 success 事件，用于操作成功后的回调
const submitForm = async () => {
  // 校验表单
  if (!formRef.value || !(await formRef.value.validate().catch(() => false))) {
    message.warning('请完善商品基本信息')
    return
  }

  // 提交请求
  formLoading.value = true
  try {
    syncPriceSettings()
    if (formValidate.value.spec_type === 0) {
      formValidate.value.attrs = oneFormValidate.value
      formValidate.value.header = []
      formValidate.value.items = []
    } else {
      formValidate.value.items = attrs.value
      formValidate.value.attrs = manyFormValidate.value
    }
    if (formValidate.value.spec_type === 1 && manyFormValidate.value.length === 0) {
      message.warning('请完善规格名称和规格值')
      return
    }
    formValidate.value.make_pics = processImages.value.join(',')
    await StoreProductApi.createStoreProduct(formValidate.value)
    dialogVisible.value = false
    // 发送操作成功的事件
    emit('success')
  } finally {
    formLoading.value = false
  }
}

const handleClick = (tab: TabsPaneContext, event: Event) => {
  console.log(tab.paneName, event)
}
const tabOrder = ['one', 'two']
const upTab = () => {
  const index = tabOrder.indexOf(activeName.value)
  if (index > 0) activeName.value = tabOrder[index - 1]
}
const downTab = () => {
  const index = tabOrder.indexOf(activeName.value)
  if (index < tabOrder.length - 1) activeName.value = tabOrder[index + 1]
}

/** 重置表单 */
const resetForm = () => {
  formData.value = {
    id: undefined,
    image: undefined,
    sliderImage: undefined,
    storeName: undefined,
    storeInfo: undefined,
    keyword: undefined,
    barCode: undefined,
    cateId: undefined,
    price: undefined,
    vipPrice: undefined,
    otPrice: undefined,
    postage: undefined,
    unitName: undefined,
    sort: undefined,
    sales: undefined,
    stock: undefined,
    isShow: undefined,
    isHot: undefined,
    isBenefit: undefined,
    isBest: undefined,
    isNew: undefined,
    description: undefined,
    isPostage: undefined,
    merUse: undefined,
    giveIntegral: undefined,
    cost: undefined,
    isSeckill: undefined,
    isBargain: undefined,
    isGood: undefined,
    ficti: undefined,
    browse: undefined,
    codePath: undefined,
    isSub: undefined,
    tempId: undefined,
    specType: undefined,
    isIntegral: undefined,
    integral: undefined
  }
  formValidate.value = {
    shopId: null,
    imageArr: [],
    sliderImageArr: [],
    store_name: '',
    cate_id: '',
    keyword: '',
    unit_name: '',
    alcohol_degree: '',
    ingredients: '',
    recommend_tags: '',
    make_pics: '',
    make_video: '',
    store_info: '',
    image: '',
    slider_image: [],
    description: '',
    ficti: 0,
    give_integral: 0,
    sort: 0,
    is_show: 1,
    price: 0,
    cost: 0,
    otPrice: 0,
    stock: 0,
    is_new: 0,
    postage: 0,
    is_postage: 0,
    is_sub: 0,
    is_integral: 0,
    id: 0,
    spec_type: 0,
    temp_id: '',
    attrs: [],
    items: [
      {
        pic: '',
        price: 0,
        cost: 0,
        ot_price: 0,
        stock: 0,
        bar_code: '',
        integral: 0
      }
    ],
    header: [],
    selectRule: ''
  }
  attrs.value = []
  manyFormValidate.value = []
  specValueInputs.value = {}

  oneFormValidate.value = [
    {
      imageArr: [],
      pic: '',
      price: 2,
      cost: 0,
      ot_price: 0,
      stock: 0,
      seckill_stock: 0,
      seckill_price: 0,
      pink_stock: 0,
      pink_price: 0,
      bar_code: '',
      weight: 0,
      volume: 0,
      brokerage: 0,
      brokerage_two: 0,
      integral: 0
    }
  ]

  formRef.value?.resetFields()
}

// 详情
const getInfo = (id) => {
  // let that = this;
  return StoreProductApi.getStoreProductInfo(id)
    .then(async (res) => {
      let data = res.productInfo
      console.log('data:', data)
      postageSet.value = false
      if (data) {
        // let cate_id = parseInt(data.cate_id) || 0;
        if (data.temp_id > 0) postageSet.value = true
        attrs.value = data.items || []
        formValidate.value = data
        formValidate.value.cate_id = Number(data.cate_id)
        if (formValidate.value.shopId) {
          console.log('shopId:', formValidate.value.shopId)
          await getTree(formValidate.value.shopId)
        }
        oneFormValidate.value = [data.attr]
        formValidate.value.header = []
        manyFormValidate.value = []
        if (data.spec_type === 1) rebuildSkuRows(data.attrs)
        console.log('data2:', formValidate.value.spec_type)
        if (data.spec_type === 0) {
          manyFormValidate.value = []
        } else {
          oneFormValidate.value = [
            {
              imageArr: [],
              pic: '',
              price: 0,
              cost: 0,
              ot_price: 0,
              stock: 0,
              seckill_stock: 0,
              seckill_price: 0,
              pink_stock: 0,
              pink_price: 0,
              bar_code: '',
              weight: 0,
              volume: 0,
              brokerage: 0,
              brokerage_two: 0,
              integral: 0
            }
          ]

          console.log('spec_type2:', formValidate.value.spec_type)
        }
      }

      ruleList.value = res.ruleList
      templateList.value = res.tempList
    })
    .catch((res) => {
      console.log('err:' + res)
    })
}

const skuSignature = (values: string[]) => [...values].sort().join(',')

const skuValues = () => {
  if (
    !attrs.value.length ||
    attrs.value.some((item) => !item.value?.trim() || !item.detail?.length)
  )
    return []
  return attrs.value.reduce(
    (result, item) => result.flatMap((values) => item.detail.map((value) => [...values, value])),
    [[]] as string[][]
  )
}

const rebuildSkuRows = (savedRows = manyFormValidate.value) => {
  const combinations = skuValues()
  if (combinations.length > 100) {
    message.warning('规格组合不能超过 100 个，请减少规格值')
    return
  }
  const rowsBySku = new Map(
    savedRows.map((row) => [row.sku || skuSignature(Object.values(row.detail || {})), row])
  )
  manyFormValidate.value = combinations.map((values) => {
    const sku = skuSignature(values)
    const saved = rowsBySku.get(sku)
    const detail = Object.fromEntries(attrs.value.map((item, index) => [item.value, values[index]]))
    return {
      pic: formValidate.value.image,
      price: formValidate.value.price,
      cost: formValidate.value.cost,
      ot_price: 0,
      stock: 0,
      bar_code: '',
      integral: 0,
      ...saved,
      sku,
      detail,
      ...Object.fromEntries(values.map((value, index) => [`value${index + 1}`, value]))
    }
  })
}

const syncPriceSettings = () => {
  const settings = {
    price: Number(formValidate.value.price || 0),
    cost: Number(formValidate.value.cost || 0)
  }
  oneFormValidate.value.forEach((item) => Object.assign(item, settings))
  manyFormValidate.value.forEach((item) => Object.assign(item, settings))
}

/** 获得分类树 */
const getTree = async (val) => {
  const data = await ProductCategoryApi.getCategoryList({ shopId: val })
  // const tree = handleTree3(data, 'id', 'parentId')
  // console.log('tree:',tree)
  //const menu = { id: 0, name: '顶级分类', children: tree }
  // 兼容历史新增时未绑定店铺的分类，明确属于其他店铺的分类仍不展示。
  categoryTree.value = handleTree(data.filter((item) => item.shopId == null || Number(item.shopId) === Number(val))
    .sort((a, b) => (a.sort || 0) - (b.sort || 0) || a.id - b.id), 'id', 'parentId')
}

// 改变规格
const changeSpec = () => {
  if (formValidate.value.spec_type === 1) rebuildSkuRows()
}

const applyRule = async (ruleName) => {
  if (!ruleName) return
  const rule = ruleList.value.find((item) => item.ruleName === ruleName)
  if (!rule) return
  if (attrs.value.length) {
    try {
      await ElMessageBox.confirm(
        '套用模板会替换当前规格，已填写的 SKU 数据可能被移除。',
        '确认套用模板',
        {
          type: 'warning',
          confirmButtonText: '替换',
          cancelButtonText: '取消'
        }
      )
    } catch {
      formValidate.value.selectRule = ''
      return
    }
  }
  attrs.value = rule.ruleValue.map((item) => ({ value: item.value, detail: [...item.detail] }))
  specValueInputs.value = {}
  rebuildSkuRows([])
}

const addSpec = () => {
  attrs.value.push({ value: '', detail: [] })
}

const removeSpec = (index) => {
  attrs.value.splice(index, 1)
  rebuildSkuRows()
}

const addSpecValue = (index) => {
  const value = specValueInputs.value[index]?.trim()
  if (!value) return
  const details = attrs.value[index].detail
  if (details.includes(value)) {
    message.warning('规格值不能重复')
    return
  }
  details.push(value)
  specValueInputs.value[index] = ''
  rebuildSkuRows()
}

const removeSpecValue = (specIndex, valueIndex) => {
  attrs.value[specIndex].detail.splice(valueIndex, 1)
  rebuildSkuRows()
}
</script>

<style scoped>
.input-width {
  width: 40%;
}

.mb15 {
  margin-bottom: 15px !important;
}
.mb5 {
  margin-bottom: 5px !important;
}
.mr20 {
  margin-right: 20px !important;
}

.mr5 {
  margin-right: 5px !important;
}
.mr15 {
  margin-right: 15px !important;
}
.ml95 {
  margin-left: 95px !important;
}
.mt10 {
  margin-top: 10px;
}

.spec-editor {
  width: 100%;
}

.spec-card {
  padding: 12px;
  margin-bottom: 10px;
  border: 1px solid var(--el-border-color-light);
  border-radius: 4px;
}

.spec-card__header,
.spec-card__values,
.price-settings {
  display: flex;
  gap: 8px;
  align-items: center;
  flex-wrap: wrap;
}

.spec-card__header .el-input {
  width: 180px;
}

.spec-card__values {
  margin-top: 10px;
}

.spec-value-input {
  width: 220px;
}

.price-settings .el-input-number {
  width: 130px;
}

.spec-hint {
  margin-left: 10px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.acea-row {
  display: -webkit-box;
  display: -moz-box;
  display: -webkit-flex;
  display: -ms-flexbox;
  display: flex;
  -webkit-box-lines: multiple;
  -moz-box-lines: multiple;
  -o-box-lines: multiple;
  -webkit-flex-wrap: wrap;
  -ms-flex-wrap: wrap;
  flex-wrap: wrap;
  /* 辅助类 */
}
.acea-row.row-middle {
  -webkit-box-align: center;
  -moz-box-align: center;
  -o-box-align: center;
  -ms-flex-align: center;
  -webkit-align-items: center;
  align-items: center;
}
</style>
