<script setup>
import { computed, onMounted, ref } from 'vue'
import { getHealth } from '../api/client'

const loading = ref(true)
const health = ref(null)
const errorMessage = ref('')
const checkedAt = ref('')
const frontendAddress = window.location.origin

const backendStatus = computed(() => {
  if (loading.value) {
    return '检查中'
  }

  return health.value ? '已连接' : '连接失败'
})

async function checkConnection() {
  loading.value = true
  errorMessage.value = ''
  health.value = null

  try {
    health.value = await getHealth()
  } catch (error) {
    errorMessage.value = error.message || '检查失败，请稍后重试。'
  } finally {
    checkedAt.value = new Date().toLocaleString('zh-CN', { hour12: false })
    loading.value = false
  }
}

onMounted(checkConnection)
</script>

<template>
  <div class="page">
    <header class="site-header">
      <span class="system-name">毕业生信息管理系统</span>
      <span class="environment-label">本地开发环境</span>
    </header>

    <main class="main-content">
      <section class="page-heading">
        <h1>运行状态</h1>
        <button
          class="refresh-button"
          type="button"
          :disabled="loading"
          @click="checkConnection"
        >
          {{ loading ? '正在检查' : '刷新连接' }}
        </button>
      </section>

      <section class="service-grid" aria-label="服务运行状态">
        <article class="service-card">
          <div class="service-card-header">
            <h2>前端服务</h2>
            <span class="status-label status-success">
              <span class="status-dot" aria-hidden="true"></span>
              已启动
            </span>
          </div>
          <p class="service-description">Vue 页面已正常加载。</p>
          <dl class="service-details">
            <div>
              <dt>访问地址</dt>
              <dd><a :href="frontendAddress">{{ frontendAddress }}</a></dd>
            </div>
            <div>
              <dt>前端框架</dt>
              <dd>Vue 3 · Vite</dd>
            </div>
          </dl>
        </article>

        <article class="service-card" :aria-busy="loading">
          <div class="service-card-header">
            <h2>后端服务</h2>
            <span
              class="status-label"
              :class="{
                'status-success': health && !loading,
                'status-pending': loading,
                'status-error': !loading && !health,
              }"
              aria-live="polite"
            >
              <span class="status-dot" aria-hidden="true"></span>
              {{ backendStatus }}
            </span>
          </div>
          <p class="service-description">
            {{ health ? 'Spring Boot 健康检查已通过。' : '通过前端代理请求后端健康接口。' }}
          </p>
          <dl class="service-details">
            <div>
              <dt>健康接口</dt>
              <dd><a href="/api/health" target="_blank" rel="noopener">GET /api/health</a></dd>
            </div>
            <div>
              <dt>后端端口</dt>
              <dd>8080</dd>
            </div>
            <div v-if="health">
              <dt>服务名称</dt>
              <dd>{{ health.service }}</dd>
            </div>
          </dl>
        </article>
      </section>

      <p v-if="errorMessage" class="error-message" role="alert">{{ errorMessage }}</p>
      <p v-if="checkedAt" class="checked-time">最近检查 {{ checkedAt }}</p>
    </main>
  </div>
</template>
