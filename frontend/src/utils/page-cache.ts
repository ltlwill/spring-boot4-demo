/**
 * keep-alive 按组件 name 匹配缓存，而本项目页面文件都叫 index.vue，
 * 内置名互相冲突，因此按路由路径生成唯一缓存名。
 */
export function pageCacheName(routePath: string): string {
  return `page-${routePath.replace(/^\//, '').replace(/\//g, '-')}`
}

/** 只有登记在页面模块表中的路径可缓存；外链、错误页等不进入缓存名单 */
export function cacheNameOfPath(routePath: string, knownPaths: readonly string[]): string | undefined {
  const bare = routePath.replace(/^\//, '')
  return knownPaths.includes(bare) ? pageCacheName(bare) : undefined
}

/** 懒加载路由组件时给组件打上缓存名，不改变 vue-router 的模块返回契约 */
export function namedPageModule<T>(routePath: string, loader: () => Promise<T>): () => Promise<T> {
  const name = pageCacheName(routePath)
  return () =>
    loader().then((mod) => {
      const component = ((mod as unknown as { default?: { name?: string } }).default ??
        mod) as { name?: string }
      if (component && typeof component === 'object') {
        component.name = name
      }
      return mod
    })
}
