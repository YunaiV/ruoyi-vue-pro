package cn.iocoder.yudao.module.survey.controller.admin.statistics.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 问卷数据概览 Response VO")
@Data
public class SurveyStatisticsOverviewRespVO {

    @Schema(description = "答卷是否按匿名处理：最新版本匿名，或存在匿名答卷", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean anonymous;

    @Schema(description = "有效答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Long answerCount;

    @Schema(description = "今日有效答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Long todayCount;

    @Schema(description = "浏览数", requiredMode = Schema.RequiredMode.REQUIRED, example = "200")
    private Long viewCount;

    @Schema(description = "回收率，0 至 1；名单问卷为已提交人数除以名单人数，其它为有效答卷数除以浏览数；分母为 0 时为空", example = "0.5")
    private BigDecimal recoveryRate;

    @Schema(description = "名单人数；非名单问卷为空", example = "50")
    private Long respondentCount;

    @Schema(description = "名单中已提交的人数；非名单问卷为空", example = "25")
    private Long filledCount;

    @Schema(description = "平均用时，单位：秒；没有样本时为空", example = "120")
    private BigDecimal avgDuration;

    @Schema(description = "作废答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Long invalidCount;

    @Schema(description = "甄别淘汰答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Long screenedCount;

    @Schema(description = "渠道分布；匿名问卷为空列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Item> channels;

    @Schema(description = "设备分布，编码参见 SurveyDeviceEnum 枚举；匿名问卷为空列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Item> devices;

    @Schema(description = "地域分布，按省份聚合，另含国家与内网；匿名问卷为空列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Item> regions;

    @Schema(description = "操作系统分布；匿名问卷为空列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Item> oses;

    @Schema(description = "浏览器分布；匿名问卷为空列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Item> browsers;

    @Schema(description = "分布项")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {

        @Schema(description = "编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "default")
        private String code;

        @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "默认渠道")
        private String name;

        @Schema(description = "答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
        private Long count;

    }

}
