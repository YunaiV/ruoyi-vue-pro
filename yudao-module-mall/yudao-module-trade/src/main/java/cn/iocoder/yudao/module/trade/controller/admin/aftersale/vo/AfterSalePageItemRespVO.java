package cn.iocoder.yudao.module.trade.controller.admin.aftersale.vo;

import cn.iocoder.yudao.module.trade.controller.admin.base.vo.member.user.MemberUserRespVO;
import cn.iocoder.yudao.module.trade.controller.admin.base.vo.product.property.ProductPropertyValueDetailRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 交易售后分页的每一条记录 Response VO")
@Data
public class AfterSalePageItemRespVO extends AfterSaleRespVO {

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    /**
     * 商品属性数组
     */
    @Schema(description = "商品属性数组")
    private List<ProductPropertyValueDetailRespVO> properties;

    /**
     * 用户信息
     */
    @Schema(description = "用户信息")
    private MemberUserRespVO user;

}
