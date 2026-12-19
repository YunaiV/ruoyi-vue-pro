package cn.iocoder.yudao.module.ai1.controller.admin.mcp;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.mcp.vo.AiMcpConnectRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.mcp.vo.AiMcpPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.mcp.vo.AiMcpRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.mcp.vo.AiMcpSaveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.mcp.vo.AiMcpTestReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.mcp.AiMcpDO;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.mcp.AiMcpService;
import cn.iocoder.yudao.module.ai1.util.AiMcpUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import javax.annotation.Resource;
import javax.validation.Valid;
import javax.validation.groups.Default;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI MCP")
@RestController
@RequestMapping("/ai1/mcp")
@Validated
public class AiMcpController {

    @Resource
    private AiMcpService mcpService;
    @Resource
    private AiAgentService agentService;

    // ========== 我的 MCP ==========

    @GetMapping("/my-page")
<<<<<<< HEAD
    @Operation(summary = "获得【我的】MCP 分页", description = "不返回请求头、完整配置，地址去除用户信息、查询参数；需要时通过 get-my 回显")
    public CommonResult<PageResult<AiMcpRespVO>> getMcpMyPage(@Valid AiMcpPageReqVO pageReqVO) {
        return success(buildMcpPage(mcpService.getMcpPage(pageReqVO.setUserId(getLoginUserId()))));
=======
    @Operation(summary = "查询【我的】MCP 分页", description = "不返回请求头、完整配置，地址去除用户信息、查询参数；需要时通过 get-my 回显；"
            + "引用的 Agent 只包含当前用户可见的")
    public CommonResult<PageResult<AiMcpRespVO>> getMcpMyPage(@Validated AiMcpPageReqVO pageReqVO) {
        Long userId = getLoginUserId();
        return success(buildMcpPage(mcpService.getMcpPage(pageReqVO.setUserId(userId)), userId));
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
    }

    @PostMapping("/create-my")
    @Operation(summary = "新增【我的】MCP", description = "STDIO 需要额外拥有 ai1:mcp:stdio 权限，服务端校验；"
            + "至少勾选一个允许的工具，服务端按当前连接配置实时校验，并同时保存工具快照")
    @PreAuthorize("@ss.hasPermission('ai1:mcp:create')")
    public CommonResult<Long> createMcpMy(@Validated({Default.class, AiMcpSaveReqVO.CreateGroup.class})
                                          @RequestBody AiMcpSaveReqVO createReqVO) {
        return success(mcpService.createMcpMy(createReqVO, getLoginUserId()));
    }

    @PutMapping("/update-my")
    @Operation(summary = "更新【我的】MCP", description = "只传编号与允许的工具时，只更新允许的工具（须来自工具快照）；"
            + "完整编辑时，连接配置变化且未勾选工具会清空工具快照与允许的工具；勾选了工具则按当前连接配置实时校验并刷新工具快照。"
            + "允许的工具为 null 表示不变，空列表表示清空")
    @PreAuthorize("@ss.hasPermission('ai1:mcp:update')")
    public CommonResult<Boolean> updateMcpMy(@Valid @RequestBody AiMcpSaveReqVO updateReqVO) {
        mcpService.updateMcpMy(updateReqVO, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete-my")
    @Operation(summary = "删除【我的】MCP", description = "被 Agent 使用时不能删除")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai1:mcp:delete')")
    public CommonResult<Boolean> deleteMcpMy(@RequestParam("id") Long id) {
        mcpService.deleteMcpMy(id, getLoginUserId());
        return success(true);
    }

    @GetMapping("/get-my")
    @Operation(summary = "查询【我的】MCP", description = "只有所有者能回显请求头、完整配置")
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
            + "不读取已保存的 MCP；只返回连通性与工具，不保存配置、不刷新工具快照。需要 ai1:mcp:update")
    @PreAuthorize("@ss.hasPermission('ai1:mcp:update')")
    public CommonResult<AiMcpConnectRespVO> testMcpConnect(@Valid @RequestBody AiMcpTestReqVO reqVO) {
        return success(mcpService.testMcpConnect(reqVO));
    }

    @GetMapping("/simple-list")
<<<<<<< HEAD
    @Operation(summary = "获得可用 MCP 精简列表", description = "当前用户可绑定的 MCP：启用，且已公开或属于自己")
=======
    @Operation(summary = "查询可用 MCP 精简列表", description = "当前用户可绑定的 MCP：启用，且已公开或属于自己；工具只包含允许的工具")
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
    public CommonResult<List<AiMcpRespVO>> getMcpSimpleList() {
        List<AiMcpDO> list = mcpService.getUsableMcpList(getLoginUserId());
        return success(convertList(list, mcp -> new AiMcpRespVO().setId(mcp.getId()).setName(mcp.getName())
                .setDescription(mcp.getDescription()).setTransport(mcp.getTransport())
                .setPublicStatus(mcp.getPublicStatus()).setUserId(mcp.getUserId())));
    }

    // ========== MCP 市场 ==========

    @GetMapping("/market-page")
<<<<<<< HEAD
    @Operation(summary = "获得 MCP 市场分页", description = "只包含已公开且启用的 MCP；只返回摘要，不返回地址、请求头、环境变量等连接配置")
    public CommonResult<PageResult<AiMcpRespVO>> getMcpMarketPage(@Valid AiMcpPageReqVO pageReqVO) {
=======
    @Operation(summary = "查询 MCP 市场分页", description = "只包含已公开且启用的 MCP；只返回摘要，不返回地址、请求头、环境变量等连接配置")
    public CommonResult<PageResult<AiMcpRespVO>> getMcpMarketPage(@Validated AiMcpPageReqVO pageReqVO) {
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
        PageResult<AiMcpDO> pageResult = mcpService.getMcpPage(pageReqVO.setUserId(null).setPublicStatus(true)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));
        // 白名单字段：名称、描述、传输方式、工具（只包含允许的工具）
        return success(new PageResult<>(convertList(pageResult.getList(), mcp -> new AiMcpRespVO()
                .setId(mcp.getId()).setName(mcp.getName()).setDescription(mcp.getDescription())
                .setTransport(mcp.getTransport()).setCreateTime(mcp.getCreateTime())
                .setSnapshotTools(filterList(CollUtil.emptyIfNull(mcp.getSnapshotTools()),
                        tool -> CollUtil.contains(mcp.getAllowedTools(), tool.getName())))), pageResult.getTotal()));
    }

    // ========== MCP 管理（控制台）：只保留查询与公开、不公开 ==========

    @PutMapping("/update-public-status")
    @Operation(summary = "上架、下架 MCP 市场", description = "公开条件：启用，且所有者已勾选允许的工具")
    @Parameter(name = "id", description = "编号", required = true)
    @Parameter(name = "publicStatus", description = "是否公开", required = true)
    @PreAuthorize("@ss.hasPermission('ai1:mcp:public')")
    public CommonResult<Boolean> updateMcpPublicStatus(@RequestParam("id") Long id,
                                                       @RequestParam("publicStatus") Boolean publicStatus) {
        mcpService.updateMcpPublicStatus(id, publicStatus);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询 MCP", description = "控制台查询：不返回请求头、环境变量等连接配置，地址去除查询参数")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai1:mcp:query')")
    public CommonResult<AiMcpRespVO> getMcp(@RequestParam("id") Long id) {
        AiMcpDO mcp = mcpService.getMcp(id);
        if (mcp == null) {
            return success(null);
        }
        return success(BeanUtils.toBean(mcp, AiMcpRespVO.class).setHeaders(null).setConfig(null)
                .setUrl(AiMcpUtils.maskUrl(mcp.getUrl())));
    }

    @GetMapping("/page")
    @Operation(summary = "查询 MCP 分页", description = "控制台查询：不返回请求头、环境变量等连接配置，地址去除查询参数")
    @PreAuthorize("@ss.hasPermission('ai1:mcp:query')")
    public CommonResult<PageResult<AiMcpRespVO>> getMcpPage(@Valid AiMcpPageReqVO pageReqVO) {
        return success(buildMcpPage(mcpService.getMcpPage(pageReqVO)));
    }

    // ========== 拼接 VO ==========

    /**
     * 拼接分页：引用的 Agent；列表一律不返回请求头与完整配置（含环境变量），地址去除用户信息、查询参数
     */
    private PageResult<AiMcpRespVO> buildMcpPage(PageResult<AiMcpDO> pageResult) {
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }
        List<Long> ids = convertList(pageResult.getList(), AiMcpDO::getId);
        List<AiAgentDO> agents = agentService.getAgentListByMcpIds(ids);
        return new PageResult<>(BeanUtils.toBean(pageResult.getList(), AiMcpRespVO.class, mcp ->
                mcp.setHeaders(null).setConfig(null).setUrl(AiMcpUtils.maskUrl(mcp.getUrl()))
                        .setAgentNames(convertList(agents, AiAgentDO::getName, agent -> CollUtil.contains(agent.getMcpIds(), mcp.getId())))),
                pageResult.getTotal());
    }

}
