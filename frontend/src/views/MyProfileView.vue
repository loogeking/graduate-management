<script setup>
import { computed, onMounted, ref } from 'vue'
import { ApiError } from '../api/client'
import { getMyProfile } from '../api/studentProfile'

const profile = ref(null)
const loading = ref(true)
const errorMessage = ref('')

const graduationReached = computed(() => {
  if (!profile.value?.graduationDate) {
    return false
  }
  const now = new Date()
  const today = [
    now.getFullYear(),
    String(now.getMonth() + 1).padStart(2, '0'),
    String(now.getDate()).padStart(2, '0'),
  ].join('-')
  return today >= profile.value.graduationDate
})

async function loadProfile() {
  loading.value = true
  errorMessage.value = ''
  try {
    profile.value = await getMyProfile()
  } catch (error) {
    errorMessage.value = error instanceof ApiError ? error.message : '档案加载失败，请稍后重试。'
  } finally {
    loading.value = false
  }
}

onMounted(loadProfile)
</script>

<template>
  <main class="main-content">
    <section class="page-heading">
      <div>
        <p class="eyebrow">MY PROFILE</p>
        <h1>我的档案</h1>
      </div>
      <button class="button button-quiet" type="button" :disabled="loading" @click="loadProfile">
        {{ loading ? '正在加载' : '刷新' }}
      </button>
    </section>

    <p v-if="errorMessage" class="notice notice-error" role="alert">{{ errorMessage }}</p>

    <section v-if="profile" class="form-panel">
      <div class="section-title">
        <h2>{{ profile.studentName }}</h2>
        <span class="state-pill" :class="graduationReached ? 'state-enabled' : 'state-disabled'">
          {{ graduationReached ? '已到毕业日期' : '未到毕业日期' }}
        </span>
      </div>

      <dl class="service-details profile-details">
        <div><dt>学号</dt><dd>{{ profile.studentNo }}</dd></div>
        <div><dt>姓名</dt><dd>{{ profile.studentName }}</dd></div>
        <div><dt>性别</dt><dd>{{ profile.gender }}</dd></div>
        <div><dt>民族</dt><dd>{{ profile.ethnicity }}</dd></div>
        <div><dt>籍贯</dt><dd>{{ profile.nativePlace }}</dd></div>
        <div><dt>政治面貌</dt><dd>{{ profile.politicalStatus }}</dd></div>
        <div><dt>学院</dt><dd>{{ profile.collegeName }}</dd></div>
        <div><dt>专业</dt><dd>{{ profile.majorName }}</dd></div>
        <div><dt>入学届</dt><dd>{{ profile.admissionYear }}</dd></div>
        <div><dt>毕业日期</dt><dd>{{ profile.graduationDate }}</dd></div>
      </dl>

      <p class="muted-copy hint">
        毕业去向的填报入口由去向模块提供；到毕业日期后即可提交。
      </p>
    </section>

    <p v-else-if="!loading" class="empty-state">尚未建立学生档案，请联系学院管理员。</p>
  </main>
</template>

<style scoped>
.profile-details {
  margin-top: 6px;
}

.hint {
  margin-top: 26px;
  padding-top: 18px;
  border-top: 1px solid #edf0ea;
}
</style>