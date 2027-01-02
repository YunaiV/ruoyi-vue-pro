package cn.iocoder.yudao.module.survey.service.ocr;

import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyOcrRecognizeRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyOcrStatusRespVO;
import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrSceneEnum;
import org.springframework.web.multipart.MultipartFile;

/**
 * 问卷 OCR 识图填表 Service 接口
 *
 * @author 芋道源码
 */
public interface SurveyOcrService {

    /**
     * 获得 OCR 服务商的配置状态
     *
     * @return 配置状态
     */
    SurveyOcrStatusRespVO getConfigStatus();

    /**
     * 是否已配置 OCR 服务商
     *
     * @return 是否已配置
     */
    boolean isEnabled();

    /**
     * 识别图片
     *
     * @param scene 识别场景
     * @param imageBytes 图片内容
     * @param extension 图片扩展名，不带点
     * @param rateLimitKey 限频对象，例如 ip:127.0.0.1、user:1
     * @return 识别结果
     */
    SurveyOcrRecognizeRespVO recognize(SurveyOcrSceneEnum scene, byte[] imageBytes, String extension, String rateLimitKey);

    /**
     * 按题目的 OCR 配置识别图片；调用方需先校验用户能否填写该问卷
     *
     * 识别场景取服务端保存的题目配置，没有开启识图填表的题目不能识别，避免接口被当作公共的 OCR 服务
     *
     * @param surveyId 问卷编号
     * @param version 版本号
     * @param questionKey 题目 Key
     * @param file 图片
     * @param rateLimitKey 限频对象，例如 ip:127.0.0.1、user:1
     * @param surveyMaxCount 单个问卷每分钟的最大识别次数；为空时不限制
     * @return 识别结果
     */
    SurveyOcrRecognizeRespVO recognizeQuestion(Long surveyId, Integer version, String questionKey, MultipartFile file,
                                               String rateLimitKey, Integer surveyMaxCount);

}
