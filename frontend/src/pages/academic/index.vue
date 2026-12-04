<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AppShell from '../../layouts/AppShell.vue'
import StatCard from '../../components/StatCard.vue'
import { academicApi } from '../../api'
import type { AcademicOverview, CurriculumCourse, CurriculumPlan, GradePayload, GradeRecord } from '../../types/api'

interface GradeFormState {
  courseCode: string
  courseName: string
  semester: string
  requirementId: number | null
  credit: number | null
  score: number | null
  gradePoint: number | null
  passed: boolean | null
  includedInGpa: boolean
  confirmed: boolean
}
interface ChartPoint { x: number; y: number; value: number; semester: string }
interface TrendChart { key: string; label: string; color: string; unit: string; points: ChartPoint[]; polyline: string }

const plans = ref<CurriculumPlan[]>([])
const overview = ref<AcademicOverview | null>(null)
const grades = ref<GradeRecord[]>([])
const selectedPlanId = ref<number | ''>('')
const loading = ref(false)
const savingPlan = ref(false)
const gradeOpen = ref(false)
const savingGrade = ref(false)
const editingId = ref<number | null>(null)
const gradeError = ref('')
const showLimited = ref(false)

/** 学期下拉：生成最近若干学年的合法学期 YYYY-(YYYY+1)-1/2 */
function semesterOptions(): string[] {
  const today = new Date()
  const now = today.getFullYear()
  const start = today.getMonth() >= 7 ? now : now - 1
  const options: string[] = []
  for (let year = start + 1; year >= start - 4; year--) {
    options.push(`${year - 1}-${year}-2`, `${year - 1}-${year}-1`)
  }
  return options
}
const semesterChoices = semesterOptions()
function semesterSelectOptions(): string[] {
  const current = form.value.semester
  if (current && !semesterChoices.includes(current)) return [current, ...semesterChoices]
  return semesterChoices
}

function blankForm(): GradeFormState {
  return {
    courseCode: '', courseName: '', semester: grades.value[0]?.semester || semesterChoices[0] || '', requirementId: null,
    credit: null, score: null, gradePoint: null, passed: null, includedInGpa: true, confirmed: true,
  }
}
const form = ref<GradeFormState>(blankForm())

const overallPercent = computed(() => {
  const value = overview.value
  if (!value || !value.requiredCredits) return 0
  return Math.min(100, Math.round(value.satisfiedCredits / value.requiredCredits * 10000) / 100)
})
const limitedGroups = computed(() => {
  const groups: { name: string; courses: CurriculumCourse[] }[] = []
  for (const course of overview.value?.limitedCourses || []) {
    let group = groups.find(item => item.name === course.groupName)
    if (!group) { group = { name: course.groupName, courses: [] }; groups.push(group) }
    group.courses.push(course)
  }
  return groups
})
const matchedLimited = computed(() => {
  const code = normalizeCode(form.value.courseCode)
  return overview.value?.limitedCourses.find(course => normalizeCode(course.courseCode) === code) || null
})
const trendCharts = computed<TrendChart[]>(() => {
  const trends = overview.value?.trends || []
  return [
    buildChart('score', '学分加权平均分', '#1769e0', '分', trends.map(item => ({ semester: item.semester, value: item.weightedScore })), 100),
    buildChart('gradePoint', '原始绩点加权均值', '#7b52d9', '', trends.map(item => ({ semester: item.semester, value: item.weightedGradePoint }))),
  ]
})

