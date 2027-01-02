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
     * 微信填写人的凭证前缀，后面拼接 openid
     */
    public static final String WECHAT_KEY_PREFIX = "wx:";
    /**
     * 外部姓名的最大长度
     */
    private static final int EXT_NAME_MAX_LENGTH = 64;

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
        if (StrUtil.startWith(extKey, WECHAT_KEY_PREFIX)) {
            throw exception(RESPONDENT_KEY_INVALID, "不能以 " + WECHAT_KEY_PREFIX + " 开头");
        }
        return new SurveyRespondentDO().setSurveyId(surveyId)
                .setType(SurveyRespondentTypeEnum.EXTERNAL.getType()).setSource(SurveyRespondentSourceEnum.ASSIGNED.getSource())
                .setExtKey(extKey != null ? extKey : StrUtils.randomReadableString(KEY_LENGTH))
                .setExtName(StrUtil.trimToNull(reqVO.getExtName())).setExtEmail(extEmail).setSubmitCount(0);
    }

    /**
     * 构建自动登记的微信填写人
     *
     * @param surveyId 问卷编号
     * @param openid 微信 openid
     * @param nickname 微信昵称，可为空
     * @return 填报对象
     */
    public static SurveyRespondentDO buildWechatRespondent(Long surveyId, String openid, String nickname) {
        return new SurveyRespondentDO().setSurveyId(surveyId)
                .setType(SurveyRespondentTypeEnum.WECHAT.getType()).setSource(SurveyRespondentSourceEnum.AUTO.getSource())
                .setExtKey(WECHAT_KEY_PREFIX + openid)
                .setExtName(StrUtil.trimToNull(StrUtil.sub(nickname, 0, EXT_NAME_MAX_LENGTH))).setSubmitCount(0);
    }

    /**
     * 是否为微信填写人；历史数据的类型为外部白名单，按凭证前缀识别
     */
    public static boolean isWechatRespondent(SurveyRespondentDO respondent) {
        return SurveyRespondentTypeEnum.WECHAT.getType().equals(respondent.getType())
                || StrUtil.startWith(respondent.getExtKey(), WECHAT_KEY_PREFIX);
    }

    /**
     * 获得外部填报对象在答卷中的展示名称
     *
     * @param respondent 填报对象
     * @return 姓名或微信昵称；白名单没有姓名时为打码后的凭证；内部员工，或微信用户没有昵称时返回空
     */
    public static String getDisplayName(SurveyRespondentDO respondent) {
        if (SurveyRespondentTypeEnum.INTERNAL.getType().equals(respondent.getType())) {
            return null;
        }
        if (StrUtil.isNotEmpty(respondent.getExtName()) || isWechatRespondent(respondent)) {
            return StrUtil.emptyToNull(respondent.getExtName());
        }
        return maskExtKey(respondent.getExtKey());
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
            throw exception(SHARE_LIMIT_EXCEEDED);
        }
    }

}
