import type { UserVO } from '@/api/member/user'

// 管理端服务端以 mobile 返回手机号，以 YYYY-MM-DD 字符串保存生日。
export type MemberProfile = Omit<Partial<UserVO>, 'birthday'> & {
  mobile?: string
  birthday?: string
  createTime?: string
  cardName?: string
  loginIp?: string
}
