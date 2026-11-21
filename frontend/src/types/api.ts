export interface ApiResponse<T> { code: number; message: string; data: T; timestamp: string }
export interface LoginResult { token: string; refreshToken: string; userId: number; studentNo: string; displayName: string; role: 'STUDENT' | 'REVIEWER' | 'ADMIN' }
export interface TodoItem { id: number; title: string; priority: 'HIGH'|'MEDIUM'|'LOW'; status: string; dueAt?: string }
export interface Course { id:number; courseCode?:string; courseName:string; teacher?:string; semester?:string; credit?:number }
export interface ExperimentProject { id:number; courseId:number; name:string; description?:string }
export interface ExperimentTask { id:number; projectId:number; sequenceNo:number; name:string; objective?:string; content?:string; requirements?:string; environment?:string; officialDeadline?:string; deadlineConfirmed:number; plannedAt?:string; completedAt?:string; status:string }
export interface ExperimentDependency { id:number; fromTaskId:number; toTaskId:number; relationType:string; description?:string }
export interface ExperimentArtifactView { id:number; taskId:number; attachmentId:number; artifactType:string; description?:string; originalName:string; fileSize?:number; mimeType?:string; createdAt?:string }
export interface ExperimentSummary { taskTotal:number; taskDone:number; taskUnconfirmed:number; artifactCount:number; progress:number }
export interface ProjectView { project:ExperimentProject; courseName:string; tasks:ExperimentTask[]; dependencies:ExperimentDependency[]; artifacts:ExperimentArtifactView[]; summary:ExperimentSummary }
export interface FileAttachment { id:number; originalName:string; fileSize:number; businessType?:string; businessId?:number }
export interface ImportBatch { id:number; importType:string; detectedType?:string; fileName:string; status:string; totalRows:number; validRows:number; errorMessage?:string }
export interface ImportCandidate { id:number; rowNo:number; sourceSheet:string; candidateType?:string; rawJson:string; parsedJson:string; status:string }
export interface ImportBatchView { batch:ImportBatch; candidates:ImportCandidate[]; capability:Record<string,unknown> }
export interface TimelineItem { key:string; itemType:string; title:string; subtitle?:string; startAt:string; endAt?:string; weekday:number; courseId?:number; sourceId?:number; status:string; teacher?:string; location?:string; weeks?:string }
export interface CalendarEvent {
  id:number; userId?:number; title:string; eventType?:string
  startAt:string; endAt?:string; location?:string
  sourceType?:string; sourceId?:number; confirmed?:number; remindMinutes?:number; createdAt?:string
}
export interface CalendarEventPayload {
  title:string; eventType?:string; startAt:string; endAt?:string; location?:string; confirmed?:number; remindMinutes?:number
}
export interface Semester { id:number; academicYear:string; term:number; name:string; startDate:string; totalWeeks:number; currentFlag:number }
export interface PageView<T> { records:T[]; total:number; page:number; size:number }
export interface InformationView {
  id:number; title:string; category?:string; publisher?:string; originalUrl?:string
  activityStartAt?:string; activityEndAt?:string; deadlineAt?:string; deadlineConfirmed:number
  location?:string; targetAudience?:string; materialRequirements?:string; summary?:string; originalContent?:string
  processStatus:string; readAt?:string; createdAt:string; tags:string[]; aiConfidence?:number; sourceName?:string
  attachmentId?:number; unread:boolean
  /** 规则抽取命中的原文片段证据：字段名 → 片段 */
  evidence?:Record<string,string>
}
export interface InfoStats { pending:number; unread:number; todayNew:number; dueSoon:number; deadlines:InformationView[]; notificationUnread:number }
export interface InfoSource {
  id:number; name:string; sourceType:string; sourceUrl:string; encoding:string; enabled:number
  lastFetchedAt?:string; lastStatus?:string; lastError?:string
  nextFetchAt?:string; consecutiveFailures?:number
}
export interface NotificationPreferences { informationNew:boolean }
export interface AppNotification {
  id:number; type:string; title:string; body?:string; businessType?:string; businessId?:number
  readAt?:string; createdAt:string
}

