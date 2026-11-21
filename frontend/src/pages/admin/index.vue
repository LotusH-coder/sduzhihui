<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AppShell from '../../layouts/AppShell.vue'
import { adminApi, analyzeImport, importApi } from '../../api'
import { useUserStore } from '../../stores/user'
import type { CollegeView, ImportBatchView, ImportCandidate, ReviewerCollegeView, StudentCollegeView } from '../../types/api'

interface RosterRow extends ImportCandidate { parsed: { studentNo?: string; displayName?: string; collegeName?: string; collegeId?: number | null }; chosen: number }
const user = useUserStore()
const isAdmin = computed(() => user.isAdmin)

const colleges = ref<CollegeView[]>([])
const students = ref<StudentCollegeView[]>([])
const reviewers = ref<ReviewerCollegeView[]>([])
const reviewerDraft = ref<Record<number, number[]>>({})
const keyword = ref('')
const filterCollege = ref(0)
const loading = ref(false)
const newCollege = ref({ collegeCode: '', collegeName: '' })
const roster = ref<ImportBatchView | null>(null)
const rosterRows = ref<RosterRow[]>([])
const rosterUploading = ref(false)
const rosterError = ref('')

const enabledColleges = computed(() => colleges.value.filter(item => item.enabled))

function toast(value: unknown) { uni.showToast({ title: value instanceof Error ? value.message : String(value), icon: 'none' }) }

async function loadColleges() {
  colleges.value = await adminApi.colleges(true)
}
async function loadStudents() {
  students.value = await adminApi.students({ keyword: keyword.value.trim() || undefined, collegeId: filterCollege.value || undefined })
}
async function loadReviewers() {
  reviewers.value = await adminApi.reviewers()
  const draft: Record<number, number[]> = {}
  for (const reviewer of reviewers.value) draft[reviewer.id] = reviewer.colleges.map(item => item.id)
  reviewerDraft.value = draft
}
async function loadAll() {
  if (!isAdmin.value) return
  loading.value = true
  try { await Promise.all([loadColleges(), loadStudents(), loadReviewers()]) }
  catch (error) { toast(error) } finally { loading.value = false }
}
function collegeName(id?: number | null) {
  if (!id) return '待补充'
  return colleges.value.find(item => item.id === id)?.collegeName || '待补充'
}
async function createCollege() {
  if (!newCollege.value.collegeCode.trim() || !newCollege.value.collegeName.trim()) { toast('请填写学院编码与名称'); return }
  try {
    await adminApi.createCollege({ collegeCode: newCollege.value.collegeCode.trim(), collegeName: newCollege.value.collegeName.trim(), enabled: true })
    newCollege.value = { collegeCode: '', collegeName: '' }
    await loadColleges()
    toast('学院已新增')
  } catch (error) { toast(error) }
}
async function toggleCollege(college: CollegeView) {
  try {
    await adminApi.updateCollege(college.id, { collegeName: college.collegeName, enabled: !college.enabled, sortOrder: college.sortOrder })
    await loadColleges()
  } catch (error) { toast(error) }
}
async function changeStudentCollege(student: StudentCollegeView, event: Event) {
  const raw = (event.target as HTMLSelectElement).value
  const collegeId = raw ? Number(raw) : null
  try {
    await adminApi.setStudentCollege(student.id, collegeId)
    student.collegeId = collegeId ?? undefined
    student.collegeName = collegeId ? collegeName(collegeId) : undefined
    toast(collegeId ? '已设置学生学院' : '已清除学生学院')
  } catch (error) { toast(error) }
}
function toggleReviewerCollege(reviewer: ReviewerCollegeView, collegeId: number) {
  const current = reviewerDraft.value[reviewer.id] || []
  reviewerDraft.value[reviewer.id] = current.includes(collegeId)
    ? current.filter(id => id !== collegeId)
    : [...current, collegeId]
}
async function saveReviewerColleges(reviewer: ReviewerCollegeView) {
  try {
    const saved = await adminApi.setUserColleges(reviewer.id, reviewerDraft.value[reviewer.id] || [])
    reviewer.colleges = saved
    toast(`已保存 ${reviewer.displayName} 的负责学院`)
  } catch (error) { toast(error) }
}

