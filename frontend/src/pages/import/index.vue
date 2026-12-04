<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AppShell from '../../layouts/AppShell.vue'
import { analyzeImport, importApi } from '../../api'
import type { ImportBatchView, ImportCandidate } from '../../types/api'

type CandidateRow=ImportCandidate&{parsed:Record<string,any>;manual:Record<string,any>;kind:'COURSE'|'LAB'}
const capability=ref<Record<string,any>>({}), result=ref<ImportBatchView>(), rows=ref<CandidateRow[]>([]), uploading=ref(false), error=ref(''), query=ref(''), visibleCount=ref(40)
function emptyManual(){return {courseName:'',weekday:undefined as number|undefined,startTime:'',endTime:'',location:'',weeks:'',teachers:'',semester:''}}
function toRow(c:ImportCandidate):CandidateRow{
  const parsed=safeJson(c.parsedJson)
  return {...c,parsed,manual:emptyManual(),kind:initialKind(c,parsed)}
}
/** 候选初始类型：优先看候选自带 scheduleType，其次看 URL 上下文，其余按普通课程 */
function initialKind(c:ImportCandidate,parsed:Record<string,any>):'COURSE'|'LAB'{
  if(c.candidateType==='GRADE')return 'COURSE'
  if(parsed?.scheduleType==='LAB_CLASS')return 'LAB'
  if(c.candidateType==='LAB_SCHEDULE')return 'LAB'
  return importHint.value==='LAB_SCHEDULE'?'LAB':'COURSE'
}
const filtered=computed(()=>rows.value.filter(r=>!query.value||JSON.stringify(r.parsed).includes(query.value)).slice(0,visibleCount.value))
const ocrConfigured=computed(()=>Boolean((capability.value.ocr as Record<string,unknown>|undefined)?.configured))
/** 课表支持长表与网格表：这里给出长表列名与网格表识别要求 */
const showGuide=ref(false)
const guideColumns='课程名称,教师,星期,开始节次,结束节次,周次,地点'
const guideExample='高等数学,张老师,1,1,2,1-16,中心校区A101'
function copyTemplate(){uni.setClipboardData({data:`${guideColumns}\n${guideExample}`,success:()=>uni.showToast({title:'模板表头已复制',icon:'none'})})}
/** 从日程页「实验课」视图进入时带上 ?type=LAB_SCHEDULE，导入的实验记录默认按实验课写入 */
const importHint = ref('')
onMounted(async()=>{
  try {
    const pages = getCurrentPages()
    const cur = pages[pages.length - 1] as unknown as { options?: Record<string,string> } | undefined
    const t = cur?.options?.type
    if (t === 'LAB_SCHEDULE' || t === 'COURSE_SCHEDULE') importHint.value = t
  } catch { /* 取不到参数时按自动识别处理 */ }
  try{capability.value=await importApi.capabilities()}catch{}
})

