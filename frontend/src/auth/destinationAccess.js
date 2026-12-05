import { ref } from 'vue'
import { getDestinationEligibility } from '../api/destination'

/**
 * 学生是否已到毕业日期。未到达时「我的去向」入口和页面都不开放。
 */
export const destinationEligible = ref(false)

export async function refreshDestinationEligibility() {
  try {
    const data = await getDestinationEligibility()
    destinationEligible.value = data?.eligible === true
  } catch {
    destinationEligible.value = false
  }
  return destinationEligible.value
}

export function resetDestinationEligibility() {
  destinationEligible.value = false
}
