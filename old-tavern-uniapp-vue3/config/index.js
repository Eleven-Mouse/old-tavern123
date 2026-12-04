// 顾客端所有构建统一使用测试后端，避免真机误连自身 localhost；正式地址另行确认。
const TEST_SERVER_URL = 'https://old-tavern-local-test-336585-6-1518512117.sh.run.tcloudbase.com'

// #ifdef APP-PLUS || H5 || MP-WEIXIN
export const VUE_APP_SERVER_URL = TEST_SERVER_URL
export const VUE_APP_API_URL = VUE_APP_SERVER_URL + '/app-api'
// #endif

// 兼容数据库中已保存的本地及旧服务器文件地址。
export const FILE_URL_ORIGINS = ['http://localhost:48081', 'http://127.0.0.1:48081', 'https://apidc.yixiang.co', TEST_SERVER_URL]
export const VUE_APP_RESOURCES_URL = TEST_SERVER_URL + '/static'
export const VUE_APP_UPLOAD_URL = VUE_APP_API_URL + '/infra/file/upload'
export const APP_ID = 'wxdbdbc123c8c30b45'
export const DINE_ONLINE_PAYMENT_ENABLED = false

// 开发阶段临时配置（上线前必须关闭）
export const DEV_CONFIG = {
  // 线上与联调均不跳过登录逻辑；桌码堂食流程本身不依赖登录。
  skipLogin: false,
}

const orderListStatus = {}

// -1:申请退款
// -2:退货成功
// 0:待发货；
// 1:待收货；
// 2:已收货；
// 3:待评价；
// -1:已退款

export const orderStatus = {
  0: '未支付',
  1: '待发货',
  2: '待收货',
  3: '待评价',
  4: '已完成',
  5: '退款中',
  6: '已退款',
  7: '退款',
}

export const orderReStatus = {
  0: '等待买家付款',
  // 1: '等待卖家发货',
  1: '卖家已发货',
  2: '等待买家待评价',
  3: '订单已完成',
  4: '订单退款中',
  5: '订单已退款',
  6: '退款已完成',
}

// export const orderReStatus = {
//   0: '等待买家付款',
//   1: '等待卖家发货',
//   2: '卖家已发货',
//   3: '等待买家待评价',
//   4: '订单已完成',
//   5: '订单退款中',
//   6: '订单已退款',
//   7: '退款已完成',
// }
