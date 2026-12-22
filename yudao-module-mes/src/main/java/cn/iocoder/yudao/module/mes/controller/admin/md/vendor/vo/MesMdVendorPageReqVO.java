package cn.iocoder.yudao.module.mes.controller.admin.md.vendor.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - MES 供应商分页 Request VO")
@Data
public class MesMdVendorPageReqVO extends PageParam {

    @Schema(description = "供应商编码", example = "V00101")
    private String code;

    @Schema(description = "供应商名称", example = "海力德")
    private String name;

    @Schema(description = "供应商简称", example = "海力德")
    private String nickname;

    @Schema(description = "供应商英文名称", example = "HLD")
    private String englishName;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
