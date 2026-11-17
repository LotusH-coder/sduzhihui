<script setup lang="ts">
import { onMounted, ref } from 'vue'
import AppShell from '../../layouts/AppShell.vue'
import { aiApi } from '../../api'
import type { AiQueryResult, AiTool } from '../../types/api'

const tools = ref<AiTool[]>([])
const activeCode = ref('')
const keyword = ref('')
const loading = ref(false)
const result = ref<AiQueryResult | null>(null)
const error = ref('')
const aiConfigured = ref<boolean | null>(null)

function toast(value: unknown) { uni.showToast({ title: value instanceof Error ? value.message : String(value), icon: 'none' }) }

/** 所有工具都是只读查询：后端不做模型生成，直接返回本人真实数据与来源 */
async function loadTools() {
  try { tools.value = await aiApi.tools() } catch (error) { toast(error) }
}
async function loadStatus() {
  try { aiConfigured.value = (await aiApi.status()).configured } catch { aiConfigured.value = null }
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
    <view class="ai-banner card">
      <text class="eyebrow">能力状态</text>
      <p>{{ aiConfigured === null ? '正在读取 AI 能力状态…' : aiConfigured ? '模型服务已配置；助手当前提供的是只读查询工具，所有回答均来自真实数据。' : '模型服务尚未配置。下方工具为只读查询，直接返回你本人的真实数据与来源，不做模型生成。' }}</p>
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
.ai-banner p{margin:6px 0 0;color:var(--muted);font-size:13px;line-height:1.7}
.tool-grid{display:grid;grid-template-columns:repeat(2,1fr);gap:10px;margin-bottom:14px}
@media (max-width:600px){.tool-grid{grid-template-columns:1fr}}
.tool-card{cursor:pointer;display:grid;gap:6px;padding:14px;border:1px solid var(--line)}
.tool-card.active{border-color:var(--primary);background:#f3f8ff}
.tool-card strong{font-size:14px;color:var(--ink)}
.tool-card p{margin:0;color:#536b8c;font-size:12px;line-height:1.6}
.tool-card small{color:#8a99ad;font-size:11px;line-height:1.5}
.query-panel{display:grid;gap:10px}
.query-row{display:flex;gap:8px}
.query-input{flex:1;height:40px;border:1px solid var(--line);border-radius:10px;background:#fbfcfe;padding:0 11px;font-size:14px;color:var(--ink)}
.query-error{padding:9px 11px;background:#fdf0f0;color:#b34444;border-radius:9px;font-size:12px}
.result-source{padding:8px 11px;background:#eef4ff;border-radius:9px;color:#3a63a3;font-size:12px}
.result-message{color:#7c8ba0;font-size:12px}
.result-empty{padding:18px;text-align:center;color:var(--muted);font-size:13px}
.result-row{display:grid;gap:4px;padding:10px 12px;border-bottom:1px solid var(--line)}
.result-row:last-of-type{border-bottom:none}
.result-row strong{font-size:14px;color:var(--ink);line-height:1.5}
.result-row small{color:#536b8c;font-size:12px;line-height:1.6;word-break:break-all}
.row-tag{color:#3a63a3}
.result-note{color:#8a99ad;font-size:11px}
</style>
