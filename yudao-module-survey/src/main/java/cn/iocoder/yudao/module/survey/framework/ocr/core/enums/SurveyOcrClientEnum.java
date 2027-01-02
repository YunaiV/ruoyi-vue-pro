package cn.iocoder.yudao.module.survey.framework.ocr.core.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 问卷 OCR 客户端枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyOcrClientEnum {

    NOT_PROVIDE("not_provide", "未配置"),
    MOCK("mock", "Mock 演示模式"),
    BAIDU("baidu", "百度智能云 OCR"),
    ALIYUN("aliyun", "阿里云市场 OCR"),
    TENCENT("tencent", "腾讯云 OCR"),
    VOLCENGINE("volcengine", "火山引擎 OCR"),
    DEEPSEEK("deepseek", "DeepSeek OCR");

    /**
     * 客户端编码
     */
    private final String code;
    /**
     * 客户端名
     */
    private final String name;

}
