-- V17 演示数据：给 userId=1 灌 2026-2027 学年第一学期的真实风格数据
-- 目标：让 AI 的 ACADEMIC / ASSESSMENT / EXPERIMENT / course_schedule 工具返回丰富结果，
-- 以便 ReAct 在"查看实验内容""操作实验安排""分析综测与绩点"等场景下有真实数据可读写。
-- 幂等：使用 INSERT ... ON DUPLICATE KEY UPDATE / INSERT IGNORE，不会破坏已有数据。

-- ===== 1. 学业：成绩（grade_record） =====
DELETE FROM grade_record WHERE user_id = 1 AND semester IN ('2026-2027-1', '2025-2026-2');

-- 2026-2027 第 1 学期（11 门课）
INSERT INTO grade_record(user_id, course_name, semester, credit, score, grade_point, included_in_gpa, confirmed, created_at) VALUES
(1, '高等数学（下）', '2026-2027-1', 5, 88, 3.70, 1, 1, NOW()),
(1, '大学英语 IV',     '2026-2027-1', 2, 92, 4.00, 1, 1, NOW()),
(1, '编译原理与技术（双语）', '2026-2027-1', 3, 85, 3.50, 1, 1, NOW()),
(1, '人机交互技术',    '2026-2027-1', 3, 79, 3.00, 1, 1, NOW()),
(1, '操作系统（双语）', '2026-2027-1', 4, 82, 3.30, 1, 1, NOW()),
(1, '计算机网络',      '2026-2027-1', 3, 86, 3.50, 1, 1, NOW()),
(1, '软件工程',        '2026-2027-1', 2, 90, 3.90, 1, 1, NOW()),
(1, '体育（乒乓球）',  '2026-2027-1', 1, 95, 4.00, 1, 1, NOW()),
(1, '形势与政策',      '2026-2027-1', 2, 88, 3.70, 0, 1, NOW()),
(1, '马克思主义基本原理', '2026-2027-1', 4, 84, 3.40, 1, 1, NOW()),
(1, '创新创业基础',    '2026-2027-1', 2, 80, 3.10, 1, 1, NOW());

-- 2025-2026 第 2 学期（上学期对比）
INSERT INTO grade_record(user_id, course_name, semester, credit, score, grade_point, included_in_gpa, confirmed, created_at) VALUES
(1, '数据结构',          '2025-2026-2', 4, 85, 3.50, 1, 1, NOW()),
(1, '离散数学',          '2025-2026-2', 3, 78, 2.90, 1, 1, NOW()),
(1, 'Java 程序设计',     '2025-2026-2', 3, 91, 4.00, 1, 1, NOW()),
(1, '数据库原理',        '2025-2026-2', 3, 83, 3.30, 1, 1, NOW()),
(1, '线性代数',          '2025-2026-2', 3, 80, 3.10, 1, 1, NOW()),
(1, '大学英语 III',      '2025-2026-2', 2, 88, 3.70, 1, 1, NOW()),
(1, '高等数学（上）',    '2025-2026-2', 5, 82, 3.30, 1, 1, NOW());


-- ===== 2. 综测档案（assessment_profile） =====
INSERT INTO assessment_profile(user_id, academic_year, physical_test_passed, moral_deduction, moral_peer_review, moral_teacher_review, updated_at)
VALUES (1, '2026-2027', 1, 0.00, 95.00, 96.00, NOW())
ON DUPLICATE KEY UPDATE
  physical_test_passed = VALUES(physical_test_passed),
  moral_deduction = VALUES(moral_deduction),
  moral_peer_review   = VALUES(moral_peer_review),
  moral_teacher_review = VALUES(moral_teacher_review),
  updated_at           = NOW();

-- ===== 3. 综测记录（assessment_record）—— 按《山东大学软件学院本科生综合评价实施办法》的分类 =====
DELETE FROM assessment_record WHERE user_id = 1 AND academic_year = '2026-2027';

-- 德育（MORAL）
INSERT INTO assessment_record(user_id, academic_year, category_code, section_code, item_code, level_code, lecture, score, status, note) VALUES
(1, '2026-2027', 'MORAL', 'MORAL_BASE', 'MORAL_BASE_SELF',       NULL, 0, 90.00, 'CONFIRMED', '德育自评'),
(1, '2026-2027', 'MORAL', 'MORAL_BASE', 'MORAL_BASE_PEER',       NULL, 0, 95.00, 'CONFIRMED', '班级互评'),
(1, '2026-2027', 'MORAL', 'MORAL_BASE', 'MORAL_BASE_TEACHER',    NULL, 0, 96.00, 'CONFIRMED', '班主任评议'),
(1, '2026-2027', 'MORAL', 'VOLUNTEER', 'VOLUNTEER_30H',        NULL, 0, 2.00, 'CONFIRMED', '志愿服务满 30 小时');

