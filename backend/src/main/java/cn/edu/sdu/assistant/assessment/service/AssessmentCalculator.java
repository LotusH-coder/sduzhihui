package cn.edu.sdu.assistant.assessment.service;

import cn.edu.sdu.assistant.assessment.dto.AssessmentCalculation;
import cn.edu.sdu.assistant.assessment.dto.CategoryScore;
import cn.edu.sdu.assistant.assessment.dto.MoralScore;
import cn.edu.sdu.assistant.assessment.entity.AssessmentProfile;
import cn.edu.sdu.assistant.assessment.entity.AssessmentRecord;
import cn.edu.sdu.assistant.assessment.service.AssessmentRuleCatalog.CategoryRule;
import cn.edu.sdu.assistant.assessment.service.AssessmentRuleCatalog.ItemRule;
import cn.edu.sdu.assistant.assessment.service.AssessmentRuleCatalog.SectionRule;
import cn.edu.sdu.assistant.common.exception.BusinessException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 综测纯计算组件：不依赖数据库，按规则目录计算单条记录得分和四类素养汇总。
 */
public final class AssessmentCalculator {
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal ONE = new BigDecimal("1");
    private static final BigDecimal TWO = new BigDecimal("2");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private AssessmentCalculator() {
    }

    /** 计算单条记录在规则目录下的分值，不含学院认定分覆盖。 */
    public static BigDecimal score(AssessmentRecord record) {
        ItemRule item = AssessmentRuleCatalog.item(record.getItemCode());
        if (item == null) throw new BusinessException("未知的综测计分项目");
        String level = record.getLevelCode();
        String role = record.getRoleCode();
        String award = record.getAwardCode();
        int team = record.getTeamIndex() == null ? 1 : record.getTeamIndex();
        BigDecimal quantity = nz(record.getQuantity());
        BigDecimal value = switch (item.getScoreMode()) {
            case "LEVEL_ACTIVITY" -> activity(level, Boolean.TRUE.equals(record.getLecture()), item);
            case "FIXED" -> fixed(item.getCode());
            case "COMPETITION" -> competition(record.getItemCode(), level, role, award);
            case "PRACTICE_GRADE" -> practiceGrade(award);
            case "VOLUNTEER_HOURS" -> volunteer(quantity);
            case "ACTIVITY_COUNT" -> activityCount(record.getItemCode(), quantity);
            case "SOCIAL_HONOR" -> socialHonor(level, role);
            case "PRACTICE_TEAM" -> practiceTeam(level, role, team);
            case "DORM_STAR" -> dormStar(level, role);
            case "DORM_CULTURE" -> dormCulture(award, role);
            case "CAREER_AWARD" -> careerAward(level, award, team);
            case "PROJECT" -> project(level, role, award);
            case "PAPER" -> paper(role, quantity);
            case "PATENT" -> patent(level, role, award);
            case "COMPETITION_BASE" -> competitionBase(level, award, role, team);
            case "STARTUP" -> startup(role);
            case "EXCHANGE" -> exchange(level, record.getReviewScore());
            case "RESEARCH" -> cap(nz(record.getReviewScore()), item.getCap());
            case "COMPETITION_BREAKTHROUGH" -> breakthrough(award, record.getReviewScore());
            case "INTERNATIONAL" -> international(level, award);
            default -> throw new BusinessException("暂不支持的计分方式：" + item.getScoreMode());
        };
        return cap(value, item.getCap());
    }

