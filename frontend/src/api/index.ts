import { request } from './http'
import type { LoginResult, TodoItem, Course, ExperimentProject, ExperimentTask, ExperimentDependency, ExperimentArtifactView, ProjectView, FileAttachment, ImportBatchView, TimelineItem, CalendarEvent, CalendarEventPayload, Semester, InformationView, PageView, InfoStats, InfoSource, AppNotification, NotificationPreferences, CurriculumPlan, PlanDetailView, AcademicOverview, GradeRecord, GradePayload, AssessmentOverview, AssessmentRuleView, AssessmentProfile, AssessmentProfilePayload, AssessmentRecord, AssessmentRecordPayload, AssessmentReviewPayload, AssessmentReviewPendingItem, AssessmentReviewStats, AssessmentAuditItem, ReviewerOption, ReviewScopeView, CollegeView, StudentCollegeView, ReviewerCollegeView, AdminUserView, AdminUserCreatePayload, KnowledgeDocument, KnowledgePage, KnowledgeMetaPayload, KnowledgeAskResult, KnowledgeCapabilities, KnowledgeShareInfo, SharedKnowledgeView, KnowledgeExportParams, DashboardView, AiTool, AiQueryResult } from '../types/api'

export const authApi = {
  login: (studentNo: string, password: string) => request<LoginResult>({ url: '/auth/login', method: 'POST', data: { studentNo, password } }),
  refresh: (refreshToken: string) => request<LoginResult>({ url: '/auth/refresh', method: 'POST', data: { refreshToken } }),
  logout: (refreshToken?: string) => request<void>({ url: '/auth/logout', method: 'POST', data: { refreshToken } }),
}
export const semesterApi = { current: () => request<Semester>({ url: '/semesters/current', method: 'GET' }), list: () => request<Semester[]>({ url: '/semesters', method: 'GET' }) }
export const taskApi = { list: () => request<TodoItem[]>({ url: '/tasks', method: 'GET' }) }
export interface AiStatus { configured:boolean; provider:string; model:string; message:string }
export interface AiTestResult { ok:boolean; provider:string; model:string; latencyMs:number; reply?:string; message:string; checkedAt:string }
export interface AiChatSource { type:string; id?:number; title:string; snippet?:string; attachmentId?:number; originalName?:string }
export interface AiChatResult { question:string; answered:boolean; generated:boolean; answer?:string; message:string; sources:AiChatSource[]; provider:string; model:string }
export const aiApi = {
  status:()=>request<AiStatus>({url:'/ai/status',method:'GET'}),
  test:()=>request<AiTestResult>({url:'/ai/test',method:'POST'}),
  chat:(question:string)=>request<AiChatResult>({url:'/ai/chat',method:'POST',data:{question}}),
  tools:()=>request<AiTool[]>({url:'/ai/tools',method:'GET'}),
  invoke:(code:string,keyword?:string)=>request<AiQueryResult>({url:`/ai/tools/${code}/invoke`,method:'POST',data:{keyword:keyword||''}}),
}

export interface ReminderTodo { id:number; title:string; remindAt?:string; dueAt?:string; status?:string; priority?:string; sourceType?:string; sourceId?:number }
export interface UpcomingReminders { todos:ReminderTodo[]; events:CalendarEvent[]; generatedAt:string }
export const reminderApi = {
  upcoming:()=>request<UpcomingReminders>({url:'/reminders/upcoming',method:'GET'}),
}