function buildChart(key: string, label: string, color: string, unit: string, items: { semester: string; value?: number }[], fixedMax?: number): TrendChart {
  const valid = items.filter((item): item is { semester: string; value: number } => item.value !== undefined && item.value !== null)
  const max = fixedMax ?? Math.max(1, ...valid.map(item => item.value))
  const points = valid.map((item, index) => ({
    x: valid.length === 1 ? 280 : 30 + index * 500 / (valid.length - 1),
    y: 108 - item.value / max * 88,
    value: item.value,
    semester: item.semester,
  }))
  return { key, label, color, unit, points, polyline: points.map(point => `${point.x},${point.y}`).join(' ') }
}
function normalizeCode(value?: string) { return value?.normalize('NFKC').trim().toUpperCase() || '' }
function number(value?: number | null) { return value === undefined || value === null ? '—' : String(Number(value.toFixed(2))) }
function round2(value: number) { return Math.round(value * 100) / 100 }
/** 学校口径：成绩<60为不及格、不计绩点（留空null）；>=60按(成绩-50)/10，保留2位小数。 */
function scoreToGradePoint(score: number | null): number | null {
  if (score === null || !Number.isFinite(score)) return null
  if (score < 60) return null // 不及格不计绩点，留空而非0
  return round2((score - 50) / 10)
}
/** 反向：成绩=绩点×10+50，须落在0-100，越界返回null（由校验提示）。 */
function gradePointToScore(gp: number | null): number | null {
  if (gp === null || !Number.isFinite(gp) || gp < 0) return null
  const score = round2(gp * 10 + 50)
  return score >= 0 && score <= 100 ? score : null
}
/** 成绩输入失焦：填了成绩且绩点为空时自动补绩点。 */
function onScoreChange() {
  if (form.value.score !== null && form.value.gradePoint === null) {
    form.value.gradePoint = scoreToGradePoint(form.value.score)
  }
}
/** 绩点输入失焦：填了绩点且成绩为空时自动补成绩。 */
function onGradePointChange() {
  if (form.value.gradePoint !== null && form.value.score === null) {
    form.value.score = gradePointToScore(form.value.gradePoint)
  }
}
function requirementName(id?: number | null) {
  if (!id) return '未归类'
  return overview.value?.requirements.find(item => item.requirement.id === id)?.requirement.categoryName || '未归类'
}
const attributeLabels: Record<string, string> = { REQUIRED: '必修', LIMITED: '限选', ELECTIVE: '任选', OTHER: '其他' }
function attributeLabel(value?: string) { return value ? attributeLabels[value] || value : '其他' }
function toast(value: unknown) { uni.showToast({ title: value instanceof Error ? value.message : String(value), icon: 'none' }) }

async function loadOverview() {
  overview.value = await academicApi.overview()
  selectedPlanId.value = overview.value.plan?.id || ''
}
async function loadGrades() { grades.value = await academicApi.grades() }
async function refresh() {
  loading.value = true
  try {
    const [planData, overviewData, gradeData] = await Promise.all([academicApi.plans(), academicApi.overview(), academicApi.grades()])
    plans.value = planData
    overview.value = overviewData
    selectedPlanId.value = overviewData.plan?.id || ''
    grades.value = gradeData
  } catch (error) { toast(error) } finally { loading.value = false }
}
async function selectPlan() {
  if (selectedPlanId.value === '') return
  savingPlan.value = true
  try {
    overview.value = await academicApi.selectPlan(selectedPlanId.value)
    await loadGrades()
    toast('培养方案已确认，课程归类已同步')
  } catch (error) {
    selectedPlanId.value = overview.value?.plan?.id || ''
    toast(error)
  } finally { savingPlan.value = false }
}
function openCreate() {
  editingId.value = null
  form.value = blankForm()
  gradeError.value = ''
  gradeOpen.value = true
}
function prefill(course: CurriculumCourse) {
  editingId.value = null
  form.value = { ...blankForm(), courseCode: course.courseCode, courseName: course.courseName, semester: course.semester || '', requirementId: course.requirementId, credit: course.credit }
  gradeError.value = ''
  gradeOpen.value = true
}
function editGrade(grade: GradeRecord) {
  editingId.value = grade.id
  form.value = {
    courseCode: grade.courseCode || '', courseName: grade.courseName, semester: grade.semester,
    requirementId: grade.requirementId ?? null, credit: grade.credit, score: grade.score ?? null,
    gradePoint: grade.gradePoint ?? null, passed: grade.passed, includedInGpa: grade.includedInGpa, confirmed: grade.confirmed,
  }
  gradeError.value = ''
  gradeOpen.value = true
}
async function submitGrade() {
  const value = form.value
  gradeError.value = ''
  // 兜底互算：仅填一项时按学校口径补全另一项（失焦事件已处理，这里覆盖粘贴/脚本场景）
  if (value.score !== null && value.gradePoint === null) value.gradePoint = scoreToGradePoint(value.score)
  if (value.gradePoint !== null && value.score === null) value.score = gradePointToScore(value.gradePoint)
  if (!value.courseName.trim()) { gradeError.value = '请填写课程名称'; return }
  if (!/^\d{4}-\d{4}-[12]$/.test(value.semester.trim())) { gradeError.value = '学期格式应为2025-2026-1或2025-2026-2'; return }
  if (value.credit === null || !Number.isFinite(value.credit) || value.credit <= 0) { gradeError.value = '请填写大于0的学分'; return }
  if (value.passed === null) { gradeError.value = '请明确选择是否通过，系统不会根据分数推断'; return }
  if (value.score !== null && (value.score < 0 || value.score > 100)) { gradeError.value = '百分制成绩应在0到100之间'; return }
  if (value.gradePoint !== null && value.gradePoint < 0) { gradeError.value = '原始绩点不能小于0'; return }
  const payload: GradePayload = {
    courseCode: value.courseCode.trim() || undefined,
    courseName: value.courseName.trim(), semester: value.semester.trim(),
    requirementId: matchedLimited.value?.requirementId ?? value.requirementId ?? undefined,
    credit: Number(value.credit), score: value.score ?? undefined, gradePoint: value.gradePoint ?? undefined,
    passed: value.passed, includedInGpa: value.includedInGpa, confirmed: value.confirmed,
  }
  savingGrade.value = true
  try {
    if (editingId.value) await academicApi.updateGrade(editingId.value, payload)
    else await academicApi.createGrade(payload)
    await Promise.all([loadGrades(), loadOverview()])
    gradeOpen.value = false
    toast(editingId.value ? '成绩记录已更新' : '真实成绩已保存')
  } catch (error) { gradeError.value = error instanceof Error ? error.message : '保存失败' } finally { savingGrade.value = false }
}
function removeGrade(grade: GradeRecord) {
  uni.showModal({ title: '删除成绩记录', content: `确定删除“${grade.courseName}”这条原始记录吗？`, success: async result => {
    if (!result.confirm) return
    try {
      await academicApi.removeGrade(grade.id)
      await Promise.all([loadGrades(), loadOverview()])
      toast('成绩记录已删除')
    } catch (error) { toast(error) }
  } })
}

