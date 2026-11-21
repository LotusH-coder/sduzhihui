<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AppShell from '../../layouts/AppShell.vue'
import { dashboardApi } from '../../api'
import type { DashboardView } from '../../types/api'

const data = ref<DashboardView | null>(null)
const loading = ref(true)
const error = ref('')

const openPage = (page: string) => uni.redirectTo({ url: `/pages/${page}/index` })
const today = computed(() => new Date().toLocaleDateString('zh-CN', { month: 'long', day: 'numeric', weekday: 'long' }))
const format = (value?: string) => value ? value.replace('T', ' ').slice(5, 16) : ''

async function load() {
  loading.value = true
  try {
    data.value = await dashboardApi.overview()
    error.value = ''
  } catch (e) {
    error.value = e instanceof Error ? e.message : '首页加载失败'
  } finally {
    loading.value = false
  }
}

const info = computed(() => data.value?.information)
const academic = computed(() => data.value?.academic)
const assessment = computed(() => data.value?.assessment)

const earnedCredits = computed(() => academic.value?.earnedCredits ?? 0)
const requiredCredits = computed(() => academic.value?.requiredCredits ?? 0)
const creditProgress = computed(() => {
  if (!requiredCredits.value) return 0
  return Math.round((earnedCredits.value / requiredCredits.value) * 100)
})
const weightedScore = computed(() => academic.value?.weightedScore != null ? Number(academic.value.weightedScore).toFixed(1) : '--')

const assessmentTotal = computed(() => {
  if (!assessment.value?.calculation) return null
  const c = assessment.value.calculation
  const parts = [c.physicalScore, c.artScore, c.laborScore, c.innovationScore, c.moral?.score].filter(v => v != null).reduce((a, b) => a + Number(b), 0)
  return Number(c.comprehensiveScore) ?? parts
})

const experimentTotal = computed(() => data.value?.experimentTasks ?? 0)
const experimentDone = computed(() => data.value?.experimentDone ?? 0)
const experimentProgress = computed(() => experimentTotal.value ? Math.round((experimentDone.value / experimentTotal.value) * 100) : 0)

const indexedRatio = computed(() => {
  const total = data.value?.knowledgeTotal ?? 0
  if (!total) return 0
  return Math.round(((data.value?.knowledgeIndexed ?? 0) / total) * 100)
})

onMounted(load)
</script>