    public static AssessmentCalculation calculate(List<AssessmentRecord> allRecords,
                                                  AssessmentProfile profile,
                                                  BigDecimal academicScore) {
        List<AssessmentRecord> records = allRecords.stream()
                .filter(record -> record.getStatus() == null
                        || "CONFIRMED".equals(record.getStatus())
                        || "APPROVED".equals(record.getStatus()))
                .toList();
        AssessmentProfile safeProfile = profile == null ? new AssessmentProfile() : profile;

        BigDecimal physicalBase = sum(of(records, "PHYSICAL", "BASE"));
        if (!Boolean.TRUE.equals(safeProfile.getPhysicalTestPassed())) physicalBase = ZERO;
        physicalBase = cap(physicalBase, new BigDecimal("9"));
        BigDecimal physicalAchievement = cap(max(of(records, "PHYSICAL", "ACHIEVEMENT")), new BigDecimal("6"));
        BigDecimal physical = cap(physicalBase.add(physicalAchievement), AssessmentRuleCatalog.PHYSICAL_CAP);

        BigDecimal artBase = cap(sum(of(records, "ART", "BASE")), new BigDecimal("9"));
        BigDecimal artAchievement = cap(max(of(records, "ART", "ACHIEVEMENT")), new BigDecimal("6"));
        BigDecimal art = cap(artBase.add(artAchievement), AssessmentRuleCatalog.ART_CAP);

        BigDecimal laborBase = cap(sum(of(records, "LABOR", "BASE")), new BigDecimal("15"));
        BigDecimal laborAchievement = cap(laborAchievement(of(records, "LABOR", "ACHIEVEMENT")), new BigDecimal("10"));
        BigDecimal labor = cap(laborBase.add(laborAchievement), AssessmentRuleCatalog.LABOR_CAP);

        BigDecimal innovationBase = cap(innovationBase(of(records, "INNOVATION", "BASE")), new BigDecimal("5"));
        BigDecimal innovationAchievement = cap(innovationAchievement(of(records, "INNOVATION", "ACHIEVEMENT")),
                new BigDecimal("40"));
        BigDecimal innovation = cap(innovationBase.add(innovationAchievement), AssessmentRuleCatalog.INNOVATION_CAP);

        BigDecimal ability = dec(physical.add(art).add(labor).add(innovation));
        BigDecimal comprehensive = academicScore == null ? null
                : dec(academicScore.multiply(new BigDecimal("0.9")).add(ability.multiply(new BigDecimal("0.1"))));

        MoralScore moral = moral(safeProfile);
        List<CategoryScore> categories = List.of(
                category("PHYSICAL", physicalBase, physicalAchievement, physical),
                category("ART", artBase, artAchievement, art),
                category("LABOR", laborBase, laborAchievement, labor),
                category("INNOVATION", innovationBase, innovationAchievement, innovation));

        return new AssessmentCalculation(physical, art, labor, innovation, ability, comprehensive, moral, categories);
    }

    public static MoralScore moral(AssessmentProfile profile) {
        BigDecimal deduction = nz(profile.getMoralDeduction());
        BigDecimal peer = nz(profile.getMoralPeerReview());
        BigDecimal teacher = nz(profile.getMoralTeacherReview());
        BigDecimal score = nz(new BigDecimal("70").subtract(deduction).add(peer).add(teacher))
                .max(ZERO).min(HUNDRED);
        score = dec(score);
        String grade = score.compareTo(new BigDecimal("90")) >= 0 ? "优秀"
                : score.compareTo(new BigDecimal("80")) >= 0 ? "良好"
                : score.compareTo(new BigDecimal("60")) >= 0 ? "合格" : "不合格";
        return new MoralScore(dec(deduction), dec(peer), dec(teacher), score, grade);
    }

    private static CategoryScore category(String code, BigDecimal base, BigDecimal achievement, BigDecimal score) {
        CategoryRule rule = AssessmentRuleCatalog.category(code);
        SectionRule baseRule = rule.sections().get(0);
        SectionRule achievementRule = rule.sections().get(1);
        return new CategoryScore(code, rule.name(), rule.cap(), baseRule.cap(), achievementRule.cap(),
                dec(base), dec(achievement), dec(score));
    }

    private static List<AssessmentRecord> of(List<AssessmentRecord> records, String category, String section) {
        return records.stream()
                .filter(record -> category.equals(record.getCategoryCode()) && section.equals(record.getSectionCode()))
                .toList();
    }

