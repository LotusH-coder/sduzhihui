package cn.edu.sdu.assistant.knowledge.mapper;

import cn.edu.sdu.assistant.knowledge.dto.KnowledgeSearchRow;
import cn.edu.sdu.assistant.knowledge.entity.KnowledgeDocument;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface KnowledgeDocumentMapper extends BaseMapper<KnowledgeDocument> {

    /**
     * 全文 + 元数据兜底搜索。ngram 全文索引覆盖 title/content_text，
     * LIKE 兜底覆盖 summary/project_name/keywords（含仅存档、无正文的文档）。
     * 有查询词时按相关度排序；无查询词时按创建时间倒序。
     * LEFT(content_text, 500) 仅用于生成命中片段，完整正文走详情接口。
     */
    @Select("""
            <script>
            SELECT id, attachment_id AS attachmentId, doc_type AS docType, title, course_id AS courseId,
                   semester, project_name AS projectName, keywords, summary,
                   LEFT(content_text, 500) AS contentText, index_status AS indexStatus,
                   created_at AS createdAt, updated_at AS updatedAt,
                   IF(#{query} IS NULL OR #{query} = '', 0,
                      MATCH(title, content_text) AGAINST(#{query} IN BOOLEAN MODE)) AS relevance
            FROM knowledge_document
            WHERE user_id = #{userId} AND deleted = 0
            <if test="courseId != null"> AND course_id = #{courseId}</if>
            <if test="semester != null and semester != ''"> AND semester = #{semester}</if>
            <if test="docType != null and docType != ''"> AND doc_type = #{docType}</if>
            <if test="indexStatus != null and indexStatus != ''"> AND index_status = #{indexStatus}</if>
            <if test="query != null and query != ''">
                AND (
                    MATCH(title, content_text) AGAINST(#{query} IN BOOLEAN MODE)
                    OR title LIKE CONCAT('%', #{query}, '%')
                    OR content_text LIKE CONCAT('%', #{query}, '%')
                    OR summary LIKE CONCAT('%', #{query}, '%')
                    OR project_name LIKE CONCAT('%', #{query}, '%')
                    OR JSON_SEARCH(keywords, 'all', CONCAT('%', #{query}, '%')) IS NOT NULL
                )
            </if>
            ORDER BY relevance DESC, created_at DESC
            LIMIT #{offset}, #{size}
            </script>
            """)
    List<KnowledgeSearchRow> search(@Param("userId") Long userId, @Param("query") String query,
                                    @Param("courseId") Long courseId, @Param("semester") String semester,
                                    @Param("docType") String docType, @Param("indexStatus") String indexStatus,
                                    @Param("offset") int offset, @Param("size") int size);

    @Select("""
            <script>
            SELECT COUNT(*)
            FROM knowledge_document
            WHERE user_id = #{userId} AND deleted = 0
            <if test="courseId != null"> AND course_id = #{courseId}</if>
            <if test="semester != null and semester != ''"> AND semester = #{semester}</if>
            <if test="docType != null and docType != ''"> AND doc_type = #{docType}</if>
            <if test="indexStatus != null and indexStatus != ''"> AND index_status = #{indexStatus}</if>
            <if test="query != null and query != ''">
                AND (
                    MATCH(title, content_text) AGAINST(#{query} IN BOOLEAN MODE)
                    OR title LIKE CONCAT('%', #{query}, '%')
                    OR content_text LIKE CONCAT('%', #{query}, '%')
                    OR summary LIKE CONCAT('%', #{query}, '%')
                    OR project_name LIKE CONCAT('%', #{query}, '%')
                    OR JSON_SEARCH(keywords, 'all', CONCAT('%', #{query}, '%')) IS NOT NULL
                )
            </if>
            </script>
            """)
    long countSearch(@Param("userId") Long userId, @Param("query") String query,
                     @Param("courseId") Long courseId, @Param("semester") String semester,
                     @Param("docType") String docType, @Param("indexStatus") String indexStatus);
}
