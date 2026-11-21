package cn.edu.sdu.assistant.common.security;

import cn.edu.sdu.assistant.common.exception.BusinessException;

public final class UserContext {
    private static final ThreadLocal<Long> USER_ID = new ThreadLocal<>();
    private static final ThreadLocal<String> ROLE = new ThreadLocal<>();
    private UserContext() {}
    public static void set(Long userId, String role) { USER_ID.set(userId); ROLE.set(role); }
    public static Long requireUserId() { Long id = USER_ID.get(); if (id == null) throw new UnauthorizedException("请先登录"); return id; }
    /** 当前用户 id，未登录时返回 null；供审计字段等可选场景使用 */
    public static Long userIdOrNull() { return USER_ID.get(); }
    /** 当前登录角色：STUDENT 学生 / REVIEWER 学院审核 / ADMIN 管理员 */
    public static String requireRole() { requireUserId(); String role = ROLE.get(); return role == null ? "STUDENT" : role; }
    /** 仅学院审核账号可通过，其余角色给出业务错误提示 */
    public static void requireReviewer() {
        if (!"REVIEWER".equals(requireRole())) throw new BusinessException("综测审核仅限学院审核账号操作");
    }
    /** 仅系统管理员可通过，用于学院字典、学生学院与审核员分工维护 */
    public static void requireAdmin() {
        if (!"ADMIN".equals(requireRole())) throw new BusinessException("该操作仅限管理员");
    }
    /** 学院审核或管理员可通过，用于综测审核相关操作 */
    public static void requireReviewerOrAdmin() {
        String role = requireRole();
        if (!"REVIEWER".equals(role) && !"ADMIN".equals(role)) {
            throw new BusinessException("该操作仅限学院审核或管理员");
        }
    }
    public static void clear() { USER_ID.remove(); ROLE.remove(); }
}
