<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import AppShell from '../../layouts/AppShell.vue'
import { courseApi, downloadKnowledge, experimentApi, uploadFile } from '../../api'
import type { Course, ExperimentArtifactView, ExperimentTask, ProjectView } from '../../types/api'

const loading=ref(true), error=ref(''), courses=ref<Course[]>([]), projects=ref<ProjectView[]>([]), selectedId=ref<number>(), dialog=ref<'course'|'project'|'projectEdit'|'task'|'taskEdit'|'dependency'|'artifacts'|''>('')
const editingProjectId=ref<number>(), editingTaskId=ref<number>(), previewTaskId=ref<number>()
const selected=computed(()=>projects.value.find(p=>p.project.id===selectedId.value))
const previewArtifacts=computed(()=>selected.value&&previewTaskId.value?selected.value.artifacts.filter(a=>a.taskId===previewTaskId.value):[])
const previewTask=computed(()=>selected.value?.tasks.find(t=>t.id===previewTaskId.value))
const dialogTitle=computed(()=>dialog.value==='course'?'新建课程':dialog.value==='project'?'新建实验项目':dialog.value==='projectEdit'?'编辑实验项目':dialog.value==='task'?'添加实验任务':dialog.value==='taskEdit'?'编辑实验任务':dialog.value==='artifacts'?'成果预览':'设置任务依赖')
const totals=computed(()=>({projects:projects.value.length,tasks:projects.value.reduce((n,p)=>n+p.tasks.length,0),done:projects.value.reduce((n,p)=>n+p.tasks.filter(t=>t.status==='DONE').length,0),pending:projects.value.reduce((n,p)=>n+p.tasks.filter(t=>t.officialDeadline&&t.deadlineConfirmed===0).length,0)}))
const courseForm=reactive({courseName:'',teacher:'',semester:'2026-2027-1',credit:undefined as number|undefined})
const projectForm=reactive({courseId:undefined as number|undefined,name:'',description:''})
const taskForm=reactive({name:'',sequenceNo:1,objective:'',requirements:'',environment:'',officialDeadline:'',deadlineConfirmed:false,plannedAt:''})
const dependencyForm=reactive({fromTaskId:undefined as number|undefined,toTaskId:undefined as number|undefined,relationType:'PRECEDES',description:''})

