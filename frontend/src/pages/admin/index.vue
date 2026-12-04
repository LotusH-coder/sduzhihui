<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AppShell from '../../layouts/AppShell.vue'
import { adminApi, assessmentApi, downloadKnowledge } from '../../api'
import { useUserStore } from '../../stores/user'
import type { AdminUserCreatePayload, AdminUserView, AssessmentRecord, AssessmentReviewPendingItem, CollegeView } from '../../types/api'

const user = useUserStore()
const isAdmin = computed(() => user.isAdmin)

/* ---------- 综测材料审核 ---------- */
function academicYearOptions() {
  const now = new Date()
  const start = now.getMonth() >= 7 ? now.getFullYear() : now.getFullYear() - 1
  return Array.from({ length: 4 }, (_, index) => `${start - index}-${start - index + 1}`)
}
const academicYears = academicYearOptions()
const academicYear = ref(academicYears[0])
const pending = ref<AssessmentReviewPendingItem[]>([])
const itemNames = ref<Record<string, string>>({})
const reviewLoading = ref(false)
const reviewOpen = ref(false)
const reviewSaving = ref(false)
const reviewTarget = ref<AssessmentRecord | null>(null)
const reviewTargetLabel = ref('')
const reviewDecision = ref<'APPROVED' | 'REJECTED'>('APPROVED')
const reviewComment = ref('')

/* ---------- 学生账号管理 ---------- */
const colleges = ref<CollegeView[]>([])
const students = ref<AdminUserView[]>([])
const keyword = ref('')
const filterCollege = ref(0)
const studentLoading = ref(false)
const accountSaving = ref(false)
const form = ref<AdminUserCreatePayload>({ studentNo: '', displayName: '', collegeId: 0, password: 'Sdu@2026' })

const enabledColleges = computed(() => colleges.value.filter(item => item.enabled))
const activeCount = computed(() => students.value.filter(item => item.status !== 'DISABLED').length)
const disabledCount = computed(() => students.value.filter(item => item.status === 'DISABLED').length)

function toast(value: unknown) { uni.showToast({ title: value instanceof Error ? value.message : String(value), icon: 'none' }) }

async function loadReview() {
  if (!isAdmin.value) return
  reviewLoading.value = true
  try {
    const [items, rules] = await Promise.all([
      assessmentApi.reviewPending(academicYear.value),
      assessmentApi.rules(academicYear.value),
    ])
    pending.value = items
    const names: Record<string, string> = {}
    for (const category of rules.categories) {
      for (const section of category.sections) {
        for (const item of section.items) names[item.code] = item.name
      }
    }
    itemNames.value = names
  } catch (error) { toast(error) } finally { reviewLoading.value = false }
}

async function loadColleges() {
  colleges.value = await adminApi.colleges(true)
  if (!form.value.collegeId) form.value.collegeId = enabledColleges.value[0]?.id ?? 0
}

async function loadStudents() {
  if (!isAdmin.value) return
  studentLoading.value = true
  try {
    students.value = await adminApi.users({
      role: 'STUDENT',
      keyword: keyword.value.trim() || undefined,
      collegeId: filterCollege.value || undefined,
    })
  } catch (error) { toast(error) } finally { studentLoading.value = false }
}

async function loadAll() {
  if (!isAdmin.value) return
  await Promise.all([loadColleges(), loadStudents(), loadReview()])
}

async function createStudent() {
  const draft = form.value
  if (!draft.studentNo.trim()) { toast('请输入学号'); return }
  if (!draft.displayName.trim()) { toast('请输入姓名'); return }
  if (!draft.collegeId) { toast('请选择学院'); return }
  if (!draft.password || draft.password.length < 6) { toast('初始密码至少6位'); return }
  accountSaving.value = true
  try {
    await adminApi.createStudent({
      studentNo: draft.studentNo.trim(),
      displayName: draft.displayName.trim(),
      collegeId: draft.collegeId,
      password: draft.password,
    })
    form.value = { studentNo: '', displayName: '', collegeId: enabledColleges.value[0]?.id ?? 0, password: 'Sdu@2026' }
    await loadStudents()
    toast('学生账号已创建')
  } catch (error) { toast(error) } finally { accountSaving.value = false }
}

