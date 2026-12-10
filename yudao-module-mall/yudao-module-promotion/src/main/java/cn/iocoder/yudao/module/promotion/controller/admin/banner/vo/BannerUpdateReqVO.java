package cn.iocoder.yudao.module.promotion.controller.admin.banner.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.NotNull;

/**
 * @author xia
 */
@Schema(description = "管理后台 - Banner 更新 Request VO")
@Data
public class BannerUpdateReqVO extends BannerBaseVO {

    @Schema(description = "Banner 编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "banner 编号不能为空")
    private Long id;

}