    private static BigDecimal sum(List<AssessmentRecord> records) {
        BigDecimal total = ZERO;
        for (AssessmentRecord record : records) total = total.add(effectiveScore(record));
        return dec(total);
    }

    private static BigDecimal max(List<AssessmentRecord> records) {
        BigDecimal best = ZERO;
        for (AssessmentRecord record : records) best = best.max(effectiveScore(record));
        return dec(best);
    }

    private static BigDecimal effectiveScore(AssessmentRecord record) {
        return record.getScore() == null ? score(record) : nz(record.getScore());
    }

    private static BigDecimal laborAchievement(List<AssessmentRecord> records) {
        BigDecimal social = max(byItem(records, "LABOR_SOCIAL_HONOR"));
        BigDecimal practice = sum(byItem(records, "LABOR_PRACTICE_TEAM"));
        BigDecimal volunteer = sum(byItem(records, "LABOR_VOLUNTEER_TEAM"));
        BigDecimal dormStar = max(byItem(records, "LABOR_DORM_STAR"));
        BigDecimal dormCulture = cap(sum(byItem(records, "LABOR_DORM_CULTURE")), new BigDecimal("4"));
        BigDecimal career = sum(byItem(records, "LABOR_CAREER_AWARD"));
        BigDecimal veteran = sum(byItem(records, "LABOR_VETERAN"));
        return social.add(practice).add(volunteer).add(dormStar).add(dormCulture).add(career).add(veteran);
    }

    private static BigDecimal innovationBase(List<AssessmentRecord> records) {
        BigDecimal competition = ZERO;
        List<BigDecimal> competitionScores = new ArrayList<>();
        Map<String, BigDecimal> bestByProject = new HashMap<>();
        for (AssessmentRecord record : byItem(records, "INNOVATION_COMPETITION_BASE")) {
            String key = record.getGroupKey() == null || record.getGroupKey().isBlank()
                    ? "ID:" + record.getId() : record.getGroupKey().trim().toLowerCase();
            bestByProject.merge(key, effectiveScore(record), BigDecimal::max);
        }
        competitionScores.addAll(bestByProject.values());
        competitionScores.sort(Comparator.reverseOrder());
        for (BigDecimal value : competitionScores.stream().limit(3).toList()) competition = competition.add(value);

        BigDecimal others = ZERO;
        for (AssessmentRecord record : records) {
            if (!"INNOVATION_COMPETITION_BASE".equals(record.getItemCode())) {
                others = others.add(effectiveScore(record));
            }
        }
        return competition.add(others);
    }

    private static BigDecimal innovationAchievement(List<AssessmentRecord> records) {
        BigDecimal research = cap(max(byItem(records, "INNOVATION_RESEARCH")), new BigDecimal("40"));
        BigDecimal competition = cap(max(byItem(records, "INNOVATION_COMPETITION_BREAKTHROUGH")), new BigDecimal("40"));
        BigDecimal international = cap(max(byItem(records, "INNOVATION_INTERNATIONAL")), new BigDecimal("40"));
        return research.add(competition).add(international).min(new BigDecimal("40"));
    }

    private static List<AssessmentRecord> byItem(List<AssessmentRecord> records, String itemCode) {
        return records.stream().filter(record -> itemCode.equals(record.getItemCode())).toList();
    }

    private static BigDecimal fixed(String itemCode) {
        return switch (itemCode) {
            case "LABOR_SOCIAL_WORK" -> new BigDecimal("3");
            case "LABOR_VETERAN" -> new BigDecimal("10");
            default -> throw new BusinessException("该项目缺少固定分值定义");
        };
    }

