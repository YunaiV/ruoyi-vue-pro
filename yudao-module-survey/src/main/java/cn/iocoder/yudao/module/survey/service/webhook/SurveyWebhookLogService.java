package cn.iocoder.yudao.module.survey.service.webhook;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookLogPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookTestReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookTestRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.webhook.SurveyWebhookLogDO;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.util.SurveyWebhookUtils;
import jakarta.validation.Valid;

/**
 * 问卷 Webhook 投递日志 Service 接口
 *
 * @author 芋道源码
 */
public interface SurveyWebhookLogService {

    /**
     * 为订阅了该事件的 Webhook 写入投递日志，并在事务提交后异步发送
     *
     * 须在答卷事务内调用，答卷回滚时投递日志一并回滚
     *
     * @param survey 问卷
     * @param answer 答卷
     * @param event 事件
     * @param action 动作，参见 {@link SurveyWebhookUtils}
     */
    void createWebhookLogList(SurveyDO survey, SurveyAnswerDO answer, SurveyWebhookEventEnum event, String action);

    /**
     * 补偿发送当前租户到达重试时间，或发送超时的投递日志
     *
     * @return 处理的数量
     */
    int retryWebhookList();

    /**
     * 清空答卷的请求体，未完成的投递一并终止
     *
     * @param answerId 答卷编号
     */
    void clearRequestBodyByAnswerId(Long answerId);

    /**
     * 获得 Webhook 投递日志分页
     *
     * @param pageReqVO 分页查询
     * @param userId 用户编号
     * @return 投递日志分页
     */
    PageResult<SurveyWebhookLogDO> getWebhookLogPage(SurveyWebhookLogPageReqVO pageReqVO, Long userId);

    /**
     * 获得 Webhook 投递日志
     *
     * @param id 编号
     * @param userId 用户编号
     * @return 投递日志，不存在时返回 null
     */
    SurveyWebhookLogDO getWebhookLog(Long id, Long userId);

    /**
     * 重新推送失败的 Webhook 投递日志；沿用原请求体，地址与密钥取当前配置
     *
     * @param id 编号
     * @param userId 用户编号
     */
    void resendWebhookLog(Long id, Long userId);

    /**
     * 发送测试消息，不写投递日志
     *
     * @param reqVO 测试信息
     * @param userId 用户编号
     * @return 发送结果
     */
    SurveyWebhookTestRespVO testWebhook(@Valid SurveyWebhookTestReqVO reqVO, Long userId);

    /**
     * 删除问卷的全部 Webhook 投递日志
     *
     * @param surveyId 问卷编号
     */
    void deleteWebhookLogListBySurveyId(Long surveyId);

    /**
     * 物理删除答卷的全部 Webhook 投递日志，用于彻底删除答卷
     *
     * @param answerId 答卷编号
     */
    void deleteWebhookLogListByAnswerId(Long answerId);

}
