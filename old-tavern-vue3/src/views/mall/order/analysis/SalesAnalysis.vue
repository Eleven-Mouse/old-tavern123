<template>
  <div class="sales-analysis">
    <ContentWrap>
      <header class="analysis-heading">
        <div><h2>经营数据</h2><p>旧约酒馆 · 看清销量、商品表现与营业节奏</p></div>
        <el-button v-if="canExport" :loading="exporting" :disabled="!result || loading || changed || !!error" @click="exportCurrent">导出全部记录</el-button>
      </header>
      <el-form inline class="analysis-filters" @submit.prevent="search">
        <el-form-item label="营业日">
          <el-select v-model="form.preset" @change="changePreset">
            <el-option v-for="item in presets" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.preset === 'custom'" label="日期范围">
          <el-date-picker v-model="form.dates" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始营业日" end-placeholder="结束营业日" @change="search" />
        </el-form-item>
        <el-form-item v-for="filter in filters" :key="filter.field" :label="filter.label">
          <el-select v-model="form[filter.field]" clearable filterable :placeholder="`全部${filter.label}`">
            <el-option v-for="option in result?.options[filter.options] || []" :key="option.id" :label="filter.field === 'categoryId' ? categoryNames[option.id] || option.name : option.name" :value="option.id" />
          </el-select>
        </el-form-item>
        <el-form-item><el-button type="primary" :loading="loading" :disabled="!canQuery" @click="search">查询 / 刷新</el-button><el-button @click="reset">重置</el-button></el-form-item>
      </el-form>
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <el-alert v-else-if="changed && result" title="筛选条件已修改，下方仍为上次查询结果；请查询后再导出。" type="warning" :closable="false" />
      <p v-if="result" class="analysis-note">{{ result.startDate }} 至 {{ result.endDate }} · Asia/Shanghai · {{ result.dayStart }} 营业日分界 · 按下单营业日统计已结账堂食订单，非收款日到账报表</p>
    </ContentWrap>

    <div v-if="loading" class="analysis-loading"><el-skeleton :rows="8" animated /></div>
    <template v-else-if="result">
      <div class="analysis-metrics">
        <article><span>分摊销售实收</span><strong>{{ money(result.summary.salesAmount) }}</strong><small>按整单原价占比分摊后筛选</small></article>
        <article><span>匹配订单</span><strong>{{ result.summary.orderCount }} <small>笔</small></strong><small>加单按业务订单计数，不等于开台次数</small></article>
        <article><span>销售数量</span><strong>{{ result.summary.quantity }} <small>份</small></strong><small>{{ unitText || '暂无销售明细' }}；非实际出品数</small></article>
        <article><span>参考销售毛利</span><strong>{{ money(result.summary.grossProfit) }}</strong><small>仅扣原料成本，不含人工、租金等费用</small></article>
      </div>
      <ContentWrap>
        <div class="analysis-toolbar">
          <el-tabs v-model="view" @tab-change="switchView">
            <el-tab-pane v-for="tab in tabs" :key="tab.value" :label="tab.label" :name="tab.value" />
          </el-tabs>
          <el-radio-group v-if="view === 'product'" v-model="sort" @change="search">
            <el-radio-button label="hot">畅销榜</el-radio-button><el-radio-button label="slow">滞销榜</el-radio-button>
          </el-radio-group>
        </div>
        <p v-if="result.previousStartDate" class="analysis-note">前移7天对应区间：{{ result.previousStartDate }} 至 {{ result.previousEndDate }}，{{ result.previousQuantity }} 份；数量变化 {{ changeRate }}。本周默认截至当前营业日，比较区间同长度；自定义超过7天时区间可能重叠。</p>
        <el-alert v-if="qualityNote" :title="qualityNote" type="warning" :closable="false" class="mb-16px" />
        <p v-if="view === 'product'" class="analysis-note">在售零销量商品参与滞销排序；已有销量依历史快照统计。规格见经营明细。</p>
        <p v-if="view === 'server'" class="analysis-note">销量按订单服务员归属；绑定次数按实际操作人，且仅计匹配订单内的操作。不等于永久归属或复购业绩，不据此直接计算提成。</p>
        <p v-if="view === 'table'" class="analysis-note">按订单桌台快照归集；订单均额不是整桌账单均额，高峰图按下单小时统计。</p>
        <div v-if="result.total" class="analysis-charts">
          <section><h3>{{ view === 'month' ? '月度销售趋势' : view === 'table' ? '下单时段分布' : '营业日销售趋势' }}</h3><Echart :key="view + '-trend'" :options="trendOptions" height="280px" /></section>
          <section><h3>{{ view === 'product' && sort === 'slow' ? '滞销商品 Top 10（份）' : '畅销商品 Top 10（份）' }}</h3><Echart :key="view + sort + '-ranking'" :options="rankingOptions" height="280px" /></section>
          <section v-if="view === 'product'"><h3>历史品类组合销量分布（份）</h3><Echart :options="categoryOptions" height="280px" /><p class="analysis-note">多品类快照按组合归集，每条销售只计一次；名称采用当前品类目录，历史编号仍保留。</p></section>
        </div>
        <el-empty v-if="!result.total" description="当前条件暂无记录，可调整营业日或筛选条件后查询" />
        <template v-else>
          <el-table v-if="view === 'detail'" :data="detailRows" stripe>
            <el-table-column prop="orderNo" label="业务订单号" min-width="190" />
            <el-table-column prop="createTime" label="下单时间" min-width="180" :formatter="dateFormatter" />
            <el-table-column prop="title" label="商品" min-width="150" /><el-table-column prop="spec" label="规格" min-width="110" />
            <el-table-column prop="tableCode" label="桌号" width="90" /><el-table-column prop="quantity" label="份数" width="80" /><el-table-column prop="unitName" label="单位快照" width="100" />
            <el-table-column label="分摊实收" width="130"><template #default="{ row }">{{ money(row.salesAmount) }}</template></el-table-column>
            <el-table-column label="成本" width="130"><template #default="{ row }">{{ money(row.costAmount) }}</template></el-table-column>
            <el-table-column label="参考毛利" width="130"><template #default="{ row }">{{ money(row.grossProfit) }}</template></el-table-column>
            <el-table-column prop="dataNote" label="数据说明" min-width="180" />
          </el-table>
          <el-table v-else :data="groupRows" stripe>
            <el-table-column prop="name" :label="view === 'month' ? '营业月' : view === 'table' ? '桌台' : view === 'server' ? '服务员' : '商品'" min-width="160" />
            <el-table-column prop="summary.orderCount" label="匹配订单数" min-width="110" /><el-table-column prop="summary.quantity" label="销量（份）" min-width="110" />
            <el-table-column v-if="view === 'product' || view === 'week'" label="单位数量（快照）" min-width="150"><template #default="{ row }">{{ formatUnits(result.productUnits?.[String(row.id)]) || '无销售单位快照' }}</template></el-table-column>
            <el-table-column label="分摊实收" min-width="130"><template #default="{ row }">{{ money(row.summary.salesAmount) }}</template></el-table-column>
            <el-table-column label="原料成本" min-width="130"><template #default="{ row }">{{ money(row.summary.costAmount) }}</template></el-table-column>
            <el-table-column label="参考销售毛利" min-width="140"><template #default="{ row }">{{ money(row.summary.grossProfit) }}</template></el-table-column>
            <el-table-column prop="summary.cupCount" label="计杯商品数量" min-width="130" />
            <el-table-column v-if="view === 'table'" label="匹配订单均额" min-width="140"><template #default="{ row }">{{ money(row.averageAmount) }}</template></el-table-column>
            <el-table-column v-if="view === 'server'" prop="bindingEventCount" label="实际绑定操作次数" min-width="160" />
          </el-table>
          <el-pagination v-model:current-page="pageNo" v-model:page-size="pageSize" :total="result.total" :page-sizes="[20, 50, 100]" layout="total, sizes, prev, pager, next" class="analysis-pagination" @current-change="loadPage" @size-change="search" />
        </template>
        <details class="analysis-rules"><summary>统计口径与数据说明</summary>
          <p>取消、未结账、已退款和已删除订单不纳入；赠饮保留真实原料成本。订单当前状态变化可能使历史区间重新查询的结果变化，不能替代财务收款流水。</p>
          <p>实收先按整单原价占比分摊，再按品类、商品、桌台、服务员筛选。缺失成本或金额显示“未知”，不会用当前商品价格、成本补算历史。</p>
          <p>品类筛选依销售快照；缺失品类无法归属，不能据此认定零销量。筛选选项来自本区间销售记录及在售商品，历史名称可能仅保留编号。</p>
          <p>图表金额缺失时留空；销量以份数展示，杯、瓶等单位明细见指标卡与经营明细。导出包含当前条件的全部记录及统计口径。</p>
        </details>
      </ContentWrap>
    </template>
  </div>
