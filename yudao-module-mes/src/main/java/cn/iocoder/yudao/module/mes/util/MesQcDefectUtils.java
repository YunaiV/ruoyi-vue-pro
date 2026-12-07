package cn.iocoder.yudao.module.mes.util;

import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * MES 质检缺陷统计的工具类：来料、过程、出货、退货检验单共用的缺陷率计算
 *
 * 缺陷记录的分级汇总、检验单校验与落库仍由各检验单 Service 负责
 *
 * @author 芋道源码
 */
@UtilityClass
public class MesQcDefectUtils {

    /**
     * 百分比的倍数
     */
    private static final BigDecimal PERCENT = BigDecimal.valueOf(100);

    /**
     * 计算缺陷率（百分比）：缺陷数量 × 100 ÷ 检测数量，保留 2 位小数，四舍五入
     *
     * @param defectQuantity 缺陷数量
     * @param checkQuantity 检测数量
     * @return 缺陷率；检测数量为空或不大于 0 时返回 {@link BigDecimal#ZERO}
     */
    public static BigDecimal calculateDefectRate(int defectQuantity, BigDecimal checkQuantity) {
        if (checkQuantity == null || checkQuantity.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(defectQuantity).multiply(PERCENT).divide(checkQuantity, 2, RoundingMode.HALF_UP);
    }

}
