package cn.iocoder.yudao.module.ai.controller.admin.mcp;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.mcp.vo.AiMcpConnectRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.mcp.vo.AiMcpPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.mcp.vo.AiMcpRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.mcp.vo.AiMcpSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.mcp.vo.AiMcpTestReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.mcp.AiMcpDO;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.mcp.AiMcpService;
import cn.iocoder.yudao.module.ai.util.AiMcpUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.groups.Default;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI MCP")
@RestController
@RequestMapping("/ai/mcp")
@Validated
public class AiMcpController {

    @Resource
    private AiMcpService mcpService;
    @Resource
    private AiAgentService agentService;

    // ========== 我的 MCP ==========

    @GetMapping("/my-page")
    @Operation(summary = "获得【我的】MCP 分页", description = "不返回请求头、完整配置，地址去除用户信息、查询参数；需要时通过 get-my 回显；"
            + "引用的 Agent 只包含当前用户可见的")
    public CommonResult<PageResult<AiMcpRespVO>> getMcpMyPage(@Validated AiMcpPageReqVO pageReqVO) {
        Long userId = getLoginUserId();
        return success(buildMcpPage(mcpService.getMcpPage(pageReqVO.setUserId(userId)), userId));
    }

    @PostMapping("/create-my")
    @Operation(summary = "创建【我的】MCP", description = "STDIO 需要额外拥有 ai:mcp:stdio 权限，服务端校验；"
            + "至少勾选一个允许的工具，服务端按当前连接配置实时校验，并同时保存工具快照")
    @PreAuthorize("@ss.hasPermission('ai:mcp:create')")
    public CommonResult<Long> createMcpMy(@Validated({Default.class, AiMcpSaveReqVO.CreateGroup.class})
                                          @RequestBody AiMcpSaveReqVO createReqVO) {
        return success(mcpService.createMcpMy(createReqVO, getLoginUserId()));
    }

