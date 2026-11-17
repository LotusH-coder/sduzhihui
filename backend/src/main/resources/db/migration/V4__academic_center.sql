ALTER TABLE curriculum_plan
  ADD COLUMN source_document VARCHAR(255) NULL AFTER source_attachment_id,
  ADD COLUMN scope_source_document VARCHAR(255) NULL AFTER source_document;

ALTER TABLE curriculum_plan
  ADD UNIQUE KEY uk_curriculum_plan(grade_year, major, plan_version);

CREATE TABLE curriculum_requirement (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  plan_id BIGINT NOT NULL,
  category_code VARCHAR(64) NOT NULL,
  category_name VARCHAR(128) NOT NULL,
  group_name VARCHAR(64) NOT NULL,
  course_attribute VARCHAR(20) NOT NULL,
  required_credits DECIMAL(7,2) NOT NULL,
  sort_order INT NOT NULL,
  UNIQUE KEY uk_requirement_category(plan_id, category_code),
  INDEX idx_requirement_plan(plan_id, sort_order)
);

CREATE TABLE curriculum_course (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  plan_id BIGINT NOT NULL,
  requirement_id BIGINT NOT NULL,
  group_name VARCHAR(128) NOT NULL,
  semester VARCHAR(40),
  course_code VARCHAR(64) NOT NULL,
  course_name VARCHAR(128) NOT NULL,
  credit DECIMAL(7,2) NOT NULL,
  UNIQUE KEY uk_curriculum_course(plan_id, course_code, group_name),
  INDEX idx_curriculum_course_code(plan_id, course_code)
);

