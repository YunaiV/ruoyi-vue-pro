package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyPublishCheckRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyOptionQuotaMapper;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionQuotaTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.check.SurveyCheckItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.check.SurveySchemaChecker;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerUtils;
import cn.iocoder.yudao.module.survey.util.SurveySettingUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;

/**
 * 问卷发布检查 Service 实现类；内容自身的检查由 {@link SurveySchemaChecker} 完成，这里补充依赖设置、名额与历史版本的部分
 *
 * @author 芋道源码
 */
@Service
@Validated
public class SurveyPublishCheckServiceImpl implements SurveyPublishCheckService {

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

    // TODO @AI：属性注释
    private static final String TARGET_QUESTION = "question";
    private static final String TARGET_SETTING = "setting";
    private static final String TARGET_BOOKING = "booking";
    private static final String TARGET_TARGET = "target";
    private static final String TARGET_QUERY = "query";

    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyOptionQuotaMapper optionQuotaMapper;

    @Resource
    private SurveyVersionService versionService;

    // TODO @AI：方法内注释；
    @Override
    public List<SurveyPublishCheckRespVO> checkSurvey(SurveyDO survey) {
        SurveySchema schema = survey.getContent();
        Map<String, String> labels = buildQuestionLabels(schema);
        List<SurveyCheckItem> items = new ArrayList<>(SurveySchemaChecker.check(schema));
        checkAnonymous(survey, items);
        checkAccess(survey, items);
        checkPublicQueries(survey, items);
        checkBookings(survey, labels, items);
        checkShape(survey, labels, items);
        return BeanUtils.toBean(items, SurveyPublishCheckRespVO.class);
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
        // TODO @AI：false 去比对吧。
        if (!Boolean.TRUE.equals(survey.getAnonymous())) {
            return;
        }
        if (CollUtil.isNotEmpty(getEnabledPublicQueries(survey))) {
            addItem(items, CODE_ANONYMOUS, TARGET_SETTING, "匿名问卷不能开启公开查询，请先停用");
        }
        if (SurveyResultTypeEnum.VOTE.getType().equals(SurveySettingUtils.getCollect(survey).getResultType())) {
            addItem(items, CODE_ANONYMOUS, TARGET_SETTING, "匿名问卷不能公开投票结果，请更换提交后的展示内容");
        }
    }

    /**
     * 检查填写身份所需的密码与名单；复制、导入的问卷不带密码与名单
     */
    private void checkAccess(SurveyDO survey, List<SurveyCheckItem> items) {
        Integer accessMode = survey.getAccessMode();
        if (SurveyAccessModeEnum.PASSWORD.getMode().equals(accessMode)) {
            if (StrUtil.isEmpty(SurveySettingUtils.getCollect(survey).getPassword())) {
                addItem(items, CODE_SETTING, TARGET_SETTING, "已选择密码访问，请设置访问密码");
            }
        } else if (SurveyAccessModeEnum.WHITELIST.getMode().equals(accessMode)) {
            if (surveyMapper.selectTargetCount(survey.getId(), SurveyTargetTypeEnum.EXTERNAL.getType(),
                    SurveyTargetSourceEnum.ASSIGNED.getSource()) == 0) {
                addItem(items, CODE_SETTING, TARGET_TARGET, "已选择外部白名单，请先添加名单");
            }
        } else if (SurveyAccessModeEnum.PRIVATE.getMode().equals(accessMode)) {
            if (survey.getTargetScope() == null) {
                addItem(items, CODE_SETTING, TARGET_SETTING, "已选择内部员工填写，请设置填写范围");
            } else if (SurveyTargetScopeEnum.SPECIFIED.getScope().equals(survey.getTargetScope())
                    && surveyMapper.selectTargetCount(survey.getId(), SurveyTargetTypeEnum.INTERNAL.getType(),
                    SurveyTargetSourceEnum.ASSIGNED.getSource()) == 0) {
                addItem(items, CODE_SETTING, TARGET_TARGET, "已选择指定员工填写，请先添加员工");
            }
        }
    }

    /**
     * 检查公开查询的条件题；保存设置后，草稿可能又删除了题目或修改了题型
     */
    private static void checkPublicQueries(SurveyDO survey, List<SurveyCheckItem> items) {
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(survey.getContent());
        for (SurveyDO.PublicQuery publicQuery : getEnabledPublicQueries(survey)) {
            if (!questionMap.keySet().containsAll(publicQuery.getConditionKeys())) {
                addItem(items, CODE_SETTING, TARGET_QUERY,
                        "公开查询「" + publicQuery.getName() + "」的条件题已被删除，请重新选择或停用");
                continue;
            }
            boolean invalid = publicQuery.getConditionKeys().stream().map(questionMap::get)
                    .anyMatch(question -> !SurveyQuestionTypeEnum.isQueryCondition(question.getType()));
            if (invalid) {
                addItem(items, CODE_SETTING, TARGET_QUERY,
                        "公开查询「" + publicQuery.getName() + "」的条件题须为单行文本、数字、日期或单选题，请重新选择或停用");
            }
        }
    }

    /**
     * 获得已开启的公开查询
     */
    private static List<SurveyDO.PublicQuery> getEnabledPublicQueries(SurveyDO survey) {
        return filterList(survey.getPublicQueries(), publicQuery -> Boolean.TRUE.equals(publicQuery.getEnabled()));
    }

    // ========== 预约时段 ==========

    /**
     * 检查预约题是否已设置时段
     */
    // TODO @AI：方法内注释；
    private void checkBookings(SurveyDO survey, Map<String, String> labels, List<SurveyCheckItem> items) {
        List<SurveyQuestion> questions = filterList(SurveySchemaUtils.getAnswerableQuestions(survey.getContent()),
                question -> SurveyQuestionTypeEnum.BOOKING.getType().equals(question.getType()));
        if (CollUtil.isEmpty(questions)) {
            return;
        }
        Set<String> quotaQuestionKeys = convertSet(optionQuotaMapper.selectListBySurveyId(survey.getId(), null),
                SurveyOptionQuotaDO::getQuestionKey,
                quota -> SurveyOptionQuotaTypeEnum.BOOKING.getType().equals(quota.getType()));
        for (SurveyQuestion question : questions) {
            if (!quotaQuestionKeys.contains(question.getKey())) {
                addQuestionItem(items, CODE_BOOKING, TARGET_BOOKING, question.getKey(),
                        labels.get(question.getKey()) + "尚未设置预约时段");
            }
        }
    }

    // ========== 历史版本 ==========

    /**
     * 检查题目的答案形态是否与全部历史版本冲突；没有答卷时也要检查，旧版本可能仍有人在填写
     */
    // TODO @AI：方法内注释；
    private void checkShape(SurveyDO survey, Map<String, String> labels, List<SurveyCheckItem> items) {
        if (survey.getVersion() == null) {
            return;
        }
        List<SurveyQuestion> questions = SurveySchemaUtils.getAnswerableQuestions(survey.getContent());
        Set<String> conflictKeys = new HashSet<>();
        for (SurveyVersionDO version : versionService.getVersionListBySurveyId(survey.getId())) {
            Map<String, SurveyQuestion> historyMap = SurveySchemaUtils.getQuestionMap(
                    versionService.getVersionFromCache(survey.getId(), version.getVersion()).getContent());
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
