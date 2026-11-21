<script setup lang="ts">
import { onMounted, ref } from 'vue'
import AppShell from '../../layouts/AppShell.vue'
import { aiApi, downloadKnowledge } from '../../api'
import type { AiChatResult, AiStatus, AiTestResult } from '../../api'
import type { AiQueryResult, AiTool } from '../../types/api'

const tools = ref<AiTool[]>([])
const activeCode = ref('')
const keyword = ref('')
const loading = ref(false)
const result = ref<AiQueryResult | null>(null)
const error = ref('')
const aiStatus = ref<AiStatus | null>(null)
const testing = ref(false)
const testResult = ref<AiTestResult | null>(null)
// 模型配置默认收起，通过页面右上角的小机器人图标唤起
const showModel = ref(false)
function toggleModel() {
  showModel.value = !showModel.value
  if (showModel.value) uni.pageScrollTo({ scrollTop: 0, duration: 300 })
}

// ---------- 智能问答 ----------
const SOURCE_LABEL: Record<string, string> = {
  KNOWLEDGE: '知识库', TODO: '待办', SCHEDULE: '日程', INFORMATION: '信息', ACADEMIC: '学业',
}
const question = ref('')
const asking = ref(false)
const chatResult = ref<AiChatResult | null>(null)
const chatError = ref('')

/** 智能问答：后端先检索本人资料，再让模型仅依据片段回答，始终附带来源 */
async function ask() {
  const value = question.value.trim()
  if (!value) { chatError.value = '请输入问题'; return }
  asking.value = true
  chatError.value = ''
  chatResult.value = null
  try { chatResult.value = await aiApi.chat(value) }
  catch (e) { chatError.value = e instanceof Error ? e.message : String(e) }
  finally { asking.value = false }
}

function toast(value: unknown) { uni.showToast({ title: value instanceof Error ? value.message : String(value), icon: 'none' }) }

