package cn.iocoder.yudao.module.survey.service.answer.bo;

import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 答卷提交请求，已通过身份校验
 *
 * @author 芋道源码
 */
@Data
public class SurveySubmitReqBO {

    /**
     * 问卷
     */
    private SurveyDO survey;
    /**
     * 填报对象；公开、密码访问，以及全员问卷中尚未登记的员工为空
     */
    private SurveyRespondentDO respondent;
    /**
     * 内部员工编号，公开填报为空
     */
    private Long userId;
    /**
     * 提交标识
     */
    private String clientAnswerId;
    /**
     * 版本号
     */
    private Integer version;
    /**
     * 原始答案
     */
    private Map<String, Object> answers;
    /**
     * 前端传回的抽中题目 Key；没有开启卷内随机抽题时为空
     */
    private List<String> drawnQuestionKeys;
    /**
     * 渠道码
     */
    private String channelCode;
    /**
     * 外部透传参数
     */
    private String ext;
    /**
     * 前端上报的作答用时，单位：秒
     */
    private Integer duration;
    /**
     * 是否为答题限时结束，或切屏达到上限后的自动提交；仅问卷设置了答题限时或切屏上限时生效
     */
    private Boolean autoSubmit;
    /**
     * 前端上报的切屏次数；仅问卷开启切屏监测时记录，为空按 0 处理
     */
    private Integer switchScreenCount;
    /**
     * 是否为管理员在后台补录；补录不识别填写人，并允许填写成员、部门选择题
     */
    private Boolean adminCreate;
    /**
     * 短信验证码，Key 为手机号题的 Key；没有时为空
     */
    private Map<String, String> smsCodes;
    /**
     * 滑块验证的校验逻辑，不通过时抛出异常；仅公开填报且问卷开启滑块验证时传入
     */
    private Runnable captchaValidator;
    /**
     * 设备标识；内部填报，以及无法识别设备时为空
     */
    private String deviceId;
    /**
     * 微信 openid；仅开启微信授权的公开填报有值
     */
    private String wechatOpenid;
    /**
     * 微信昵称；没有获取到时为空
     */
    private String wechatNickname;
    /**
     * 用户 IP
     */
    private String userIp;
    /**
     * 浏览器 UA
     */
    private String userAgent;

}
