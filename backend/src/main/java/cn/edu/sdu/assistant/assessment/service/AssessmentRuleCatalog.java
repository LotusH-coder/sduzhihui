package cn.edu.sdu.assistant.assessment.service;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.List;

/**
 * 综测规则目录。规则值来自学院正式文件；标注“学院执行口径”的条目来自用户确认的补充说明。
 * 规则集中在本类，数据库只记录版本与来源，避免百余行分值散落在 SQL 中。
 */
public final class AssessmentRuleCatalog {
    public static final String RULE_ACADEMIC_YEAR = "2026-2027";
    public static final String RULE_VERSION = "SDU-SC-ASSESS-2026-V1";
    public static final String SOURCE_DOCUMENT = "山东大学软件学院本科生综合评价实施办法0927(1) (1).pdf";
    public static final String RULE_NOTE = "依据学院正式文件整理；讲座类基础分为学院执行口径（用户确认），不冒充文件原文。";

    public static final BigDecimal ZERO = new BigDecimal("0.00");
    public static final BigDecimal PHYSICAL_CAP = new BigDecimal("15");
    public static final BigDecimal ART_CAP = new BigDecimal("15");
    public static final BigDecimal LABOR_CAP = new BigDecimal("25");
    public static final BigDecimal INNOVATION_CAP = new BigDecimal("45");

