package cn.iocoder.yudao.module.ai.controller.admin.home.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 管理后台 - AI 首页【我的】使用概览 Response VO
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AI 首页【我的】使用概览 Response VO，只统计当前登录用户")
@Data
@Accessors(chain = true)
public class AiHomeUsageRespVO {

    @Schema(description = "统计天数，含今天", requiredMode = Schema.RequiredMode.REQUIRED, example = "7")
    private Integer days;

    @Schema(description = "统计开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime beginTime;

    @Schema(description = "统计结束时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime endTime;

    // ========== 会话数：对话请求日志中产生模型请求的去重会话；消息数：消息表，排除已删除的会话与消息 ==========

    @Schema(description = "会话数：范围内产生对话请求的去重会话", requiredMode = Schema.RequiredMode.REQUIRED, example = "23")
    private Long sessionCount;

    @Schema(description = "消息数：用户与助手消息合计", requiredMode = Schema.RequiredMode.REQUIRED, example = "304")
    private Long messageCount;

    @Schema(description = "上一周期（紧邻的前 days 天）的会话数，口径同会话数", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Long previousSessionCount;

    @Schema(description = "上一周期（紧邻的前 days 天）的消息数", requiredMode = Schema.RequiredMode.REQUIRED, example = "270")
    private Long previousMessageCount;

    // ========== 请求侧：请求日志，只取对话业务类型 ==========

    @Schema(description = "请求数", requiredMode = Schema.RequiredMode.REQUIRED, example = "152")
    private Long requestCount;

    @Schema(description = "已知输入 Token 合计；范围内没有用量已知的请求时为空", example = "412600")
    private Long inputTokens;

    @Schema(description = "已知输出 Token 合计；范围内没有用量已知的请求时为空", example = "96300")
    private Long outputTokens;

    @Schema(description = "已知合计 Token，只累加用量已知的请求；没有时为空", example = "508900")
    private Long totalTokens;

    @Schema(description = "用量未知的请求数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Long unknownUsageCount;

    @Schema(description = "按日趋势，按日期升序，没有数据的日期补 0", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Trend> trends;

    @Schema(description = "按 Agent 的消息分布，按消息数倒序；只包含范围内有消息的 Agent", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Agent> agents;

    @Schema(description = "管理后台 - AI 首页【我的】使用概览的按日趋势")
    @Data
    @Accessors(chain = true)
    public static class Trend {

        @Schema(description = "日期，格式 yyyy-MM-dd", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-21")
        private String time;

        @Schema(description = "会话数：当日产生对话请求的去重会话", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
        private Long sessionCount;

        @Schema(description = "消息数", requiredMode = Schema.RequiredMode.REQUIRED, example = "46")
        private Long messageCount;

    }

    @Schema(description = "管理后台 - AI 首页【我的】使用概览的 Agent 分布")
    @Data
    @Accessors(chain = true)
    public static class Agent {

        @Schema(description = "Agent 编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Long agentId;

        @Schema(description = "Agent 名称；Agent 当前对用户不可用（已删除、关闭或取消公开）时为空", example = "通用助手")
        private String agentName;

        @Schema(description = "Agent 头像；Agent 当前对用户不可用时为空", example = "https://www.iocoder.cn/1.png")
        private String agentAvatar;

        @Schema(description = "会话数：使用该 Agent 产生对话请求的去重会话", requiredMode = Schema.RequiredMode.REQUIRED, example = "8")
        private Long sessionCount;

        @Schema(description = "消息数", requiredMode = Schema.RequiredMode.REQUIRED, example = "118")
        private Long messageCount;

    }

}
