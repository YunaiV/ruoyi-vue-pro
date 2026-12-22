package cn.iocoder.yudao.module.trade.controller.admin.order.vo;

import cn.iocoder.yudao.module.trade.controller.admin.base.vo.member.user.MemberUserRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 交易订单的详情 Response VO")
@Data
public class TradeOrderDetailRespVO extends TradeOrderRespVO {

    /**
     * 订单项列表
     */
    @Schema(description = "订单项列表")
    private List<TradeOrderItemRespVO> items;

    /**
     * 下单用户信息
     */
    @Schema(description = "下单用户信息")
    private MemberUserRespVO user;
    /**
     * 推广用户信息
     */
    @Schema(description = "推广用户信息")
    private MemberUserRespVO brokerageUser;

    /**
     * 操作日志列表
     */
    @Schema(description = "操作日志列表")
    private List<OrderLog> logs;

    @Schema(description = "收件人地区名字", requiredMode = Schema.RequiredMode.REQUIRED, example = "上海 上海市 普陀区")
    private String receiverAreaName;

    @Schema(description = "管理后台 - 交易订单的操作日志")
    @Data
    public static class OrderLog {

        @Schema(description = "操作详情", requiredMode = Schema.RequiredMode.REQUIRED, example = "订单发货")
        private String content;

        @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
        private LocalDateTime createTime;

        @Schema(description = "用户类型，参见 UserTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer userType;

    }

}