    private static final List<Option> STANDARD_LEVELS = List.of(
            opt("COLLEGE", "院级"), opt("SCHOOL", "校级"), opt("PROVINCIAL", "省级"), opt("NATIONAL", "国家级"));
    private static final List<Option> EXTENDED_LEVELS = List.of(
            opt("COLLEGE", "院级"), opt("SCHOOL", "校级"), opt("MUNICIPAL", "地市级"),
            opt("PROVINCIAL", "省部级"), opt("NATIONAL", "国家级"));
    private static final List<Option> INDIVIDUAL_TEAM = List.of(
            opt("INDIVIDUAL", "个人项目"), opt("TEAM", "集体项目（上场主力队员）"));
    private static final List<Option> RANK_AWARDS = List.of(
            opt("FIRST", "第一名"), opt("SECOND", "第二名"), opt("THIRD", "第三名"),
            opt("OTHER", "其他名次"), opt("EXCELLENT", "优秀奖"));
    private static final List<Option> PHYSICAL_AWARDS = List.of(
            opt("FIRST", "第一名"), opt("SECOND", "第二名"), opt("THIRD", "第三名"),
            opt("OTHER", "其他名次"), opt("EXCELLENT", "优秀奖"),
            opt("GRADE_FIRST", "一等奖（按等级评定）"), opt("GRADE_SECOND", "二等奖（按等级评定）"),
            opt("GRADE_THIRD", "三等奖（按等级评定）"), opt("GRADE_EXCELLENT", "优秀奖（按等级评定）"));
    private static final List<Option> PRACTICE_GRADES = List.of(
            opt("GOOD", "良及以上"), opt("PASS", "合格"));
    private static final List<Option> SOCIAL_ROLES = List.of(
            opt("MAIN", "主要负责人"), opt("OTHER", "其他学生干部（递减1.5分）"));
    private static final List<Option> HONOR_TYPES = List.of(
            opt("COLLECTIVE", "集体荣誉"), opt("PERSONAL", "个人荣誉"));
    private static final List<Option> TEAM_ROLES = List.of(
            opt("LEADER", "负责人"), opt("SECOND", "第二成员"), opt("THIRD", "第三成员"),
            opt("OTHER", "第四成员及以后"), opt("INDIVIDUAL", "个人"));
    private static final List<Option> DORM_ROLES = List.of(
            opt("LEADER", "宿舍长/主要负责人"), opt("MEMBER", "其他成员"));
    private static final List<Option> DORM_CULTURE_ROLES = List.of(
            opt("LEADER", "主要负责人"), opt("MEMBER", "其他成员"), opt("INDIVIDUAL", "个人奖项"));
    private static final List<Option> STAR_LEVELS = List.of(
            opt("FIVE_STAR", "五星级宿舍"), opt("FOUR_STAR", "四星级宿舍"), opt("THREE_STAR", "三星级宿舍"));
    private static final List<Option> DORM_CULTURE_AWARDS = List.of(
            opt("FIRST", "一等奖"), opt("SECOND", "二等奖"), opt("THIRD", "三等奖及其他奖"));
    private static final List<Option> CAREER_AWARDS = List.of(
            opt("FIRST", "一等奖"), opt("SECOND", "二等奖"), opt("THIRD", "三等奖"));
    private static final List<Option> PROJECT_ROLES = List.of(
            opt("HOST", "主持人"), opt("TOP3", "除主持人外前三位成员"), opt("OTHER", "其他成员"));
    private static final List<Option> PROJECT_RESULTS = List.of(
            opt("NORMAL", "正常结题"), opt("EXCELLENT", "结题优秀（分值翻倍）"));
    private static final List<Option> PAPER_ROLES = List.of(
            opt("FIRST", "第一作者"), opt("CO_FIRST", "共同第一作者"), opt("OTHER", "其他作者（不计分）"));
    private static final List<Option> PATENT_TYPES = List.of(
            opt("INVENTION", "国家发明专利"), opt("SOFTWARE", "软件著作权"),
            opt("UTILITY", "实用新型专利"), opt("APPEARANCE", "外观专利"));
    private static final List<Option> PATENT_ROLES = List.of(
            opt("FIRST", "第一发明人"), opt("OTHER", "其他（不计分）"));
    private static final List<Option> TRANSFER_STATUS = List.of(
            opt("TRANSFERRED", "已实施转让"), opt("NOT_TRANSFERRED", "未实施转让"));
    private static final List<Option> COMPETITION_CLASSES = List.of(
            opt("A_PLUS", "A+类"), opt("A", "A类"), opt("A_MINUS", "A－类"), opt("B", "B类"),
            opt("C", "C类"), opt("D", "D类"), opt("E", "E类"));
    private static final List<Option> COMPETITION_BASE_AWARDS = List.of(
            opt("NATIONAL_1", "国家一等奖"), opt("NATIONAL_2", "国家二等奖"),
            opt("NATIONAL_3_OR_PROVINCIAL_1", "国家三等奖 / 省级一等奖"),
            opt("PROVINCIAL_2_OR_SCHOOL_1", "省级二等奖 / 校级一等奖"),
            opt("SCHOOL_2", "校级二等奖"));
    private static final List<Option> MEMBER_RANKS = List.of(
            opt("R1_3", "第1-3位"), opt("R4_5", "第4-5位"), opt("R6_7", "第6-7位"),
            opt("R8_9", "第8-9位"), opt("R10_PLUS", "第10位及以后"));
    private static final List<Option> STARTUP_ROLES = List.of(
            opt("LEGAL_FULL", "法人：满1年且盈利，占股≥30%"),
            opt("LEGAL_PARTIAL", "法人：6个月至不足1年，占股≥30%"),
            opt("SHAREHOLDER", "主要股东：满1年且盈利，占股≥10%"));
    private static final List<Option> EXCHANGE_LEVELS = List.of(
            opt("LONG", "长期项目（90天以上）"), opt("SHORT", "短期项目（90天及以下）"));
    private static final List<Option> BREAKTHROUGH_AWARDS = List.of(
            opt("A_PLUS_NATIONAL_1", "A+类国家一等奖"), opt("A_PLUS_NATIONAL_2", "A+类国家二等奖"),
            opt("A_PLUS_NATIONAL_3", "A+类国家三等奖"), opt("OTHER_MANUAL", "其他等级（填写学院认定分）"));
    private static final List<Option> INTERNATIONAL_LEVELS = List.of(
            opt("DOMESTIC_3M", "境内实习3个月及以上"), opt("DOMESTIC_6M", "境内实习6个月及以上"),
            opt("OVERSEAS_3M", "境外实习3个月及以上"));
    private static final List<Option> INTERNATIONAL_MODES = List.of(
            opt("OFFLINE", "线下实习"), opt("ONLINE", "线上实习（减8分）"));

