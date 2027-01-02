package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.useragent.UserAgent;
import cn.hutool.http.useragent.UserAgentUtil;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyDeviceEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveySystemKeyEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItemProjector;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveySystemItemContext;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyRandomDrawUtils;
import lombok.experimental.UtilityClass;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 答卷统计明细工具类：把已落库的答卷展开为内存明细，用于统计与按题筛选
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyItemUtils {

    /**
     * 展开一份答卷的全部明细，包含系统键；匿名答卷先隐藏身份，不产出渠道、设备、部门
     *
     * @param answer 答卷
     * @param schema 答卷所属版本的问卷内容
     * @param needScore 是否需要测评总分、维度与等级；不需要时跳过计分
     * @return 明细列表
     */
    public static List<SurveyItem> buildItemList(SurveyAnswerDO answer, SurveySchema schema, boolean needScore) {
        SurveyAnswerDO hiddenAnswer = SurveyPrivacyUtils.hideIdentity(answer);
        Map<String, Object> answers = hiddenAnswer.getAnswers();
        // 等级没有落库，按版本规则重算
        SurveyScoreResult score = null;
        if (needScore && hiddenAnswer.getTotalScore() != null) {
            SurveySchema answerSchema = SurveyRandomDrawUtils.buildAnswerSchema(schema,
                    answer.getDrawnQuestionKeys(), Collections.singletonList(answers));
            score = SurveyScoreEngine.score(answerSchema, SurveyLogicEngine.evaluate(answerSchema, answers), answers);
        }
        List<SurveyItem> items = SurveyItemProjector.project(schema, answers);
        items.addAll(SurveyItemProjector.projectSystem(new SurveySystemItemContext()
                .setAnonymous(hiddenAnswer.getAnonymous()).setInternal(hiddenAnswer.getUserId() != null)
                .setChannelCode(hiddenAnswer.getChannelCode()).setDuration(hiddenAnswer.getDuration())
                .setDevice(getDevice(hiddenAnswer.getUserAgent())).setDeptId(hiddenAnswer.getDeptId()).setScore(score)));
        // 匿名答卷的渠道已隐藏，去掉投影时补上的默认渠道，避免被当成真实渠道筛选
        if (Boolean.TRUE.equals(hiddenAnswer.getAnonymous())) {
            items.removeIf(item -> SurveySystemKeyEnum.CHANNEL.getKey().equals(item.getQuestionKey()));
        }
        items.forEach(item -> item.setAnswerId(answer.getId()));
        return items;
    }

    /**
     * 由浏览器 UA 识别设备类型
     *
     * @param userAgent 浏览器 UA
     * @return 设备类型，参见 {@link SurveyDeviceEnum}；没有 UA 时返回 null
     */
    public static Integer getDevice(String userAgent) {
        if (StrUtil.isBlank(userAgent)) {
            return null;
        }
        if (StrUtil.contains(userAgent, "iPad")
                || (StrUtil.contains(userAgent, "Android") && !StrUtil.contains(userAgent, "Mobile"))) {
            return SurveyDeviceEnum.TABLET.getDevice();
        }
        UserAgent agent = UserAgentUtil.parse(userAgent);
        return agent != null && agent.isMobile() ? SurveyDeviceEnum.MOBILE.getDevice() : SurveyDeviceEnum.PC.getDevice();
    }

}
