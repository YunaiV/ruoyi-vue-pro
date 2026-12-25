package cn.iocoder.yudao.module.mes.controller.admin.pro.andon.vo.record;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProAndonStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - MES 安灯呼叫记录分页 Request VO")
@Data
public class MesProAndonRecordPageReqVO extends PageParam {

    @Schema(description = "工作站编号", example = "100")
    private Long workstationId;

    @Schema(description = "发起用户编号", example = "1")
    private Long userId;

    @Schema(description = "处置人编号", example = "1")
    private Long handlerUserId;

    @Schema(description = "处置状态，参见 MesProAndonStatusEnum 枚举", example = "0")
    @InEnum(MesProAndonStatusEnum.class)
    private Integer status;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

}
