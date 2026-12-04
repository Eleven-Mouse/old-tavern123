import { defineStore } from 'pinia'
import { store } from '@/store'
import { cloneDeep } from 'lodash-es'
import remainingRouter from '@/router/modules/remaining'
import { flatMultiLevelRoutes, generateRoute, Layout } from '@/utils/routerHelper'
import { CACHE_KEY, useCache } from '@/hooks/web/useCache'
import { useUserStoreWithOut } from '@/store/modules/user'

const { wsCache } = useCache()

const hasVisibleFileConfig = (routes: AppCustomRouteRecordRaw[]): boolean =>
  routes.some((route) => route.visible && (
    route.component === 'infra/fileConfig/index' || hasVisibleFileConfig(route.children || [])
  ))

export interface PermissionState {
  routers: AppRouteRecordRaw[]
  addRouters: AppRouteRecordRaw[]
  menuTabRouters: AppRouteRecordRaw[]
}

export const usePermissionStore = defineStore('permission', {
  state: (): PermissionState => ({
    routers: [],
    addRouters: [],
    menuTabRouters: []
  }),
  getters: {
    getRouters(): AppRouteRecordRaw[] {
      return this.routers
    },
    getAddRouters(): AppRouteRecordRaw[] {
      return flatMultiLevelRoutes(cloneDeep(this.addRouters))
    },
    getMenuTabRouters(): AppRouteRecordRaw[] {
      return this.menuTabRouters
    }
  },
  actions: {
    async generateRoutes(): Promise<unknown> {
      return new Promise<void>(async (resolve) => {
        // 获得菜单列表，它在登录的时候，setUserInfoAction 方法中已经进行获取
        let res: AppCustomRouteRecordRaw[] = []
        if (wsCache.get(CACHE_KEY.ROLE_ROUTERS)) {
          res = wsCache.get(CACHE_KEY.ROLE_ROUTERS) as AppCustomRouteRecordRaw[]
        }
        const routerMap: AppRouteRecordRaw[] = generateRoute(res)
        const userStore = useUserStoreWithOut()
        const canQueryFileConfig = userStore.getRoles.includes('super_admin') ||
          userStore.getPermissions.includes('infra:file-config:query') ||
          userStore.getPermissions.includes('*:*:*')
        if (canQueryFileConfig && !hasVisibleFileConfig(res)) {
          routerMap.push({
            path: '/infrastructure',
            name: 'InfrastructureFileConfig',
            component: Layout,
            redirect: '/infrastructure/file-config',
            meta: { title: '基础设施', icon: 'ep:Setting', alwaysShow: true },
            children: [{
              path: 'file-config',
              name: 'InfrastructureFileConfigPage',
              component: () => import('@/views/infra/fileConfig/index.vue'),
              meta: { title: '文件配置', icon: 'ep:Document' }
            }]
          } as AppRouteRecordRaw)
        }
        // 动态路由，404一定要放到最后面
        this.addRouters = routerMap.concat([
          {
            path: '/:path(.*)*',
            redirect: '/404',
            name: '404Page',
            meta: {
              hidden: true,
              breadcrumb: false
            }
          }
        ])
        // 渲染菜单的所有路由
        this.routers = cloneDeep(remainingRouter).concat(routerMap)
        resolve()
      })
    },
    setMenuTabRouters(routers: AppRouteRecordRaw[]): void {
      this.menuTabRouters = routers
    }
  },
  persist: false
})

export const usePermissionStoreWithOut = () => {
  return usePermissionStore(store)
}
