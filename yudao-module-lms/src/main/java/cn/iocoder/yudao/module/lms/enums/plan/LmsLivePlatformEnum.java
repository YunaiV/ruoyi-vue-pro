package cn.iocoder.yudao.module.lms.enums.plan;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * LMS 直播平台枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsLivePlatformEnum implements ArrayValuable<Integer> {

    NONE(0, "无"),
    TENCENT(1, "腾讯会议"),
    DINGTALK(2, "钉钉"),
    FEISHU(3, "飞书"),
    OTHER(9, "其他");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsLivePlatformEnum::getPlatform).toArray(Integer[]::new);

    /**
     * 平台
     */
    private final Integer platform;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
