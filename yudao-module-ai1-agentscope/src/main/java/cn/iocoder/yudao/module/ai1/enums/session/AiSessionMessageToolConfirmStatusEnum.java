package cn.iocoder.yudao.module.ai1.enums.session;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 会话消息工具调用确认状态的枚举：只有调用前需要用户确认的工具才有，随 tool 分块保存在库里
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiSessionMessageToolConfirmStatusEnum implements ArrayValuable<Integer> {

    WAITING(10, "待确认"), // 本轮回复已结束，等用户确认后续接
    APPROVED(20, "已允许"),
    REJECTED(30, "已拒绝"),
    EXPIRED(40, "已失效"), // 用户没有确认就发送了新消息，工具没有执行
    CANCELED(50, "已取消"); // 登记确认的这条回复被停止、中断，工具没有执行

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiSessionMessageToolConfirmStatusEnum::getStatus).toArray(Integer[]::new);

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

    public static boolean isWaiting(Integer status) {
        return ObjUtil.equal(WAITING.status, status);
    }

    public static boolean isApproved(Integer status) {
        return ObjUtil.equal(APPROVED.status, status);
    }

    public static boolean isRejected(Integer status) {
        return ObjUtil.equal(REJECTED.status, status);
    }

}
