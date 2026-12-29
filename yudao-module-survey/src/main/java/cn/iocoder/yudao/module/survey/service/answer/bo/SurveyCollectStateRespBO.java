package cn.iocoder.yudao.module.survey.service.answer.bo;

import cn.iocoder.yudao.module.survey.enums.survey.SurveyCollectStateEnum;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 问卷对外收集状态
 *
 * @author 芋道源码
 */
@Data
@AllArgsConstructor
public class SurveyCollectStateRespBO {

    /**
     * 收集状态
     */
    private SurveyCollectStateEnum state;
    /**
     * 状态提示，收集中时为空；可能包含富文本
     */
    private String message;

}
