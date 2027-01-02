package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.collection.ListUtil;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.exceptions.UtilException;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.core.util.URLUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.crypto.digest.HmacAlgorithm;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerSourceEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookMethodEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookPresetEnum;
import cn.iocoder.yudao.module.survey.service.webhook.bo.SurveyWebhookRequestBuildRespBO;
import lombok.experimental.UtilityClass;
import okhttp3.HttpUrl;

import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

import static cn.hutool.core.date.DatePattern.NORM_DATETIME_PATTERN;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.WEBHOOK_URL_INVALID;

/**
 * Webhook 工具类：校验与打码推送地址，组装载荷与签名
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyWebhookUtils {

    /**
     * 推送动作：收到新答卷
     */
    public static final String ACTION_CREATE = "create";
    /**
     * 推送动作：填写者修改了答卷
     */
    public static final String ACTION_UPDATE = "update";
    /**
     * 推送动作：答卷被作废
     */
    public static final String ACTION_INVALID = "invalid";
    /**
     * 推送动作：作废的答卷被恢复
     */
    public static final String ACTION_RESTORE = "restore";
    /**
     * 推送动作：答卷被删除
     */
    public static final String ACTION_DELETE = "delete";

    /**
     * 测试推送的事件类型
     */
    public static final String EVENT_TEST = "TEST";

    /**
     * 答卷删除后的空载荷，不能再发送
     */
    public static final String EMPTY_PAYLOAD = "{}";
    /**
     * 答卷删除后，终止投递的错误信息
     */
    public static final String ANSWER_DELETED_MESSAGE = "答卷已删除";

    /**
     * 地址的最大长度，对应 survey_webhook_log.request_url
     */
    private static final int URL_MAX_LENGTH = 500;
    /**
     * GET 推送的完整地址的最大长度，超过时不带 payload 参数，避免接收方返回 414
     */
    private static final int GET_URL_MAX_LENGTH = 2048;
    /**
     * GET 推送时，从载荷中取出并拼接到地址上的字段
     */
    private static final List<String> GET_PARAM_KEYS = ListUtil.of("action", "surveyId", "surveyCode",
            "answerId", "status", "source", "endTime", "totalScore");
    /**
     * 打码后的内容
     */
    private static final String MASK = "******";

    /**
     * 推送动作的名称，用于机器人消息；Key 为推送动作
     */
    private static final Map<String, String> ACTION_NAMES = MapUtil.<String, String>builder()
            .put(ACTION_CREATE, "收到新答卷").put(ACTION_UPDATE, "答卷已修改")
            .put(ACTION_INVALID, "答卷已作废").put(ACTION_RESTORE, "答卷已恢复")
            .put(ACTION_DELETE, "答卷已删除").build();

    // ========== 地址 ==========

    /**
     * 校验地址为合法的 http 或 https 地址，且不指向禁止访问的主机
     *
     * @param url 地址
     * @param allowPrivate 是否允许访问私网地址，参见 {@link SurveyNetworkUtils}
     */
    public static void validateUrl(String url, boolean allowPrivate) {
        if (StrUtil.isBlank(url)) {
            throw exception(WEBHOOK_URL_INVALID, "不能为空");
        }
        if (url.length() > URL_MAX_LENGTH) {
            throw exception(WEBHOOK_URL_INVALID, "长度不能超过 " + URL_MAX_LENGTH);
        }
        // 与发送请求时使用相同的解析方法，避免校验的主机与实际访问的主机不一致
        HttpUrl httpUrl = HttpUtils.isHttpUrl(url) ? HttpUrl.parse(url) : null;
        if (httpUrl == null) {
            throw exception(WEBHOOK_URL_INVALID, "仅支持 http 或 https 地址");
        }
        if (!httpUrl.username().isEmpty() || !httpUrl.password().isEmpty()) {
            throw exception(WEBHOOK_URL_INVALID, "不能包含账号密码");
        }
        if (SurveyNetworkUtils.isForbiddenUrl(url, allowPrivate)) {
            throw exception(WEBHOOK_URL_INVALID, "不能指向内网或本机地址");
        }
    }

    /**
     * 地址打码：只保留协议、主机与端口，令牌可能在路径的任意一段或参数里
     *
     * @param url 地址
     * @return 打码后的地址；无法解析时整体隐藏
     */
    public static String maskUrl(String url) {
        if (StrUtil.isBlank(url)) {
            return url;
        }
        URL httpUrl = parseHttpUrl(url);
        if (httpUrl == null) {
            return MASK;
        }
        boolean defaultPort = httpUrl.getPort() < 0 || httpUrl.getPort() == httpUrl.getDefaultPort();
        return httpUrl.getProtocol() + "://" + httpUrl.getHost() + (defaultPort ? "" : ":" + httpUrl.getPort())
                + "/" + MASK;
    }

    /**
     * 解析 http(s) 地址
     *
     * @return 解析结果，不合法时返回 null
     */
    private static URL parseHttpUrl(String url) {
        if (!HttpUtils.isHttpUrl(url)) {
            return null;
        }
        try {
            URL httpUrl = URLUtil.toUrlForHttp(url);
            return StrUtil.isNotEmpty(httpUrl.getHost()) ? httpUrl : null;
        } catch (UtilException e) {
            return null;
        }
    }

    // ========== 载荷 ==========

    /**
     * 组装载荷。通用推送带答案明细，由接收方系统处理；群机器人的消息对全群可见，只带概要，不带答案
     *
     * 删除事件只带删除概要，避免已删除的答案继续留在日志中，或再次发给外部
     *
     * @param answer 答卷；匿名答卷须先隐藏身份，参见 {@link SurveyPrivacyUtils#hideIdentity(SurveyAnswerDO)}
     */
    public static String buildPayload(Integer preset, SurveyDO survey,
                                      SurveyAnswerDO answer, SurveyWebhookEventEnum event, String action) {
        boolean deleted = SurveyWebhookEventEnum.ANSWER_DELETE.equals(event);
        if (!isRobot(preset)) {
            return JsonUtils.toJsonString(deleted ? buildGenericDeletePayload(survey, answer, event, action)
                    : buildGenericPayload(survey, answer, event, action));
        }
        List<String> lines = new ArrayList<>();
        lines.add("答卷编号：" + answer.getId());
        if (deleted) {
            lines.add("删除时间：" + LocalDateTimeUtil.format(LocalDateTime.now(), NORM_DATETIME_PATTERN));
            return buildRobotPayload(preset, survey.getTitle(), ACTION_NAMES.get(action), lines);
        }
        lines.add("提交时间：" + LocalDateTimeUtil.format(answer.getEndTime(), NORM_DATETIME_PATTERN));
        if (answer.getTotalScore() != null) {
            lines.add("总分：" + answer.getTotalScore().stripTrailingZeros().toPlainString());
        }
        return buildRobotPayload(preset, survey.getTitle(), ACTION_NAMES.get(action), lines);
    }

    /**
     * 构建通用格式的推送内容
     */
    private static Map<String, Object> buildGenericPayload(SurveyDO survey,
                                                           SurveyAnswerDO answer, SurveyWebhookEventEnum event,
                                                           String action) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("event", event.getType());
        payload.put("action", action);
        payload.put("surveyId", survey.getId());
        payload.put("surveyCode", survey.getCode());
        payload.put("surveyTitle", survey.getTitle());
        payload.put("version", answer.getVersion());
        payload.put("answerId", answer.getId());
        payload.put("status", answer.getStatus());
        payload.put("source", SurveyAnswerSourceEnum.ofClientAnswerId(answer.getClientAnswerId()).getSource());
        payload.put("channelCode", answer.getChannelCode());
        payload.put("endTime", LocalDateTimeUtil.format(answer.getEndTime(), NORM_DATETIME_PATTERN));
        payload.put("duration", answer.getDuration());
        payload.put("totalScore", answer.getTotalScore());
        payload.put("anonymous", answer.getAnonymous());
        payload.put("userId", answer.getUserId());
        payload.put("ext", answer.getExtValue());
        payload.put("answers", answer.getAnswers());
        return payload;
    }

    /**
     * 构建通用格式的删除事件内容：只含删除概要，不含答案与填写人
     */
    private static Map<String, Object> buildGenericDeletePayload(SurveyDO survey,
                                                                 SurveyAnswerDO answer, SurveyWebhookEventEnum event,
                                                                 String action) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("event", event.getType());
        payload.put("action", action);
        payload.put("surveyId", survey.getId());
        payload.put("surveyCode", survey.getCode());
        payload.put("surveyTitle", survey.getTitle());
        payload.put("answerId", answer.getId());
        payload.put("status", answer.getStatus());
        payload.put("source", SurveyAnswerSourceEnum.ofClientAnswerId(answer.getClientAnswerId()).getSource());
        payload.put("anonymous", answer.getAnonymous());
        payload.put("deletedAt", LocalDateTimeUtil.format(LocalDateTime.now(), NORM_DATETIME_PATTERN));
        return payload;
    }

    /**
     * 构建测试推送的内容
     */
    public static String buildTestPayload(Integer preset, SurveyDO survey) {
        if (!isRobot(preset)) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("event", EVENT_TEST);
            payload.put("surveyId", survey.getId());
            payload.put("surveyCode", survey.getCode());
            payload.put("surveyTitle", survey.getTitle());
            return JsonUtils.toJsonString(payload);
        }
        return buildRobotPayload(preset, survey.getTitle(), "测试消息",
                Collections.singletonList("收到这条消息，说明群机器人配置正确"));
    }

    /**
     * 构建群机器人格式的推送内容
     */
    private static String buildRobotPayload(Integer preset, String title, String subject, List<String> lines) {
        String safeTitle = escapeMarkdown(title);
        StringBuilder text = new StringBuilder();
        lines.forEach(line -> text.append("\n\n").append(escapeMarkdown(line)));
        Map<String, Object> payload = new LinkedHashMap<>();
        if (SurveyWebhookPresetEnum.WECOM.getPreset().equals(preset)) {
            payload.put("msgtype", "markdown");
            payload.put("markdown", Collections.singletonMap("content",
                    "**" + subject + "**\n\n问卷：" + safeTitle + text));
        } else if (SurveyWebhookPresetEnum.DINGTALK.getPreset().equals(preset)) {
            Map<String, Object> markdown = new LinkedHashMap<>();
            markdown.put("title", subject);
            markdown.put("text", "#### " + subject + "\n\n问卷：" + safeTitle + text);
            payload.put("msgtype", "markdown");
            payload.put("markdown", markdown);
        } else {
            Map<String, Object> header = Collections.singletonMap("title",
                    MapUtil.<String, Object>builder("tag", "plain_text").put("content", subject).build());
            Map<String, Object> element = MapUtil.<String, Object>builder("tag", "markdown")
                    .put("content", "问卷：" + safeTitle + text).build();
            Map<String, Object> card = new LinkedHashMap<>();
            card.put("header", header);
            card.put("elements", Collections.singletonList(element));
            payload.put("msg_type", "interactive");
            payload.put("card", card);
        }
        return JsonUtils.toJsonString(payload);
    }

    /**
     * 去掉问卷标题中的 Markdown 与 @ 语法，避免借标题在群里 @所有人 或伪造链接
     */
    static String escapeMarkdown(String text) {
        return StrUtil.nullToEmpty(text).replaceAll("[\\r\\n]+", " ").replace("@", "＠")
                .replaceAll("[\\\\`*_\\[\\]()<>#|~]", " ").trim();
    }

    // ========== 请求 ==========

    /**
     * 组装带签名的请求；签名带时间戳，必须在每次发送时生成
     *
     * @param preset 渠道预设
     * @param method 请求方式，枚举 {@link SurveyWebhookMethodEnum}；群机器人固定使用 POST
     * @param url 地址
     * @param secret 签名密钥，可为空
     * @param deliveryId 投递编号，供接收方去重
     * @param event 事件类型
     * @param payload 载荷
     * @param timestamp 毫秒时间戳
     * @return 请求
     */
    public static SurveyWebhookRequestBuildRespBO buildRequest(Integer preset, String method, String url, String secret,
                                                               String deliveryId, String event, String payload, long timestamp) {
        String requestMethod = SurveyWebhookMethodEnum.normalize(preset, method);
        Map<String, String> headers = new LinkedHashMap<>();
        if (!isRobot(preset)) {
            headers.put("X-Survey-Delivery", deliveryId);
            headers.put("X-Survey-Event", event);
            headers.put("X-Survey-Timestamp", String.valueOf(timestamp));
            if (StrUtil.isNotEmpty(secret)) {
                headers.put("X-Survey-Signature", "sha256=" + DigestUtil.hmac(HmacAlgorithm.HmacSHA256,
                        secret.getBytes(StandardCharsets.UTF_8)).digestHex(timestamp + "." + payload));
            }
            // GET 没有请求体，内容拼接到地址上；签名规则与 POST、PUT 相同
            if (SurveyWebhookMethodEnum.GET.getMethod().equals(requestMethod)) {
                return new SurveyWebhookRequestBuildRespBO(requestMethod, buildGetUrl(url, deliveryId, event, payload), headers, null);
            }
            return new SurveyWebhookRequestBuildRespBO(requestMethod, url, headers, payload);
        }
        if (StrUtil.isEmpty(secret)) {
            return new SurveyWebhookRequestBuildRespBO(requestMethod, url, headers, payload);
        }
        if (SurveyWebhookPresetEnum.DINGTALK.getPreset().equals(preset)) {
            String sign = Base64.encode(DigestUtil.hmac(HmacAlgorithm.HmacSHA256,
                    secret.getBytes(StandardCharsets.UTF_8)).digest(timestamp + "\n" + secret));
            return new SurveyWebhookRequestBuildRespBO(requestMethod, url + (url.contains("?") ? "&" : "?") + "timestamp=" + timestamp
                    + "&sign=" + HttpUtils.encodeUtf8(sign), headers, payload);
        }
        if (SurveyWebhookPresetEnum.FEISHU.getPreset().equals(preset)) {
            // 飞书以「时间戳 + 换行 + 密钥」为 HMAC 的密钥，对空串签名，时间戳单位为秒
            long seconds = timestamp / 1000;
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("timestamp", String.valueOf(seconds));
            body.put("sign", Base64.encode(DigestUtil.hmac(HmacAlgorithm.HmacSHA256,
                    (seconds + "\n" + secret).getBytes(StandardCharsets.UTF_8)).digest(new byte[0])));
            body.putAll(JsonUtils.parseMap(payload));
            return new SurveyWebhookRequestBuildRespBO(requestMethod, url, headers, JsonUtils.toJsonString(body));
        }
        return new SurveyWebhookRequestBuildRespBO(requestMethod, url, headers, payload);
    }

    /**
     * 构建 GET 推送的地址：拼接核心字段与完整载荷；地址过长时省略载荷，只保留核心字段
     */
    private static String buildGetUrl(String url, String deliveryId, String event, String payload) {
        // 1. 拼接核心字段，没有值的不拼接；锚点不会发给接收方，须去掉，否则参数会被拼到锚点里
        Map<String, Object> payloadMap = JsonUtils.parseMap(payload);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("deliveryId", deliveryId);
        params.put("event", event);
        GET_PARAM_KEYS.forEach(key -> params.put(key, payloadMap.get(key)));
        StringBuilder result = new StringBuilder(StrUtil.subBefore(url, "#", false));
        params.forEach((key, value) -> {
            if (value != null) {
                appendParam(result, key, String.valueOf(value));
            }
        });
        // 2. 拼接完整载荷
        String summaryUrl = result.toString();
        appendParam(result, "payload", payload);
        return result.length() <= GET_URL_MAX_LENGTH ? result.toString() : summaryUrl;
    }

    /**
     * 拼接一个查询参数，值会被编码
     */
    private static void appendParam(StringBuilder url, String key, String value) {
        url.append(url.indexOf("?") >= 0 ? "&" : "?").append(key).append("=").append(HttpUtils.encodeUtf8(value));
    }

    /**
     * 获得群机器人的平台返回码；这些平台出错时 HTTP 状态码仍为 200
     *
     * @param preset 渠道预设
     * @param body 响应体
     * @return 返回码，无法识别时返回 null
     */
    public static String getPlatformCode(Integer preset, String body) {
        if (!JsonUtils.isJsonObject(body)) {
            return null;
        }
        Object code = JsonUtils.parseMap(body)
                .get(SurveyWebhookPresetEnum.FEISHU.getPreset().equals(preset) ? "code" : "errcode");
        return code != null ? String.valueOf(code) : null;
    }

    /**
     * 判断是否为群机器人预设
     */
    public static boolean isRobot(Integer preset) {
        return !SurveyWebhookPresetEnum.GENERIC.getPreset().equals(preset);
    }

}
