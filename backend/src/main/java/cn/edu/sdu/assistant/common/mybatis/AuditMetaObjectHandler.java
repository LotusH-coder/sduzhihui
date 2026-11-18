package cn.edu.sdu.assistant.common.mybatis;

import cn.edu.sdu.assistant.common.security.UserContext;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

/**
 * 审计字段自动填充：写入当前登录用户。
 * 仅在实体声明了 createdBy / updatedBy 字段时生效；未登录（如系统任务）保持为空。
 */
@Component
public class AuditMetaObjectHandler implements MetaObjectHandler {

    @Override
    public void insertFill(MetaObject metaObject) {
        Long userId = UserContext.userIdOrNull();
        if (userId == null) return;
        strictInsertFill(metaObject, "createdBy", Long.class, userId);
        strictInsertFill(metaObject, "updatedBy", Long.class, userId);
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        Long userId = UserContext.userIdOrNull();
        if (userId == null) return;
        strictUpdateFill(metaObject, "updatedBy", Long.class, userId);
    }
}