    private static BigDecimal activity(String level, boolean lecture, ItemRule item) {        if (lecture) {
            if (!item.isLectureAllowed()) throw new BusinessException("该项目不支持讲座类计分");
            return switch (level) {
                case "COLLEGE" -> new BigDecimal("0.5");
                case "SCHOOL" -> ONE;
                default -> throw new BusinessException("讲座类基础分目前仅支持院级0.5分、校级1分（学院执行口径）");
            };
        }
        return switch (level) {
            case "COLLEGE" -> ONE;
            case "SCHOOL" -> TWO;
            case "PROVINCIAL" -> new BigDecimal("4");
            case "NATIONAL" -> new BigDecimal("6");
            default -> throw new BusinessException("请选择有效的活动级别");
        };
    }

    private static BigDecimal competition(String itemCode, String level, String role, String award) {
        if (award == null) throw new BusinessException("请选择获奖名次");
        if ("PHYSICAL_COMPETITION".equals(itemCode)) return physicalCompetition(level, role, award);
        if ("ART_COMPETITION".equals(itemCode)) return artCompetition(level, role, award);
        throw new BusinessException("未知的竞赛项目");
    }

    private static BigDecimal physicalCompetition(String level, String role, String award) {
        boolean team = "TEAM".equals(role);
        if (award.startsWith("GRADE_")) {
            BigDecimal individual;
            BigDecimal teamValue;
            switch (award) {
                case "GRADE_FIRST" -> {
                    individual = new BigDecimal("0.375");
                    teamValue = new BigDecimal("0.75");
                }
                case "GRADE_SECOND" -> {
                    individual = new BigDecimal("0.3");
                    teamValue = new BigDecimal("0.5");
                }
                case "GRADE_THIRD" -> {
                    individual = new BigDecimal("0.2");
                    teamValue = new BigDecimal("0.4");
                }
                case "GRADE_EXCELLENT" -> {
                    individual = new BigDecimal("0.15");
                    teamValue = new BigDecimal("0.3");
                }
                default -> throw new BusinessException("未知的获奖等级");
            }
            if (!"SCHOOL".equals(level) && !"COLLEGE".equals(level)) {
                throw new BusinessException("国家级/省级按“一二三等奖”评定的比赛，请填写学院领导小组认定分");
            }
            BigDecimal value = team ? teamValue : individual;
            return "SCHOOL".equals(level) ? value : value.divide(TWO, 4, RoundingMode.HALF_UP);
        }
        BigDecimal[] values = switch (level) {
            case "NATIONAL" -> new BigDecimal[]{new BigDecimal("6"), new BigDecimal("5.25"),
                    new BigDecimal("4.5"), new BigDecimal("3.75")};
            case "PROVINCIAL" -> team
                    ? new BigDecimal[]{new BigDecimal("5.25"), new BigDecimal("4.5"), new BigDecimal("3.75"), new BigDecimal("3")}
                    : new BigDecimal[]{new BigDecimal("4.5"), new BigDecimal("3.75"), new BigDecimal("3"), new BigDecimal("2.25")};
            case "SCHOOL" -> team
                    ? new BigDecimal[]{new BigDecimal("3"), new BigDecimal("2.25"), new BigDecimal("1.5"), new BigDecimal("0.75")}
                    : new BigDecimal[]{new BigDecimal("2.25"), new BigDecimal("1.5"), new BigDecimal("0.75"), new BigDecimal("0.375")};
            case "COLLEGE" -> team
                    ? new BigDecimal[]{new BigDecimal("2.25"), new BigDecimal("1.5"), new BigDecimal("0.75")}
                    : new BigDecimal[]{new BigDecimal("1.5"), new BigDecimal("0.75"), new BigDecimal("0.375")};
            default -> throw new BusinessException("请选择有效的比赛级别");
        };
        if ("EXCELLENT".equals(award)) {
            return switch (level) {
                case "COLLEGE" -> team ? new BigDecimal("0.375") : new BigDecimal("0.1");
                default -> ZERO;
            };
        }
        return pick(values, award);
    }