CREATE TABLE user_curriculum_plan (
  user_id BIGINT PRIMARY KEY,
  plan_id BIGINT NOT NULL,
  selected_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE grade_record
  ADD COLUMN course_code VARCHAR(64) NULL AFTER user_id,
  ADD COLUMN requirement_id BIGINT NULL AFTER semester,
  ADD COLUMN passed TINYINT NULL AFTER grade_point,
  ADD COLUMN source_attachment_id BIGINT NULL AFTER confirmed,
  ADD COLUMN updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP AFTER created_at,
  ADD INDEX idx_grade_user_semester(user_id, semester),
  ADD INDEX idx_grade_requirement(requirement_id);

INSERT INTO curriculum_plan(name, grade_year, major, plan_version, source_document, scope_source_document, confirmed)
VALUES
  ('软件学院2024级软件工程培养方案', 2024, '软件工程', 'SDU-SC-2024-V1', '软件学院2024级各专业修读学分要求', '软件学院2024级各专业限选课程修读范围（推免）', 1),
  ('软件学院2024级软件工程（人工智能新工科）培养方案', 2024, '软件工程(人工智能新工科)', 'SDU-SC-2024-V1', '软件学院2024级各专业修读学分要求', '软件学院2024级各专业限选课程修读范围（推免）', 1),
  ('软件学院2024级软件工程（网络空间安全新工科）培养方案', 2024, '软件工程(网络空间安全新工科)', 'SDU-SC-2024-V1', '软件学院2024级各专业修读学分要求', '软件学院2024级各专业限选课程修读范围（推免）', 1),
  ('软件学院2024级大型工业软件与人工智能技术菁英班培养方案', 2024, '软件工程（大型工业软件与人工智能技术菁英班）', 'SDU-SC-2024-V1', '软件学院2024级各专业修读学分要求', '软件学院2024级各专业限选课程修读范围（推免）', 1),
  ('软件学院2024级数字媒体技术培养方案', 2024, '数字媒体技术', 'SDU-SC-2024-V1', '软件学院2024级各专业修读学分要求', '软件学院2024级各专业限选课程修读范围（推免）', 1),
  ('软件学院2024级数据科学与大数据技术培养方案', 2024, '数据科学与大数据技术', 'SDU-SC-2024-V1', '软件学院2024级各专业修读学分要求', '软件学院2024级各专业限选课程修读范围（推免）', 1)
ON DUPLICATE KEY UPDATE
  name = VALUES(name), source_document = VALUES(source_document),
  scope_source_document = VALUES(scope_source_document), confirmed = 1;

INSERT INTO curriculum_requirement(plan_id, category_code, category_name, group_name, course_attribute, required_credits, sort_order)
SELECT p.id, t.category_code, t.category_name, t.group_name, t.course_attribute,
  CASE t.category_code
    WHEN 'MAJOR_REQUIRED' THEN c.major_required
    WHEN 'MAJOR_LIMITED' THEN c.major_limited
    WHEN 'MAJOR_ELECTIVE' THEN c.major_elective
    ELSE t.required_credits
  END,
  t.sort_order
FROM curriculum_plan p
JOIN (
  SELECT '软件工程' AS major, 101.0 AS major_required, 11.0 AS major_limited, 5.0 AS major_elective
  UNION ALL SELECT '软件工程(人工智能新工科)', 104.5, 7.5, 5.0
  UNION ALL SELECT '软件工程(网络空间安全新工科)', 110.5, 4.5, 2.0
  UNION ALL SELECT '软件工程（大型工业软件与人工智能技术菁英班）', 105.5, 11.0, 0.5
  UNION ALL SELECT '数字媒体技术', 97.0, 9.0, 11.0
  UNION ALL SELECT '数据科学与大数据技术', 109.0, 2.5, 5.5
) c ON c.major = p.major
CROSS JOIN (
  SELECT 'GENERAL_REQUIRED' AS category_code, '通识教育必修课程' AS category_name, '专业培养计划' AS group_name, 'REQUIRED' AS course_attribute, 31.0 AS required_credits, 10 AS sort_order
  UNION ALL SELECT 'MAJOR_REQUIRED', '学科平台基础+专业基础+专业核心课程', '专业培养计划', 'REQUIRED', 0.0, 20
  UNION ALL SELECT 'MAJOR_LIMITED', '专业限选课程', '专业培养计划', 'LIMITED', 0.0, 30
  UNION ALL SELECT 'MAJOR_ELECTIVE', '专业任选课程', '专业培养计划', 'ELECTIVE', 0.0, 40
  UNION ALL SELECT 'CORE_SCIENCE', '通识核心·科技素养', '通识教育核心课程', 'ELECTIVE', 2.0, 51
  UNION ALL SELECT 'CORE_HUMANITIES', '通识核心·人文素养', '通识教育核心课程', 'ELECTIVE', 2.0, 52
  UNION ALL SELECT 'CORE_ART', '通识核心·艺术审美', '通识教育核心课程', 'ELECTIVE', 2.0, 53
  UNION ALL SELECT 'CORE_HEALTH', '通识核心·生命健康', '通识教育核心课程', 'ELECTIVE', 2.0, 54
  UNION ALL SELECT 'GENERAL_ELECTIVE', '通识教育选修课程', '专业培养计划', 'ELECTIVE', 2.0, 60
  UNION ALL SELECT 'INTERNATIONAL', '通选类国际化课程（国际学分）', '专业培养计划', 'ELECTIVE', 2.0, 70
  UNION ALL SELECT 'KEY_IMPROVEMENT', '重点提升计划', '其他计划', 'REQUIRED', 12.0, 80
  UNION ALL SELECT 'INNOVATION', '创新创业计划（齐鲁创业、稷下创新）', '其他计划', 'ELECTIVE', 4.0, 90
  UNION ALL SELECT 'QUALITY_DEVELOPMENT', '素质拓展计划（由辅导员考核）', '其他计划', 'OTHER', 4.0, 100
) t
WHERE p.grade_year = 2024 AND p.plan_version = 'SDU-SC-2024-V1'
ON DUPLICATE KEY UPDATE
  category_name = VALUES(category_name), group_name = VALUES(group_name),
  course_attribute = VALUES(course_attribute), required_credits = VALUES(required_credits), sort_order = VALUES(sort_order);

INSERT INTO curriculum_course(plan_id, requirement_id, group_name, semester, course_code, course_name, credit)
SELECT p.id, r.id, v.group_name, v.semester, v.course_code, v.course_name, v.credit
FROM curriculum_plan p
JOIN curriculum_requirement r ON r.plan_id = p.id AND r.category_code = 'MAJOR_LIMITED'
JOIN (
  SELECT '软件工程' AS major, '媒体与可视化方向课模块' AS group_name, '2026-2027-1' AS semester, 'SD03030831' AS course_code, '数字图像处理(双语)' AS course_name, 2.5 AS credit
  UNION ALL SELECT '软件工程', '媒体与可视化方向课模块', '2026-2027-1', 'SD03030530', '人机交互技术', 2.5
  UNION ALL SELECT '软件工程', '媒体与可视化方向课模块', '2026-2027-2', 'SD03030321', '计算机图形学(双语)', 3.5
  UNION ALL SELECT '软件工程', '媒体与可视化方向课模块', '2026-2027-2', 'SD03032360', '增强现实', 3.5
  UNION ALL SELECT '软件工程', '网络空间安全方向模块', '2026-2027-1', 'SD03031020', '信息安全导论', 3.5
  UNION ALL SELECT '软件工程', '网络空间安全方向模块', '2026-2027-1', 'SD03032260', '系统安全', 2.5
  UNION ALL SELECT '软件工程', '网络空间安全方向模块', '2026-2027-2', 'SD03031340', '安全协议与标准', 2.5
  UNION ALL SELECT '软件工程', '网络空间安全方向模块', '2026-2027-2', 'SD03032440', '网络安全', 2.5
  UNION ALL SELECT '软件工程', '智能技术方向模块', '2026-2027-1', 'SD03032170', '最优化方法', 3.0
  UNION ALL SELECT '软件工程', '智能技术方向模块', '2026-2027-1', 'SD03032640', '深度学习及应用', 2.5
  UNION ALL SELECT '软件工程', '智能技术方向模块', '2026-2027-2', 'SD03032650', '机器学习基础', 2.5
  UNION ALL SELECT '软件工程', '智能技术方向模块', '2026-2027-2', 'SD03032AB0', '大模型基础与实践', 3.0
  UNION ALL SELECT '软件工程', '数据科学方向模块', '2026-2027-1', 'SD03031400', '非关系型数据库', 2.5
  UNION ALL SELECT '软件工程', '数据科学方向模块', '2026-2027-1', 'SD03031390', '数据科学导论', 2.0
  UNION ALL SELECT '软件工程', '数据科学方向模块', '2026-2027-2', 'SD03030711', '数据仓库数据挖掘(双语)', 3.5
  UNION ALL SELECT '软件工程', '数据科学方向模块', '2026-2027-2', 'SD03031410', 'Web数据管理', 3.0
  UNION ALL SELECT '数字媒体技术', '虚拟现实方向模块', '2026-2027-1', 'SD03032460', '游戏引擎应用', 4.0
  UNION ALL SELECT '数字媒体技术', '虚拟现实方向模块', '2026-2027-2', 'SD03032360', '增强现实', 3.5
  UNION ALL SELECT '数字媒体技术', '虚拟现实方向模块', '2026-2027-2', 'SD03032AF0', '虚拟现实实践', 2.0
  UNION ALL SELECT '数字媒体技术', '智能媒体方向模块', '2026-2027-1', 'SD03032B40', '智能媒体分析与生成', 3.0
  UNION ALL SELECT '数字媒体技术', '智能媒体方向模块', '2026-2027-2', 'SD03032B90', '智能媒体实践 II', 4.0
  UNION ALL SELECT '数字媒体技术', '智能媒体方向模块', '2026-2027-2', 'SD03032560', '多媒体计算', 2.5
  UNION ALL SELECT '数据科学与大数据技术', '大数据专业限选课组', '2025-2026-2', 'SD03032640', '深度学习及应用', 2.5
  UNION ALL SELECT '软件工程(人工智能新工科)', '人工智能专业限选课组', '2026-2027-1', 'SD03032130', '自然语言处理', 2.5
  UNION ALL SELECT '软件工程(人工智能新工科)', '人工智能专业限选课组', '2026-2027-1', 'SD03032350', '信息检索', 2.5
  UNION ALL SELECT '软件工程(人工智能新工科)', '人工智能专业限选课组', '2026-2027-1', 'SD03032490', '计算机视觉', 2.5
  UNION ALL SELECT '软件工程(人工智能新工科)', '人工智能专业限选课组', '2026-2027-1', 'SD03032590', '生物信息计算(双语)', 2.5
  UNION ALL SELECT '软件工程(人工智能新工科)', '人工智能专业限选课组', '2026-2027-1', 'SD03032BE0', '算法设计实践', 2.0
  UNION ALL SELECT '软件工程(人工智能新工科)', '人工智能专业限选课组', '2026-2027-2', 'SD03032570', '智能机器人与算法设计', 2.5
  UNION ALL SELECT '软件工程(人工智能新工科)', '人工智能专业限选课组', '2026-2027-2', 'SD03032580', '图像与视频处理(双语)', 2.5
  UNION ALL SELECT '软件工程(网络空间安全新工科)', '网络空间安全专业限选课组', '2026-2027-2', 'SD03031220', '软件测试技术', 2.5
  UNION ALL SELECT '软件工程(网络空间安全新工科)', '网络空间安全专业限选课组', '2026-2027-2', 'SD03031230', '软件项目管理', 2.0
  UNION ALL SELECT '软件工程（大型工业软件与人工智能技术菁英班）', '工业软件菁英班专业限选课组', '2026-2027-1', 'SD03030321', '计算机图形学(双语)', 3.5
  UNION ALL SELECT '软件工程（大型工业软件与人工智能技术菁英班）', '工业软件菁英班专业限选课组', '2026-2027-1', 'SD030328C0', 'ERP原理与应用', 2.5
  UNION ALL SELECT '软件工程（大型工业软件与人工智能技术菁英班）', '工业软件菁英班专业限选课组', '2026-2027-2', 'SD030328F0', '智能制造技术', 2.0
  UNION ALL SELECT '软件工程（大型工业软件与人工智能技术菁英班）', '工业软件菁英班专业限选课组', '2026-2027-2', 'SD03032B00', '虚拟现实与人机交互技术', 3.0
) v ON v.major = p.major
WHERE p.grade_year = 2024 AND p.plan_version = 'SDU-SC-2024-V1'
ON DUPLICATE KEY UPDATE
  requirement_id = VALUES(requirement_id), semester = VALUES(semester),
  course_name = VALUES(course_name), credit = VALUES(credit);
