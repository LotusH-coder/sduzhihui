<script setup lang="ts">
import { nextTick, onMounted, ref } from 'vue'
import AppShell from '../../layouts/AppShell.vue'
import StatCard from '../../components/StatCard.vue'
import { informationApi, notificationApi, uploadInformation } from '../../api'
import type { AppNotification, InformationView, InfoSource, InfoStats } from '../../types/api'

const stats = ref<InfoStats>({ pending: 0, unread: 0, todayNew: 0, dueSoon: 0, deadlines: [], notificationUnread: 0 })
const records = ref<InformationView[]>([])
const sources = ref<InfoSource[]>([])
const notifications = ref<AppNotification[]>([])
const selected = ref<InformationView | null>(null)
const query = ref('')
const status = ref('ALL')
const category = ref('ALL')
const onlyUnread = ref(false)
const page = ref(1)
const total = ref(0)
const loading = ref(false)
const uploading = ref(false)
const fetchingId = ref<number | null>(null)
const createOpen = ref(false)
const createText = ref('')
const createTitle = ref('')
const createUrl = ref('')
const showContent = ref(false)
const newTag = ref('')
const sourceFormOpen = ref(false)
const sourceName = ref('')
const sourceUrl = ref('')
const sourceEncoding = ref('UTF-8')
const message = ref('')
const form = ref({ title: '', category: 'NOTICE', publisher: '', location: '', targetAudience: '', materialRequirements: '', summary: '', activityStartAt: '', activityEndAt: '', deadlineAt: '' })

const statusTabs = [['ALL', '全部'], ['PENDING', '待处理'], ['LATER', '稍后'], ['REGISTERED', '已计划'], ['EXPIRED', '已过期'], ['DONE', '已完成'], ['ARCHIVED', '已归档']]
const categories = [['ALL', '全部分类'], ['NOTICE', '通知'], ['LECTURE', '讲座'], ['COMPETITION', '竞赛'], ['RECRUIT', '招募'], ['VOLUNTEER', '志愿'], ['SCHOLARSHIP', '奖助'], ['TRAINING', '培训'], ['MEETING', '会议'], ['ACADEMIC', '教学']]
const statusLabelMap: Record<string, string> = Object.fromEntries(statusTabs)
const categoryLabelMap: Record<string, string> = Object.fromEntries(categories)
const statusLabel = (value: string) => statusLabelMap[value] || value
const categoryLabel = (value?: string) => categoryLabelMap[value || ''] || '通知'

function toast(value: unknown) { uni.showToast({ title: value instanceof Error ? value.message : String(value), icon: 'none' }) }
function format(value?: string) { if (!value) return ''; return value.replace('T', ' ').slice(0, 16) }
function toInput(value?: string) { return value ? value.replace('T', ' ').slice(0, 16) : '' }
function fromInput(value: string) { const raw = value.trim(); if (!raw) return null; return raw.length <= 10 ? `${raw.replace(/\//g, '-')}T00:00:00` : `${raw.replace(/\//g, '-').replace(' ', 'T')}:00` }

async function loadStats() { try { stats.value = await informationApi.stats() } catch (e) { toast(e) } }
async function loadNotifications() { try { notifications.value = await notificationApi.list(true, 5) } catch { notifications.value = [] } }
async function loadSources() { try { sources.value = await informationApi.sources() } catch (e) { toast(e) } }
const notifyPref = ref(true)
async function loadPreferences() { try { notifyPref.value = (await notificationApi.preferences()).informationNew } catch { } }
/** 通知偏好开关：关闭后新信息不再生成站内通知 */
async function toggleNotificationPref() {
  const next = !notifyPref.value
  try {
    await notificationApi.savePreferences({ informationNew: next })
    notifyPref.value = next
    if (!next) notifications.value = []
    toast(next ? '新信息通知已开启' : '新信息通知已关闭')
  } catch (e) { toast(e) }
}