/** 所有工具都是只读查询：后端不做模型生成，直接返回本人真实数据与来源 */
async function loadTools() {
  try { tools.value = await aiApi.tools() } catch (error) { toast(error) }
}
async function loadStatus() {
  try { aiStatus.value = await aiApi.status() } catch { aiStatus.value = null }
}
/** 发起一次最小对话，验证 DeepSeek 密钥与模型是否可用 */
async function testConnection() {
  testing.value = true
  testResult.value = null
  try { testResult.value = await aiApi.test() }
  catch (e) { toast(e) }
  finally { testing.value = false }
}
async function run(tool: AiTool) {
  activeCode.value = tool.code
  error.value = ''
  loading.value = true
  result.value = null
  try { result.value = await aiApi.invoke(tool.code, keyword.value) }
  catch (e) { error.value = e instanceof Error ? e.message : String(e) }
  finally { loading.value = false }
}
function switchTool(tool: AiTool) {
  activeCode.value = tool.code
  result.value = null
  error.value = ''
  keyword.value = ''
}
onMounted(() => { loadTools(); loadStatus() })
</script>
<template>
  <AppShell active="assistant" title="AI 个人助手" subtitle="通过受控工具读取各模块数据，重要操作始终由你确认。">
    <template #actions>
      <button class="ghost robot-toggle" :class="{ on: showModel }" title="模型配置" aria-label="模型配置" @click="toggleModel">
        <svg class="robot-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <rect x="4" y="7.5" width="16" height="12" rx="4" />
          <path d="M12 3.5v4" />
          <circle cx="12" cy="2.8" r="1.1" fill="currentColor" stroke="none" />
          <circle cx="9.2" cy="13.2" r="1.5" fill="currentColor" stroke="none" />
          <circle cx="14.8" cy="13.2" r="1.5" fill="currentColor" stroke="none" />
          <path d="M9.4 16.6h5.2" />
          <path d="M2.6 12.4v2.8M21.4 12.4v2.8" />
        </svg>
      </button>
    </template>
    <view v-if="showModel" class="ai-banner card">
      <view class="banner-head">
        <view>
          <text class="eyebrow">模型服务</text>
          <p v-if="aiStatus" class="banner-line">
            <text class="chip provider">{{ aiStatus.provider }}</text>
            <text class="chip model">{{ aiStatus.model }}</text>
            <text class="chip" :class="aiStatus.configured ? 'ok' : 'off'">{{ aiStatus.configured ? '已配置' : '未配置' }}</text>
          </p>
          <p v-else class="banner-line">正在读取 AI 能力状态…</p>
        </view>
        <button class="ghost test-button" :disabled="testing" @click="testConnection">{{ testing ? '测试中…' : '测试连接' }}</button>
      </view>
      <p class="banner-desc">{{ aiStatus ? aiStatus.message : '' }}</p>
      <p v-if="testResult" class="test-result" :class="{ fail: !testResult.ok }">
        {{ testResult.ok ? '调用成功' : '调用失败' }} · 耗时 {{ testResult.latencyMs }} ms · {{ testResult.message }}
        <text v-if="testResult.reply">（模型回复：{{ testResult.reply }}）</text>
      </p>
      <p class="banner-desc muted">下方工具为只读查询，直接返回你本人的真实数据与来源，不做模型生成。</p>
    </view>

    <view class="chat-card card">
      <text class="eyebrow">智能问答</text>
      <view class="chat-row">
        <input v-model="question" class="chat-input" placeholder="例如：链表反转怎么实现？我最近有哪些待办？" @keyup.enter="ask" />
        <button class="primary" :disabled="asking" @click="ask">{{ asking ? '思考中…' : '提问' }}</button>
      </view>
      <view v-if="chatError" class="query-error">{{ chatError }}</view>

      <view v-if="chatResult" class="chat-result">
        <p v-if="chatResult.answer" class="answer">{{ chatResult.answer }}</p>
        <p v-else class="answer muted">{{ chatResult.message }}</p>
        <p class="answer-note">
          <template v-if="chatResult.generated && chatResult.sources.length">由 {{ chatResult.provider }} · {{ chatResult.model }} 依据下方来源生成，请以原文为准。</template>
          <template v-else-if="chatResult.generated">由 {{ chatResult.provider }} · {{ chatResult.model }} 生成的通用回答，未在你的资料中找到依据，请注意核对。</template>
          <template v-else>{{ chatResult.message }}</template>
        </p>

        <view v-if="chatResult.sources.length" class="source-list">
          <text class="source-title">来源（{{ chatResult.sources.length }}）</text>
          <view v-for="(source, index) in chatResult.sources" :key="index" class="source-item">
            <view class="source-head">
              <text class="chip type">{{ SOURCE_LABEL[source.type] || source.type }}</text>
              <strong>{{ source.title }}</strong>
            </view>
            <small v-if="source.snippet">{{ source.snippet }}</small>
            <button v-if="source.attachmentId" class="text-button" @click="downloadKnowledge(source.attachmentId)">下载原文</button>
          </view>
        </view>
      </view>
    </view>

    <view class="tool-grid">
      <view v-for="tool in tools" :key="tool.code" class="tool-card card" :class="{ active: activeCode === tool.code }" @click="switchTool(tool)">
        <strong>{{ tool.name }}</strong>
        <p>{{ tool.description }}</p>
        <small>来源：{{ tool.source }}</small>
      </view>
    </view>

    <view v-if="activeCode" class="query-panel card">
      <view class="query-row">
        <input v-model="keyword" class="query-input" :placeholder="activeCode === 'KNOWLEDGE' ? '输入检索关键词（必填）' : '按标题/课程名过滤（可留空）'" @keyup.enter="run(tools.find(t => t.code === activeCode) as AiTool)" />
        <button class="primary" :disabled="loading" @click="run(tools.find(t => t.code === activeCode) as AiTool)">{{ loading ? '查询中…' : '查询' }}</button>
      </view>

      <view v-if="error" class="query-error">{{ error }}</view>

      <template v-if="result">
        <view class="result-source">数据来源：{{ result.source }}</view>
        <view v-if="result.message" class="result-message">{{ result.message }}</view>
        <view v-if="result.items.length === 0" class="result-empty">没有符合条件的记录</view>
        <view v-for="(row, index) in result.items" :key="index" class="result-row">
          <strong>{{ row.primary }}</strong>
          <small v-if="row.secondary">{{ row.secondary }}</small>
          <small v-if="row.tertiary" class="row-tag">{{ row.tertiary }}</small>
        </view>
        <view class="result-note">共 {{ result.count }} 条 · 结果按你的数据实时返回，不含任何模型生成内容</view>
      </template>
    </view>
  </AppShell>
