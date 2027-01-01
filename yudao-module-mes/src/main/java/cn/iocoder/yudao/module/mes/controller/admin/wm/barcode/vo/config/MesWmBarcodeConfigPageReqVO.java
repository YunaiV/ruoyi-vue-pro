package cn.iocoder.yudao.module.mes.controller.admin.wm.barcode.vo.config;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.wm.BarcodeBizTypeEnum;
import cn.iocoder.yudao.module.mes.enums.wm.BarcodeFormatEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - MES 条码配置分页 Request VO")
@Data
public class MesWmBarcodeConfigPageReqVO extends PageParam {

    @Schema(description = "条码格式，参见 BarcodeFormatEnum 枚举", example = "1")
    @InEnum(BarcodeFormatEnum.class)
    private Integer format;

    @Schema(description = "业务类型，参见 BarcodeBizTypeEnum 枚举", example = "102")
    @InEnum(BarcodeBizTypeEnum.class)
    private Integer bizType;

    @Schema(description = "是否自动生成", example = "true")
    private Boolean autoGenerateFlag;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

}