async function load(reset = true) {
  if (reset) page.value = 1
  loading.value = true
  try {
    const result = await informationApi.list({ query: query.value, status: status.value === 'ALL' ? undefined : status.value, category: category.value === 'ALL' ? undefined : category.value, onlyUnread: onlyUnread.value || undefined, page: page.value, size: 20 })
    records.value = reset ? result.records : [...records.value, ...result.records]
    total.value = result.total
  } catch (e) { toast(e) } finally { loading.value = false }
}
function search() { load(true) }
function switchStatus(value: string) { status.value = value; load(true) }
function switchCategory(value: string) { category.value = value; load(true) }
function toggleUnread() { onlyUnread.value = !onlyUnread.value; load(true) }
function loadMore() { page.value += 1; load(false) }
async function refreshAll() { await Promise.all([load(true), loadStats(), loadNotifications(), loadSources(), loadPreferences()]) }

async function openDetail(item: InformationView) {
  try {
    const detail = await informationApi.detail(item.id, true)
    selected.value = detail
    showContent.value = false
    fillForm(detail)
    notifications.value = notifications.value.filter(n => n.businessId !== detail.id)
    loadStats()
    const index = records.value.findIndex(r => r.id === detail.id)
    if (index >= 0) records.value[index] = detail
  } catch (e) { toast(e) }
}
function fillForm(value: InformationView) {
  form.value = {
    title: value.title, category: value.category || 'NOTICE', publisher: value.publisher || '', location: value.location || '',
    targetAudience: value.targetAudience || '', materialRequirements: value.materialRequirements || '', summary: value.summary || '',
    activityStartAt: toInput(value.activityStartAt), activityEndAt: toInput(value.activityEndAt), deadlineAt: toInput(value.deadlineAt),
  }
}
async function save(confirmDeadline = false) {
  if (!selected.value) return
  const payload: Record<string, unknown> = {
    title: form.value.title, category: form.value.category, publisher: form.value.publisher, location: form.value.location,
    targetAudience: form.value.targetAudience, materialRequirements: form.value.materialRequirements, summary: form.value.summary,
    activityStartAt: fromInput(form.value.activityStartAt), activityEndAt: fromInput(form.value.activityEndAt),
    deadlineAt: fromInput(form.value.deadlineAt), deadlineConfirmed: confirmDeadline ? 1 : 0,
  }
  try {
    const updated = await informationApi.update(selected.value.id, payload)
    selected.value = updated
    fillForm(updated)
    const index = records.value.findIndex(r => r.id === updated.id)
    if (index >= 0) records.value[index] = updated
    toast(confirmDeadline ? '截止时间已确认' : '已保存修改')
    loadStats()
  } catch (e) { toast(e) }
}
async function setStatus(value: string) {
  if (!selected.value) return
  try {
    const updated = await informationApi.status(selected.value.id, value)
    selected.value = updated
    const index = records.value.findIndex(r => r.id === updated.id)
    if (index >= 0) records.value[index] = updated
    toast(`已标记为${statusLabel(value)}`)
    loadStats()
  } catch (e) { toast(e) }
}
async function convert(target: 'TODO' | 'CALENDAR') {
  if (!selected.value) return
  try {
    const result = await informationApi.convert(selected.value.id, target)
    toast(result.existing ? '已存在对应记录' : target === 'TODO' ? '已加入待办' : '已加入日程')
    await loadStats()
    if (target === 'CALENDAR') await refreshAll()
  } catch (e) { toast(e) }
}
async function remove() {
  if (!selected.value) return
  const id = selected.value.id
  uni.showModal({ title: '删除信息', content: '删除后原文保留在数据库中但不会显示，确定继续？', success: async (result) => {
    if (!result.confirm) return
    try { await informationApi.remove(id); selected.value = null; records.value = records.value.filter(r => r.id !== id); total.value = Math.max(0, total.value - 1); toast('已删除'); loadStats() } catch (e) { toast(e) }
  } })
}
async function addTag() {
  if (!selected.value || !newTag.value.trim()) return
  try {
    await informationApi.addTag(selected.value.id, newTag.value.trim())
    selected.value = await informationApi.detail(selected.value.id, false)
    newTag.value = ''
  } catch (e) { toast(e) }
}
async function removeTag(name: string) {
  if (!selected.value) return
  try {
    await informationApi.removeTag(selected.value.id, name)
    selected.value = await informationApi.detail(selected.value.id, false)
  } catch (e) { toast(e) }
}