export const calendarApi = {
  list:(params:{from?:string;to?:string;eventType?:string})=>{
    const qs=Object.entries(params).filter(([,v])=>v!==undefined&&v!==null&&v!=='').map(([k,v])=>`${k}=${encodeURIComponent(String(v))}`).join('&')
    return request<CalendarEvent[]>({url:`/calendar/events${qs?'?'+qs:''}`,method:'GET'})
  },
  upcoming:()=>request<CalendarEvent[]>({url:'/calendar/events/upcoming',method:'GET'}),
  detail:(id:number)=>request<CalendarEvent>({url:`/calendar/events/${id}`,method:'GET'}),
  create:(data:CalendarEventPayload)=>request<CalendarEvent>({url:'/calendar/events',method:'POST',data}),
  update:(id:number,data:Partial<CalendarEventPayload>)=>request<CalendarEvent>({url:`/calendar/events/${id}`,method:'PUT',data}),
  remove:(id:number)=>request<void>({url:`/calendar/events/${id}`,method:'DELETE'}),
}
export const courseApi = {
  list: () => request<Course[]>({ url: '/courses', method: 'GET' }),
  create: (data:Partial<Course>) => request<Course>({ url: '/courses', method: 'POST', data }),
}
export const experimentApi = {
  list: () => request<ProjectView[]>({ url: '/experiments/projects', method: 'GET' }),
  createProject: (data:Partial<ExperimentProject>) => request<ExperimentProject>({ url: '/experiments/projects', method: 'POST', data }),
  updateProject: (id:number,data:Partial<ExperimentProject>) => request<ExperimentProject>({ url: `/experiments/projects/${id}`, method: 'PUT', data }),
  removeProject: (id:number) => request<void>({ url: `/experiments/projects/${id}`, method: 'DELETE' }),
  createTask: (data:Partial<ExperimentTask>) => request<ExperimentTask>({ url: '/experiments/tasks', method: 'POST', data }),
  updateTask: (id:number,data:Partial<ExperimentTask>) => request<ExperimentTask>({ url: `/experiments/tasks/${id}`, method: 'PUT', data }),
  removeTask: (id:number) => request<void>({ url: `/experiments/tasks/${id}`, method: 'DELETE' }),
  updateStatus: (id:number,status:string) => request<ExperimentTask>({ url: `/experiments/tasks/${id}/status`, method: 'PUT', data:{status} }),
  addDependency: (data:Partial<ExperimentDependency>) => request<ExperimentDependency>({ url: '/experiments/dependencies', method: 'POST', data }),
  removeDependency: (id:number) => request<void>({ url: `/experiments/dependencies/${id}`, method: 'DELETE' }),
  addArtifact: (data:{taskId:number;attachmentId:number;artifactType:string;description?:string}) => request<unknown>({ url: '/experiments/artifacts', method: 'POST', data }),
  removeArtifact: (id:number) => request<void>({ url: `/experiments/artifacts/${id}`, method: 'DELETE' }),
  artifacts: (taskId:number) => request<ExperimentArtifactView[]>({ url: `/experiments/tasks/${taskId}/artifacts`, method: 'GET' }),
}
export function uploadFile(filePath:string,businessType:string,businessId:number):Promise<FileAttachment>{
  const token=uni.getStorageSync('access_token')
  return new Promise((resolve,reject)=>uni.uploadFile({url:`${import.meta.env.VITE_API_BASE_URL||'/api'}/files/upload?businessType=${businessType}&businessId=${businessId}`,filePath,name:'file',header:{Authorization:`Bearer ${token}`},success:r=>{try{const body=JSON.parse(r.data);body.code===0?resolve(body.data):reject(new Error(body.message))}catch{reject(new Error('上传响应解析失败'))}},fail:reject}))
}
export const timelineApi = { week:(weekStart:string,week:number)=>request<TimelineItem[]>({url:`/timeline/week?weekStart=${weekStart}&week=${week}`,method:'GET'}) }
export const importApi = {
  capabilities:()=>request<Record<string,unknown>>({url:'/imports/capabilities',method:'GET'}),
  confirmSchedule:(id:number,data?:Record<string,unknown>)=>request<unknown>({url:`/imports/candidates/${id}/confirm-schedule`,method:'POST',data:data||{}}),
  confirmGrade:(id:number,data?:Record<string,unknown>)=>request<GradeRecord>({url:`/imports/candidates/${id}/confirm-grade`,method:'POST',data:data||{}}),
  confirmCollege:(id:number,collegeId?:number)=>request<StudentCollegeView>({url:`/imports/candidates/${id}/confirm-college`,method:'POST',data:{collegeId:collegeId??null}}),
}
export const informationApi = {
  list:(params:{query?:string;status?:string;category?:string;onlyUnread?:boolean;page?:number;size?:number})=>{
    const qs=Object.entries(params).filter(([,v])=>v!==undefined&&v!==null&&v!=='').map(([k,v])=>`${k}=${encodeURIComponent(String(v))}`).join('&')
    return request<PageView<InformationView>>({url:`/information${qs?'?'+qs:''}`,method:'GET'})
  },
  stats:()=>request<InfoStats>({url:'/information/stats',method:'GET'}),
  detail:(id:number,markRead=true)=>request<InformationView>({url:`/information/${id}?markRead=${markRead}`,method:'GET'}),
  create:(data:{title?:string;content?:string;originalUrl?:string;category?:string})=>request<InformationView>({url:'/information',method:'POST',data}),
  update:(id:number,data:Record<string,unknown>)=>request<InformationView>({url:`/information/${id}`,method:'PUT',data}),
  status:(id:number,status:string)=>request<InformationView>({url:`/information/${id}/status`,method:'PUT',data:{status}}),
  remove:(id:number)=>request<void>({url:`/information/${id}`,method:'DELETE'}),
  convert:(id:number,target:'TODO'|'CALENDAR')=>request<{kind:string;id:number;existing:boolean}>({url:`/information/${id}/convert`,method:'POST',data:{target}}),
  addTag:(id:number,name:string)=>request<void>({url:`/information/${id}/tags`,method:'POST',data:{name}}),
  removeTag:(id:number,name:string)=>request<void>({url:`/information/${id}/tags/${encodeURIComponent(name)}`,method:'DELETE'}),
  sources:()=>request<InfoSource[]>({url:'/information/sources',method:'GET'}),
  addSource:(data:{name:string;sourceUrl:string;encoding?:string})=>request<InfoSource>({url:'/information/sources',method:'POST',data}),
  setSourceEnabled:(id:number,enabled:boolean)=>request<InfoSource>({url:`/information/sources/${id}/enabled`,method:'PUT',data:{enabled}}),
  fetchSource:(id:number)=>request<{status:string;newCount:number;message:string;fetchedAt:string}>({url:`/information/sources/${id}/fetch`,method:'POST'}),
}
export const notificationApi = {
  list:(unreadOnly=false,limit=20)=>request<AppNotification[]>({url:`/notifications?unreadOnly=${unreadOnly}&limit=${limit}`,method:'GET'}),
  unreadCount:()=>request<{count:number}>({url:'/notifications/unread-count',method:'GET'}),
  read:(id:number)=>request<void>({url:`/notifications/${id}/read`,method:'PUT'}),
  readAll:()=>request<void>({url:'/notifications/read-all',method:'PUT'}),
  preferences:()=>request<NotificationPreferences>({url:'/notifications/preferences',method:'GET'}),
  savePreferences:(data:NotificationPreferences)=>request<NotificationPreferences>({url:'/notifications/preferences',method:'PUT',data}),
}
export const academicApi = {
  plans:()=>request<CurriculumPlan[]>({url:'/academic/plans',method:'GET'}),
  plan:(id:number)=>request<PlanDetailView>({url:`/academic/plans/${id}`,method:'GET'}),
  selectPlan:(planId:number)=>request<AcademicOverview>({url:'/academic/plan',method:'PUT',data:{planId}}),
  overview:()=>request<AcademicOverview>({url:'/academic/overview',method:'GET'}),
  grades:()=>request<GradeRecord[]>({url:'/academic/grades',method:'GET'}),
  createGrade:(data:GradePayload)=>request<GradeRecord>({url:'/academic/grades',method:'POST',data}),
  updateGrade:(id:number,data:GradePayload)=>request<GradeRecord>({url:`/academic/grades/${id}`,method:'PUT',data}),
  removeGrade:(id:number)=>request<void>({url:`/academic/grades/${id}`,method:'DELETE'}),
}
export const assessmentApi = {
  rules:(academicYear:string)=>request<AssessmentRuleView>({url:`/assessment/rules?academicYear=${encodeURIComponent(academicYear)}`,method:'GET'}),
  overview:(academicYear:string)=>request<AssessmentOverview>({url:`/assessment/overview?academicYear=${encodeURIComponent(academicYear)}`,method:'GET'}),
  profile:(academicYear:string)=>request<AssessmentProfile>({url:`/assessment/profile?academicYear=${encodeURIComponent(academicYear)}`,method:'GET'}),
  saveProfile:(data:AssessmentProfilePayload)=>request<AssessmentProfile>({url:'/assessment/profile',method:'PUT',data}),
  records:(academicYear:string)=>request<AssessmentRecord[]>({url:`/assessment/records?academicYear=${encodeURIComponent(academicYear)}`,method:'GET'}),
  createRecord:(data:AssessmentRecordPayload)=>request<AssessmentRecord>({url:'/assessment/records',method:'POST',data}),
  updateRecord:(id:number,data:AssessmentRecordPayload)=>request<AssessmentRecord>({url:`/assessment/records/${id}`,method:'PUT',data}),
  removeRecord:(id:number)=>request<void>({url:`/assessment/records/${id}`,method:'DELETE'}),
  submitRecord:(id:number)=>request<AssessmentRecord>({url:`/assessment/records/${id}/submit`,method:'POST'}),
  submitAll:(academicYear:string)=>request<{academicYear:string;submitted:number}>({url:`/assessment/records/submit-all?academicYear=${encodeURIComponent(academicYear)}`,method:'POST'}),
  reviewRecord:(id:number,data:AssessmentReviewPayload)=>request<AssessmentRecord>({url:`/assessment/records/${id}/review`,method:'POST',data}),
  reviewPending:(academicYear:string)=>request<AssessmentReviewPendingItem[]>({url:`/assessment/review/pending?academicYear=${encodeURIComponent(academicYear)}`,method:'GET'}),
  reviewScope:()=>request<ReviewScopeView>({url:'/assessment/review/scope',method:'GET'}),
  reviewStats:()=>request<AssessmentReviewStats>({url:'/assessment/review/stats',method:'GET'}),
  reviewReviewers:()=>request<ReviewerOption[]>({url:'/assessment/review/reviewers',method:'GET'}),
  transfer:(id:number,toUserId:number,remark?:string)=>request<AssessmentRecord>({url:`/assessment/records/${id}/transfer`,method:'POST',data:{toUserId,remark}}),
  assign:(recordIds:number[],assigneeId:number,remark?:string)=>request<{assigned:number;assigneeId:number;assigneeName:string}>({url:'/assessment/review/assign',method:'POST',data:{recordIds,assigneeId,remark}}),
  auditHistory:(id:number)=>request<AssessmentAuditItem[]>({url:`/assessment/records/${id}/history`,method:'GET'}),
}
export const adminApi = {
  colleges:(includeDisabled=false)=>request<CollegeView[]>({url:`/admin/colleges?includeDisabled=${includeDisabled}`,method:'GET'}),
  createCollege:(data:{collegeCode:string;collegeName:string;enabled?:boolean;sortOrder?:number})=>request<CollegeView>({url:'/admin/colleges',method:'POST',data}),
  updateCollege:(id:number,data:{collegeName:string;enabled:boolean;sortOrder?:number})=>request<CollegeView>({url:`/admin/colleges/${id}`,method:'PUT',data}),
  students:(params:{keyword?:string;collegeId?:number})=>{
    const qs=Object.entries(params).filter(([,v])=>v!==undefined&&v!==null&&v!=='').map(([k,v])=>`${k}=${encodeURIComponent(String(v))}`).join('&')
    return request<StudentCollegeView[]>({url:`/admin/students${qs?'?'+qs:''}`,method:'GET'})
  },
  setStudentCollege:(id:number,collegeId:number|null)=>request<StudentCollegeView>({url:`/admin/students/${id}/college`,method:'PUT',data:{collegeId}}),
  reviewers:()=>request<ReviewerCollegeView[]>({url:'/admin/reviewers',method:'GET'}),
  setUserColleges:(id:number,collegeIds:number[])=>request<CollegeView[]>({url:`/admin/users/${id}/colleges`,method:'PUT',data:{collegeIds}}),
  users:(params:{keyword?:string;role?:string;collegeId?:number})=>{
    const qs=Object.entries(params).filter(([,v])=>v!==undefined&&v!==null&&v!=='').map(([k,v])=>`${k}=${encodeURIComponent(String(v))}`).join('&')
    return request<AdminUserView[]>({url:`/admin/users${qs?'?'+qs:''}`,method:'GET'})
  },
  createStudent:(data:AdminUserCreatePayload)=>request<AdminUserView>({url:'/admin/users',method:'POST',data}),
  setUserStatus:(id:number,status:'ACTIVE'|'DISABLED')=>request<AdminUserView>({url:`/admin/users/${id}/status`,method:'PUT',data:{status}}),
}
export const knowledgeApi = {
  list:(params:{query?:string;courseId?:number;semester?:string;docType?:string;indexStatus?:string;page?:number;size?:number})=>{
    const qs=Object.entries(params).filter(([,v])=>v!==undefined&&v!==null&&v!=='').map(([k,v])=>`${k}=${encodeURIComponent(String(v))}`).join('&')
    return request<KnowledgePage>({url:`/knowledge/documents${qs?'?'+qs:''}`,method:'GET'})
  },
  detail:(id:number)=>request<KnowledgeDocument>({url:`/knowledge/documents/${id}`,method:'GET'}),
  update:(id:number,data:KnowledgeMetaPayload)=>request<KnowledgeDocument>({url:`/knowledge/documents/${id}`,method:'PUT',data}),
  remove:(id:number)=>request<void>({url:`/knowledge/documents/${id}`,method:'DELETE'}),
  reindex:(id:number)=>request<KnowledgeDocument>({url:`/knowledge/documents/${id}/reindex`,method:'POST'}),
  share:(id:number)=>request<KnowledgeShareInfo>({url:`/knowledge/documents/${id}/share`,method:'POST'}),
  revokeShare:(id:number)=>request<void>({url:`/knowledge/documents/${id}/share`,method:'DELETE'}),
  sharedView:(code:string)=>request<SharedKnowledgeView>({url:`/knowledge/shared/${encodeURIComponent(code)}`,method:'GET'}),
  ask:(question:string)=>request<KnowledgeAskResult>({url:'/knowledge/ask',method:'POST',data:{question}}),
  capabilities:()=>request<KnowledgeCapabilities>({url:'/knowledge/capabilities',method:'GET'}),
  createNote:(data:{title?:string;content:string}&KnowledgeMetaPayload)=>request<KnowledgeDocument>({url:'/knowledge/note',method:'POST',data}),
}
export function uploadKnowledge(filePath:string,meta:KnowledgeMetaPayload):Promise<KnowledgeDocument>{
  const token=uni.getStorageSync('access_token')
  const qs=Object.entries(meta).filter(([,v])=>v!==undefined&&v!==null&&v!=='').map(([k,v])=>`${k}=${encodeURIComponent(String(v))}`).join('&')
  return new Promise((resolve,reject)=>uni.uploadFile({url:`${import.meta.env.VITE_API_BASE_URL||'/api'}/knowledge/upload${qs?'?'+qs:''}`,filePath,name:'file',header:{Authorization:`Bearer ${token}`},success:r=>{try{const body=JSON.parse(r.data);body.code===0?resolve(body.data):reject(new Error(body.message))}catch{reject(new Error('上传响应解析失败'))}},fail:reject}))
}
export function downloadKnowledge(attachmentId:number):Promise<void>{
  const token=uni.getStorageSync('access_token')
  // #ifdef H5
  return new Promise((resolve,reject)=>{
    const xhr=new XMLHttpRequest()
    xhr.open('GET',`${import.meta.env.VITE_API_BASE_URL||'/api'}/files/${attachmentId}/download`)
    xhr.responseType='arraybuffer'
    xhr.setRequestHeader('Authorization',`Bearer ${token}`)
    xhr.onload=()=>{ if(xhr.status!==200){reject(new Error('下载失败'));return}
      const disposition=xhr.getResponseHeader('Content-Disposition')||''
      const match=disposition.match(/filename\*?=(?:UTF-8''|")?([^";]+)/)
      const utf8Name=match?decodeURIComponent(match[1].replace(/"/g,'')):`file-${attachmentId}`
      const blob=new Blob([xhr.response])
      const url=URL.createObjectURL(blob)
      const a=document.createElement('a');a.href=url;a.download=utf8Name;document.body.appendChild(a);a.click();a.remove()
      URL.revokeObjectURL(url);resolve()
    }
    xhr.onerror=()=>reject(new Error('下载失败'))
    xhr.send()
  })
  // #endif
  // #ifndef H5
  return new Promise((resolve,reject)=>uni.downloadFile({url:`${import.meta.env.VITE_API_BASE_URL||'/api'}/files/${attachmentId}/download`,header:{Authorization:`Bearer ${token}`},success:()=>resolve(),fail:reject}))
  // #endif
}
/** 在线预览：拉取 inline 文件流并在新窗口展示（图片/PDF/文本浏览器可直接呈现） */
export function previewFile(attachmentId:number):Promise<void>{
  const token=uni.getStorageSync('access_token')
  // #ifdef H5
  return new Promise((resolve,reject)=>{
    const xhr=new XMLHttpRequest()
    xhr.open('GET',`${import.meta.env.VITE_API_BASE_URL||'/api'}/files/${attachmentId}/preview`)
    xhr.responseType='arraybuffer'
    xhr.setRequestHeader('Authorization',`Bearer ${token}`)
    xhr.onload=()=>{ if(xhr.status!==200){reject(new Error('预览失败'));return}
      const blob=new Blob([xhr.response])
      const url=URL.createObjectURL(blob)
      window.open(url,'_blank')
      setTimeout(()=>URL.revokeObjectURL(url),60000)
      resolve()
    }
    xhr.onerror=()=>reject(new Error('预览失败'))
    xhr.send()
  })
  // #endif
  // #ifndef H5
  return new Promise((resolve,reject)=>uni.downloadFile({url:`${import.meta.env.VITE_API_BASE_URL||'/api'}/files/${attachmentId}/preview`,header:{Authorization:`Bearer ${token}`},success:()=>resolve(),fail:reject}))
  // #endif
}
function downloadXlsx(path:string,fallbackName:string):Promise<void>{
  const token=uni.getStorageSync('access_token')
  const url=`${import.meta.env.VITE_API_BASE_URL||'/api'}${path}`
  // #ifdef H5
  return new Promise((resolve,reject)=>{
    const xhr=new XMLHttpRequest()
    xhr.open('GET',url)
    xhr.responseType='arraybuffer'
    xhr.setRequestHeader('Authorization',`Bearer ${token}`)
    xhr.onload=()=>{ if(xhr.status!==200){reject(new Error('导出失败，请先登录或稍后重试'));return}
      const disposition=xhr.getResponseHeader('Content-Disposition')||''
      const utf8=disposition.match(/filename\*=UTF-8''([^;]+)/)
      const plain=disposition.match(/filename="?([^";]+)"?/)
      const name=utf8?decodeURIComponent(utf8[1]):(plain?plain[1]:fallbackName)
      const blob=new Blob([xhr.response],{type:'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'})
      const objectUrl=URL.createObjectURL(blob)
      const a=document.createElement('a');a.href=objectUrl;a.download=name;document.body.appendChild(a);a.click();a.remove()
      URL.revokeObjectURL(objectUrl);resolve()
    }
    xhr.onerror=()=>reject(new Error('导出失败'))
    xhr.send()
  })
  // #endif
  // #ifndef H5
  return new Promise((resolve,reject)=>uni.downloadFile({url,header:{Authorization:`Bearer ${token}`},success:(res)=>{
    if(res.statusCode!==200){reject(new Error('导出失败'));return}
    uni.openDocument({filePath:res.tempFilePath,fileType:'xlsx',showMenu:true,success:()=>resolve(),fail:reject})
  },fail:reject}))
  // #endif
}
export function exportKnowledge(params:KnowledgeExportParams):Promise<void>{
  const qs=Object.entries(params).filter(([,v])=>v!==undefined&&v!==null&&v!=='').map(([k,v])=>`${k}=${encodeURIComponent(String(v))}`).join('&')
  return downloadXlsx(`/knowledge/export${qs?'?'+qs:''}`,`知识库资料-${new Date().toISOString().slice(0,10)}.xlsx`)
}
export function exportAssessment(academicYear:string):Promise<void>{
  return downloadXlsx(`/assessment/export?academicYear=${encodeURIComponent(academicYear)}`,`综测-${new Date().toISOString().slice(0,10)}.xlsx`)
}
export function uploadInformation(filePath:string):Promise<InformationView>{
  const token=uni.getStorageSync('access_token')
  return new Promise((resolve,reject)=>uni.uploadFile({url:`${import.meta.env.VITE_API_BASE_URL||'/api'}/information/upload`,filePath,name:'file',header:{Authorization:`Bearer ${token}`},success:r=>{try{const body=JSON.parse(r.data);body.code===0?resolve(body.data):reject(new Error(body.message))}catch{reject(new Error('上传响应解析失败'))}},fail:reject}))
}
export function analyzeImport(filePath:string,fileName:string,importType='AUTO'):Promise<ImportBatchView>{
  const token=uni.getStorageSync('access_token')
  return new Promise((resolve,reject)=>uni.uploadFile({url:`${import.meta.env.VITE_API_BASE_URL||'/api'}/imports/analyze?importType=${importType}`,filePath,name:'file',header:{Authorization:`Bearer ${token}`},formData:{fileName},success:r=>{try{const body=JSON.parse(r.data);body.code===0?resolve(body.data):reject(new Error(body.message))}catch{reject(new Error('解析响应失败'))}},fail:reject}))
}
export const dashboardApi = { overview: () => request<DashboardView>({ url: '/dashboard/overview', method: 'GET' }) }

