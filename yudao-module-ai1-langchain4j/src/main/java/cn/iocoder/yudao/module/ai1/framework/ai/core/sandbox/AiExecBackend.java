package cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox;

/**
 * 命令执行后端：在本机或容器内执行 Shell 命令
 *
 * @author 芋道源码
 */
public interface AiExecBackend {

    /**
     * 同步执行命令，等待结束或超时
     *
     * @param spec 执行参数
     * @return 执行结果
     */
    AiExecResult run(AiExecSpec spec);

    /**
     * 后台启动命令，立即返回句柄
     *
     * @param spec 执行参数
     * @return 后台命令句柄
     */
    AiExecHandle start(AiExecSpec spec);

}