async function load(){loading.value=true;error.value='';try{[courses.value,projects.value]=await Promise.all([courseApi.list(),experimentApi.list()]);if(!selectedId.value||!projects.value.some(p=>p.project.id===selectedId.value))selectedId.value=projects.value[0]?.project.id}catch(e){error.value=e instanceof Error?e.message:'无法连接服务'}finally{loading.value=false}}
async function createCourse(){if(!courseForm.courseName.trim())return toast('请输入课程名称');await courseApi.create(courseForm);dialog.value='';Object.assign(courseForm,{courseName:'',teacher:'',semester:'2026-2027-1',credit:undefined});await load();toast('课程已创建')}
async function createProject(){if(!projectForm.courseId||!projectForm.name.trim())return toast('请选择课程并填写项目名称');const p=await experimentApi.createProject(projectForm);selectedId.value=p.id;dialog.value='';Object.assign(projectForm,{courseId:undefined,name:'',description:''});await load();toast('实验项目已创建')}
function openProjectEdit(){const view=selected.value;if(!view)return;editingProjectId.value=view.project.id;Object.assign(projectForm,{courseId:view.project.courseId,name:view.project.name,description:view.project.description||''});dialog.value='projectEdit'}
async function saveProject(){if(!editingProjectId.value)return toast('请选择要编辑的项目');if(!projectForm.courseId||!projectForm.name.trim())return toast('请选择课程并填写项目名称');try{await experimentApi.updateProject(editingProjectId.value,{courseId:projectForm.courseId,name:projectForm.name.trim(),description:projectForm.description});editingProjectId.value=undefined;dialog.value='';await load();toast('实验项目已更新')}catch(e){toast(e instanceof Error?e.message:'更新失败')}}
function removeProject(){const view=selected.value;if(!view)return;uni.showModal({title:'删除实验项目',content:`将删除「${view.project.name}」及其 ${view.tasks.length} 个任务、依赖关系和成果记录，已上传的原始文件仍保留在文件库。`,confirmColor:'#c24949',success:async result=>{if(!result.confirm)return;try{await experimentApi.removeProject(view.project.id);selectedId.value=undefined;dialog.value='';await load();toast('实验项目已删除')}catch(e){toast(e instanceof Error?e.message:'删除失败')}}})}
const toIso=(v:string)=>v?(v.length===16?`${v}:00`:v):undefined
const toLocalInput=(v?:string)=>v?v.slice(0,16):''
function openTaskCreate(){if(!selected.value)return;editingTaskId.value=undefined;Object.assign(taskForm,{name:'',sequenceNo:selected.value.tasks.length+1,objective:'',requirements:'',environment:'',officialDeadline:'',deadlineConfirmed:false,plannedAt:''});dialog.value='task'}
function openTaskEdit(task:ExperimentTask){editingTaskId.value=task.id;Object.assign(taskForm,{name:task.name,sequenceNo:task.sequenceNo,objective:task.objective||'',requirements:task.requirements||'',environment:task.environment||'',officialDeadline:toLocalInput(task.officialDeadline),deadlineConfirmed:task.deadlineConfirmed===1,plannedAt:toLocalInput(task.plannedAt)});dialog.value='taskEdit'}
async function saveTask(){if(!selected.value||!taskForm.name.trim())return toast('请填写实验名称');const payload={...taskForm,projectId:selected.value.project.id,officialDeadline:toIso(taskForm.officialDeadline),plannedAt:toIso(taskForm.plannedAt),deadlineConfirmed:taskForm.deadlineConfirmed?1:0};try{if(editingTaskId.value){await experimentApi.updateTask(editingTaskId.value,payload);toast('实验任务已更新')}else{await experimentApi.createTask(payload);toast('实验任务已创建')}editingTaskId.value=undefined;dialog.value='';await load()}catch(e){toast(e instanceof Error?e.message:'保存失败')}}
function removeTask(task:ExperimentTask){uni.showModal({title:'删除实验任务',content:`将删除「${task.name}」及其依赖、成果记录，并同步移除该任务的待办与日程提醒。`,confirmColor:'#c24949',success:async result=>{if(!result.confirm)return;try{await experimentApi.removeTask(task.id);await load();toast('实验任务已删除')}catch(e){toast(e instanceof Error?e.message:'删除失败')}}})}
async function addDependency(){if(!dependencyForm.fromTaskId||!dependencyForm.toTaskId)return toast('请选择前置任务和后续任务');await experimentApi.addDependency(dependencyForm);dialog.value='';Object.assign(dependencyForm,{fromTaskId:undefined,toTaskId:undefined,relationType:'PRECEDES',description:''});await load();toast('依赖关系已保存')}
function removeDependency(id:number){uni.showModal({title:'删除依赖关系',content:'仅移除两个实验任务之间的关联，不影响任务本身。',confirmColor:'#c24949',success:async result=>{if(!result.confirm)return;try{await experimentApi.removeDependency(id);await load();toast('依赖关系已删除')}catch(e){toast(e instanceof Error?e.message:'删除失败')}}})}
async function toggle(task:ExperimentTask){await experimentApi.updateStatus(task.id,task.status==='DONE'?'IN_PROGRESS':'DONE');await load()}
async function attach(task:ExperimentTask){try{const pick=await new Promise<UniApp.ChooseFileSuccessCallbackResult>((resolve,reject)=>uni.chooseFile({count:1,success:resolve,fail:reject}));const picked=Array.isArray(pick.tempFiles)?pick.tempFiles[0]:pick.tempFiles;const file=await uploadFile((picked as {path:string}).path,'EXPERIMENT_TASK',task.id);await experimentApi.addArtifact({taskId:task.id,attachmentId:file.id,artifactType:'OTHER',description:file.originalName});await load();toast('成果已归档')}catch(e){if(e instanceof Error)toast(e.message)}}
function artifactCount(taskId:number){return selected.value?selected.value.artifacts.filter(a=>a.taskId===taskId).length:0}
function openArtifacts(task:ExperimentTask){previewTaskId.value=task.id;dialog.value='artifacts'}
async function downloadArtifact(artifact:ExperimentArtifactView){try{await downloadKnowledge(artifact.attachmentId);toast('已开始下载')}catch(e){toast(e instanceof Error?e.message:'下载失败')}}
function removeArtifact(artifact:ExperimentArtifactView){uni.showModal({title:'删除成果',content:`将从实验记录中移除「${artifact.originalName}」，原始文件仍保留在文件库。`,confirmColor:'#c24949',success:async result=>{if(!result.confirm)return;try{await experimentApi.removeArtifact(artifact.id);await load();toast('成果已移除')}catch(e){toast(e instanceof Error?e.message:'删除失败')}}})}
function setDeadlineConfirmed(event:unknown){taskForm.deadlineConfirmed=Boolean((event as {detail:{value:boolean}}).detail.value)}
function formatDate(value?:string){return value?value.replace('T',' ').slice(0,16):'未设置'}
function formatSize(size?:number){if(!size)return '未知大小';if(size<1024)return `${size} B`;if(size<1024*1024)return `${(size/1024).toFixed(1)} KB`;return `${(size/1024/1024).toFixed(1)} MB`}
function toast(title:string){uni.showToast({title,icon:'none'})}
function openImport(){uni.navigateTo({url:'/pages/import/index'})}
onMounted(load)
</script>

