package cn.iocoder.yudao.module.survey.dal.mysql.webhook;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookLogPageReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.webhook.SurveyWebhookLogDO;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookLogStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * 问卷 Webhook 投递日志 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface SurveyWebhookLogMapper extends BaseMapperX<SurveyWebhookLogDO> {

    default PageResult<SurveyWebhookLogDO> selectPage(SurveyWebhookLogPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<SurveyWebhookLogDO>()
                .eq(SurveyWebhookLogDO::getSurveyId, reqVO.getSurveyId())
                .eqIfPresent(SurveyWebhookLogDO::getWebhookId, reqVO.getWebhookId())
                .eqIfPresent(SurveyWebhookLogDO::getStatus, reqVO.getStatus())
                .orderByDesc(SurveyWebhookLogDO::getId));
    }

    /**
     * 查询需要补偿发送的日志编号：到达重试时间的待发送，或发送超时的发送中
     *
     * @param now 当前时间
     * @param timeoutTime 最后发送时间早于它的发送中，视为发送超时
     * @param limit 数量上限
     */
    default List<Long> selectIdListByRetry(LocalDateTime now, LocalDateTime timeoutTime, Integer limit) {
        LambdaQueryWrapperX<SurveyWebhookLogDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(SurveyWebhookLogDO::getId);
        wrapper.and(w -> w
                .nested(pending -> pending
                        .eq(SurveyWebhookLogDO::getStatus, SurveyWebhookLogStatusEnum.PENDING.getStatus())
                        .le(SurveyWebhookLogDO::getNextRetryTime, now))
                .or(sending -> sending
                        .eq(SurveyWebhookLogDO::getStatus, SurveyWebhookLogStatusEnum.SENDING.getStatus())
                        .lt(SurveyWebhookLogDO::getLastSendTime, timeoutTime)));
        wrapper.orderByAsc(SurveyWebhookLogDO::getId);
        return convertList(selectListLimitN(wrapper, limit), SurveyWebhookLogDO::getId);
    }

    /**
     * 更新投递日志，状态或发送次数已变化时影响 0 行；重试时间、响应与错误信息为空时清空
     */
    default int updateByIdAndStatusAndSendCount(SurveyWebhookLogDO updateObj, Integer status, Integer sendCount) {
        return update(new SurveyWebhookLogDO().setRequestUrl(updateObj.getRequestUrl()).setStatus(updateObj.getStatus())
                .setSendCount(updateObj.getSendCount()).setLastSendTime(updateObj.getLastSendTime()),
                new LambdaUpdateWrapper<SurveyWebhookLogDO>()
                .set(SurveyWebhookLogDO::getNextRetryTime, updateObj.getNextRetryTime())
                .set(SurveyWebhookLogDO::getHttpStatus, updateObj.getHttpStatus())
                .set(SurveyWebhookLogDO::getResponseBody, updateObj.getResponseBody())
                .set(SurveyWebhookLogDO::getErrorMessage, updateObj.getErrorMessage())
                .eq(SurveyWebhookLogDO::getId, updateObj.getId())
                .eq(SurveyWebhookLogDO::getStatus, status)
                .eq(SurveyWebhookLogDO::getSendCount, sendCount));
    }

    /**
     * 清空答卷的请求体
     */
    default int updateRequestBodyByAnswerId(Long answerId, String requestBody) {
        return update(new SurveyWebhookLogDO().setRequestBody(requestBody),
                new LambdaUpdateWrapper<SurveyWebhookLogDO>().eq(SurveyWebhookLogDO::getAnswerId, answerId));
    }

    /**
     * 将答卷未完成的投递置为失败
     */
    default int updateFailedByAnswerId(Long answerId, String errorMessage) {
        SurveyWebhookLogDO updateObj = new SurveyWebhookLogDO()
                .setStatus(SurveyWebhookLogStatusEnum.FAILED.getStatus()).setErrorMessage(errorMessage);
        return update(updateObj, new LambdaUpdateWrapper<SurveyWebhookLogDO>()
                .set(SurveyWebhookLogDO::getNextRetryTime, null, JDBC_TYPE_TIMESTAMP)
                .eq(SurveyWebhookLogDO::getAnswerId, answerId)
                .in(SurveyWebhookLogDO::getStatus, SurveyWebhookLogStatusEnum.UNFINISHED_STATUSES));
    }

    default int deleteListBySurveyId(Long surveyId) {
        return delete(SurveyWebhookLogDO::getSurveyId, surveyId);
    }

    /**
     * 物理删除答卷的全部日志，包含已逻辑删除的；租户条件由拦截器拼接
     */
    @Delete("DELETE FROM survey_webhook_log WHERE answer_id = #{answerId}")
    int deleteListByAnswerId(@Param("answerId") Long answerId);

}