</template>

<script setup lang="ts">
import type { EChartsOption } from 'echarts'
import { Echart } from '@/components/Echart'
import * as Api from '@/api/mall/order/salesAnalysis'
import type { ReportGroup } from '@/api/mall/order/reporting'
import { getCategoryList, type CategoryVO } from '@/api/mall/product/category'
import { resolveReportShop } from '@/views/mall/salary/reportShop'
import { useUserStore } from '@/store/modules/user'
import download from '@/utils/download'
import { dateFormatter } from '@/utils/formatTime'

const user = useUserStore()
const permits = (permission: string) => user.getPermissions.some(value => value === '*:*:*' || value === permission)
const canQuery = computed(() => permits('order:analysis:query'))
const canExport = computed(() => permits('order:analysis:export'))
const presets: { value: Api.Preset; label: string }[] = [{ value: 'today', label: '今日' }, { value: 'yesterday', label: '昨日' }, { value: 'thisWeek', label: '本周' }, { value: 'lastWeek', label: '上周' }, { value: 'thisMonth', label: '本月' }, { value: 'lastMonth', label: '上月' }, { value: 'custom', label: '自定义' }]
const tabs: { value: Api.AnalysisView; label: string }[] = [{ value: 'week', label: '周销量对比' }, { value: 'month', label: '月度汇总' }, { value: 'product', label: '商品排行' }, { value: 'table', label: '桌台分析' }, { value: 'server', label: '服务员分析' }, { value: 'detail', label: '经营明细' }]
const filters = [{ field: 'categoryId', label: '品类', options: 'categories' }, { field: 'productId', label: '商品', options: 'products' }, { field: 'tableId', label: '桌台', options: 'tables' }, { field: 'serverId', label: '服务员', options: 'servers' }] as const
const empty = () => ({ preset: 'thisWeek' as Api.Preset, dates: undefined as [string, string] | undefined, categoryId: '', productId: '', tableId: '', serverId: '' })
const form = reactive(empty())
const view = ref<Api.AnalysisView>('week'), sort = ref<'hot' | 'slow'>('hot')
const pageNo = ref(1), pageSize = ref(20), shopId = ref<number>()
const result = ref<Api.AnalysisResult>(), applied = ref<Api.AnalysisQuery>()
const loading = ref(false), exporting = ref(false), error = ref('')
const categoryNames = ref<Record<string, string>>({})
const query = (): Api.AnalysisQuery => ({ shopId: shopId.value, period: view.value === 'week' ? 'week' : 'range', preset: form.preset, view: view.value, sort: view.value === 'product' ? sort.value : 'hot', pageNo: pageNo.value, pageSize: pageSize.value,
  startDate: form.preset === 'custom' ? form.dates?.[0] : undefined, endDate: form.preset === 'custom' ? form.dates?.[1] : undefined,
  categoryId: form.categoryId || undefined, productId: form.productId ? Number(form.productId) : undefined, tableId: form.tableId ? Number(form.tableId) : undefined, serverId: form.serverId ? Number(form.serverId) : undefined })
