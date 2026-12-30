package cn.iocoder.yudao.module.tms.enums;

/**
 * TMS 权限标识常量
 *
 * 只收录业务代码中动态校验的权限标识，与菜单配置保持一致；接口上的 {@code @PreAuthorize} 仍直接书写权限标识
 *
 * @author 芋道源码
 */
public interface PermissionConstants {

    /**
     * 承运商更新权限：详情接口据此决定是否返回完整的收款账号
     */
    String CARRIER_UPDATE = "tms:carrier:update";
    /**
     * 派车单成本查看权限：派车单据此决定是否返回共享应付、分摊成本
     */
    String TRIP_QUERY_COST = "tms:trip:query-cost";
    /**
     * 费用查看权限：异常据此决定是否返回理赔费用
     */
    String FEE_QUERY = "tms:fee:query";
    /**
     * 毛利查看权限：运输订单详情据此决定是否返回单票毛利
     */
    String FEE_PROFIT = "tms:fee:profit";

}
