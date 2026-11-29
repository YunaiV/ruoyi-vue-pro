package cn.iocoder.yudao.module.ai1.service.knowledge.index.bo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 知识库 Docling 服务状态 Response BO：不含 API Key 与请求头，只有是否配置和末 4 位
 *
 * @author 芋道源码
 */
@Data
public class AiKnowledgeDoclingStatusRespBO {

    /**
     * 是否启用（yudao.ai1.knowledge.docling.enabled）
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
    // TODO DONE @AI：需要搞成枚举么？不放在 BO 里？已改为枚举 AiKnowledgeDoclingFailureTypeEnum，本类的 FAILURE_ 常量已删除
    /**
     * 失败类别，可用时为空
     *
     * 枚举 {@link cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeDoclingFailureTypeEnum}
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