async function openCreate() { createOpen.value = true; message.value = '' }
async function submitCreate() {
  if (!createText.value.trim() && !createTitle.value.trim()) { message.value = '请粘贴通知内容或填写标题'; return }
  try {
    const created = await informationApi.create({ title: createTitle.value, content: createText.value, originalUrl: createUrl.value })
    createOpen.value = false
    createText.value = ''; createTitle.value = ''; createUrl.value = ''
    await refreshAll()
    await openDetail(created)
    toast('已提取为待确认信息')
  } catch (e) { message.value = e instanceof Error ? e.message : '创建失败' }
}
async function uploadFile(kind: 'file' | 'image') {
  try {
    const path = kind === 'file'
      ? await pickDocument()
      : await new Promise<string>((resolve, reject) => uni.chooseImage({ count: 1, success: r => resolve(r.tempFilePaths[0]), fail: reject }))
    uploading.value = true
    const created = await uploadInformation(path)
    createOpen.value = false
    await refreshAll()
    await openDetail(created)
    toast('文件内容已提取，请确认字段')
  } catch (e) { message.value = e instanceof Error ? e.message : '上传失败' } finally { uploading.value = false }
}
function pickDocument(): Promise<string> {
  return new Promise((resolve, reject) => uni.chooseFile({ count: 1, extension: ['pdf', 'txt', 'md'], success: (r) => {
    const files = Array.isArray(r.tempFiles) ? r.tempFiles : [r.tempFiles]
    resolve((files[0] as { path: string }).path)
  }, fail: reject }))
}

async function fetchSource(source: InfoSource) {
  fetchingId.value = source.id
  try {
    const result = await informationApi.fetchSource(source.id)
    toast(result.message)
    await refreshAll()
  } catch (e) { toast(e) } finally { fetchingId.value = null }
}
async function toggleSource(source: InfoSource) {
  try { await informationApi.setSourceEnabled(source.id, source.enabled !== 1); await loadSources() } catch (e) { toast(e) }
}
/** 顶部“＋ 网页来源”：打开表单并滚动到页面下方的来源管理区 */
async function jumpToSources() {
  sourceFormOpen.value = true
  await nextTick()
  uni.pageScrollTo({ selector: '.sources-panel', duration: 360 })
}
async function addSource() {
  try {
    await informationApi.addSource({ name: sourceName.value, sourceUrl: sourceUrl.value, encoding: sourceEncoding.value })
    sourceFormOpen.value = false; sourceName.value = ''; sourceUrl.value = ''
    await loadSources()
    toast('来源已添加')
  } catch (e) { toast(e) }
}
async function readAll() {
  try { await notificationApi.readAll(); notifications.value = []; loadStats(); toast('通知已全部标记为已读') } catch (e) { toast(e) }
}
async function openNotification(item: AppNotification) {
  try { await notificationApi.read(item.id); notifications.value = notifications.value.filter(n => n.id !== item.id) } catch { }
  if (item.businessType === 'INFORMATION' && item.businessId) {
    const found = records.value.find(r => r.id === item.businessId)
    if (found) openDetail(found)
    else { try { const detail = await informationApi.detail(item.businessId, true); selected.value = detail; fillForm(detail) } catch (e) { toast(e) } }
  }
  // 待办/日程提醒：跳转到日程页查看提醒与安排
  if ((item.businessType === 'TODO' || item.businessType === 'CALENDAR') && item.businessId) {
    uni.redirectTo({ url: '/pages/calendar/index' })
  }
}

onMounted(() => { refreshAll() })
</script>

