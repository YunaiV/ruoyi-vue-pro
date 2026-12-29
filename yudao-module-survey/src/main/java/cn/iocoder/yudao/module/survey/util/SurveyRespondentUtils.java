package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.string.StrUtils;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentExternalSaveReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyFormatUtils;
import lombok.experimental.UtilityClass;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;

/**
 * 问卷填报对象工具类
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyRespondentUtils {

    /**
     * 自动生成的凭证长度
     */
    private static final int KEY_LENGTH = 12;

    /**
     * 校验并组装外部填报对象
     *
     * @param surveyId 问卷编号
     * @param reqVO 填写的信息；凭证为空时自动生成
     * @return 填报对象
     */
    public static SurveyRespondentDO buildExternalRespondent(Long surveyId, SurveyRespondentExternalSaveReqVO reqVO) {
        String extEmail = StrUtil.trimToNull(reqVO.getExtEmail());
        if (extEmail != null && !SurveyFormatUtils.isEmail(extEmail)) {
            throw exception(RESPONDENT_EMAIL_INVALID, extEmail);
        }
        String extKey = StrUtil.trimToNull(reqVO.getExtKey());
        return new SurveyRespondentDO().setSurveyId(surveyId)
                .setType(SurveyRespondentTypeEnum.EXTERNAL.getType()).setSource(SurveyRespondentSourceEnum.ASSIGNED.getSource())
                .setExtKey(extKey != null ? extKey : StrUtils.randomReadableString(KEY_LENGTH))
                .setExtName(StrUtil.trimToNull(reqVO.getExtName())).setExtEmail(extEmail).setSubmitCount(0);
    }

    /**
     * 凭证打码，避免列表截屏泄露
     */
    public static String maskExtKey(String extKey) {
        if (StrUtil.isEmpty(extKey)) {
            return extKey;
        }
        return extKey.length() <= 4 ? extKey.charAt(0) + "***"
                : extKey.substring(0, 2) + "****" + extKey.substring(extKey.length() - 2);
    }

    /**
     * 获得名单问卷的填报对象类型
     *
     * @param survey 问卷
     * @return 填报对象类型；公开、密码、内部全员问卷没有固定名单，返回空
     */
    public static Integer getAssignedRespondentType(SurveyDO survey) {
        if (SurveyAccessModeEnum.WHITELIST.getMode().equals(survey.getAccessMode())) {
            return SurveyRespondentTypeEnum.EXTERNAL.getType();
        }
        if (SurveyAccessModeEnum.PRIVATE.getMode().equals(survey.getAccessMode())
                && SurveyRespondentScopeEnum.SPECIFIED.getScope().equals(survey.getRespondentScope())) {
            return SurveyRespondentTypeEnum.INTERNAL.getType();
        }
        return null;
    }

    /**
     * 提前校验填报对象的提交次数是否已满，尽早提示；最终以提交事务内的条件更新为准
     *
     * @param survey 问卷
     * @param respondent 填报对象，可为空
     */
    public static void validateRespondentLimit(SurveyDO survey, SurveyRespondentDO respondent) {
        if (respondent != null && survey.getPerRespondentLimit() != null
                && respondent.getSubmitCount() >= survey.getPerRespondentLimit()) {
            throw exception(PUBLIC_LIMIT_EXCEEDED);
        }
    }

}
