package cn.iocoder.yudao.module.ai1.service.sandbox.docker;

import lombok.Getter;

/**
 * AI 沙箱 Docker 操作失败
 *
 * @author 芋道源码
 */
@Getter
public class AiSandboxDockerException extends RuntimeException {

    /**
     * 是否已确认失败且没有残留容器：为 false 表示结果不明（超时、docker 不可用），不能据此改为「已回收」
     */
    private final boolean definite;

    public AiSandboxDockerException(String message, boolean definite) {
        super(message);
        this.definite = definite;
    }

}
