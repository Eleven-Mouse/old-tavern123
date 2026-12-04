// 保留后台分类编号，按一级、二级顺序展示，隐藏没有可见父分类的二级分类。
export function arrangeMenuCategories(categories) {
  return categories.filter(item => !item.parentId).flatMap(parent => [
    { ...parent, rootId: parent.id, isChild: false },
    ...categories.filter(item => String(item.parentId) === String(parent.id))
      .map(item => ({ ...item, rootId: parent.id, isChild: true }))
  ])
}
