<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import AppShell from '../../layouts/AppShell.vue'
import { calendarApi, reminderApi, semesterApi, timelineApi } from '../../api'
import type { UpcomingReminders } from '../../api'
import type { CalendarEvent, Semester, TimelineItem } from '../../types/api'

const semester = ref<Semester | null>(null)
const semesterStart = ref(new Date('2026-08-31T00:00:00'))
const totalWeeks = ref(19)
const week = ref(1)
const items = ref<TimelineItem[]>([])
const events = ref<CalendarEvent[]>([])
const loading = ref(false)
const error = ref('')
const filter = ref('ALL')
const eventFilter = ref<'ALL' | 'PERSONAL' | 'DEADLINE' | 'INFORMATION'>('ALL')
const showAdd = ref(false)
const showEdit = ref(false)
const editing = ref<CalendarEvent | null>(null)
const courseInfo = ref<TimelineItem | null>(null)
const hoverCard = ref<{ item: TimelineItem; left: number; top: number } | null>(null)
const eventTypes = ['PERSONAL', 'DEADLINE', 'INFORMATION', 'COURSE', 'LAB_CLASS', 'EXPERIMENT']
const eventTypeLabels: Record<string, string> = { PERSONAL: '个人', DEADLINE: '截止', INFORMATION: '信息', COURSE: '课程', LAB_CLASS: '实验课', EXPERIMENT: '实验任务' }

const slots = [
  { label: '1', range: '08:00–10:00', start: 8, end: 10 },
  { label: '2', range: '10:00–12:00', start: 10, end: 12 },
  { label: '3', range: '14:00–16:00', start: 14, end: 16 },
  { label: '4', range: '16:00–18:00', start: 16, end: 18 },
  { label: '5', range: '18:00–20:00', start: 18, end: 20 },
  { label: '6', range: '20:00–22:00', start: 20, end: 22 },
]
const dayNames = ['一', '二', '三', '四', '五', '六', '日']

const weekStart = computed(() => {
  const d = new Date(semesterStart.value)
  d.setDate(d.getDate() + (week.value - 1) * 7)
  return d
})

const days = computed(() =>
  dayNames.map((name, i) => {
    const d = new Date(weekStart.value)
    d.setDate(d.getDate() + i)
    return {
      name,
      date: `${d.getMonth() + 1}/${d.getDate()}`,
      iso: d.toISOString().slice(0, 10),
      today: new Date().toDateString() === d.toDateString(),
    }
  }),
)

const visibleItems = computed(() =>
  items.value.filter((i) => {
    if (filter.value === 'ALL') return true
    if (filter.value === 'COURSE') return i.itemType === 'COURSE'
    if (filter.value === 'LAB') return i.itemType === 'LAB_CLASS'
    return i.itemType.includes('EXPERIMENT')
  }),
)

const placed = computed(() => {
  const map: Record<string, TimelineItem[]> = {}
  for (const item of visibleItems.value) {
    const start = new Date(item.startAt)
    if (Number.isNaN(start.getTime())) continue
    const end = new Date(item.endAt || '')
    const startMin = start.getHours() * 60 + start.getMinutes()
    const endMin = Number.isNaN(end.getTime()) ? startMin + 120 : Math.max(startMin + 30, end.getHours() * 60 + end.getMinutes())
    let slotIndex = 0, best = -1
    slots.forEach((slot, i) => {
      const overlap = Math.max(0, Math.min(endMin, slot.end * 60) - Math.max(startMin, slot.start * 60))
      if (overlap > best) { best = overlap; slotIndex = i }
    })
    if (best <= 0) { const found = slots.findIndex((s) => startMin < s.end * 60); slotIndex = found < 0 ? slots.length - 1 : found }
    const key = `${item.weekday}-${slotIndex}`
    const bucket = map[key] || (map[key] = [])
    bucket.push(item)
  }
  return map
})

const color = (item: TimelineItem) => {
  if (item.itemType.includes('DEADLINE')) return 'deadline'
  if (item.itemType.includes('PLAN')) return 'plan'
  if (item.itemType === 'LAB_CLASS') return 'lab'
  return `course c${(item.courseId || 1) % 4}`
}