const changed = computed(() => JSON.stringify(query()) !== JSON.stringify(applied.value))
const money = (value: number | null | undefined) => value == null ? '未知' : `¥ ${Number(value).toFixed(2)}`
const formatUnits = (units?: Record<string, number>) => Object.entries(units || {}).map(([unit, quantity]) => `${quantity}${unit}`).join(' / ')
const unitText = computed(() => formatUnits(result.value?.units))
const changeRate = computed(() => !result.value?.previousQuantity ? '无可比基数' : `${((result.value.summary.quantity / result.value.previousQuantity - 1) * 100).toFixed(2)}%`)
const qualityNote = computed(() => {
  const data = result.value
  if (!data) return ''
  const notes: string[] = []
  if (data.summary.missingCostLines) notes.push(`${data.summary.missingCostLines}条成本缺失，参考毛利未知`)
  if (data.summary.unallocatedLines) notes.push(`${data.summary.unallocatedLines}条实收无法分摊，已知金额${money(data.summary.knownSalesAmount)}`)
  if (data.excludedUnknownCategoryLines) notes.push(`${data.excludedUnknownCategoryLines}条缺少品类快照，已从当前品类筛选中排除`)
  if (data.summary.unknownUnitQuantity) notes.push(`${data.summary.unknownUnitQuantity}份单位待核对`)
  return notes.join('；')
})
const detailRows = computed(() => result.value?.rows as Api.Detail[] || [])
const groupRows = computed(() => result.value?.rows as (ReportGroup | Api.Bucket)[] || [])
const trendOptions = computed<EChartsOption>(() => {
  const rows = view.value === 'table' ? result.value?.hours : view.value === 'month' ? result.value?.months : result.value?.trend
  const hourly = view.value === 'table'
  return { tooltip: { trigger: 'axis', renderMode: 'richText' }, grid: { left: 60, right: 20, top: 25, bottom: 45 }, xAxis: { type: 'category', data: rows?.map(row => row.name) || [] }, yAxis: { type: 'value', name: hourly ? '订单数' : '分摊实收（元）' }, series: [{ type: hourly ? 'bar' : 'line', data: rows?.map(row => hourly ? row.summary.orderCount : row.summary.salesAmount) || [], itemStyle: { color: '#409eff' } }] }
})
const rankingOptions = computed<EChartsOption>(() => {
  const rows = [...(result.value?.ranking || [])].reverse()
  return { tooltip: { trigger: 'axis', renderMode: 'richText' }, grid: { left: 120, right: 35, top: 15, bottom: 25 }, xAxis: { type: 'value', minInterval: 1 }, yAxis: { type: 'category', data: rows.map(row => row.name), axisLabel: { width: 100, overflow: 'truncate' } }, series: [{ type: 'bar', data: rows.map(row => row.summary.quantity), itemStyle: { color: '#67c23a' } }] }
})
const categoryOptions = computed<EChartsOption>(() => ({
  tooltip: { trigger: 'item', renderMode: 'richText' },
  series: [{ type: 'pie', radius: ['35%', '65%'], data: result.value?.categories.map(row => ({
    name: row.name === '未归类' ? row.name : row.name.split(',').map(id => categoryNames.value[id] || `品类 #${id}`).join(' / '), value: row.summary.quantity
  })) || [], label: { overflow: 'truncate', width: 100 } }]
}))
let generation = 0, disposed = false
const load = async (preserveRange = false) => {
  const run = ++generation
  const previousRange = preserveRange && result.value ? { startDate: result.value.startDate, endDate: result.value.endDate } : undefined
  if (!canQuery.value) { error.value = '当前账号没有经营分析查询权限。'; result.value = undefined; applied.value = undefined; loading.value = false; return }
  if (form.preset === 'custom' && (!form.dates || form.dates[1] < form.dates[0] || (Date.parse(form.dates[1]) - Date.parse(form.dates[0])) / 86400000 >= 366)) {
    error.value = '请选择完整、顺序正确且不超过366天的营业日范围。'; result.value = undefined; applied.value = undefined; loading.value = false; return
  }
  loading.value = true; error.value = ''; result.value = undefined; applied.value = undefined
  try {
    if (!shopId.value) {
      const scope = await resolveReportShop()
      if (disposed || run !== generation) return
      if (scope.error) { error.value = scope.error; return }
      shopId.value = scope.shopId
    }
    const selected = query()
    const data = await Api.getAnalysis(previousRange ? { ...selected, ...previousRange, preset: 'custom' } : selected)
    if (disposed || run !== generation) return
    result.value = data; applied.value = selected
  } catch { if (!disposed && run === generation) error.value = '经营数据读取失败，请核对本店配置、日期与权限后重新查询。' }
  finally { if (run === generation) loading.value = false }
}
const loadPage = () => {
  const { pageNo: _pageNo, pageSize: _pageSize, ...current } = query()
  const { pageNo: _oldPage, pageSize: _oldSize, ...previous } = applied.value || {} as Api.AnalysisQuery
  return JSON.stringify(current) !== JSON.stringify(previous) ? search() : load(true)
}
const search = () => { pageNo.value = 1; return load() }
const changePreset = () => { form.dates = undefined; if (form.preset !== 'custom') return search() }
const reset = () => { Object.assign(form, empty()); sort.value = 'hot'; return search() }
const switchView = () => {
  if (view.value === 'month' || view.value === 'week') {
    form.preset = view.value === 'month' ? 'thisMonth' : 'thisWeek'
    form.dates = undefined
  }
  return search()
}
const exportCurrent = async () => {
  if (!applied.value || !result.value || changed.value || loading.value || exporting.value || !canExport.value || error.value) return
  // 固定已查询的实际日期，避免跨营业日下载时快捷日期自动滚动。
  const selected = { ...applied.value, preset: 'custom' as const, startDate: result.value.startDate, endDate: result.value.endDate }
  const { pageNo: _pageNo, pageSize: _pageSize, ...params } = selected
  exporting.value = true
  try { const data = await Api.exportAnalysis(params); if (!disposed) download.excel(data, `旧约酒馆经营统计-${selected.startDate}-${selected.endDate}.xlsx`) }
  catch { if (!disposed) useMessage().error('导出失败，请重试') }
  finally { exporting.value = false }
}
onMounted(() => {
  load()
  if (permits('product:category:query')) getCategoryList({}).then(data => {
    if (!disposed) categoryNames.value = Object.fromEntries((data as CategoryVO[]).map(item => [String(item.id), item.name]))
  }).catch(() => { /* 名称不可用时保留历史品类编号，销售查询仍可重试。 */ })
})
onBeforeUnmount(() => { disposed = true; generation++ })
let deactivated = false
onDeactivated(() => { deactivated = true; generation++ })
onActivated(() => {
  if (deactivated) { deactivated = false; return search() }
})
</script>

