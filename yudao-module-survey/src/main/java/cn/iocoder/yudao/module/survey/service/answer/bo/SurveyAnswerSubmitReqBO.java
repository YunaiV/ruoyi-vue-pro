package cn.iocoder.yudao.module.survey.service.answer.bo;

import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import lombok.Data;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 答卷提交上下文
 *
 * @author 芋道源码
 */
@Data
public class SurveyAnswerSubmitReqBO {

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
    /**
     * 可见的随机编号题，写入答卷前逐题生成编号；甄别淘汰时为空列表
     */
    private List<SurveyQuestion> randomNumberQuestions = Collections.emptyList();
    /**
     * 短信验证码，Key 为手机号题的 Key；没有时为空
     */
    private Map<String, String> smsCodes;
    /**
     * 微信 openid；仅需要登记微信填写人时有值，匿名答卷始终为空
     */
    private String wechatOpenid;
    /**
     * 微信昵称；没有获取到时为空
     */
    private String wechatNickname;

}
