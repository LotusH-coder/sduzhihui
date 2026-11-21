<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AppShell from '../../layouts/AppShell.vue'
import { courseApi, downloadKnowledge, exportKnowledge, knowledgeApi, uploadKnowledge } from '../../api'
import type { Course, KnowledgeAskResult, KnowledgeCapabilities, KnowledgeDocument, SharedKnowledgeView } from '../../types/api'

type AddMode = 'FILE' | 'IMAGE' | 'NOTE'

interface MetaForm { title: string; content: string; courseId: number | null; semester: string; projectName: string; keywords: string; summary: string }

const loading = ref(false)
const docs = ref<KnowledgeDocument[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const query = ref('')
const courseFilter = ref<number | null>(null)
const typeFilter = ref('')
const statusFilter = ref('')
const courses = ref<Course[]>([])
const tab = ref<'library' | 'ask'>('library')

const addOpen = ref(false)
const addMode = ref<AddMode>('FILE')
const addSaving = ref(false)
const addError = ref('')
const chosenFile = ref<{ path: string; name: string } | null>(null)
const metaForm = ref<MetaForm>(blankMeta())

const editOpen = ref(false)
const editSaving = ref(false)
const editError = ref('')
const editingDoc = ref<KnowledgeDocument | null>(null)
const editForm = ref<MetaForm>(blankMeta())

const detailOpen = ref(false)
const detailLoading = ref(false)
const detailDoc = ref<KnowledgeDocument | null>(null)

const question = ref('')
const asking = ref(false)
const askResult = ref<KnowledgeAskResult | null>(null)

const capabilities = ref<KnowledgeCapabilities | null>(null)
const ocrGuideOpen = ref(false)
const exporting = ref(false)

// ---------- 资料分享 ----------
const shareOpen = ref(false)
const shareDoc = ref<KnowledgeDocument | null>(null)
const shareCode = ref('')
const shareSaving = ref(false)
const sharedLookupOpen = ref(false)
const sharedLookupCode = ref('')
const sharedResult = ref<SharedKnowledgeView | null>(null)
const sharedLoading = ref(false)

/** 打开分享：生成或取回当前有效分享码（后端幂等） */
async function openShare(doc: KnowledgeDocument) {
  shareDoc.value = doc
  shareCode.value = ''
  shareOpen.value = true
  shareSaving.value = true
  try {
    const result = await knowledgeApi.share(doc.id)
    shareCode.value = result.code
  } catch (error) { toast(error); shareOpen.value = false } finally { shareSaving.value = false }
}
async function revokeCurrentShare() {
  if (!shareDoc.value) return
  try {
    await knowledgeApi.revokeShare(shareDoc.value.id)
    shareCode.value = ''
    shareOpen.value = false
    toast('分享已撤销，对方将无法再凭码查看')
  } catch (error) { toast(error) }
}
function copyShareCode() {
  const code = shareCode.value
  if (!code) return
  navigator.clipboard?.writeText(code).then(() => toast('分享码已复制')).catch(() => toast('请手动复制分享码'))
}
async function lookupShared() {
  const code = sharedLookupCode.value.trim()
  if (!code) { toast('请输入分享码'); return }
  sharedLoading.value = true
  try {
    sharedResult.value = await knowledgeApi.sharedView(code)
  } catch (error) { toast(error); sharedResult.value = null } finally { sharedLoading.value = false }
}

function blankMeta(): MetaForm { return { title: '', content: '', courseId: null, semester: '', projectName: '', keywords: '', summary: '' } }
function toast(value: unknown) { uni.showToast({ title: value instanceof Error ? value.message : String(value), icon: 'none' }) }
function metaPayload(form: MetaForm) {
  return {
    title: form.title.trim() || undefined,
    courseId: form.courseId ?? undefined,
    semester: form.semester.trim() || undefined,
    projectName: form.projectName.trim() || undefined,
    keywords: form.keywords.trim() || undefined,
    summary: form.summary.trim() || undefined,
  }
}

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / size.value)))
const stats = computed(() => {
  const indexed = docs.value.filter(doc => doc.indexStatus === 'INDEXED').length
  const failed = docs.value.filter(doc => doc.indexStatus === 'FAILED').length
  const archived = docs.value.filter(doc => doc.indexStatus === 'ARCHIVED_ONLY').length
  return { indexed, failed, archived }
})

function statusLabel(doc: KnowledgeDocument) {
  if (doc.indexStatus === 'INDEXED') return '已索引'
  if (doc.indexStatus === 'FAILED') return '提取失败'
  if (doc.indexStatus === 'ARCHIVED_ONLY') return '仅存档'
  return '待处理'
}
function typeLabel(doc: KnowledgeDocument) { return doc.docType === 'NOTE' ? '笔记' : '文件' }

async function refresh() {
  loading.value = true
  try {
    const data = await knowledgeApi.list({
      query: query.value.trim() || undefined,
      courseId: courseFilter.value ?? undefined,
      docType: typeFilter.value || undefined,
      indexStatus: statusFilter.value || undefined,
      page: page.value,
      size: size.value,
    })
    docs.value = data.records || []
    total.value = data.total
    if (page.value > totalPages.value) { page.value = totalPages.value; await refresh() }
  } catch (error) { toast(error) } finally { loading.value = false }
}
function applyFilters() { page.value = 1; refresh() }
function clearFilters() { query.value = ''; courseFilter.value = null; typeFilter.value = ''; statusFilter.value = ''; applyFilters() }
async function goPage(delta: number) {
  const next = page.value + delta
  if (next < 1 || next > totalPages.value) return
  page.value = next
  await refresh()
}