    private static BigDecimal artCompetition(String level, String role, String award) {
        boolean team = "TEAM".equals(role);
        BigDecimal[] values = switch (level) {
            case "NATIONAL" -> team
                    ? new BigDecimal[]{new BigDecimal("3.75"), new BigDecimal("3"), new BigDecimal("2.25"), new BigDecimal("1.5")}
                    : new BigDecimal[]{new BigDecimal("6"), new BigDecimal("5.25"), new BigDecimal("3.75"), new BigDecimal("3")};
            case "PROVINCIAL" -> team
                    ? new BigDecimal[]{new BigDecimal("3"), new BigDecimal("2.25"), new BigDecimal("1.5"), new BigDecimal("0.75")}
                    : new BigDecimal[]{new BigDecimal("4.5"), new BigDecimal("3.75"), new BigDecimal("2.25"), new BigDecimal("1.5")};
            case "SCHOOL" -> team
                    ? new BigDecimal[]{new BigDecimal("2.25"), new BigDecimal("1.5"), new BigDecimal("0.75"), new BigDecimal("0.375")}
                    : new BigDecimal[]{new BigDecimal("3"), new BigDecimal("2.25"), new BigDecimal("1.5"), new BigDecimal("0.75")};
            case "COLLEGE" -> team
                    ? new BigDecimal[]{new BigDecimal("2.25"), new BigDecimal("1.5"), new BigDecimal("0.75")}
                    : new BigDecimal[]{new BigDecimal("1.5"), new BigDecimal("0.75"), new BigDecimal("0.375")};
            default -> throw new BusinessException("请选择有效的比赛级别");
        };
        if ("EXCELLENT".equals(award)) {
            return switch (level) {
                case "COLLEGE" -> team ? new BigDecimal("0.375") : new BigDecimal("0.1");
                default -> ZERO;
            };
        }
        return pick(values, award);
    }

    private static BigDecimal practiceGrade(String award) {
        return switch (award == null ? "" : award) {
            case "GOOD" -> new BigDecimal("3");
            case "PASS" -> ONE;
            default -> throw new BusinessException("请选择社会实践考核等级");
        };
    }

    private static BigDecimal volunteer(BigDecimal hours) {
        if (hours.compareTo(new BigDecimal("20")) <= 0) return ZERO;
        BigDecimal bonus = hours.subtract(new BigDecimal("20")).multiply(new BigDecimal("0.1"))
                .min(new BigDecimal("2"));
        return new BigDecimal("3").add(bonus);
    }

    private static BigDecimal activityCount(String itemCode, BigDecimal quantity) {
        if ("LABOR_CAREER_BASE".equals(itemCode)) return quantity.multiply(new BigDecimal("0.5")).min(new BigDecimal("3"));
        if ("LABOR_DORM_BASE".equals(itemCode)) return quantity.min(new BigDecimal("3"));
        return ZERO;
    }

    private static BigDecimal socialHonor(String level, String role) {
        BigDecimal value = switch (level == null ? "" : level) {
            case "NATIONAL" -> new BigDecimal("10");
            case "PROVINCIAL" -> new BigDecimal("8.5");
            case "MUNICIPAL" -> new BigDecimal("7");
            case "SCHOOL" -> new BigDecimal("5.5");
            case "COLLEGE" -> new BigDecimal("4");
            default -> throw new BusinessException("请选择荣誉级别");
        };
        if ("OTHER".equals(role)) value = value.subtract(new BigDecimal("1.5")).max(ZERO);
        return value;
    }

