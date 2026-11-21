<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AppShell from '../../layouts/AppShell.vue'
import { notificationApi, reminderApi } from '../../api'
import type { UpcomingReminders } from '../../api'
import type { AppNotification } from '../../types/api'

const tab = ref<'unread' | 'all'>('unread')
const loading = ref(false)
const items = ref<AppNotification[]>([])
const upcoming = ref<UpcomingReminders | null>(null)

const upcomingTodos = computed(() => upcoming.value?.todos || [])
const upcomingEvents = computed(() => upcoming.value?.events || [])
const upcomingCount = computed(() => upcomingTodos.value.length + upcomingEvents.value.length)

function toast(message: string) { uni.showToast({ title: message, icon: 'none' }) }

async function load() {
  loading.value = true
  try {
    // 提醒概览失败不阻塞通知列表
    const [list, agenda] = await Promise.all([
      notificationApi.list(tab.value === 'unread', 50),
      reminderApi.upcoming().catch(() => null),
    ])
    items.value = list
    if (agenda) upcoming.value = agenda
  } catch (error) {
    toast(error instanceof Error ? error.message : '通知加载失败')
  } finally { loading.value = false }
}

function switchTab(next: 'unread' | 'all') {
  if (tab.value === next) return
  tab.value = next
  load()
}

async function readAll() {
  try {
    await notificationApi.readAll()
    await load()
    toast('已全部标记为已读')
  } catch (error) { toast(error instanceof Error ? error.message : '操作失败') }
}

async function openItem(item: AppNotification) {
  if (!item.readAt) {
    try { await notificationApi.read(item.id) } catch (error) { toast(error instanceof Error ? error.message : '标记已读失败') }
  }
  if (item.businessType === 'INFORMATION' && item.businessId) {
    uni.redirectTo({ url: '/pages/information/index' })
  } else if ((item.businessType === 'TODO' || item.businessType === 'CALENDAR') && item.businessId) {
    uni.redirectTo({ url: '/pages/calendar/index' })
  } else if (!item.readAt) {
    await load()
  }
}

function goCalendar() { uni.redirectTo({ url: '/pages/calendar/index' }) }
function fmt(value?: string) { return value ? value.replace('T', ' ').slice(0, 16) : '—' }
function typeLabel(item: AppNotification) {
  if (item.type === 'REMINDER') return item.businessType === 'CALENDAR' ? '日程提醒' : '待办提醒'
  return '信息更新'
}

onMounted(load)
</script>

<template>
  <AppShell active="notifications" title="提醒中心" subtitle="到点提醒、信息更新与未来 24 小时安排集中在这里">
    <template #actions>
      <button class="head-button" :disabled="!items.length" @click="readAll">全部已读</button>
    </template>

    <view v-if="upcomingCount" class="card upcoming">
      <view class="panel-head">
        <view><h3>未来 24 小时</h3><p>设置过提醒的待办与日程，点击可前往日程页</p></view>
        <text class="count-tag">{{ upcomingCount }} 项</text>
      </view>
      <view class="up-grid">
        <view class="up-column">
          <small class="up-label">待办提醒</small>
          <view v-for="todo in upcomingTodos" :key="'todo-' + todo.id" class="up-row" @click="goCalendar">
            <strong>{{ todo.title }}</strong>
            <text>{{ fmt(todo.remindAt || todo.dueAt) }}</text>
          </view>
          <text v-if="!upcomingTodos.length" class="up-empty">暂无待办提醒</text>
        </view>
        <view class="up-column">
          <small class="up-label">日程提醒</small>
          <view v-for="event in upcomingEvents" :key="'event-' + event.id" class="up-row" @click="goCalendar">
            <strong>{{ event.title }}</strong>
            <text>{{ fmt(event.startAt) }}</text>
          </view>
          <text v-if="!upcomingEvents.length" class="up-empty">暂无日程提醒</text>
        </view>
      </view>
    </view>

    <view class="card notify-card">
      <view class="panel-head">
        <view><h3>通知</h3><p>点击通知查看对应内容，并自动标记为已读</p></view>
        <view class="tabs">
          <button :class="{ active: tab === 'unread' }" @click="switchTab('unread')">未读</button>
          <button :class="{ active: tab === 'all' }" @click="switchTab('all')">全部</button>
        </view>
      </view>
      <view v-if="loading" class="empty"><p>正在加载通知…</p></view>
      <view v-else-if="!items.length" class="empty">
        <strong>{{ tab === 'unread' ? '没有未读通知' : '暂无通知' }}</strong>
        <p>信息更新与到点提醒会出现在这里。</p>
      </view>
      <view v-else class="notify-list">
        <view v-for="item in items" :key="item.id" class="notify-row" :class="{ unread: !item.readAt }" @click="openItem(item)">
          <view class="notify-dot" v-if="!item.readAt"></view>
          <view class="notify-main">
            <view class="notify-title"><strong>{{ item.title }}</strong><text class="type-tag">{{ typeLabel(item) }}</text></view>
            <p v-if="item.body">{{ item.body }}</p>
            <small>{{ fmt(item.createdAt) }}</small>
          </view>
          <text class="chevron">›</text>
        </view>
      </view>
    </view>
  </AppShell>
