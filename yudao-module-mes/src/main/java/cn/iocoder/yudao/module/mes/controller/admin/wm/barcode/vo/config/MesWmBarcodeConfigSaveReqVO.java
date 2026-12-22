package cn.iocoder.yudao.module.mes.controller.admin.wm.barcode.vo.config;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.wm.BarcodeBizTypeEnum;
import cn.iocoder.yudao.module.mes.enums.wm.BarcodeFormatEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - MES 条码配置新增/修改 Request VO")
@Data
public class MesWmBarcodeConfigSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "条码格式，参见 BarcodeFormatEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "条码格式不能为空")
    @InEnum(BarcodeFormatEnum.class)
    private Integer format;

    @Schema(description = "业务类型，参见 BarcodeBizTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "102")
    @NotNull(message = "业务类型不能为空")
    @InEnum(BarcodeBizTypeEnum.class)
    private Integer bizType;

    @Schema(description = "内容格式模板", requiredMode = Schema.RequiredMode.REQUIRED, example = "WH-{BUSINESSCODE}")
    @NotEmpty(message = "内容格式模板不能为空")
    private String contentFormat;

    @Schema(description = "内容样例", example = "WH-WH001")
    private String contentExample;

    @Schema(description = "是否自动生成", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "是否自动生成不能为空")
    private Boolean autoGenerateFlag;

    @Schema(description = "默认打印模板（打印模板编码，留空使用原条码打印）", example = "template1")
    @Size(max = 50, message = "默认打印模板编码长度不能超过 50")
    @Pattern(regexp = "^[A-Za-z0-9_.-]*$", message = "默认打印模板编码只能包含字母、数字、下划线、点、短横线")
    private String defaultTemplate;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