<template>
<AppShell active="experiment" title="课程与实验中心" subtitle="把实验任务、依赖、时间计划和成果文件放进同一条进度线。">
  <template #actions><view class="heading-actions"><button class="ghost" @click="openImport">导入安排</button><button class="ghost" @click="dialog='course'">＋ 新建课程</button><button class="primary" @click="dialog='project'">＋ 新建实验项目</button></view></template>
  <view class="stats-row"><view class="mini-stat"><strong>{{totals.projects}}</strong><span>实验项目</span></view><view class="mini-stat"><strong>{{totals.tasks}}</strong><span>全部任务</span></view><view class="mini-stat"><strong>{{totals.done}}</strong><span>已完成</span></view><view class="mini-stat warning"><strong>{{totals.pending}}</strong><span>截止时间待确认</span></view></view>
  <view v-if="error" class="service-error card"><view><strong>暂时无法读取实验数据</strong><p>{{error}}。请确认 MySQL 和后端服务已经启动。</p></view><button @click="load">重新连接</button></view>
  <view v-else-if="loading" class="card loading">正在加载实验工作区…</view>
  <view v-else-if="projects.length===0" class="card empty"><view class="empty-icon">◇</view><h2>从第一门课程开始</h2><p>先建立课程，再创建该课程的实验项目。后续任务、依赖、成果和日历都会围绕项目组织。</p><view class="steps"><span>1　创建课程</span><i>→</i><span>2　建立实验项目</span><i>→</i><span>3　添加任务与成果</span></view><button class="primary" @click="dialog=courses.length?'project':'course'">{{courses.length?'新建实验项目':'创建第一门课程'}}</button></view>
  <view v-else class="workspace">
    <aside class="project-list card"><view class="list-title"><strong>我的实验项目</strong><small>{{projects.length}} 个</small></view><view v-for="p in projects" :key="p.project.id" class="project-item" :class="{active:selectedId===p.project.id}" @click="selectedId=p.project.id"><view class="course-mark">{{p.courseName.slice(0,1)}}</view><view><strong>{{p.project.name}}</strong><small>{{p.courseName}} · {{p.tasks.length}} 个任务</small></view><span>›</span></view></aside>
    <section v-if="selected" class="project-main">
      <view class="card project-head">
        <view class="head-main"><view><text class="tag">{{selected.courseName}}</text><h2>{{selected.project.name}}</h2><p>{{selected.project.description||'尚未填写项目说明'}}</p></view><view class="head-buttons"><button class="ghost" @click="openProjectEdit">编辑项目</button><button class="ghost danger" @click="removeProject">删除项目</button><button class="ghost" :disabled="selected.tasks.length<2" @click="dialog='dependency'">设置依赖</button><button class="primary" @click="openTaskCreate">＋ 添加实验</button></view></view>
        <view class="summary-row">
          <view class="summary-item"><view class="progress-top"><strong>{{selected.summary.progress}}%</strong><span>整体完成度</span></view><view class="progress-bar"><i :style="{width:`${selected.summary.progress}%`}"></i></view></view>
          <view class="summary-item"><strong>{{selected.summary.taskDone}} / {{selected.summary.taskTotal}}</strong><span>已完成任务</span></view>
          <view class="summary-item"><strong>{{selected.summary.artifactCount}}</strong><span>成果文件</span></view>
          <view class="summary-item" :class="{warn:selected.summary.taskUnconfirmed>0}"><strong>{{selected.summary.taskUnconfirmed}}</strong><span>截止待确认</span></view>
        </view>
      </view>
      <view class="card timeline"><view class="section-title"><view><h3>实验进度</h3><p>官方截止、个人计划和成果附件分别管理</p></view><span>{{selected.tasks.filter(t=>t.status==='DONE').length}} / {{selected.tasks.length}}</span></view>
        <view v-if="!selected.tasks.length" class="inline-empty"><p>这个项目还没有实验任务。</p><button @click="openTaskCreate">添加第一个实验</button></view>
        <view v-for="(task,index) in selected.tasks" :key="task.id" class="task-row"><view class="rail"><view class="task-dot" :class="{done:task.status==='DONE'}" @click="toggle(task)">{{task.status==='DONE'?'✓':task.sequenceNo||index+1}}</view><view v-if="index<selected.tasks.length-1" class="line"></view></view><view class="task-body"><view class="task-top"><view><h4>{{task.name}}</h4><p>{{task.objective||'尚未填写实验目标'}}</p></view><text class="status" :class="task.status.toLowerCase()">{{task.status==='DONE'?'已完成':task.status==='IN_PROGRESS'?'进行中':'待开始'}}</text></view><view class="task-meta"><span>官方截止：{{formatDate(task.officialDeadline)}}</span><text v-if="task.officialDeadline&&task.deadlineConfirmed===0" class="unconfirmed">待确认</text><span>个人计划：{{formatDate(task.plannedAt)}}</span></view><view v-if="task.requirements" class="requirements">{{task.requirements}}</view><view class="task-actions"><button @click="toggle(task)">{{task.status==='DONE'?'重新打开':'标记完成'}}</button><button @click="attach(task)">上传成果</button><button @click="openArtifacts(task)">成果预览 {{artifactCount(task.id)}}</button><button @click="openTaskEdit(task)">编辑</button><button class="danger-text" @click="removeTask(task)">删除</button></view></view></view>
      </view>
      <view v-if="selected.dependencies.length" class="card dependencies"><h3>任务依赖</h3><view v-for="d in selected.dependencies" :key="d.id" class="dep-row"><span>{{selected.tasks.find(t=>t.id===d.fromTaskId)?.name}}</span><b>→</b><span>{{selected.tasks.find(t=>t.id===d.toTaskId)?.name}}</span><small>{{d.description||d.relationType}}</small><button @click="removeDependency(d.id)">移除</button></view></view>
    </section>
  </view>

  <view v-if="dialog" class="mask" @click.self="dialog=''">
    <view class="dialog card"><view class="dialog-head"><view><text class="eyebrow">EXPERIMENT WORKSPACE</text><h3>{{dialogTitle}}</h3></view><button @click="dialog=''">×</button></view>
      <template v-if="dialog==='course'"><label>课程名称 *</label><input v-model="courseForm.courseName" placeholder="例如：操作系统课程设计"/><view class="form-grid"><view><label>教师</label><input v-model="courseForm.teacher" placeholder="教师姓名"/></view><view><label>学期</label><input v-model="courseForm.semester"/></view></view><label>学分</label><input v-model.number="courseForm.credit" type="digit" placeholder="可稍后填写"/><button class="submit" @click="createCourse">创建课程</button></template>
      <template v-if="dialog==='project'||dialog==='projectEdit'"><label>所属课程 *</label><picker mode="selector" :range="courses" range-key="courseName" @change="projectForm.courseId=courses[Number($event.detail.value)].id"><view class="picker">{{courses.find(c=>c.id===projectForm.courseId)?.courseName||'请选择课程'}}</view></picker><view v-if="!courses.length" class="hint">请先创建课程。</view><label>项目名称 *</label><input v-model="projectForm.name" placeholder="例如：操作系统实验"/><label>项目说明</label><textarea v-model="projectForm.description" placeholder="课程实验的整体目标与说明"/><button class="submit" :disabled="!courses.length" @click="dialog==='projectEdit'?saveProject():createProject()">{{dialog==='projectEdit'?'保存修改':'创建项目'}}</button></template>
      <template v-if="dialog==='task'||dialog==='taskEdit'"><view class="form-grid"><view><label>实验序号</label><input v-model.number="taskForm.sequenceNo" type="number"/></view><view><label>实验名称 *</label><input v-model="taskForm.name" placeholder="实验一"/></view></view><label>实验目标</label><textarea v-model="taskForm.objective" placeholder="本次实验需要达到什么目标"/><label>提交要求</label><textarea v-model="taskForm.requirements" placeholder="报告、代码、截图等"/><label>实验环境</label><input v-model="taskForm.environment" placeholder="操作系统、工具链等"/><view class="form-grid"><view><label>官方截止时间</label><input v-model="taskForm.officialDeadline" type="datetime-local"/></view><view><label>个人计划时间</label><input v-model="taskForm.plannedAt" type="datetime-local"/></view></view><label class="confirm"><switch :checked="taskForm.deadlineConfirmed" @change="setDeadlineConfirmed"/> 官方截止时间已核对确认</label><view class="hint">未确认的日期不会自动生成正式截止提醒；修改计划或截止时间后会同步更新对应待办与日程。</view><button class="submit" @click="saveTask">{{dialog==='taskEdit'?'保存修改':'添加实验任务'}}</button></template>
      <template v-if="dialog==='dependency'&&selected"><label>前置任务</label><picker mode="selector" :range="selected.tasks" range-key="name" @change="dependencyForm.fromTaskId=selected.tasks[Number($event.detail.value)].id"><view class="picker">{{selected.tasks.find(t=>t.id===dependencyForm.fromTaskId)?.name||'请选择'}}</view></picker><label>后续任务</label><picker mode="selector" :range="selected.tasks" range-key="name" @change="dependencyForm.toTaskId=selected.tasks[Number($event.detail.value)].id"><view class="picker">{{selected.tasks.find(t=>t.id===dependencyForm.toTaskId)?.name||'请选择'}}</view></picker><label>关系类型</label><picker mode="selector" :range="['PRECEDES','CODE_REUSE','DATA_REUSE','EXTENDS','RELATED']" @change="dependencyForm.relationType=['PRECEDES','CODE_REUSE','DATA_REUSE','EXTENDS','RELATED'][Number($event.detail.value)]"><view class="picker">{{dependencyForm.relationType}}</view></picker><label>关系说明</label><textarea v-model="dependencyForm.description" placeholder="例如：实验二继续使用实验一的代码"/><button class="submit" @click="addDependency">保存依赖</button></template>
      <template v-if="dialog==='artifacts'"><view class="artifact-head"><view><strong>{{previewTask?.name||'实验成果'}}</strong><p>共 {{previewArtifacts.length}} 个成果文件，下载后可本地查看。</p></view></view><view v-if="!previewArtifacts.length" class="inline-empty"><p>这个实验还没有归档成果。</p></view><view v-for="a in previewArtifacts" :key="a.id" class="artifact-row"><view class="artifact-icon">{{(a.originalName.split('.').pop()||'FILE').slice(0,4).toUpperCase()}}</view><view class="artifact-main"><strong>{{a.originalName}}</strong><small>{{formatSize(a.fileSize)}} · {{formatDate(a.createdAt)}}</small><p v-if="a.description&&a.description!==a.originalName">{{a.description}}</p></view><view class="artifact-actions"><button @click="downloadArtifact(a)">下载</button><button class="danger-text" @click="removeArtifact(a)">删除</button></view></view></template>
    </view>
  </view>
