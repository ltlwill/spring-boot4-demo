/** 深/浅背景各一套 logo，公司出正式图后直接覆盖 public 下同名文件即可 */
const LOGO_LIGHT = '/logo-light.png'
const LOGO_DARK = '/logo-dark.png'

export function logoSrc(darkBackground: boolean): string {
  return darkBackground ? LOGO_DARK : LOGO_LIGHT
}
