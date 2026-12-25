package cn.iocoder.yudao.module.trade.controller.admin.brokerage.vo.user;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 分销用户分页 Request VO")
@Data
public class BrokerageUserPageReqVO extends PageParam {

    @Schema(description = "推广员编号", example = "4587")
    private Long bindUserId;

    @Schema(description = "推广资格", example = "true")
    private Boolean brokerageEnabled;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

    @Schema(description = "推广层级：1 - 一级；2 - 二级；为空时包含两级，不是会员等级", example = "1")
    private Integer level;

    @Schema(description = "绑定时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "绑定时间范围格式不正确")
    private LocalDateTime[] bindUserTime;

}
