<template>
  <el-tree
    ref="treeRef"
    class="cate-tree"
    :data="deptList"
    :expand-on-click-node="false"
    :props="defaultProps"
    default-expand-all
    highlight-current
    node-key="id"
    @node-click="handleNodeClick"
  />
</template>

<script lang="ts" name="StoreProductCateTree" setup>
import { ElTree } from 'element-plus'
import * as ProductCategoryApi from '@/api/mall/product/category'
import { defaultProps, handleTree } from '@/utils/tree'

const deptList = ref<Tree[]>([]) // 树形结构
const treeRef = ref<InstanceType<typeof ElTree>>()

/** 获得分类树 */
const getTree = async () => {
  const res = await ProductCategoryApi.getCategoryList('')
  deptList.value = []
  deptList.value.push(...handleTree(res.sort((a, b) => (a.sort || 0) - (b.sort || 0) || a.id - b.id)))
}

/** 处理分类被点击 */
const handleNodeClick = async (row: { [key: string]: any }) => {
  emits('node-click', row)
}
const emits = defineEmits(['node-click'])

/** 初始化 */
onMounted(async () => {
  await getTree()
})
</script>

<style lang="scss" scoped>
.cate-tree {
  :deep(.el-tree-node__content) {
    height: 32px;
    margin: 1px 0;
    border-radius: 4px;
    transition:
      background-color var(--transition-time-02),
      color var(--transition-time-02),
      box-shadow var(--transition-time-02);

      &:hover {
        background-color: rgba(184, 146, 74, 0.1);
      }

    .el-tree-node__label {
      letter-spacing: 0.5px;
      font-size: 13px;
    }
  }

  /* 选中节点：金色高亮 + 左侧指示条 */
  :deep(.el-tree-node.is-current > .el-tree-node__content) {
    color: var(--gothic-gold-text, #9d7b3f);
    font-weight: 600;
    background-color: rgba(184, 146, 74, 0.14);
    box-shadow: inset 3px 0 0 var(--gothic-gold, #b8924a);
  }

  :deep(.el-tree-node__expand-icon) {
    font-size: 14px;
    color: var(--gothic-text-secondary, #8a8274);

    &.is-leaf {
      color: transparent;
    }
  }
}
</style>
