import { ref } from 'vue'
import { getCurrentUser } from '../api/client'

export const currentUser = ref(null)

export async function refreshCurrentUser() {
  currentUser.value = await getCurrentUser()
  return currentUser.value
}

export function clearCurrentUser() {
  currentUser.value = null
}
