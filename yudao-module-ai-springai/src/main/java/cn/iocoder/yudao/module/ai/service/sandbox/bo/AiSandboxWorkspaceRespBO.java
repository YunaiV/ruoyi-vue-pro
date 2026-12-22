package cn.iocoder.yudao.module.ai.service.sandbox.bo;

import lombok.Data;

import java.nio.file.Path;

/**
 * AI 沙箱里一个会话的工作目录：供会话的「工作空间」读写文件
 *
 * @author 芋道源码
 */
@Data
public class AiSandboxWorkspaceRespBO {

    /**
     * 宿主侧的会话目录
     */
    private Path sessionWorkspacePath;
    /**
     * 工具看到的会话工作目录：Docker 为容器内路径，Runner 为宿主机路径
     */
    private String workingDirectory;
    /**
     * 执行后端
     *
     * 枚举 {@link cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxBackendTypeEnum}
     */
    private Integer backendType;

}