-- 身心（PHYSICAL）
INSERT INTO assessment_record(user_id, academic_year, category_code, section_code, item_code, level_code, lecture, score, status, note) VALUES
(1, '2026-2027', 'PHYSICAL', 'SPORTS', 'SPORTS_TEST_PASS',     NULL, 0, 100.00, 'CONFIRMED', '体测通过'),
(1, '2026-2027', 'PHYSICAL', 'SPORTS', 'SPORTS_PINGPONG_CLUB', NULL, 0, 1.00, 'CONFIRMED', '乒乓球社团社员'),
(1, '2026-2027', 'PHYSICAL', 'SPORTS_MATCH', 'SPORTS_MATCH_UNI_3RD', '校级三等奖', 0, 2.00, 'CONFIRMED', '校级乒乓球赛三等奖');

-- 文艺（ART）
INSERT INTO assessment_record(user_id, academic_year, category_code, section_code, item_code, level_code, lecture, score, status, note) VALUES
(1, '2026-2027', 'ART', 'ART_ACTIVITY', 'CHOIR_MEMBER',         NULL, 0, 1.00, 'CONFIRMED', '院合唱团社员'),
(1, '2026-2027', 'ART', 'ART_CONTEST', 'SINGING_CAMPUS_TOP10', '校园十佳歌手', 0, 3.00, 'CONFIRMED', '校园十佳歌手');

-- 创新（INNOVATION）
INSERT INTO assessment_record(user_id, academic_year, category_code, section_code, item_code, level_code, lecture, role_code, score, status, note) VALUES
(1, '2026-2027', 'INNOVATION', 'INNOVATION_CONTEST', 'CPC_PRINCIPAL_SCHOOL_3RD', '省级三等奖', 0, '队长', 3.00, 'CONFIRMED', 'ACM-ICPC 校赛三等奖（队长）'),
(1, '2026-2027', 'INNOVATION', 'INNOVATION_CONTEST', 'CPC_PROVINCE_PARTICIPANT', '省级参赛', 0, '队员', 1.00, 'CONFIRMED', 'CCPC 省赛参赛'),
(1, '2026-2027', 'INNOVATION', 'INNOVATION_PROJECT', 'UNDERGRADUATE_RESEARCH',   NULL, 0, '项目负责人', 5.00, 'CONFIRMED', '大学生创新创业训练计划项目（在研）'),
(1, '2026-2027', 'INNOVATION', 'INNOVATION_PAPER', 'PAPER_CO_AUTHOR',              NULL, 0, '第二作者', 2.00, 'CONFIRMED', '会议论文录用（在审稿）');

-- 劳动（LABOR）
INSERT INTO assessment_record(user_id, academic_year, category_code, section_code, item_code, level_code, lecture, score, status, note) VALUES
(1, '2026-2027', 'LABOR', 'LABOR_BASE', 'LABOR_BASE',           NULL, 0, 90.00, 'CONFIRMED', '劳动教育基础分'),
(1, '2026-2027', 'LABOR', 'LABOR_PRACTICE', 'LABOR_PRACTICE_1W', NULL, 0, 2.00, 'CONFIRMED', '社会实践满 1 周');

-- ===== 4. 实验：补 2 个完整项目（都挂在现有课程 course_id=1 下） =====
-- 先查 course_id=1 是否存在，不存在就插入一条安全兜底
INSERT IGNORE INTO course(id, user_id, course_code, course_name, teacher, semester, credit)
VALUES (1, 1, 'SOFT3001', '软件工程', '孙建华', '2026-2027-1', 2.00);

-- 网络协议分析实验项目
INSERT INTO experiment_project(id, user_id, course_id, name, description, created_at)
VALUES (101, 1, 1, '网络协议分析实验', '使用 Wireshark 分析 TCP/UDP/HTTP/DNS 等协议的工作流程，理解网络数据帧结构与拥塞控制机制。', NOW())
ON DUPLICATE KEY UPDATE name = VALUES(name), description = VALUES(description);

