package cn.iocoder.yudao.module.crm.controller.admin.business.vo.status;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 商机状态组新增/修改 Request VO")
@Data
public class CrmBusinessStatusSaveReqVO {

    @Schema(description = "主键", requiredMode = Schema.RequiredMode.REQUIRED, example = "2934")
    private Long id;

    @Schema(description = "状态类型名", requiredMode = Schema.RequiredMode.REQUIRED, example = "李四")
    @NotEmpty(message = "状态类型名不能为空")
    private String name;

    @Schema(description = "使用的部门编号")
    private List<Long> deptIds;

    @Schema(description = "商机状态集合", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "商机状态集合不能为空")
    @Valid
    private List<Status> statuses;

    @Data
    public static class Status {

        @Schema(description = "状态编号", example = "23899")
        private Long id;

        @Schema(description = "状态名", requiredMode = Schema.RequiredMode.REQUIRED, example = "王五")
        @NotEmpty(message = "状态名不能为空")
        private String name;

        @Schema(description = "赢单率", requiredMode = Schema.RequiredMode.REQUIRED, example = "50")
        @NotNull(message = "赢单率不能为空")
        @DecimalMin(value = "0", message = "赢单率不能小于 0")
        @DecimalMax(value = "100", message = "赢单率不能大于 100")
        @Digits(integer = 3, fraction = 2, message = "赢单率最多两位小数")
        private BigDecimal percent;

        @Schema(description = "排序", hidden = true, example = "1")
        private Integer sort;

        /**
         * 设置赢单率，超过两位小数时去掉末尾的 0，兼容数据库读回的 12.500000
         *
         * @param percent 赢单率
         * @return 当前状态
         */
        public Status setPercent(BigDecimal percent) {
            if (percent != null && percent.scale() > 2) {
                BigDecimal stripped = percent.stripTrailingZeros();
                percent = stripped.scale() < 0 ? stripped.setScale(0) : stripped;
            }
            this.percent = percent;
            return this;
        }

    }

}
