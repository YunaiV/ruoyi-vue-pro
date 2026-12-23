package cn.iocoder.yudao.module.mes.controller.admin.qc.iqc.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.qc.MesQcCheckResultEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - MES 来料检验单分页 Request VO")
@Data
public class MesQcIqcPageReqVO extends PageParam {

    @Schema(description = "检验单编号", example = "IQC2025")
    private String code;

    @Schema(description = "供应商 ID", example = "10")
    private Long vendorId;

    @Schema(description = "供应商批次号", example = "VB2025")
    private String vendorBatch;

    @Schema(description = "产品物料 ID", example = "20")
    private Long itemId;

    @Schema(description = "检测结果，参见 MesQcCheckResultEnum 枚举", example = "1")
    @InEnum(MesQcCheckResultEnum.class)
    private Integer checkResult;

    @Schema(description = "检测人员用户 ID", example = "1")
    private Long inspectorUserId;

    @Schema(description = "来料日期")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "来料日期范围格式不正确")
    private LocalDateTime[] receiveDate;

    @Schema(description = "检测日期")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "检测日期范围格式不正确")
    private LocalDateTime[] inspectDate;

}
