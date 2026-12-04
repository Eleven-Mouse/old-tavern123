<script lang="ts" setup>
import { propTypes } from '@/utils/propTypes'
import { useDesign } from '@/hooks/web/useDesign'

defineOptions({ name: 'ContentWrap' })

const { getPrefixCls } = useDesign()

const prefixCls = getPrefixCls('content-wrap')

defineProps({
  title: propTypes.string.def(''),
  message: propTypes.string.def('')
})
</script>

<template>
  <ElCard :class="[prefixCls, 'mb-16px']" shadow="never">
    <template v-if="title" #header>
      <div class="flex items-center">
        <span class="text-16px font-700 flex items-center">
          <span class="gothic-title-bar"></span>
          {{ title }}
        </span>
        <ElTooltip v-if="message" effect="dark" placement="right">
          <template #content>
            <div class="max-w-200px">{{ message }}</div>
          </template>
          <Icon :size="14" class="ml-5px" icon="ep:question-filled" />
        </ElTooltip>
        <div class="flex flex-grow pl-20px">
          <slot name="header"></slot>
        </div>
      </div>
    </template>
    <div>
      <slot></slot>
    </div>
  </ElCard>
</template>

<style lang="scss">
$prefixCls: #{$namespace}-content-wrap;

.#{$prefixCls} {
  /* 标题左侧金色装饰条（哥特仪式感） */
  .gothic-title-bar {
    display: inline-block;
    width: 3px;
    height: 14px;
    margin-right: 8px;
    background: linear-gradient(180deg, #d6ba8a, #9d7b3f);
    border-radius: 2px;
  }

  .#{$elNamespace}-card__header {
    letter-spacing: 0.5px;
  }
}
</style>
