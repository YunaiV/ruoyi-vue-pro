/**
 * 沙箱的命令执行层：在本机或容器内执行 Shell 命令
 *
 * 1. 本包：执行契约 {@link cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecBackend}、
 *    {@link cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecHandle}，以及执行参数、执行结果。
 *    与 Spring AI 模块所用 spring-ai-agent-utils 的 org.springaicommunity.agent.common.exec 包一一对应，访问器与语义保持一致
 * 2. local 包：在本机以子进程执行
 * 3. docker 包：经 docker exec 在已有容器内执行，容器由调用方管理
 * 4. 经 SSH 的远程执行需要沙箱配置与工作目录同步，由 service.sandbox.runner 包的 AiSandboxSshExecBackend 实现，不放在本包
 */
// TODO @AI：remote 搞了么？
package cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox;
