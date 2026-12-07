// BUG-050: 后端返回的图片路径是站点根绝对路径（/img/...），
// 部署在 /yaoanjian/ 子路径时必须补上部署 base，否则公网全部 404。
export function resolveAssetUrl(url) {
  if (!url) return ''
  if (/^(https?:)?\/\//i.test(url) || url.startsWith('data:')) return url
  const base = (import.meta.env.BASE_URL || '/').replace(/\/+$/, '')
  return url.startsWith('/') ? base + url : url
}
