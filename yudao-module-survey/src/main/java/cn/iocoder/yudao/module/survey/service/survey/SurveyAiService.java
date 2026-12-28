package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateRespVO;
import jakarta.validation.Valid;

/**
 * AI 生题 Service 接口
 *
 * @author 芋道源码
 */
public interface SurveyAiService {

    /**
     * 按阶段生成大纲或题目；只返回结果，不保存
     *
     * @param userId 用户编号
     * @param reqVO 生成信息
     * @return 大纲或题目
     */
    SurveyAiGenerateRespVO generate(Long userId, @Valid SurveyAiGenerateReqVO reqVO);

}
