<template>
  <div
    :class="prefixCls"
    class="h-[100%] relative <sm:px-10px <xl:px-10px <md:px-10px"
  >
    <div class="relative h-full flex mx-auto">
      <div
        :class="`${prefixCls}__left flex-1 bg-gray-500 bg-opacity-20 relative p-30px <xl:hidden`"
      >
        <!-- 左上角的 logo + 系统标题 -->
        <div class="flex items-center relative text-white">
          <img alt="旧约酒馆" class="w-48px h-48px mr-10px object-cover rounded-4px flex-shrink-0" src="@/assets/imgs/tavern-logo.jpg" />
          <span class="text-20px font-bold">{{ underlineToHump(appStore.getTitle) }}</span>
        </div>
        <!-- 左边的背景图 + 欢迎语 -->
        <div class="flex justify-center items-center h-[calc(100%-60px)]">
          <TransitionGroup
            appear
            enter-active-class="animate__animated animate__bounceInLeft"
            tag="div"
          >
            <img key="1" alt="" class="w-500px" src="@/assets/imgs/login_bg.png" />
            <div key="2" class="text-3xl text-white" style="text-align: center;">{{ t('login.welcome') }}</div>
            <!-- <div key="3" class="mt-5 font-normal text-white text-14px">
              {{ t('login.message') }}
            </div> -->
          </TransitionGroup>
        </div>
      </div>
      <div class="flex-1 p-30px <sm:p-10px relative">
        <!-- 右上角的主题、语言选择 -->
        <div
          class="flex justify-between items-center text-[#5a5244] dark:text-[#e8e2d6] @2xl:justify-end @xl:justify-end"
        >
          <div class="flex items-center @2xl:hidden @xl:hidden">
            <img alt="旧约酒馆" class="w-48px h-48px mr-10px object-cover rounded-4px flex-shrink-0" src="@/assets/imgs/tavern-logo.jpg" />
            <span class="text-20px font-bold">{{ underlineToHump(appStore.getTitle) }}</span>
          </div>
          <div class="flex justify-end items-center space-x-10px">
            <!-- <ThemeSwitch /> -->
            <!-- <LocaleDropdown class="<xl:text-white dark:text-white" /> -->
          </div>
        </div>
        <!-- 右边的登录界面 -->
        <Transition appear enter-active-class="animate__animated animate__bounceInRight">
      
          <div
            class="h-full flex items-center m-auto w-[100%] @2xl:max-w-500px @xl:max-w-500px @md:max-w-500px @lg:max-w-500px"
          >
            <!-- 账号登录 -->
            <LoginForm class="p-20px h-auto m-auto" />
            <!-- 手机登录 -->
            <!-- <MobileForm class="p-20px h-auto m-auto <xl:(rounded-3xl light:bg-white)" />
             二维码登录 -->
            <!-- <QrCodeForm class="p-20px h-auto m-auto <xl:(rounded-3xl light:bg-white)" />
             注册 -->
            <!-- <RegisterForm class="p-20px h-auto m-auto <xl:(rounded-3xl light:bg-white)" /> -->
            <!-- 三方登录 -->
            <!-- <SSOLoginVue class="p-20px h-auto m-auto <xl:(rounded-3xl light:bg-white)" /> --> 
          </div>
        </Transition>
      </div>
    </div>
  </div>
</template>
<script lang="ts" name="Login" setup>
import { underlineToHump } from '@/utils'

import { useDesign } from '@/hooks/web/useDesign'
import { useAppStore } from '@/store/modules/app'
//import { ThemeSwitch } from '@/layout/components/ThemeSwitch'
//import { LocaleDropdown } from '@/layout/components/LocaleDropdown'

import { LoginForm } from './components'
// import { LoginForm, MobileForm, QrCodeForm, RegisterForm, SSOLoginVue } from './components'

const { t } = useI18n()
const appStore = useAppStore()
const { getPrefixCls } = useDesign()
const prefixCls = getPrefixCls('login')
</script>

<style lang="scss" scoped>
$prefix-cls: #{$namespace}-login;

.#{$prefix-cls} {
  /* 白天（默认）：羊皮纸暖金氛围 */
  background:
    radial-gradient(ellipse 80% 60% at 75% 15%, rgba(184, 146, 74, 0.1), transparent 60%),
    radial-gradient(ellipse 60% 50% at 15% 85%, rgba(107, 79, 160, 0.06), transparent 55%),
    #f6f3ec;

  &__left {
    /* 左侧品牌区：保持暗黑哥特氛围（两模式一致） */
    background-color: rgba(13, 11, 18, 0.35);

    &::before {
      position: absolute;
      top: 0;
      left: 0;
      z-index: -1;
      width: 100%;
      height: 100%;
      background-image: url('@/assets/svgs/login-bg.svg');
      background-position: center;
      background-repeat: no-repeat;
      filter: brightness(0.5) saturate(0.7);
      content: '';
    }

    &::after {
      position: absolute;
      top: 0;
      left: 0;
      z-index: -1;
      width: 100%;
      height: 100%;
      background: linear-gradient(160deg, transparent 40%, rgba(13, 11, 18, 0.85) 100%);
      content: '';
    }
  }

  /* 登录卡片：白底 + 暖金描边 + 金色顶线 */
  :deep(.login-form) {
    background: rgba(255, 255, 255, 0.85);
    border: 1px solid var(--gothic-border, #ded8cc);
    border-radius: 6px;
    box-shadow: var(--gothic-overlay-shadow, 0 16px 48px rgba(74, 58, 28, 0.16));
    backdrop-filter: blur(8px);
    position: relative;
    overflow: hidden;

    &::before {
      position: absolute;
      top: 0;
      left: 0;
      width: 100%;
      height: 1px;
      background: linear-gradient(90deg, transparent, rgba(184, 146, 74, 0.6), transparent);
      content: '';
    }
  }

  /* 暗黑模式：深邃夜幕 + 紫金雾光 + 雾玻璃卡片 */
  html.dark & {
    background:
      radial-gradient(ellipse 80% 60% at 75% 15%, rgba(107, 79, 160, 0.18), transparent 60%),
      radial-gradient(ellipse 60% 50% at 15% 85%, rgba(184, 146, 74, 0.08), transparent 55%),
      #0d0b12;

    .login-form {
      background: rgba(22, 19, 32, 0.72);
      border-color: #2c2638;
      box-shadow:
        0 16px 48px rgba(0, 0, 0, 0.55),
        inset 0 1px 0 rgba(255, 255, 255, 0.03);
    }
  }
}
</style>