// ---------- 添加资料 ----------
function openAdd(mode: AddMode) {
  addMode.value = mode
  metaForm.value = blankMeta()
  chosenFile.value = null
  addError.value = ''
  addOpen.value = true
}
function pickDocument(): Promise<{ path: string; name: string }> {
  return new Promise((resolve, reject) => uni.chooseFile({ count: 1, extension: ['pdf', 'txt', 'md', 'doc', 'docx', 'ppt', 'pptx', 'xls', 'xlsx'], success: (r) => {
    const files = Array.isArray(r.tempFiles) ? r.tempFiles : [r.tempFiles]
    const file = files[0] as { path: string; name?: string }
    resolve({ path: file.path, name: file.name || file.path.split('/').pop() || '未命名文件' })
  }, fail: reject }))
}
function pickImage(): Promise<{ path: string; name: string }> {
  return new Promise((resolve, reject) => uni.chooseImage({ count: 1, success: (r) => {
    const path = r.tempFilePaths[0]
    resolve({ path, name: path.split('/').pop() || '图片' })
  }, fail: reject }))
}
async function chooseFile(mode: AddMode) {
  try {
    chosenFile.value = mode === 'IMAGE' ? await pickImage() : await pickDocument()
    if (!metaForm.value.title) metaForm.value.title = chosenFile.value.name.replace(/\.[^.]+$/, '')
    addError.value = ''
  } catch { /* 用户取消选择 */ }
}
async function submitAdd() {
  addSaving.value = true
  addError.value = ''
  try {
    if (addMode.value === 'NOTE') {
      if (!metaForm.value.content.trim()) { addError.value = '请输入笔记内容'; return }
      await knowledgeApi.createNote({ ...metaPayload(metaForm.value), content: metaForm.value.content })
    } else {
      if (!chosenFile.value) { addError.value = addMode.value === 'IMAGE' ? '请先选择图片' : '请先选择文件'; return }
      await uploadKnowledge(chosenFile.value.path, metaPayload(metaForm.value))
    }
    addOpen.value = false
    page.value = 1
    await refresh()
    toast(addMode.value === 'NOTE' ? '笔记已入库' : '资料已入库')
  } catch (error) { addError.value = error instanceof Error ? error.message : '保存失败' } finally { addSaving.value = false }
}

// ---------- 编辑 / 详情 / 删除 ----------
function openEdit(doc: KnowledgeDocument) {
  editingDoc.value = doc
  editForm.value = {
    title: doc.title, content: '', courseId: doc.courseId ?? null, semester: doc.semester || '',
    projectName: doc.projectName || '', keywords: (doc.keywords || []).join('，'), summary: doc.summary || '',
  }
  editError.value = ''
  editOpen.value = true
}
async function submitEdit() {
  if (!editingDoc.value) return
  editSaving.value = true
  editError.value = ''
  try {
    await knowledgeApi.update(editingDoc.value.id, metaPayload(editForm.value))
    editOpen.value = false
    await refresh()
    toast('元数据已更新')
  } catch (error) { editError.value = error instanceof Error ? error.message : '更新失败' } finally { editSaving.value = false }
}
async function openDetail(doc: KnowledgeDocument) {
  detailOpen.value = true
  detailLoading.value = true
  detailDoc.value = null
  try { detailDoc.value = await knowledgeApi.detail(doc.id) } catch (error) { toast(error); detailOpen.value = false } finally { detailLoading.value = false }
}
async function removeDoc(doc: KnowledgeDocument) {
  uni.showModal({
    title: '删除确认', content: `确定删除「${doc.title}」这条资料吗？`,
    success: async (res) => {
      if (!res.confirm) return
      try { await knowledgeApi.remove(doc.id); await refresh(); toast('已删除') } catch (error) { toast(error) }
    },
  })
}
async function reindexDoc(doc: KnowledgeDocument) {
  try { await knowledgeApi.reindex(doc.id); await refresh(); toast('已重新提取正文') } catch (error) { toast(error) }
}
async function download(doc: KnowledgeDocument) {
  try { await downloadKnowledge(doc.attachmentId); toast('已开始下载') } catch (error) { toast(error) }
}

// ---------- 问答 ----------
async function doAsk() {
  if (!question.value.trim()) { toast('请输入问题'); return }
  asking.value = true
  try { askResult.value = await knowledgeApi.ask(question.value.trim()) } catch (error) { toast(error) } finally { asking.value = false }
}

// ---------- 导出 / OCR 引导 ----------
async function doExport() {
  exporting.value = true
  try {
    await exportKnowledge({
      query: query.value.trim() || undefined,
      courseId: courseFilter.value ?? undefined,
      docType: typeFilter.value || undefined,
      indexStatus: statusFilter.value || undefined,
    })
    toast('已开始导出 Excel')
  } catch (error) { toast(error) } finally { exporting.value = false }
}
function openOcrGuide() { ocrGuideOpen.value = true }