async function pickDocument(){const picked=await new Promise<UniApp.ChooseFileSuccessCallbackResult>((resolve,reject)=>uni.chooseFile({count:1,extension:['xlsx','xls','pdf'],success:resolve,fail:reject}));const item=Array.isArray(picked.tempFiles)?picked.tempFiles[0]:picked.tempFiles;await upload((item as {path:string;name?:string}).path,(item as {name?:string}).name||'document')}
async function pickImage(){const picked=await new Promise<UniApp.ChooseImageSuccessCallbackResult>((resolve,reject)=>uni.chooseImage({count:1,sourceType:['album','camera'],success:resolve,fail:reject}));await upload(picked.tempFilePaths[0],'image.jpg')}
async function upload(path:string,name:string){uploading.value=true;error.value='';try{result.value=await analyzeImport(path,name,importHint.value || 'AUTO');rows.value=result.value.candidates.map(toRow);visibleCount.value=40;capability.value=result.value.capability}catch(e){error.value=e instanceof Error?e.message:'上传解析失败'}finally{uploading.value=false}}
function safeJson(value:string){try{return JSON.parse(value)}catch{return {text:value}}}
async function confirm(row:CandidateRow){
  try{
    if(row.candidateType==='GRADE'){
      await importApi.confirmGrade(row.id,row.parsed);row.status='CONFIRMED';uni.showToast({title:'已写入成绩单',icon:'none'});return
    }
    if(row.candidateType==='TEXT'){
      // 文本候选：用手工填写的表单提交，确认后清空表单以便继续录入下一条
      const payload={semester:row.manual.semester||'',weekday:row.manual.weekday,startTime:row.manual.startTime,endTime:row.manual.endTime,location:row.manual.location,courseName:row.manual.courseName.trim(),classNames:'',weeks:row.manual.weeks,weekType:'ALL',teachers:row.manual.teachers,scheduleType:(row.kind==='LAB'?'LAB_CLASS':'COURSE'),rawText:''}
      await importApi.confirmSchedule(row.id,payload)
      row.parsed.writtenCount=(row.parsed.writtenCount||0)+1
      row.manual=emptyManual()
      uni.showToast({title:'已加入统一课表，可继续录入',icon:'none'})
      return
    }
    // 尊重用户在行内选择的类型：提交前写入 scheduleType
    const payload={...row.parsed,scheduleType:(row.kind==='LAB'?'LAB_CLASS':'COURSE')}
    await importApi.confirmSchedule(row.id,payload)
    row.parsed.scheduleType=payload.scheduleType
    row.status='CONFIRMED'
    uni.showToast({title:payload.scheduleType==='LAB_CLASS'?'已作为实验课加入':'已加入统一课表',icon:'none'})
  }catch(e){uni.showToast({title:e instanceof Error?e.message:'确认失败',icon:'none'})}
}
const statusText=(s:string)=>({PENDING:'待确认',CONFIRMED:'已确认',NEEDS_REVIEW:'需补充',NEEDS_OCR:'待配置识别'}[s]||s)
const batchStatusText=(s:string)=>({ANALYZING:'解析中',PENDING_CONFIRMATION:'待确认',OCR_NOT_CONFIGURED:'待配置识别',UNSUPPORTED_TYPE:'类型未开放',FAILED:'解析失败'}[s]||s)
const detectedLabel=(t?:string)=>({LAB_SCHEDULE:'实验安排表',COURSE_SCHEDULE:'课程表',ASSESSMENT:'综测活动记录表',GRADE:'成绩表',STUDENT_ROSTER:'学生名单'}[t||'']||'')
</script>

