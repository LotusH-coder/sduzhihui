<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AppShell from '../../layouts/AppShell.vue'
import { assessmentApi, downloadKnowledge, exportAssessment, uploadFile } from '../../api'
import { useUserStore } from '../../stores/user'
import type { AssessmentAuditItem, AssessmentCategoryRule, AssessmentItemRule, AssessmentOverview, AssessmentRecord, AssessmentRecordPayload, AssessmentReviewPendingItem, AssessmentReviewStats, AssessmentSectionRule, ReviewScopeView, ReviewerOption } from '../../types/api'

interface FlatItem { category: AssessmentCategoryRule; section: AssessmentSectionRule; item: AssessmentItemRule }
interface RecordFormState {
  categoryCode: string
  itemCode: string
  levelCode: string
  lecture: boolean
  roleCode: string
  awardCode: string
  teamIndex: number
  quantity: number | null
  groupKey: string
  reviewScore: number | null
  status: string
  note: string
}

function academicYearOptions() {
  const now = new Date()
  const start = now.getMonth() >= 7 ? now.getFullYear() : now.getFullYear() - 1
  return Array.from({ length: 4 }, (_, index) => `${start - index}-${start - index + 1}`)
}
const academicYears = academicYearOptions()
const academicYear = ref(academicYears[0])
const overview = ref<AssessmentOverview | null>(null)
const loading = ref(false)
const profileSaving = ref(false)
const recordOpen = ref(false)
const recordSaving = ref(false)
const editingId = ref<number | null>(null)
const recordError = ref('')
const showRules = ref(false)
/** 展开规则目录后滚动到面板位置，否则面板在页面下方、用户点完看不到变化 */
function toggleRules() {
  showRules.value = !showRules.value
  if (!showRules.value) return
  setTimeout(() => uni.pageScrollTo({ selector: '.rules-panel', duration: 360, offsetTop: -20 }), 80)
}
const exporting = ref(false)
const evidenceName = ref('')
const evidenceAttachmentId = ref<number | null>(null)
const evidenceUploading = ref(false)
const reviewOpen = ref(false)
const reviewTarget = ref<AssessmentRecord | null>(null)
const reviewSaving = ref(false)
const reviewForm = ref({ comment: '', reviewer: '' })
const reviewStudent = ref('')
const reviewEvidenceName = ref('')
const userStore = useUserStore()
const isReviewer = computed(() => userStore.isReviewer)
const pendingItems = ref<AssessmentReviewPendingItem[]>([])
const pendingLoading = ref(false)
const reviewScope = ref<ReviewScopeView | null>(null)
const reviewStats = ref<AssessmentReviewStats | null>(null)
const reviewerOptions = ref<ReviewerOption[]>([])
const collegeFilter = ref(0)
const selectedIds = ref<number[]>([])
const assignOpen = ref(false)
const assignSaving = ref(false)
const assignTarget = ref<number | null>(null)
const assignRemark = ref('')
const transferOpen = ref(false)
const transferSaving = ref(false)
const transferItem = ref<AssessmentReviewPendingItem | null>(null)
const transferTo = ref<number | null>(null)
const transferRemark = ref('')
const filteredPending = computed(() => collegeFilter.value
  ? pendingItems.value.filter(item => item.collegeId === collegeFilter.value)
  : pendingItems.value)
const selectedRecords = computed(() => pendingItems.value.filter(item => selectedIds.value.includes(item.record.id)))
const assignCandidates = computed(() => {
  const collegeIds = [...new Set(selectedRecords.value.map(item => item.collegeId).filter((id): id is number => !!id))]
  return reviewerOptions.value.filter(option => collegeIds.every(id => option.collegeIds.includes(id)))
})
const transferCandidates = computed(() => {
  const collegeId = transferItem.value?.collegeId
  return reviewerOptions.value.filter(option => !collegeId || option.collegeIds.includes(collegeId))
})
const auditOpen = ref(false)
const auditLoading = ref(false)
const auditTarget = ref<AssessmentRecord | null>(null)
const auditItems = ref<AssessmentAuditItem[]>([])

const STATUS_META: Record<string, { label: string; cls: string }> = {
  DRAFT: { label: '草稿', cls: 'draft' },
  CONFIRMED: { label: '已确认', cls: 'ok' },
  PENDING: { label: '待学院审核', cls: 'pending' },
  APPROVED: { label: '学院通过', cls: 'approved' },
  REJECTED: { label: '学院退回', cls: 'rejected' },
}
const EDITABLE = ['DRAFT', 'CONFIRMED', 'REJECTED']

const profileForm = ref({ physicalTestPassed: false, moralDeduction: 0, moralPeerReview: 0, moralTeacherReview: 0 })

function blankForm(): RecordFormState {
  return {
    categoryCode: 'PHYSICAL', itemCode: '', levelCode: '', lecture: false, roleCode: '', awardCode: '',
    teamIndex: 1, quantity: null, groupKey: '', reviewScore: null, status: 'CONFIRMED', note: '',
  }
}
const form = ref<RecordFormState>(blankForm())

const calculation = computed(() => overview.value?.calculation)
const flatItems = computed<FlatItem[]>(() => {
  const result: FlatItem[] = []
  for (const category of overview.value?.rules.categories || []) {
    for (const section of category.sections) {
      for (const item of section.items) result.push({ category, section, item })
    }
  }
  return result
})
const selected = computed(() => flatItems.value.find(entry => entry.item.code === form.value.itemCode) || null)
const itemOptions = computed(() => flatItems.value.filter(entry => entry.category.code === form.value.categoryCode))
const levelOptions = computed(() => {
  const item = selected.value?.item
  if (!item) return []
  const levels = item.levels || []
  if (form.value.lecture) return levels.filter(option => option.code === 'COLLEGE' || option.code === 'SCHOOL')
  return levels
})
const moralPreview = computed(() => {
  const deduction = numeric(profileForm.value.moralDeduction)
  const peer = numeric(profileForm.value.moralPeerReview)
  const teacher = numeric(profileForm.value.moralTeacherReview)
  const score = Math.max(0, Math.min(100, 70 - deduction + peer + teacher))
  return { score: Math.round(score * 100) / 100, grade: score >= 90 ? '优秀' : score >= 80 ? '良好' : score >= 60 ? '合格' : '不合格' }
})

function numeric(value: unknown) { const result = Number(value); return Number.isFinite(result) ? result : 0 }
function number(value?: number | null) { return value === undefined || value === null ? '—' : String(Number(value.toFixed(2))) }
function percent(score: number, cap: number) { return cap ? Math.min(100, Math.round(score / cap * 10000) / 100) : 0 }
function toast(value: unknown) { uni.showToast({ title: value instanceof Error ? value.message : String(value), icon: 'none' }) }
function label(options: { code: string; name: string }[], code?: string) {
  if (!code) return ''
  return options.find(option => option.code === code)?.name || code
}
function categoryName(code: string) { return overview.value?.rules.categories.find(item => item.code === code)?.name || code }
function sectionName(code: string) { return code === 'BASE' ? '基础' : '成果' }
function itemName(code: string) { return flatItems.value.find(entry => entry.item.code === code)?.item.name || code }
function recordDetail(record: AssessmentRecord) {
  const entry = flatItems.value.find(item => item.item.code === record.itemCode)
  if (!entry) return ''
  const parts = [label(entry.item.levels || [], record.levelCode), label(entry.item.roles || [], record.roleCode), label(entry.item.awards || [], record.awardCode)]
  if (record.lecture) parts.unshift('讲座')
  if (record.quantity !== undefined && record.quantity !== null) parts.push(`数量 ${number(record.quantity)}`)
  if (record.groupKey) parts.push(record.groupKey)
  return parts.filter(Boolean).join(' · ')
}

