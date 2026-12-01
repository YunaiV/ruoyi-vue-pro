package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.module.ai1.service.sandbox.docker.AiSandboxDockerClient;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * AI 沙箱工作区目录的工具类
 *
 * 实例目录（挂载到容器的 /workspace）按是否共享分两种形态，实例表不另存共享标识：
 * 1. 独立实例：「根目录/租户编号/实例编号」，只属于一个会话，会话直接使用 /workspace
 * 2. 共享实例：「根目录/租户编号/shared/实例编号」，同一用户在同一 Agent 下的多个会话共用，
 *    每个会话使用其下的「会话编号」子目录（容器内 /workspace/会话编号）
 *
 * 复用查找只接受共享形态的实例：关闭复用时创建的独立实例，之后开启复用也不会被其它会话共用
 *
 * 技能目录「根目录/租户编号/skills/实例编号」与实例目录分开（Docker 只读挂载到 /skills），其下每个会话一个子目录，
 * 存放本会话当前的技能快照；不放在实例目录里，容器无法改写
 *
 * @author 芋道源码
 */
public class AiSandboxWorkspaceUtils {

    /**
     * 共享实例的上级目录名
     */
    public static final String SHARED_DIRECTORY = "shared";
    /**
     * 技能目录的上级目录名
     */
    public static final String SKILLS_DIRECTORY = "skills";

    /**
     * 构建实例目录
     *
     * @param root       工作目录根
     * @param tenantId   租户编号；关闭多租户时为空
     * @param instanceId 实例编号
     * @param shared     是否共享实例
     * @return 实例目录
     */
    public static Path buildInstanceDirectory(Path root, Long tenantId, Long instanceId, boolean shared) {
        Path tenantDirectory = root.resolve(String.valueOf(ObjUtil.defaultIfNull(tenantId, 0L)));
        return shared ? tenantDirectory.resolve(SHARED_DIRECTORY).resolve(String.valueOf(instanceId))
                : tenantDirectory.resolve(String.valueOf(instanceId));
    }

    /**
     * 判断实例目录是否为共享形态
     */
    public static boolean isShared(String workspacePath) {
        if (workspacePath == null) {
            return false;
        }
        Path parent = Paths.get(workspacePath).getParent();
        return parent != null && parent.getFileName() != null && SHARED_DIRECTORY.equals(parent.getFileName().toString());
    }

    /**
     * 由实例目录推出工作目录根：当前节点访问不到工作目录根时，不创建、不删除目录
     */
    public static Path getRoot(Path instanceDirectory, boolean shared) {
        Path tenantDirectory = shared ? instanceDirectory.getParent().getParent() : instanceDirectory.getParent();
        return tenantDirectory.getParent();
    }

    /**
     * 由实例目录推出实例的技能目录（宿主侧）：「根目录/租户编号/skills/实例编号」
     */
    public static Path getSkillsDirectory(Path instanceDirectory, boolean shared) {
        Path tenantDirectory = shared ? instanceDirectory.getParent().getParent() : instanceDirectory.getParent();
        return tenantDirectory.resolve(SKILLS_DIRECTORY).resolve(instanceDirectory.getFileName().toString());
    }

    /**
     * 获得会话目录（宿主侧）：独立实例即实例目录；共享实例为实例目录下的会话子目录
     */
    public static Path getSessionDirectory(Path instanceDirectory, boolean shared, Long sessionId) {
        return shared ? instanceDirectory.resolve(String.valueOf(sessionId)) : instanceDirectory;
    }

    /**
     * 获得会话在容器内的工作目录
     */
    public static String getContainerWorkingDirectory(boolean shared, Long sessionId) {
        return shared ? AiSandboxDockerClient.CONTAINER_WORKSPACE + "/" + sessionId : AiSandboxDockerClient.CONTAINER_WORKSPACE;
    }

}
