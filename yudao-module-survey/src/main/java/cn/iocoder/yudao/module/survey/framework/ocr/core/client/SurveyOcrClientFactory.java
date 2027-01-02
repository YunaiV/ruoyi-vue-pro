package cn.iocoder.yudao.module.survey.framework.ocr.core.client;

import cn.iocoder.yudao.module.survey.framework.ocr.core.enums.SurveyOcrClientEnum;

/**
 * 问卷 OCR 客户端工厂接口
 *
 * @author 芋道源码
 */
public interface SurveyOcrClientFactory {

    /**
     * 获得当前配置的客户端
     *
     * @return 客户端
     */
    SurveyOcrClient getDefaultClient();

    /**
     * 获得指定的客户端，不存在时创建
     *
     * @param clientEnum 客户端枚举
     * @return 客户端
     */
    SurveyOcrClient getOrCreateClient(SurveyOcrClientEnum clientEnum);

}