    private static BigDecimal practiceTeam(String level, String role, int teamIndex) {
        BigDecimal[] values = switch (level == null ? "" : level) {
            case "NATIONAL" -> new BigDecimal[]{new BigDecimal("10"), new BigDecimal("8.5"),
                    new BigDecimal("7"), new BigDecimal("5.5"), new BigDecimal("10")};
            case "PROVINCIAL" -> new BigDecimal[]{new BigDecimal("8.5"), new BigDecimal("7"),
                    new BigDecimal("5.5"), new BigDecimal("4"), new BigDecimal("8.5")};
            case "MUNICIPAL" -> new BigDecimal[]{new BigDecimal("7"), new BigDecimal("5.5"),
                    new BigDecimal("4"), new BigDecimal("2.5"), new BigDecimal("7")};
            case "SCHOOL" -> new BigDecimal[]{new BigDecimal("5.5"), new BigDecimal("4"),
                    new BigDecimal("2.5"), ONE, new BigDecimal("5.5")};
            case "COLLEGE" -> new BigDecimal[]{new BigDecimal("4"), new BigDecimal("2.5"),
                    ONE, new BigDecimal("0.5"), new BigDecimal("4")};
            default -> throw new BusinessException("请选择团队获奖级别");
        };
        BigDecimal value = switch (role == null ? "" : role) {
            case "LEADER" -> values[0];
            case "SECOND" -> values[1];
            case "THIRD" -> values[2];
            case "OTHER" -> values[3];
            case "INDIVIDUAL" -> values[4];
            default -> throw new BusinessException("请选择团队成员位次");
        };
        if (!"INDIVIDUAL".equals(role)) value = value.multiply(teamFactor(teamIndex));
        return value;
    }

    private static BigDecimal dormStar(String level, String role) {
        boolean leader = "LEADER".equals(role);
        return switch (level == null ? "" : level) {
            case "FIVE_STAR" -> leader ? new BigDecimal("4") : new BigDecimal("3.5");
            case "FOUR_STAR" -> leader ? new BigDecimal("3.5") : new BigDecimal("3");
            case "THREE_STAR" -> leader ? new BigDecimal("3") : new BigDecimal("2.5");
            default -> throw new BusinessException("请选择星级宿舍等级");
        };
    }

    private static BigDecimal dormCulture(String award, String role) {
        BigDecimal[] values = switch (award == null ? "" : award) {
            case "FIRST" -> new BigDecimal[]{new BigDecimal("4"), new BigDecimal("3.5"), new BigDecimal("4")};
            case "SECOND" -> new BigDecimal[]{new BigDecimal("3.5"), new BigDecimal("3"), new BigDecimal("3.5")};
            case "THIRD" -> new BigDecimal[]{new BigDecimal("3"), new BigDecimal("2.5"), new BigDecimal("3")};
            default -> throw new BusinessException("请选择宿舍文化节获奖等级");
        };
        return switch (role == null ? "" : role) {
            case "LEADER" -> values[0];
            case "MEMBER" -> values[1];
            case "INDIVIDUAL" -> values[2];
            default -> throw new BusinessException("请选择宿舍文化节身份");
        };
    }

    private static BigDecimal careerAward(String level, String award, int position) {
        BigDecimal base = switch (level == null ? "" : level) {
            case "NATIONAL" -> awardValue(award, new BigDecimal("10"), new BigDecimal("8.5"), new BigDecimal("7"));
            case "PROVINCIAL" -> awardValue(award, new BigDecimal("8.5"), new BigDecimal("7"), new BigDecimal("5.5"));
            case "MUNICIPAL" -> awardValue(award, new BigDecimal("7"), new BigDecimal("5.5"), new BigDecimal("4"));
            case "SCHOOL" -> awardValue(award, new BigDecimal("5.5"), new BigDecimal("4"), new BigDecimal("2.5"));
            case "COLLEGE" -> awardValue(award, new BigDecimal("4"), new BigDecimal("2.5"), ONE);
            default -> throw new BusinessException("请选择生涯发展获奖级别");
        };
        return base.subtract(new BigDecimal("1.5").multiply(new BigDecimal(Math.max(0, position - 1)))).max(ZERO);
    }

