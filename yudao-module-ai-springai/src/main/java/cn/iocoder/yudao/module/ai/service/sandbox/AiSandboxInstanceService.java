package cn.iocoder.yudao.module.ai.service.sandbox;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai.controller.admin.sandbox.vo.instance.AiSandboxInstancePageReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxInstanceDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.service.sandbox.bo.AiSandboxRuntimeBO;
import cn.iocoder.yudao.module.ai.service.sandbox.bo.AiSandboxWorkspaceRespBO;

import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * AI 沙箱实例 Service 接口：按配置的复用开关为会话分配实例（独立：一会话一实例；共享：同一用户、同一 Agent 的会话复用实例，
 * 各用实例目录下的会话子目录），管理容器的初始化、使用、本轮执行收尾与回收，以及会话删除后的目录清理
 *
 * @author 芋道源码
 */
public interface AiSandboxInstanceService {

    /**
     * 执行前确保沙箱就绪：Agent 绑定沙箱配置时，在模型执行前确保本会话使用的容器可用
     *
     * 1. Agent 未绑定沙箱配置时不分配，返回 null，沿用原路径
     * 2. 首次执行时分配实例并写回会话的沙箱配置编号、实例编号；之后沿用同一实例，不随复用开关迁移
     *    - 配置开启复用：先从同一用户、同一 Agent、同一配置的会话所关联的共享实例中复用，找不到再创建共享实例
     *    - 配置关闭复用：创建独立实例
     * 3. 实例已回收时，在原实例上重建容器，挂回原目录
     * 4. 共享实例：在实例目录下准备本会话的子目录，作为工具的工作目录
     * 5. Runner（宿主机执行）：没有容器，实例保持「使用中」，工具直接使用宿主机上的会话目录
     * 6. 技能快照：按会话用户同步本轮可用的技能；同步失败时移除旧快照、本轮不提供技能，旧快照也无法移除时本轮不可用
     *
     * 调用方需保证同一会话的执行串行（沿用会话现有的执行链路），且在会话的租户上下文中调用
     *
     * @param session 会话（未删除）
     * @param agent   Agent
     * @return 本次执行的运行信息；Agent 未绑定沙箱配置时为 null
     * @throws cn.iocoder.yudao.framework.common.exception.ServiceException 错误码为 SANDBOX_UNAVAILABLE：
     *         沙箱本次不可用（无权、停用、Runner 未开启、工作区不可用、容器启动失败、技能快照无法移除等），执行入口捕获后不挂沙箱工具，并把原因告知模型
     */
    AiSandboxRuntimeBO ensureSandboxInitialized(AiSessionDO session, AiAgentDO agent);

    /**
     * 本轮执行收尾：结束本轮执行在容器里启动的进程，并刷新最后活跃时间（闲置回收从这里计时）；
     * 不回收容器、不删除目录，状态保持「使用中」，容器与文件留给下一次执行（含提问后用户回答的续接）
     *
     * 1. 独立实例：结束本次执行在容器里启动的全部进程
     * 2. 共享实例：只结束本次执行经工具启动的后台命令，不影响其它会话的进程
     *
     * @param runtime 运行信息，为空时不处理
     */
    void finishSandboxExecution(AiSandboxRuntimeBO runtime);

    /**
     * 一次沙箱工具调用完成后（含失败）刷新最后活跃时间：按实例与容器编号更新，容器已被回收或更换时不更新
     *
     * 只让闲置从最近一次工具调用算起；执行期间（含长命令）防止回收靠回收 Job 跳过仍在执行的会话，不依赖这里的刷新
     *
     * @param runtime 运行信息
     */
    void updateSandboxActiveTime(AiSandboxRuntimeBO runtime);

    /**
     * 查询会话的工作目录，供会话的「工作空间」读写文件；只校验目录，不启动容器
     *
     * 1. 会话还没有使用过沙箱（没有关联实例）、或共享实例里本会话的子目录还没有创建：
     *    create 为 false 时返回 null；为 true 时按 Agent 的沙箱配置分配实例（同 {@link #ensureSandboxInitialized}）、补建子目录
     * 2. 已关联实例：校验实例目录仍然可用
     *
     * create 为 true 时调用方需保证同一会话串行，且在会话的租户上下文中调用
     *
     * @param session 会话
     * @param agent   Agent；只在需要分配实例时使用，可为空
     * @param create  没有工作目录时是否创建
     * @return 工作目录；没有且不创建时返回 null
     * @throws cn.iocoder.yudao.framework.common.exception.ServiceException
     *         工作目录不可用（Agent 没有开启沙箱、无权、目录已清理或当前节点访问不到等）
     */
    AiSandboxWorkspaceRespBO getSessionWorkspace(AiSessionDO session, AiAgentDO agent, boolean create);

    /**
     * 把工作目录里新建的目录、文件交给容器用户，沙箱里的命令才能改写；JVM 不是以 root 运行时容器用户与 JVM 相同，不需要处理。
     * 失败时只记录日志
     *
     * @param path 宿主侧的目录或文件
     */
    void grantSandboxWorkspacePath(Path path);

    /**
     * 查询沙箱实例分页
     *
     * @param pageReqVO 分页查询
     * @return 沙箱实例分页
     */
    PageResult<AiSandboxInstanceDO> getSandboxInstancePage(AiSandboxInstancePageReqVO pageReqVO);

    /**
     * 查询指定配置下未回收（初始化、使用中）的实例列表
     *
     * @param sandboxConfigIds 沙箱配置编号集合
     * @return 实例列表
     */
    List<AiSandboxInstanceDO> getUnrecycledSandboxInstanceList(Collection<Long> sandboxConfigIds);

    /**
     * 查询实例关联的未删除会话：沙箱实例列表展示使用；共享实例可能关联多个会话
     *
     * @param instanceIds 实例编号集合
     * @return 实例编号 → 会话列表
     */
    Map<Long, List<AiSessionDO>> getSessionListMapByInstanceIds(Collection<Long> instanceIds);

    /**
     * 回收闲置的容器：按各配置的闲置回收时间筛选「使用中」的候选，确认引用实例的全部会话都没有执行、
     * 且候选读出后没有新的执行开始使用，才删除容器；无法确认时跳过。只回收容器，不删除会话、消息与目录
     *
     * 配置已停用、已删除时，执行结束的实例在宽限时间后回收
     *
     * @return 回收的容器数量
     */
    int recycleIdleSandboxInstanceList();

    /**
     * 清理已删除会话的目录：会话逻辑删除且执行已停止后，共享实例只删除本会话的子目录；实例不再被其它会话引用时，
     * 回收容器、删除实例目录并清空目录路径；最后清空会话的实例关联。目录访问不到或删除失败时保留，下次重试
     *
     * @return 清理完成的会话数量
     */
    int cleanDeletedSessionSandboxWorkspaceList();

}
