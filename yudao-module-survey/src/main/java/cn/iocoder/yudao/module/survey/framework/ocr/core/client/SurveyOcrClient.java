package cn.iocoder.yudao.module.survey.framework.ocr.core.client;

import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrRequestDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrResultDTO;

/**
 * 问卷 OCR 客户端接口
 *
 * @author 芋道源码
 */
public interface SurveyOcrClient {

    /**
     * 识别图片
     *
     * @param reqDTO 识别请求
     * @return 识别结果
     */
    SurveyOcrResultDTO recognize(SurveyOcrRequestDTO reqDTO);

}
