package cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.docker;

import cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecHandle;

/**
 * 容器内后台命令的句柄：输出、状态取自 docker 客户端进程，结束时先结束容器内的命令
 *
 * @author 芋道源码
 */
class AiDockerExecHandle implements AiExecHandle {

    /**
     * docker 客户端进程的句柄
     */
    private final AiExecHandle delegate;
    /**
     * 创建本句柄的执行后端，用于结束容器内的命令
     */
    private final AiDockerExecBackend backend;
    /**
     * 本次执行的进程标记编号
     */
    private final String execId;

    AiDockerExecHandle(AiExecHandle delegate, AiDockerExecBackend backend, String execId) {
        this.delegate = delegate;
        this.backend = backend;
        this.execId = execId;
    }

    @Override
    public String id() {
        return delegate.id();
    }

    @Override
    public boolean isAlive() {
        return delegate.isAlive();
    }

    @Override
    public String newOutput(String filterRegex) {
        return delegate.newOutput(filterRegex);
    }

    @Override
    public int exitCode() {
        return delegate.exitCode();
    }

    @Override
    public void kill() {
        backend.killInContainer(execId);
        delegate.kill();
    }

}