function toggleStatus(student: AdminUserView) {
  const disabling = student.status !== 'DISABLED'
  uni.showModal({
    title: disabling ? '停用账号' : '启用账号',
    content: disabling
      ? `停用后 ${student.displayName} 将无法登录，确定停用吗？`
      : `确定恢复 ${student.displayName} 的登录权限吗？`,
    success: async (result) => {
      if (!result.confirm) return
      try {
        const updated = await adminApi.setUserStatus(student.id, disabling ? 'DISABLED' : 'ACTIVE')
        student.status = updated.status
        toast(disabling ? '账号已停用' : '账号已启用')
      } catch (error) { toast(error) }
    },
  })
}

function openReview(item: AssessmentReviewPendingItem, decision: 'APPROVED' | 'REJECTED') {
  reviewTarget.value = item.record
  reviewTargetLabel.value = `${item.studentName || '学生'} · ${itemName(item.record.itemCode)}`
  reviewDecision.value = decision
  reviewComment.value = ''
  reviewOpen.value = true
}

async function submitReview() {
  if (!reviewTarget.value) return
  if (reviewDecision.value === 'REJECTED' && !reviewComment.value.trim()) { toast('驳回时请填写审核意见'); return }
  reviewSaving.value = true
  try {
    await assessmentApi.reviewRecord(reviewTarget.value.id, {
      decision: reviewDecision.value,
      comment: reviewComment.value.trim() || undefined,
    })
    reviewOpen.value = false
    await loadReview()
    toast(reviewDecision.value === 'APPROVED' ? '已通过审核' : '已驳回，学生可修改后重新提交')
  } catch (error) { toast(error) } finally { reviewSaving.value = false }
}

async function viewEvidence(id: number) {
  // 用户反馈预览不稳定：改为直接下载材料（带正确中文文件名）
  try { await downloadKnowledge(id); toast('已开始下载材料') } catch (error) { toast(error) }
}
function itemName(code: string) { return itemNames.value[code] || code }
function recordDetail(record: AssessmentRecord) {
  return [record.groupKey, record.note].filter(Boolean).join(' · ')
}
function timeText(value?: string) { return value ? value.replace('T', ' ').slice(0, 16) : '—' }
function scoreText(value?: number | null) { return value === undefined || value === null ? '—' : String(value) }

onMounted(loadAll)
</script>