onMounted(async () => {
  await refresh()
  try { courses.value = await courseApi.list() } catch { /* 课程列表失败不阻塞页面 */ }
  try { capabilities.value = await knowledgeApi.capabilities() } catch { /* 能力探测失败不阻塞页面 */ }
})
</script>

<template>
<AppShell active="knowledge" title="个人学习知识库" subtitle="按课程、学期和项目沉淀学习资料；全文检索与问答只引用你上传的真实内容，不编造答案。">
  <template #actions>
    <button class="ghost head-button" @click="openAdd('NOTE')">写笔记</button>
    <button class="primary head-button" @click="openAdd('FILE')">＋ 上传资料</button>
  </template>

  <view class="card hero">
    <view class="hero-main">
      <text class="eyebrow">知识库资料</text>
      <view class="score-line"><strong>{{ total }}</strong><text>份资料</text></view>
      <view class="hero-meta">
        <text>本页已索引 {{ stats.indexed }} · 提取失败 {{ stats.failed }} · 仅存档 {{ stats.archived }}</text>
      </view>
      <p>PDF / TXT / Markdown 会提取正文并建立中文全文索引；图片需要本机 OCR 配置；docx、pptx 等类型仅存档，可按标题、关键词与摘要检索。</p>
    </view>
    <view class="hero-side">
      <text class="small-label">检索式问答</text>
      <strong class="version">只引用真实来源</strong>
      <small>提问将检索你的资料并返回命中的原文片段与附件出处，未命中时如实告知。</small>
      <button class="ghost rules-button" @click="tab = 'ask'">去提问</button>
    </view>
  </view>

  <view class="tab-bar">
    <button class="tab" :class="{ active: tab === 'library' }" @click="tab = 'library'">资料库</button>
    <button class="tab" :class="{ active: tab === 'ask' }" @click="tab = 'ask'">智能问答</button>
  </view>

  <view v-if="tab === 'library'" class="card list-panel">
    <view v-if="capabilities" class="cap-strip" :class="{ off: !capabilities.ocr.configured }">
      <view class="cap-copy">
        <strong>图片 OCR：{{ capabilities.ocr.configured ? '已启用' : '未配置' }}</strong>
        <small>{{ capabilities.ocr.message }}<template v-if="capabilities.ocr.configured"> · 语言 {{ capabilities.ocr.language }}</template></small>
      </view>
      <button class="ghost cap-button" @click="openOcrGuide">{{ capabilities.ocr.configured ? '查看识别说明' : '查看配置引导' }}</button>
    </view>
    <view class="filter-row">
      <input v-model="query" class="search-input" placeholder="搜索标题、正文、关键词、摘要…" @keyup.enter="applyFilters" />
      <button class="primary" @click="applyFilters">搜索</button>
      <button class="ghost" @click="sharedLookupOpen = true; sharedResult = null; sharedLookupCode = ''">凭码查看</button>
      <select v-model="courseFilter" class="filter-select" @change="applyFilters">
        <option :value="null">全部课程</option>
        <option v-for="course in courses" :key="course.id" :value="course.id">{{ course.courseName }}</option>
      </select>
      <select v-model="typeFilter" class="filter-select" @change="applyFilters">
        <option value="">全部类型</option>
        <option value="FILE">文件</option>
        <option value="NOTE">笔记</option>
      </select>
      <select v-model="statusFilter" class="filter-select" @change="applyFilters">
        <option value="">全部状态</option>
        <option value="INDEXED">已索引</option>
        <option value="FAILED">提取失败</option>
        <option value="ARCHIVED_ONLY">仅存档</option>
      </select>
      <button class="ghost" @click="clearFilters">重置</button>
      <button class="ghost export-button" :disabled="exporting" @click="doExport">{{ exporting ? '导出中…' : '导出 Excel' }}</button>
    </view>

    <view v-if="!docs.length && !loading" class="empty">
      <strong>还没有匹配的资料</strong>
      <p>点击右上角「上传资料」或「写笔记」，把课件、实验要求和课堂笔记沉淀到这里。</p>
    </view>

    <view v-for="doc in docs" :key="doc.id" class="doc-card">
      <view class="doc-head">
        <view class="doc-badges">
          <text class="badge type">{{ typeLabel(doc) }}</text>
          <text class="badge" :class="doc.indexStatus.toLowerCase()">{{ statusLabel(doc) }}</text>
        </view>
        <view class="row-actions">
          <button class="text-button" @click="openDetail(doc)">预览</button>
          <button class="text-button" @click="download(doc)">下载</button>
          <button class="text-button" @click="openEdit(doc)">编辑</button>
          <button v-if="doc.indexStatus !== 'INDEXED' && doc.docType === 'FILE'" class="text-button" @click="reindexDoc(doc)">重建索引</button>
          <button class="text-button" @click="openShare(doc)">分享</button>
          <button class="text-button delete" @click="removeDoc(doc)">删除</button>
        </view>
      </view>
      <strong class="doc-title">{{ doc.title }}</strong>
      <view class="doc-meta">
        <text v-if="doc.courseName">{{ doc.courseName }}</text>
        <text v-if="doc.semester">{{ doc.semester }}</text>
        <text v-if="doc.projectName">{{ doc.projectName }}</text>
        <text v-if="doc.originalName">{{ doc.originalName }}</text>
      </view>
      <p v-if="doc.summary" class="doc-summary">{{ doc.summary }}</p>
      <p v-if="doc.snippet" class="doc-snippet">{{ doc.snippet }}</p>
      <view v-if="doc.keywords?.length" class="chip-row">
        <text v-for="keyword in doc.keywords" :key="keyword" class="chip">{{ keyword }}</text>
      </view>
    </view>

    <view v-if="total > size" class="pager">
      <button class="ghost" :disabled="page <= 1" @click="goPage(-1)">上一页</button>
      <text>第 {{ page }} / {{ totalPages }} 页 · 共 {{ total }} 份</text>
      <button class="ghost" :disabled="page >= totalPages" @click="goPage(1)">下一页</button>
    </view>
  </view>

  <view v-else class="card ask-panel">
    <view class="panel-head"><view><h3>检索式问答</h3><p>只检索你上传的资料并返回原文片段与来源附件，不做 AI 生成，未命中时如实提示。</p></view></view>
    <view class="ask-input-row">
      <textarea v-model="question" rows="2" placeholder="例如：实验二的提交要求是什么？" />
      <button class="primary" :disabled="asking" @click="doAsk">{{ asking ? '检索中…' : '提问' }}</button>
    </view>
    <view v-if="askResult" class="ask-result">
      <view class="ask-message" :class="{ miss: !askResult.answered }">{{ askResult.message }}</view>
      <view v-for="(source, index) in askResult.sources" :key="source.documentId" class="doc-card source-card">
        <view class="doc-head">
          <view class="doc-badges"><text class="badge index">来源 {{ index + 1 }}</text></view>
          <view class="row-actions">
            <button v-if="source.attachmentId" class="text-button" @click="download({ attachmentId: source.attachmentId } as KnowledgeDocument)">下载原文</button>
          </view>
        </view>
        <strong class="doc-title">{{ source.title }}</strong>
        <p class="doc-snippet">{{ source.snippet }}</p>
      </view>
    </view>
  </view>

  <view v-if="addOpen" class="overlay" @click.self="addOpen = false">
    <view class="modal card">
      <view class="panel-head">
        <view><h3>添加资料</h3><p>PDF / TXT / MD 自动提取正文；图片需本机 OCR；docx 等仅存档。元数据随时可改。</p></view>
        <text class="close" @click="addOpen = false">×</text>
      </view>
      <view class="mode-row">
        <button class="flag" :class="{ active: addMode === 'FILE' }" @click="addMode = 'FILE'">上传文件</button>
        <button class="flag" :class="{ active: addMode === 'IMAGE' }" @click="addMode = 'IMAGE'">上传图片</button>
        <button class="flag" :class="{ active: addMode === 'NOTE' }" @click="addMode = 'NOTE'">文本笔记</button>
      </view>
      <view v-if="addMode !== 'NOTE'" class="pick-row">
        <button class="ghost" @click="chooseFile(addMode)">{{ chosenFile ? '重新选择' : addMode === 'IMAGE' ? '选择图片' : '选择文件' }}</button>
        <text v-if="chosenFile" class="picked-name">{{ chosenFile.name }}</text>
        <text v-else class="picked-name muted">支持 pdf / txt / md / docx / pptx / xlsx，图片需 OCR 配置</text>
      </view>
      <view v-if="addMode === 'IMAGE' && capabilities && !capabilities.ocr.configured" class="ocr-warning">
        <view class="warning-copy">
          <strong>图片识别尚未启用</strong>
          <p>当前上传的图片只会存档，不会提取正文参与检索。按引导配置本机 OCR 后，可对这条资料点「重建索引」补全内容。</p>
        </view>
        <button class="ghost" @click="openOcrGuide">查看配置引导</button>
      </view>
      <view class="form-grid">
        <label class="full">标题<input v-model="metaForm.title" placeholder="默认取文件名" /></label>
        <label>关联课程
          <select v-model="metaForm.courseId">
            <option :value="null">不关联</option>
            <option v-for="course in courses" :key="course.id" :value="course.id">{{ course.courseName }}</option>
          </select>
        </label>
        <label>学期<input v-model="metaForm.semester" placeholder="如 2026-2027-1" /></label>
        <label>项目 / 实验名<input v-model="metaForm.projectName" placeholder="如 实验二 OOAD 建模" /></label>
        <label>关键词<input v-model="metaForm.keywords" placeholder="逗号分隔，最多10个" /></label>
        <label class="full">摘要<textarea v-model="metaForm.summary" rows="2" placeholder="一句话说明这份资料是什么" /></label>
        <label v-if="addMode === 'NOTE'" class="full">笔记内容<textarea v-model="metaForm.content" rows="8" placeholder="粘贴课堂笔记、实验记录等正文内容" /></label>
      </view>
      <view v-if="addError" class="error-line">{{ addError }}</view>
      <view class="modal-actions"><button class="ghost" @click="addOpen = false">取消</button><button class="primary" :disabled="addSaving" @click="submitAdd">{{ addSaving ? '保存中…' : '保存到知识库' }}</button></view>
    </view>
  </view>

  <view v-if="editOpen" class="overlay" @click.self="editOpen = false">
    <view class="modal card">
      <view class="panel-head">
        <view><h3>编辑元数据</h3><p>正文与附件不变，仅调整分类与检索信息。</p></view>
        <text class="close" @click="editOpen = false">×</text>
      </view>
      <view class="form-grid">
        <label class="full">标题<input v-model="editForm.title" /></label>
        <label>关联课程
          <select v-model="editForm.courseId">
            <option :value="null">不关联</option>
            <option v-for="course in courses" :key="course.id" :value="course.id">{{ course.courseName }}</option>
          </select>
        </label>
        <label>学期<input v-model="editForm.semester" /></label>
        <label>项目 / 实验名<input v-model="editForm.projectName" /></label>
        <label>关键词<input v-model="editForm.keywords" placeholder="逗号分隔，最多10个" /></label>
        <label class="full">摘要<textarea v-model="editForm.summary" rows="3" /></label>
      </view>
      <view v-if="editError" class="error-line">{{ editError }}</view>
      <view class="modal-actions"><button class="ghost" @click="editOpen = false">取消</button><button class="primary" :disabled="editSaving" @click="submitEdit">{{ editSaving ? '保存中…' : '保存修改' }}</button></view>
    </view>
  </view>

  <view v-if="detailOpen" class="overlay" @click.self="detailOpen = false">
    <view class="modal card">
      <view class="panel-head">
        <view><h3>{{ detailDoc?.title || '资料预览' }}</h3><p v-if="detailDoc">{{ detailDoc.statusMessage }}</p></view>
        <text class="close" @click="detailOpen = false">×</text>
      </view>
      <view v-if="detailLoading" class="empty"><p>正在读取正文…</p></view>
      <view v-else-if="detailDoc" class="detail-body">
        <view class="doc-meta">
          <text v-if="detailDoc.courseName">{{ detailDoc.courseName }}</text>
          <text v-if="detailDoc.semester">{{ detailDoc.semester }}</text>
          <text v-if="detailDoc.originalName">{{ detailDoc.originalName }}</text>
        </view>
        <p v-if="detailDoc.preview" class="preview-text">{{ detailDoc.preview }}</p>
        <p v-else class="doc-snippet">该资料暂无可预览正文（仅存档或提取失败）。</p>
        <view class="modal-actions">
          <button class="ghost" @click="download(detailDoc)">下载附件</button>
          <button class="primary" @click="detailOpen = false; openEdit(detailDoc)">编辑元数据</button>
        </view>
      </view>
    </view>
  </view>

  <view v-if="ocrGuideOpen" class="overlay" @click.self="ocrGuideOpen = false">
    <view class="modal card">
      <view class="panel-head">
        <view>
          <h3>图片 OCR 配置引导</h3>
          <p v-if="capabilities">{{ capabilities.ocr.configured ? '本机 OCR 已启用，可直接上传图片提取正文。' : '按以下步骤在运行后端的电脑上配置本地 Tesseract OCR。' }}</p>
        </view>
        <text class="close" @click="ocrGuideOpen = false">×</text>
      </view>

      <view v-if="capabilities" class="guide-status" :class="{ on: capabilities.ocr.configured }">
        <text class="status-dot"></text>
        <text>{{ capabilities.ocr.configured ? '当前状态：已启用' : '当前状态：未配置' }}</text>
        <text v-if="capabilities.ocr.configured" class="status-extra">语言 {{ capabilities.ocr.language }}</text>
      </view>

      <view v-if="capabilities && !capabilities.ocr.configured" class="guide-block">
        <strong>配置步骤</strong>
        <view v-for="(step, index) in capabilities.ocrSetupSteps" :key="index" class="guide-step">
          <text class="step-no">{{ index + 1 }}</text>
          <text class="step-text">{{ step }}</text>
        </view>
      </view>

      <view v-if="capabilities" class="guide-grid">
        <view class="guide-card">
          <strong>自动提取正文</strong>
          <text v-for="type in capabilities.supportedExtract" :key="type">{{ type }}</text>
        </view>
        <view class="guide-card">
          <strong>需要 OCR</strong>
          <text v-for="type in capabilities.ocrNeededTypes" :key="type">{{ type }}</text>
        </view>
        <view class="guide-card">
          <strong>仅存档（按标题/关键词检索）</strong>
          <text v-for="type in capabilities.archiveOnlyTypes" :key="type">{{ type }}</text>
        </view>
      </view>

      <view class="guide-note">
        说明：OCR 在本机执行，资料不会上传到第三方；配置完成后，对已标记「提取失败」的图片资料点「重建索引」即可补全正文。未配置时图片仍可正常上传存档。
      </view>
      <view class="modal-actions">
        <button class="primary" @click="ocrGuideOpen = false">知道了</button>
      </view>
    </view>
  </view>

  <!-- 分享资料：生成/查看分享码 -->
  <view v-if="shareOpen" class="overlay" @click.self="shareOpen = false">
    <view class="modal share-modal">
      <view class="panel-head">
        <view><h3>分享资料</h3><p>{{ shareDoc?.title || '' }}</p></view>
        <text class="close" @click="shareOpen = false">×</text>
      </view>
      <view v-if="shareSaving" class="share-loading">正在生成分享码…</view>
      <template v-else-if="shareCode">
        <view class="share-code-box">
          <text class="share-code">{{ shareCode }}</text>
          <button class="ghost" @click="copyShareCode">复制</button>
        </view>
        <p class="share-note">把分享码告诉同学，对方在知识库点「凭码查看」即可浏览该资料的摘要与要点片段；仅分享摘要，不含全文与附件。</p>
        <view class="modal-actions">
          <button class="ghost" @click="revokeCurrentShare">撤销分享</button>
          <button class="primary" @click="shareOpen = false">完成</button>
        </view>
      </template>
    </view>
  </view>

  <!-- 凭码查看：输入他人分享码浏览资料摘要 -->
  <view v-if="sharedLookupOpen" class="overlay" @click.self="sharedLookupOpen = false">
    <view class="modal share-modal">
      <view class="panel-head">
        <view><h3>凭码查看</h3><p>输入同学分享的资料码，查看摘要与要点片段。</p></view>
        <text class="close" @click="sharedLookupOpen = false">×</text>
      </view>
      <view class="lookup-row">
        <input v-model="sharedLookupCode" placeholder="分享码，例如 K7M2PQ9A" @keyup.enter="lookupShared" />
        <button class="primary" :disabled="sharedLoading" @click="lookupShared">{{ sharedLoading ? '查询中…' : '查看' }}</button>
      </view>
      <view v-if="sharedResult" class="shared-view">
        <view class="shared-head">
          <text class="badge type">{{ sharedResult.docType }}</text>
          <strong>{{ sharedResult.title }}</strong>
        </view>
        <small class="shared-owner">{{ sharedResult.ownerName || '同学' }} 分享</small>
        <p v-if="sharedResult.summary" class="doc-summary">{{ sharedResult.summary }}</p>
        <p v-if="sharedResult.snippet" class="doc-snippet">{{ sharedResult.snippet }}</p>
        <view v-if="sharedResult.keywords?.length" class="chip-row">
          <text v-for="keyword in sharedResult.keywords" :key="keyword" class="chip">{{ keyword }}</text>
        </view>
      </view>
    </view>
  </view>
