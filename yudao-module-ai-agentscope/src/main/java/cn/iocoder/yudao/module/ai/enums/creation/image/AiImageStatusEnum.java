package cn.iocoder.yudao.module.ai.enums.creation.image;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 绘画状态的枚举
 *
 * @author fansili
 */
@AllArgsConstructor
@Getter
public enum AiImageStatusEnum implements ArrayValuable<Integer> {

    IN_PROGRESS(10, "进行中"),
    SUCCESS(20, "已完成"),
    FAIL(30, "已失败");

    /**
     * 状态
     */
    private final Integer status;
    /**
     * 状态名
     */
    private final String name;

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiImageStatusEnum::getStatus).toArray(Integer[]::new);

    public static AiImageStatusEnum valueOfStatus(Integer status) {
        for (AiImageStatusEnum statusEnum : AiImageStatusEnum.values()) {
            if (statusEnum.getStatus().equals(status)) {
                return statusEnum;
            }
        }
        throw new IllegalArgumentException("未知会话状态： " + status);
    }

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
