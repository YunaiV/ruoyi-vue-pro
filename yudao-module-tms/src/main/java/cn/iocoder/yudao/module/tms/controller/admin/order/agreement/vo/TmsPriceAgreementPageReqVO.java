package cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 价格协议分页 Request VO")
@Data
public class TmsPriceAgreementPageReqVO extends PageParam {

    @Schema(description = "协议方向，参见 TmsFeeDirectionEnum 枚举", example = "1")
    @InEnum(TmsFeeDirectionEnum.class)
    private Integer direction;

    @Schema(description = "协议编号", example = "NO202612240001")
    private String no;

    @Schema(description = "协议名称", example = "华东特种钢材")
    private String name;

    @Schema(description = "往来对象编号", example = "1024")
    private Long partnerId;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "1")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "生效日期")
    @Size(min = 2, max = 2, message = "生效日期范围需要包含开始、结束日期")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] effectiveDate;

}
