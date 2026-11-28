export async function getHealth() {
  const controller = new AbortController()
  const timeout = window.setTimeout(() => controller.abort(), 6000)

  try {
    const response = await fetch('/api/health', {
      headers: {
        Accept: 'application/json',
      },
      cache: 'no-store',
      signal: controller.signal,
    })

    if (!response.ok) {
      throw new Error('后端接口暂时无法访问，请确认后端已在 8080 端口启动。')
    }

    const result = await response.json()

    if (result.code !== 'OK' || result.data?.status !== 'UP') {
      throw new Error('后端健康检查未通过，请查看后端终端日志。')
    }

    return result.data
  } catch (error) {
    if (error.name === 'AbortError') {
      throw new Error('连接后端超时，请确认后端已启动后重试。')
    }

    if (error instanceof SyntaxError) {
      throw new Error('健康接口返回数据格式错误，请查看后端终端日志。')
    }

    if (error instanceof TypeError) {
      throw new Error('连接后端失败，请确认前后端服务均已启动。')
    }

    throw error
  } finally {
    window.clearTimeout(timeout)
  }
}
