<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useUserStore } from '../stores/user'
import { notificationApi } from '../api'
const props = defineProps<{ active: string; title: string; subtitle: string }>()
const user = useUserStore()
const unread = ref(0)
const baseItems = [
  ['dashboard','首页','⌂'], ['information','信息','◫'], ['calendar','日程','□'], ['experiment','实验','◇'],
  ['academic','学业','▤'], ['assessment','综测','☆'], ['knowledge','资料','▥'], ['assistant','AI','✦'],
]
const items = computed(() => user.isAdmin ? [...baseItems, ['admin','学院管理','⚙']] : baseItems)
function go(key: string) { uni.redirectTo({ url: `/pages/${key}/index` }) }
function openNotifications() {
  if (props.active === 'notifications') return
  uni.navigateTo({ url: '/pages/notifications/index' })
}
onMounted(async () => {
  try { unread.value = (await notificationApi.unreadCount()).count } catch { unread.value = 0 }
})
function signOut() {
  uni.showModal({
    title: '退出登录',
    content: '退出后需要重新登录才能继续使用，确定退出吗？',
    success: (result) => { if (result.confirm) user.logout() },
  })
}
</script>

<template>
  <view class="page shell">
    <aside class="sidebar">
      <view class="brand"><view class="logo">S</view><view><text class="brand-cn">山大助手</text><text class="brand-en">SDU PERSONAL SPACE</text></view></view>
      <view class="nav"><view v-for="item in items" :key="item[0]" class="nav-item" :class="{ active: active === item[0] }" @click="go(item[0])"><text class="nav-icon">{{ item[2] }}</text><text>{{ item[1] }}</text></view></view>
      <view class="privacy"><text>本地优先</text><small>你的资料由你掌控</small></view>
    </aside>
    <main class="main"><header class="topbar"><view><text class="mobile-brand">山大助手</text></view><view class="top-actions"><view class="bell" @click="openNotifications"><text class="bell-icon">✉</text><text v-if="unread" class="bell-count">{{ unread > 99 ? '99+' : unread }}</text></view><view class="status-dot"></view><text>开发环境</text><text v-if="user.displayName" class="user-name">{{ user.displayName }}</text><text class="role-badge" :class="{ reviewer: user.isReviewer, admin: user.isAdmin }">{{ user.isAdmin ? '管理员' : (user.isReviewer ? '学院审核' : '学生') }}</text><view class="avatar">{{ user.displayName ? user.displayName.slice(0, 1) : '同' }}</view><text class="signout" @click="signOut">退出</text></view></header>
      <view class="content"><view class="page-heading"><view><text class="eyebrow">SDU PERSONAL ASSISTANT</text><h1 class="title">{{ title }}</h1><p class="subtitle">{{ subtitle }}</p></view><slot name="actions" /></view><slot /></view>
    </main>
    <nav class="bottom-nav"><view v-for="item in items.slice(0,5)" :key="item[0]" :class="{ active: active===item[0] }" @click="go(item[0])"><text>{{ item[2] }}</text><small>{{ item[1] }}</small></view></nav>
    <view class="ai-fab" @click="go('assistant')">✦</view>
  </view>
</template>

<style scoped lang="scss">
.shell { display: flex; }.sidebar { position: fixed; inset: 0 auto 0 0; width: 230px; padding: 26px 18px; background: #0f2f68; color: #fff; z-index: 4; }.brand { display:flex; align-items:center; gap:12px; padding:0 8px 28px; }.logo { display:grid; place-items:center; width:40px;height:40px;border-radius:13px;background:linear-gradient(145deg,#4d9aff,#fff);color:#12488f;font-weight:900;font-size:22px; }.brand-cn,.brand-en{display:block}.brand-cn{font-weight:750}.brand-en{font-size:8px;opacity:.6;letter-spacing:.12em;margin-top:3px}.nav{display:grid;gap:5px}.nav-item{display:flex;align-items:center;gap:12px;padding:12px 14px;border-radius:12px;color:#c9d8ee;cursor:pointer;font-size:14px}.nav-item.active{background:rgba(255,255,255,.13);color:#fff}.nav-icon{width:20px;text-align:center}.privacy{position:absolute;left:24px;bottom:25px;display:grid;font-size:12px;color:#d9e8ff}.privacy small{opacity:.55;margin-top:4px}.main{margin-left:230px;min-width:0;flex:1}.topbar{height:70px;padding:0 30px;background:rgba(255,255,255,.88);border-bottom:1px solid var(--line);display:flex;align-items:center;justify-content:space-between;position:sticky;top:0;z-index:3;backdrop-filter:blur(16px)}.mobile-brand{display:none;font-weight:750}.top-actions{display:flex;align-items:center;gap:9px;color:var(--muted);font-size:12px;margin-left:auto}.status-dot{width:7px;height:7px;border-radius:50%;background:#2fbc7b}.bell{position:relative;display:grid;place-items:center;width:32px;height:32px;border-radius:10px;background:#f1f5fb;color:#536b8c;cursor:pointer}.bell-icon{font-size:15px;line-height:1}.bell-count{position:absolute;top:-5px;right:-5px;min-width:17px;height:17px;padding:0 4px;border-radius:999px;background:#e05151;color:#fff;font-size:9px;font-weight:700;display:grid;place-items:center}.avatar{display:grid;place-items:center;width:34px;height:34px;border-radius:11px;background:#eaf2ff;color:var(--primary);font-weight:700;margin-left:10px}.user-name{color:var(--ink);font-weight:600;margin-left:6px}.role-badge{padding:3px 9px;border-radius:999px;background:#eaf2ff;color:#1769e0;font-size:11px}.role-badge.reviewer{background:#f1ecfb;color:#7b52d9}.role-badge.admin{background:#e7f7ef;color:#1d8757}.signout{color:#7c8ba0;cursor:pointer;font-size:12px;padding:4px 6px}.signout:hover{color:#b94141}.page-heading{display:flex;justify-content:space-between;align-items:flex-end;margin-bottom:24px}.bottom-nav{display:none}.ai-fab{position:fixed;right:28px;bottom:28px;width:54px;height:54px;border-radius:18px;background:linear-gradient(145deg,#1769e0,#783bea);color:white;display:grid;place-items:center;font-size:24px;box-shadow:0 15px 30px rgba(50,70,210,.3);z-index:6;cursor:pointer}
@media(max-width:800px){.sidebar{display:none}.main{margin-left:0}.topbar{height:58px;padding:0 16px}.mobile-brand{display:block}.page-heading{display:grid;grid-template-columns:1fr;gap:14px;align-items:flex-start}.bottom-nav{position:fixed;left:10px;right:10px;bottom:10px;height:66px;border:1px solid var(--line);border-radius:20px;background:rgba(255,255,255,.96);display:flex;justify-content:space-around;align-items:center;z-index:5;box-shadow:0 12px 30px rgba(30,54,90,.16)}.bottom-nav view{display:grid;gap:4px;text-align:center;color:#7b89a0;font-size:17px}.bottom-nav small{font-size:10px}.bottom-nav .active{color:var(--primary)}.ai-fab{right:16px;bottom:88px;width:48px;height:48px;border-radius:16px}}
</style>

