package cn.iocoder.yudao.module.product.controller.admin.favorite.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 商品收藏分页 Request VO")
@Data
public class ProductFavoritePageReqVO extends PageParam {

    @Schema(description = "用户编号", example = "5036")
    private Long userId;

}