    private static final List<CategoryRule> CATEGORIES = List.of(
            new CategoryRule("PHYSICAL", "身心素养", PHYSICAL_CAP, List.of(
                    new SectionRule("BASE", "基础性评价", new BigDecimal("9"),
                            "参加院级/校级/省级/国家级体育活动每次1/2/4/6分；体测不达标时本项为0分。",
                            List.of(ItemRule.builder()
                                    .code("PHYSICAL_ACTIVITY").name("体育活动").scoreMode("LEVEL_ACTIVITY")
                                    .description("个人或集体参加体育活动，每次按级别计分。")
                                    .lectureAllowed(true).cap(new BigDecimal("6")).levels(STANDARD_LEVELS)
                                    .note("讲座类按学院执行口径：院级0.5分、校级1分；其他级别文件未明确，暂不支持。")
                                    .build())),
                    new SectionRule("ACHIEVEMENT", "成果性评价", new BigDecimal("6"),
                            "体育竞赛获奖不累计，按单次最高得分计算。",
                            List.of(ItemRule.builder()
                                    .code("PHYSICAL_COMPETITION").name("体育竞赛获奖").scoreMode("COMPETITION")
                                    .description("按级别、个人/集体项目和获奖名次计分，取单次最高。")
                                    .reviewOverride(true).cap(new BigDecimal("6")).levels(STANDARD_LEVELS)
                                    .roles(INDIVIDUAL_TEAM).awards(PHYSICAL_AWARDS)
                                    .note("国家级/省级按“一二三等奖”评定的，需填写学院领导小组审议后的认定分；校级/院级按文件折算。")
                                    .build()))
            )),
            new CategoryRule("ART", "文艺素养", ART_CAP, List.of(
                    new SectionRule("BASE", "基础性评价", new BigDecimal("9"),
                            "参加院级/校级/省级/国家级美育活动每次1/2/4/6分。",
                            List.of(ItemRule.builder()
                                    .code("ART_ACTIVITY").name("美育活动").scoreMode("LEVEL_ACTIVITY")
                                    .description("个人或集体参加艺术社团、艺术实践等活动，每次按级别计分。")
                                    .lectureAllowed(true).cap(new BigDecimal("6")).levels(STANDARD_LEVELS)
                                    .note("讲座类按学院执行口径：院级0.5分、校级1分；其他级别文件未明确，暂不支持。")
                                    .build())),
                    new SectionRule("ACHIEVEMENT", "成果性评价", new BigDecimal("6"),
                            "艺术比赛获奖不累计，按单次最高得分计算。",
                            List.of(ItemRule.builder()
                                    .code("ART_COMPETITION").name("艺术比赛获奖").scoreMode("COMPETITION")
                                    .description("按级别、个人/集体项目和获奖等级计分，取单次最高。")
                                    .cap(new BigDecimal("6")).levels(STANDARD_LEVELS)
                                    .roles(INDIVIDUAL_TEAM).awards(RANK_AWARDS)
                                    .build()))
            )),
            new CategoryRule("LABOR", "劳动素养", LABOR_CAP, List.of(
                    new SectionRule("BASE", "基础性评价", new BigDecimal("15"),
                            "社会工作、社会实践、志愿服务、生涯发展、宿舍劳动分别计分，合计不超过15分。",
                            List.of(
                                    ItemRule.builder()
                                            .code("LABOR_SOCIAL_WORK").name("社会工作任职").scoreMode("FIXED")
                                            .description("在各级学生组织担任学生干部，任职满一学年（含）以上。")
                                            .cap(new BigDecimal("3")).note("固定3分。")
                                            .build(),
                                    ItemRule.builder()
                                            .code("LABOR_PRACTICE").name("社会实践考核").scoreMode("PRACTICE_GRADE")
                                            .description("学年社会实践考核等级。")
                                            .cap(new BigDecimal("3")).awards(PRACTICE_GRADES)
                                            .note("“良”及以上3分，“合格”1分。")
                                            .build(),
                                    ItemRule.builder()
                                            .code("LABOR_VOLUNTEER").name("志愿服务时长").scoreMode("VOLUNTEER_HOURS")
                                            .description("学年志愿服务时长超过20小时。")
                                            .cap(new BigDecimal("5")).quantity(true).quantityLabel("志愿服务时长（小时）")
                                            .note("超过20小时得3分，每超1小时加0.1分，最多加2分。")
                                            .build(),
                                    ItemRule.builder()
                                            .code("LABOR_CAREER_BASE").name("生涯发展活动").scoreMode("ACTIVITY_COUNT")
                                            .description("参加学院认定的生涯发展、职业规划类活动。")
                                            .cap(new BigDecimal("3")).quantity(true).quantityLabel("参加次数")
                                            .note("每次0.5分，最高3分。")
                                            .build(),
                                    ItemRule.builder()
                                            .code("LABOR_DORM_BASE").name("宿舍劳动活动").scoreMode("ACTIVITY_COUNT")
                                            .description("参与宿舍文化相关活动。")
                                            .cap(new BigDecimal("3")).quantity(true).quantityLabel("参加次数")
                                            .note("每次1分，最高3分。")
                                            .build())),
                    new SectionRule("ACHIEVEMENT", "成果性评价", new BigDecimal("10"),
                            "社会工作荣誉同类取最高；实践/志愿团队第一队正常、第二队减半、第三队再减半，最多三队；合计不超过10分。",
                            List.of(
                                    ItemRule.builder()
                                            .code("LABOR_SOCIAL_HONOR").name("社会工作荣誉").scoreMode("SOCIAL_HONOR")
                                            .description("任职期间获得集体或个人荣誉。")
                                            .cap(new BigDecimal("10")).levels(EXTENDED_LEVELS).roles(SOCIAL_ROLES)
                                            .awards(HONOR_TYPES).note("同一类兼得多项不同级别荣誉，以最高分计，不累计。")
                                            .build(),
                                    ItemRule.builder()
                                            .code("LABOR_PRACTICE_TEAM").name("社会实践团队").scoreMode("PRACTICE_TEAM")
                                            .description("参加社会实践团队并取得成果。")
                                            .cap(new BigDecimal("10")).levels(EXTENDED_LEVELS).roles(TEAM_ROLES)
                                            .teamIndex(true).maxTeamIndex(3).teamLabel("团队序号（第2队减半、第3队再减半）")
                                            .build(),
                                    ItemRule.builder()
                                            .code("LABOR_VOLUNTEER_TEAM").name("志愿服务团队").scoreMode("PRACTICE_TEAM")
                                            .description("参加志愿服务团队并得到服务单位好评。")
                                            .cap(new BigDecimal("10")).levels(EXTENDED_LEVELS).roles(TEAM_ROLES)
                                            .teamIndex(true).maxTeamIndex(3).teamLabel("团队序号（第2队减半、第3队再减半）")
                                            .build(),
                                    ItemRule.builder()
                                            .code("LABOR_DORM_STAR").name("星级宿舍").scoreMode("DORM_STAR")
                                            .description("宿舍卫生评比获评星级宿舍。")
                                            .cap(new BigDecimal("4")).levels(STAR_LEVELS).roles(DORM_ROLES)
                                            .build(),
                                    ItemRule.builder()
                                            .code("LABOR_DORM_CULTURE").name("宿舍文化节").scoreMode("DORM_CULTURE")
                                            .description("宿舍文化节获奖；参加多项时合计不超过4分。")
                                            .cap(new BigDecimal("4")).roles(DORM_CULTURE_ROLES).awards(DORM_CULTURE_AWARDS)
                                            .note("集体奖项按主要负责人/其他成员计分，个人奖项按个人计分。")
                                            .build(),
                                    ItemRule.builder()
                                            .code("LABOR_CAREER_AWARD").name("生涯发展获奖").scoreMode("CAREER_AWARD")
                                            .description("职业生涯规划、简历面试、全球治理等大赛获奖。")
                                            .cap(new BigDecimal("10")).levels(EXTENDED_LEVELS).awards(CAREER_AWARDS)
                                            .teamIndex(true).maxTeamIndex(10).teamLabel("团队位次（第2位起逐位递减1.5分）")
                                            .build(),
                                    ItemRule.builder()
                                            .code("LABOR_VETERAN").name("退役复学").scoreMode("FIXED")
                                            .description("服役期间综合表现优异，退役复学。")
                                            .cap(new BigDecimal("10")).note("固定10分。")
                                            .build()))
            )),
            new CategoryRule("INNOVATION", "创新素养", INNOVATION_CAP, List.of(
                    new SectionRule("BASE", "基础素养", new BigDecimal("5"),
                            "大创、论文、专利/软著、A类竞赛、创业实践、境外交流合计不超过5分。",
                            List.of(
                                    ItemRule.builder()
                                            .code("INNOVATION_PROJECT").name("大创项目").scoreMode("PROJECT")
                                            .description("承担立项并完成验收的大创项目，结题优秀分值翻倍。")
                                            .cap(new BigDecimal("5")).levels(STANDARD_LEVELS).roles(PROJECT_ROLES)
                                            .awards(PROJECT_RESULTS)
                                            .build(),
                                    ItemRule.builder()
                                            .code("INNOVATION_PAPER").name("论文发表").scoreMode("PAPER")
                                            .description("以山东大学为第一单位，在SCI/SSCI/EI/中文核心及同等级期刊发表。")
                                            .cap(new BigDecimal("5")).roles(PAPER_ROLES).quantity(true)
                                            .quantityLabel("共同第一作者总数（仅共同第一作者填写）")
                                            .note("第一作者5分；共同第一作者按总人数均分5分；其他作者不计分。")
                                            .build(),
                                    ItemRule.builder()
                                            .code("INNOVATION_PATENT").name("专利 / 软件著作权").scoreMode("PATENT")
                                            .description("以山东大学为第一发明单位，第一发明人授权成果。")
                                            .cap(new BigDecimal("5")).levels(PATENT_TYPES).roles(PATENT_ROLES)
                                            .awards(TRANSFER_STATUS).reviewOverride(true)
                                            .note("按文件第15页表格计分；第16页对未转让分值另有表述，如学院认定不同可填写认定分覆盖。")
                                            .build(),
                                    ItemRule.builder()
                                            .code("INNOVATION_COMPETITION_BASE").name("A类科创竞赛").scoreMode("COMPETITION_BASE")
                                            .description("按赛事等级、获奖级别、成员位次计分；A+/A-/B/C/D/E按系数折算。")
                                            .cap(new BigDecimal("5")).levels(COMPETITION_CLASSES).roles(MEMBER_RANKS)
                                            .awards(COMPETITION_BASE_AWARDS).teamIndex(true).maxTeamIndex(3)
                                            .teamLabel("团队序号（第2队减半、第3队再减半）").groupKey(true)
                                            .groupLabel("项目/赛事名称（同一项目取最高奖）")
                                            .note("每位同学同类比赛最多计算3项，项目重复取最高奖；E类仅计算最高级别获奖1人。")
                                            .build(),
                                    ItemRule.builder()
                                            .code("INNOVATION_STARTUP").name("创业实践").scoreMode("STARTUP")
                                            .description("在山东大学孵化器注册公司且正常经营。")
                                            .cap(new BigDecimal("4")).roles(STARTUP_ROLES)
                                            .note("每位同学最多计算1个创业公司。")
                                            .build(),
                                    ItemRule.builder()
                                            .code("INNOVATION_EXCHANGE").name("境外学术交流").scoreMode("EXCHANGE")
                                            .description("参加学校或学院签署的境外学术交流项目。")
                                            .cap(new BigDecimal("5")).levels(EXCHANGE_LEVELS).manualScore(true)
                                            .note("长期项目最高5分，短期项目最高3分；请按学校认定分值填写。")
                                            .build())),
                    new SectionRule("ACHIEVEMENT", "突破提升", new BigDecimal("40"),
                            "科研成果、竞赛获奖、国际组织实习三个模块分别取最高，模块间可累加，总分不超过40分。",
                            List.of(
                                    ItemRule.builder()
                                            .code("INNOVATION_RESEARCH").name("科研成果答辩").scoreMode("RESEARCH")
                                            .description("以山东大学为第一作者单位发表论文，并通过学校统一审核答辩。")
                                            .cap(new BigDecimal("40")).manualScore(true)
                                            .note("满分40分；并列第一作者由各并列作者平分科研成果分。")
                                            .build(),
                                    ItemRule.builder()
                                            .code("INNOVATION_COMPETITION_BREAKTHROUGH").name("竞赛获奖突破").scoreMode("COMPETITION_BREAKTHROUGH")
                                            .description("A+类赛事国家三等奖及以上，或学院认定的其他全国性科研竞赛。")
                                            .cap(new BigDecimal("40")).awards(BREAKTHROUGH_AWARDS)
                                            .note("A+类国家一/二/三等奖分别40/30/10分；其他等级按学院认定分填写。")
                                            .build(),
                                    ItemRule.builder()
                                            .code("INNOVATION_INTERNATIONAL").name("国际组织实习").scoreMode("INTERNATIONAL")
                                            .description("完成国际组织实习任务并获得实习证明。")
                                            .cap(new BigDecimal("40")).levels(INTERNATIONAL_LEVELS).awards(INTERNATIONAL_MODES)
                                            .note("境内3个月24分、境内6个月32分、境外3个月40分；线上实习减8分。")
                                            .build()))
            )));