const isCourseItem = (item: TimelineItem) => item.itemType === 'COURSE' || item.itemType === 'LAB_CLASS'
const weekdayText = (weekday?: number) => weekday && dayNames[weekday - 1] ? `周${dayNames[weekday - 1]}` : '—'
const timeRange = (item: TimelineItem) => {
  const start = new Date(item.startAt)
  const end = item.endAt ? new Date(item.endAt) : null
  if (Number.isNaN(start.getTime())) return '—'
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${pad(start.getHours())}:${pad(start.getMinutes())}${end && !Number.isNaN(end.getTime()) ? `–${pad(end.getHours())}:${pad(end.getMinutes())}` : ''}`
}
/** 将 1-16 / 3,5,7-9 等周次文本格式化为开课说明 */
const weeksText = (weeks?: string) => {
  if (!weeks || !weeks.trim()) return '每周开课'
  const cleaned = weeks.replace(/第/g, '').replace(/周/g, '').trim()
  return `第${cleaned.replace(/,/g, '、')}周开课`
}
function openCourseInfo(item: TimelineItem) {
  if (isCourseItem(item)) courseInfo.value = item
}
/** 桌面端悬浮课程卡片时展示详情，移动端不触发 */
function hoverCourse(item: TimelineItem) {
  if (!isCourseItem(item)) return
  if (typeof window === 'undefined' || typeof document === 'undefined') return
  if (typeof window.matchMedia === 'function' && !window.matchMedia('(hover: hover)').matches) return
  // uni-app H5 的事件对象不保证携带真实 DOM，按数据键查找课程卡片
  const target = Array.from(document.querySelectorAll<HTMLElement>('[data-timeline-key]'))
    .find(node => node.dataset.timelineKey === item.key)
  if (!target) return
  const rect = target.getBoundingClientRect()
  const width = 264
  const left = Math.max(12, Math.min(rect.left + rect.width / 2 - width / 2, window.innerWidth - width - 12))
  const top = Math.min(rect.bottom + 8, window.innerHeight - 230)
  hoverCard.value = { item, left, top }
}
function hideCourse() { hoverCard.value = null }

const filteredEvents = computed(() => {
  const now = Date.now()
  const list = eventFilter.value === 'ALL'
    ? events.value
    : events.value.filter((e) => e.eventType === eventFilter.value)
  return [...list].sort((a, b) => new Date(a.startAt).getTime() - new Date(b.startAt).getTime())
    .map((e) => ({ ...e, past: new Date(e.startAt).getTime() < now }))
})

const form = reactive({
  title: '', eventType: 'PERSONAL', startAt: '', endAt: '', location: '', confirmed: true, remindMinutes: 0,
})
const REMIND_OPTIONS = [
  { value: 0, label: '不提醒' },
  { value: 10, label: '提前10分钟' },
  { value: 30, label: '提前30分钟' },
  { value: 60, label: '提前1小时' },
]

function toast(value: unknown) { uni.showToast({ title: value instanceof Error ? value.message : String(value), icon: 'none' }) }

/** 未来 24 小时内设置过提醒的待办与日程 */
const reminders = ref<UpcomingReminders>({ todos: [], events: [], generatedAt: '' })
async function loadReminders() {
  try { reminders.value = await reminderApi.upcoming() } catch { /* 提醒加载失败不阻塞页面 */ }
}
function clock(value?: string) {
  if (!value) return ''
  const date = new Date(value.replace(' ', 'T'))
  return Number.isNaN(date.getTime()) ? value : `${date.getMonth() + 1}月${date.getDate()}日 ${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
}

async function loadWeek() {
  loading.value = true; error.value = ''
  hoverCard.value = null; courseInfo.value = null
  try {
    const y = weekStart.value.getFullYear()
    const m = String(weekStart.value.getMonth() + 1).padStart(2, '0')
    const d = String(weekStart.value.getDate()).padStart(2, '0')
    items.value = await timelineApi.week(`${y}-${m}-${d}`, week.value)
  } catch (e) { error.value = e instanceof Error ? e.message : '读取失败' } finally { loading.value = false }
}

async function loadEvents() {
  try { events.value = await calendarApi.list({}) } catch (e) { toast(e) }
}

function changeWeek(delta: number) { week.value = Math.min(totalWeeks.value, Math.max(1, week.value + delta)) }
function openImport() { uni.navigateTo({ url: '/pages/import/index' }) }
function manageExperiments() { uni.navigateTo({ url: '/pages/experiment/index' }) }

function openAdd() {
  editing.value = null
  Object.assign(form, { title: '', eventType: 'PERSONAL', startAt: '', endAt: '', location: '', confirmed: true })
  showAdd.value = true
}

function openEdit(item: CalendarEvent) {
  if (item.eventType === 'COURSE' || item.eventType === 'LAB_CLASS') {
    toast('课程与实验课排程由课表管理')
    return
  }
  editing.value = item
  Object.assign(form, {
    title: item.title,
    eventType: item.eventType || 'PERSONAL',
    startAt: toInput(item.startAt),
    endAt: toInput(item.endAt),
    location: item.location || '',
    confirmed: (item.confirmed ?? 1) === 1,
    remindMinutes: item.remindMinutes ?? 0,
  })
  showEdit.value = true
}

function toInput(v?: string) { return v ? (v.length === 16 ? `${v}:00` : v.replace(' ', 'T').slice(0, 16)) : '' }
function fromInput(v: string) {
  const raw = v.trim()
  if (!raw) return null
  return raw.length <= 10 ? `${raw}T00:00:00` : `${raw.replace('T', ' ')}:00`
}

async function submitAdd() {
  if (!form.title.trim()) return toast('请填写日程标题')
  if (!form.startAt) return toast('请选择开始时间')
  try {
    const start = fromInput(form.startAt)!
    const end = form.endAt ? fromInput(form.endAt) ?? undefined : undefined
    await calendarApi.create({
      title: form.title.trim(),
      eventType: form.eventType,
      startAt: start,
      endAt: end,
      location: form.location.trim() || undefined,
      confirmed: form.confirmed ? 1 : 0,
      remindMinutes: form.remindMinutes || undefined,
    })
    showAdd.value = false
    await loadEvents()
    toast('日程已添加')
  } catch (e) { toast(e) }
}

async function submitEdit() {
  if (!editing.value) return
  try {
    await calendarApi.update(editing.value.id, {
      title: form.title.trim(),
      eventType: form.eventType,
      startAt: fromInput(form.startAt)!,
      endAt: form.endAt ? fromInput(form.endAt) ?? undefined : undefined,
      location: form.location.trim() || undefined,
      confirmed: form.confirmed ? 1 : 0,
      remindMinutes: form.remindMinutes || 0,
    })
    showEdit.value = false
    await Promise.all([loadEvents(), loadWeek()])
    toast('已更新')
  } catch (e) { toast(e) }
}

async function removeEvent(item: CalendarEvent) {
  uni.showModal({
    title: '删除日程', content: `确认删除「${item.title}」？`,
    success: async (r) => {
      if (!r.confirm) return
      try { await calendarApi.remove(item.id); await Promise.all([loadEvents(), loadWeek()]); toast('已删除') } catch (e) { toast(e) }
    },
  })
}

function formatRange(startAt: string, endAt?: string) {
  const s = new Date(startAt); const e = endAt ? new Date(endAt) : null
  const fmt = (d: Date) => `${d.getMonth() + 1}/${d.getDate()} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
  const tm = (d: Date) => `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
  return e && e.getTime() !== s.getTime() ? `${fmt(s)} – ${tm(e)}` : fmt(s)
}

async function bootstrap() {
  await loadReminders()
  try {
    semester.value = await semesterApi.current()
    const start = new Date(`${semester.value.startDate}T00:00:00`)
    if (!Number.isNaN(start.getTime())) semesterStart.value = start
    totalWeeks.value = semester.value.totalWeeks || 19
    const current = Math.floor((Date.now() - semesterStart.value.getTime()) / 604800000) + 1
    week.value = Math.min(totalWeeks.value, Math.max(1, current))
  } catch {}
  await Promise.all([loadWeek(), loadEvents()])
}

watch(week, loadWeek)
onMounted(bootstrap)
</script>

<template>
<AppShell active="calendar" title="课程与日程中心" subtitle="周视图统一管理课程、实验课、任务截止和个人日程；手动添加的日程出现在下方列表里。">
  <template #actions>
    <view class="top-actions-local">
      <button class="import" @click="openImport">导入课表</button>
      <button class="ghost" @click="manageExperiments">管理实验</button>
      <button class="add" @click="openAdd">＋ 添加日程</button>
    </view>
  </template>

  <view v-if="reminders.todos.length || reminders.events.length" class="reminder-bar card">
    <view class="reminder-head"><strong>24 小时内提醒</strong><text>{{ reminders.todos.length + reminders.events.length }} 项</text></view>
    <view v-for="item in reminders.todos.slice(0, 3)" :key="`todo-${item.id}`" class="reminder-item">
      <text class="tag">待办</text><text class="title">{{ item.title }}</text><text class="time">{{ clock(item.remindAt) }}</text>
    </view>
    <view v-for="item in reminders.events.slice(0, 3)" :key="`event-${item.id}`" class="reminder-item">
      <text class="tag event">日程</text><text class="title">{{ item.title }}</text><text class="time">{{ clock(item.startAt) }}</text>
    </view>
  </view>

  <view class="calendar-toolbar card">
    <view class="week-switch">
      <button @click="changeWeek(-1)">‹</button>
      <strong>第 {{ week }} 周</strong>
      <small class="semester">{{ semester?.name || '当前学期' }} / 共{{ totalWeeks }}周</small>
      <button @click="changeWeek(1)">›</button>
    </view>
    <view class="filters">
      <button v-for="f in [['ALL', '全部'], ['COURSE', '课程'], ['LAB', '实验课'], ['EXPERIMENT', '实验任务']]" :key="f[0]" :class="{ active: filter === f[0] }" :title="filter === f[0] && f[0] !== 'ALL' ? '再次点击取消筛选' : ''" @click="filter = filter === f[0] ? 'ALL' : f[0]">{{ f[1] }}</button>
    </view>
    <view class="legend">
      <span class="dot course"></span>课程<span class="dot lab"></span>实验课<span class="dot deadline"></span>截止
    </view>
  </view>

  <view v-if="error" class="connection card">
    <view><strong>统一时间线暂时不可用</strong><p>{{ error }}。请确认 MySQL 和后端已启动。</p></view>
    <button @click="bootstrap">重新连接</button>
  </view>

  <view v-else class="schedule-shell card">
    <view class="schedule-scroll">
      <view class="schedule-grid">
        <view class="corner"><small>第 {{ week }} 周</small></view>
        <view v-for="day in days" :key="day.name" class="day-head" :class="{ today: day.today }">
          <strong>{{ day.name }}</strong><small>{{ day.date }}</small>
        </view>
        <template v-for="(slot, slotIndex) in slots" :key="slot.label">
          <view class="time-cell">
            <strong>{{ slot.label }}</strong>
            <small>{{ slot.range.split('–')[0] }}</small>
            <small>{{ slot.range.split('–')[1] }}</small>
          </view>
          <view v-for="dayIndex in 7" :key="`${slot.label}-${dayIndex}`" class="schedule-cell">
            <view v-for="item in (placed[`${dayIndex}-${slotIndex}`] || [])" :key="item.key" :data-timeline-key="item.key" class="event-card" :class="[color(item), { clickable: isCourseItem(item) }]" @click="openCourseInfo(item)" @mouseenter="hoverCourse(item)" @mouseleave="hideCourse">
              <view class="type">{{ item.itemType === 'LAB_CLASS' ? '实验课' : item.itemType.includes('DEADLINE') ? '截止' : '课程' }}</view>
              <strong>{{ item.title }}</strong>
              <small>{{ item.location || item.subtitle || '未填写地点' }}</small>
              <small>{{ timeRange(item).split('–')[0] }}</small>
            </view>
          </view>
        </template>
      </view>
    </view>
    <view v-if="loading" class="loading-cover">正在读取第 {{ week }} 周安排…</view>
    <view v-else-if="!visibleItems.length" class="empty-hint">
      <strong>本周还没有安排</strong>
      <text>导入课表、手动添加日程，或等信息中心转日程。</text>
      <view><button class="primary" @click="openImport">开始导入</button> <button class="ghost" @click="openAdd">＋ 直接添加</button></view>
    </view>
  </view>

  <view class="events-panel card">
    <view class="panel-head">
      <view>
        <h3>我的日程</h3>
        <p>手动添加 / 从信息中心转入 / 由实验截止自动生成</p>
      </view>
      <button class="add" @click="openAdd">＋ 添加日程</button>
    </view>
    <view class="event-filters">
      <text v-for="tab in (['ALL', 'PERSONAL', 'DEADLINE', 'INFORMATION'] as const)" :key="tab" class="chip" :class="{ active: eventFilter === tab }" @click="eventFilter = eventFilter === tab ? 'ALL' : tab">{{ tab === 'ALL' ? '全部' : eventTypeLabels[tab] }}</text>
    </view>
    <view v-if="!filteredEvents.length" class="event-empty"><strong>还没有个人日程</strong><p>点右上角按钮添加，或从信息中心「加入日程」。</p></view>
    <view v-else class="event-list">
      <view v-for="ev in filteredEvents" :key="ev.id" class="event-item" :class="{ past: ev.past, readonly: ev.eventType === 'COURSE' || ev.eventType === 'LAB_CLASS' }">
        <view class="ev-time">
          <strong>{{ formatRange(ev.startAt, ev.endAt) }}</strong>
          <text v-if="ev.past" class="past-badge">已过</text>
          <text v-else-if="(ev.confirmed ?? 1) === 0" class="pending-badge">待确认</text>
        </view>
        <view class="ev-main">
          <strong>{{ ev.title }}</strong>
          <view class="ev-meta">
            <text class="chip small">{{ eventTypeLabels[ev.eventType || 'PERSONAL'] }}</text>
            <text v-if="ev.location" class="loc">📍 {{ ev.location }}</text>
            <text v-if="ev.sourceType === 'INFORMATION'" class="src">来源：信息中心</text>
          </view>
        </view>
        <view class="ev-actions" v-if="ev.eventType !== 'COURSE' && ev.eventType !== 'LAB_CLASS'">
          <button class="ghost" @click="openEdit(ev)">编辑</button>
          <button class="danger" @click="removeEvent(ev)">删除</button>
        </view>
        <view class="ev-actions" v-else><text class="readonly-tip">只读</text></view>
      </view>
    </view>
  </view>

  <view v-if="hoverCard" class="course-hover" :style="{ left: hoverCard.left + 'px', top: hoverCard.top + 'px' }">
    <strong>{{ hoverCard.item.title }}</strong>
    <view class="hover-row"><text>教师</text><span>{{ hoverCard.item.teacher || '—' }}</span></view>
    <view class="hover-row"><text>地点</text><span>{{ hoverCard.item.location || '—' }}</span></view>
    <view class="hover-row"><text>时间</text><span>{{ weekdayText(hoverCard.item.weekday) }} {{ timeRange(hoverCard.item) }}</span></view>
    <view class="hover-row"><text>开课周</text><span>{{ weeksText(hoverCard.item.weeks) }}</span></view>
  </view>

  <view v-if="courseInfo" class="mask" @click.self="courseInfo = null">
    <view class="dialog card course-dialog">
      <view class="dialog-head">
        <view><text class="eyebrow">COURSE</text><h3>课程信息</h3></view>
        <button class="close-btn" @click="courseInfo = null">×</button>
      </view>
      <view class="course-fields">
        <view class="course-field"><text>课程</text><strong>{{ courseInfo.title }}</strong></view>
        <view class="course-field"><text>教师</text><strong>{{ courseInfo.teacher || '—' }}</strong></view>
        <view class="course-field"><text>地点</text><strong>{{ courseInfo.location || '—' }}</strong></view>
        <view class="course-field"><text>上课时间</text><strong>{{ weekdayText(courseInfo.weekday) }} {{ timeRange(courseInfo) }}</strong></view>
        <view class="course-field"><text>开课周</text><strong>{{ weeksText(courseInfo.weeks) }}</strong></view>
      </view>
    </view>
  </view>

  <view v-if="showAdd" class="mask" @click.self="showAdd = false">
    <view class="dialog card">
      <view class="dialog-head">
        <view><text class="eyebrow">CALENDAR</text><h3>添加日程</h3></view>
        <button class="close-btn" @click="showAdd = false">×</button>
      </view>
      <label>标题 *<input v-model="form.title" placeholder="例如：提交实验报告" /></label>
      <label>类型
        <view class="mini-chips">
          <text v-for="t in (eventTypes.filter(x => x !== 'COURSE' && x !== 'LAB_CLASS'))" :key="t" class="chip small" :class="{ active: form.eventType === t }" @click="form.eventType = t">{{ eventTypeLabels[t] }}</text>
        </view>
      </label>
      <view class="form-grid">
        <view><label>开始时间 *</label><input v-model="form.startAt" type="datetime-local" /></view>
        <view><label>结束时间</label><input v-model="form.endAt" type="datetime-local" /></view>
      </view>
      <label>地点<input v-model="form.location" placeholder="可选" /></label>
      <label class="confirm"><switch :checked="form.confirmed" @change="(e: any) => form.confirmed = Boolean(e.detail.value)" /> 时间已确认无误</label>
      <label>提前提醒<view class="remind-options"><text v-for="opt in REMIND_OPTIONS" :key="opt.value" :class="{ active: form.remindMinutes === opt.value }" @click="form.remindMinutes = opt.value">{{ opt.label }}</text></view></label>
      <button class="submit" @click="submitAdd">保存日程</button>
    </view>
  </view>

  <view v-if="showEdit" class="mask" @click.self="showEdit = false">
    <view class="dialog card">
      <view class="dialog-head">
        <view><text class="eyebrow">CALENDAR</text><h3>编辑日程</h3></view>
        <button class="close-btn" @click="showEdit = false">×</button>
      </view>
      <label>标题 *<input v-model="form.title" /></label>
      <view class="form-grid">
        <view><label>开始时间 *</label><input v-model="form.startAt" type="datetime-local" /></view>
        <view><label>结束时间</label><input v-model="form.endAt" type="datetime-local" /></view>
      </view>
      <label>地点<input v-model="form.location" /></label>
      <label class="confirm"><switch :checked="form.confirmed" @change="(e: any) => form.confirmed = Boolean(e.detail.value)" /> 时间已确认</label>
      <label>提前提醒<view class="remind-options"><text v-for="opt in REMIND_OPTIONS" :key="opt.value" :class="{ active: form.remindMinutes === opt.value }" @click="form.remindMinutes = opt.value">{{ opt.label }}</text></view></label>
      <button class="submit" @click="submitEdit">保存修改</button>
    </view>
  </view>
</AppShell>
</template>

<style scoped lang="scss">
.top-actions-local{display:flex;gap:9px}
.top-actions-local button{padding:10px 15px;border-radius:11px;font-weight:650;font-size: 16px;cursor:pointer;transition:all var(--t-fast);border:1px solid transparent}
.import{background:var(--surface);border:1px solid var(--line);color:var(--ink-2)}
.import:hover{border-color:var(--primary-400);color:var(--primary);background:var(--primary-50)}
.ghost{background:var(--surface);border:1px solid var(--line);color:var(--ink-2)}
.ghost:hover{border-color:var(--primary-400);color:var(--primary);background:var(--primary-50)}
.add{background:var(--primary);color:#fff;border:0;box-shadow:var(--shadow-primary)}
.add:hover{background:var(--primary-600);transform:translateY(-1px)}
.remind-options{display:flex;flex-wrap:wrap;gap:6px;margin-top:7px}
.remind-options text{padding:6px 11px;border-radius:9px;background:var(--surface-2);color:var(--muted);font-size: 14px;cursor:pointer;transition:all var(--t-fast)}
.remind-options text:hover{background:var(--primary-soft);color:var(--primary)}
.remind-options text.active{background:var(--primary);color:#fff;box-shadow:0 4px 12px rgba(23,105,224,.28)}
.reminder-bar{display:grid;gap:7px;padding:13px 16px;margin-bottom:14px;background:var(--warning-soft);border:1px solid var(--warning-soft);border-left:4px solid var(--warning)}
.reminder-head{display:flex;justify-content:space-between;align-items:center}
.reminder-head strong{font-size: 15px;color:var(--warning)}
.reminder-head text{font-size: 13px;color:var(--amber)}
.reminder-item{display:flex;align-items:center;gap:8px;font-size: 14px;color:var(--ink-2)}
.reminder-item .tag{padding:2px 7px;border-radius:var(--r-pill);background:var(--amber-soft);color:var(--amber);font-size: 12px;white-space:nowrap}
.reminder-item .tag.event{background:var(--primary-soft);color:var(--primary)}
.reminder-item .title{flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.reminder-item .time{font-size: 13px;color:var(--muted);white-space:nowrap}
.calendar-toolbar{display:flex;align-items:center;gap:24px;padding:14px 18px;margin-bottom:14px}
.week-switch{display:flex;align-items:center;gap:12px}
.week-switch .semester{font-size: 14px;color:var(--muted)}
.week-switch button{display:inline-flex;align-items:center;justify-content:center;width:32px;height:32px;padding:0;line-height:1;border-radius:10px;background:var(--primary-soft);color:var(--primary);font-size: 20px;border:0;cursor:pointer;transition:all var(--t-fast)}
.week-switch button:hover{background:var(--primary);color:#fff;transform:translateY(-1px)}
.filters{display:flex;gap:5px;flex:1}
.filters button{padding:8px 12px;border-radius:10px;color:var(--muted);background:transparent;font-size: 16px;border:0;cursor:pointer;transition:all var(--t-fast)}
.filters button:hover{color:var(--primary);background:var(--primary-50)}
.filters button.active{background:var(--primary-soft);color:var(--primary);font-weight:700}
.legend{display:flex;align-items:center;gap:6px;color:var(--muted);font-size: 14px}
.dot{width:7px;height:7px;border-radius:50%;margin-left:5px}
.dot.course{background:var(--primary)}.dot.lab{background:var(--success)}.dot.deadline{background:var(--rose)}
.connection{display:flex;justify-content:space-between;align-items:center;padding:15px 18px;margin-bottom:14px;border-left:4px solid var(--warning)}
.connection p{display:inline;margin-left:8px;color:var(--muted);font-size: 15px}
.connection button{padding:8px 11px;border-radius:9px;background:var(--primary-soft);color:var(--primary);font-size: 16px;cursor:pointer;transition:all var(--t-fast)}
.connection button:hover{background:var(--primary);color:#fff}
.schedule-shell{position:relative;overflow:hidden;margin-bottom:16px}
.schedule-shell.muted{opacity:.75}
.schedule-scroll{overflow:auto}
.schedule-grid{display:grid;grid-template-columns:82px repeat(7,minmax(130px,1fr));min-width:1000px;background:var(--canvas);gap:1px}
.corner,.day-head,.time-cell,.schedule-cell{background:var(--surface)}
.corner{display:grid;place-items:center;color:var(--muted)}
.day-head{height:66px;display:grid;place-items:center;align-content:center;gap:3px}
.day-head strong{font-size: 17px}
.day-head small{color:var(--muted);font-size: 14px}
.day-head.today{background:var(--teal-soft);color:var(--teal)}
.time-cell{height:144px;display:grid;place-items:center;align-content:center}
.time-cell strong{font-size: 26px;font-weight:500}
.time-cell small{font-size: 14px;color:var(--muted);margin-top:5px}
.schedule-cell{height:144px;padding:4px;background:var(--surface-2);display:grid;gap:4px;align-content:start}
.event-card{padding:9px;border-radius:12px;color:#fff;display:grid;gap:4px;min-height:62px;box-shadow:var(--shadow-sm)}
.event-card.clickable{cursor:pointer;transition:transform var(--t-fast),box-shadow var(--t-fast)}
.event-card.clickable:hover{transform:translateY(-2px);box-shadow:var(--shadow-md)}
.event-card strong{font-size: 16px;line-height:1.35}
.event-card small{font-size: 13px;opacity:.9}
.event-card .type{font-size: 12px;opacity:.78}
.event-card.course{background:var(--primary)}.event-card.c1{background:var(--primary)}.event-card.c2{background:var(--purple)}.event-card.c3{background:var(--warning)}.event-card.c0{background:var(--teal)}
.event-card.lab{background:var(--success)}.event-card.deadline{background:var(--rose)}.event-card.plan{background:var(--amber)}
.loading-cover{position:absolute;inset:0;background:rgba(255,255,255,.72);backdrop-filter:blur(2px);display:grid;place-items:center;color:var(--primary);font-size: 16px}
.empty-hint{position:absolute;left:50%;top:160px;transform:translateX(-50%);display:grid;gap:7px;text-align:center;padding:20px 28px;border-radius:16px;background:rgba(255,255,255,.94);box-shadow:var(--shadow-md)}
.empty-hint text{color:var(--muted);font-size: 15px}
.empty-hint button{padding:8px 12px;border-radius:9px;font-size: 16px;cursor:pointer;transition:all var(--t-fast)}
.empty-hint .primary{background:var(--primary);color:#fff;box-shadow:var(--shadow-primary)}.empty-hint .primary:hover{background:var(--primary-600);transform:translateY(-1px)}.empty-hint .ghost{background:var(--primary-soft);color:var(--primary);border:1px solid var(--line)}

.events-panel{padding:20px}
.panel-head{display:flex;justify-content:space-between;align-items:flex-start;margin-bottom:14px}
.panel-head h3{margin:0 0 4px;font-size: 17px}
.panel-head p{margin:0;color:var(--muted);font-size: 15px}
.event-filters{display:flex;gap:7px;margin-bottom:12px}
.chip{padding:5px 11px;border-radius:var(--r-pill);background:var(--surface-2);color:var(--muted);font-size: 15px;cursor:pointer;transition:all var(--t-fast)}
.chip:hover{background:var(--primary-soft);color:var(--primary)}
.chip.active{background:var(--primary);color:#fff;box-shadow:0 4px 12px rgba(23,105,224,.28)}
.chip.small{font-size: 14px}
.event-empty{text-align:center;padding:40px;color:var(--muted)}
.event-empty strong{display:block;color:var(--ink);margin-bottom:6px;font-size: 18px}
.event-empty p{margin:0;font-size: 16px}
.event-list{display:grid;gap:10px}
.event-item{display:flex;align-items:flex-start;gap:12px;padding:14px 16px;border:1px solid var(--line);border-radius:var(--r-md);background:var(--surface-2);transition:all var(--t-fast);border-left:3px solid transparent}
.event-item:hover{background:var(--primary-50);border-color:var(--primary-400);transform:translateX(2px)}
.event-item.past{opacity:.6}
.event-item.past .ev-main strong{text-decoration:line-through}
.ev-time{min-width:180px;display:grid;gap:4px;flex-shrink:0}
.ev-time strong{font-size: 16px;color:var(--ink-2)}
.past-badge{background:var(--danger-soft);color:var(--danger);padding:2px 8px;border-radius:var(--r-pill);font-size: 13px;width:max-content}
.pending-badge{background:var(--warning-soft);color:var(--warning);padding:2px 8px;border-radius:var(--r-pill);font-size: 13px;width:max-content}
.ev-main{flex:1;min-width:0;display:grid;gap:6px}
.ev-main strong{font-size: 17px;color:var(--ink)}
.ev-meta{display:flex;gap:10px;flex-wrap:wrap;align-items:center}
.ev-meta .chip{padding:3px 8px;background:var(--primary-soft);color:var(--primary);font-size: 13px}
.loc,.src{font-size: 14px;color:var(--muted)}
.ev-actions{display:flex;gap:6px;flex-shrink:0}
.ev-actions button{padding:7px 11px;border-radius:9px;font-size: 15px;cursor:pointer;transition:all var(--t-fast)}
.ev-actions .ghost{background:var(--surface);border:1px solid var(--line);color:var(--muted)}
.ev-actions .ghost:hover{border-color:var(--primary-400);color:var(--primary);background:var(--primary-50)}
.ev-actions .danger{background:var(--danger-soft);color:var(--danger);border:0}
.ev-actions .danger:hover{filter:brightness(.95);transform:translateY(-1px)}
.readonly-tip{color:var(--muted);font-size: 14px;font-style:italic}

.mask{position:fixed;inset:0;background:rgba(8,24,48,.46);z-index:20;display:grid;place-items:center;padding:20px;backdrop-filter:blur(6px);animation:fadeIn .2s ease}
@keyframes fadeIn{from{opacity:0}to{opacity:1}}
.dialog{width:min(560px,100%);max-height:90vh;overflow:auto;padding:25px;position:relative;box-shadow:var(--shadow-lg);border-radius:var(--r-xl)}
.dialog-head{display:flex;justify-content:space-between;align-items:flex-start;margin-bottom:18px}
.dialog-head h3{margin:7px 0;font-size: 17px}
.close-btn{position:absolute;top:16px;right:16px;background:var(--surface-2);border:0;border-radius:10px;width:36px;height:36px;font-size: 22px;color:var(--muted);cursor:pointer;display:grid;place-items:center;line-height:1;transition:all var(--t-fast)}
.close-btn:hover{background:var(--danger-soft);color:var(--danger)}
.dialog label{display:block;margin:12px 0 6px;font-size: 16px;font-weight:650;color:var(--ink-2)}
.dialog input{width:100%;border:1.5px solid var(--line);border-radius:10px;background:var(--surface-2);padding:10px 13px;font-size: 16px;height:42px;outline:none;transition:all var(--t-fast)}
.dialog input:focus{border-color:var(--primary-400);background:var(--surface);box-shadow:0 0 0 4px var(--primary-soft)}
.dialog .form-grid{display:grid;grid-template-columns:1fr 1fr;gap:12px}
.course-hover{position:fixed;z-index:40;width:264px;padding:13px 14px;border-radius:14px;background:var(--surface);border:1px solid var(--line);box-shadow:var(--shadow-lg);pointer-events:none}
.course-hover>strong{display:block;font-size: 15px;color:var(--ink);margin-bottom:8px}
.hover-row{display:flex;justify-content:space-between;gap:10px;padding:3px 0;font-size: 13px;line-height:1.5}
.hover-row text{color:var(--muted);flex-shrink:0}
.hover-row span{color:var(--ink-2);text-align:right}
.course-fields{display:grid;gap:0;border-top:1px solid var(--line)}
.course-field{display:flex;justify-content:space-between;gap:18px;padding:14px 2px;border-bottom:1px solid var(--line);font-size: 16px;transition:background var(--t-fast)}
.course-field:hover{background:var(--primary-50)}
.course-field text{color:var(--muted);flex-shrink:0}
.course-field strong{color:var(--ink);font-weight:600;text-align:right;line-height:1.6}
@media(max-width:800px){.course-dialog{width:min(360px,100%)}.course-field{padding:12px 0;font-size: 15px}}
.mini-chips{display:flex;flex-wrap:wrap;gap:5px}
.mini-chips .chip{padding:5px 10px}
.confirm{display:flex!important;align-items:center;gap:10px;font-weight:500!important;color:var(--ink-2)!important}
.submit{width:100%;height:46px;border-radius:12px;background:var(--primary);color:#fff;font-weight:700;margin-top:18px;font-size: 17px;border:0;cursor:pointer;box-shadow:var(--shadow-primary);transition:all var(--t-fast)}
.submit:hover{background:var(--primary-600);transform:translateY(-1px)}

@media(max-width:900px){
  .calendar-toolbar{display:grid;gap:10px;padding:12px}
  .week-switch{justify-content:space-between}
  .filters{overflow:auto}
  .filters button{white-space:nowrap}
  .legend{display:none}
  .schedule-grid{grid-template-columns:66px repeat(7,112px);min-width:850px}
  .schedule-cell,.time-cell{height:126px}
  .day-head{height:58px}
  .event-card{padding:7px}
  .event-item{display:grid;gap:8px}
  .ev-time{min-width:0}
  .ev-actions{width:100%;justify-content:flex-end}
  .top-actions-local{width:100%}.top-actions-local button{flex:1}
}
</style>

