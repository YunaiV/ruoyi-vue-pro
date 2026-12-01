package cn.iocoder.yudao.module.ai1.enums.sandbox;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 沙箱执行后端的枚举
 *
 * 首版只接入 Docker；Runner 未接入，保存与运行时都拒绝
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiSandboxBackendTypeEnum implements ArrayValuable<Integer> {

    RUNNER(1, "Runner", false), // 在宿主上直接执行，不建容器；未接入
    DOCKER(2, "Docker", true); // Linux 容器

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiSandboxBackendTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 类型
     */
    private final Integer type;
    /**
     * 名称
     */
    private final String name;
    /**
     * 是否已接入
     */
    private final boolean supported;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static AiSandboxBackendTypeEnum valueOf(Integer type) {
        return ArrayUtil.firstMatch(item -> item.getType().equals(type), values());
    }

    public static boolean isDocker(Integer type) {
        return ObjUtil.equal(DOCKER.type, type);
    }

    public static boolean isSupported(Integer type) {
        AiSandboxBackendTypeEnum backendType = valueOf(type);
        return backendType != null && backendType.isSupported();
    }

}