async function refresh() {
  loading.value = true
  try {
    const data = await assessmentApi.overview(academicYear.value)
    overview.value = data
    syncProfile(data)
  } catch (error) { toast(error) } finally { loading.value = false }
  await refreshPending()
}
/** 学院审核台：加载负责学院范围内的待审记录、统计与可分配审核员 */
async function refreshPending() {
  if (!isReviewer.value) { pendingItems.value = []; reviewScope.value = null; reviewStats.value = null; return }
  pendingLoading.value = true
  try {
    const [items, scope, stats, reviewers] = await Promise.all([
      assessmentApi.reviewPending(academicYear.value),
      assessmentApi.reviewScope(),
      assessmentApi.reviewStats(),
      assessmentApi.reviewReviewers(),
    ])
    pendingItems.value = items
    reviewScope.value = scope
    reviewStats.value = stats
    reviewerOptions.value = reviewers
    selectedIds.value = selectedIds.value.filter(id => items.some(item => item.record.id === id))
    if (collegeFilter.value && !(scope.colleges || []).some(item => item.id === collegeFilter.value)) collegeFilter.value = 0
  } catch (error) { pendingItems.value = []; toast(error) }
  finally { pendingLoading.value = false }
}
function syncProfile(data: AssessmentOverview) {
  profileForm.value = {
    physicalTestPassed: data.profile.physicalTestPassed,
    moralDeduction: numeric(data.profile.moralDeduction),
    moralPeerReview: numeric(data.profile.moralPeerReview),
    moralTeacherReview: numeric(data.profile.moralTeacherReview),
  }
}
async function saveProfile() {
  profileSaving.value = true
  try {
    await assessmentApi.saveProfile({
      academicYear: academicYear.value,
      physicalTestPassed: profileForm.value.physicalTestPassed,
      moralDeduction: numeric(profileForm.value.moralDeduction),
      moralPeerReview: numeric(profileForm.value.moralPeerReview),
      moralTeacherReview: numeric(profileForm.value.moralTeacherReview),
    })
    await refresh()
    toast('德育与体测信息已保存')
  } catch (error) { toast(error) } finally { profileSaving.value = false }
}
function openCreate() {
  editingId.value = null
  form.value = blankForm()
  evidenceName.value = ''
  evidenceAttachmentId.value = null
  recordError.value = ''
  recordOpen.value = true
}
function editRecord(record: AssessmentRecord) {
  const entry = flatItems.value.find(item => item.item.code === record.itemCode)
  editingId.value = record.id
  evidenceName.value = record.evidenceAttachmentId ? `附件 #${record.evidenceAttachmentId}` : ''
  evidenceAttachmentId.value = record.evidenceAttachmentId ?? null
  form.value = {
    categoryCode: record.categoryCode,
    itemCode: record.itemCode,
    levelCode: record.levelCode || '',
    lecture: Boolean(record.lecture),
    roleCode: record.roleCode || '',
    awardCode: record.awardCode || '',
    teamIndex: record.teamIndex || 1,
    quantity: record.quantity ?? (entry?.item.quantity ? 1 : null),
    groupKey: record.groupKey || '',
    reviewScore: record.reviewScore ?? null,
    status: record.status || 'CONFIRMED',
    note: record.note || '',
  }
  recordError.value = ''
  recordOpen.value = true
}
function onCategoryChange() {
  form.value.itemCode = ''
  resetItemFields()
}
function onItemChange() {
  resetItemFields()
  const item = selected.value?.item
  if (item) {
    form.value.teamIndex = item.teamIndex ? 1 : 1
    form.value.quantity = item.quantity ? 1 : null
  }
}
function resetItemFields() {
  if (form.value.lecture && !selected.value?.item.lectureAllowed) form.value.lecture = false
  form.value.levelCode = ''
  form.value.roleCode = ''
  form.value.awardCode = ''
  form.value.reviewScore = null
  form.value.groupKey = ''
  form.value.note = ''
}
async function submitRecord() {
  recordError.value = ''
  const entry = selected.value
  if (!entry) { recordError.value = '请选择计分项目'; return }
  const item = entry.item
  if ((item.levels || []).length && !form.value.levelCode) { recordError.value = '请选择项目级别'; return }
  if ((item.roles || []).length && !form.value.roleCode) { recordError.value = '请选择身份或位次'; return }
  if ((item.awards || []).length && !form.value.awardCode) { recordError.value = '请选择奖项'; return }
  if (item.teamIndex && (form.value.teamIndex < 1 || form.value.teamIndex > item.maxTeamIndex)) {
    recordError.value = `团队序号应在1到${item.maxTeamIndex}之间`; return
  }
  if (item.quantity && (!form.value.quantity || form.value.quantity <= 0)) { recordError.value = `请填写${item.quantityLabel || '数量'}`; return }
  const reviewScore = form.value.reviewScore === null || form.value.reviewScore === undefined || String(form.value.reviewScore) === ''
    ? null : numeric(form.value.reviewScore)
  if (reviewScore !== null && (reviewScore < 0 || reviewScore > item.cap)) {
    recordError.value = `认定分应在0到${number(item.cap)}之间`; return
  }
  if (item.manualScore && reviewScore === null) { recordError.value = '该项目需填写学院认定分'; return }
  const payload: AssessmentRecordPayload = {
    academicYear: academicYear.value,
    categoryCode: form.value.categoryCode,
    sectionCode: entry.section.code,
    itemCode: item.code,
    levelCode: form.value.levelCode || undefined,
    lecture: item.lectureAllowed ? form.value.lecture : false,
    roleCode: form.value.roleCode || undefined,
    awardCode: form.value.awardCode || undefined,
    teamIndex: item.teamIndex ? form.value.teamIndex : 1,
    quantity: item.quantity ? numeric(form.value.quantity) : undefined,
    groupKey: item.groupKey ? form.value.groupKey.trim() || undefined : undefined,
    reviewScore: reviewScore ?? undefined,
    status: form.value.status,
    evidenceAttachmentId: evidenceAttachmentId.value ?? undefined,
    note: form.value.note.trim() || undefined,
  }
  recordSaving.value = true
  try {
    const saved = editingId.value
      ? await assessmentApi.updateRecord(editingId.value, payload)
      : await assessmentApi.createRecord(payload)
    await refresh()
    recordOpen.value = false
    toast(`已保存，系统计分 ${number(saved.score)} 分`)
  } catch (error) { recordError.value = error instanceof Error ? error.message : '保存失败' } finally { recordSaving.value = false }
}
function removeRecord(record: AssessmentRecord) {
  uni.showModal({
    title: '删除综测记录',
    content: `确定删除“${itemName(record.itemCode)}”这条记录吗？`,
    success: async result => {
      if (!result.confirm) return
      try {
        await assessmentApi.removeRecord(record.id)
        await refresh()
        toast('记录已删除')
      } catch (error) { toast(error) }
    },
  })
}

function statusMeta(record: AssessmentRecord) {
  return STATUS_META[record.status || 'CONFIRMED'] || { label: record.status || '未知', cls: 'draft' }
}
function canEdit(record: AssessmentRecord) { return !record.status || EDITABLE.includes(record.status) }
function canReview(record: AssessmentRecord) { return record.status === 'PENDING' }

function pickDocument(): Promise<{ path: string; name: string }> {
  return new Promise((resolve, reject) => uni.chooseFile({ count: 1, extension: ['pdf', 'jpg', 'jpeg', 'png', 'doc', 'docx', 'txt', 'md'], success: (r) => {
    const files = Array.isArray(r.tempFiles) ? r.tempFiles : [r.tempFiles]
    const file = files[0] as { path: string; name?: string }
    resolve({ path: file.path, name: file.name || file.path.split('/').pop() || '证明材料' })
  }, fail: reject }))
}

async function chooseEvidence() {
  let file: { path: string; name: string }
  try { file = await pickDocument() } catch { return }
  evidenceUploading.value = true
  try {
    const saved = await uploadFile(file.path, 'ASSESSMENT', editingId.value ?? 0)
    evidenceAttachmentId.value = saved.id
    evidenceName.value = saved.originalName || file.name
    toast('证明材料已上传')
  } catch (error) { toast(error) } finally { evidenceUploading.value = false }
}
function clearEvidence() { evidenceAttachmentId.value = null; evidenceName.value = '' }
function viewEvidence(record: AssessmentRecord) {
  if (!record.evidenceAttachmentId) return
  // 用户反馈预览不稳定：改为直接下载材料（带正确中文文件名），避免预览失败
  downloadKnowledge(record.evidenceAttachmentId).then(() => toast('已开始下载材料')).catch(toast)
}

