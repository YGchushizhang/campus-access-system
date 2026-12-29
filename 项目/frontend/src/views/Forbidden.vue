<template>
  <div class="forbidden">
    <el-result icon="warning" title="无权限访问" sub-title="当前账号未被授予该页面或功能的访问权限，已记录本次访问尝试。">
      <template #extra>
        <el-button type="primary" @click="goHome">返回首页</el-button>
      </template>
    </el-result>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { homePath } from '@/router'

const router = useRouter()
const store = useUserStore()

function goHome() {
  router.replace(homePath(store.perms))
}
</script>

<style scoped>
.forbidden {
  background: #fff;
  border-radius: 10px;
  border: 1px solid var(--border);
  padding: 80px 20px;
}
</style>
