package cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 待出账往来方 Response VO")
@Data
public class TmsStatementCandidatePartyRespVO {

    @Schema(description = "往来方编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long partyId;

    @Schema(description = "往来方名称快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    private String partyName;

    @Schema(description = "待出账笔数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer feeCount;

    @Schema(description = "待出账金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1520000")
    private Long feeAmount;

    @Schema(description = "已有草稿对账单编号", example = "1024")
    private Long draftStatementId;

    @Schema(description = "已有草稿对账单号", example = "ST202612240001")
    private String draftStatementNo;

}