function submitOne(record: AssessmentRecord) {
  uni.showModal({
    title: '提交学院审核',
    content: `提交后该记录会被锁定，需学院退回才能修改。确定提交“${itemName(record.itemCode)}”？`,
    success: async result => {
      if (!result.confirm) return
      try { await assessmentApi.submitRecord(record.id); await refresh(); toast('已提交学院审核') } catch (error) { toast(error) }
    },
  })
}
function submitAllRecords() {
  const pending = (overview.value?.records || []).filter(canEdit).length
  if (!pending) { toast('当前没有可提交的记录'); return }
  uni.showModal({
    title: '批量提交审核',
    content: `将提交 ${academicYear.value} 学年共 ${pending} 条记录，提交后需学院退回才能修改。`,
    success: async result => {
      if (!result.confirm) return
      try {
        const res = await assessmentApi.submitAll(academicYear.value)
        await refresh()
        toast(`已提交 ${res.submitted} 条记录`)
      } catch (error) { toast(error) }
    },
  })
}
function openReview(record: AssessmentRecord, studentLabel = '', evidenceName = '') {
  reviewTarget.value = record
  reviewForm.value = { comment: '', reviewer: '' }
  reviewStudent.value = studentLabel
  reviewEvidenceName.value = evidenceName
  reviewOpen.value = true
}
function pendingLabel(item: AssessmentReviewPendingItem) {
  if (!item.studentName && !item.studentNo) return ''
  return item.studentName ? `${item.studentName}（${item.studentNo || '—'}）` : `学号 ${item.studentNo}`
}
function assigneeLabel(item: AssessmentReviewPendingItem) {
  return item.assigneeName || '未分配'
}
function toggleSelect(id: number) {
  selectedIds.value = selectedIds.value.includes(id)
    ? selectedIds.value.filter(item => item !== id)
    : [...selectedIds.value, id]
}
function allSelected() {
  return filteredPending.value.length > 0 && filteredPending.value.every(item => selectedIds.value.includes(item.record.id))
}
function toggleAll() {
  const ids = filteredPending.value.map(item => item.record.id)
  selectedIds.value = allSelected() ? selectedIds.value.filter(id => !ids.includes(id)) : [...new Set([...selectedIds.value, ...ids])]
}
function openAssign() {
  if (!selectedIds.value.length) { toast('请先勾选要分配的待审记录'); return }
  assignTarget.value = assignCandidates.value[0]?.id ?? null
  assignRemark.value = ''
  assignOpen.value = true
}
async function submitAssign() {
  if (!assignTarget.value) { toast('请选择处理人'); return }
  assignSaving.value = true
  try {
    const result = await assessmentApi.assign(selectedIds.value, assignTarget.value, assignRemark.value.trim() || undefined)
    assignOpen.value = false
    selectedIds.value = []
    await refresh()
    toast(`已分配给 ${result.assigneeName || '处理人'}，共 ${result.assigned} 条`)
  } catch (error) { toast(error) } finally { assignSaving.value = false }
}
function openTransfer(item: AssessmentReviewPendingItem) {
  transferItem.value = item
  transferTo.value = transferCandidates.value.find(option => option.id !== item.record.assigneeId)?.id ?? null
  transferRemark.value = ''
  transferOpen.value = true
}
async function submitTransfer() {
  if (!transferItem.value) return
  if (!transferTo.value) { toast('请选择接收审核员'); return }
  transferSaving.value = true
  try {
    await assessmentApi.transfer(transferItem.value.record.id, transferTo.value, transferRemark.value.trim() || undefined)
    transferOpen.value = false
    await refresh()
    toast('已转交，接收人可在自己的待审列表中看到')
  } catch (error) { toast(error) } finally { transferSaving.value = false }
}
async function confirmReview(decision: 'APPROVED' | 'REJECTED') {
  if (!reviewTarget.value) return
  if (decision === 'REJECTED' && !reviewForm.value.comment.trim()) { toast('退回时请填写审核意见'); return }
  reviewSaving.value = true
  try {
    await assessmentApi.reviewRecord(reviewTarget.value.id, {
      decision,
      comment: reviewForm.value.comment.trim() || undefined,
      reviewer: reviewForm.value.reviewer.trim() || undefined,
    })
    reviewOpen.value = false
    await refresh()
    toast(decision === 'APPROVED' ? '已审核通过，计入该学生综测汇总' : '已退回，学生可修改后重新提交')
  } catch (error) { toast(error) } finally { reviewSaving.value = false }
}
async function openAudit(record: AssessmentRecord) {
  auditTarget.value = record
  auditOpen.value = true
  auditLoading.value = true
  auditItems.value = []
  try { auditItems.value = await assessmentApi.auditHistory(record.id) }
  catch (error) { toast(error) }
  finally { auditLoading.value = false }
}
function statusText(status: string) {
  return STATUS_META[status]?.label || status || '—'
}
async function doExport() {
  exporting.value = true
  try { await exportAssessment(academicYear.value); toast('已开始导出 Excel') } catch (error) { toast(error) } finally { exporting.value = false }
}

onMounted(refresh)
</script>