</template>

<style scoped lang="scss">
button{font-size: 14px;font-weight:650;padding:10px 15px;border-radius:11px;cursor:pointer;transition:all var(--t-fast);border:1px solid transparent}button:disabled{opacity:.5;cursor:not-allowed}
.head-button{background:var(--primary);color:#fff;white-space:nowrap;box-shadow:var(--shadow-primary)}
.head-button:hover{background:var(--primary-600);transform:translateY(-1px)}
.upcoming,.notify-card{padding:20px;margin-bottom:15px}
.panel-head{display:flex;justify-content:space-between;align-items:flex-start;gap:12px;margin-bottom:15px}
.panel-head h3{margin:0 0 5px;font-size: 18px}
.panel-head p{margin:0;color:var(--muted);font-size: 13px;line-height:1.65}
.count-tag{padding:4px 8px;background:var(--primary-soft);color:var(--primary);border-radius:var(--r-pill);font-size: 12px;white-space:nowrap}
.up-grid{display:grid;grid-template-columns:1fr 1fr;gap:16px}
.up-column{min-width:0}
.up-label{display:block;color:var(--muted);font-size: 12px;letter-spacing:.04em;margin-bottom:7px}
.up-row{display:flex;justify-content:space-between;gap:10px;padding:9px 10px;border-radius:9px;background:var(--surface-2);margin-bottom:6px;cursor:pointer;font-size: 13px;transition:all var(--t-fast);border-left:3px solid transparent}
.up-row:hover{background:var(--primary-50);border-left-color:var(--primary);transform:translateX(2px)}
.up-row strong{color:var(--ink);font-size: 14px;font-weight:600;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.up-row text{color:var(--muted);font-size: 12px;white-space:nowrap}
.up-empty{color:var(--muted-2);font-size: 13px}
.tabs{display:flex;gap:4px;padding:3px;background:var(--surface-2);border-radius:10px}
.tabs button{padding:6px 12px;border-radius:8px;background:transparent;color:var(--muted);font-size: 13px}
.tabs button:hover{color:var(--primary)}
.tabs button.active{background:var(--surface);color:var(--primary);box-shadow:var(--shadow-sm);font-weight:700}
.notify-list{display:grid}
.notify-row{display:flex;align-items:center;gap:12px;padding:13px 6px;border-bottom:1px solid var(--line);cursor:pointer;transition:all var(--t-fast);border-left:3px solid transparent}
.notify-row:hover{background:var(--primary-50);transform:translateX(2px)}
.notify-row:last-child{border-bottom:0}
.notify-row.unread{background:linear-gradient(90deg,var(--primary-soft),transparent);border-left-color:var(--primary)}
.notify-dot{width:7px;height:7px;border-radius:50%;background:var(--primary);flex-shrink:0;box-shadow:0 0 0 3px var(--primary-soft)}
.notify-main{flex:1;min-width:0}
.notify-title{display:flex;align-items:center;gap:8px;flex-wrap:wrap}
.notify-title strong{font-size: 15px;color:var(--ink)}
.type-tag{padding:2px 7px;background:var(--primary-soft);color:var(--primary);border-radius:var(--r-pill);font-size: 11px}
.notify-main p{margin:5px 0 0;color:var(--ink-2);font-size: 13px;line-height:1.6}
.notify-main small{display:block;margin-top:4px;color:var(--muted-2);font-size: 12px}
.chevron{color:var(--muted-2);font-size: 18px;transition:transform var(--t-fast)}
.notify-row:hover .chevron{transform:translateX(2px);color:var(--primary)}
.empty{padding:40px 16px;text-align:center;color:var(--muted)}
.empty strong{display:block;color:var(--ink);margin-bottom:7px}
.empty p{font-size: 14px;line-height:1.7;margin:0}
@media(max-width:800px){.up-grid{grid-template-columns:1fr}.upcoming,.notify-card{padding:16px}.panel-head{flex-wrap:wrap}}
</style>