<template>
<AppShell active="dashboard" title="你好，同学 👋" subtitle="这是你在山大助手的个人总览，所有数字来自真实数据。">
  <template #actions>
    <view class="today-tag"><text class="tag">{{ today }}</text><button v-if="!loading" @click="load">刷新</button></view>
  </template>

  <view v-if="error" class="error card">
    <view><strong>暂时无法连接后端</strong><p>{{ error }}。请确认 MySQL 和 Spring Boot 已启动。</p></view>
    <button @click="load">重试</button>
  </view>

  <view v-else-if="loading" class="loading card">正在汇总各模块数据…</view>

  <template v-else-if="data">
    <!-- 六大模块卡面 -->
    <view class="stats">
      <view class="stat-card cream clickable" @click="openPage('information')">
        <view class="stat-head"><text class="emoji">📬</text><text class="pill amber">信息</text></view>
        <view class="stat-main"><strong>{{ info?.pending ?? 0 }}</strong><small>待处理信息</small></view>
        <view class="stat-sub">
          <text>{{ info?.unread ?? 0 }} 未读</text><text>{{ info?.dueSoon ?? 0 }} 3天内截止</text>
        </view>
      </view>

      <view class="stat-card sky clickable" @click="openPage('calendar')">
        <view class="stat-head"><text class="emoji">📅</text><text class="pill blue">日程</text></view>
        <view class="stat-main"><strong>{{ data.calendarUpcoming7d }}</strong><small>7天内事件</small></view>
        <view class="stat-sub"><text>个人日程 {{ data.calendarPersonalTotal }}</text></view>
      </view>

      <view class="stat-card lilac clickable" @click="openPage('academic')">
        <view class="stat-head"><text class="emoji">📚</text><text class="pill purple">学业</text></view>
        <view class="stat-main"><strong>{{ weightedScore }}</strong><small>加权分</small></view>
        <view class="stat-sub">
          <text>已修 {{ earnedCredits.toFixed(1) }}</text><text>{{ creditProgress }}% 培养方案</text>
        </view>
      </view>

      <view class="stat-card mint clickable" @click="openPage('assessment')">
        <view class="stat-head"><text class="emoji">🏆</text><text class="pill green">综测</text></view>
        <view class="stat-main"><strong>{{ assessmentTotal != null ? assessmentTotal.toFixed(1) : '--' }}</strong><small>{{ assessment ? assessment.academicYear + ' 年度' : '待开启年度' }}</small></view>
        <view class="stat-sub" v-if="assessment">
          <text>学业 {{ assessment.academicScore?.toFixed(1) ?? '--' }}</text>
          <text>身心 {{ assessment.calculation?.physicalScore?.toFixed(1) ?? '--' }}</text>
        </view>
        <view class="stat-sub" v-else><text>先去综测中心选年度</text></view>
      </view>

      <view class="stat-card sky clickable" @click="openPage('experiment')">
        <view class="stat-head"><text class="emoji">🔬</text><text class="pill teal">实验</text></view>
        <view class="stat-main"><strong>{{ data.experimentDone }}/{{ data.experimentTasks }}</strong><small>已完成任务</small></view>
        <view class="stat-sub"><text>{{ data.experimentProjects }} 个项目</text><text>完成度 {{ experimentProgress }}%</text></view>
      </view>

      <view class="stat-card lilac clickable" @click="openPage('knowledge')">
        <view class="stat-head"><text class="emoji">📖</text><text class="pill rose">知识库</text></view>
        <view class="stat-main"><strong>{{ data.knowledgeTotal }}</strong><small>资料与笔记</small></view>
        <view class="stat-sub"><text>已索引 {{ data.knowledgeIndexed }}</text><text>索引率 {{ indexedRatio }}%</text></view>
      </view>
    </view>

    <!-- 三大面板：优先处理 / 近期截止 / 快速入口 -->
    <view class="panels">
      <view class="card panel">
        <view class="panel-head">
          <view><h3>⚡ 优先处理</h3><p>近期截止的信息和日程</p></view>
          <text class="see-all" @click="openPage('calendar')">日程中心 →</text>
        </view>
        <view v-if="!info?.deadlines?.length && data.calendarUpcoming7d === 0" class="empty-line">未来几天没有需要处理的事 🎉</view>
        <view v-for="item in (info?.deadlines || []).slice(0, 5)" :key="'dl-'+item.id" class="deadline" @click="openPage('information')">
          <view class="deadline-date">
            <strong>{{ item.deadlineAt?.replace('T', ' ').slice(5, 10) }}</strong>
            <small>{{ item.deadlineConfirmed === 0 ? '待确认' : '已确认' }}</small>
          </view>
          <view class="deadline-copy">
            <strong>{{ item.title }}</strong>
            <small>{{ item.publisher || item.sourceName || '校园信息' }} · {{ format(item.deadlineAt) }}</small>
          </view>
        </view>
        <view class="quick-links">
          <text @click="openPage('information')">打开信息中心</text>
          <text @click="openPage('calendar')">加入日程</text>
          <text @click="openPage('import')">导入课表</text>
          <text @click="openPage('knowledge')">搜索资料</text>
        </view>
      </view>

      <view class="card panel">
        <view class="panel-head">
          <view><h3>📬 信息概览</h3><p>收件箱最近状态</p></view>
          <text class="see-all" @click="openPage('information')">收件箱 →</text>
        </view>
        <view class="info-stats-grid">
          <view class="info-item"><strong>{{ info?.todayNew ?? 0 }}</strong><span>今日新增</span></view>
          <view class="info-item"><strong>{{ info?.pending ?? 0 }}</strong><span>待处理</span></view>
          <view class="info-item"><strong>{{ info?.unread ?? 0 }}</strong><span>未读</span></view>
          <view class="info-item"><strong>{{ info?.dueSoon ?? 0 }}</strong><span>3天内截止</span></view>
          <view class="info-item"><strong>{{ data.notificationUnread }}</strong><span>通知未读</span></view>
        </view>
        <view class="ai-note" @click="openPage('assistant')">
          <text>✦</text>
          <view>
            <strong>AI 学习助手</strong>
            <small>基于课程、知识资料回答问题，修改前仍需确认。</small>
          </view>
        </view>
      </view>
    </view>

    <!-- 模块导航 -->
    <view class="card modules">
      <view class="panel-head">
        <view><h3>📍 进入各模块</h3><p>点击任一卡片深入查看</p></view>
      </view>
      <view class="module-grid">
        <view v-for="m in [
          ['information', '📬', '信息中心', '通知·活动·截止', (info?.pending ?? 0) + ' 待处理'],
          ['calendar', '📅', '日程中心', '周视图·个人日程', data.calendarUpcoming7d + ' 近期'],
          ['experiment', '🔬', '实验中心', '项目·任务·成果', data.experimentDone + '/' + data.experimentTasks],
          ['academic', '📚', '学业中心', '培养方案·成绩', weightedScore + ' 加权'],
          ['assessment', '🏆', '综测中心', '四类素养·审核', assessment ? assessment.academicYear + ' 年' : '待开启'],
          ['knowledge', '📖', '知识库', '资料·笔记·问答', data.knowledgeTotal + ' 条']
        ]" :key="m[0]" class="module-card" @click="openPage(m[0] as string)">
          <text class="module-emoji">{{ m[1] }}</text>
          <view class="module-copy">
            <strong>{{ m[2] }}</strong>
            <small>{{ m[3] }}</small>
          </view>
          <text class="module-badge">{{ m[4] }}</text>
        </view>
      </view>
    </view>
  </template>
