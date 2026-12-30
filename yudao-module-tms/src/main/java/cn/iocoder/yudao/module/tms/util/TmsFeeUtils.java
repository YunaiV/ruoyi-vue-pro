package cn.iocoder.yudao.module.tms.util;

import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import lombok.experimental.UtilityClass;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;

/**
 * TMS 费用工具类
 *
 * @author 芋道源码
 */
@UtilityClass
public class TmsFeeUtils {

    /**
     * 判断是否车次共享应付，统计毛利时均摊到车上订单
     *
     * @param fee 费用
     * @return 是否车次共享应付
     */
    public static boolean isSharedFee(TmsFeeDO fee) {
        return TmsFeeDirectionEnum.PAYABLE.getDirection().equals(fee.getDirection())
                && fee.getOrderId() == null && fee.getTripId() != null;
    }

    /**
     * 将派车单的共享应付均摊到车上订单；除不尽的尾差，按订单编号升序逐单多承担 1 分，保证合计等于共享应付
     *
     * @param sharedCost 共享应付合计，单位：分；扣款多于应付时为负数
     * @param orderIds 车上订单编号数组
     * @return 均摊成本 Map，key 为订单编号
     */
    public static Map<Long, Long> allocateSharedCost(long sharedCost, Collection<Long> orderIds) {
        Map<Long, Long> costMap = new HashMap<>();
        int remaining = orderIds.size();
        for (Long orderId : new TreeSet<>(orderIds)) {
            costMap.put(orderId, Math.floorDiv(sharedCost + --remaining, (long) orderIds.size()));
        }
        return costMap;
    }

    /**
     * 构建往来方的 key
     *
     * @param partyType 往来方类型
     * @param partyId 往来方编号
     * @return key，格式为“类型_编号”
     */
    public static String buildPartyKey(Integer partyType, Long partyId) {
        return partyType + "_" + partyId;
    }

}