function pickRosterFile() {
  uni.chooseFile({
    count: 1,
    extension: ['xlsx', 'xls'],
    success: async picked => {
      const files = Array.isArray(picked.tempFiles) ? picked.tempFiles : [picked.tempFiles]
      const file = files[0] as { path: string; name?: string }
      rosterUploading.value = true
      rosterError.value = ''
      try {
        const result = await analyzeImport(file.path, file.name || '学生名单.xlsx', 'STUDENT_ROSTER')
        roster.value = result
        rosterRows.value = result.candidates.map(candidate => {
          const parsed = safeJson(candidate.parsedJson)
          return { ...candidate, parsed, chosen: parsed.collegeId ?? 0 }
        })
      } catch (error) { rosterError.value = error instanceof Error ? error.message : '解析失败' }
      finally { rosterUploading.value = false }
    },
  })
}
function safeJson(value: string): RosterRow['parsed'] {
  try { return JSON.parse(value) } catch { return {} }
}
const ROSTER_STATUS: Record<string, string> = {
  PENDING: '可确认', NEEDS_COLLEGE: '学院待补充', STUDENT_NOT_FOUND: '学生账号不存在', INVALID: '信息不完整', CONFIRMED: '已确认',
}
function rosterStatus(row: RosterRow) { return ROSTER_STATUS[row.status] || row.status }
async function confirmRoster(row: RosterRow) {
  if (!row.chosen) { toast('请先选择学院'); return }
  try {
    await importApi.confirmCollege(row.id, row.chosen)
    row.status = 'CONFIRMED'
    await loadStudents()
    toast('已写回学生学院')
  } catch (error) { toast(error) }
}
async function confirmMatched() {
  const targets = rosterRows.value.filter(row => row.status === 'PENDING' && row.parsed.collegeId)
  if (!targets.length) { toast('没有可直接确认的已匹配记录'); return }
  let done = 0
  for (const row of targets) {
    try { await importApi.confirmCollege(row.id, row.parsed.collegeId ?? undefined); row.status = 'CONFIRMED'; done++ } catch { /* 单行失败不阻断其余 */ }
  }
  await loadStudents()
  toast(`已确认 ${done} 条，其余请逐条选择学院`)
}

onMounted(loadAll)
</script>

