package cn.iocoder.yudao.module.survey.service.answer.bo;

import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import lombok.Data;

import java.util.Collections;
import java.util.List;

// TODO @AI：我们是不是还是 reqbo、respbo 噢；其它也是类似；
/**
 * 答卷提交上下文
 *
 * @author 芋道源码
 */
@Data
public class SurveyAnswerSubmitBO {

    /**
     * 问卷
     */
    private SurveyDO survey;
    /**
     * 提交依据的版本内容
     */
    private SurveySchema schema;
    /**
     * 待落库的答卷
     */
    private SurveyAnswerDO answer;
    /**
     * 待占用的名额槽位；甄别淘汰时为空列表
     */
    private List<SurveySlot> slots = Collections.emptyList();

}
