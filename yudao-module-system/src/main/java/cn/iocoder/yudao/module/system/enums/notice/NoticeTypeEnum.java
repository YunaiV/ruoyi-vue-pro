package cn.iocoder.yudao.module.system.enums.notice;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 通知类型
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum NoticeTypeEnum implements ArrayValuable<Integer> {

    /**
     * 通知
     */
    NOTICE(1),
    /**
     * 公告
     */
    ANNOUNCEMENT(2);

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(NoticeTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 类型
     */
    private final Integer type;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
