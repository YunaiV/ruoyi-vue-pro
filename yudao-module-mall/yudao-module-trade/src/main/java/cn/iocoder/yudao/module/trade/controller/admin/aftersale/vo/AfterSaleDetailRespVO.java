package cn.iocoder.yudao.module.trade.controller.admin.aftersale.vo;

import cn.iocoder.yudao.module.trade.controller.admin.aftersale.vo.log.AfterSaleLogRespVO;
import cn.iocoder.yudao.module.trade.controller.admin.base.vo.member.user.MemberUserRespVO;
import cn.iocoder.yudao.module.trade.controller.admin.order.vo.TradeOrderItemRespVO;
import cn.iocoder.yudao.module.trade.controller.admin.order.vo.TradeOrderRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 售后订单的详情 Response VO")
@Data
public class AfterSaleDetailRespVO extends AfterSaleRespVO {

    /**
     * 订单基本信息
     */
    @Schema(description = "订单基本信息")
    private TradeOrderRespVO order;
    /**
     * 订单项列表
     */
    @Schema(description = "订单项列表")
    private TradeOrderItemRespVO orderItem;

    /**
     * 用户信息
     */
    @Schema(description = "用户信息")
    private MemberUserRespVO user;

    /**
     * 售后日志
     */
    @Schema(description = "售后日志")
    private List<AfterSaleLogRespVO> logs;

}