<style scoped lang="scss">
.analysis-heading { display: flex; justify-content: space-between; align-items: center; gap: 16px; margin-bottom: 20px; h2 { margin: 0; font-size: 22px; } p { margin: 8px 0 0; color: var(--el-text-color-secondary); } }
.analysis-filters { .el-select { width: 170px; } }
.analysis-note, .analysis-rules { color: var(--el-text-color-secondary); font-size: 12px; line-height: 1.9; }
.analysis-metrics { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 16px; margin-bottom: 20px; article { padding: 20px; border: 1px solid var(--el-border-color-light); border-radius: 8px; background: var(--el-bg-color); } span, strong, small { display: block; } span, small { color: var(--el-text-color-secondary); } strong { margin: 12px 0; font-size: 26px; overflow-wrap: anywhere; small { display: inline; font-size: 14px; font-weight: normal; } } }
.analysis-toolbar { display: flex; align-items: center; gap: 16px; flex-wrap: wrap; .el-tabs { flex: 1; min-width: 260px; } }
.analysis-charts { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 20px; margin: 16px 0 24px; section { border: 1px solid var(--el-border-color-lighter); border-radius: 8px; padding: 12px; min-width: 0; } h3 { font-size: 14px; margin: 0 0 12px; } }
.analysis-pagination { margin-top: 20px; justify-content: flex-end; overflow-x: auto; }
.analysis-rules { margin-top: 24px; summary { cursor: pointer; } }
.analysis-loading { padding: 24px; background: var(--el-bg-color); }
@media (max-width: 1100px) { .analysis-metrics { grid-template-columns: repeat(2, minmax(0, 1fr)); } .analysis-charts { grid-template-columns: 1fr; } }
@media (max-width: 600px) { .analysis-heading { align-items: flex-start; flex-direction: column; } .analysis-metrics { grid-template-columns: 1fr; } .analysis-filters :deep(.el-date-editor) { width: 280px; } }
</style>
