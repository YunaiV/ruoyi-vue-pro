package cn.iocoder.yudao.module.fms.enums.common;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;

/**
 * FMS 余额方向枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum FmsBalanceDirectionEnum {

    DEBIT("借"),
    CREDIT("贷"),
    FLAT("平");

    /**
     * 名字
     */
    private final String name;

    /**
     * 按「借正贷负」的带符号余额取余额方向，为 0 时是平
     *
     * @param balance 带符号余额
     * @return 余额方向
     */
    public static FmsBalanceDirectionEnum valueOf(BigDecimal balance) {
        return balance.signum() > 0 ? DEBIT : balance.signum() < 0 ? CREDIT : FLAT;
    }

}
