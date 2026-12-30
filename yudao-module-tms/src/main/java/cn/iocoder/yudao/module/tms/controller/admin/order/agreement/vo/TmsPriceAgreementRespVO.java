package cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 价格协议 Response VO")
@ExcelIgnoreUnannotated
@Data
public class TmsPriceAgreementRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "协议编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
    @ExcelProperty("协议编号")
    private String no;

    @Schema(description = "协议名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @ExcelProperty("协议名称")
    private String name;

    @Schema(description = "协议方向，参见 TmsFeeDirectionEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "协议方向", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.FEE_DIRECTION)
    private Integer direction;

    @Schema(description = "往来对象编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long partnerId;

    @Schema(description = "往来对象名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @ExcelProperty("往来对象名称")
    private String partnerName;

    @Schema(description = "生效开始日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-25")
    @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    @ExcelProperty("生效开始日期")
    private LocalDate effectiveStartDate;

    @Schema(description = "生效结束日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-25")
    @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    @ExcelProperty("生效结束日期")
    private LocalDate effectiveEndDate;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat(cn.iocoder.yudao.module.system.enums.DictTypeConstants.COMMON_STATUS)
    private Integer status;

    @Schema(description = "备注", example = "随便")
    private String remark;

    @Schema(description = "协议明细")
    private List<Item> items;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

    @Schema(description = "管理后台 - 价格协议明细 Response VO")
    @Data
    public static class Item {

        @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "排序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer sort;

        @Schema(description = "始发地区编号", example = "1")
        private Integer startAreaId;

        @Schema(description = "始发地区名称", example = "上海市/上海市")
        private String startAreaName;

        @Schema(description = "目的地区编号", example = "1")
        private Integer endAreaId;

        @Schema(description = "目的地区名称", example = "江苏省/苏州市")
        private String endAreaName;

        @Schema(description = "货物类型，字典 tms_goods_type", example = "1")
        private Integer goodsType;

        @Schema(description = "车型，字典 tms_vehicle_type", example = "1")
        private Integer vehicleType;

        @Schema(description = "计价方式，参见 TmsPriceTypeEnum 枚举",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer priceType;

        @Schema(description = "阶梯下限", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.500")
        private BigDecimal measureMin;

        @Schema(description = "阶梯上限", example = "10.500")
        private BigDecimal measureMax;

        @Schema(description = "单价，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long unitPrice;

    }

}