    private AssessmentRuleCatalog() {
    }

    public static List<CategoryRule> categories() {
        return CATEGORIES;
    }

    public static CategoryRule category(String code) {
        return CATEGORIES.stream().filter(item -> item.code().equals(code)).findFirst().orElse(null);
    }

    public static SectionRule section(String categoryCode, String sectionCode) {
        CategoryRule category = category(categoryCode);
        if (category == null) return null;
        return category.sections().stream().filter(item -> item.code().equals(sectionCode)).findFirst().orElse(null);
    }

    public static ItemRule item(String itemCode) {
        for (CategoryRule category : CATEGORIES) {
            for (SectionRule section : category.sections()) {
                for (ItemRule item : section.items()) {
                    if (item.getCode().equals(itemCode)) return item;
                }
            }
        }
        return null;
    }

    public static String categoryOf(String itemCode) {
        for (CategoryRule category : CATEGORIES) {
            for (SectionRule section : category.sections()) {
                for (ItemRule item : section.items()) {
                    if (item.getCode().equals(itemCode)) return category.code();
                }
            }
        }
        return null;
    }

    public static String sectionOf(String itemCode) {
        for (CategoryRule category : CATEGORIES) {
            for (SectionRule section : category.sections()) {
                for (ItemRule item : section.items()) {
                    if (item.getCode().equals(itemCode)) return section.code();
                }
            }
        }
        return null;
    }

    private static Option opt(String code, String name) {
        return new Option(code, name);
    }

    public record Option(String code, String name) {
    }

    public record CategoryRule(String code, String name, BigDecimal cap, List<SectionRule> sections) {
    }

    public record SectionRule(String code, String name, BigDecimal cap, String note, List<ItemRule> items) {
    }

    @Getter
    @Builder
    public static class ItemRule {
        private final String code;
        private final String name;
        private final String description;
        private final String scoreMode;
        private final boolean lectureAllowed;
        private final boolean manualScore;
        private final boolean reviewOverride;
        private final BigDecimal cap;
        @Builder.Default
        private final List<Option> levels = List.of();
        @Builder.Default
        private final List<Option> roles = List.of();
        @Builder.Default
        private final List<Option> awards = List.of();
        private final boolean teamIndex;
        @Builder.Default
        private final int maxTeamIndex = 1;
        private final String teamLabel;
        private final boolean quantity;
        private final String quantityLabel;
        private final boolean groupKey;
        private final String groupLabel;
        private final String note;
    }
}
