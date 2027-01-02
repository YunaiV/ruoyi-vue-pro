package cn.iocoder.yudao.module.survey.service.webhook;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.JdbcUtils;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookLogPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookTestReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookTestRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.webhook.SurveyWebhookLogDO;
import cn.iocoder.yudao.module.survey.dal.mysql.webhook.SurveyWebhookLogMapper;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookLogStatusEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookMethodEnum;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyService;
import cn.iocoder.yudao.module.survey.service.webhook.bo.SurveyWebhookRequestBuildRespBO;
import cn.iocoder.yudao.module.survey.service.webhook.bo.SurveyWebhookSendRespBO;
import cn.iocoder.yudao.module.survey.util.SurveyNetworkUtils;
import cn.iocoder.yudao.module.survey.util.SurveyPrivacyUtils;
import cn.iocoder.yudao.module.survey.util.SurveyWebhookUtils;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Headers;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.util.SurveyWebhookUtils.isRobot;

/**
 * 问卷 Webhook 投递日志 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class SurveyWebhookLogServiceImpl implements SurveyWebhookLogService {

    /**
     * 首次投递的补偿时间：提交后立即异步发送，进程在发送前宕机时由补偿任务兜底
     */
    private static final int FIRST_RETRY_SECONDS = 60;
    /**
     * 最多发送次数
     */
    private static final int SEND_MAX_COUNT = 3;
    /**
     * 第 1、2 次失败后的重试间隔
     */
    private static final Duration[] RETRY_DELAYS = {Duration.ofSeconds(30), Duration.ofSeconds(120)};
    /**
     * 请求对方的总超时时间，包含建立连接与读取响应
     */
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    /**
     * 响应体的最大读取大小，单位字节；超出的部分不读取，避免对方返回超大内容时占满内存
     */
    private static final long RESPONSE_MAX_BYTES = 8 * 1024;
    /**
     * 测试推送时，返回给页面的响应摘要的最大长度
     */
    private static final int TEST_RESPONSE_MAX_LENGTH = 200;
    /**
     * 请求体类型
     */
    private static final MediaType MEDIA_TYPE_JSON = MediaType.get("application/json; charset=utf-8");
    /**
     * 发送中的超时时间，须大于一次请求的最长耗时
     */
    private static final Duration SENDING_TIMEOUT = Duration.ofSeconds(60);
    /**
     * 补偿任务单次处理的数量
     */
    private static final int RETRY_BATCH_SIZE = 200;

    /**
     * HTTP 客户端，只允许推送到公网地址
     */
    private static final OkHttpClient HTTP_CLIENT = SurveyNetworkUtils.buildHttpClient(REQUEST_TIMEOUT, false);
    /**
     * HTTP 客户端，还允许推送到私网地址，由 {@link SurveyProperties#getWebhookAllowPrivateAddress()} 开启
     */
    private static final OkHttpClient PRIVATE_HTTP_CLIENT = SurveyNetworkUtils.buildHttpClient(REQUEST_TIMEOUT, true);

    @Resource
    private SurveyWebhookLogMapper webhookLogMapper;

    @Resource
    private SurveyProperties surveyProperties;

    @Resource
    private SurveyPermissionService permissionService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private SurveyService surveyService;

    @Override
    public void createWebhookLogList(SurveyDO survey, SurveyAnswerDO answer, SurveyWebhookEventEnum event, String action) {
        // 1. 写入投递日志；匿名答卷先隐藏身份，再拼装请求体
        SurveyAnswerDO hiddenAnswer = SurveyPrivacyUtils.hideIdentity(answer);
        List<SurveyWebhookLogDO> logs = new ArrayList<>();
        for (SurveyDO.Webhook webhook : CollUtil.emptyIfNull(survey.getWebhooks())) {
            if (!Boolean.TRUE.equals(webhook.getEnabled()) || !CollUtil.contains(webhook.getEvents(), event.getType())) {
                continue;
            }
            logs.add(new SurveyWebhookLogDO().setSurveyId(survey.getId()).setWebhookId(webhook.getId())
                    .setPreset(webhook.getPreset()).setEventType(event.getType()).setAnswerId(answer.getId())
                    .setRequestUrl(SurveyWebhookUtils.maskUrl(webhook.getUrl()))
                    .setRequestBody(SurveyWebhookUtils.buildPayload(webhook.getPreset(), survey, hiddenAnswer, event, action))
                    .setStatus(SurveyWebhookLogStatusEnum.PENDING.getStatus()).setSendCount(0)
                    .setNextRetryTime(LocalDateTime.now().plusSeconds(FIRST_RETRY_SECONDS)));
        }
        if (CollUtil.isEmpty(logs)) {
            return;
        }
        webhookLogMapper.insertBatch(logs);
        // 2. 事务提交后异步发送
        JdbcUtils.executeAfterCommit(() -> logs.forEach(webhookLog -> submitWebhook(webhookLog.getId())));
    }

    /**
     * 提交异步发送；线程池已满时由补偿任务发送，不影响已经完成的业务
     */
    private void submitWebhook(Long id) {
        try {
            getSelf().sendWebhookAsync(id);
        } catch (TaskRejectedException e) {
            log.warn("[submitWebhook][投递日志({}) 线程池已满，等待补偿任务发送]", id);
        }
    }

    /**
     * 异步发送一条投递日志
     */
    @Async
    public void sendWebhookAsync(Long id) {
        sendWebhook(id);
    }

    /**
     * 抢占并发送一条投递日志；已被其它线程抢占时直接返回
     */
    @VisibleForTesting
    void sendWebhook(Long id) {
        // 1.1 答卷删除后请求体已清空，不再发送
        SurveyWebhookLogDO webhookLog = webhookLogMapper.selectById(id);
        if (webhookLog == null || SurveyWebhookUtils.EMPTY_PAYLOAD.equals(webhookLog.getRequestBody())) {
            return;
        }
        // 1.2 上次发送中断，且次数已用完
        Integer sendCount = webhookLog.getSendCount();
        if (sendCount >= SEND_MAX_COUNT) {
            webhookLogMapper.updateByIdAndStatusAndSendCount(new SurveyWebhookLogDO().setId(id)
                    .setStatus(SurveyWebhookLogStatusEnum.FAILED.getStatus()).setErrorMessage("发送过程中断"),
                    webhookLog.getStatus(), sendCount);
            return;
        }
        // 1.3 抢占；发送次数同时加 1，之后回写时带上它，避免超时后的旧结果覆盖新结果
        if (webhookLogMapper.updateByIdAndStatusAndSendCount(new SurveyWebhookLogDO().setId(id)
                .setStatus(SurveyWebhookLogStatusEnum.SENDING.getStatus()).setSendCount(sendCount + 1)
                .setLastSendTime(LocalDateTime.now()), webhookLog.getStatus(), sendCount) == 0) {
            return;
        }
        webhookLog.setSendCount(sendCount + 1);
        // 2. 发送；请求方式、地址与密钥取问卷的当前配置
        SurveyDO survey = surveyService.getActiveSurvey(webhookLog.getSurveyId());
        SurveyDO.Webhook webhook = survey != null ? findFirst(CollUtil.emptyIfNull(survey.getWebhooks()),
                item -> item.getId().equals(webhookLog.getWebhookId())) : null;
        if (webhook == null || !Boolean.TRUE.equals(webhook.getEnabled())) {
            updateResult(webhookLog, new SurveyWebhookSendRespBO().setErrorMessage("订阅已删除或停用"), false);
            return;
        }
        if (ObjUtil.notEqual(webhook.getPreset(), webhookLog.getPreset())) {
            updateResult(webhookLog, new SurveyWebhookSendRespBO().setErrorMessage("订阅的渠道预设已变更"), false);
            return;
        }
        SurveyWebhookSendRespBO result = sendRequest(webhook.getPreset(),
                SurveyWebhookMethodEnum.normalize(webhook.getPreset(), webhook.getMethod()), webhook.getUrl(), webhook.getSecret(),
                String.valueOf(id), String.valueOf(webhookLog.getEventType()), webhookLog.getRequestBody());
        // 3. 回写结果
        updateResult(webhookLog, result, true);
    }

    /**
     * 回写发送结果；失败且允许重试时，由补偿任务在重试时间之后再次发送
     */
    private void updateResult(SurveyWebhookLogDO webhookLog, SurveyWebhookSendRespBO result, boolean retryable) {
        SurveyWebhookLogDO updateObj = new SurveyWebhookLogDO().setId(webhookLog.getId())
                .setHttpStatus(result.getHttpStatus())
                .setResponseBody(truncate(result.getResponseBody(), SurveyWebhookLogDO.RESPONSE_BODY_MAX_LENGTH))
                .setErrorMessage(truncate(result.getErrorMessage(), SurveyWebhookLogDO.ERROR_MESSAGE_MAX_LENGTH));
        if (result.getSuccess()) {
            updateObj.setStatus(SurveyWebhookLogStatusEnum.SUCCESS.getStatus());
        } else if (retryable && webhookLog.getSendCount() < SEND_MAX_COUNT) {
            updateObj.setStatus(SurveyWebhookLogStatusEnum.PENDING.getStatus())
                    .setNextRetryTime(LocalDateTime.now().plus(RETRY_DELAYS[webhookLog.getSendCount() - 1]));
        } else {
            updateObj.setStatus(SurveyWebhookLogStatusEnum.FAILED.getStatus());
        }
        webhookLogMapper.updateByIdAndStatusAndSendCount(updateObj,
                SurveyWebhookLogStatusEnum.SENDING.getStatus(), webhookLog.getSendCount());
    }

    /**
     * 截断到字段长度，预留省略号的位置；没有响应或没有错误时为 null
     */
    private static String truncate(String text, int maxLength) {
        return text != null ? SurveyTextUtils.truncate(text, maxLength - 1) : null;
    }

    @Override
    public int retryWebhookList() {
        LocalDateTime now = LocalDateTime.now();
        List<Long> ids = webhookLogMapper.selectIdListByRetry(now, now.minus(SENDING_TIMEOUT), RETRY_BATCH_SIZE);
        ids.forEach(id -> {
            try {
                sendWebhook(id);
            } catch (Exception e) {
                log.error("[retryWebhookList][投递日志({}) 发送异常]", id, e);
            }
        });
        return ids.size();
    }

    /**
     * 发送一次请求，不抛出异常
     *
     * @param preset 渠道预设
     * @param method 请求方式，枚举 {@link SurveyWebhookMethodEnum}
     * @param url 地址
     * @param secret 签名密钥，可为空
     * @param deliveryId 投递编号
     * @param event 事件类型
     * @param payload 载荷
     * @return 发送结果
     */
    @VisibleForTesting
    SurveyWebhookSendRespBO sendRequest(Integer preset, String method, String url, String secret, String deliveryId,
                                        String event, String payload) {
        SurveyWebhookSendRespBO result = new SurveyWebhookSendRespBO();
        try {
            // 1. 校验地址
            boolean allowPrivate = surveyProperties.getWebhookAllowPrivateAddress();
            SurveyWebhookUtils.validateUrl(url, allowPrivate);

            // 2. 发送；不跟随重定向，避免签名与载荷被转发到未配置的地址
            SurveyWebhookRequestBuildRespBO request = SurveyWebhookUtils.buildRequest(preset, method, url, secret, deliveryId,
                    event, payload, System.currentTimeMillis());
            RequestBody requestBody = request.getBody() != null
                    ? RequestBody.create(request.getBody(), MEDIA_TYPE_JSON) : null;
            Request httpRequest = new Request.Builder().url(request.getUrl()).headers(Headers.of(request.getHeaders()))
                    .method(request.getMethod(), requestBody).build();
            OkHttpClient httpClient = allowPrivate ? PRIVATE_HTTP_CLIENT : HTTP_CLIENT;
            try (Response response = httpClient.newCall(httpRequest).execute()) {
                result.setHttpStatus(response.code())
                        .setResponseBody(response.peekBody(RESPONSE_MAX_BYTES).string());
                if (!response.isSuccessful()) {
                    return result.setErrorMessage("HTTP 状态码 " + response.code());
                }
            }

            // 3. 解析结果；群机器人出错时，HTTP 状态码仍为 200
            if (isRobot(preset)) {
                result.setPlatformCode(SurveyWebhookUtils.getPlatformCode(preset, result.getResponseBody()));
                if (ObjUtil.notEqual(result.getPlatformCode(), "0")) {
                    return result.setErrorMessage("平台返回码 " + StrUtil.nullToDefault(result.getPlatformCode(), "未知"));
                }
            }
            return result.setSuccess(true);
        } catch (ServiceException e) {
            return result.setErrorMessage(e.getMessage());
        } catch (Exception e) {
            // 只打印异常信息，不打印完整地址，避免日志泄露机器人的令牌
            log.warn("[sendRequest][投递({}) 请求失败，原因({})]", deliveryId, e.getMessage());
            return result.setErrorMessage(e.getClass().getSimpleName() + "：" + StrUtil.nullToEmpty(e.getMessage()));
        }
    }

    @Override
    public void clearRequestBodyByAnswerId(Long answerId) {
        webhookLogMapper.updateRequestBodyByAnswerId(answerId, SurveyWebhookUtils.EMPTY_PAYLOAD);
        webhookLogMapper.updateFailedByAnswerId(answerId, SurveyWebhookUtils.ANSWER_DELETED_MESSAGE);
    }

    @Override
    public PageResult<SurveyWebhookLogDO> getWebhookLogPage(SurveyWebhookLogPageReqVO pageReqVO, Long userId) {
        SurveyDO survey = permissionService.validateSurveyWritable(pageReqVO.getSurveyId(), userId);
        PageResult<SurveyWebhookLogDO> pageResult = webhookLogMapper.selectPage(pageReqVO);
        pageResult.getList().forEach(webhookLog -> hideAnonymousTime(survey, webhookLog));
        return pageResult;
    }

    @Override
    public SurveyWebhookLogDO getWebhookLog(Long id, Long userId) {
        SurveyWebhookLogDO webhookLog = webhookLogMapper.selectById(id);
        if (webhookLog != null) {
            hideAnonymousTime(permissionService.validateSurveyWritable(webhookLog.getSurveyId(), userId), webhookLog);
        }
        return webhookLog;
    }

    /**
     * 匿名问卷的时间只保留到日期，与答卷列表一致，避免按投递时刻关联到填写人
     */
    private static void hideAnonymousTime(SurveyDO survey, SurveyWebhookLogDO webhookLog) {
        if (!Boolean.TRUE.equals(survey.getAnonymous())) {
            return;
        }
        webhookLog.setNextRetryTime(null)
                .setLastSendTime(LocalDateTimeUtils.getDayBeginTime(webhookLog.getLastSendTime()));
        webhookLog.setCreateTime(LocalDateTimeUtils.getDayBeginTime(webhookLog.getCreateTime()));
    }

    @Override
    public void resendWebhookLog(Long id, Long userId) {
        // 1.1 校验存在与权限
        SurveyWebhookLogDO webhookLog = webhookLogMapper.selectById(id);
        if (webhookLog == null) {
            throw exception(WEBHOOK_LOG_NOT_EXISTS);
        }
        SurveyDO survey = permissionService.validateSurveyWritable(webhookLog.getSurveyId(), userId);
        // 1.2 校验请求体可以重新推送；原请求体按旧渠道预设拼装，不能发往变更后的地址
        SurveyDO.Webhook webhook = validateWebhookExists(survey, webhookLog.getWebhookId());
        if (SurveyWebhookUtils.EMPTY_PAYLOAD.equals(webhookLog.getRequestBody())) {
            throw exception(WEBHOOK_LOG_ANSWER_DELETED);
        }
        if (ObjUtil.notEqual(webhook.getPreset(), webhookLog.getPreset())) {
            throw exception(WEBHOOK_LOG_PRESET_CHANGED);
        }
        // 1.3 校验状态；未完成的由补偿任务处理
        if (SurveyWebhookLogStatusEnum.SUCCESS.getStatus().equals(webhookLog.getStatus())) {
            throw exception(WEBHOOK_LOG_SUCCESS);
        }
        if (ObjUtil.notEqual(webhookLog.getStatus(), SurveyWebhookLogStatusEnum.FAILED.getStatus())) {
            throw exception(WEBHOOK_LOG_SENDING);
        }
        // 2. 重置发送次数后异步发送
        if (webhookLogMapper.updateByIdAndStatusAndSendCount(new SurveyWebhookLogDO().setId(id)
                .setRequestUrl(SurveyWebhookUtils.maskUrl(webhook.getUrl())).setSendCount(0)
                .setStatus(SurveyWebhookLogStatusEnum.PENDING.getStatus())
                .setNextRetryTime(LocalDateTime.now().plusSeconds(FIRST_RETRY_SECONDS)),
                webhookLog.getStatus(), webhookLog.getSendCount()) == 0) {
            throw exception(WEBHOOK_LOG_SENDING);
        }
        submitWebhook(id);
    }

    @Override
    public SurveyWebhookTestRespVO testWebhook(SurveyWebhookTestReqVO reqVO, Long userId) {
        // 1. 未填写的请求方式、地址、密钥取已保存的值
        SurveyDO survey = permissionService.validateSurveyWritable(reqVO.getSurveyId(), userId);
        String method = reqVO.getMethod();
        String url = reqVO.getUrl();
        String secret = reqVO.getSecret();
        if (StrUtil.isNotEmpty(reqVO.getWebhookId())) {
            SurveyDO.Webhook webhook = validateWebhookExists(survey, reqVO.getWebhookId());
            method = StrUtil.isNotEmpty(method) ? method : webhook.getMethod();
            url = StrUtil.isNotBlank(url) ? url : webhook.getUrl();
            secret = secret != null ? secret : webhook.getSecret();
        }
        SurveyWebhookUtils.validateUrl(url, surveyProperties.getWebhookAllowPrivateAddress());
        // 2. 发送
        long startTime = System.currentTimeMillis();
        SurveyWebhookSendRespBO result = sendRequest(reqVO.getPreset(),
                SurveyWebhookMethodEnum.normalize(reqVO.getPreset(), method), url, secret,
                IdUtil.fastSimpleUUID(), SurveyWebhookUtils.EVENT_TEST,
                SurveyWebhookUtils.buildTestPayload(reqVO.getPreset(), survey));
        long costMs = System.currentTimeMillis() - startTime;
        // 3. 返回结果；响应只带摘要，避免借测试推送读取接口的完整内容
        return new SurveyWebhookTestRespVO().setSuccess(result.getSuccess()).setHttpStatus(result.getHttpStatus())
                .setPlatformCode(result.getPlatformCode()).setCostMs(costMs).setMessage(buildTestMessage(url, result));
    }

    /**
     * 构建测试推送的提示：错误信息与响应摘要；推送到私网失败时不带响应内容，避免借此探测内网服务
     */
    private static String buildTestMessage(String url, SurveyWebhookSendRespBO result) {
        String body = StrUtil.sub(StrUtil.trim(result.getResponseBody()), 0, TEST_RESPONSE_MAX_LENGTH);
        if (result.getSuccess()) {
            return StrUtil.nullToEmpty(body);
        }
        if (StrUtil.isEmpty(body) || SurveyNetworkUtils.isForbiddenUrl(url, false)) {
            return result.getErrorMessage();
        }
        return result.getErrorMessage() + "；" + body;
    }

    /**
     * 校验 Webhook 订阅存在
     */
    @VisibleForTesting
    static SurveyDO.Webhook validateWebhookExists(SurveyDO survey, String webhookId) {
        SurveyDO.Webhook webhook = findFirst(CollUtil.emptyIfNull(survey.getWebhooks()),
                item -> item.getId().equals(webhookId));
        if (webhook == null) {
            throw exception(WEBHOOK_NOT_EXISTS);
        }
        return webhook;
    }

    @Override
    public void deleteWebhookLogListBySurveyId(Long surveyId) {
        webhookLogMapper.deleteListBySurveyId(surveyId);
    }

    @Override
    public void deleteWebhookLogListByAnswerId(Long answerId) {
        webhookLogMapper.deleteListByAnswerId(answerId);
    }

    /**
     * 获得自身的代理对象，解决 @Async 在类内调用时不生效的问题
     *
     * @return 自己
     */
    private SurveyWebhookLogServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
