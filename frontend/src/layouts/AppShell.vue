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
const items = computed(() => user.isAdmin ? [['admin','系统管理','⚙']] : baseItems)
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
      <view class="side-foot">
        <text class="campus-cn">山东大学</text>
        <text class="campus-en">SHANDONG UNIVERSITY</text>
        <view class="privacy"><text class="shield">◈</text><view><text>本地优先</text><small>你的资料由你掌控</small></view></view>
      </view>
    </aside>
    <main class="main"><header class="topbar"><view><text class="mobile-brand">山大助手</text></view><view class="top-actions"><view class="bell" @click="openNotifications"><text class="bell-icon">✉</text><text v-if="unread" class="bell-count">{{ unread > 99 ? '99+' : unread }}</text></view><view class="status-dot"></view><text>开发环境</text><text v-if="user.displayName" class="user-name">{{ user.displayName }}</text><text class="role-badge" :class="{ reviewer: user.isReviewer, admin: user.isAdmin }">{{ user.isAdmin ? '管理员' : (user.isReviewer ? '学院审核' : '学生') }}</text><view class="avatar">{{ user.displayName ? user.displayName.slice(0, 1) : '同' }}</view><text class="signout" @click="signOut">退出</text></view></header>
      <view class="content"><view class="page-heading"><view><text class="eyebrow">SDU PERSONAL ASSISTANT —</text><h1 class="title">{{ title }}</h1><p class="subtitle">{{ subtitle }}</p></view><slot name="actions" /></view><slot /></view>
    </main>
    <nav v-if="!user.isAdmin" class="bottom-nav"><view v-for="item in items.slice(0,5)" :key="item[0]" :class="{ active: active===item[0] }" @click="go(item[0])"><text>{{ item[2] }}</text><small>{{ item[1] }}</small></view></nav>
    <view v-if="!user.isAdmin" class="ai-fab" @click="go('assistant')">✦</view>
  </view>
</template>

<style scoped lang="scss">
.shell { display: flex; }