</AppShell>
</template>

<style scoped lang="scss">
button{font-size: 16px;font-weight:650;padding:10px 15px;border-radius:11px;cursor:pointer;transition:all var(--t-fast);border:1px solid transparent}button.primary{background:var(--primary);color:#fff;box-shadow:var(--shadow-primary)}button.primary:hover{background:var(--primary-600);transform:translateY(-1px)}button.ghost{background:var(--primary-soft);color:var(--primary)}button.ghost:hover{background:var(--primary);color:#fff}button:disabled{opacity:.55;cursor:not-allowed}.head-button{white-space:nowrap}
.hero{padding:24px;display:grid;grid-template-columns:minmax(0,1fr) 300px;gap:28px;align-items:center;border-top:3px solid var(--primary)}.score-line{display:flex;align-items:baseline;gap:7px;margin:6px 0 10px}.score-line strong{font-size: 46px;line-height:1.05;color:var(--primary)}.score-line text{font-size: 17px;color:var(--muted)}.hero-meta{display:flex;flex-wrap:wrap;gap:8px 18px;color:var(--ink-2);font-size: 15px}.hero-main p{margin:10px 0 0;color:var(--muted);font-size: 15px;line-height:1.7}.eyebrow{font-size: 14px;color:var(--muted);letter-spacing:.04em}.hero-side{padding:17px;background:linear-gradient(145deg,var(--primary-soft),var(--primary-50));border-radius:16px;display:grid;gap:5px}.small-label{font-size: 14px;color:var(--muted);letter-spacing:.04em}.hero-side .version{font-size: 17px;color:var(--ink)}.hero-side small{font-size: 14px;color:var(--muted);line-height:1.6}.rules-button{margin-top:7px;padding:8px 12px;font-size: 15px}
.tab-bar{display:flex;gap:8px;margin:15px 0 0}.tab{background:var(--surface-2);color:var(--muted);font-size: 16px;transition:all var(--t-fast)}.tab:hover{border-color:var(--primary-400);color:var(--primary)}.tab.active{background:var(--primary);color:#fff;box-shadow:0 4px 12px rgba(23,105,224,.28)}
.list-panel,.ask-panel{margin-top:15px;padding:20px}.panel-head{display:flex;justify-content:space-between;align-items:flex-start;gap:12px;margin-bottom:15px}.panel-head h3{margin:0 0 5px;font-size: 17px}.panel-head p{margin:0;color:var(--muted);font-size: 15px;line-height:1.65}
.cap-strip{display:flex;justify-content:space-between;align-items:center;gap:14px;padding:12px 14px;margin-bottom:14px;border-radius:12px;background:var(--success-soft);border-left:4px solid var(--success)}
.cap-strip.off{background:var(--warning-soft);border-left-color:var(--warning)}
.cap-copy{display:grid;gap:4px;min-width:0}.cap-copy strong{font-size: 16px;color:var(--ink)}.cap-copy small{font-size: 15px;color:var(--muted);line-height:1.55}
.cap-button{white-space:nowrap;padding:8px 12px;font-size: 15px}
.share-modal{width:min(520px,100%)}.share-loading{padding:26px 0;text-align:center;color:var(--muted);font-size: 15px}
.share-code-box{display:flex;align-items:center;justify-content:center;gap:12px;padding:16px;background:var(--primary-soft);border-radius:12px}
.share-code{font-size: 26px;font-weight:750;letter-spacing:.18em;color:var(--primary);font-family:'Courier New',monospace}
.share-note{margin:12px 0 0;color:var(--muted);font-size: 14px;line-height:1.7}
.lookup-row{display:flex;gap:8px}.lookup-row input{flex:1;height:40px;border:1.5px solid var(--line);border-radius:10px;background:var(--surface-2);padding:0 11px;font-size: 16px;color:var(--ink);outline:none;transition:all var(--t-fast)}.lookup-row input:focus{border-color:var(--primary-400);background:var(--surface);box-shadow:0 0 0 4px var(--primary-soft)}
.shared-view{display:grid;gap:8px;padding:14px;background:var(--surface-2);border-radius:11px;margin-top:12px}
.shared-head{display:flex;align-items:center;gap:8px}.shared-head strong{font-size: 17px;color:var(--ink);line-height:1.5}
.shared-owner{color:var(--muted);font-size: 13px}
.shared-view .doc-summary,.shared-view .doc-snippet{margin:0;color:var(--ink-2);font-size: 14px;line-height:1.7;word-break:break-all}
.export-button{white-space:nowrap}
.filter-row{display:flex;flex-wrap:wrap;gap:9px;align-items:center;margin-bottom:15px}.search-input{flex:1;min-width:200px;height:40px;border:1.5px solid var(--line);border-radius:10px;background:var(--surface-2);padding:0 12px;color:var(--ink);font-size: 16px;outline:none;transition:all var(--t-fast)}.search-input:focus{border-color:var(--primary-400);background:var(--surface);box-shadow:0 0 0 4px var(--primary-soft)}.filter-select{height:40px;border:1.5px solid var(--line);border-radius:10px;background:var(--surface-2);color:var(--ink);font-size: 15px;padding:0 8px;max-width:160px;outline:none;transition:all var(--t-fast)}.filter-select:focus{border-color:var(--primary-400);background:var(--surface);box-shadow:0 0 0 4px var(--primary-soft)}
.empty{padding:40px 16px;text-align:center;color:var(--muted)}.empty strong{display:block;color:var(--ink);margin-bottom:7px;font-size: 18px}.empty p{font-size: 16px;line-height:1.7;margin:0}
.doc-card{padding:15px 4px;border-top:1px solid var(--line);transition:background var(--t-fast)}.doc-card:hover{background:var(--primary-50)}.doc-card:first-of-type{border-top:0}.doc-head{display:flex;justify-content:space-between;align-items:center;gap:10px}.doc-badges{display:flex;gap:6px}.badge{padding:4px 9px;border-radius:var(--r-pill);font-size: 14px;background:var(--surface-2);color:var(--muted)}.badge.type{background:var(--primary-soft);color:var(--primary)}.badge.indexed{background:var(--success-soft);color:var(--success)}.badge.failed{background:var(--danger-soft);color:var(--danger)}.badge.archived_only{background:var(--surface-2);color:var(--muted)}.badge.pending{background:var(--warning-soft);color:var(--warning)}
.doc-title{display:block;margin-top:9px;font-size: 17px;color:var(--ink);line-height:1.5}.doc-meta{display:flex;flex-wrap:wrap;gap:5px 14px;margin-top:6px;color:var(--muted);font-size: 14px}.doc-summary{margin:8px 0 0;color:var(--ink-2);font-size: 16px;line-height:1.7}.doc-snippet{margin:8px 0 0;color:var(--ink-2);font-size: 15px;line-height:1.75;background:var(--surface-2);border-radius:9px;padding:10px 12px}.chip-row{display:flex;flex-wrap:wrap;gap:6px;margin-top:9px}.chip{padding:4px 10px;background:var(--primary-soft);color:var(--primary);border-radius:var(--r-pill);font-size: 14px}
.row-actions{display:flex;gap:4px;flex-shrink:0}.text-button{padding:6px 8px;background:transparent;color:var(--primary);font-size: 15px;transition:all var(--t-fast)}.text-button:hover{transform:translateY(-1px)}.text-button.delete{color:var(--danger)}
.pager{display:flex;justify-content:center;align-items:center;gap:14px;margin-top:16px;color:var(--muted);font-size: 15px}
.ask-input-row{display:grid;grid-template-columns:minmax(0,1fr) auto;gap:10px;align-items:end}.ask-input-row textarea{border:1.5px solid var(--line);border-radius:10px;background:var(--surface-2);padding:10px 12px;color:var(--ink);font-size: 16px;resize:vertical;font-family:inherit;outline:none;transition:all var(--t-fast)}.ask-input-row textarea:focus{border-color:var(--primary-400);background:var(--surface);box-shadow:0 0 0 4px var(--primary-soft)}
.ask-result{margin-top:15px}.ask-message{padding:12px 14px;background:var(--primary-soft);color:var(--primary);border-radius:10px;font-size: 16px;line-height:1.7}.ask-message.miss{background:var(--surface-2);color:var(--muted)}.source-card{border-top:1px dashed var(--line-soft)}
.mode-row{display:flex;gap:8px;margin-bottom:13px}.flag{background:var(--surface-2);color:var(--muted);font-size: 15px;transition:all var(--t-fast)}.flag:hover{border-color:var(--primary-400)}.flag.active{background:var(--success-soft);color:var(--success)}
.pick-row{display:flex;align-items:center;gap:10px;margin-bottom:13px;flex-wrap:wrap}.picked-name{font-size: 15px;color:var(--ink)}.picked-name.muted{color:var(--muted)}
.ocr-warning{display:flex;justify-content:space-between;align-items:center;gap:14px;padding:12px 14px;margin-bottom:13px;background:var(--warning-soft);border-left:4px solid var(--warning);border-radius:11px}
.warning-copy{display:grid;gap:4px;min-width:0}.warning-copy strong{font-size: 16px;color:var(--amber)}.warning-copy p{margin:0;font-size: 15px;color:var(--amber);line-height:1.6}
.ocr-warning button{white-space:nowrap;padding:8px 12px;font-size: 15px;background:var(--surface);color:var(--amber);border:1px solid var(--warning-soft)}.ocr-warning button:hover{background:var(--warning-soft)}
.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:12px}.form-grid label{display:grid;gap:6px;color:var(--muted);font-size: 15px}.form-grid label.full{grid-column:1/-1}.form-grid input,.form-grid select,.form-grid textarea{border:1.5px solid var(--line);border-radius:10px;background:var(--surface-2);padding:0 11px;color:var(--ink);font-size: 16px;outline:none;transition:all var(--t-fast)}.form-grid input:focus,.form-grid select:focus,.form-grid textarea:focus{border-color:var(--primary-400);background:var(--surface);box-shadow:0 0 0 4px var(--primary-soft)}.form-grid input,.form-grid select{height:40px}.form-grid textarea{padding:10px 11px;resize:vertical;font-family:inherit}
.error-line{margin-top:12px;padding:9px 11px;background:var(--danger-soft);color:var(--danger);border-radius:9px;font-size: 15px}
.modal-actions{display:flex;justify-content:flex-end;gap:9px;margin-top:18px;padding-top:15px;border-top:1px solid var(--line)}
.overlay{position:fixed;inset:0;background:rgba(15,31,58,.46);z-index:20;display:grid;place-items:center;padding:22px;backdrop-filter:blur(6px);animation:fadeIn .2s ease}@keyframes fadeIn{from{opacity:0}to{opacity:1}}.modal{width:min(760px,100%);max-height:92vh;overflow:auto;padding:22px;position:relative}.close{position:absolute;top:16px;right:16px;width:36px;height:36px;display:grid;place-items:center;font-size: 22px;line-height:1;color:var(--muted);background:var(--surface-2);border-radius:10px;cursor:pointer;transition:all var(--t-fast)}.close:hover{background:var(--danger-soft);color:var(--danger)}
.detail-body{display:grid;gap:12px}.preview-text{margin:0;padding:13px;background:var(--surface-2);border-radius:10px;color:var(--ink);font-size: 16px;line-height:1.85;white-space:pre-wrap;word-break:break-word}
.guide-status{display:flex;align-items:center;gap:8px;padding:10px 13px;border-radius:10px;background:var(--warning-soft);color:var(--amber);font-size: 16px;margin-bottom:14px}
.guide-status.on{background:var(--success-soft);color:var(--success)}.status-dot{width:8px;height:8px;border-radius:50%;background:currentColor}.status-extra{margin-left:auto;opacity:.8;font-size: 15px}
.guide-block{margin-bottom:14px}.guide-block>strong{display:block;margin-bottom:9px;font-size: 17px;color:var(--ink)}
.guide-step{display:flex;gap:10px;padding:7px 0;border-top:1px dashed var(--line);transition:background var(--t-fast)}.guide-step:hover{background:var(--primary-50)}.step-no{width:22px;height:22px;flex-shrink:0;border-radius:50%;background:var(--primary-soft);color:var(--primary);display:grid;place-items:center;font-size: 14px;font-weight:700}.step-text{font-size: 15px;color:var(--ink-2);line-height:1.7}
.guide-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:10px;margin-bottom:14px}
.guide-card{display:grid;gap:5px;padding:12px;border:1px solid var(--line);border-radius:12px;background:var(--surface-2);transition:all var(--t-fast)}.guide-card:hover{border-color:var(--primary-400);background:var(--primary-50);transform:translateY(-1px)}.guide-card strong{font-size: 15px;color:var(--ink);margin-bottom:2px}.guide-card text{font-size: 14px;color:var(--muted)}
.guide-note{padding:11px 13px;background:var(--surface-2);border-radius:10px;color:var(--muted);font-size: 15px;line-height:1.7}
@media(max-width:1050px){.hero{grid-template-columns:1fr}.guide-grid{grid-template-columns:1fr}}
@media(max-width:800px){.hero{padding:18px;gap:16px}.score-line strong{font-size: 38px}.list-panel,.ask-panel{padding:16px}.filter-row{gap:7px}.filter-select{max-width:none;flex:1}.ask-input-row{grid-template-columns:1fr}.form-grid{grid-template-columns:1fr}.form-grid label.full{grid-column:auto}.modal{padding:18px}.overlay{padding:12px}.doc-head{flex-wrap:wrap}.cap-strip,.ocr-warning{flex-direction:column;align-items:flex-start}.cap-button,.ocr-warning button{width:100%}}
</style>