    private static BigDecimal awardValue(String award, BigDecimal first, BigDecimal second, BigDecimal third) {
        return switch (award == null ? "" : award) {
            case "FIRST" -> first;
            case "SECOND" -> second;
            case "THIRD" -> third;
            default -> throw new BusinessException("请选择获奖等级");
        };
    }

    private static BigDecimal project(String level, String role, String award) {
        BigDecimal value = switch (level == null ? "" : level) {
            case "NATIONAL" -> switch (role == null ? "" : role) {
                case "HOST" -> new BigDecimal("4");
                case "TOP3" -> new BigDecimal("0.8");
                case "OTHER" -> new BigDecimal("0.5");
                default -> throw new BusinessException("请选择大创项目成员身份");
            };
            case "PROVINCIAL" -> switch (role == null ? "" : role) {
                case "HOST" -> new BigDecimal("3");
                case "TOP3" -> new BigDecimal("0.5");
                case "OTHER" -> new BigDecimal("0.3");
                default -> throw new BusinessException("请选择大创项目成员身份");
            };
            case "SCHOOL" -> switch (role == null ? "" : role) {
                case "HOST" -> new BigDecimal("2");
                case "TOP3" -> new BigDecimal("0.3");
                case "OTHER" -> new BigDecimal("0.2");
                default -> throw new BusinessException("请选择大创项目成员身份");
            };
            case "COLLEGE" -> switch (role == null ? "" : role) {
                case "HOST" -> ONE;
                case "TOP3" -> new BigDecimal("0.2");
                case "OTHER" -> new BigDecimal("0.1");
                default -> throw new BusinessException("请选择大创项目成员身份");
            };
            default -> throw new BusinessException("请选择大创项目级别");
        };
        return "EXCELLENT".equals(award) ? value.multiply(TWO) : value;
    }

    private static BigDecimal paper(String role, BigDecimal coFirstCount) {
        return switch (role == null ? "" : role) {
            case "FIRST" -> new BigDecimal("5");
            case "CO_FIRST" -> new BigDecimal("5").divide(coFirstCount.max(ONE), 6, RoundingMode.HALF_UP);
            case "OTHER" -> ZERO;
            default -> throw new BusinessException("请选择论文作者身份");
        };
    }

    private static BigDecimal patent(String type, String role, String transfer) {
        if (!"FIRST".equals(role)) return ZERO;
        boolean transferred = "TRANSFERRED".equals(transfer);
        return switch (type == null ? "" : type) {
            case "INVENTION" -> transferred ? new BigDecimal("5") : new BigDecimal("2.5");
            case "SOFTWARE" -> transferred ? new BigDecimal("5") : new BigDecimal("2.5");
            case "UTILITY" -> transferred ? TWO : ONE;
            case "APPEARANCE" -> transferred ? new BigDecimal("0.5") : new BigDecimal("0.25");
            default -> throw new BusinessException("请选择专利/软著类型");
        };
    }

    private static BigDecimal competitionBase(String className, String award, String memberRank, int teamIndex) {
        String rank = memberRank == null ? "" : memberRank;
        BigDecimal base = switch (award == null ? "" : award) {
            case "NATIONAL_1" -> rankValue(rank, "5", "4", "3", "2", "1");
            case "NATIONAL_2" -> rankValue(rank, "4", "2", "1.5", "1", "0.5");
            case "NATIONAL_3_OR_PROVINCIAL_1" -> rankValue(rank, "3", "1.5", "1", "0.5", "0.25");
            case "PROVINCIAL_2_OR_SCHOOL_1" -> rankValue(rank, "2", "1", "0.5", "0.25", "0");
            case "SCHOOL_2" -> rankValue(rank, "1", "0.5", "0.25", "0", "0");
            default -> throw new BusinessException("请选择竞赛获奖级别");
        };
        BigDecimal coefficient = switch (className == null ? "" : className) {
            case "A_PLUS" -> TWO;
            case "A" -> ONE;
            case "A_MINUS" -> new BigDecimal("0.6666666667");
            case "B" -> new BigDecimal("0.5");
            case "C" -> new BigDecimal("0.25");
            case "D" -> new BigDecimal("0.125");
            case "E" -> new BigDecimal("0.0625");
            default -> throw new BusinessException("请选择赛事等级");
        };
        if (rankIndex(rank) > topLimit(className)) return ZERO;
        if ("E".equals(className) && !"NATIONAL_1".equals(award)) return ZERO;
        return base.multiply(coefficient).multiply(teamFactor(teamIndex));
    }

