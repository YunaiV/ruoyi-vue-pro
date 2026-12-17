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
 * 1. 本机 Runner：在应用所在的宿主机（Linux、Windows）上直接执行，不建容器、不做隔离；只供受信部署
 * 2. 远程 Runner：经 SSH 在远程 Linux 或 Windows 主机的临时目录执行命令（自动判断系统），工作文件与技能经 SFTP 同步，持久工作目录仍在本机；
 *    按保存的主机指纹校验远程主机，远程不可用时直接失败，不回退本机
 * 3. Docker：命令与文件操作都在 Linux 容器内执行，容器以非 root 运行
 *
 * 本机、远程 Runner 都需要部署配置 yudao.ai1.sandbox.runner-enabled 显式开启，默认关闭
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiSandboxBackendTypeEnum implements ArrayValuable<Integer> {

    RUNNER_LOCAL(1, "本机 Runner"), // 宿主机直接执行，不建容器
    RUNNER_REMOTE(2, "远程 Runner"), // 远程 Linux、Windows 主机经 SSH 执行
    DOCKER(10, "Docker"); // Linux 容器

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

    public static boolean isRunnerLocal(Integer type) {
        return ObjUtil.equal(RUNNER_LOCAL.type, type);
    }

    public static boolean isRunnerRemote(Integer type) {
        return ObjUtil.equal(RUNNER_REMOTE.type, type);
    }

    /**
     * 是否 Runner（本机、远程）：共用部署开关 yudao.ai1.sandbox.runner-enabled，没有容器
     */
    public static boolean isRunner(Integer type) {
        return isRunnerLocal(type) || isRunnerRemote(type);
    }

}