<template>
<AppShell active="calendar" title="导入与内容识别" subtitle="上传课表、实验安排、成绩表、PDF 或图片。解析结果确认后才写入统一视图。">
  <view class="upload-grid">
    <view class="card upload-card" @click="pickDocument"><view class="upload-icon excel">表</view><view><h3>上传 Excel 或 PDF</h3><p>支持课程表、实验安排表、成绩表和文字型 PDF</p><span>选择文件</span></view></view>
    <view class="card upload-card" @click="pickImage"><view class="upload-icon image">识</view><view><h3>拍照或选择图片</h3><p>保留原图，并提取其中的课程和实验文字</p><span>{{ocrConfigured?'开始图片识别':'上传图片（本机识别不可用）'}}</span></view></view>
  </view>
  <view class="privacy-note"><strong>确认后写入</strong><text>原始文件会保留。系统不会把不确定的时间或课程信息直接加入正式课表。</text></view>
  <view class="guide card">
    <view class="guide-head" @click="showGuide=!showGuide">
      <view><strong>课表支持「长表」或「网格」格式</strong><p>长表每行一条安排；网格表需表头为星期一到星期日、左侧为节次</p></view>
      <text class="guide-toggle">{{showGuide?'收起':'查看要求'}}</text>
    </view>
    <view v-if="showGuide" class="guide-body">
      <p>必需列：课程名称、星期、开始节次、结束节次；可选列：教师、地点、周次。</p>
      <view class="guide-table">
        <view class="guide-row head"><text>课程名称</text><text>教师</text><text>星期</text><text>开始节次</text><text>结束节次</text><text>周次</text><text>地点</text></view>
        <view class="guide-row"><text>高等数学</text><text>张老师</text><text>1</text><text>1</text><text>2</text><text>1-16</text><text>中心校区A101</text></view>
      </view>
      <p class="guide-tip">网格课表可直接上传：系统会读取单元格中的课程、教师、地点与周次，并自动跳过合并单元格的重复内容。若表中没有具体上课时间，候选会标记为「需补充」，确认前请补齐时间。</p>
      <button class="ghost guide-copy" @click="copyTemplate">复制模板表头</button>
    </view>
  </view>
  <view v-if="uploading" class="card state"><view class="spinner"></view><h3>正在分析文件</h3><p>Excel 会逐行解析，图片识别时间取决于文件大小。</p></view>
  <view v-else-if="error" class="card state error"><h3>文件处理失败</h3><p>{{error}}</p></view>
  <template v-else-if="result">
    <view class="result-head card"><view><text class="eyebrow">IMPORT BATCH</text><h2>{{result.batch.fileName}}</h2><p>{{detectedLabel(result.batch.detectedType)||'未识别表格类型'}} · {{result.batch.totalRows}} 条记录 · {{result.batch.validRows}} 条可确认 · 状态 {{batchStatusText(result.batch.status)}}</p></view><view class="batch-count"><strong>{{rows.filter(r=>r.status==='CONFIRMED').length}}</strong><span>已确认</span></view></view>
    <view v-if="result.batch.status==='UNSUPPORTED_TYPE'" class="ocr-warning"><strong>{{detectedLabel(result.batch.detectedType)}}暂未开放导入</strong><text>{{result.batch.errorMessage}}</text></view>
    <view v-if="result.batch.detectedType==='STUDENT_ROSTER'" class="ocr-warning"><strong>学生名单请到「学院管理」确认</strong><text>学生名单导入仅管理员可确认；未知学院需在学院管理页逐行选择后再写入，不会自动创建学院。</text></view>
    <view v-if="result.batch.status==='OCR_NOT_CONFIGURED'" class="ocr-warning"><strong>图片已安全保存，但本机没有可用的文字识别引擎。</strong><text>Windows 可在「设置 → 时间和语言 → 语言」中安装中文 OCR 语言包，或设置后端环境变量 TESSERACT_COMMAND。</text></view>
    <view v-if="rows.length" class="candidate-panel card"><view class="panel-tools"><view><h3>待确认记录</h3><p>可以修正识别字段，再写入统一课表或成绩单。</p></view><input v-model="query" placeholder="搜索课程、教师或地点"/></view>
      <view class="candidate" v-for="row in filtered" :key="row.id">
        <view class="row-no">{{row.rowNo}}</view>
        <view class="fields" v-if="row.candidateType==='GRADE'"><input v-model="row.parsed.courseName" class="course-name" placeholder="课程名称"/><view class="field-grid"><label>课程代码<input v-model="row.parsed.courseCode" placeholder="可留空"/></label><label>学分<input v-model="row.parsed.credit" placeholder="如 3"/></label><label>百分制成绩<input v-model="row.parsed.score" placeholder="可留空"/></label><label>原始绩点<input v-model="row.parsed.gradePoint" placeholder="可留空"/></label><label>学期<input v-model="row.parsed.semester" placeholder="2025-2026-1"/></label><label>是否通过<view class="pass-options"><text :class="{active:row.parsed.passed===true}" @click="row.parsed.passed=true">通过</text><text :class="{active:row.parsed.passed===false}" @click="row.parsed.passed=false">未通过</text></view></label></view><small>只保存表格中的原始分数与绩点，系统不套用学校换算公式，也不根据分数推断是否通过。</small></view>
        <view class="fields" v-else-if="row.parsed.courseName!==undefined"><input v-model="row.parsed.courseName" class="course-name" placeholder="课程名称"/><view class="kind-switch"><text :class="{active:row.kind==='COURSE'}" @click="row.kind='COURSE'">普通课程</text><text :class="{active:row.kind==='LAB'}" @click="row.kind='LAB'">实验课</text></view><view class="field-grid"><label>星期<input v-model.number="row.parsed.weekday" type="number"/></label><label>开始<input v-model="row.parsed.startTime"/></label><label>结束<input v-model="row.parsed.endTime"/></label><label>地点<input v-model="row.parsed.location"/></label><label>周次<input v-model="row.parsed.weeks"/></label><label>教师<input v-model="row.parsed.teachers"/></label></view><small>{{row.parsed.classNames||row.parsed.rawText}}</small></view>
        <view class="fields text-result" v-else>
          <textarea v-model="row.parsed.text" placeholder="识别文字将在这里显示，可人工修改"/>
          <view class="manual-box">
            <view class="manual-head"><strong>照上面的识别文字，逐条录入课程</strong><view class="kind-switch"><text :class="{active:row.kind==='COURSE'}" @click="row.kind='COURSE'">普通课程</text><text :class="{active:row.kind==='LAB'}" @click="row.kind='LAB'">实验课</text></view></view>
            <input v-model="row.manual.courseName" class="course-name" placeholder="课程名称（必填）"/>
            <view class="field-grid">
              <label>星期<input v-model.number="row.manual.weekday" type="number" placeholder="1-7"/></label>
              <label>开始<input v-model="row.manual.startTime" placeholder="08:00"/></label>
              <label>结束<input v-model="row.manual.endTime" placeholder="09:50"/></label>
              <label>地点<input v-model="row.manual.location"/></label>
              <label>周次<input v-model="row.manual.weeks" placeholder="1-16周"/></label>
              <label>教师<input v-model="row.manual.teachers"/></label>
            </view>
            <label class="semester-row">学期<input v-model="row.manual.semester" placeholder="留空则用当前学期"/></label>
            <small>每确认一条就写入课表，表单会清空，可以接着录入下一门；识别原文会一直保留供对照。</small>
          </view>
        </view>
        <view class="confirm-cell"><text :class="row.status.toLowerCase()">{{row.candidateType==='TEXT'?(row.parsed.writtenCount?'已录入 '+row.parsed.writtenCount+' 门':'仅文本'):statusText(row.status)}}</text><button v-if="row.candidateType==='TEXT'||(row.status!=='CONFIRMED'&&(row.candidateType==='GRADE'||row.parsed.courseName!==undefined))" :disabled="row.candidateType==='TEXT'&&!row.manual.courseName.trim()" @click="confirm(row)">{{row.candidateType==='TEXT'?'确认加入':(row.candidateType==='GRADE'?'确认写入':'确认加入')}}</button></view>
      </view>
      <button v-if="filtered.length<rows.length" class="more" @click="visibleCount+=40">继续加载</button>
    </view>
  </template>
  <view v-else class="card state intro"><h3>推荐导入流程</h3><view><span>1</span><p><strong>上传原始文件</strong><small>Excel、PDF、截图或手机拍照</small></p><i>→</i><span>2</span><p><strong>检查解析结果</strong><small>修正课程、时间、地点和周次</small></p><i>→</i><span>3</span><p><strong>加入统一视图</strong><small>课程与实验使用同一周时间线</small></p></view></view>