onMounted(refresh)
</script>

<template>
<AppShell active="academic" title="个人学业中心" subtitle="以学院已确认培养方案和你的真实成绩为依据，计算分类学分进度与多学期趋势。">
  <template #actions><button class="primary head-button" @click="openCreate">＋ 录入真实成绩</button></template>

  <view class="card plan-card">
    <view class="plan-copy">
      <text class="eyebrow">已确认培养方案</text>
      <h2>{{ overview?.plan?.name || '请选择专业与培养方向' }}</h2>
      <p v-if="overview?.plan">方案版本 {{ overview.plan.planVersion }} · {{ overview.plan.gradeYear }} 级</p>
      <p v-else>选择方案后才会进行分类学分抵扣；未选择时仍可保存成绩，但会保持未归类。</p>
      <view v-if="overview?.plan" class="document-meta">
        <text>学分依据：{{ overview.plan.sourceDocument }}</text>
        <text>限选依据：{{ overview.plan.scopeSourceDocument }}</text>
      </view>
      <label class="plan-selector">当前专业 / 方向
        <select v-model="selectedPlanId" :disabled="savingPlan" @change="selectPlan">
          <option value="" disabled>请选择已确认方案</option>
          <option v-for="plan in plans" :key="plan.id" :value="plan.id">{{ plan.major }}</option>
        </select>
      </label>
    </view>
    <view class="overall-progress">
      <text class="overall-label">培养方案已满足学分</text>
      <view class="overall-number"><strong>{{ number(overview?.satisfiedCredits) }}</strong><text>/ {{ number(overview?.requiredCredits) }}</text></view>
      <view class="progress-track large"><view class="progress-fill" :style="{ width: `${overallPercent}%` }"></view></view>
      <text class="overall-note">{{ overallPercent }}% · 各类别封顶后汇总</text>
      <text v-if="overview?.plan" class="remaining">剩余 {{ number(overview.remainingCredits) }} 学分</text>
    </view>
  </view>

  <view class="stats">
    <StatCard label="原始已通过学分" :value="number(overview?.earnedCredits)" note="含未归类及各类超出部分" />
    <StatCard label="学分加权平均分" :value="number(overview?.weightedScore)" note="百分制原始成绩，非学校官方排名" tone="#7b52d9" />
    <StatCard label="原始绩点加权均值" :value="number(overview?.weightedGradePoint)" note="保留原始口径，不做4分制换算" tone="#2fb47c" />
    <StatCard label="已通过但未归类" :value="String(overview?.unclassifiedCount || 0)" note="这些课程不会抵扣分类要求" tone="#f0a128" />
  </view>

  <view class="grid academic-layout">
    <view class="card progress-panel">
      <view class="panel-head"><view><h3>分类学分进度</h3><p>仅统计已确认且通过的有效课程；单类可超出，汇总时按该类要求封顶。</p></view><text class="small-tag">{{ overview?.requirements.length || 0 }} 类</text></view>
      <view v-if="!overview?.plan" class="empty compact">请先选择培养方案，再查看分类学分缺口。</view>
      <view v-for="item in overview?.requirements" :key="item.requirement.id" class="requirement-row">
        <view class="requirement-main">
          <view class="requirement-title"><strong>{{ item.requirement.categoryName }}</strong><small>{{ item.requirement.groupName }}</small></view>
          <view class="requirement-value"><strong>{{ number(item.earnedCredits) }}</strong><text>/ {{ number(item.requirement.requiredCredits) }} 学分</text></view>
        </view>
        <view class="progress-track"><view class="progress-fill" :class="{ complete: item.remainingCredits <= 0 }" :style="{ width: `${item.progressPercent}%` }"></view></view>
        <view class="requirement-foot"><text>{{ attributeLabel(item.requirement.courseAttribute) }}</text><text :class="{ done: item.remainingCredits <= 0 }">{{ item.remainingCredits > 0 ? `尚缺 ${number(item.remainingCredits)} 学分` : '已达到类别要求' }}</text></view>
      </view>
    </view>

    <view class="card trend-panel">
      <view class="panel-head"><view><h3>多学期成绩趋势</h3><p>两种原始口径分别计算，坐标互不影响。</p></view></view>
      <view v-if="!overview?.trends.length" class="empty compact">录入已确认成绩后，这里会按学期生成趋势。</view>
      <template v-else>
        <view v-for="chart in trendCharts" :key="chart.key" class="chart-block">
          <view class="chart-title"><strong>{{ chart.label }}</strong><small>{{ chart.key === 'score' ? '固定百分制坐标' : '按原始数据范围展示' }}</small></view>
          <view v-if="chart.points.length" class="chart-wrap">
            <svg viewBox="0 0 560 126" role="img" :aria-label="chart.label">
              <line x1="20" y1="108" x2="540" y2="108" stroke="#e4eaf2" stroke-width="1" />
              <polyline v-if="chart.points.length > 1" :points="chart.polyline" fill="none" :stroke="chart.color" stroke-width="3" stroke-linecap="round" stroke-linejoin="round" />
              <circle v-for="point in chart.points" :key="point.semester" :cx="point.x" :cy="point.y" r="5" :fill="chart.color" stroke="#fff" stroke-width="2" />
            </svg>
            <view class="chart-labels" :style="{ gridTemplateColumns: `repeat(${chart.points.length}, minmax(0, 1fr))` }">
              <view v-for="point in chart.points" :key="point.semester"><strong :style="{ color: chart.color }">{{ number(point.value) }}{{ chart.unit }}</strong><small>{{ point.semester }}</small></view>
            </view>
          </view>
          <view v-else class="chart-empty">暂无此口径的原始数据</view>
        </view>
        <view class="semester-credits"><view v-for="item in overview.trends" :key="item.semester"><text>{{ item.semester }}</text><strong>{{ number(item.earnedCredits) }} 学分</strong></view></view>
      </template>
    </view>
  </view>

  <view class="card grades-panel">
    <view class="panel-head"><view><h3>真实成绩记录</h3><p>保留每次原始记录；计算时同课程按代码去重，无代码则按规范化名称去重，采用学期最晚的已确认记录。</p></view><button class="ghost" @click="openCreate">新增记录</button></view>
    <view v-if="!grades.length && !loading" class="empty"><strong>还没有成绩记录</strong><p>点击“录入真实成绩”，手工填写成绩单上的原始数据。</p></view>
    <view v-else class="grade-table">
      <view class="grade-head"><text>学期 / 课程</text><text>学分</text><text>成绩</text><text>原始绩点</text><text>课程类别</text><text>状态</text><text>操作</text></view>
      <view v-for="grade in grades" :key="grade.id" class="grade-row">
        <view class="grade-course"><small>{{ grade.semester }}</small><strong>{{ grade.courseName }}</strong><small>{{ grade.courseCode || '未填写课程代码' }}</small></view>
        <text data-label="学分">{{ number(grade.credit) }}</text>
        <text data-label="成绩" class="score-value">{{ number(grade.score) }}</text>
        <text data-label="原始绩点">{{ number(grade.gradePoint) }}</text>
        <text data-label="类别" class="category-value" :class="{ unclassified: !grade.requirementId }">{{ requirementName(grade.requirementId) }}</text>
        <view class="grade-status"><text :class="grade.passed ? 'pass' : 'fail'">{{ grade.passed ? '通过' : '未通过' }}</text><small v-if="!grade.confirmed">未确认</small><small v-else-if="!grade.includedInGpa">不纳入成绩统计</small></view>
        <view class="row-actions"><button class="text-button" @click="editGrade(grade)">编辑</button><button class="text-button delete" @click="removeGrade(grade)">删除</button></view>
      </view>
    </view>
  </view>

  <view class="card limited-panel">
    <view class="panel-head"><view><h3>专业限选课程修读范围</h3><p>来自已确认学院材料，只展示范围，不代表你已修读或已取得成绩。</p></view><button v-if="overview?.plan" class="ghost" @click="showLimited = !showLimited">{{ showLimited ? '收起' : `展开 ${overview.limitedCourses.length} 门` }}</button></view>
    <view v-if="!overview?.plan" class="empty compact">选择培养方案后显示对应限选范围。</view>
    <view v-else-if="showLimited" class="limited-groups">
      <view v-for="group in limitedGroups" :key="group.name" class="limited-group">
        <view class="group-title"><strong>{{ group.name }}</strong><text>{{ group.courses.length }} 门</text></view>
        <view v-for="course in group.courses" :key="course.id" class="limited-course">
          <view><strong>{{ course.courseName }}</strong><small>{{ course.courseCode }} · {{ course.semester || '学期未标注' }} · {{ number(course.credit) }} 学分</small></view>
          <button class="text-button" @click="prefill(course)">录入成绩</button>
        </view>
      </view>
    </view>
  </view>

  <view v-if="gradeOpen" class="overlay" @click.self="gradeOpen = false">
    <view class="modal card">
      <view class="panel-head"><view><h3>{{ editingId ? '编辑真实成绩' : '录入真实成绩' }}</h3><p>请按成绩单填写。通过与否必须人工选择，不会根据60分自动推断。</p></view><text class="close" @click="gradeOpen = false">×</text></view>
      <view class="form-grid">
        <label>课程代码<input v-model="form.courseCode" placeholder="例如 SD03030831，建议填写" /></label>
        <label>学期<select v-model="form.semester"><option v-for="term in semesterSelectOptions()" :key="term" :value="term">{{ term }}</option></select></label>
        <label class="full">课程名称<input v-model="form.courseName" placeholder="按成绩单原始名称填写" /></label>
        <label>学分<input v-model.number="form.credit" type="number" min="0" step="0.5" placeholder="例如 2.5" /></label>
        <label>课程类别
          <select v-model="form.requirementId" :disabled="!overview?.plan || !!matchedLimited">
            <option :value="null">未归类（不抵扣学分）</option>
            <option v-for="item in overview?.requirements" :key="item.requirement.id" :value="item.requirement.id">{{ item.requirement.categoryName }}</option>
          </select>
        </label>
        <label>百分制成绩（可选）<input v-model.number="form.score" type="number" min="0" max="100" step="0.01" placeholder="保留原始分数" @change="onScoreChange" /></label>
        <label>原始绩点（可选）<input v-model.number="form.gradePoint" type="number" min="0" step="0.01" placeholder="成绩≥60自动换算(成绩-50)/10，可改" @change="onGradePointChange" /></label>
      </view>
      <view v-if="matchedLimited" class="match-hint">课程代码精确匹配“{{ matchedLimited.courseName }}”，保存时自动归入专业限选课程。</view>
      <view v-else-if="!overview?.plan" class="match-hint warning">尚未选择培养方案，本记录将保持未归类。</view>
      <view class="passed-field"><text>是否通过（必选）</text><view class="choice-row"><button class="choice" :class="{ active: form.passed === true }" @click="form.passed = true">通过</button><button class="choice" :class="{ active: form.passed === false }" @click="form.passed = false">未通过</button></view></view>
      <view class="flag-row"><button class="flag" :class="{ active: form.confirmed }" @click="form.confirmed = !form.confirmed">{{ form.confirmed ? '✓' : '○' }} 已核对真实成绩</button><button class="flag" :class="{ active: form.includedInGpa }" @click="form.includedInGpa = !form.includedInGpa">{{ form.includedInGpa ? '✓' : '○' }} 纳入平均分与原始绩点统计</button></view>
      <view class="rule-note">成绩与绩点按学校口径互算：成绩&lt;60为不及格、不计绩点（绩点留空）；成绩≥60时绩点=(成绩-50)/10（60→1.0，83→3.3，92→4.2，100→5.0），反向成绩=绩点×10+50。互算值仅自动预填、可手动修改；留空项目不进入对应加权分母。</view>
      <view v-if="gradeError" class="error-line">{{ gradeError }}</view>
      <view class="modal-actions"><button class="ghost" @click="gradeOpen = false">取消</button><button class="primary" :disabled="savingGrade" @click="submitGrade">{{ savingGrade ? '保存中…' : '保存真实记录' }}</button></view>
    </view>
  </view>
