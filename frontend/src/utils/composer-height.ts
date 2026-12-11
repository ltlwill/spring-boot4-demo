export const COMPOSER_MIN_HEIGHT = 42
export const COMPOSER_AUTO_MAX_HEIGHT = 168
export const COMPOSER_MAX_HEIGHT = 360

const VIEWPORT_RATIO = 0.4

export function composerMaxHeight(viewportHeight: number): number {
  return Math.max(
    COMPOSER_MIN_HEIGHT,
    Math.min(COMPOSER_MAX_HEIGHT, Math.round(viewportHeight * VIEWPORT_RATIO)),
  )
}

export function clampComposerHeight(height: number, viewportHeight: number): number {
  return Math.min(Math.max(Math.round(height), COMPOSER_MIN_HEIGHT), composerMaxHeight(viewportHeight))
}