</template>
<style scoped>
.ai-banner{margin-bottom:14px}
/* 右上角小机器人：唤起/收起模型配置 */
.robot-toggle{display:inline-flex;align-items:center;justify-content:center;width:42px;height:42px;padding:0;border-radius:13px;color:var(--muted);transition:color var(--t-fast),background var(--t-fast),border-color var(--t-fast),box-shadow var(--t-fast),transform var(--t-fast)}
.robot-toggle .robot-icon{width:22px;height:22px;display:block}
.robot-toggle:hover{color:var(--primary);border-color:rgba(23,105,224,.35);background:var(--primary-50);transform:translateY(-1px)}
.robot-toggle.on{color:#fff;background:linear-gradient(135deg,var(--primary),#3b8bff);border-color:transparent;box-shadow:0 10px 22px rgba(23,105,224,.28)}
.ai-banner p{margin:6px 0 0;color:var(--muted);font-size: 15px;line-height:1.7}
.banner-head{display:flex;align-items:flex-start;justify-content:space-between;gap:12px}
.banner-line{display:flex;align-items:center;gap:6px;flex-wrap:wrap;margin-top:8px}
.banner-desc{margin-top:8px}
.banner-desc.muted{color:var(--muted);font-size: 14px}
.chip{display:inline-block;padding:2px 8px;border-radius:var(--r-pill);background:var(--primary-soft);color:var(--primary);font-size: 13px;font-weight:600}
.chip.model{background:var(--surface-2);color:var(--ink-2);font-family:'Courier New',monospace}
.chip.ok{background:var(--success-soft);color:var(--success)}
.chip.off{background:var(--surface-2);color:var(--muted)}
.test-button{white-space:nowrap;flex-shrink:0;padding:7px 12px;font-size: 14px;transition:all var(--t-fast)}
.test-result{padding:8px 10px;border-radius:9px;background:var(--success-soft);color:var(--success);font-size: 14px}
.test-result.fail{background:var(--danger-soft);color:var(--danger)}
.chat-card{display:grid;gap:10px;margin-bottom:14px}
.chat-row{display:flex;gap:8px}
.chat-input{flex:1;height:40px;border:1.5px solid var(--line);border-radius:10px;background:var(--surface-2);padding:0 11px;font-size: 16px;color:var(--ink);outline:none;transition:all var(--t-fast)}
.chat-input:focus{border-color:var(--primary-400);background:var(--surface);box-shadow:0 0 0 4px var(--primary-soft)}
.chat-result{display:grid;gap:8px;padding:13px;background:var(--surface-2);border-radius:11px}
.answer{margin:0;color:var(--ink);font-size: 15px;line-height:1.8;white-space:pre-wrap}
.answer.muted{color:var(--ink-2)}
.answer-note{margin:0;color:var(--muted);font-size: 13px;line-height:1.6}
.source-list{display:grid;gap:8px;padding-top:8px;border-top:1px dashed var(--line)}
.source-title{color:var(--muted);font-size: 13px}
.source-item{display:grid;gap:4px;padding:9px 10px;background:var(--surface);border:1px solid var(--line);border-radius:9px;transition:all var(--t-fast)}
.source-item:hover{border-color:var(--primary-400);background:var(--primary-50);transform:translateY(-1px)}
.source-head{display:flex;align-items:center;gap:7px;flex-wrap:wrap}
.source-head strong{font-size: 15px;color:var(--ink);line-height:1.5}
.chip.type{background:var(--primary-soft);color:var(--primary)}
.source-item small{color:var(--ink-2);font-size: 14px;line-height:1.6;word-break:break-all}
.tool-grid{display:grid;grid-template-columns:repeat(2,1fr);gap:10px;margin-bottom:14px}
@media (max-width:600px){.tool-grid{grid-template-columns:1fr}}
.tool-card{cursor:pointer;display:grid;gap:6px;padding:14px;border:1px solid var(--line);transition:all var(--t-fast);border-left:3px solid transparent}
.tool-card:hover{background:var(--primary-50);border-color:var(--primary-400);transform:translateY(-2px)}
.tool-card.active{border-color:var(--primary);background:var(--primary-50);border-left-color:var(--primary);box-shadow:var(--shadow-sm)}
.tool-card strong{font-size: 16px;color:var(--ink)}
.tool-card p{margin:0;color:var(--ink-2);font-size: 14px;line-height:1.6}
.tool-card small{color:var(--muted);font-size: 13px;line-height:1.5}
.query-panel{display:grid;gap:10px}
.query-row{display:flex;gap:8px}
.query-input{flex:1;height:40px;border:1.5px solid var(--line);border-radius:10px;background:var(--surface-2);padding:0 11px;font-size: 16px;color:var(--ink);outline:none;transition:all var(--t-fast)}
.query-input:focus{border-color:var(--primary-400);background:var(--surface);box-shadow:0 0 0 4px var(--primary-soft)}
.query-error{padding:9px 11px;background:var(--danger-soft);color:var(--danger);border-radius:9px;font-size: 14px}
.result-source{padding:8px 11px;background:var(--primary-soft);border-radius:9px;color:var(--primary);font-size: 14px}
.result-message{color:var(--muted);font-size: 14px}
.result-empty{padding:18px;text-align:center;color:var(--muted);font-size: 15px}
.result-row{display:grid;gap:4px;padding:10px 12px;border-bottom:1px solid var(--line);transition:background var(--t-fast);border-left:3px solid transparent}
.result-row:hover{background:var(--primary-50);border-left-color:var(--primary)}
.result-row:last-of-type{border-bottom:none}
.result-row strong{font-size: 16px;color:var(--ink);line-height:1.5}
.result-row small{color:var(--ink-2);font-size: 14px;line-height:1.6;word-break:break-all}
.row-tag{color:var(--primary)}
.result-note{color:var(--muted);font-size: 13px}
</style>

