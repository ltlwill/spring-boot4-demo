import type { MessageKey } from '@/i18n'

export function resolveGreetingKey(hour: number): MessageKey {
  if (hour >= 5 && hour < 12) {
    return 'dashboard.greetingMorning'
  }
  if (hour >= 12 && hour < 18) {
    return 'dashboard.greetingAfternoon'
  }
  return 'dashboard.greetingEvening'
}
