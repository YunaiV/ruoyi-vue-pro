package cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto;

import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrSceneEnum;
import lombok.Data;
import lombok.ToString;

/**
 * 问卷 OCR 识别 Request DTO
 *
 * 只接收图片内容，不提供图片地址：由服务端下载外部地址会带来 SSRF 风险
 *
 * @author 芋道源码
 */
@Data
public class SurveyOcrRequestDTO {

    /**
     * 识别场景
     */
    private SurveyOcrSceneEnum scene;

    /**
     * 图片内容的 Base64，不含 data: 前缀
     */
    @ToString.Exclude // 避免打印日志时，泄露证照图片
    private String imageBase64;
    /**
     * 图片内容
     */
    @ToString.Exclude // 避免打印日志时，泄露证照图片
    private byte[] imageBytes;
    /**
     * 图片的 MIME 类型
     */
    private String mimeType;

}
