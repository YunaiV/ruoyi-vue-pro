package cn.iocoder.yudao.module.ai1.enums.session;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 后台子 Agent 通知状态的枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiSessionNoticeStatusEnum implements ArrayValuable<Integer> {

    PENDING(0, "待通知"), // 后台子会话未结束，或已结束但父会话还未读取
    NOTIFIED(1, "已通知");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiSessionNoticeStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 状态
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

    public static boolean isPending(Integer status) {
        return ObjUtil.equal(PENDING.status, status);
    }

}
