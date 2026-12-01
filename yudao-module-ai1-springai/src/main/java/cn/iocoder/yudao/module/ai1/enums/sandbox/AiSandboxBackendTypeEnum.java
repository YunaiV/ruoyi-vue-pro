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
 * 1. Docker：命令与文件操作都在 Linux 容器内执行，容器以非 root 运行
 * 2. Runner：在应用所在的宿主机（Linux、Windows）上直接执行，不建容器、不做隔离；只供受信部署，
 *    需要部署配置 yudao.ai1.sandbox.runner-enabled 显式开启，默认关闭
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiSandboxBackendTypeEnum implements ArrayValuable<Integer> {

    RUNNER(1, "Runner"), // 宿主机直接执行，不建容器
    DOCKER(2, "Docker"); // Linux 容器

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiSandboxBackendTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 类型
     */
    private final Integer type;
    /**
     * 名称
     */
    private final String name;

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

    public static boolean isRunner(Integer type) {
        return ObjUtil.equal(RUNNER.type, type);
    }

    public static boolean isSupported(Integer type) {
        return valueOf(type) != null;
    }

}
