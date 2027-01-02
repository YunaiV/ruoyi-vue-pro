package cn.iocoder.yudao.module.survey.framework.ocr.core.client.impl;

import cn.iocoder.yudao.module.survey.framework.ocr.core.client.SurveyOcrClient;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrRequestDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrResultDTO;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.OCR_NOT_CONFIGURED;

/**
 * 未配置服务商的 {@link SurveyOcrClient} 实现类
 *
 * @author 芋道源码
 */
public class NoProvideSurveyOcrClient implements SurveyOcrClient {

    @Override
    public SurveyOcrResultDTO recognize(SurveyOcrRequestDTO reqDTO) {
        throw exception(OCR_NOT_CONFIGURED);
    }

}
