package cn.iocoder.yudao.module.tms.enums.transit;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 回单状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsReceiptStatusEnum implements ArrayValuable<Integer> {

    PENDING_UPLOAD(0, "待上传"),
    PENDING_AUDIT(10, "待核收"),
    AUDITED(20, "已核收"),
    REJECTED(30, "已驳回"),
    EXEMPTED(40, "豁免放行");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsReceiptStatusEnum::getStatus)
            .toArray(Integer[]::new);

    /**
     * 回单状态
     */
    private final Integer status;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