/* —— 侧边栏：校园钟楼背景 + 深蓝渐变蒙层 —— */
.sidebar {
  position: fixed; inset: 0 auto 0 0; width: 232px;
  padding: 28px 18px;
  background-image:
    linear-gradient(180deg, rgba(6, 20, 50, .14) 0%, rgba(5, 18, 46, .26) 52%, rgba(3, 12, 34, .46) 100%),
    url('/static/bg/sidebar-campus.png');
  background-size: cover, cover;
  background-position: center top, center bottom;
  background-repeat: no-repeat, no-repeat;
  color: #fff; z-index: 4;
  display: flex; flex-direction: column;
  overflow-y: auto;
}
.sidebar::-webkit-scrollbar { width: 0; }
.brand { display: flex; align-items: center; gap: 12px; padding: 0 8px 26px; }
.logo {
  display: grid; place-items: center; width: 42px; height: 42px; border-radius: 14px;
  background: linear-gradient(145deg, #4d9aff, #eaf2ff);
  color: #12488f; font-weight: 900; font-size: 22px;
  box-shadow: 0 8px 18px rgba(77,154,255,.35);
}
.brand-cn, .brand-en { display: block; }
.brand-cn { font-weight: 750; font-size: 18px; }
.brand-en { font-size: 9px; opacity: .62; letter-spacing: .08em; margin-top: 3px; white-space: nowrap; }

.nav { display: grid; gap: 4px; margin-top: 8px; }
.nav-item {
  display: flex; align-items: center; gap: 12px;
  padding: 11px 14px; border-radius: 12px;
  color: #c9d8ee; cursor: pointer; font-size: 16px;
  position: relative; transition: all var(--t-fast);
}
.nav-item::before {
  content: ''; position: absolute; left: -8px; top: 50%; transform: translateY(-50%) scaleY(0);
  width: 3px; height: 20px; border-radius: 3px; background: #6fb0ff;
  transition: transform var(--t);
}
.nav-item:hover { background: rgba(255,255,255,.08); color: #fff; transform: translateX(2px); }
.nav-item.active {
  background: linear-gradient(90deg, rgba(77,154,255,.28), rgba(77,154,255,.06));
  color: #fff; box-shadow: inset 0 0 0 1px rgba(111,176,255,.35);
}
.nav-item.active::before { transform: translateY(-50%) scaleY(1); }
.nav-icon { width: 20px; text-align: center; opacity: .92; }

.side-foot { margin-top: auto; padding: 14px 8px 4px; }
.campus-cn { display: block; font-size: 17px; font-weight: 700; letter-spacing: .18em; color: #eaf3ff; text-shadow: 0 2px 8px rgba(0, 18, 48, .5); }
.campus-en { display: block; margin-top: 3px; font-size: 9px; letter-spacing: .2em; color: rgba(214, 232, 255, .6); }
.privacy {
  display: flex; align-items: center; gap: 10px;
  margin-top: 12px; padding: 10px 12px;
  border-radius: 12px;
  background: rgba(255, 255, 255, .1);
  border: 1px solid rgba(255, 255, 255, .16);
  backdrop-filter: blur(8px); -webkit-backdrop-filter: blur(8px);
  font-size: 13px; color: #e4efff;
}
.privacy .shield { font-size: 18px; color: #8fc0ff; }
.privacy small { display: block; opacity: .62; margin-top: 2px; font-size: 11px; }

/* —— 主区 / 顶栏 —— */
.main {
  margin-left: 232px; min-width: 0; flex: 1;
  background-image:
    linear-gradient(180deg, rgba(246, 251, 255, .56) 0%, rgba(248, 252, 255, .46) 46%, rgba(243, 249, 255, .6) 100%),
    url('/static/bg/content-waves.png');
  background-size: cover, cover;
  background-position: center top, top right;
  background-repeat: no-repeat, no-repeat;
  background-attachment: fixed, fixed;
}
.topbar {
  height: 70px; padding: 0 32px;
  background: rgba(255,255,255,.62);
  border-bottom: 1px solid rgba(210, 224, 244, .7);
  display: flex; align-items: center; justify-content: space-between;
  position: sticky; top: 0; z-index: 3;
  backdrop-filter: blur(18px) saturate(140%); -webkit-backdrop-filter: blur(18px) saturate(140%);
}
.mobile-brand { display: none; font-weight: 750; color: var(--ink); }
.top-actions { display: flex; align-items: center; gap: 10px; color: var(--muted); font-size: 14px; margin-left: auto; }
.status-dot { width: 8px; height: 8px; border-radius: 50%; background: var(--success); box-shadow: 0 0 0 3px var(--success-soft); }
.bell {
  position: relative; display: grid; place-items: center;
  width: 36px; height: 36px; border-radius: 12px;
  background: var(--surface-2); color: #536b8c; cursor: pointer;
  transition: all var(--t-fast);
}
.bell:hover { background: var(--primary-soft); color: var(--primary); transform: translateY(-1px); }
.bell-icon { font-size: 17px; line-height: 1; }
.bell-count {
  position: absolute; top: -4px; right: -4px; min-width: 18px; height: 18px; padding: 0 5px;
  border-radius: var(--r-pill); background: var(--danger); color: #fff;
  font-size: 11px; font-weight: 700; display: grid; place-items: center;
  border: 2px solid #fff;
}
.avatar {
  display: grid; place-items: center; width: 36px; height: 36px; border-radius: 12px;
  background: linear-gradient(145deg, var(--primary-100), #dce9ff);
  color: var(--primary); font-weight: 700; margin-left: 8px;
}
.user-name { color: var(--ink); font-weight: 600; }
.role-badge { padding: 3px 10px; border-radius: var(--r-pill); background: var(--primary-soft); color: var(--primary); font-size: 13px; font-weight: 600; }
.role-badge.reviewer { background: var(--purple-soft); color: var(--purple); }
.role-badge.admin { background: var(--success-soft); color: var(--success); }
.signout { color: #7c8ba0; cursor: pointer; font-size: 14px; padding: 4px 8px; border-radius: 8px; transition: all var(--t-fast); }
.signout:hover { color: var(--danger); background: var(--danger-soft); }

.page-heading {
  display: flex; justify-content: space-between; align-items: flex-end;
  margin-bottom: 26px; gap: 16px;
}
.page-heading h1 { letter-spacing: -.02em; }

/* —— AI 悬浮按钮 —— */
.ai-fab {
  position: fixed; right: 30px; bottom: 30px; width: 56px; height: 56px; border-radius: 18px;
  background: linear-gradient(145deg, #1769e0, #783bea);
  color: white; display: grid; place-items: center; font-size: 24px;
  box-shadow: 0 16px 34px rgba(50,70,210,.38);
  z-index: 6; cursor: pointer;
  transition: transform var(--t), box-shadow var(--t);
}
.ai-fab:hover { transform: translateY(-3px) scale(1.04); box-shadow: 0 20px 40px rgba(50,70,210,.45); }
.ai-fab::after {
  content: ''; position: absolute; inset: -6px; border-radius: 22px;
  background: linear-gradient(145deg, rgba(23,105,224,.35), rgba(120,59,234,.35));
  filter: blur(10px); opacity: .6; z-index: -1;
}

.bottom-nav { display: none; }

@media (max-height: 820px) {
  .brand { padding-bottom: 16px; }
  .nav-item { padding: 8px 14px; }
  .side-foot { padding-top: 8px; }
  .campus-cn { font-size: 15px; }
  .campus-en { display: none; }
  .privacy { margin-top: 8px; padding: 8px 10px; }
}

@media (max-width: 800px) {
  .sidebar { display: none; }
  .main { margin-left: 0; background-attachment: scroll, scroll; }
  .topbar { height: 58px; padding: 0 16px; }
  .mobile-brand { display: block; }
  .page-heading { display: grid; grid-template-columns: 1fr; gap: 14px; align-items: flex-start; }
  .bottom-nav {
    position: fixed; left: 12px; right: 12px; bottom: 12px; height: 64px;
    border: 1px solid var(--line); border-radius: 22px;
    background: rgba(255,255,255,.94); backdrop-filter: blur(18px);
    display: flex; justify-content: space-around; align-items: center;
    z-index: 5; box-shadow: 0 14px 32px rgba(30,54,90,.18);
  }
  .bottom-nav view { display: grid; gap: 4px; text-align: center; color: #7b89a0; font-size: 17px; transition: color var(--t-fast); }
  .bottom-nav small { font-size: 12px; }
  .bottom-nav .active { color: var(--primary); transform: translateY(-2px); }
  .ai-fab { right: 16px; bottom: 86px; width: 50px; height: 50px; border-radius: 16px; font-size: 21px; }
}
</style>