    @PutMapping("/update-my")
    @Operation(summary = "更新【我的】MCP", description = "只传编号与允许的工具时，只更新允许的工具（须来自工具快照）；"
            + "完整编辑时，连接配置变化且未勾选工具会清空工具快照与允许的工具；勾选了工具则按当前连接配置实时校验并刷新工具快照。"
            + "允许的工具为 null 表示不变，空列表表示清空")
    @PreAuthorize("@ss.hasPermission('ai:mcp:update')")
    public CommonResult<Boolean> updateMcpMy(@Valid @RequestBody AiMcpSaveReqVO updateReqVO) {
        mcpService.updateMcpMy(updateReqVO, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete-my")
    @Operation(summary = "删除【我的】MCP", description = "被 Agent 使用时不能删除")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai:mcp:delete')")
    public CommonResult<Boolean> deleteMcpMy(@RequestParam("id") Long id) {
        mcpService.deleteMcpMy(id, getLoginUserId());
        return success(true);
    }

    @GetMapping("/get-my")
    @Operation(summary = "获得【我的】MCP", description = "只有所有者能回显请求头、完整配置")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    public CommonResult<AiMcpRespVO> getMcpMy(@RequestParam("id") Long id) {
        AiMcpDO mcp = mcpService.getMcp(id);
        if (mcp == null || !getLoginUserId().equals(mcp.getUserId())) {
            return success(null);
        }
        return success(BeanUtils.toBean(mcp, AiMcpRespVO.class));
    }

    @PostMapping("/test-connect")
    @Operation(summary = "按表单连接配置测试 MCP 连通", description = "initialize + tools/list，用于新增、编辑弹窗；只使用提交的连接配置，"
            + "不读取已保存的 MCP；只返回连通性与工具，不保存配置、不刷新工具快照。需要 ai:mcp:update")
    @PreAuthorize("@ss.hasPermission('ai:mcp:update')")
    public CommonResult<AiMcpConnectRespVO> testMcpConnect(@Valid @RequestBody AiMcpTestReqVO reqVO) {
        return success(mcpService.testMcpConnect(reqVO));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得可用 MCP 精简列表", description = "当前用户可绑定的 MCP：启用，且已公开或属于自己；工具只包含允许的工具")
    public CommonResult<List<AiMcpRespVO>> getSimpleMcpList() {
        List<AiMcpDO> list = mcpService.getUsableMcpList(getLoginUserId());
        return success(convertList(list, mcp -> new AiMcpRespVO().setId(mcp.getId()).setName(mcp.getName())
                .setDescription(mcp.getDescription()).setTransport(mcp.getTransport())
                .setPublicStatus(mcp.getPublicStatus()).setUserId(mcp.getUserId())
                .setToolSchemas(filterList(mcp.getToolSchemas(),
                        tool -> CollUtil.contains(mcp.getAllowedTools(), tool.getName())))));
    }

    // ========== MCP 市场 ==========

    @GetMapping("/market-page")
    @Operation(summary = "获得 MCP 市场分页", description = "只包含已公开且启用的 MCP；只返回摘要，不返回地址、请求头、环境变量等连接配置")
    public CommonResult<PageResult<AiMcpRespVO>> getMcpMarketPage(@Validated AiMcpPageReqVO pageReqVO) {
        PageResult<AiMcpDO> pageResult = mcpService.getMcpPage(pageReqVO.setUserId(null).setPublicStatus(true)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));
        // 白名单字段：名称、描述、传输方式、工具（只包含允许的工具）
        return success(new PageResult<>(convertList(pageResult.getList(), mcp -> new AiMcpRespVO()
                .setId(mcp.getId()).setName(mcp.getName()).setDescription(mcp.getDescription())
                .setTransport(mcp.getTransport()).setCreateTime(mcp.getCreateTime())
                .setToolSchemas(filterList(mcp.getToolSchemas(),
                        tool -> CollUtil.contains(mcp.getAllowedTools(), tool.getName())))), pageResult.getTotal()));
    }

    // ========== MCP 管理（控制台）：只保留查询与公开、不公开 ==========

    @PutMapping("/update-public-status")
    @Operation(summary = "公开、不公开 MCP 到市场", description = "公开条件：启用，且所有者已勾选允许的工具")
    @Parameter(name = "id", description = "编号", required = true)
    @Parameter(name = "publicStatus", description = "是否公开", required = true)
    @PreAuthorize("@ss.hasPermission('ai:mcp:public')")
    public CommonResult<Boolean> updateMcpPublicStatus(@RequestParam("id") Long id,
                                                       @RequestParam("publicStatus") Boolean publicStatus) {
        mcpService.updateMcpPublicStatus(id, publicStatus);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得 MCP", description = "控制台查询：不返回请求头、环境变量等连接配置，地址去除查询参数")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:mcp:query')")
    public CommonResult<AiMcpRespVO> getMcp(@RequestParam("id") Long id) {
        AiMcpDO mcp = mcpService.getMcp(id);
        if (mcp == null) {
            return success(null);
        }
        return success(removeConnectionConfig(BeanUtils.toBean(mcp, AiMcpRespVO.class)));
    }

    @GetMapping("/page")
    @Operation(summary = "获得 MCP 分页", description = "控制台查询：不返回请求头、环境变量等连接配置，地址去除查询参数")
    @PreAuthorize("@ss.hasPermission('ai:mcp:query')")
    public CommonResult<PageResult<AiMcpRespVO>> getMcpPage(@Validated AiMcpPageReqVO pageReqVO) {
        return success(buildMcpPage(mcpService.getMcpPage(pageReqVO), null));
    }

    // ========== 拼接 VO ==========

    /**
     * 拼接分页：引用的 Agent；列表一律不返回请求头与完整配置（含环境变量），地址去除用户信息、查询参数
     *
     * @param userId 查看者编号：非空时引用的 Agent 只保留对其可见的；为空表示控制台，返回全部
     */
    private PageResult<AiMcpRespVO> buildMcpPage(PageResult<AiMcpDO> pageResult, Long userId) {
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }
        List<Long> ids = convertList(pageResult.getList(), AiMcpDO::getId);
        List<AiAgentDO> agents = filterList(agentService.getAgentListByMcpIds(ids),
                agent -> userId == null || agentService.isAgentVisible(agent, userId));
        return new PageResult<>(BeanUtils.toBean(pageResult.getList(), AiMcpRespVO.class, mcp ->
                removeConnectionConfig(mcp)
                        .setAgentNames(convertList(agents, AiAgentDO::getName, agent -> CollUtil.contains(agent.getMcpIds(), mcp.getId())))),
                pageResult.getTotal());
    }

    /**
     * 去除连接配置：不返回请求头、完整配置（含环境变量），地址去除用户信息、查询参数；用于控制台与列表
     */
    private static AiMcpRespVO removeConnectionConfig(AiMcpRespVO mcp) {
        return mcp.setHeaders(null).setConfig(null).setUrl(AiMcpUtils.maskUrl(mcp.getUrl()));
    }

}
