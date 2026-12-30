package cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 司机 Response VO")
@ExcelIgnoreUnannotated
@Data
public class TmsDriverRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @ExcelProperty("姓名")
    private String name;

    @Schema(description = "手机号", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691300")
    @ExcelProperty("手机号")
    private String mobile;

    @Schema(description = "身份证号", example = "NO202612240001")
    @ExcelProperty("身份证号")
    private String idCardNo;

    @Schema(description = "归属，参见 TmsOwnershipTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "归属", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.OWNERSHIP_TYPE)
    private Integer ownershipType;

    @Schema(description = "承运商编号", example = "1024")
    private Long carrierId;

    @Schema(description = "承运商名称", example = "申通干线外协")
    @ExcelProperty("承运商名称")
    private String carrierName;

    @Schema(description = "准驾车型，字典 tms_license_type", requiredMode = Schema.RequiredMode.REQUIRED, example = "准驾车型")
    @ExcelProperty(value = "准驾车型", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.LICENSE_TYPE)
    private String licenseType;

    @Schema(description = "默认主车编号", example = "1024")
    private Long defaultVehicleId;

    @Schema(description = "默认主车车牌", example = "沪B88210")
    @ExcelProperty("默认主车车牌")
    private String defaultVehiclePlateNo;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat(cn.iocoder.yudao.module.system.enums.DictTypeConstants.COMMON_STATUS)
    private Integer status;

    @Schema(description = "备注", example = "随便")
    private String remark;

    @Schema(description = "证照状态，参见 TmsCertStateEnum 枚举", example = "0")
    private Integer certState;

    @Schema(description = "证照剩余天数，过期为负数", example = "17")
    private Integer certRemainDays;

    @Schema(description = "账号绑定编号", example = "1024")
    private Long partyUserId;

    @Schema(description = "账号状态，参见 TmsDriverAccountStateEnum 枚举", example = "1")
    private Integer accountState;

    @Schema(description = "绑定账号昵称", example = "王师傅")
    private String accountUserName;

    @Schema(description = "手机号与绑定账号是否不一致", example = "false")
    private Boolean mobileMismatch;

    @Schema(description = "是否可派", example = "true")
    private Boolean dispatchable;

    @Schema(description = "禁派或提醒原因")
    private List<String> reasons;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
