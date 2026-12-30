package cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 异常理赔新增/修改 Request VO")
@Data
public class TmsExceptionCreateReqVO {

    @Schema(description = "订单编号", example = "1024")
    private Long orderId;

    @Schema(description = "车次编号", example = "1024")
    private Long tripId;

    @Schema(description = "异常类型，参见 TmsExceptionTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @NotNull(message = "异常类型不能为空")
    @InEnum(TmsExceptionTypeEnum.class)
    private Integer type;

    @Schema(description = "发生时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "发生时间不能为空")
    private LocalDateTime occurTime;

    @Schema(description = "异常描述", requiredMode = Schema.RequiredMode.REQUIRED, example = "异常描述")
    @NotBlank(message = "异常描述不能为空")
    @Size(max = 1000, message = "异常描述长度不能超过 1000 个字符")
    private String description;

    @Schema(description = "现场照片")
    @Size(max = 9, message = "现场照片最多 9 张")
    private List<String> fileUrls;

    @AssertTrue(message = "异常单需要关联订单或派车单")
    @JsonIgnore
    public boolean isTargetValid() {
        return orderId != null || tripId != null;
    }

    @AssertTrue(message = "货损、短少需要至少上传 1 张照片")
    @JsonIgnore
    public boolean isFileUrlsValid() {
        return ObjectUtils.notEqualsAny(type, TmsExceptionTypeEnum.DAMAGE.getType(),
                TmsExceptionTypeEnum.SHORTAGE.getType()) || CollUtil.isNotEmpty(fileUrls);
    }

}