<template>
<AppShell active="admin" title="系统管理" subtitle="审核全校综测材料，维护学生账号与登录状态。" >
  <view v-if="!isAdmin" class="card empty">
    <strong>仅管理员可访问</strong>
    <p>综测审核与账号管理涉及全校数据，请使用管理员账号登录。</p>
  </view>
  <template v-else>
    <view class="stat-cards">
      <view class="stat-card sky">
        <view class="stat-label"><text class="stat-dot"></text>待审材料</view>
        <strong class="stat-value">{{ reviewLoading ? '…' : pending.length }}</strong>
        <text class="stat-hint">{{ academicYear }} 学年</text>
        <text class="stat-mark">☆</text>
      </view>
      <view class="stat-card lilac">
        <view class="stat-label"><text class="stat-dot"></text>学生账号</view>
        <strong class="stat-value">{{ students.length }}</strong>
        <text class="stat-hint">当前筛选结果</text>
        <text class="stat-mark">◫</text>
      </view>
      <view class="stat-card mint">
        <view class="stat-label"><text class="stat-dot"></text>已启用</view>
        <strong class="stat-value">{{ activeCount }}</strong>
        <text class="stat-hint">可正常登录</text>
        <text class="stat-mark">✓</text>
      </view>
      <view class="stat-card cream">
        <view class="stat-label"><text class="stat-dot"></text>已停用</view>
        <strong class="stat-value">{{ disabledCount }}</strong>
        <text class="stat-hint">禁止登录</text>
        <text class="stat-mark">⊘</text>
      </view>
    </view>

    <!-- 综测材料审核 -->
    <view class="card panel">
      <view class="panel-head">
        <view><h3>综测材料审核</h3><p>全校学生提交的综测材料，可直接通过或驳回；驳回需填写意见。</p></view>
        <label class="year-select">学年
          <select v-model="academicYear" @change="loadReview">
            <option v-for="year in academicYears" :key="year" :value="year">{{ year }}</option>
          </select>
        </label>
      </view>

      <view v-if="reviewLoading" class="empty"><p>正在加载待审材料…</p></view>
      <view v-else-if="!pending.length" class="empty">
        <text class="empty-icon">✓</text>
        <strong>暂无待审材料</strong>
        <p>{{ academicYear }} 学年学生提交后会出现在这里。</p>
      </view>
      <view v-else class="review-list">
        <view v-for="item in pending" :key="item.record.id" class="review-row">
          <view class="review-avatar">{{ (item.studentName || '学').slice(0, 1) }}</view>
          <view class="review-main">
            <view class="review-title">
              <strong>{{ item.studentName || '学生' }}</strong>
              <small>{{ item.studentNo }}</small>
              <text class="chip">{{ item.collegeName || '学院待补充' }}</text>
            </view>
            <view class="review-item">{{ itemName(item.record.itemCode) }}</view>
            <small class="review-detail">{{ recordDetail(item.record) || '未填写补充说明' }}</small>
          </view>
          <view class="review-score"><strong>{{ scoreText(item.record.score) }}</strong><small>分</small></view>
          <view class="review-time">{{ timeText(item.record.submittedAt) }}</view>
          <view class="review-actions">
            <button v-if="item.record.evidenceAttachmentId" class="text-button" @click="viewEvidence(item.record.evidenceAttachmentId)">下载材料</button>
            <button class="text-button danger" @click="openReview(item, 'REJECTED')">驳回</button>
            <button class="text-button approve" @click="openReview(item, 'APPROVED')">通过</button>
          </view>
        </view>
      </view>
    </view>

    <!-- 学生账号管理 -->
    <view class="card panel">
      <view class="panel-head">
        <view><h3>学生账号管理</h3><p>新增学生账号或启用/停用；停用后该学生无法登录。</p></view>
        <text class="tag">{{ students.length }} 条</text>
      </view>

      <view class="create-form">
        <input v-model="form.studentNo" placeholder="学号" />
        <input v-model="form.displayName" placeholder="姓名" />
        <select v-model.number="form.collegeId">
          <option :value="0" disabled>选择学院</option>
          <option v-for="college in enabledColleges" :key="college.id" :value="college.id">{{ college.collegeName }}</option>
        </select>
        <input v-model="form.password" placeholder="初始密码（至少6位）" />
        <button class="primary" :disabled="accountSaving" @click="createStudent">{{ accountSaving ? '创建中…' : '添加学生账号' }}</button>
      </view>

      <view class="toolbar">
        <input v-model="keyword" placeholder="搜索学号或姓名" @keyup.enter="loadStudents" />
        <select v-model.number="filterCollege" @change="loadStudents">
          <option :value="0">全部学院</option>
          <option v-for="college in enabledColleges" :key="college.id" :value="college.id">{{ college.collegeName }}</option>
        </select>
        <button class="ghost" @click="loadStudents">查询</button>
      </view>

      <view v-if="studentLoading" class="empty"><p>正在加载学生账号…</p></view>
      <view v-else-if="!students.length" class="empty"><strong>没有符合条件的学生</strong><p>可调整关键字或学院筛选后重试。</p></view>
      <view v-else class="student-list">
        <view v-for="student in students" :key="student.id" class="student-row">
          <view class="student-avatar" :class="{ off: student.status === 'DISABLED' }">{{ (student.displayName || '学').slice(0, 1) }}</view>
          <view class="student-main">
            <strong>{{ student.displayName }}</strong>
            <small>{{ student.studentNo }}</small>
          </view>
          <text class="chip">{{ student.collegeName || '学院待补充' }}</text>
          <text class="status-chip" :class="student.status === 'DISABLED' ? 'off' : 'on'">
            {{ student.status === 'DISABLED' ? '已停用' : '已启用' }}
          </text>
          <button class="text-button" :class="student.status === 'DISABLED' ? 'approve' : 'danger'" @click="toggleStatus(student)">
            {{ student.status === 'DISABLED' ? '启用' : '停用' }}
          </button>
        </view>
      </view>
    </view>

    <!-- 审核意见弹窗 -->
    <view v-if="reviewOpen" class="modal-mask">
      <view class="modal">
        <view class="modal-head">
          <view>
            <strong>{{ reviewDecision === 'APPROVED' ? '通过综测材料' : '驳回综测材料' }}</strong>
            <small>{{ reviewTargetLabel }}</small>
          </view>
          <text class="close" @click="reviewOpen = false">✕</text>
        </view>
        <textarea v-model="reviewComment" :placeholder="reviewDecision === 'REJECTED' ? '请填写驳回原因，学生可据此修改后重新提交' : '可选：填写通过备注'" />
        <view class="modal-actions">
          <button class="ghost" @click="reviewOpen = false">取消</button>
          <button :class="reviewDecision === 'APPROVED' ? 'primary' : 'danger'" :disabled="reviewSaving" @click="submitReview">
            {{ reviewSaving ? '提交中…' : (reviewDecision === 'APPROVED' ? '确认通过' : '确认驳回') }}
          </button>
        </view>
      </view>
    </view>
  </template>
