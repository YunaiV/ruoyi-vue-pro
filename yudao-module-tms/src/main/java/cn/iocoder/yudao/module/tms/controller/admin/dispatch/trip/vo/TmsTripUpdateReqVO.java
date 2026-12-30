package cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo;

import cn.hutool.core.collection.CollUtil;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Schema(description = "管理后台 - 编辑派车单配载 Request VO")
@Data
public class TmsTripUpdateReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "计划发车时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "计划发车时间不能为空")
    private LocalDateTime planDepartTime;

    @Schema(description = "备注", example = "随便")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

    @Schema(description = "配载订单", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "配载订单不能为空")
    @Valid
    private List<TmsTripCreateReqVO.Order> orders;

    @Schema(description = "经停站，为空时自动生成")
    @Valid
    private List<TmsTripCreateReqVO.Stop> stops;

    @Schema(description = "是否已确认提醒", example = "true")
    private Boolean confirmWarnings;

    @AssertTrue(message = "同一订单不能重复配载到一辆车")
    @JsonIgnore
    public boolean isOrdersValid() {
        return CollUtil.isEmpty(orders)
                || convertSet(orders, TmsTripCreateReqVO.Order::getOrderId).size() == orders.size();
    }

}
