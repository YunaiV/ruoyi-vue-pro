package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.string.StrUtils;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetExternalSaveReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyTargetDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyFormatUtils;
import lombok.experimental.UtilityClass;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.TARGET_EMAIL_INVALID;

/**
 * 问卷填报对象工具类
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyTargetUtils {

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
    public static SurveyTargetDO buildExternalTarget(Long surveyId, SurveyTargetExternalSaveReqVO reqVO) {
        String extEmail = StrUtil.trimToNull(reqVO.getExtEmail());
        if (extEmail != null && !SurveyFormatUtils.isEmail(extEmail)) {
            throw exception(TARGET_EMAIL_INVALID, extEmail);
        }
        String extKey = StrUtil.trimToNull(reqVO.getExtKey());
        return new SurveyTargetDO().setSurveyId(surveyId)
                .setTargetType(SurveyTargetTypeEnum.EXTERNAL.getType()).setSource(SurveyTargetSourceEnum.ASSIGNED.getSource())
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

}