<template>
<AppShell active="information" title="校园信息中心" subtitle="把分散的通知、活动和截止时间收进统一信息流，AI 只做建议，确认后才进入正式课表与待办。">
  <template #actions><view class="head-actions"><button class="ghost" @click="jumpToSources">＋ 网页来源</button><button class="primary" @click="openCreate">粘贴文本 / 上传</button></view></template>

  <view class="stats">
    <StatCard label="待处理信息" :value="String(stats.pending)" note="尚未确认或安排" />
    <StatCard label="今日新增" :value="String(stats.todayNew)" note="来自已启用来源与手动上传" tone="#7b52d9" />
    <StatCard label="3 天内截止" :value="String(stats.dueSoon)" note="需要尽快确认" tone="#f0a128" />
    <StatCard label="未读通知" :value="String(stats.notificationUnread)" note="登录后自动提醒" tone="#2fb47c" />
  </view>

  <view v-if="notifications.length" class="notice-bar card">
    <view class="notice-copy"><text class="eyebrow">新通知</text><view v-for="item in notifications" :key="item.id" class="notice-line" @click="openNotification(item)"><strong>{{ item.title }}</strong><small>{{ format(item.createdAt) }}</small></view></view>
    <view class="notice-actions">
      <button class="ghost" :class="{ active: !notifyPref }" @click="toggleNotificationPref">{{ notifyPref ? '通知已开启' : '通知已关闭' }}</button>
      <button class="ghost" @click="readAll">全部已读</button>
    </view>
  </view>

  <view class="card toolbar">
    <view class="search-row">
      <input v-model="query" placeholder="搜索标题、主办方或正文" @confirm="search" />
      <button class="primary" @click="search">搜索</button>
      <button class="ghost" :class="{ active: onlyUnread }" @click="toggleUnread">仅看未读</button>
    </view>
    <view class="chip-row">
      <text v-for="tab in statusTabs" :key="tab[0]" class="chip" :class="{ active: status === tab[0] }" @click="switchStatus(tab[0])">{{ tab[1] }}</text>
      <text class="divider"></text>
      <text v-for="item in categories" :key="item[0]" class="chip small" :class="{ active: category === item[0] }" @click="switchCategory(item[0])">{{ item[1] }}</text>
    </view>
  </view>

  <view class="grid info-layout">
    <view class="card list-panel">
      <view class="panel-head"><view><h3>信息收件箱</h3><p>共 {{ total }} 条 · 点击查看详情并确认字段</p></view><text v-if="loading" class="loading">加载中…</text></view>
      <view v-if="!records.length && !loading" class="empty"><strong>还没有信息</strong><p>点击右上角“粘贴文本 / 上传”，或刷新网页来源抓取学院通知。</p></view>
      <view v-for="item in records" :key="item.id" class="info-row" :class="{ selected: selected?.id === item.id, unread: item.unread }" @click="openDetail(item)">
        <view class="row-top">
          <view class="title-line"><text v-if="item.unread" class="dot"></text><strong>{{ item.title }}</strong></view>
          <text class="state" :class="item.processStatus.toLowerCase()">{{ statusLabel(item.processStatus) }}</text>
        </view>
        <p class="summary">{{ item.summary || '暂无摘要' }}</p>
        <view class="meta">
          <text>{{ categoryLabel(item.category) }}</text>
          <text v-if="item.publisher">{{ item.publisher }}</text>
          <text v-if="item.deadlineAt" class="deadline" :class="{ urgent: item.deadlineConfirmed === 0 }">截止 {{ format(item.deadlineAt) }}{{ item.deadlineConfirmed === 0 ? '（待确认）' : '' }}</text>
          <text v-if="item.location">地点 {{ item.location }}</text>
        </view>
      </view>
      <button v-if="records.length < total" class="more" @click="loadMore">加载更多</button>
    </view>

    <view class="card detail-panel">
      <template v-if="selected">
        <view class="detail-head"><view><text class="eyebrow">信息详情</text><h2>{{ selected.title }}</h2><p v-if="selected.originalUrl">来源：<a :href="selected.originalUrl" target="_blank">{{ selected.originalUrl }}</a></p></view><text class="close" @click="selected = null">×</text></view>
        <view v-if="selected.aiConfidence !== undefined && selected.aiConfidence !== null" class="ai-hint">抽取置信度 {{ Math.round(selected.aiConfidence * 100) }}% · 字段仍需人工确认</view>
        <view v-if="Object.keys(selected.evidence || {}).length" class="evidence-panel">
          <text class="eyebrow">原文证据</text>
          <view v-for="(snippet, field) in selected.evidence" :key="field" class="evidence-item">
            <text class="evidence-field">{{ field }}</text>
            <small>“{{ snippet }}”</small>
          </view>
        </view>
        <view class="form-grid">
          <label class="full">标题<input v-model="form.title" /></label>
          <label>分类<view class="mini-chips"><text v-for="item in categories.slice(1)" :key="item[0]" class="chip small" :class="{ active: form.category === item[0] }" @click="form.category = item[0]">{{ item[1] }}</text></view></label>
          <label>主办方<input v-model="form.publisher" /></label>
          <label>活动开始<input v-model="form.activityStartAt" placeholder="2026-09-01 14:00" /></label>
          <label>活动结束<input v-model="form.activityEndAt" placeholder="2026-09-01 16:00" /></label>
          <label>报名截止<input v-model="form.deadlineAt" placeholder="2026-08-30 17:00" /></label>
          <label>地点<input v-model="form.location" /></label>
          <label class="full">面向对象<input v-model="form.targetAudience" /></label>
          <label class="full">材料要求<textarea v-model="form.materialRequirements" /></label>
          <label class="full">摘要<textarea v-model="form.summary" /></label>
        </view>
        <view class="tag-area">
          <text v-for="tag in selected.tags" :key="tag" class="tag-chip">{{ tag }}<text class="tag-remove" @click="removeTag(tag)">×</text></text>
          <input v-model="newTag" placeholder="新增标签" @confirm="addTag" /><button class="ghost" @click="addTag">添加</button>
        </view>
        <view class="detail-actions">
          <button class="primary" @click="save(false)">保存修改</button>
          <button class="ghost" @click="save(true)">确认截止时间</button>
          <button class="ghost" @click="convert('TODO')">转待办</button>
          <button class="ghost" @click="convert('CALENDAR')">加入日程</button>
          <button class="ghost" @click="setStatus('DONE')">标记完成</button>
          <button class="ghost" @click="setStatus('ARCHIVED')">归档</button>
          <button class="danger" @click="remove">删除</button>
        </view>
        <view class="content-toggle" @click="showContent = !showContent"><text>{{ showContent ? '收起原文' : '查看原文' }}</text><text>{{ showContent ? '▲' : '▼' }}</text></view>
        <view v-if="showContent" class="original">{{ selected.originalContent || '暂无原文' }}</view>
      </template>
      <view v-else class="detail-empty"><text class="big">◫</text><strong>选择一条信息</strong><p>可以在这里修正 AI 或规则抽取的字段，确认后转成待办、日程或归档。</p></view>
    </view>
  </view>

  <view class="card sources-panel">
    <view class="panel-head"><view><h3>网页来源</h3><p>只抓取公开列表页，微信推文请粘贴正文或上传截图。</p></view><button class="ghost" @click="sourceFormOpen = !sourceFormOpen">{{ sourceFormOpen ? '收起' : '添加来源' }}</button></view>
    <view v-if="sourceFormOpen" class="source-form">
      <input v-model="sourceName" placeholder="来源名称，例如：软件学院通知公告" />
      <input v-model="sourceUrl" placeholder="列表页网址 https://..." />
      <input v-model="sourceEncoding" placeholder="编码，例如 UTF-8 或 GB18030" />
      <button class="primary" @click="addSource">保存来源</button>
    </view>
    <view v-for="source in sources" :key="source.id" class="source-row">
      <view class="source-main"><strong>{{ source.name }}</strong><small>{{ source.sourceUrl }}</small><small v-if="source.lastFetchedAt">上次抓取 {{ format(source.lastFetchedAt) }} · {{ source.lastStatus || '未运行' }}<text v-if="source.lastError"> · {{ source.lastError }}</text><text v-if="source.nextFetchAt"> · 下次 {{ format(source.nextFetchAt) }}</text></small><small v-else>尚未抓取</small></view>
      <view class="source-actions"><text class="chip" :class="{ active: source.enabled === 1 }" @click="toggleSource(source)">{{ source.enabled === 1 ? '已启用' : '已停用' }}</text><button class="ghost" :disabled="fetchingId === source.id" @click="fetchSource(source)">{{ fetchingId === source.id ? '抓取中…' : '立即抓取' }}</button></view>
    </view>
  </view>

  <view v-if="createOpen" class="overlay" @click.self="createOpen = false">
    <view class="modal card">
      <view class="panel-head"><view><h3>粘贴通知或上传文件</h3><p>标题可留空，系统会从正文提取；所有时间字段默认待确认。</p></view><text class="close" @click="createOpen = false">×</text></view>
      <label>标题（可选）<input v-model="createTitle" placeholder="例如：关于举办程序设计竞赛的通知" /></label>
      <label>原文链接（可选）<input v-model="createUrl" placeholder="https://..." /></label>
      <label>通知正文<textarea v-model="createText" placeholder="把公众号推文、群通知或网页内容粘贴到这里" /></label>
      <view v-if="message" class="error-line">{{ message }}</view>
      <view class="modal-actions"><button class="ghost" @click="uploadFile('file')">上传 PDF / TXT</button><button class="ghost" @click="uploadFile('image')">上传截图</button><button class="primary" :disabled="uploading" @click="submitCreate">{{ uploading ? '识别中…' : '提取并保存' }}</button></view>
    </view>
  </view>
