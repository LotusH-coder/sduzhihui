package cn.edu.sdu.assistant.dashboard;

import cn.edu.sdu.assistant.academic.dto.AcademicOverview;
import cn.edu.sdu.assistant.academic.service.AcademicService;
import cn.edu.sdu.assistant.assessment.dto.AssessmentOverview;
import cn.edu.sdu.assistant.assessment.service.AssessmentService;
import cn.edu.sdu.assistant.calendar.entity.CalendarEvent;
import cn.edu.sdu.assistant.calendar.mapper.CalendarEventMapper;
import cn.edu.sdu.assistant.common.model.ApiResponse;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.experiment.entity.ExperimentTask;
import cn.edu.sdu.assistant.experiment.mapper.ExperimentProjectMapper;
import cn.edu.sdu.assistant.experiment.mapper.ExperimentTaskMapper;
import cn.edu.sdu.assistant.information.service.InformationService;
import cn.edu.sdu.assistant.information.service.NotificationService;
import cn.edu.sdu.assistant.knowledge.entity.KnowledgeDocument;
import cn.edu.sdu.assistant.knowledge.mapper.KnowledgeDocumentMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Dashboard 单接口聚合：前端只调这一次就拿到首页全部统计。
 * 各模块已有自己的 Controller 供深入查询，这里只返回"卡面所需的最小字段集"。
 */
@RestController
@RequestMapping("/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final InformationService information;
    private final AcademicService academic;
    private final AssessmentService assessment;
    private final KnowledgeDocumentMapper knowledge;
    private final CalendarEventMapper calendar;
    private final ExperimentProjectMapper projects;
    private final ExperimentTaskMapper tasks;
    private final NotificationService notifications;

    public record DashboardView(
            Map<String, Object> information,
            AcademicOverview academic,
            AssessmentOverview assessment,
            long knowledgeTotal,
            long knowledgeIndexed,
            long calendarUpcoming7d,
            long calendarPersonalTotal,
            long experimentProjects,
            long experimentTasks,
            long experimentDone,
            long notificationUnread
    ) {}

    @GetMapping("/overview")
    public ApiResponse<DashboardView> overview() {
        Long uid = UserContext.requireUserId();
        LocalDateTime now = LocalDateTime.now();

        // 信息中心统计（含 autoExpire 清理）
        Map<String, Object> infoStats = information.stats();

        // 学业概览（可能 plan 未选导致 weightedScore 为 null，前端做好空态处理）
        AcademicOverview academicOverview = null;
        try { academicOverview = academic.overview(); } catch (Exception ignored) {}

        // 综测概览（用户可能还没开始，拿不到就返回 null）
        AssessmentOverview assessmentOverview = null;
        try {
            String year = defaultAcademicYear();
            assessmentOverview = assessment.overview(year);
        } catch (Exception ignored) {}

        // 知识库：总数 + 已索引数
        long knowTotal = knowledge.selectCount(Wrappers.<KnowledgeDocument>lambdaQuery()
                .eq(KnowledgeDocument::getUserId, uid));
        long knowIndexed = knowledge.selectCount(Wrappers.<KnowledgeDocument>lambdaQuery()
                .eq(KnowledgeDocument::getUserId, uid)
                .eq(KnowledgeDocument::getIndexStatus, "INDEXED"));

        // 日程：未来 7 天事件数 + 个人日程总数
        long cal7d = calendar.selectCount(Wrappers.<CalendarEvent>lambdaQuery()
                .eq(CalendarEvent::getUserId, uid)
                .ge(CalendarEvent::getStartAt, now)
                .lt(CalendarEvent::getStartAt, now.plusDays(7)));
        long calPersonal = calendar.selectCount(Wrappers.<CalendarEvent>lambdaQuery()
                .eq(CalendarEvent::getUserId, uid)
                .in(CalendarEvent::getEventType, "PERSONAL", "DEADLINE", "INFORMATION"));

        // 实验：项目数 + 任务总数 + 已完成
        long expProjects = projects.selectCount(Wrappers.<cn.edu.sdu.assistant.experiment.entity.ExperimentProject>lambdaQuery()
                .eq(cn.edu.sdu.assistant.experiment.entity.ExperimentProject::getUserId, uid));
        long expTasks = tasks.selectCount(Wrappers.<ExperimentTask>lambdaQuery());
        long expDone = tasks.selectCount(Wrappers.<ExperimentTask>lambdaQuery()
                .eq(ExperimentTask::getStatus, "DONE"));

        // 通知未读
        long notifUnread = notifications.unreadCount();

        return ApiResponse.ok(new DashboardView(
                infoStats, academicOverview, assessmentOverview,
                knowTotal, knowIndexed, cal7d, calPersonal,
                expProjects, expTasks, expDone, notifUnread));
    }

    private String defaultAcademicYear() {
        LocalDate today = LocalDate.now();
        // 9 月之后用今年，上半年用去年
        int year = today.getMonthValue() >= 9 ? today.getYear() : today.getYear() - 1;
        return year + "-" + (year + 1);
    }
}