<template>
<AppShell active="admin" title="学院管理" subtitle="维护学院字典、学生学院归属与审核员分工；学生名单导入仅管理员可用，未知学院需人工补充。">
  <view v-if="!isAdmin" class="card empty">
    <strong>仅管理员可访问</strong>
    <p>学院字典和审核分工涉及全校数据，请使用管理员账号登录。</p>
  </view>
  <template v-else>
    <view v-if="loading" class="card empty"><p>正在加载学院数据…</p></view>
    <template v-else>
      <view class="grid two-column">
        <view class="card panel">
          <view class="panel-head"><view><h3>学院字典</h3><p>当前仅开放软件学院；新增学院后可用于学生学院归属与审核分工。</p></view><text class="tag">{{ colleges.length }} 个</text></view>
          <view class="college-list">
            <view v-for="college in colleges" :key="college.id" class="college-row">
              <view><strong>{{ college.collegeName }}</strong><small>{{ college.collegeCode }} · 排序 {{ college.sortOrder }}</small></view>
              <button class="ghost small" @click="toggleCollege(college)">{{ college.enabled ? '停用' : '启用' }}</button>
            </view>
          </view>
          <view class="inline-form">
            <input v-model="newCollege.collegeCode" placeholder="学院编码，如 CS" />
            <input v-model="newCollege.collegeName" placeholder="学院名称" />
            <button class="primary" @click="createCollege">新增学院</button>
          </view>
        </view>

        <view class="card panel">
          <view class="panel-head"><view><h3>审核员分工</h3><p>一名审核员可负责多个学院，待审列表按负责学院过滤。</p></view><text class="tag">{{ reviewers.length }} 人</text></view>
          <view v-if="!reviewers.length" class="empty small-empty"><p>暂无学院审核账号。</p></view>
          <view v-for="reviewer in reviewers" :key="reviewer.id" class="reviewer-row">
            <view class="reviewer-head"><strong>{{ reviewer.displayName }}</strong><small>{{ reviewer.studentNo }} · {{ reviewer.colleges.map(item => item.collegeName).join('、') || '未分配' }}</small></view>
            <view class="college-checks">
              <label v-for="college in enabledColleges" :key="college.id" class="check">
                <input type="checkbox" :checked="(reviewerDraft[reviewer.id] || []).includes(college.id)" @change="toggleReviewerCollege(reviewer, college.id)" />
                {{ college.collegeName }}
              </label>
            </view>
            <button class="primary small" @click="saveReviewerColleges(reviewer)">保存分工</button>
          </view>
        </view>
      </view>

      <view class="card panel">
        <view class="panel-head"><view><h3>学生学院归属</h3><p>按学号或姓名检索，未设置学院的学生在审核台会提示学院待补充。</p></view><text class="tag">{{ students.length }} 条</text></view>
        <view class="toolbar">
          <input v-model="keyword" placeholder="搜索学号或姓名" @keyup.enter="loadStudents" />
          <select v-model.number="filterCollege" @change="loadStudents">
            <option :value="0">全部学院</option>
            <option :value="-1">未设置学院</option>
            <option v-for="college in enabledColleges" :key="college.id" :value="college.id">{{ college.collegeName }}</option>
          </select>
          <button class="ghost" @click="loadStudents">查询</button>
        </view>
        <view v-if="!students.length" class="empty small-empty"><p>没有符合条件的学生。</p></view>
        <view v-for="student in students" :key="student.id" class="student-row">
          <view><strong>{{ student.displayName }}</strong><small>{{ student.studentNo }}</small></view>
          <text class="college-tag" :class="{ warn: !student.collegeId }">{{ student.collegeName || '学院待补充' }}</text>
          <select :value="student.collegeId ?? ''" @change="changeStudentCollege(student, $event)">
            <option value="">未设置</option>
            <option v-for="college in enabledColleges" :key="college.id" :value="college.id">{{ college.collegeName }}</option>
          </select>
        </view>
      </view>

      <view class="card panel">
        <view class="panel-head"><view><h3>学生名单导入</h3><p>上传含「学号、姓名、学院」的 Excel；未知学院不会自动创建，需逐条选择后确认。</p></view><button class="ghost small" :disabled="rosterUploading" @click="pickRosterFile">{{ rosterUploading ? '解析中…' : '选择名单文件' }}</button></view>
        <view v-if="rosterError" class="error-line">{{ rosterError }}</view>
        <view v-if="roster" class="roster-summary">
          <text>{{ roster.batch.fileName }} · 共 {{ roster.batch.totalRows }} 行 · 可确认 {{ roster.batch.validRows }} 行</text>
          <button class="primary small" @click="confirmMatched">确认全部已匹配</button>
        </view>
        <view v-if="rosterRows.length" class="roster-list">
          <view v-for="row in rosterRows" :key="row.id" class="roster-row">
            <text class="row-no">{{ row.rowNo }}</text>
            <view class="roster-main"><strong>{{ row.parsed.displayName || '—' }}</strong><small>{{ row.parsed.studentNo || '缺学号' }} · 名单学院：{{ row.parsed.collegeName || '未填写' }}</small></view>
            <text class="roster-status" :class="row.status.toLowerCase()">{{ rosterStatus(row) }}</text>
            <select v-model.number="row.chosen">
              <option :value="0">选择学院</option>
              <option v-for="college in enabledColleges" :key="college.id" :value="college.id">{{ college.collegeName }}</option>
            </select>
            <button v-if="row.status !== 'CONFIRMED'" class="primary small" @click="confirmRoster(row)">确认</button>
            <text v-else class="done">已写入</text>
          </view>
        </view>
        <view v-else class="empty small-empty"><p>选择学生名单 Excel 后会在这里预览，不会自动写入。</p></view>
      </view>
    </template>
  </template>
</AppShell>
</template>