</AppShell>
</template>

<style scoped lang="scss">
.head-actions{display:flex;gap:9px}
button{font-size: 16px;font-weight:650;padding:10px 16px;border-radius:12px;cursor:pointer;border:1px solid transparent;transition:all var(--t-fast)}
button.primary{background:var(--primary);color:#fff;box-shadow:var(--shadow-primary)}
button.primary:hover{background:var(--primary-600);transform:translateY(-1px)}
button.ghost{background:var(--primary-soft);color:var(--primary)}
button.ghost:hover{background:#dce9ff}
button.ghost.active{background:var(--primary);color:#fff}
button.danger{background:var(--danger-soft);color:var(--danger)}
button:disabled{opacity:.55;cursor:not-allowed}
.stats{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:14px}
.notice-bar{display:flex;align-items:center;justify-content:space-between;gap:16px;padding:16px 20px;margin-top:15px;border-left:4px solid var(--warning);background:linear-gradient(90deg,var(--warning-soft),transparent 70%)}
.notice-copy{display:grid;gap:6px;flex:1;min-width:0}
.notice-line{display:flex;align-items:center;justify-content:space-between;gap:10px;cursor:pointer;padding:5px 8px;border-radius:8px;transition:background var(--t-fast)}
.notice-line:hover{background:rgba(255,255,255,.6)}
.notice-line strong{font-size: 16px;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.notice-line small{color:var(--muted);font-size: 14px;flex-shrink:0}
.toolbar{padding:16px 20px;margin-top:15px;display:grid;gap:12px}
.search-row{display:flex;gap:9px;align-items:center}
.search-row input{flex:1;height:42px;border:1.5px solid var(--line);background:var(--surface-2);border-radius:12px;padding:0 14px;font-size: 16px;transition:all var(--t-fast);outline:none}
.search-row input:focus{border-color:var(--primary-400);background:#fff;box-shadow:0 0 0 4px var(--primary-soft)}
.chip-row{display:flex;flex-wrap:wrap;gap:7px;align-items:center}
.chip{padding:6px 12px;border-radius:999px;background:var(--surface-2);color:var(--muted);font-size: 15px;cursor:pointer;transition:all var(--t-fast);font-weight:500}
.chip:hover{background:var(--primary-soft);color:var(--primary)}
.chip.active{background:var(--primary);color:#fff;box-shadow:0 4px 12px rgba(23,105,224,.28)}
.chip.small{font-size: 14px}
.divider{width:1px;height:16px;background:var(--line);margin:0 3px}
.info-layout{grid-template-columns:minmax(0,1.25fr) minmax(340px,.85fr);margin-top:15px;align-items:start}
.list-panel{padding:20px;min-height:420px}
.panel-head{display:flex;justify-content:space-between;align-items:flex-start;gap:12px;margin-bottom:15px}
.panel-head h3{margin:0 0 5px;font-size: 17px;color:var(--ink)}
.panel-head p{margin:0;color:var(--muted);font-size: 15px}
.loading{color:var(--muted);font-size: 15px}
.empty{padding:46px 16px;text-align:center;color:var(--muted)}
.empty strong{display:block;color:var(--ink);margin-bottom:7px;font-size: 18px}
.empty p{font-size: 16px;line-height:1.7;margin:0}
.info-row{padding:14px 12px;border-top:1px solid var(--line-soft);border-radius:12px;cursor:pointer;transition:all var(--t-fast);border-left:3px solid transparent}
.info-row:hover{background:var(--primary-50);transform:translateX(2px)}
.info-row.selected{background:var(--primary-50);border-left-color:var(--primary)}
.info-row.unread .title-line strong{font-weight:800}
.row-top{display:flex;justify-content:space-between;align-items:flex-start;gap:10px}
.title-line{display:flex;gap:7px;align-items:center;min-width:0}
.title-line strong{font-size: 17px;font-weight:650;line-height:1.45}
.dot{width:7px;height:7px;border-radius:50%;background:var(--primary);flex-shrink:0;box-shadow:0 0 0 3px var(--primary-soft)}
.state{font-size: 14px;padding:4px 10px;border-radius:999px;background:var(--surface-2);color:var(--muted);flex-shrink:0;font-weight:600}
.state.pending{background:var(--amber-soft);color:var(--amber)}
.state.registered{background:var(--primary-soft);color:var(--primary)}
.state.done{background:var(--success-soft);color:var(--success)}
.state.archived{background:var(--line-soft);color:var(--muted)}
.state.expired{background:var(--danger-soft);color:var(--danger)}
.summary{margin:7px 0;color:var(--muted);font-size: 16px;line-height:1.65;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}
.meta{display:flex;flex-wrap:wrap;gap:12px;color:var(--muted-2);font-size: 15px}
.meta .deadline{color:var(--warning)}
.meta .deadline.urgent{color:var(--danger);font-weight:700}
.more{display:block;margin:18px auto 0;background:var(--primary-soft);color:var(--primary)}
.detail-panel{padding:20px;position:sticky;top:88px}
.detail-head{display:flex;justify-content:space-between;gap:12px;margin-bottom:12px;position:relative}
.detail-head h2{font-size: 18px;line-height:1.45;margin:5px 0 6px;color:var(--ink)}
.detail-head p{margin:0;font-size: 14px;color:var(--muted);word-break:break-all}
.detail-head a{color:var(--primary)}
.close{position:absolute;top:0;right:0;font-size: 22px;color:var(--muted);cursor:pointer;line-height:1;width:36px;height:36px;display:grid;place-items:center;border-radius:10px;background:var(--surface-2);transition:all var(--t-fast)}
.close:hover{background:var(--danger-soft);color:var(--danger)}
.ai-hint{padding:9px 12px;background:var(--primary-soft);border-radius:10px;color:var(--primary);font-size: 14px;margin-bottom:12px}
.evidence-panel{display:grid;gap:6px;padding:12px;background:var(--surface-2);border-radius:12px;margin-bottom:12px;border:1px solid var(--line-soft)}
.evidence-panel .eyebrow{font-size: 13px;color:var(--muted)}
.evidence-item{display:grid;grid-template-columns:auto 1fr;gap:4px 10px;align-items:baseline;font-size: 14px}
.evidence-field{padding:2px 8px;background:#fff;color:var(--primary);border-radius:999px;font-size: 12px;white-space:nowrap;font-weight:600;border:1px solid var(--line)}
.evidence-item small{color:var(--ink-2);word-break:break-all;line-height:1.6}
.notice-actions{display:flex;gap:8px;flex-shrink:0;flex-wrap:wrap}
.notice-actions .ghost.active{background:var(--surface-2);color:var(--muted)}
.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:10px}
.form-grid label{display:grid;gap:5px;font-size: 15px;color:var(--muted)}
.form-grid label.full{grid-column:1/-1}
.form-grid input,.form-grid select,.form-grid textarea{border:1.5px solid var(--line);background:var(--surface-2);border-radius:10px;padding:9px 11px;font-size: 16px;color:var(--ink);min-height:38px;transition:all var(--t-fast);outline:none}
.form-grid input:focus,.form-grid select:focus,.form-grid textarea:focus{border-color:var(--primary-400);background:#fff;box-shadow:0 0 0 4px var(--primary-soft)}
.form-grid textarea{min-height:65px;width:100%}
.tag-area{display:flex;flex-wrap:wrap;gap:6px;align-items:center;margin-top:12px}
.tag-chip{display:inline-flex;align-items:center;gap:5px;padding:4px 10px;border-radius:999px;background:var(--primary-soft);color:var(--primary);font-size: 15px;font-weight:600}
.tag-remove{cursor:pointer;opacity:.65}
.tag-area input{width:110px;border:1.5px solid var(--line);border-radius:10px;padding:6px 9px;font-size: 16px;outline:none;transition:border-color var(--t-fast)}
.tag-area input:focus{border-color:var(--primary-400)}
.mini-chips{display:flex;flex-wrap:wrap;gap:4px;padding-top:3px}
.detail-actions{display:flex;flex-wrap:wrap;gap:7px;margin-top:14px;padding-top:14px;border-top:1px solid var(--line-soft)}
.detail-actions button{padding:8px 12px;font-size: 15px}
.content-toggle{display:flex;justify-content:space-between;padding:12px 0 0;color:var(--primary);font-size: 15px;cursor:pointer;margin-top:10px;border-top:1px solid var(--line-soft);transition:gap var(--t-fast)}
.original{margin-top:8px;padding:14px;background:var(--surface-2);border-radius:12px;font-size: 15px;line-height:1.8;color:var(--ink-2);white-space:pre-wrap;max-height:240px;overflow:auto;border:1px solid var(--line-soft)}
.detail-empty{min-height:380px;display:grid;place-items:center;align-content:center;text-align:center;color:var(--muted);gap:8px;padding:20px}
.detail-empty .big{font-size: 34px;color:var(--muted-2)}
.detail-empty strong{color:var(--ink);font-size: 18px}
.detail-empty p{font-size: 16px;line-height:1.7;margin:0}
.sources-panel{padding:20px;margin-top:15px}
.source-form{display:grid;grid-template-columns:1fr 1.6fr .7fr auto;gap:9px;margin-bottom:14px}
.source-form input{height:40px;border:1.5px solid var(--line);border-radius:10px;padding:0 11px;font-size: 15px;background:var(--surface-2);outline:none;transition:all var(--t-fast)}
.source-form input:focus{border-color:var(--primary-400);background:#fff;box-shadow:0 0 0 4px var(--primary-soft)}
.source-row{display:flex;justify-content:space-between;align-items:center;gap:14px;padding:13px 0;border-top:1px solid var(--line-soft)}
.source-main{display:grid;gap:4px;min-width:0}
.source-main strong{font-size: 16px}
.source-main small{color:var(--muted);font-size: 14px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.source-actions{display:flex;gap:8px;align-items:center;flex-shrink:0}
.overlay{position:fixed;inset:0;background:rgba(14,33,64,.48);backdrop-filter:blur(6px);display:grid;place-items:center;z-index:20;padding:20px;animation:fadeIn .2s ease}
@keyframes fadeIn{from{opacity:0}to{opacity:1}}
.modal{width:min(620px,100%);padding:24px;display:grid;gap:12px;max-height:90vh;overflow:auto;position:relative;box-shadow:var(--shadow-lg);border-radius:20px}
.modal label{display:grid;gap:6px;font-size: 15px;color:var(--muted)}
/* label 用 grid 排版时，uni-input 会被行高压缩到 0.4px（实际输入框不可见）；这里固定高度撑开 */
.modal uni-input{height:44px}
.modal uni-input .uni-input-wrapper{height:100%}
.modal input,.modal textarea{border:1.5px solid var(--line);border-radius:10px;padding:10px 12px;font-size: 16px;background:var(--surface-2);outline:none;transition:all var(--t-fast)}
.modal input:focus,.modal textarea:focus{border-color:var(--primary-400);background:#fff;box-shadow:0 0 0 4px var(--primary-soft)}
.modal textarea{min-height:160px;width:100%}
.modal-actions{display:flex;gap:8px;flex-wrap:wrap;justify-content:flex-end}
.error-line{color:var(--danger);font-size: 14px;padding:8px 12px;background:var(--danger-soft);border-radius:9px}
@media(max-width:1050px){.stats{grid-template-columns:repeat(2,1fr)}.info-layout{grid-template-columns:1fr}.detail-panel{position:static}}
@media(max-width:800px){.head-actions{width:100%}.head-actions button{flex:1}.notice-bar{align-items:flex-start}.search-row{flex-wrap:wrap}.search-row input{flex-basis:100%}.source-form{grid-template-columns:1fr}.source-row{align-items:flex-start}}
</style>