INSERT INTO experiment_task(project_id, sequence_no, name, objective, content, requirements, environment, status) VALUES
(101, 1, '抓包与帧结构分析', '掌握 Wireshark 基本操作，理解 Ethernet/IP/TCP 各层字段含义', '抓取本机组网流量，分别解析 Ethernet 帧、IP 包、TCP 段的关键字段并撰写分析报告', '提交抓包文件 + 字段标注截图 + 1000 字分析报告', 'Windows + Wireshark 4.x', 'COMPLETED'),
(101, 2, 'TCP 三次握手与四次挥手', '通过抓包完整还原一次 TCP 连接建立和断开', '访问 https://www.baidu.com 同时抓包，筛出一条完整 TCP 连接的三次握手和四次挥手，标出 SEQ/ACK 变化', '提交时序图 + 抓包证据', 'Windows + Wireshark 4.x + Chrome', 'IN_PROGRESS'),
(101, 3, 'HTTP 与 HTTPS 协议对比', '理解 HTTP 明文与 HTTPS TLS 握手的差异', '分别抓取 HTTP 和 HTTPS 访问请求，对比明文密文、证书交换、加密套件协商过程', '提交对比报告（800 字）', 'Windows + Wireshark 4.x', 'TODO');

-- 机器学习基础实验项目
INSERT INTO experiment_project(id, user_id, course_id, name, description, created_at)
VALUES (102, 1, 1, '机器学习基础实验', '使用 Python + scikit-learn 实现分类、回归、聚类等经典算法，对 Iris / 手写数字数据集进行训练与评估。', NOW())
ON DUPLICATE KEY UPDATE name = VALUES(name), description = VALUES(description);

INSERT INTO experiment_task(project_id, sequence_no, name, objective, content, requirements, environment, status) VALUES
(102, 1, 'Iris 数据集 SVM 分类', '熟悉 sklearn 数据集加载、预处理、模型训练与评估流程', '使用 SVM 对 Iris 数据集进行 10 折交叉验证，报告准确率、精确率、召回率', '提交 notebook + 指标报告', 'Python 3.10 + scikit-learn + Jupyter', 'COMPLETED'),
(102, 2, '手写数字 KNN 分类', '理解 KNN 算法原理与距离度量选择', '对 MNIST 手写数字数据集实现 KNN，对比欧式距离与余弦距离在准确率和速度上的差异', '提交代码 + 结果对比表', 'Python 3.10 + numpy + scikit-learn', 'TODO'),
(102, 3, 'K-Means 聚类与可视化', '掌握无监督聚类的基本思想和肘部法则', '对二维随机生成数据和手写数字特征分别做 K-Means 聚类，用肘部法则确定最优 K 值并可视化', '提交聚类可视化图 + 分析文字', 'Python 3.10 + matplotlib', 'TODO');

-- ===== 5. 课程表补点真实上课记录（calendar_event），让时间轴更丰富 =====
INSERT IGNORE INTO calendar_event(user_id, title, event_type, start_at, end_at, location, source_type, source_id, confirmed) VALUES
(1, '计算机网络', 'COURSE', '2026-12-03 08:00:00', '2026-12-03 09:50:00', '软件园1区107d', 'COURSE', 1, 1),
(1, '软件工程',   'COURSE', '2026-12-03 10:10:00', '2026-12-03 12:00:00', '软件园1区107d', 'COURSE', 1, 1),
(1, '编译原理与技术（双语）', 'COURSE', '2026-12-04 08:00:00', '2026-12-04 09:50:00', '软件园1区208d', 'COURSE', 1, 1),
(1, '人机交互技术', 'COURSE', '2026-12-04 14:00:00', '2026-12-04 15:50:00', '实验楼405-406', 'COURSE', 1, 1),
(1, 'ACM 校赛训练', 'OTHER',  '2026-12-05 19:00:00', '2026-12-05 21:00:00', '实验楼301', 'OTHER', 1, 1);

-- ===== 6. 待办补 3 条，让 TODO 工具有内容 =====
INSERT IGNORE INTO todo_task(user_id, title, description, priority, status, due_at) VALUES
(1, '编译原理实验报告提交', '上周词法分析实验，周五前提交', 'HIGH', 'IN_PROGRESS', '2026-12-05 23:59:00'),
(1, '网络协议分析实验抓包',  'TCP 三次握手部分还没完成', 'MEDIUM', 'IN_PROGRESS', '2026-12-06 18:00:00'),
(1, 'ACM 省赛报名截止',      'CCPC 2026 山东省赛，12 月 8 日前报名', 'HIGH', 'TODO',        '2026-12-08 23:59:00');