</AppShell>
</template>

<style scoped lang="scss">
button{font-size: 14px;font-weight:650;padding:10px 15px;border-radius:11px;cursor:pointer;transition:all var(--t-fast);border:1px solid transparent}
button.primary{background:var(--primary);color:#fff;box-shadow:var(--shadow-primary)}
button.primary:hover{background:var(--primary-600);transform:translateY(-1px)}
button.ghost{background:var(--primary-soft);color:var(--primary)}
button.ghost:hover{background:var(--primary);color:#fff}
button:disabled{opacity:.6;cursor:not-allowed}
.head-button{white-space:nowrap}
.plan-card{padding:22px 24px;display:grid;grid-template-columns:minmax(0,1fr) 280px;gap:30px;align-items:center;border-top:3px solid var(--primary)}
.plan-copy h2{font-size: 19px;line-height:1.45;margin:7px 0 5px;color:var(--ink)}
.plan-copy p{margin:0;color:var(--muted);font-size: 14px;line-height:1.6}
.document-meta{display:flex;flex-wrap:wrap;gap:6px 16px;margin-top:10px;color:var(--muted);font-size: 12px}
.plan-selector{display:grid;grid-template-columns:auto minmax(240px,420px);align-items:center;gap:12px;margin-top:16px;color:var(--muted);font-size: 13px}
.plan-selector select,.form-grid select{height:39px;border:1.5px solid var(--line);border-radius:10px;background:var(--surface-2);padding:0 10px;color:var(--ink);font-size: 14px;outline:none;transition:all var(--t-fast)}
.plan-selector select:focus,.form-grid select:focus{border-color:var(--primary-400);background:var(--surface);box-shadow:0 0 0 4px var(--primary-soft)}
.overall-progress{padding:18px;background:linear-gradient(145deg,var(--primary-soft),var(--primary-50));border-radius:var(--r-lg)}
.overall-label{font-size: 13px;color:var(--muted)}
.overall-number{display:flex;align-items:baseline;gap:7px;margin:5px 0 12px}
.overall-number strong{font-size: 34px;color:var(--primary)}
.overall-number text{font-size: 17px;color:var(--muted)}
.overall-note,.remaining{display:block;font-size: 12px;color:var(--muted);margin-top:7px}
.remaining{color:var(--primary);font-weight:700}
.stats{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:14px;margin-top:15px}
.academic-layout{grid-template-columns:minmax(0,1.25fr) minmax(340px,.85fr);margin-top:15px;align-items:start}
.progress-panel,.trend-panel,.grades-panel,.limited-panel{padding:20px}
.panel-head{display:flex;justify-content:space-between;align-items:flex-start;gap:12px;margin-bottom:15px}
.panel-head h3{margin:0 0 5px;font-size: 18px}
.panel-head p{margin:0;color:var(--muted);font-size: 13px;line-height:1.65}
.small-tag{padding:4px 8px;background:var(--primary-soft);color:var(--primary);border-radius:var(--r-pill);font-size: 12px;white-space:nowrap}
.requirement-row{padding:13px 0;border-top:1px solid var(--line);transition:background var(--t-fast)}
.requirement-row:hover{background:var(--primary-50)}
.requirement-main{display:flex;justify-content:space-between;align-items:center;gap:12px}
.requirement-title{display:grid;gap:3px}
.requirement-title strong{font-size: 14px}
.requirement-title small{font-size: 11px;color:var(--muted)}
.requirement-value{display:flex;align-items:baseline;gap:4px;white-space:nowrap}
.requirement-value strong{font-size: 17px;color:var(--primary)}
.requirement-value text{font-size: 12px;color:var(--muted)}
.progress-track{height:7px;margin-top:9px;background:var(--line-soft);border-radius:var(--r-pill);overflow:hidden}
.progress-track.large{height:9px;margin-top:0}
.progress-fill{height:100%;background:linear-gradient(90deg,var(--primary),var(--primary-400));border-radius:var(--r-pill);transition:width .25s}
.progress-fill.complete{background:var(--success)}
.requirement-foot{display:flex;justify-content:space-between;margin-top:6px;color:var(--muted);font-size: 11px}
.requirement-foot .done{color:var(--success)}
.trend-panel{position:sticky;top:88px}
.chart-block{padding:12px 0;border-top:1px solid var(--line)}
.chart-title{display:flex;justify-content:space-between;gap:8px;align-items:center}
.chart-title strong{font-size: 14px}
.chart-title small{font-size: 11px;color:var(--muted)}
.chart-wrap{margin-top:8px}
.chart-wrap svg{display:block;width:100%;height:126px;overflow:visible}
.chart-labels{display:grid;gap:4px}
.chart-labels view{display:grid;text-align:center;gap:3px;min-width:0}
.chart-labels strong{font-size: 13px}
.chart-labels small{font-size: 10px;color:var(--muted);word-break:break-all}
.chart-empty{padding:24px 0;text-align:center;color:var(--muted);font-size: 13px}
.semester-credits{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:7px;margin-top:10px}
.semester-credits view{display:flex;justify-content:space-between;gap:5px;padding:8px;background:var(--surface-2);border-radius:8px;font-size: 11px;transition:background var(--t-fast)}
.semester-credits view:hover{background:var(--primary-50)}
.semester-credits strong{color:var(--primary);white-space:nowrap}
.grades-panel,.limited-panel{margin-top:15px}
.grade-head,.grade-row{display:grid;grid-template-columns:minmax(190px,1.35fr) 55px 65px 75px minmax(145px,1fr) 105px 95px;gap:10px;align-items:center}
.grade-head{padding:9px 12px;background:var(--surface-2);border-radius:9px;color:var(--muted);font-size: 12px}
.grade-row{padding:13px 12px;border-bottom:1px solid var(--line-soft);font-size: 14px;transition:background var(--t-fast);border-left:3px solid transparent}
.grade-row:hover{background:var(--primary-50);border-left-color:var(--primary)}
.grade-row:last-child{border-bottom:0}
.grade-course{display:grid;gap:3px;min-width:0}
.grade-course strong{font-size: 14px;line-height:1.4}
.grade-course small{font-size: 11px;color:var(--muted)}
.score-value{font-weight:750;color:var(--ink)}
.category-value{font-size: 12px;line-height:1.45;color:var(--ink-2)}
.category-value.unclassified{color:var(--warning)}
.grade-status{display:grid;gap:4px;justify-items:start}
.grade-status>text{padding:3px 7px;border-radius:var(--r-pill);font-size: 11px}
.grade-status .pass{background:var(--success-soft);color:var(--success)}
.grade-status .fail{background:var(--danger-soft);color:var(--danger)}
.grade-status small{font-size: 10px;color:var(--warning)}
.row-actions{display:flex;gap:4px}
.text-button{padding:5px 7px;background:transparent;color:var(--primary);font-size: 12px}
.text-button.delete{color:var(--danger)}
.limited-groups{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:14px}
.limited-group{padding:14px;background:var(--surface-2);border:1px solid var(--line);border-radius:var(--r-md)}
.group-title{display:flex;justify-content:space-between;align-items:center;margin-bottom:8px}
.group-title strong{font-size: 14px}
.group-title text{font-size: 11px;color:var(--muted)}
.limited-course{display:flex;align-items:center;justify-content:space-between;gap:8px;padding:10px 0;border-top:1px solid var(--line-soft);transition:background var(--t-fast)}
.limited-course:hover{background:var(--primary-50)}
.limited-course>view{display:grid;gap:4px}
.limited-course strong{font-size: 13px}
.limited-course small{font-size: 11px;color:var(--muted)}
.empty{padding:42px 16px;text-align:center;color:var(--muted)}
.empty.compact{padding:24px 10px;font-size: 13px}
.empty strong{display:block;color:var(--ink);margin-bottom:7px}
.empty p{font-size: 14px;line-height:1.7;margin:0}
.overlay{position:fixed;inset:0;background:rgba(15,31,58,.46);z-index:20;display:grid;place-items:center;padding:22px;backdrop-filter:blur(6px);animation:fadeIn .2s ease}
@keyframes fadeIn{from{opacity:0}to{opacity:1}}
.modal{width:min(720px,100%);max-height:92vh;overflow:auto;padding:22px;position:relative;box-shadow:var(--shadow-lg);border-radius:var(--r-xl)}
.close{position:absolute;top:16px;right:16px;width:36px;height:36px;display:grid;place-items:center;font-size: 22px;line-height:1;color:var(--muted);background:var(--surface-2);border-radius:10px;cursor:pointer;transition:all var(--t-fast)}
.close:hover{background:var(--danger-soft);color:var(--danger)}
.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:12px}
.form-grid label{display:grid;gap:6px;color:var(--muted);font-size: 12px}
.form-grid label.full{grid-column:1/-1}
.form-grid input{height:39px;border:1.5px solid var(--line);border-radius:10px;background:var(--surface-2);padding:0 11px;color:var(--ink);font-size: 14px;outline:none;transition:all var(--t-fast)}
.form-grid input:focus{border-color:var(--primary-400);background:var(--surface);box-shadow:0 0 0 4px var(--primary-soft)}
.match-hint{padding:10px 12px;margin-top:12px;background:var(--primary-soft);border-radius:9px;color:var(--primary);font-size: 12px;line-height:1.6}
.match-hint.warning{background:var(--warning-soft);color:var(--warning)}
.passed-field{display:flex;align-items:center;justify-content:space-between;gap:12px;margin-top:16px;font-size: 13px;color:var(--muted)}
.choice-row{display:flex;gap:7px}
.choice{padding:8px 24px;background:var(--surface-2);color:var(--muted);border:1px solid transparent;transition:all var(--t-fast)}
.choice:hover{border-color:var(--primary-400);color:var(--primary)}
.choice.active{background:var(--primary);color:#fff}
.flag-row{display:flex;flex-wrap:wrap;gap:8px;margin-top:13px}
.flag{background:var(--surface-2);color:var(--muted);font-size: 12px;transition:all var(--t-fast)}
.flag:hover{border-color:var(--primary-400)}
.flag.active{background:var(--success-soft);color:var(--success)}
.rule-note{margin-top:12px;color:var(--muted);font-size: 12px;line-height:1.7}
.error-line{margin-top:12px;padding:9px 11px;background:var(--danger-soft);color:var(--danger);border-radius:9px;font-size: 13px}
.modal-actions{display:flex;justify-content:flex-end;gap:9px;margin-top:18px;padding-top:15px;border-top:1px solid var(--line-soft)}
@media(max-width:1050px){.stats{grid-template-columns:repeat(2,minmax(0,1fr))}.academic-layout{grid-template-columns:1fr}.trend-panel{position:static}.grade-head,.grade-row{grid-template-columns:minmax(170px,1.2fr) 45px 55px 65px minmax(120px,1fr) 90px 85px;gap:6px}}
@media(max-width:800px){.plan-card{grid-template-columns:1fr;padding:18px;gap:18px}.plan-selector{grid-template-columns:1fr;gap:6px}.overall-progress{padding:14px}.stats{gap:10px}.progress-panel,.trend-panel,.grades-panel,.limited-panel{padding:16px}.grade-head{display:none}.grade-row{grid-template-columns:repeat(2,minmax(0,1fr));gap:9px;padding:15px 4px}.grade-course{grid-column:1/-1}.grade-row>text:before{content:attr(data-label) '：';color:var(--muted);font-size: 11px}.grade-status{justify-items:start}.row-actions{justify-content:flex-end}.limited-groups{grid-template-columns:1fr}.form-grid{grid-template-columns:1fr}.form-grid label.full{grid-column:auto}.passed-field{align-items:flex-start;flex-direction:column}.choice-row{width:100%}.choice{flex:1}.modal{padding:18px}.overlay{padding:12px}.semester-credits{grid-template-columns:1fr}}
</style>

