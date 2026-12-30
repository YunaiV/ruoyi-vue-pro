package cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 对账单新增/修改 Request VO")
@Data
public class TmsStatementCreateReqVO {

    @Schema(description = "方向，参见 TmsFeeDirectionEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "方向不能为空")
    @InEnum(TmsFeeDirectionEnum.class)
    private Integer direction;

    @Schema(description = "往来方类型，参见 TmsPartyTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "往来方类型不能为空")
    @InEnum(TmsPartyTypeEnum.class)
    private Integer partyType;

    @Schema(description = "往来方编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "往来方编号不能为空")
    private Long partyId;

    @Schema(description = "账期开始", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-25")
    @NotNull(message = "账期开始不能为空")
    private LocalDate periodStart;

    @Schema(description = "账期截止", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-25")
    @NotNull(message = "账期截止不能为空")
    private LocalDate periodEnd;

    @Schema(description = "到期日", example = "2026-12-25")
    private LocalDate dueDate;

    @Schema(description = "费用编号数组", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotEmpty(message = "费用编号数组不能为空")
    @Size(max = 2000, message = "单次最多入账 2000 笔")
    private List<Long> feeIds;

    @Schema(description = "备注", example = "随便")
    @Size(max = 512, message = "备注长度不能超过 512 个字符")
    private String remark;

    @AssertTrue(message = "账期截止日期不能早于开始日期")
    @JsonIgnore
    public boolean isPeriodValid() {
        return periodStart == null || periodEnd == null || !periodEnd.isBefore(periodStart);
    }

}