</AppShell>
</template>

<style scoped lang="scss">
.panel { padding: 24px; margin-top: 18px; }
.panel-head {
  display: flex; justify-content: space-between; align-items: flex-start; gap: 16px;
  margin-bottom: 18px;
}
.panel-head h3 { margin: 0 0 6px; font-size: 19px; color: var(--ink); }
.panel-head p { margin: 0; color: var(--muted); font-size: 14px; line-height: 1.6; }
.year-select { display: flex; align-items: center; gap: 8px; color: var(--muted); font-size: 14px; white-space: nowrap; }
.year-select select {
  padding: 8px 12px; border: 1px solid var(--line); border-radius: var(--r-md);
  background: #fff; color: var(--ink); outline: none;
}

.review-list { display: grid; gap: 10px; }
.review-row {
  display: grid; grid-template-columns: 44px minmax(0, 1fr) 70px 120px auto;
  gap: 14px; align-items: center;
  padding: 14px 16px; border-radius: var(--r-lg);
  background: var(--surface-2); border: 1px solid var(--line-soft);
  transition: all var(--t-fast);
}
.review-row:hover { background: #fff; border-color: rgba(23,105,224,.2); box-shadow: var(--shadow-sm); }
.review-avatar {
  width: 44px; height: 44px; border-radius: 14px; display: grid; place-items: center;
  background: linear-gradient(145deg, #dbeaff, #eef6ff); color: var(--primary); font-weight: 700;
}
.review-main { min-width: 0; }
.review-title { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.review-title strong { font-size: 15px; }
.review-title small { color: var(--muted); font-size: 13px; }
.review-item { margin-top: 3px; font-weight: 600; color: var(--ink-2); font-size: 14px; }
.review-detail { display: block; margin-top: 3px; color: var(--muted); font-size: 13px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.review-score { text-align: right; color: var(--primary); }
.review-score strong { font-size: 20px; }
.review-score small { font-size: 12px; color: var(--muted); margin-left: 2px; }
.review-time { color: var(--muted); font-size: 13px; text-align: right; }
.review-actions { display: flex; gap: 6px; justify-content: flex-end; }

.chip {
  display: inline-flex; align-items: center; padding: 3px 10px; border-radius: var(--r-pill);
  background: #eaf2ff; color: var(--primary); font-size: 12px; font-weight: 600;
}
.text-button {
  border: 0; background: transparent; color: var(--primary); font-size: 14px; font-weight: 600;
  padding: 6px 10px; border-radius: 8px; cursor: pointer; transition: all var(--t-fast);
}
.text-button:hover { background: var(--primary-soft); }
.text-button.danger { color: var(--danger); }
.text-button.danger:hover { background: var(--danger-soft); }
.text-button.approve { color: var(--success); }
.text-button.approve:hover { background: var(--success-soft); }

.create-form {
  display: grid; grid-template-columns: 1.1fr 1fr 1.3fr 1.4fr auto; gap: 10px;
  padding: 14px; margin-bottom: 14px; border-radius: var(--r-lg);
  background: var(--surface-2); border: 1px dashed var(--line);
}
/* uni-app H5 中 <input> 编译为 <uni-input> 包裹层：包裹层必须显式设高，
   否则内部原生 input 的 height:100% 会塌缩为 0，学号/姓名/搜索框无法点击输入。 */
.create-form uni-input, .create-form select, .toolbar uni-input, .toolbar select {
  width: 100%; height: 42px; box-sizing: border-box;
  padding: 0 14px; border: 1px solid var(--line); border-radius: var(--r-md);
  background: #fff; color: var(--ink); outline: none; transition: border-color var(--t-fast), box-shadow var(--t-fast);
}
.create-form uni-input:focus-within, .create-form select:focus, .toolbar uni-input:focus-within, .toolbar select:focus {
  border-color: var(--primary-400); box-shadow: 0 0 0 3px rgba(23,105,224,.1);
}
.create-form uni-input input, .toolbar uni-input input { padding: 0; height: 100%; }
.create-form .primary {
  padding: 10px 18px; border: 0; border-radius: var(--r-md); background: var(--primary);
  color: #fff; font-weight: 600; cursor: pointer; white-space: nowrap;
}
.toolbar { display: flex; gap: 10px; margin-bottom: 14px; }
.toolbar uni-input { flex: 1; }
.toolbar select { width: 200px; flex: none; }
.toolbar .ghost {
  padding: 10px 18px; border: 1px solid var(--line); border-radius: var(--r-md);
  background: #fff; color: var(--ink-2); font-weight: 600; cursor: pointer;
}

.student-list { display: grid; gap: 8px; }
.student-row {
  display: grid; grid-template-columns: 40px minmax(0,1fr) auto auto auto;
  gap: 14px; align-items: center;
  padding: 12px 16px; border-radius: var(--r-lg);
  background: #fff; border: 1px solid var(--line-soft);
  transition: all var(--t-fast);
}
.student-row:hover { border-color: rgba(23,105,224,.2); box-shadow: var(--shadow-sm); }
.student-avatar {
  width: 40px; height: 40px; border-radius: 13px; display: grid; place-items: center;
  background: linear-gradient(145deg, #dbeaff, #eef6ff); color: var(--primary); font-weight: 700;
}
.student-avatar.off { filter: grayscale(1); opacity: .6; }
.student-main { min-width: 0; }
.student-main strong { display: block; font-size: 15px; }
.student-main small { color: var(--muted); font-size: 13px; }
.status-chip { padding: 3px 10px; border-radius: var(--r-pill); font-size: 12px; font-weight: 600; }
.status-chip.on { background: var(--success-soft); color: var(--success); }
.status-chip.off { background: var(--danger-soft); color: var(--danger); }

.empty-icon { font-size: 30px; color: var(--success); }

.modal-mask {
  position: fixed; inset: 0; z-index: 20; display: grid; place-items: center;
  background: rgba(12, 28, 56, .38); backdrop-filter: blur(4px);
}
.modal {
  width: min(520px, calc(100vw - 32px)); padding: 24px; border-radius: var(--r-xl);
  background: #fff; box-shadow: var(--shadow-lg);
}
.modal-head { display: flex; justify-content: space-between; align-items: flex-start; margin-bottom: 16px; }
.modal-head strong { display: block; font-size: 18px; }
.modal-head small { color: var(--muted); font-size: 13px; }
.modal-head .close { cursor: pointer; color: var(--muted); padding: 4px 8px; }
.modal textarea {
  width: 100%; min-height: 110px; padding: 12px 14px; border: 1px solid var(--line);
  border-radius: var(--r-md); resize: vertical; outline: none; line-height: 1.6;
}
.modal textarea:focus { border-color: var(--primary-400); box-shadow: 0 0 0 3px rgba(23,105,224,.1); }
.modal-actions { display: flex; justify-content: flex-end; gap: 10px; margin-top: 18px; }
.modal-actions button {
  padding: 10px 20px; border-radius: var(--r-md); border: 0; font-weight: 600; cursor: pointer;
}
.modal-actions .ghost { background: var(--surface-2); color: var(--ink-2); border: 1px solid var(--line); }
.modal-actions .primary { background: var(--primary); color: #fff; }
.modal-actions .danger { background: var(--danger); color: #fff; }

@media (max-width: 800px) {
  .panel-head { flex-direction: column; align-items: stretch; }
  .year-select { justify-content: space-between; }
  .create-form { grid-template-columns: 1fr 1fr; }
  .create-form .primary { grid-column: 1 / -1; }
  .review-row { grid-template-columns: 40px minmax(0,1fr) auto; }
  .review-score, .review-time { display: none; }
  .review-actions { grid-column: 2 / -1; justify-content: flex-start; }
}
@media (max-width: 640px) {
  .panel { padding: 18px; }
  .create-form { grid-template-columns: 1fr; }
  .toolbar { flex-wrap: wrap; }
  .toolbar select { width: 100%; }
  .student-row { grid-template-columns: 40px minmax(0,1fr) auto; }
  .student-row .chip { display: none; }
}
</style>
