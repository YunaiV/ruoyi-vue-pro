package cn.iocoder.yudao.module.ai.service.mcp;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai.controller.admin.mcp.vo.AiMcpConnectRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.mcp.vo.AiMcpPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.mcp.vo.AiMcpSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.mcp.vo.AiMcpTestReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.mcp.AiMcpDO;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * AI MCP 服务 Service 接口
 *
 * @author 芋道源码
 */
public interface AiMcpService {

    /**
     * 查询 MCP
     *
     * @param id 编号
     * @return MCP
     */
    AiMcpDO getMcp(Long id);

    /**
     * 查询 MCP 分页
     *
     * @param pageReqVO 分页查询
     * @return MCP 分页
     */
    PageResult<AiMcpDO> getMcpPage(AiMcpPageReqVO pageReqVO);

    /**
     * 按编号查询 MCP 列表
     *
     * @param ids 编号集合
     * @return MCP 列表
     */
    List<AiMcpDO> getMcpList(Collection<Long> ids);

    /**
     * 获得 MCP Map
     *
     * @param ids 编号集合
     * @return MCP Map，key 为编号
     */
    default Map<Long, AiMcpDO> getMcpMap(Collection<Long> ids) {
        return convertMap(getMcpList(ids), AiMcpDO::getId);
    }

    /**
     * 按表单的连接配置测试 MCP 连通性：用于新增、编辑弹窗，只使用提交的配置临时连接，不读取已保存的 MCP，
     * 不写库、不刷新工具快照与失败冷却
     *
     * @param reqVO 连接配置
     * @return 测试结果
     */
    AiMcpConnectRespVO testMcpConnect(@Valid AiMcpTestReqVO reqVO);

    // ========== 我的、市场 ==========

    /**
     * 新增【我的】MCP
     *
     * 至少勾选一个允许的工具（{@link AiMcpSaveReqVO.CreateGroup} 校验）：按当前连接配置实时测试，工具须都在服务端返回的工具中，同时保存工具快照与允许的工具
     *
     * @param createReqVO 创建信息
     * @param userId      用户编号
     * @return 编号
     */
    Long createMcpMy(@Valid AiMcpSaveReqVO createReqVO, Long userId);

    /**
     * 更新【我的】MCP
     *
     * 1. 只提交编号与允许的工具时（{@link AiMcpSaveReqVO#isAllowedToolsOnly()}），只更新允许的工具，不改连接配置
     * 2. 完整编辑：连接配置变化且未勾选工具时，清空工具快照与允许的工具；
     *    连接配置变化后勾选了工具，或勾选了已保存快照外的工具时，按当前连接配置实时校验，并刷新工具快照
     *
     * 允许的工具：null 表示保持不变，空列表表示清空；必须来自工具快照（测试连接成功后写入）或服务端实时返回的工具
     *
     * @param updateReqVO 更新信息
     * @param userId      用户编号
     */
    void updateMcpMy(@Valid AiMcpSaveReqVO updateReqVO, Long userId);

    /**
     * 删除【我的】MCP
     *
     * @param id     编号
     * @param userId 用户编号
     */
    void deleteMcpMy(Long id, Long userId);

    /**
     * 更新 MCP 的公开状态（上架、下架市场），仅管理后台
     *
     * 上架条件：MCP 已启用，且所有者已勾选允许的工具
     *
     * @param id           编号
     * @param publicStatus 是否公开
     */
    void updateMcpPublicStatus(Long id, Boolean publicStatus);

    /**
     * 查询指定用户可用的 MCP 列表：启用，且已公开或属于该用户
     *
     * @param userId 用户编号；为空表示管理后台
     * @return MCP 列表
     */
    List<AiMcpDO> getUsableMcpList(Long userId);

    /**
     * 校验 MCP 均可被指定用户的 Agent 绑定
     *
     * @param ids    编号集合
     * @param userId Agent 创建用户编号
     */
    void validateMcpListUsable(Collection<Long> ids, Long userId);

    /**
     * 校验 MCP 均已公开且启用，可被公开 Agent 绑定
     *
     * @param ids 编号集合
     */
    void validateMcpListPublic(Collection<Long> ids);

    /**
     * 查询 Agent 当前可用的 MCP：Agent 绑定、启用、且本人所有或已公开（按会话用户复查）
     *
     * @param agent  Agent
     * @param userId 会话用户编号
     * @return MCP 列表
     */
    List<AiMcpDO> getUsableMcpList(AiAgentDO agent, Long userId);

    /**
     * 调用工具前复查：Agent 仍绑定该 MCP、MCP 仍启用且对会话用户可见（本人或公开且启用）、工具仍在允许清单内
     *
     * @param agent    会话使用的 Agent（以其编号重新读取最新绑定）
     * @param userId   会话用户编号
     * @param mcpId    MCP 编号
     * @param toolName MCP 服务侧的原始工具名
     * @return 最新的 MCP
     * @throws cn.iocoder.yudao.framework.common.exception.ServiceException 不满足条件时
     */
    AiMcpDO validateToolCallable(AiAgentDO agent, Long userId, Long mcpId, String toolName);

    // ========== 运行时 ==========

    /**
     * 查询 MCP 服务暴露的工具列表（带缓存，配置变化自动重建）
     *
     * 直接返回 SDK 的工具定义（含名称、描述、入参 JSON Schema），供 Agent 运行时桥接 ToolCallback 使用
     *
     * @param mcp MCP
     * @return 工具列表；列举失败时返回空列表
     */
    List<McpSchema.Tool> getMcpToolList(AiMcpDO mcp);

    /**
     * 调用 MCP 工具（阻塞），返回文本结果：去掉回显的凭证，并按上限截断
     *
     * @param mcp       MCP
     * @param toolName  工具名称（MCP 服务侧的原始名称）
     * @param arguments 工具参数
     * @return 文本结果
     */
    String callMcpTool(AiMcpDO mcp, String toolName, Map<String, Object> arguments);

    /**
     * 调用 MCP 工具（阻塞），返回文本结果；工具返回错误结果（isError）时抛出业务异常
     *
     * 与 {@link #callMcpTool} 的区别：那边把错误结果的文本原样返回，交给模型处理；这里用于没有模型兜底的场景（工作流节点）
     *
     * @param mcp       MCP
     * @param toolName  工具名称（MCP 服务侧的原始名称）
     * @param arguments 工具参数
     * @return 文本结果
     */
    String callMcpToolOrThrow(AiMcpDO mcp, String toolName, Map<String, Object> arguments);

    /**
     * 生成脱敏后的失败描述：去掉请求头、环境变量等秘密值，地址里的用户信息、查询参数，Authorization / token 等键值
     *
     * 返回给前端、写入日志、交给模型的错误信息，都应使用该方法的结果，而不是 {@link Throwable#getMessage()}
     *
     * @param mcp MCP
     * @param e   异常
     * @return 脱敏后的描述（含异常类型名）
     */
    String describeMcpFailure(AiMcpDO mcp, Throwable e);

}
