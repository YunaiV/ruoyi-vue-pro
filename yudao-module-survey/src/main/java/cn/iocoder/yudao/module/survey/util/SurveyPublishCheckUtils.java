package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.check.SurveyCheckItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.check.SurveySchemaChecker;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;

/**
 * 问卷发布检查工具类；内容自身的检查由 {@link SurveySchemaChecker} 完成，这里补充依赖设置、名额与历史版本的部分
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyPublishCheckUtils {

    /**
     * 匿名冲突
     */
    private static final String CODE_ANONYMOUS = "E05";
    /**
     * 预约与名额
     */
    private static final String CODE_BOOKING = "E06";
    /**
     * 与历史版本的答案形态不一致
     */
    private static final String CODE_SHAPE = "E09";
    /**
     * 投放设置
     */
    private static final String CODE_SETTING = "E10";

    /**
     * 定位目标：设计器中的题目
     */
    private static final String TARGET_QUESTION = "question";
    /**
     * 定位目标：收集设置
     */
    private static final String TARGET_SETTING = "setting";
    /**
     * 定位目标：预约时段
     */
    private static final String TARGET_BOOKING = "booking";
    /**
     * 定位目标：填报对象
     */
    private static final String TARGET_RESPONDENT = "respondent";
    /**
     * 定位目标：公开查询
     */
    private static final String TARGET_QUERY = "query";

    /**
     * 检查问卷草稿与投放设置是否可以发布
     *
     * @param survey 问卷，须包含 content 与投放设置
     * @param respondentCount 名单人数；没有固定名单的问卷为空
     * @param bookingQuestionKeys 已设置时段的预约题 Key
     * @param versions 历史版本列表，按版本号倒序，须包含 content；尚未发布过时为空列表
     * @return 阻断发布的错误，为空表示可以发布
     */
    public static List<SurveyCheckItem> check(SurveyDO survey, Long respondentCount, Set<String> bookingQuestionKeys,
                                              List<SurveyVersionDO> versions) {
        // 1. 检查问卷内容自身
        SurveySchema schema = survey.getContent();
        List<SurveyCheckItem> items = new ArrayList<>(SurveySchemaChecker.check(schema));

        // 2.1 检查投放设置：匿名、填写身份、公开查询
        checkAnonymous(survey, items);
        checkAccess(survey, respondentCount, items);
        checkShareQueries(survey, items);
        // 2.2 检查预约时段
        Map<String, String> labels = buildQuestionLabels(schema);
        checkBookings(survey, bookingQuestionKeys, labels, items);
        // 2.3 检查题目是否适用于当前的投放设置
        checkQuestionSettings(survey, labels, items);
        // 2.4 检查与历史版本的答案形态是否冲突
        checkShape(survey, versions, labels, items);
        return items;
    }

    /**
     * 构建题目的定位文案；说明与分页不计入题号
     */
    private static Map<String, String> buildQuestionLabels(SurveySchema schema) {
        Map<String, String> labels = new HashMap<>();
        int number = 0;
        for (SurveyQuestion question : SurveySchemaUtils.getAnswerableQuestions(schema)) {
            labels.putIfAbsent(question.getKey(), "第 " + (++number) + " 题");
        }
        return labels;
    }

    // ========== 投放设置 ==========

    /**
     * 检查匿名问卷不支持的设置
     */
    private static void checkAnonymous(SurveyDO survey, List<SurveyCheckItem> items) {
        if (!Boolean.TRUE.equals(survey.getAnonymous())) {
            return;
        }
        if (CollUtil.isNotEmpty(getEnabledShareQueries(survey))) {
            addItem(items, CODE_ANONYMOUS, TARGET_QUERY, "匿名问卷不能开启公开查询，请先停用");
        }
        if (SurveyResultTypeEnum.VOTE.getType().equals(SurveySettingUtils.getCollect(survey).getResultType())) {
            addItem(items, CODE_ANONYMOUS, TARGET_SETTING, "匿名问卷不能公开投票结果，请更换提交后的展示内容");
        }
    }

    /**
     * 检查填写身份所需的密码与名单；复制、导入的问卷不带密码与名单
     */
    private static void checkAccess(SurveyDO survey, Long respondentCount, List<SurveyCheckItem> items) {
        Integer accessMode = survey.getAccessMode();
        if (SurveyAccessModeEnum.PASSWORD.getMode().equals(accessMode)) {
            if (StrUtil.isEmpty(SurveySettingUtils.getCollect(survey).getPassword())) {
                addItem(items, CODE_SETTING, TARGET_SETTING, "已选择密码访问，请设置访问密码");
            }
        } else if (SurveyAccessModeEnum.WHITELIST.getMode().equals(accessMode)) {
            if (respondentCount != null && respondentCount == 0) {
                addItem(items, CODE_SETTING, TARGET_RESPONDENT, "已选择外部白名单，请先添加名单");
            }
        } else if (SurveyAccessModeEnum.PRIVATE.getMode().equals(accessMode)) {
            if (survey.getRespondentScope() == null) {
                addItem(items, CODE_SETTING, TARGET_SETTING, "已选择内部员工填写，请设置填写范围");
            } else if (SurveyRespondentScopeEnum.SPECIFIED.getScope().equals(survey.getRespondentScope())
                    && respondentCount != null && respondentCount == 0) {
                addItem(items, CODE_SETTING, TARGET_RESPONDENT, "已选择指定员工填写，请先添加员工");
            }
        }
    }

    /**
     * 检查题目是否适用于当前的投放设置：成员、部门名单不对外公开，匿名问卷不公开实时票数
     */
    private static void checkQuestionSettings(SurveyDO survey, Map<String, String> labels, List<SurveyCheckItem> items) {
        boolean internal = SurveyAccessModeEnum.PRIVATE.getMode().equals(survey.getAccessMode());
        for (SurveyQuestion question : SurveySchemaUtils.getAnswerableQuestions(survey.getContent())) {
            SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
            if (!internal && type.isOrganizationSelect()) {
                addQuestionItem(items, CODE_SETTING, TARGET_QUESTION, question.getKey(), labels.get(question.getKey())
                        + "为" + type.getName() + "题，仅支持内部员工填写，请将访问模式改为内部员工填写或删除该题");
            }
            if (Boolean.TRUE.equals(survey.getAnonymous()) && SurveyValueUtils.isVoteStatShown(question)) {
                addQuestionItem(items, CODE_ANONYMOUS, TARGET_QUESTION, question.getKey(),
                        labels.get(question.getKey()) + "开启了作答页实时票数，匿名问卷不支持，请先关闭");
            }
        }
    }

    /**
     * 检查公开查询的条件题；保存设置后，草稿可能又删除了题目或修改了题型
     */
    private static void checkShareQueries(SurveyDO survey, List<SurveyCheckItem> items) {
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(survey.getContent());
        for (SurveyDO.ShareQuery shareQuery : getEnabledShareQueries(survey)) {
            if (!questionMap.keySet().containsAll(shareQuery.getConditionKeys())) {
                addItem(items, CODE_SETTING, TARGET_QUERY,
                        "公开查询「" + shareQuery.getName() + "」的条件题已被删除，请重新选择或停用");
                continue;
            }
            boolean invalid = shareQuery.getConditionKeys().stream().map(questionMap::get)
                    .anyMatch(question -> !SurveyQuestionTypeEnum.isQueryCondition(question.getType()));
            if (invalid) {
                addItem(items, CODE_SETTING, TARGET_QUERY,
                        "公开查询「" + shareQuery.getName() + "」的条件题须为单行文本、数字、日期、单选或随机编号题，请重新选择或停用");
            }
        }
    }

    /**
     * 获得已开启的公开查询
     */
    private static List<SurveyDO.ShareQuery> getEnabledShareQueries(SurveyDO survey) {
        return filterList(survey.getShareQueries(), shareQuery -> Boolean.TRUE.equals(shareQuery.getEnabled()));
    }

    // ========== 预约时段 ==========

    /**
     * 检查预约题是否已设置时段
     */
    private static void checkBookings(SurveyDO survey, Set<String> bookingQuestionKeys, Map<String, String> labels,
                                      List<SurveyCheckItem> items) {
        // 1. 筛选预约题
        List<SurveyQuestion> questions = filterList(SurveySchemaUtils.getAnswerableQuestions(survey.getContent()),
                question -> SurveyQuestionTypeEnum.BOOKING.getType().equals(question.getType()));

        // 2. 逐题检查
        for (SurveyQuestion question : questions) {
            if (!bookingQuestionKeys.contains(question.getKey())) {
                addQuestionItem(items, CODE_BOOKING, TARGET_BOOKING, question.getKey(),
                        labels.get(question.getKey()) + "尚未设置预约时段");
            }
        }
    }

    // ========== 历史版本 ==========

    /**
     * 检查题目的答案形态是否与全部历史版本冲突；没有答卷时也要检查，旧版本可能仍有人在填写
     */
    private static void checkShape(SurveyDO survey, List<SurveyVersionDO> versions, Map<String, String> labels,
                                   List<SurveyCheckItem> items) {
        // 从新到旧逐个版本比对，每道题只提示一次
        List<SurveyQuestion> questions = SurveySchemaUtils.getAnswerableQuestions(survey.getContent());
        Set<String> conflictKeys = new HashSet<>();
        for (SurveyVersionDO version : versions) {
            Map<String, SurveyQuestion> historyMap = SurveySchemaUtils.getQuestionMap(version.getContent());
            for (SurveyQuestion question : questions) {
                SurveyQuestion history = historyMap.get(question.getKey());
                if (history == null || SurveyAnswerUtils.isSameShape(question, history)
                        || !conflictKeys.add(question.getKey())) {
                    continue;
                }
                String message = ObjUtil.equal(question.getType(), history.getType())
                        ? "的列或子题类型与历史版本不一致，请删除后新建"
                        : "已由" + getTypeName(history.getType()) + "改为" + getTypeName(question.getType()) + "，请删除后新建题目";
                addQuestionItem(items, CODE_SHAPE, TARGET_QUESTION, question.getKey(),
                        labels.get(question.getKey()) + message);
            }
        }
    }

    /**
     * 获得题型名称，未知题型返回编码
     */
    private static String getTypeName(String type) {
        SurveyQuestionTypeEnum typeEnum = SurveyQuestionTypeEnum.of(type);
        return typeEnum != null ? typeEnum.getName() : type;
    }

    // ========== 公共方法 ==========

    /**
     * 添加检查结果
     */
    private static void addItem(List<SurveyCheckItem> items, String code, String target, String message) {
        items.add(new SurveyCheckItem().setCode(code).setTarget(target).setMessage(message));
    }

    /**
     * 添加带题目定位的检查结果
     */
    private static void addQuestionItem(List<SurveyCheckItem> items, String code, String target,
                                        String questionKey, String message) {
        items.add(new SurveyCheckItem().setCode(code).setTarget(target).setMessage(message).setQuestionKey(questionKey));
    }

}
