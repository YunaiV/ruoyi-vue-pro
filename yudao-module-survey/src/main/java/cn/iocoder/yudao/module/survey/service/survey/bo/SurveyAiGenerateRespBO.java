package cn.iocoder.yudao.module.survey.service.survey.bo;

import lombok.Data;

import java.util.List;

/**
 * 大模型返回的结果
 *
 * @author 芋道源码
 */
@Data
public class SurveyAiGenerateRespBO {

    /**
     * 题目列表；大纲阶段只含标题与题型
     */
    private List<SurveyQuestionBuildReqBO> questions;

}