export interface CurriculumPlan {
  id:number; name:string; gradeYear:number; major:string; planVersion:string
  sourceAttachmentId?:number; sourceDocument?:string; scopeSourceDocument?:string
  confirmed:boolean; createdAt?:string
}
export interface CurriculumRequirement {
  id:number; planId:number; categoryCode:string; categoryName:string; groupName:string
  courseAttribute:string; requiredCredits:number; sortOrder:number
}
export interface CurriculumCourse {
  id:number; planId:number; requirementId:number; groupName:string; semester?:string
  courseCode:string; courseName:string; credit:number
}
export interface GradeRecord {
  id:number; userId:number; courseCode?:string; courseName:string; semester:string
  requirementId?:number; credit:number; score?:number; gradePoint?:number
  includedInGpa:boolean; passed:boolean; confirmed:boolean; sourceAttachmentId?:number
  createdAt:string; updatedAt:string
}
export interface GradePayload {
  courseCode?:string; courseName:string; semester:string; requirementId?:number
  credit:number; score?:number; gradePoint?:number; passed:boolean
  includedInGpa:boolean; confirmed:boolean
}
export interface RequirementProgress {
  requirement:CurriculumRequirement; earnedCredits:number; remainingCredits:number; progressPercent:number
}
export interface SemesterMetric {
  semester:string; earnedCredits:number; weightedScore?:number; weightedGradePoint?:number
}
export interface PlanDetailView {
  plan:CurriculumPlan; requirements:CurriculumRequirement[]; limitedCourses:CurriculumCourse[]
}
export interface AcademicOverview {
  plan?:CurriculumPlan; limitedCourses:CurriculumCourse[]; requirements:RequirementProgress[]
  requiredCredits:number; earnedCredits:number; satisfiedCredits:number; remainingCredits:number
  weightedScore?:number; weightedGradePoint?:number; unclassifiedCount:number; trends:SemesterMetric[]
}

export interface AssessmentOption { code:string; name:string }
export interface AssessmentItemRule {
  code:string; name:string; description?:string; scoreMode:string
  lectureAllowed:boolean; manualScore:boolean; reviewOverride:boolean; cap:number
  levels:AssessmentOption[]; roles:AssessmentOption[]; awards:AssessmentOption[]
  teamIndex:boolean; maxTeamIndex:number; teamLabel?:string
  quantity:boolean; quantityLabel?:string
  groupKey:boolean; groupLabel?:string; note?:string
}
export interface AssessmentSectionRule {
  code:string; name:string; cap:number; note?:string; items:AssessmentItemRule[]
}
export interface AssessmentCategoryRule {
  code:string; name:string; cap:number; sections:AssessmentSectionRule[]
}
export interface AssessmentMoralRule {
  baseScore:number; deductionMax:number; peerMax:number; teacherMax:number; gradeNote?:string
}
export interface AssessmentComprehensiveRule {
  academicWeight:number; abilityWeight:number; note?:string
}
export interface AssessmentRuleView {
  requestedAcademicYear:string; ruleAcademicYear:string; ruleVersion:string; sourceDocument:string
  confirmed:boolean; note?:string; categories:AssessmentCategoryRule[]
  moral:AssessmentMoralRule; comprehensive:AssessmentComprehensiveRule
}
export interface AssessmentProfile {
  id?:number; userId?:number; academicYear:string; physicalTestPassed:boolean
  moralDeduction:number; moralPeerReview:number; moralTeacherReview:number; updatedAt?:string
}
export interface AssessmentRecord {
  id:number; userId:number; academicYear:string; categoryCode:string; sectionCode:string; itemCode:string
  levelCode?:string; lecture:boolean; roleCode?:string; awardCode?:string; teamIndex:number
  quantity?:number; groupKey?:string; score:number; reviewScore?:number
  status:string; reviewer?:string; assigneeId?:number; assignedAt?:string; reviewComment?:string
  submittedAt?:string; reviewedAt?:string
  evidenceAttachmentId?:number; note?:string; createdAt?:string; updatedAt?:string
}
export interface AssessmentReviewPayload { decision:'APPROVED'|'REJECTED'; comment?:string; reviewer?:string }
export interface AssessmentReviewPendingItem {
  record:AssessmentRecord; studentUserId:number; studentNo?:string; studentName?:string
  collegeId?:number; collegeName?:string; assigneeId?:number; assigneeName?:string; evidenceName?:string
}
export interface AssessmentReviewStats {
  pending:number; assigned:number; unassigned:number; reviewerCount:number; colleges:CollegePendingStat[]
}
export interface CollegePendingStat { collegeId:number; collegeName:string; pending:number; assigned:number; unassigned:number }
export interface ReviewerOption { id:number; studentNo?:string; displayName:string; collegeIds:number[] }

