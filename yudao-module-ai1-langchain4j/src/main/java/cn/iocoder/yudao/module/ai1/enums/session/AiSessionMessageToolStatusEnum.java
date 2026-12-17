package cn.iocoder.yudao.module.ai1.enums.session;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 会话消息工具调用状态的枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiSessionMessageToolStatusEnum implements ArrayValuable<Integer> {

    RUNNING(10, "执行中"),
    SUCCESS(20, "成功"),
    FAIL(30, "失败"),
    UNKNOWN(40, "结果未知"); // 停止、中断时仍在执行的工具，结果无法确认

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiSessionMessageToolStatusEnum::getStatus).toArray(Integer[]::new);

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

    public static boolean isRunning(Integer status) {
        return ObjUtil.equal(RUNNING.status, status);
    }

}
