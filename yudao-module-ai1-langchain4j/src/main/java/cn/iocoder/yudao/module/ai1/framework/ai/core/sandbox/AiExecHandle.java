package cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox;

/**
 * 后台命令句柄：查询状态、读取新输出、结束命令
 *
 * @author 芋道源码
 */
// TODO @AI：为什么 spring ai 没有噢？需要对齐么？
public interface AiExecHandle {

    /**
     * 获得句柄编号
     *
     * @return 句柄编号
     */
    String id();

    /**
     * 命令是否仍在运行
     *
     * @return 是否运行中
     */
    boolean isAlive();

    /**
     * 读取上次读取之后的新输出
     *
     * @param filterRegex 行过滤正则，为空时不过滤
     * @return 新输出
     */
    String newOutput(String filterRegex);

    /**
     * 获得退出码；仍在运行时返回 -1
     *
     * @return 退出码
     */
    int exitCode();

    /**
     * 结束命令
     */
    void kill();

}