</AppShell>
</template>

<style scoped lang="scss">
.upload-grid{display:grid;grid-template-columns:1fr 1fr;gap:16px}.upload-card{padding:24px;display:flex;gap:18px;align-items:center;cursor:pointer;transition:all var(--t)}.upload-card:hover{transform:translateY(-2px);box-shadow:var(--shadow-lg);border-color:var(--primary-400)}.upload-icon{width:58px;height:58px;border-radius:18px;display:grid;place-items:center;font-size: 21px;font-weight:800}.excel{background:var(--success-soft);color:var(--success)}.image{background:var(--primary-soft);color:var(--primary)}.upload-card h3{margin:0 0 6px}.upload-card p{margin:0 0 9px;color:var(--muted);font-size: 14px}.upload-card span{color:var(--primary);font-size: 14px;font-weight:700}.privacy-note{display:flex;gap:12px;align-items:center;margin:14px 0 18px;padding:12px 15px;background:var(--warning-soft);border-radius:13px;color:var(--amber);font-size: 14px;border-left:4px solid var(--warning)}.privacy-note text{color:var(--amber)}.state{padding:48px;text-align:center}.state p{color:var(--muted)}.spinner{width:38px;height:38px;border:3px solid var(--line-soft);border-top-color:var(--primary);border-radius:50%;margin:auto;animation:spin .8s linear infinite}@keyframes spin{to{transform:rotate(360deg)}}.error{color:var(--danger)}.result-head{padding:22px;display:flex;justify-content:space-between;align-items:center;margin-bottom:14px}.result-head h2{margin:8px 0 5px}.result-head p{margin:0;color:var(--muted);font-size: 14px}.batch-count{text-align:center;background:var(--primary-soft);padding:12px 18px;border-radius:14px}.batch-count strong,.batch-count span{display:block}.batch-count strong{font-size: 23px;color:var(--primary)}.batch-count span{font-size: 12px;color:var(--muted)}.ocr-warning{display:grid;gap:4px;padding:13px 16px;background:var(--warning-soft);color:var(--warning);border-radius:13px;margin-bottom:14px;font-size: 14px;border-left:4px solid var(--warning)}.ocr-warning text{color:var(--amber)}.candidate-panel{padding:20px}.panel-tools{display:flex;justify-content:space-between;align-items:center;margin-bottom:14px}.panel-tools h3{margin:0 0 4px}.panel-tools p{margin:0;color:var(--muted);font-size: 13px}.panel-tools input{width:260px;height:40px;background:var(--surface-2);border:1.5px solid var(--line);border-radius:11px;padding:0 12px;color:var(--ink);font-size: 15px;outline:none;transition:all var(--t-fast)}.panel-tools input:focus{border-color:var(--primary-400);background:var(--surface);box-shadow:0 0 0 4px var(--primary-soft)}.candidate{display:grid;grid-template-columns:42px minmax(0,1fr) 110px;gap:12px;padding:16px 0;border-top:1px solid var(--line);transition:background var(--t-fast)}.candidate:hover{background:var(--primary-50)}.row-no{width:32px;height:32px;background:var(--primary-soft);color:var(--primary);border-radius:10px;display:grid;place-items:center;font-size: 13px}.course-name{font-weight:700;font-size: 16px!important}
/* uni-input 高度靠内部 wrapper 撑开，被行高/padding 挤压后实际输入区只剩 0.2px（内容看不见）；这里固定最小高度撑开 */
.candidate uni-input{display:block;height:auto;min-height:34px;line-height:normal}
.candidate uni-input .uni-input-wrapper{height:100%;min-height:18px;display:flex;align-items:center}
.candidate uni-input input{height:100%;line-height:normal}
.kind-switch{display:flex;gap:6px;margin:6px 0 2px}
.kind-switch text{padding:4px 10px;border-radius:8px;background:var(--surface-2);color:var(--muted);font-size:12px;cursor:pointer;transition:all var(--t-fast)}
.kind-switch text.active{background:var(--primary);color:#fff}
.kind-switch text:last-child.active{background:var(--success)}
.candidate .field-grid uni-input{min-height:30px}.fields>input,.field-grid input,.text-result textarea{border:1.5px solid var(--line);background:var(--surface-2);border-radius:9px;padding:8px;color:var(--ink);outline:none;transition:all var(--t-fast)}.fields>input:focus,.field-grid input:focus,.text-result textarea:focus{border-color:var(--primary-400);background:var(--surface);box-shadow:0 0 0 4px var(--primary-soft)}.field-grid{display:grid;grid-template-columns:70px 90px 90px 1fr 1fr 1fr;gap:7px;margin-top:8px}.field-grid label{font-size: 11px;color:var(--muted)}.field-grid input{display:block;width:100%;margin-top:4px;font-size: 13px}.fields small{display:block;color:var(--muted);margin-top:7px}.pass-options{display:flex;gap:4px;margin-top:4px}.pass-options text{padding:4px 7px;border-radius:8px;background:var(--surface-2);color:var(--muted);font-size: 12px;cursor:pointer;transition:all var(--t-fast)}.pass-options text:hover{background:var(--primary-soft);color:var(--primary)}.pass-options text.active{background:var(--primary);color:#fff;box-shadow:0 4px 12px rgba(23,105,224,.28)}.text-result textarea{width:100%;min-height:100px}.confirm-cell{display:grid;align-content:center;gap:8px}.confirm-cell text{font-size: 12px;text-align:center;padding:5px;border-radius:var(--r-pill);background:var(--surface-2);color:var(--muted)}.confirm-cell .confirmed{background:var(--success-soft);color:var(--success)}.confirm-cell button{padding:8px;border-radius:9px;background:var(--primary);color:#fff;font-size: 13px;transition:all var(--t-fast)}.confirm-cell button:hover{background:var(--primary-600);transform:translateY(-1px)}.more{display:block;margin:18px auto 0;padding:10px 18px;border-radius:10px;color:var(--primary);transition:all var(--t-fast)}.more:hover{background:var(--primary-soft)}.intro>view{display:flex;align-items:center;justify-content:center;gap:14px;margin-top:26px}.intro span{width:34px;height:34px;border-radius:11px;background:var(--primary-soft);color:var(--primary);display:grid;place-items:center;font-weight:800}.intro p{display:grid;text-align:left;margin:0}.intro p strong{color:var(--ink);font-size: 15px}.intro p small{font-size: 12px;margin-top:4px}.intro i{font-style:normal;color:var(--muted-2)}
.manual-box{margin-top:10px;padding:12px;background:var(--primary-50);border:1px dashed var(--primary-200);border-radius:10px;display:grid;gap:8px}
.manual-head{display:flex;justify-content:space-between;align-items:center;font-size:13px;color:var(--primary)}
.manual-head strong{font-weight:700}
.manual-head text{color:var(--muted);font-size:12px}
.manual-box .semester-row{display:grid;gap:4px;font-size:11px;color:var(--muted)}
.manual-box .semester-row input{display:block;width:100%;margin-top:4px;font-size:13px;padding:8px;border:1.5px solid var(--line);background:var(--surface);border-radius:9px;outline:none}
.manual-box small{color:var(--muted);font-size:11px;line-height:1.5}
.guide{margin:0 0 18px;padding:0;overflow:hidden}.guide-head{display:flex;justify-content:space-between;align-items:center;gap:12px;padding:14px 16px;cursor:pointer;transition:background var(--t-fast)}.guide-head:hover{background:var(--primary-50)}.guide-head strong{font-size: 15px}.guide-head p{margin:4px 0 0;color:var(--muted);font-size: 13px}.guide-toggle{color:var(--primary);font-size: 14px;font-weight:700;white-space:nowrap}.guide-body{padding:0 16px 16px;border-top:1px dashed var(--line)}.guide-body>p{margin:12px 0;color:var(--ink-2);font-size: 14px;line-height:1.7}.guide-table{border:1px solid var(--line);border-radius:10px;overflow:auto}.guide-row{display:grid;grid-template-columns:1.4fr 1fr .7fr .9fr .9fr 1fr 1.4fr;min-width:560px}.guide-row text{padding:8px 10px;font-size: 13px;color:var(--ink-2);border-bottom:1px solid var(--line)}.guide-row text:not(:last-child){border-right:1px solid var(--line)}.guide-row.head text{background:var(--primary-50);font-weight:700;color:var(--primary)}.guide-row:last-child text{border-bottom:none}.guide-tip{color:var(--amber)!important;background:var(--warning-soft);padding:9px 11px;border-radius:9px}.guide-copy{margin-top:4px;font-size: 14px;padding:9px 14px}
@media(max-width:800px){.upload-grid{grid-template-columns:1fr}.upload-card{padding:18px}.privacy-note{align-items:flex-start}.result-head{align-items:flex-start}.candidate-panel{padding:15px}.panel-tools{display:grid;gap:12px}.panel-tools input{width:100%}.candidate{grid-template-columns:32px 1fr}.confirm-cell{grid-column:2;display:flex}.field-grid{grid-template-columns:repeat(2,1fr)}.intro{padding:28px 20px}.intro>view{display:grid;grid-template-columns:34px 1fr}.intro i{display:none}}
</style>