// ===== 学院管理 =====
export interface CollegeView { id:number; collegeCode:string; collegeName:string; enabled:boolean; sortOrder:number }
export interface ReviewScopeView { colleges:CollegeView[]; assigned:boolean; message:string }
export interface StudentCollegeView { id:number; studentNo:string; displayName:string; collegeId?:number; collegeName?:string; createdAt?:string }
export interface ReviewerCollegeView { id:number; studentNo:string; displayName:string; colleges:CollegeView[] }
/** 管理员学生账号视图 */
export interface AdminUserView {
  id:number; studentNo:string; displayName:string; role:string
  collegeId?:number; collegeName?:string; status:string; createdAt?:string
}
export interface AdminUserCreatePayload { studentNo:string; displayName:string; collegeId:number; password:string }
export interface AssessmentAuditItem {
  id:number; fromStatus:string; toStatus:string; comment?:string; operatorName?:string; createdAt:string
}
export interface AssessmentCategoryScore {
  code:string; name:string; cap:number; baseCap:number; achievementCap:number
  baseScore:number; achievementScore:number; score:number
}
export interface AssessmentMoralScore {
  deduction:number; peerReview:number; teacherReview:number; score:number; grade:string
}
export interface AssessmentCalculation {
  physicalScore:number; artScore:number; laborScore:number; innovationScore:number
  abilityScore:number; comprehensiveScore?:number
  moral:AssessmentMoralScore; categories:AssessmentCategoryScore[]
}
export interface AssessmentOverview {
  academicYear:string; rules:AssessmentRuleView; profile:AssessmentProfile
  academicScore?:number; calculation:AssessmentCalculation; records:AssessmentRecord[]; note?:string
}
export interface AssessmentProfilePayload {
  academicYear:string; physicalTestPassed:boolean
  moralDeduction:number; moralPeerReview:number; moralTeacherReview:number
}
export interface AssessmentRecordPayload {
  academicYear:string; categoryCode:string; sectionCode:string; itemCode:string
  levelCode?:string; lecture:boolean; roleCode?:string; awardCode?:string; teamIndex:number
  quantity?:number; groupKey?:string; reviewScore?:number; status:string
  evidenceAttachmentId?:number; note?:string
}

// ===== 知识库 =====
export interface KnowledgeDocument {
  id:number; docType:'FILE'|'NOTE'; title:string; attachmentId:number; originalName?:string
  courseId?:number; courseName?:string; semester?:string; projectName?:string
  keywords:string[]; summary?:string; snippet?:string
  indexStatus:'INDEXED'|'FAILED'|'ARCHIVED_ONLY'|'PENDING'; statusMessage?:string; preview?:string
  createdAt?:string; updatedAt?:string
}
export interface KnowledgePage { records:KnowledgeDocument[]; total:number; page:number; size:number }
export interface KnowledgeMetaPayload {
  courseId?:number; semester?:string; projectName?:string; keywords?:string; summary?:string; title?:string
}
export interface KnowledgeAnswerSource {
  documentId:number; title:string; snippet:string; attachmentId?:number; originalName?:string; indexStatus:string
}
export interface KnowledgeAskResult { question:string; answered:boolean; message:string; sources:KnowledgeAnswerSource[] }
export interface OcrCapability { configured:boolean; provider:string; language:string; message:string }
export interface KnowledgeShareInfo { code:string; createdAt?:string }
export interface SharedKnowledgeView { title:string; docType:string; summary?:string; keywords:string[]; snippet?:string; ownerName?:string; createdAt?:string }
export interface KnowledgeCapabilities {
  ocr:OcrCapability
  supportedExtract:string[]
  ocrNeededTypes:string[]
  archiveOnlyTypes:string[]
  ocrSetupSteps:string[]
}
export interface KnowledgeExportParams { query?:string; courseId?:number; semester?:string; docType?:string; indexStatus?:string }

// ---------- AI 助手 ----------
export interface AiTool { code:string; name:string; description:string; source:string }
export interface AiQueryRow { id:number; primary:string; secondary:string; tertiary:string }
export interface AiQueryResult { tool:string; keyword:string; source:string; items:AiQueryRow[]; count:number; answered?:boolean; message?:string }

// ===== Dashboard 聚合 =====
export interface DashboardView {
  information: { pending:number; unread:number; todayNew:number; dueSoon:number; deadlines:InformationView[]; notificationUnread:number; [k:string]: unknown }
  academic: AcademicOverview | null
  assessment: AssessmentOverview | null
  knowledgeTotal:number; knowledgeIndexed:number
  calendarUpcoming7d:number; calendarPersonalTotal:number
  experimentProjects:number; experimentTasks:number; experimentDone:number
  notificationUnread:number
}

