package cn.iocoder.yudao.module.ai1.tool.sandbox;

import cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecBackend;
import cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecHandle;
import cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecResult;
import cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecSpec;

import java.util.List;

/**
 * 记录后台命令的执行后端：包装容器的执行后端，把本次执行经 Bash 后台启动的命令句柄登记到运行信息，
 * 供共享实例在执行结束时只结束本次执行的命令（按命令记录的容器内 PID），不影响同一容器内其它会话的进程
 *
 * 前台命令由 Bash 工具在超时或返回前自行结束，无需登记
 *
 * @author 芋道源码
 */
public class AiSandboxTrackingExecBackend implements AiExecBackend {

    private final AiExecBackend delegate;
    private final List<AiExecHandle> handles;

    public AiSandboxTrackingExecBackend(AiExecBackend delegate, List<AiExecHandle> handles) {
        this.delegate = delegate;
        this.handles = handles;
    }

    @Override
    public AiExecResult run(AiExecSpec spec) {
        return delegate.run(spec);
    }

    @Override
    public AiExecHandle start(AiExecSpec spec) {
        AiExecHandle handle = delegate.start(spec);
        handles.add(handle);
        return handle;
    }

}
