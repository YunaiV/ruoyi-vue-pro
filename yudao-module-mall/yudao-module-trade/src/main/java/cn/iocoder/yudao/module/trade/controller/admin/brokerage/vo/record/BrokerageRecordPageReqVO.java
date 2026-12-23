package cn.iocoder.yudao.module.trade.controller.admin.brokerage.vo.record;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.trade.enums.brokerage.BrokerageRecordBizTypeEnum;
import cn.iocoder.yudao.module.trade.enums.brokerage.BrokerageRecordStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 佣金记录分页 Request VO")
@Data
public class BrokerageRecordPageReqVO extends PageParam {

    @Schema(description = "用户编号", example = "25973")
    private Long userId;

    @Schema(description = "业务类型，参见 BrokerageRecordBizTypeEnum 枚举", example = "1")
    @InEnum(BrokerageRecordBizTypeEnum.class)
    private Integer bizType;

    @Schema(description = "状态，参见 BrokerageRecordStatusEnum 枚举", example = "1")
    @InEnum(BrokerageRecordStatusEnum.class)
    private Integer status;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

    @Schema(description = "来源用户等级", example = "1")
    private Integer sourceUserLevel;

}