<style scoped lang="scss">
.two-column{grid-template-columns:minmax(0,1fr) minmax(0,1fr);gap:15px}.panel{padding:20px;margin-top:15px}.two-column .panel{margin-top:0}.panel-head{display:flex;justify-content:space-between;align-items:flex-start;gap:12px;margin-bottom:14px}.panel-head h3{margin:0 0 5px;font-size: 18px}.panel-head p{margin:0;color:var(--muted);font-size: 14px;line-height:1.65}.tag{padding:4px 9px;background:var(--primary-soft);color:var(--primary);border-radius:var(--r-pill);font-size: 13px;white-space:nowrap}
button{font-size: 14px;font-weight:650;padding:10px 15px;border-radius:11px;cursor:pointer;transition:all var(--t-fast);border:1px solid transparent}button.primary{background:var(--primary);color:#fff;box-shadow:var(--shadow-primary)}button.primary:hover{background:var(--primary-600);transform:translateY(-1px)}button.ghost{background:var(--primary-soft);color:var(--primary)}button.ghost:hover{background:var(--primary);color:#fff}button.small{padding:7px 11px;font-size: 13px}
.college-list{display:grid;gap:8px}.college-row{display:flex;justify-content:space-between;align-items:center;gap:10px;padding:11px 13px;background:var(--surface-2);border-radius:11px;transition:all var(--t-fast);border-left:3px solid transparent}.college-row:hover{background:var(--primary-50);border-left-color:var(--primary)}.college-row strong{display:block;font-size: 15px}.college-row small{color:var(--muted);font-size: 13px}
.inline-form{display:grid;grid-template-columns:1fr 1.2fr auto;gap:8px;margin-top:12px}.inline-form input,.toolbar input,.toolbar select,.student-row select,.roster-row select{height:36px;border:1.5px solid var(--line);border-radius:9px;background:var(--surface-2);padding:0 10px;color:var(--ink);font-size: 14px;outline:none;transition:all var(--t-fast)}.inline-form input:focus,.toolbar input:focus,.toolbar select:focus,.student-row select:focus,.roster-row select:focus{border-color:var(--primary-400);background:var(--surface);box-shadow:0 0 0 4px var(--primary-soft)}
.reviewer-row{padding:12px 0;border-top:1px solid var(--line);transition:background var(--t-fast)}.reviewer-row:hover{background:var(--primary-50)}.reviewer-row:first-child{border-top:0}.reviewer-head{display:flex;justify-content:space-between;gap:10px;align-items:baseline}.reviewer-head strong{font-size: 15px}.reviewer-head small{color:var(--muted);font-size: 13px}.college-checks{display:flex;flex-wrap:wrap;gap:10px;margin:9px 0}.check{display:flex;align-items:center;gap:5px;font-size: 14px;color:var(--ink-2)}
.toolbar{display:flex;gap:8px;margin-bottom:12px}.toolbar input{flex:1}
.student-row{display:grid;grid-template-columns:minmax(0,1fr) auto 150px;gap:12px;align-items:center;padding:10px 0;border-top:1px solid var(--line);transition:background var(--t-fast)}.student-row:hover{background:var(--primary-50)}.student-row strong{display:block;font-size: 15px}.student-row small{color:var(--muted);font-size: 13px}.college-tag{padding:3px 9px;background:var(--primary-soft);color:var(--primary);border-radius:var(--r-pill);font-size: 13px;white-space:nowrap}.college-tag.warn{background:var(--danger-soft);color:var(--danger)}
.roster-summary{display:flex;justify-content:space-between;align-items:center;gap:10px;padding:10px 13px;background:var(--surface-2);border-radius:10px;font-size: 14px;color:var(--ink-2);margin-bottom:10px}.roster-row{display:grid;grid-template-columns:36px minmax(0,1fr) auto 140px auto;gap:10px;align-items:center;padding:10px 0;border-top:1px solid var(--line);font-size: 14px;transition:background var(--t-fast)}.roster-row:hover{background:var(--primary-50)}.row-no{width:28px;height:28px;display:grid;place-items:center;background:var(--primary-soft);color:var(--primary);border-radius:8px;font-size: 13px}.roster-main strong{display:block;font-size: 15px}.roster-main small{color:var(--muted);font-size: 13px}.roster-status{padding:3px 8px;border-radius:var(--r-pill);background:var(--surface-2);color:var(--muted);font-size: 13px;white-space:nowrap}.roster-status.needs_college{background:var(--warning-soft);color:var(--warning)}.roster-status.student_not_found,.roster-status.invalid{background:var(--danger-soft);color:var(--danger)}.roster-status.pending{background:var(--success-soft);color:var(--success)}.roster-status.confirmed{background:var(--primary-soft);color:var(--primary)}.done{color:var(--success);font-size: 13px}.empty{padding:40px 16px;text-align:center;color:var(--muted)}.empty strong{display:block;color:var(--ink);margin-bottom:7px}.empty p{font-size: 14px;line-height:1.7;margin:0}.small-empty{padding:22px 12px}.error-line{margin-bottom:10px;padding:9px 11px;background:var(--danger-soft);color:var(--danger);border-radius:9px;font-size: 14px}
@media(max-width:900px){.two-column{grid-template-columns:1fr}.inline-form{grid-template-columns:1fr}.toolbar{flex-wrap:wrap}.student-row{grid-template-columns:1fr auto}.student-row select{grid-column:1/-1}.roster-row{grid-template-columns:28px 1fr auto}.roster-row select{grid-column:2/-1}.roster-row button,.roster-row .done{grid-column:2/-1;justify-self:start}}
</style>