<template>
<AppShell active="assessment" title="综合评价与综测" subtitle="按学院正式办法记录四类素养、德育与成果材料，规则版本可追溯，认定分由你填写。" >
  <template #actions>
    <view class="head-actions">
      <button class="ghost head-button" :disabled="exporting" @click="doExport">{{ exporting ? '导出中…' : '导出 Excel' }}</button>
      <button v-if="!isReviewer" class="primary head-button" @click="openCreate">＋ 录入综测记录</button>
    </view>
  </template>

  <view class="card hero">
    <view class="hero-main">
      <text class="eyebrow">综合评价总分</text>
      <view class="score-line"><strong>{{ number(calculation?.comprehensiveScore) }}</strong><text>/ 100</text></view>
      <view class="hero-meta">
        <text>学业水平 ×90%：{{ overview?.academicScore === undefined || overview?.academicScore === null ? '待录入' : number(overview.academicScore) }}</text>
        <text>素质能力 ×10%：{{ number(calculation?.abilityScore) }}</text>
      </view>
      <p>{{ overview?.note || '正在读取规则与记录…' }}</p>
    </view>
    <view class="hero-side">
      <label class="year-select">学年
        <select v-model="academicYear" @change="refresh">
          <option v-for="year in academicYears" :key="year" :value="year">{{ year }}</option>
        </select>
      </label>
      <text class="small-label">规则版本</text>
      <strong class="version">{{ overview?.rules.ruleVersion || '—' }}</strong>
      <small>{{ overview?.rules.sourceDocument || '尚未读取规则文件' }}</small>
      <small v-if="overview?.rules.ruleAcademicYear !== academicYear" class="fallback">该学年未单独发布规则，当前展示 {{ overview?.rules.ruleAcademicYear }} 版本</small>
      <button class="ghost rules-button" @click="toggleRules">{{ showRules ? '收起规则目录' : '查看规则目录' }}</button>
    </view>
  </view>

  <!-- 学院审核台：仅学院审核账号可见，按负责学院展示待审记录 -->
  <view v-if="isReviewer" class="card review-desk">
    <view class="panel-head">
      <view><h3>学院审核台</h3><p>{{ academicYear }} 学年 · {{ reviewScope?.message || '正在读取负责学院…' }}</p></view>
      <view class="scope-chips">
        <text v-for="college in reviewScope?.colleges || []" :key="college.id" class="scope-chip">{{ college.collegeName }}</text>
        <text v-if="reviewScope && !reviewScope.assigned" class="scope-chip warn">未分配学院</text>
      </view>
    </view>
    <view class="stats-row">
      <view class="stat"><strong>{{ reviewStats?.pending ?? pendingItems.length }}</strong><small>待审</small></view>
      <view class="stat"><strong>{{ reviewStats?.assigned ?? 0 }}</strong><small>已分配</small></view>
      <view class="stat"><strong>{{ reviewStats?.unassigned ?? 0 }}</strong><small>未分配</small></view>
      <view class="stat"><strong>{{ reviewStats?.reviewerCount ?? 0 }}</strong><small>协作审核员</small></view>
      <view class="stat-toolbar">
        <label class="filter">学院
          <select v-model.number="collegeFilter">
            <option :value="0">全部负责学院</option>
            <option v-for="college in reviewScope?.colleges || []" :key="college.id" :value="college.id">{{ college.collegeName }}</option>
          </select>
        </label>
        <button class="ghost assign-button" :disabled="!selectedIds.length" @click="openAssign">批量分配{{ selectedIds.length ? `（${selectedIds.length}）` : '' }}</button>
      </view>
    </view>
    <view v-if="pendingLoading" class="empty"><p>正在加载待审记录…</p></view>
    <view v-else-if="!reviewScope?.assigned" class="empty"><strong>尚未分配负责学院</strong><p>请联系管理员在「学院管理」中为你的审核账号分配学院，待审列表将按学院显示。</p></view>
    <view v-else-if="!filteredPending.length" class="empty"><strong>暂无待审核记录</strong><p>{{ collegeFilter ? '该学院当前没有待审核记录。' : '学生提交后会出现在这里。' }}</p></view>
    <view v-else class="pending-list">
      <view class="pending-select-bar">
        <label class="select-all"><input type="checkbox" :checked="allSelected()" @change="toggleAll" /> 全选当前列表</label>
        <text>已选 {{ selectedIds.length }} 条</text>
      </view>
      <view v-for="item in filteredPending" :key="item.record.id" class="pending-row">
        <input class="row-check" type="checkbox" :checked="selectedIds.includes(item.record.id)" @change="toggleSelect(item.record.id)" />
        <view class="pending-main">
          <view class="pending-student"><text class="pending-name">{{ item.studentName || '学生' }}</text><small>{{ item.studentNo }}</small></view>
          <strong>{{ itemName(item.record.itemCode) }}</strong>
          <small>{{ recordDetail(item.record) || '—' }}</small>
          <view class="pending-tags">
            <text class="pending-tag">{{ item.collegeName || '学院待补充' }}</text>
            <text class="pending-tag" :class="{ muted: !item.assigneeId }">处理人：{{ assigneeLabel(item) }}</text>
          </view>
        </view>
        <text data-label="分值" class="record-score">{{ number(item.record.score) }} 分</text>
        <text data-label="提交时间" class="pending-time">{{ item.record.submittedAt ? item.record.submittedAt.replace('T', ' ').slice(0, 16) : '—' }}</text>
        <view class="row-actions">
          <button v-if="item.record.evidenceAttachmentId" class="text-button" @click="viewEvidence(item.record)">下载材料</button>
          <button class="text-button" @click="openAudit(item.record)">历史</button>
          <button class="text-button" @click="openTransfer(item)">转交</button>
          <button class="text-button review" @click="openReview(item.record, pendingLabel(item), item.evidenceName || '')">审核</button>
        </view>
      </view>
    </view>
  </view>

  <view class="category-grid">
    <view v-for="item in calculation?.categories" :key="item.code" class="card category-card" :class="`cat-${item.code.toLowerCase()}`">
      <view class="cat-head"><view><text class="small-label">{{ item.name }}</text><strong>{{ number(item.score) }}<small> / {{ number(item.cap) }}</small></strong></view><text class="cat-tag">{{ percent(item.score, item.cap) }}%</text></view>
      <view class="progress-track"><view class="progress-fill" :style="{ width: `${percent(item.score, item.cap)}%` }"></view></view>
      <view class="cat-split"><text>基础 {{ number(item.baseScore) }} / {{ number(item.baseCap) }}</text><text>成果 {{ number(item.achievementScore) }} / {{ number(item.achievementCap) }}</text></view>
    </view>
  </view>

  <view class="grid two-panel">
    <view class="card moral-panel">
      <view class="panel-head"><view><h3>德育与体测</h3><p>德育=记实70分-扣分+同学互评（≤10）+教师评议（≤20）；体测不达标时身心基础分归零。</p></view><text class="small-tag">{{ calculation?.moral.grade || '未评' }}</text></view>
      <view class="moral-score"><strong>{{ number(calculation?.moral.score) }}</strong><text>/ 100</text><small>当前保存口径</small></view>
      <view class="moral-grid">
        <label>德育扣分<input v-model.number="profileForm.moralDeduction" type="number" min="0" max="70" step="0.01" /></label>
        <label>同学互评<input v-model.number="profileForm.moralPeerReview" type="number" min="0" max="10" step="0.01" /></label>
        <label>教师评议<input v-model.number="profileForm.moralTeacherReview" type="number" min="0" max="20" step="0.01" /></label>
      </view>
      <view class="flag-row">
        <button class="flag" :class="{ active: profileForm.physicalTestPassed }" @click="profileForm.physicalTestPassed = !profileForm.physicalTestPassed">{{ profileForm.physicalTestPassed ? '✓' : '○' }} 体测达标</button>
        <text class="preview">预览：{{ moralPreview.score }} 分 · {{ moralPreview.grade }}</text>
      </view>
      <view class="panel-actions"><button class="primary" :disabled="profileSaving" @click="saveProfile">{{ profileSaving ? '保存中…' : '保存德育与体测' }}</button></view>
    </view>

    <view class="card rule-summary">
      <view class="panel-head"><view><h3>计分口径</h3><p>规则值集中在版本化规则库；讲座类与成果认定口径单独标注来源。</p></view></view>
      <view class="rule-row"><text>身心素养</text><strong>基础≤9 + 成果≤6 = 15</strong></view>
      <view class="rule-row"><text>文艺素养</text><strong>基础≤9 + 成果≤6 = 15</strong></view>
      <view class="rule-row"><text>劳动素养</text><strong>基础≤15 + 成果≤10 = 25</strong></view>
      <view class="rule-row"><text>创新素养</text><strong>基础≤5 + 突破≤40 = 45</strong></view>
      <view class="rule-note">{{ overview?.rules.moral.gradeNote }}</view>
      <view class="rule-note">{{ overview?.rules.comprehensive.note }}</view>
    </view>
  </view>

  <view v-if="showRules" class="card rules-panel">
    <view class="panel-head"><view><h3>规则目录</h3><p>来源：{{ overview?.rules.sourceDocument }} · 版本 {{ overview?.rules.ruleVersion }}</p></view><text class="small-tag">{{ overview?.rules.confirmed ? '已确认版本' : '待确认版本' }}</text></view>
    <view v-for="category in overview?.rules.categories" :key="category.code" class="rule-category">
      <view class="rule-category-head"><strong>{{ category.name }}</strong><text>上限 {{ number(category.cap) }} 分</text></view>
      <view v-for="section in category.sections" :key="section.code" class="rule-section">
        <view class="rule-section-title"><text>{{ section.name }}</text><small>上限 {{ number(section.cap) }} 分</small></view>
        <p class="rule-section-note">{{ section.note }}</p>
        <view v-for="item in section.items" :key="item.code" class="rule-item">
          <view><strong>{{ item.name }}</strong><small>{{ item.description }}</small></view>
          <text class="rule-cap">≤ {{ number(item.cap) }} 分</text>
          <p v-if="item.note">{{ item.note }}</p>
        </view>
      </view>
    </view>
  </view>

  <view class="card records-panel">
    <view class="panel-head">
      <view><h3>综测记录</h3><p>草稿不计入汇总；已确认与学院通过的记录按类别封顶计算。提交后记录锁定，需学院退回才能修改。</p></view>
      <view class="panel-actions-inline">
        <button class="ghost" @click="submitAllRecords">批量提交审核</button>
        <button class="ghost" @click="openCreate">新增记录</button>
      </view>
    </view>
    <view v-if="!overview?.records.length && !loading" class="empty"><strong>还没有综测记录</strong><p>点击“录入综测记录”，按活动、获奖或任职逐条添加。</p></view>
    <view v-else class="record-table">
      <view class="record-head"><text>项目</text><text>级别 / 身份</text><text>分值</text><text>状态</text><text>操作</text></view>
      <view v-for="record in overview?.records" :key="record.id" class="record-row">
        <view class="record-main">
          <view class="record-title"><text class="record-cat">{{ categoryName(record.categoryCode) }}</text><small>{{ sectionName(record.sectionCode) }}</small></view>
          <strong>{{ itemName(record.itemCode) }}</strong>
          <small v-if="record.groupKey">{{ record.groupKey }}</small>
          <small v-if="record.note" class="record-note">{{ record.note }}</small>
        </view>
        <text data-label="级别 / 身份" class="record-detail">{{ recordDetail(record) || '—' }}</text>
        <text data-label="分值" class="record-score">{{ number(record.score) }} 分</text>
        <view class="record-status">
          <text :class="statusMeta(record).cls">{{ statusMeta(record).label }}</text>
          <small v-if="record.reviewScore !== undefined && record.reviewScore !== null">认定 {{ number(record.reviewScore) }}</small>
          <small v-if="record.reviewComment" class="review-comment">意见：{{ record.reviewComment }}</small>
        </view>
        <view class="row-actions">
          <button v-if="canEdit(record)" class="text-button" @click="editRecord(record)">编辑</button>
          <button v-if="canEdit(record)" class="text-button" @click="submitOne(record)">提交</button>
          <button v-if="isReviewer && canReview(record)" class="text-button review" @click="openReview(record)">审核</button>
          <button v-if="record.evidenceAttachmentId" class="text-button" @click="viewEvidence(record)">下载材料</button>
          <button v-if="record.status !== 'DRAFT'" class="text-button" @click="openAudit(record)">历史</button>
          <button v-if="canEdit(record)" class="text-button delete" @click="removeRecord(record)">删除</button>
        </view>
      </view>
    </view>
  </view>

  <view v-if="recordOpen" class="overlay" @click.self="recordOpen = false">
    <view class="modal card">
      <view class="panel-head"><view><h3>{{ editingId ? '编辑综测记录' : '录入综测记录' }}</h3><p>选择模板后由后端按规则计分；学院认定分可覆盖有争议或需审议的项目。</p></view><text class="close" @click="recordOpen = false">×</text></view>
      <view class="form-grid">
        <label>素养类别
          <select v-model="form.categoryCode" @change="onCategoryChange"><option v-for="category in overview?.rules.categories" :key="category.code" :value="category.code">{{ category.name }}</option></select>
        </label>
        <label>计分项目
          <select v-model="form.itemCode" @change="onItemChange"><option value="" disabled>请选择项目</option><option v-for="entry in itemOptions" :key="entry.item.code" :value="entry.item.code">{{ entry.section.name }} · {{ entry.item.name }}</option></select>
        </label>
        <label v-if="levelOptions.length">级别
          <select v-model="form.levelCode"><option value="" disabled>请选择</option><option v-for="option in levelOptions" :key="option.code" :value="option.code">{{ option.name }}</option></select>
        </label>
        <label v-if="selected?.item.roles?.length">身份 / 位次
          <select v-model="form.roleCode"><option value="" disabled>请选择</option><option v-for="option in selected.item.roles" :key="option.code" :value="option.code">{{ option.name }}</option></select>
        </label>
        <label v-if="selected?.item.awards?.length">奖项 / 结果
          <select v-model="form.awardCode"><option value="" disabled>请选择</option><option v-for="option in selected.item.awards" :key="option.code" :value="option.code">{{ option.name }}</option></select>
        </label>
        <label v-if="selected?.item.teamIndex">{{ selected.item.teamLabel || '团队序号' }}<input v-model.number="form.teamIndex" type="number" min="1" :max="selected.item.maxTeamIndex" /></label>
        <label v-if="selected?.item.quantity">{{ selected.item.quantityLabel || '数量' }}<input v-model.number="form.quantity" type="number" min="0.01" step="0.5" /></label>
        <label v-if="selected?.item.groupKey" class="full">{{ selected.item.groupLabel || '项目/赛事名称' }}<input v-model="form.groupKey" placeholder="同一项目只取最高奖，可留空" /></label>
        <label v-if="selected?.item.manualScore || selected?.item.reviewOverride" class="full">学院认定分{{ selected?.item.manualScore ? '（必填）' : '（可选，覆盖表内分值）' }}
          <input v-model.number="form.reviewScore" type="number" min="0" :max="selected?.item.cap" step="0.01" :placeholder="`0 - ${number(selected?.item.cap)}`" />
        </label>
        <label class="full">备注<textarea v-model="form.note" rows="2" placeholder="可填写活动名称、证明材料编号等，便于复核" /></label>
        <label class="full">证明材料
          <view class="evidence-row">
            <button class="ghost" :disabled="evidenceUploading" @click="chooseEvidence">{{ evidenceUploading ? '上传中…' : evidenceName ? '重新上传' : '上传证明材料' }}</button>
            <text v-if="evidenceName" class="evidence-name">{{ evidenceName }}</text>
            <button v-if="evidenceAttachmentId" class="text-button delete" @click="clearEvidence">移除</button>
          </view>
        </label>
      </view>
      <view v-if="selected" class="item-hint">
        <strong>{{ selected.item.name }}</strong>
        <p>{{ selected.item.description }}</p>
        <p v-if="selected.item.note" class="item-note">{{ selected.item.note }}</p>
      </view>
      <view class="flag-row">
        <button class="flag" :class="{ active: form.lecture }" :disabled="!selected?.item.lectureAllowed" @click="form.lecture = !form.lecture">{{ form.lecture ? '✓' : '○' }} 讲座类（院级0.5 / 校级1）</button>
        <button class="flag" :class="{ active: form.status === 'DRAFT' }" @click="form.status = form.status === 'DRAFT' ? 'CONFIRMED' : 'DRAFT'">{{ form.status === 'DRAFT' ? '✓' : '○' }} 保存为草稿（不计入汇总）</button>
      </view>
      <view v-if="recordError" class="error-line">{{ recordError }}</view>
      <view class="modal-actions"><button class="ghost" @click="recordOpen = false">取消</button><button class="primary" :disabled="recordSaving" @click="submitRecord">{{ recordSaving ? '保存中…' : '保存并计分' }}</button></view>
    </view>
  </view>

  <view v-if="reviewOpen" class="overlay" @click.self="reviewOpen = false">
    <view class="modal card review-modal">
      <view class="panel-head">
        <view>
          <h3>学院审核</h3>
          <p>{{ reviewTarget ? itemName(reviewTarget.itemCode) : '' }} · {{ reviewTarget ? number(reviewTarget.score) : '' }} 分</p>
        </view>
        <text class="close" @click="reviewOpen = false">×</text>
      </view>
      <view class="review-summary" v-if="reviewTarget">
        <view class="review-line"><text>学生</text><strong>{{ reviewStudent || '—' }}</strong></view>
        <view class="review-line"><text>申报内容</text><strong>{{ recordDetail(reviewTarget) || '—' }}</strong></view>
        <view class="review-line"><text>提交时间</text><strong>{{ reviewTarget.submittedAt ? reviewTarget.submittedAt.replace('T', ' ').slice(0, 16) : '—' }}</strong></view>
        <view class="review-line"><text>证明材料</text>
          <view v-if="reviewTarget.evidenceAttachmentId" class="evidence-view">
            <text class="evidence-name">{{ reviewEvidenceName || `附件 #${reviewTarget.evidenceAttachmentId}` }}</text>
            <button class="text-button" @click="viewEvidence(reviewTarget)">下载材料</button>
          </view>
          <strong v-else>未上传</strong>
        </view>
      </view>
      <view class="form-grid">
        <label class="full">审核人（可选，默认取当前审核账号）<input v-model="reviewForm.reviewer" placeholder="例如：计算机学院学工办" /></label>
        <label class="full">审核意见（退回时必填）<textarea v-model="reviewForm.comment" rows="3" placeholder="填写认定依据或不通过原因，便于学生修改后重新提交" /></label>
      </view>
      <view class="review-note">审核通过后该记录计入该学生的综测汇总；退回后学生可修改并重新提交。仅学院审核账号可执行审核操作。</view>
      <view class="modal-actions">
        <button class="ghost" :disabled="reviewSaving" @click="confirmReview('REJECTED')">退回修改</button>
        <button class="primary" :disabled="reviewSaving" @click="confirmReview('APPROVED')">{{ reviewSaving ? '处理中…' : '审核通过' }}</button>
      </view>
    </view>
  </view>

  <view v-if="auditOpen" class="overlay" @click.self="auditOpen = false">
    <view class="modal card audit-modal">
      <view class="panel-head">
        <view>
          <h3>审核历史</h3>
          <p>{{ auditTarget ? itemName(auditTarget.itemCode) : '' }} · 按时间顺序展示提交与审核记录</p>
        </view>
        <text class="close" @click="auditOpen = false">×</text>
      </view>
      <view v-if="auditLoading" class="empty"><p>正在加载历史…</p></view>
      <view v-else-if="!auditItems.length" class="empty"><strong>暂无审核记录</strong><p>提交或审核后会在这里留下记录。</p></view>
      <view v-else class="audit-list">
        <view v-for="log in auditItems" :key="log.id" class="audit-row">
          <view class="audit-head">
            <strong>{{ statusText(log.fromStatus) }} → {{ statusText(log.toStatus) }}</strong>
            <small>{{ log.createdAt ? log.createdAt.replace('T', ' ').slice(0, 16) : '—' }}</small>
          </view>
          <view class="audit-meta">操作人：{{ log.operatorName || '—' }}</view>
          <p v-if="log.comment" class="audit-comment">意见：{{ log.comment }}</p>
        </view>
      </view>
      <view class="modal-actions"><button class="ghost" @click="auditOpen = false">关闭</button></view>
    </view>
  </view>
  <view v-if="transferOpen" class="overlay" @click.self="transferOpen = false">
    <view class="modal card assign-modal">
      <view class="panel-head">
        <view><h3>转交待审记录</h3><p>{{ transferItem ? pendingLabel(transferItem) : '' }} · {{ transferItem?.collegeName || '学院待补充' }}</p></view>
        <text class="close" @click="transferOpen = false">×</text>
      </view>
      <view class="review-summary">
        <view class="review-line"><text>申报内容</text><strong>{{ transferItem ? itemName(transferItem.record.itemCode) : '—' }}</strong></view>
        <view class="review-line"><text>当前处理人</text><strong>{{ transferItem ? assigneeLabel(transferItem) : '—' }}</strong></view>
      </view>
      <view class="form-grid">
        <label class="full">接收审核员
          <select v-model.number="transferTo">
            <option :value="null" disabled>请选择</option>
            <option v-for="option in transferCandidates" :key="option.id" :value="option.id" :disabled="option.id === transferItem?.record.assigneeId">{{ option.displayName }}{{ option.studentNo ? `（${option.studentNo}）` : '' }}</option>
          </select>
        </label>
        <label class="full">转交说明（可选）<textarea v-model="transferRemark" rows="3" placeholder="说明转交原因或需要协助的事项" /></label>
      </view>
      <view v-if="!transferCandidates.length" class="error-line">当前没有同学院的其他审核员可接收，请先联系管理员分配负责学院。</view>
      <view class="review-note">转交只改变任务处理人标记，不改变审核权限；接收人仍需负责该学生所在学院。</view>
      <view class="modal-actions">
        <button class="ghost" @click="transferOpen = false">取消</button>
        <button class="primary" :disabled="transferSaving || !transferCandidates.length" @click="submitTransfer">{{ transferSaving ? '转交中…' : '确认转交' }}</button>
      </view>
    </view>
  </view>

  <view v-if="assignOpen" class="overlay" @click.self="assignOpen = false">
    <view class="modal card assign-modal">
      <view class="panel-head">
        <view><h3>批量分配待审记录</h3><p>已选择 {{ selectedRecords.length }} 条 · 处理人必须负责这些学生所在学院</p></view>
        <text class="close" @click="assignOpen = false">×</text>
      </view>
      <view class="review-summary">
        <view class="review-line"><text>涉及学院</text><strong>{{ [...new Set(selectedRecords.map(item => item.collegeName || '学院待补充'))].join('、') || '—' }}</strong></view>
        <view class="review-line"><text>记录编号</text><strong>{{ selectedIds.join('、') }}</strong></view>
      </view>
      <view class="form-grid">
        <label class="full">处理人
          <select v-model.number="assignTarget">
            <option :value="null" disabled>请选择</option>
            <option v-for="option in assignCandidates" :key="option.id" :value="option.id">{{ option.displayName }}{{ option.studentNo ? `（${option.studentNo}）` : '' }}</option>
          </select>
        </label>
        <label class="full">分配说明（可选）<textarea v-model="assignRemark" rows="3" placeholder="例如：按年级分组审核" /></label>
      </view>
      <view v-if="!assignCandidates.length" class="error-line">没有审核员同时负责所选记录的全部学院，请调整勾选或先由管理员分配学院。</view>
      <view class="review-note">批量分配会覆盖这些记录原有的处理人，并在分配日志中留痕；审核权限仍由负责学院决定。</view>
      <view class="modal-actions">
        <button class="ghost" @click="assignOpen = false">取消</button>
        <button class="primary" :disabled="assignSaving || !assignCandidates.length || !assignTarget" @click="submitAssign">{{ assignSaving ? '分配中…' : '确认分配' }}</button>
      </view>
    </view>
  </view>