</AppShell>
</template>

<style scoped lang="scss">
.today-tag{display:flex;gap:10px;align-items:center}
.today-tag button{padding:8px 14px;border-radius:10px;border:1.5px solid var(--line);background:var(--surface);color:var(--muted);font-size: 16px;cursor:pointer;transition:all var(--t-fast)}
.today-tag button:hover{border-color:var(--primary-400);color:var(--primary);background:var(--primary-50)}
.error{padding:22px;display:flex;justify-content:space-between;align-items:center;margin-bottom:14px;border-left:4px solid var(--danger);background:linear-gradient(90deg,var(--danger-soft),transparent 70%)}
.error p{margin:6px 0 0;color:var(--muted);font-size: 16px}
.error button{padding:10px 15px;border-radius:10px;background:var(--danger-soft);color:var(--danger);font-size: 16px;cursor:pointer;transition:all var(--t-fast)}
.error button:hover{transform:translateY(-1px);filter:brightness(.96)}
.loading{padding:40px;text-align:center;color:var(--muted);font-size: 16px}

.stats{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:14px;margin-bottom:18px}
.stat-card{position:relative;overflow:hidden;background:var(--surface);border:1px solid rgba(255,255,255,.72);border-radius:16px;padding:18px 20px 14px;display:grid;gap:8px;box-shadow:0 10px 26px rgba(35,68,120,.07);transition:box-shadow var(--t),transform var(--t),border-color var(--t)}
.stat-card.sky{background:linear-gradient(150deg,#e8f3ff,#f7fbff)}
.stat-card.lilac{background:linear-gradient(150deg,#f1ecff,#faf8ff)}
.stat-card.cream{background:linear-gradient(150deg,#fff4df,#fffdf7)}
.stat-card.mint{background:linear-gradient(150deg,#e6f8f0,#f8fffb)}
.stat-card.clickable{cursor:pointer}
.stat-card.clickable:hover{transform:translateY(-3px);box-shadow:var(--shadow-md)}
.stat-head{display:flex;justify-content:space-between;align-items:center}
.stat-head .emoji{position:absolute;right:16px;top:10px;font-size:48px;opacity:.16;pointer-events:none}
.pill{padding:4px 11px;border-radius:var(--r-pill);font-size:13px;font-weight:700;display:inline-flex;align-items:center;gap:6px}
.pill::before{content:'';width:6px;height:6px;border-radius:50%;background:currentColor;opacity:.75}
.pill.amber{background:var(--amber-soft);color:var(--amber)}
.pill.blue{background:var(--primary-soft);color:var(--primary)}
.pill.purple{background:var(--purple-soft);color:var(--purple)}
.pill.green{background:var(--success-soft);color:var(--success)}
.pill.teal{background:var(--teal-soft);color:var(--teal)}
.pill.rose{background:var(--rose-soft);color:var(--rose)}
.stat-main strong{font-size:32px;color:var(--ink);font-weight:800;line-height:1.05;letter-spacing:-.02em}
.stat-main small{font-size:13px;color:var(--muted);display:block;margin-top:4px}
.stat-sub{display:flex;gap:10px;color:var(--muted);font-size:12px;border-top:1px dashed rgba(120,145,180,.28);padding-top:8px}

.panels{display:grid;grid-template-columns:minmax(0,1.6fr) minmax(0,1fr);gap:14px;margin-bottom:14px}
.panel{padding:22px}
.panel-head{display:flex;justify-content:space-between;align-items:center;margin-bottom:16px;gap:10px}
.panel-head h3{margin:0 0 5px;font-size: 18px}
.panel-head p,.see-all{margin:0;color:var(--muted);font-size: 15px;cursor:pointer;transition:color var(--t-fast)}
.see-all:hover{color:var(--primary)}
.deadline{display:flex;gap:12px;align-items:center;padding:12px 10px;border-radius:var(--r-md);cursor:pointer;transition:all var(--t-fast);border-left:3px solid transparent}
.deadline:hover{background:var(--primary-50);transform:translateX(2px)}
.deadline-date{width:56px;text-align:center;background:var(--warning-soft);border-radius:10px;padding:6px 0;flex-shrink:0}
.deadline-date strong,.deadline-date small{display:block}
.deadline-date strong{font-size: 15px;color:var(--warning)}
.deadline-date small{font-size: 13px;color:var(--amber);margin-top:2px}
.deadline-copy{display:grid;gap:4px;min-width:0}
.deadline-copy strong{font-size: 16px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.deadline-copy small{font-size: 14px;color:var(--muted);overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.empty-line{padding:18px 0;color:var(--muted);font-size: 16px;border-top:1px solid var(--line);text-align:center}
.quick-links{display:flex;gap:8px;flex-wrap:wrap;margin-top:14px;padding-top:14px;border-top:1px solid var(--line)}
.quick-links text{padding:7px 12px;border-radius:9px;background:var(--primary-soft);color:var(--primary);font-size: 15px;cursor:pointer;transition:all var(--t-fast)}
.quick-links text:hover{background:var(--primary);color:#fff;transform:translateY(-1px)}

.info-stats-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:10px;margin-bottom:12px}
.info-item{text-align:center;padding:12px 8px;background:var(--surface-2);border-radius:var(--r-md);display:grid;gap:4px;transition:background var(--t-fast)}
.info-item:hover{background:var(--primary-50)}
.info-item strong{font-size: 22px;color:var(--primary);font-weight:800}
.info-item span{font-size: 14px;color:var(--muted)}
.info-stats-grid .info-item:last-child{grid-column:3}

.ai-note{display:flex;gap:11px;align-items:center;margin-top:8px;padding:13px;background:linear-gradient(145deg,var(--primary-soft),var(--primary-50));border-radius:var(--r-md);cursor:pointer;transition:all var(--t-fast)}
.ai-note:hover{transform:translateY(-1px);box-shadow:var(--shadow-md)}
.ai-note>text{font-size: 22px;color:var(--primary)}
.ai-note view{display:grid;gap:3px}
.ai-note strong{font-size: 16px}
.ai-note small{font-size: 14px;color:var(--muted);line-height:1.5}

.modules{padding:22px}
.module-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:12px}
.module-card{padding:16px 18px;border:1px solid var(--line);border-radius:var(--r-md);display:grid;grid-template-columns:auto 1fr auto;gap:12px;align-items:center;cursor:pointer;transition:all var(--t-fast)}
.module-card:hover{background:var(--primary-50);border-color:var(--primary-400);transform:translateY(-2px)}
.module-emoji{font-size: 26px}
.module-copy{display:grid;gap:3px}
.module-copy strong{font-size: 17px;color:var(--ink)}
.module-copy small{color:var(--muted);font-size: 14px}
.module-badge{background:var(--primary-soft);color:var(--primary);padding:4px 10px;border-radius:var(--r-pill);font-size: 14px;font-weight:650;white-space:nowrap}

@media(max-width:1050px){
  .stats{grid-template-columns:repeat(2,1fr)}
  .panels{grid-template-columns:1fr}
  .module-grid{grid-template-columns:repeat(2,1fr)}
}
@media(max-width:600px){
  .stats{grid-template-columns:1fr 1fr}
  .stat-main strong{font-size: 26px}
  .module-grid{grid-template-columns:1fr}
  .info-stats-grid{grid-template-columns:repeat(2,1fr)}
  .info-stats-grid .info-item:last-child{grid-column:auto}
}
</style>

