<script setup>
import { onShow, onHide } from '@dcloudio/uni-app'

import { resumeQueue, pauseQueue } from '@/utils/offline-queue'

// 冷启动首页即登录页（pages.json 第一项），未登录场景无需额外 reLaunch；
// 已登录场景由各页面 sync 的身份校验兜底，避免启动早期路由操作引发 APP 闪退。
onShow(resumeQueue)
onHide(pauseQueue)
</script>

<style lang="scss">
page {
  --gothic-page-bg: #1a1a1a;
  --gothic-card-bg: #24211f;
  --gothic-card-sub-bg: #2d2825;
  --gothic-text: #f5f0e8;
  --gothic-text-secondary: #b8aea1;
  --gothic-text-disabled: #7f756b;
  --gothic-border: #44382d;
  --gothic-border-light: #332d27;
  --gothic-gold: #b8860b;
  --gothic-gold-hover: #cda143;
  --gothic-gold-active: #9d7109;
  --gothic-on-gold: #17130c;
  --gothic-gold-text: #d6b66b;
  --gothic-gold-text-hover: #e6cd94;
  --gothic-gold-soft: rgba(184, 134, 11, 0.12);
  --gothic-gold-border-soft: rgba(184, 134, 11, 0.45);
  --gothic-red: #8b0000;
  --gothic-success: #9bb89e;
  --gothic-warning: #e4bd70;
  --gothic-danger: #ed9994;
  --gothic-info: #b8aea1;
  --gothic-shadow: 0 16rpx 48rpx rgba(0, 0, 0, 0.24);
  --gothic-mask: rgba(10, 8, 7, 0.8);
  --staff-font-heading: 'Noto Serif SC', 'Songti SC', 'SimSun', Georgia, serif;
  --staff-font-body: -apple-system, BlinkMacSystemFont, 'PingFang SC', 'Microsoft YaHei', sans-serif;
  min-height: 100%;
  color: var(--gothic-text);
  background: var(--gothic-page-bg);
  font-size: 28rpx;
  font-family: var(--staff-font-body);
}
button, input, textarea { font-family: var(--staff-font-body); }
button[type='primary'] {
  color: var(--gothic-on-gold);
  background: var(--gothic-gold);
  font-weight: 600;
}
input, textarea { color: var(--gothic-text); }
@import './styles/staff-ui.scss';
</style>