</AppShell>
</template>

<style scoped lang="scss">
button{font-size: 14px;font-weight:650;padding:10px 15px;border-radius:11px;cursor:pointer;transition:all var(--t-fast);border:1px solid transparent}button.primary{background:var(--primary);color:#fff;box-shadow:var(--shadow-primary)}button.primary:hover{background:var(--primary-600);transform:translateY(-1px)}button.ghost{background:var(--primary-soft);color:var(--primary)}button.ghost:hover{background:var(--primary);color:#fff}button:disabled{opacity:.55;cursor:not-allowed}.head-button{white-space:nowrap}
.hero{padding:24px;display:grid;grid-template-columns:minmax(0,1fr) 300px;gap:28px;align-items:center;border-top:3px solid var(--primary)}.score-line{display:flex;align-items:baseline;gap:7px;margin:6px 0 10px}.score-line strong{font-size: 46px;line-height:1.05;color:var(--primary)}.score-line text{font-size: 17px;color:var(--muted)}.hero-meta{display:flex;flex-wrap:wrap;gap:8px 18px;color:var(--ink-2);font-size: 13px}.hero-main p{margin:10px 0 0;color:var(--muted);font-size: 13px;line-height:1.7}.hero-side{padding:17px;background:linear-gradient(145deg,var(--primary-soft),var(--primary-50));border-radius:16px;display:grid;gap:5px}.small-label{font-size: 12px;color:var(--muted);letter-spacing:.04em}.hero-side .version{font-size: 16px;color:var(--ink)}.hero-side small{font-size: 11px;color:var(--muted);line-height:1.5}.hero-side .fallback{color:var(--warning)}.year-select{display:flex;align-items:center;justify-content:space-between;gap:8px;font-size: 12px;color:var(--muted);margin-bottom:8px}.year-select select{height:34px;border:1.5px solid var(--line);border-radius:9px;background:var(--surface);color:var(--ink);font-size: 13px;padding:0 8px;outline:none;transition:all var(--t-fast)}.year-select select:focus{border-color:var(--primary-400);box-shadow:0 0 0 4px var(--primary-soft)}.rules-button{margin-top:7px;padding:7px 10px;font-size: 12px}
.category-grid{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:14px;margin-top:15px}.category-card{padding:17px;border-top:3px solid var(--primary);transition:all var(--t-fast)}.category-card:hover{box-shadow:var(--shadow-md);transform:translateY(-2px)}.category-card.cat-art{border-top-color:var(--purple)}.category-card.cat-labor{border-top-color:var(--success)}.category-card.cat-innovation{border-top-color:var(--warning)}.cat-head{display:flex;justify-content:space-between;align-items:flex-start;gap:8px}.cat-head>view{display:grid;gap:4px}.cat-head strong{font-size: 23px;color:var(--ink)}.cat-head strong small{font-size: 13px;color:var(--muted);font-weight:500}.cat-tag{padding:3px 7px;background:var(--surface-2);border-radius:var(--r-pill);color:var(--muted);font-size: 11px}.progress-track{height:7px;margin:11px 0 8px;background:var(--line-soft);border-radius:var(--r-pill);overflow:hidden}.progress-fill{height:100%;background:linear-gradient(90deg,var(--primary),var(--primary-400));border-radius:var(--r-pill);transition:width .25s}.cat-art .progress-fill{background:linear-gradient(90deg,var(--purple),rgba(123,82,217,.5))}.cat-labor .progress-fill{background:linear-gradient(90deg,var(--success),rgba(21,163,106,.5))}.cat-innovation .progress-fill{background:linear-gradient(90deg,var(--warning),rgba(217,139,16,.5))}.cat-split{display:flex;justify-content:space-between;gap:6px;color:var(--muted);font-size: 11px}
.two-panel{grid-template-columns:minmax(0,1.08fr) minmax(300px,.92fr);margin-top:15px;align-items:start}.moral-panel,.rule-summary,.records-panel,.rules-panel{padding:20px}.panel-head{display:flex;justify-content:space-between;align-items:flex-start;gap:12px;margin-bottom:15px}.panel-head h3{margin:0 0 5px;font-size: 18px}.panel-head p{margin:0;color:var(--muted);font-size: 13px;line-height:1.65}.small-tag{padding:4px 8px;background:var(--primary-soft);color:var(--primary);border-radius:var(--r-pill);font-size: 12px;white-space:nowrap}.moral-score{display:flex;align-items:baseline;gap:5px;margin-bottom:12px}.moral-score strong{font-size: 30px;color:var(--primary)}.moral-score text{font-size: 14px;color:var(--muted)}.moral-score small{margin-left:auto;font-size: 11px;color:var(--muted)}.moral-grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:10px}.moral-grid label{display:grid;gap:5px;color:var(--muted);font-size: 12px}.moral-grid input{height:37px;border:1.5px solid var(--line);border-radius:9px;background:var(--surface-2);padding:0 10px;color:var(--ink);font-size: 14px;outline:none;transition:all var(--t-fast)}.moral-grid input:focus{border-color:var(--primary-400);background:var(--surface);box-shadow:0 0 0 4px var(--primary-soft)}.flag-row{display:flex;flex-wrap:wrap;align-items:center;gap:8px;margin-top:13px}.flag{background:var(--surface-2);color:var(--muted);font-size: 12px;transition:all var(--t-fast)}.flag:hover{border-color:var(--primary-400)}.flag.active{background:var(--success-soft);color:var(--success)}.preview{color:var(--muted);font-size: 12px}.panel-actions{display:flex;justify-content:flex-end;margin-top:12px}.rule-row{display:flex;justify-content:space-between;gap:10px;padding:9px 0;border-top:1px solid var(--line);font-size: 13px;transition:background var(--t-fast)}.rule-row:hover{background:var(--primary-50)}.rule-row text{color:var(--muted)}.rule-row strong{font-size: 13px;color:var(--ink)}.rule-note{margin-top:11px;padding:9px 10px;background:var(--surface-2);border-radius:9px;color:var(--muted);font-size: 11px;line-height:1.7}.rules-panel{margin-top:15px}.rule-category{padding:12px 0;border-top:1px solid var(--line)}.rule-category-head{display:flex;justify-content:space-between;align-items:center}.rule-category-head strong{font-size: 15px}.rule-category-head text{font-size: 12px;color:var(--muted)}.rule-section{padding:9px 0 0 12px;border-left:2px solid var(--line-soft);margin-top:9px}.rule-section-title{display:flex;justify-content:space-between;gap:8px;font-size: 13px;font-weight:650}.rule-section-title small{color:var(--muted);font-weight:400;font-size: 11px}.rule-section-note{margin:4px 0 7px;color:var(--muted);font-size: 11px;line-height:1.6}.rule-item{display:grid;grid-template-columns:minmax(0,1fr) auto;gap:4px 10px;padding:7px 0;border-top:1px dashed var(--line-soft);transition:background var(--t-fast)}.rule-item:hover{background:var(--primary-50)}.rule-item>view{display:grid;gap:2px}.rule-item strong{font-size: 13px}.rule-item small{color:var(--muted);font-size: 11px;line-height:1.55}.rule-item .rule-cap{font-size: 11px;color:var(--primary);white-space:nowrap}.rule-item p{grid-column:1/-1;margin:2px 0 0;color:var(--warning);font-size: 11px;line-height:1.6}.records-panel{margin-top:15px}.record-head,.record-row{display:grid;grid-template-columns:minmax(200px,1.3fr) minmax(150px,1fr) 72px 92px minmax(150px,auto);gap:10px;align-items:center}.record-head{padding:9px 12px;background:var(--surface-2);border-radius:9px;color:var(--muted);font-size: 12px}.record-row{padding:13px 12px;border-bottom:1px solid var(--line);font-size: 13px;transition:background var(--t-fast);border-left:3px solid transparent}.record-row:hover{background:var(--primary-50);border-left-color:var(--primary)}.record-row:last-child{border-bottom:0}.record-main{display:grid;gap:3px;min-width:0}.record-title{display:flex;align-items:center;gap:6px}.record-cat{padding:2px 6px;background:var(--primary-soft);color:var(--primary);border-radius:var(--r-pill);font-size: 10px}.record-title small{color:var(--muted);font-size: 11px}.record-main strong{font-size: 14px}.record-main small{color:var(--muted);font-size: 11px;line-height:1.5}.record-main .record-note{color:var(--ink-2)}.record-detail{color:var(--ink-2);font-size: 12px;line-height:1.6}.record-score{font-weight:750;color:var(--ink);font-size: 15px}.record-status{display:grid;gap:3px;justify-items:start}.record-status text{padding:3px 7px;border-radius:var(--r-pill);font-size: 11px}.record-status .ok{background:var(--success-soft);color:var(--success)}.record-status .draft{background:var(--warning-soft);color:var(--warning)}.record-status small{color:var(--warning);font-size: 10px}.row-actions{display:flex;gap:4px;flex-wrap:wrap;align-items:center;justify-content:flex-start;min-width:0}.text-button{padding:4px 6px;background:transparent;color:var(--primary);font-size: 12px;line-height:1.4;white-space:nowrap;transition:all var(--t-fast)}.text-button:hover{transform:translateY(-1px)}.text-button.delete{color:var(--danger)}.empty{padding:40px 16px;text-align:center;color:var(--muted)}.empty strong{display:block;color:var(--ink);margin-bottom:7px}.empty p{font-size: 14px;line-height:1.7;margin:0}.overlay{position:fixed;inset:0;background:rgba(15,31,58,.46);z-index:20;display:grid;place-items:center;padding:22px;backdrop-filter:blur(6px);animation:fadeIn .2s ease}@keyframes fadeIn{from{opacity:0}to{opacity:1}}.modal{width:min(760px,100%);max-height:92vh;overflow:auto;padding:22px}.close{font-size: 24px;line-height:1;color:var(--muted);cursor:pointer}.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:12px}.form-grid label{display:grid;gap:6px;color:var(--muted);font-size: 12px}.form-grid label.full{grid-column:1/-1}.form-grid input,.form-grid select,.form-grid textarea{border:1.5px solid var(--line);border-radius:10px;background:var(--surface-2);padding:0 11px;color:var(--ink);font-size: 14px;outline:none;transition:all var(--t-fast)}.form-grid input:focus,.form-grid select:focus,.form-grid textarea:focus{border-color:var(--primary-400);background:var(--surface);box-shadow:0 0 0 4px var(--primary-soft)}.form-grid input,.form-grid select{height:39px}.form-grid textarea{padding:9px 11px;resize:vertical;font-family:inherit}.item-hint{margin-top:12px;padding:10px 12px;background:var(--surface-2);border-radius:9px;color:var(--ink-2);font-size: 12px;line-height:1.65}.item-hint strong{font-size: 13px}.item-hint p{margin:4px 0 0}.item-hint .item-note{color:var(--warning)}.error-line{margin-top:12px;padding:9px 11px;background:var(--danger-soft);color:var(--danger);border-radius:9px;font-size: 13px}.modal-actions{display:flex;justify-content:flex-end;gap:9px;margin-top:18px;padding-top:15px;border-top:1px solid var(--line)}
.head-actions{display:flex;gap:8px}.head-actions button{white-space:nowrap}.panel-actions-inline{display:flex;gap:8px;flex-shrink:0;flex-wrap:wrap}
button{font-size: 16px}.hero-meta{font-size: 15px}.hero-main p{font-size: 15px}.small-label{font-size: 14px}.hero-side .version{font-size: 17px}.hero-side small{font-size: 14px}.year-select{font-size: 15px}.year-select select{font-size: 15px;height:36px}.rules-button{font-size: 15px}
.cat-head strong small{font-size: 14px}.cat-tag{font-size: 14px}.cat-split{font-size: 14px}
.panel-head h3{font-size: 17px}.panel-head p{font-size: 15px}.small-tag{font-size: 14px}
.moral-score text{font-size: 15px}.moral-score small{font-size: 14px}.moral-grid label{font-size: 15px}.moral-grid input{font-size: 16px;height:40px}.flag{font-size: 15px}.preview{font-size: 15px}
.rule-row,.rule-row strong{font-size: 15px}.rule-note{font-size: 14px}.rule-category-head strong{font-size: 16px}.rule-category-head text{font-size: 14px}.rule-section-title{font-size: 15px}.rule-section-title small{font-size: 13px}.rule-section-note{font-size: 14px}.rule-item strong{font-size: 15px}.rule-item small,.rule-item .rule-cap,.rule-item p{font-size: 13px}
.record-head{font-size: 14px}.record-row{font-size: 15px}.record-cat{font-size: 13px}.record-title small{font-size: 13px}.record-main strong{font-size: 16px}.record-main small{font-size: 14px}.record-detail{font-size: 14px}.record-score{font-size: 16px}.record-status text{font-size: 13px}.record-status small{font-size: 13px}
.record-status .pending{background:var(--primary-soft);color:var(--primary)}.record-status .approved{background:var(--success-soft);color:var(--success)}.record-status .rejected{background:var(--danger-soft);color:var(--danger)}.record-status .review-comment{color:var(--muted);line-height:1.5;max-width:170px}
.text-button{font-size: 12px;padding:4px 6px;white-space:nowrap}.text-button.review{color:var(--purple)}.empty p{font-size: 16px}
.close{position:absolute;top:16px;right:16px;width:36px;height:36px;display:grid;place-items:center;font-size: 22px;line-height:1;color:var(--muted);background:var(--surface-2);border-radius:10px;cursor:pointer;transition:all var(--t-fast)}.close:hover{background:var(--danger-soft);color:var(--danger)}.modal{position:relative}
.form-grid label{font-size: 15px}.form-grid input,.form-grid select,.form-grid textarea{font-size: 16px}.form-grid input,.form-grid select{height:40px}
.item-hint{font-size: 15px}.item-hint strong{font-size: 15px}.error-line{font-size: 15px}
.evidence-row{display:flex;align-items:center;gap:10px;flex-wrap:wrap}.evidence-name{font-size: 15px;color:var(--ink-2);word-break:break-all}
.review-modal{width:min(600px,100%)}.review-summary{display:grid;gap:8px;padding:13px;background:var(--surface-2);border-radius:11px;margin-bottom:13px}.review-line{display:flex;justify-content:space-between;gap:14px;font-size: 15px}.review-line text{color:var(--muted);flex-shrink:0}.review-line strong{color:var(--ink);font-weight:600;text-align:right;line-height:1.6}
.evidence-view{display:flex;align-items:center;gap:8px;justify-content:flex-end;flex-wrap:wrap;min-width:0}
.scope-chips{display:flex;flex-wrap:wrap;gap:5px;justify-content:flex-end}.scope-chip{padding:3px 9px;background:var(--purple-soft);color:var(--purple);border-radius:var(--r-pill);font-size: 13px;white-space:nowrap}.scope-chip.warn{background:var(--danger-soft);color:var(--danger)}
.stats-row{display:flex;flex-wrap:wrap;align-items:center;gap:9px;margin-bottom:14px}.stat{min-width:82px;padding:9px 13px;background:var(--surface-2);border-radius:11px;display:grid;gap:2px;transition:all var(--t-fast)}.stat:hover{background:var(--primary-50);border-color:var(--primary-400)}.stat strong{font-size: 20px;color:var(--ink)}.stat small{font-size: 13px;color:var(--muted)}.stat-toolbar{display:flex;align-items:center;gap:8px;margin-left:auto}.filter{display:flex;align-items:center;gap:6px;font-size: 14px;color:var(--muted)}.filter select{height:34px;border:1.5px solid var(--line);border-radius:9px;background:var(--surface);padding:0 8px;font-size: 14px;color:var(--ink);outline:none;transition:all var(--t-fast)}.filter select:focus{border-color:var(--primary-400);box-shadow:0 0 0 4px var(--primary-soft)}.assign-button{padding:8px 12px;font-size: 14px}
.pending-select-bar{display:flex;justify-content:space-between;align-items:center;gap:10px;padding:9px 12px;background:var(--surface-2);border-radius:9px;color:var(--ink-2);font-size: 14px;margin-bottom:4px}.select-all{display:flex;align-items:center;gap:6px;cursor:pointer}.row-check{margin:0;width:15px;height:15px}
.pending-tags{display:flex;flex-wrap:wrap;gap:5px;margin-top:3px}.pending-tag{padding:2px 7px;background:var(--primary-soft);color:var(--primary);border-radius:var(--r-pill);font-size: 13px}.pending-tag.muted{background:var(--surface-2);color:var(--muted)}
.assign-modal{width:min(600px,100%)}
.review-note{padding:10px 12px;background:var(--warning-soft);border-radius:10px;color:var(--amber);font-size: 14px;line-height:1.7;margin-top:12px}
.review-desk{margin-top:15px;padding:20px;border-top:3px solid var(--purple)}.pending-list{display:grid;gap:0}.pending-row{display:grid;grid-template-columns:20px minmax(220px,1.5fr) 80px minmax(130px,auto) auto;gap:10px;align-items:center;padding:13px 12px;border-bottom:1px solid var(--line);font-size: 15px;transition:background var(--t-fast);border-left:3px solid transparent}.pending-row:hover{background:var(--primary-50);border-left-color:var(--primary)}.pending-row:last-child{border-bottom:0}.pending-main{display:grid;gap:3px;min-width:0}.pending-main strong{font-size: 16px}.pending-main small{color:var(--muted);font-size: 14px;line-height:1.5}.pending-student{display:flex;align-items:center;gap:7px}.pending-name{padding:2px 8px;background:var(--purple-soft);color:var(--purple);border-radius:var(--r-pill);font-size: 13px}.pending-student small{color:var(--muted);font-size: 13px}.pending-time{color:var(--ink-2);font-size: 14px}
.stats-row .stat{min-width:104px;padding:12px 16px;border-radius:14px;border:1px solid rgba(255,255,255,.75);box-shadow:0 8px 20px rgba(35,68,120,.06)}
.stats-row .stat:nth-child(1){background:linear-gradient(150deg,#e8f3ff,#f7fbff)}
.stats-row .stat:nth-child(2){background:linear-gradient(150deg,#f1ecff,#faf8ff)}
.stats-row .stat:nth-child(3){background:linear-gradient(150deg,#e6f8f0,#f8fffb)}
.stats-row .stat:nth-child(4){background:linear-gradient(150deg,#fff4df,#fffdf7)}
.stats-row .stat strong{font-size:24px;letter-spacing:-.02em}
.stats-row .stat:hover{transform:translateY(-2px);box-shadow:var(--shadow-md)}

@media(max-width:800px){.pending-row{grid-template-columns:20px minmax(0,1fr);gap:8px}.pending-main{grid-column:2}.pending-row>text{grid-column:2}.pending-row>text:before{content:attr(data-label) '：';color:var(--muted);font-size: 13px}.row-actions{grid-column:2;justify-content:flex-end}}
.audit-modal{width:min(560px,100%)}.audit-list{display:grid;gap:0}.audit-row{padding:12px 0;border-top:1px solid var(--line);transition:background var(--t-fast)}.audit-row:hover{background:var(--primary-50)}.audit-row:first-child{border-top:0}.audit-head{display:flex;justify-content:space-between;gap:10px;align-items:center}.audit-head strong{font-size: 15px}.audit-head small{color:var(--muted);font-size: 13px}.audit-meta{color:var(--ink-2);font-size: 14px;margin-top:4px}.audit-comment{margin:5px 0 0;padding:8px 10px;background:var(--surface-2);border-radius:8px;color:var(--muted);font-size: 14px;line-height:1.6}
@media(max-width:1050px){.hero{grid-template-columns:1fr}.category-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.two-panel{grid-template-columns:1fr}.record-head,.record-row{grid-template-columns:minmax(160px,1.2fr) minmax(120px,1fr) 64px 84px minmax(130px,auto);gap:6px}}
@media(max-width:800px){.hero{padding:18px;gap:16px}.score-line strong{font-size: 38px}.category-grid{gap:10px}.category-card{padding:14px}.moral-panel,.rule-summary,.records-panel,.rules-panel{padding:16px}.moral-grid{grid-template-columns:1fr}.record-head{display:none}.record-row{grid-template-columns:repeat(2,minmax(0,1fr));gap:9px;padding:15px 4px}.record-main{grid-column:1/-1}.record-row>text:before{content:attr(data-label) '：';color:var(--muted);font-size: 12px}.record-status{justify-items:start}.row-actions{justify-content:flex-end}.form-grid{grid-template-columns:1fr}.form-grid label.full{grid-column:auto}.modal{padding:18px}.overlay{padding:12px}.panel-head{flex-wrap:wrap}.panel-actions-inline{width:100%}.panel-actions-inline button{flex:1}.head-actions{width:100%}.head-actions button{flex:1}}
</style>