    private static int topLimit(String className) {
        return switch (className == null ? "" : className) {
            case "A_PLUS", "A" -> 5;
            case "A_MINUS" -> 4;
            case "B" -> 3;
            case "C" -> 2;
            case "D", "E" -> 1;
            default -> 0;
        };
    }

    private static int rankIndex(String rank) {
        return switch (rank) {
            case "R1_3" -> 1;
            case "R4_5" -> 2;
            case "R6_7" -> 3;
            case "R8_9" -> 4;
            case "R10_PLUS" -> 5;
            default -> 0;
        };
    }

    private static BigDecimal rankValue(String rank, String... values) {
        int index = rankIndex(rank);
        if (index == 0 || index > values.length) throw new BusinessException("请选择成员位次");
        return new BigDecimal(values[index - 1]);
    }

    private static BigDecimal startup(String role) {
        return switch (role == null ? "" : role) {
            case "LEGAL_FULL" -> new BigDecimal("4");
            case "LEGAL_PARTIAL" -> TWO;
            case "SHAREHOLDER" -> ONE;
            default -> throw new BusinessException("请选择创业实践身份");
        };
    }

    private static BigDecimal exchange(String level, BigDecimal reviewScore) {
        BigDecimal cap = "LONG".equals(level) ? new BigDecimal("5") : "SHORT".equals(level) ? new BigDecimal("3") : null;
        if (cap == null) throw new BusinessException("请选择境外交流项目类型");
        return cap(nz(reviewScore), cap);
    }

    private static BigDecimal breakthrough(String award, BigDecimal reviewScore) {
        BigDecimal value = switch (award == null ? "" : award) {
            case "A_PLUS_NATIONAL_1" -> new BigDecimal("40");
            case "A_PLUS_NATIONAL_2" -> new BigDecimal("30");
            case "A_PLUS_NATIONAL_3" -> new BigDecimal("10");
            case "OTHER_MANUAL" -> nz(reviewScore);
            default -> throw new BusinessException("请选择竞赛突破奖项");
        };
        return cap(value, new BigDecimal("40"));
    }

    private static BigDecimal international(String level, String mode) {
        BigDecimal value = switch (level == null ? "" : level) {
            case "DOMESTIC_3M" -> new BigDecimal("24");
            case "DOMESTIC_6M" -> new BigDecimal("32");
            case "OVERSEAS_3M" -> new BigDecimal("40");
            default -> throw new BusinessException("请选择国际组织实习类型");
        };
        if ("ONLINE".equals(mode)) value = value.subtract(new BigDecimal("8")).max(ZERO);
        return value;
    }

    private static BigDecimal pick(BigDecimal[] values, String award) {
        return switch (award) {
            case "FIRST" -> values[0];
            case "SECOND" -> values[1];
            case "THIRD" -> values[2];
            case "OTHER" -> values.length > 3 ? values[3] : ZERO;
            default -> ZERO;
        };
    }

    private static BigDecimal teamFactor(int teamIndex) {
        return switch (teamIndex) {
            case 1 -> ONE;
            case 2 -> new BigDecimal("0.5");
            case 3 -> new BigDecimal("0.25");
            default -> ZERO;
        };
    }

    private static BigDecimal cap(BigDecimal value, BigDecimal cap) {
        return dec(nz(value).min(nz(cap)));
    }

    private static BigDecimal dec(BigDecimal value) {
        return nz(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value;
    }
}
