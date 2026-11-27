package cn.iocoder.yudao.module.ai.service.knowledge.index.bo;

import lombok.Data;

import java.time.LocalDateTime;

// TODO @AI：RespBO？
/**
 * AI 知识库 Docling 服务状态 BO：不含 API Key 与请求头，只有是否配置和末 4 位
 *
 * @author 芋道源码
 */
@Data
public class AiKnowledgeDoclingStatusBO {

    // TODO @AI：需要搞成枚举么？不放在 BO 里？
    /**
     * 失败类别：未启用
     */
    public static final String FAILURE_DISABLED = "DISABLED";
    /**
     * 失败类别：连接失败
     */
    public static final String FAILURE_CONNECT = "CONNECT";
    /**
     * 失败类别：超时
     */
    public static final String FAILURE_TIMEOUT = "TIMEOUT";
    /**
     * 失败类别：鉴权失败（401）
     */
    public static final String FAILURE_UNAUTHORIZED = "UNAUTHORIZED";
    /**
     * 失败类别：未就绪
     */
    public static final String FAILURE_NOT_READY = "NOT_READY";
    /**
     * 失败类别：服务错误
     */
    public static final String FAILURE_SERVER_ERROR = "SERVER_ERROR";

    /**
     * 是否启用（yudao.ai.knowledge.docling.enabled）
     */
    private Boolean enabled;
    /**
     * 是否可用：启用且 /health（及支持时的 /ready）通过
     */
    private Boolean available;
    /**
     * 服务版本，取自 /version；取不到为空
     */
    private String version;
    /**
     * 本次检查耗时，毫秒
     */
    private Long costMillis;
    /**
     * 失败类别，可用时为空
     */
    private String failureType;
    /**
     * 失败说明，已脱敏
     */
    private String failureMessage;
    /**
     * API Key 是否已配置
     */
    private Boolean apiKeyConfigured;
    /**
     * API Key 末 4 位，未配置为空
     */
    private String apiKeyLast4;
    /**
     * 最近检查时间
     */
    private LocalDateTime checkTime;

}
