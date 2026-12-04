<script setup lang="ts">
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
</script>

<template>
  <div class="page-container">
    <el-card shadow="never" class="welcome">
      <h2>欢迎回来，{{ userStore.loginId }}</h2>
      <p>这是 Spring Boot 4.1.1 + Vue 3 的前后端分离脚手架，已打通登录认证与权限控制。</p>
    </el-card>

    <el-row :gutter="16" class="cards">
      <el-col :xs="24" :sm="12" :md="8">
        <el-card shadow="hover">
          <h3>后端</h3>
          <p>Spring Boot 4.1.1 / MyBatis-Plus 3.5.17 / 动态多数据源 / Redis</p>
        </el-card>
      </el-col>
      <el-col :xs="24" :sm="12" :md="8">
        <el-card shadow="hover">
          <h3>认证鉴权</h3>
          <p>Sa-Token 1.46.0，令牌通过请求头传递，支持注解与路由双重校验</p>
        </el-card>
      </el-col>
      <el-col :xs="24" :sm="12" :md="8">
        <el-card shadow="hover">
          <h3>前端</h3>
          <p>Vue 3 / Vite / TypeScript / Element Plus / Pinia / Vue Router</p>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never" class="permission-card">
      <h3>当前账号权限</h3>
      <el-descriptions :column="1" border>
        <el-descriptions-item label="登录 ID">{{ userStore.loginId }}</el-descriptions-item>
        <el-descriptions-item label="角色">
          <el-tag v-for="role in userStore.roles" :key="role" class="tag">{{ role }}</el-tag>
          <span v-if="userStore.roles.length === 0">无</span>
        </el-descriptions-item>
        <el-descriptions-item label="权限码">
          <el-tag v-for="perm in userStore.permissions" :key="perm" type="success" class="tag">
            {{ perm }}
          </el-tag>
          <span v-if="userStore.permissions.length === 0">无</span>
        </el-descriptions-item>
      </el-descriptions>
    </el-card>
  </div>
</template>

<style scoped>
.welcome {
  margin-bottom: 16px;
}

.welcome h2 {
  margin: 0 0 8px;
}

.welcome p {
  margin: 0;
  color: #606266;
}

.cards {
  margin-bottom: 16px;
}

.cards h3 {
  margin: 0 0 8px;
}

.cards p {
  margin: 0;
  color: #606266;
  line-height: 1.6;
}

.permission-card h3 {
  margin: 0 0 16px;
}

.tag {
  margin-right: 8px;
}
</style>