</AppShell>
</template>

<style scoped lang="scss">
button{font-size: 16px;cursor:pointer;transition:all var(--t-fast)}
.heading-actions,.head-buttons{display:flex;gap:10px}
.primary,.ghost{padding:11px 16px;border-radius:12px;font-weight:650;border:1px solid transparent}
.primary{background:var(--primary);color:#fff;box-shadow:var(--shadow-primary)}
.primary:hover{background:var(--primary-600);transform:translateY(-1px)}
.ghost{background:var(--surface);color:var(--ink-2);border:1px solid var(--line)}
.ghost:hover{border-color:var(--primary-400);color:var(--primary);background:var(--primary-50)}
.ghost.danger{color:var(--danger);border-color:var(--danger-soft)}
.ghost.danger:hover{background:var(--danger-soft)}
.stats-row{display:grid;grid-template-columns:repeat(4,1fr);gap:12px;margin-bottom:16px}
.mini-stat{background:var(--surface);border:1px solid var(--line);border-radius:var(--r-lg);padding:17px 20px;display:flex;align-items:baseline;gap:10px;transition:all var(--t-fast)}
.mini-stat:hover{border-color:var(--primary-400);box-shadow:var(--shadow-sm)}
.mini-stat strong{font-size: 26px}
.mini-stat span{font-size: 15px;color:var(--muted)}
.mini-stat.warning strong{color:var(--warning)}
.service-error{padding:22px;display:flex;align-items:center;justify-content:space-between;border-left:4px solid var(--warning)}
.service-error p{margin:6px 0 0;color:var(--muted);font-size: 16px}
.service-error button{padding:10px 14px;border-radius:10px;background:var(--primary-soft);color:var(--primary);font-size: 16px}
.service-error button:hover{background:var(--primary);color:#fff}
.loading,.empty{padding:50px;text-align:center;color:var(--muted);font-size: 16px}
.empty{max-width:850px;margin:auto}
.empty-icon{width:64px;height:64px;border-radius:20px;background:var(--primary-soft);color:var(--primary);display:grid;place-items:center;font-size: 28px;margin:auto}
.empty h2{color:var(--ink);margin:18px 0 8px}
.empty p{line-height:1.8;font-size: 16px}
.empty .primary{margin-top:24px}
.steps{display:flex;justify-content:center;gap:14px;align-items:center;margin:28px 0 5px}
.steps span{background:var(--surface-2);padding:11px 13px;border-radius:11px;color:var(--ink-2);font-size: 15px}
.steps i{font-style:normal;color:var(--muted-2)}
.workspace{display:grid;grid-template-columns:260px minmax(0,1fr);gap:16px}
.project-list{padding:12px;height:max-content}
.list-title{display:flex;justify-content:space-between;padding:11px 10px 15px}
.list-title small{color:var(--muted);font-size: 15px}
.project-item{display:flex;align-items:center;gap:11px;padding:12px;border-radius:var(--r-md);cursor:pointer;transition:all var(--t-fast);border-left:3px solid transparent}
.project-item:hover{background:var(--primary-50);transform:translateX(2px)}
.project-item.active{background:var(--primary-50);border-left-color:var(--primary)}
.course-mark{width:34px;height:34px;border-radius:10px;background:var(--primary);color:#fff;display:grid;place-items:center;font-weight:700}
.project-item>view:nth-child(2){display:grid;gap:4px;flex:1;min-width:0}
.project-item strong{font-size: 16px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.project-item small{font-size: 14px;color:var(--muted)}
.project-item>span{color:var(--muted-2)}
.project-main{display:grid;gap:16px;min-width:0}
.project-head{padding:22px}
.head-main{display:flex;justify-content:space-between;align-items:flex-start;gap:16px;flex-wrap:wrap}
.project-head h2{margin:12px 0 6px;font-size: 18px}
.project-head p{margin:0;color:var(--muted);font-size: 16px}
.summary-row{display:grid;grid-template-columns:1.6fr 1fr 1fr 1fr;gap:12px;margin-top:20px;padding-top:18px;border-top:1px solid var(--line)}
.summary-item{display:grid;gap:4px;align-content:start}
.summary-item strong{font-size: 20px}
.summary-item span{font-size: 15px;color:var(--muted)}
.summary-item.warn strong{color:var(--warning)}
.progress-top{display:flex;align-items:baseline;gap:8px}
.progress-bar{height:8px;background:var(--line-soft);border-radius:var(--r-pill);margin-top:8px;overflow:hidden}
.progress-bar i{display:block;height:100%;background:linear-gradient(90deg,var(--primary),var(--primary-400));border-radius:var(--r-pill);transition:width .6s var(--ease)}
.timeline{padding:22px}
.section-title{display:flex;justify-content:space-between;align-items:center;margin-bottom:18px}
.section-title h3{margin:0 0 5px;font-size: 18px}
.section-title p{margin:0;color:var(--muted);font-size: 15px}
.section-title>span{padding:7px 11px;background:var(--primary-soft);color:var(--primary);border-radius:var(--r-pill);font-size: 15px}
.inline-empty{text-align:center;padding:32px;color:var(--muted)}
.inline-empty button{padding:9px 13px;border-radius:10px;background:var(--primary-soft);color:var(--primary);font-size: 16px}
.inline-empty button:hover{background:var(--primary);color:#fff}
.task-row{display:flex;gap:15px;transition:background var(--t-fast)}
.task-row:hover{background:var(--primary-50)}
.rail{width:36px;display:flex;flex-direction:column;align-items:center}
.task-dot{width:36px;height:36px;border-radius:12px;background:var(--primary-soft);color:var(--primary);display:grid;place-items:center;font-weight:700;cursor:pointer;transition:all var(--t-fast)}
.task-dot:hover{transform:scale(1.06)}
.task-dot.done{background:var(--success-soft);color:var(--success)}
.line{width:2px;min-height:110px;flex:1;background:var(--line)}
.task-body{flex:1;padding-bottom:20px}
.task-top{display:flex;justify-content:space-between}
.task-top h4{margin:7px 0 5px;font-size: 17px}
.task-top p{margin:0;color:var(--muted);font-size: 15px}
.status{padding:5px 9px;border-radius:var(--r-pill);background:var(--surface-2);color:var(--muted);font-size: 14px;height:max-content}
.status.done{background:var(--success-soft);color:var(--success)}
.status.in_progress{background:var(--primary-soft);color:var(--primary)}
.task-meta{display:flex;gap:12px;flex-wrap:wrap;margin-top:13px;color:var(--muted);font-size: 15px}
.unconfirmed{background:var(--warning-soft);color:var(--warning);padding:2px 7px;border-radius:var(--r-pill);font-size: 14px}
.requirements{margin-top:11px;padding:10px 12px;background:var(--surface-2);border-radius:10px;color:var(--ink-2);font-size: 15px}
.task-actions{display:flex;gap:8px;margin-top:11px;flex-wrap:wrap}
.task-actions button{background:var(--surface);border:1px solid var(--line);padding:8px 12px;border-radius:9px;color:var(--ink-2);font-size: 16px}
.task-actions button:hover{border-color:var(--primary-400);color:var(--primary);background:var(--primary-50)}
.task-actions button.danger-text{color:var(--danger);border-color:var(--danger-soft)}
.task-actions button.danger-text:hover{background:var(--danger-soft)}
.dependencies{padding:20px}
.dependencies h3{margin-top:0;font-size: 18px}
.dependencies>view{display:grid;grid-template-columns:1fr 35px 1fr minmax(90px,1.2fr) auto;align-items:center;gap:8px;padding:10px 0;border-top:1px solid var(--line);font-size: 15px;transition:background var(--t-fast)}
.dependencies>view:hover{background:var(--primary-50)}
.dependencies b{text-align:center;color:var(--primary)}
.dependencies small{color:var(--muted);font-size: 14px}
.dependencies button{background:var(--surface);border:1px solid var(--danger-soft);color:var(--danger);border-radius:8px;padding:6px 10px;font-size: 15px}
.dependencies button:hover{background:var(--danger-soft)}
.mask{position:fixed;inset:0;background:rgba(8,24,48,.46);z-index:20;display:grid;place-items:center;padding:20px;backdrop-filter:blur(6px);animation:fadeIn .2s ease}
@keyframes fadeIn{from{opacity:0}to{opacity:1}}
.dialog{width:min(620px,100%);max-height:90vh;overflow:auto;padding:25px;position:relative;box-shadow:var(--shadow-lg);border-radius:var(--r-xl)}
.dialog-head{display:flex;justify-content:space-between;align-items:flex-start;margin-bottom:18px}
.dialog-head h3{margin:7px 0;font-size: 17px}
.dialog-head button{position:absolute;top:16px;right:16px;background:var(--surface-2);border:0;border-radius:10px;width:36px;height:36px;font-size: 22px;line-height:1;color:var(--muted);display:grid;place-items:center;cursor:pointer;transition:all var(--t-fast)}
.dialog-head button:hover{background:var(--danger-soft);color:var(--danger)}
.dialog label{display:block;margin:15px 0 7px;font-size: 16px;font-weight:650;color:var(--ink-2)}
.dialog input,.dialog textarea,.picker{width:100%;border:1.5px solid var(--line);border-radius:12px;background:var(--surface-2);padding:12px 13px;font-size: 16px;outline:none;transition:all var(--t-fast)}
.dialog input:focus,.dialog textarea:focus{border-color:var(--primary-400);background:var(--surface);box-shadow:0 0 0 4px var(--primary-soft)}
.dialog input{height:44px}
.dialog textarea{height:78px}
.picker{color:var(--ink-2)}
.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:12px}
.submit{width:100%;height:46px;border-radius:13px;background:var(--primary);color:#fff;font-weight:700;margin-top:22px;font-size: 17px;border:0;cursor:pointer;box-shadow:var(--shadow-primary);transition:all var(--t-fast)}
.submit:hover{background:var(--primary-600);transform:translateY(-1px)}
.confirm{display:flex!important;align-items:center;gap:10px;font-weight:500!important;font-size: 16px;color:var(--ink-2)!important}
.hint{font-size: 14px;color:var(--warning);background:var(--warning-soft);padding:9px 11px;border-radius:10px;margin-top:8px}
.artifact-head{padding-bottom:12px}
.artifact-head strong{font-size: 17px}
.artifact-head p{margin:6px 0 0;color:var(--muted);font-size: 15px}
.artifact-row{display:flex;align-items:center;gap:12px;padding:14px 0;border-top:1px solid var(--line);transition:background var(--t-fast)}
.artifact-row:hover{background:var(--primary-50)}
.artifact-icon{width:42px;height:42px;border-radius:11px;background:var(--primary-soft);color:var(--primary);display:grid;place-items:center;font-size: 13px;font-weight:700;flex:none}
.artifact-main{flex:1;min-width:0}
.artifact-main strong{display:block;font-size: 16px;word-break:break-all}
.artifact-main small{color:var(--muted);font-size: 14px}
.artifact-main p{margin:4px 0 0;color:var(--ink-2);font-size: 15px}
.artifact-actions{display:flex;gap:8px;flex:none}
.artifact-actions button{background:var(--surface);border:1px solid var(--line);border-radius:9px;padding:8px 12px;color:var(--ink-2);font-size: 15px}
.artifact-actions button:hover{border-color:var(--primary-400);color:var(--primary);background:var(--primary-50)}
.artifact-actions button.danger-text{color:var(--danger);border-color:var(--danger-soft)}
.artifact-actions button.danger-text:hover{background:var(--danger-soft)}
@media(max-width:900px){.workspace{grid-template-columns:1fr}.project-list{display:flex;overflow:auto}.list-title{min-width:150px}.project-item{min-width:210px}.stats-row{grid-template-columns:repeat(2,1fr)}.head-buttons{width:100%;flex-wrap:wrap}.head-buttons button{padding:9px 11px;flex:1}.summary-row{grid-template-columns:1fr 1fr}}
@media(max-width:600px){.stats-row{grid-template-columns:1fr 1fr}.mini-stat{padding:14px;display:grid;gap:2px}.head-buttons{width:100%}.head-buttons button{flex:1}.task-top{gap:8px}.task-meta{display:grid;gap:5px}.form-grid{grid-template-columns:1fr}.steps{display:grid}.steps i{transform:rotate(90deg)}.dialog{padding:20px}.service-error{display:grid;gap:14px}.summary-row{grid-template-columns:1fr}.dependencies>view{grid-template-columns:1fr;gap:4px}.dependencies b{text-align:left}.artifact-row{flex-wrap:wrap}}
</style>

