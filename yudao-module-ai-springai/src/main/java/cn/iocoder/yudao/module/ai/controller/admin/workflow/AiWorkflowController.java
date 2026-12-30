package cn.iocoder.yudao.module.ai.controller.admin.workflow;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.AiWorkflowPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.AiWorkflowPublishReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.AiWorkflowRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.AiWorkflowSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.AiWorkflowValidateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.AiWorkflowValidateRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowVersionDO;
import cn.iocoder.yudao.module.ai.enums.AiPermissionConstants;
import cn.iocoder.yudao.module.ai.service.workflow.AiWorkflowService;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphError;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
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

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.WORKFLOW_VERSION_NOT_EXISTS;

@Tag(name = "管理后台 - AI 工作流")
@RestController
@RequestMapping("/ai/workflow")
@Validated
@Slf4j
public class AiWorkflowController {

    /**
     * 图 JSON 中节点的字段
     */
    private static final String GRAPH_NODES = "nodes";
    /**
     * 图 JSON 中连线的字段
     */
    private static final String GRAPH_EDGES = "edges";

    @Resource
    private AiWorkflowService workflowService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    // ========== 我的工作流 ==========

    @GetMapping("/my-page")
    @Operation(summary = "获得【我的】AI 工作流分页", description = "不返回图")
    @PreAuthorize("@ss.hasPermission('ai:workflow:query')")
    public CommonResult<PageResult<AiWorkflowRespVO>> getWorkflowMyPage(@Validated AiWorkflowPageReqVO pageReqVO) {
        pageReqVO.setUserId(getLoginUserId());
        return success(buildWorkflowPage(workflowService.getWorkflowPage(pageReqVO), false));
    }

    @PostMapping("/create")
    @Operation(summary = "新增 AI 工作流", description = "属于当前用户，默认不公开、没有线上版本")
    @PreAuthorize("@ss.hasPermission('ai:workflow:create')")
    public CommonResult<Long> createWorkflow(@Valid @RequestBody AiWorkflowSaveReqVO createReqVO) {
        return success(workflowService.createWorkflow(createReqVO, getLoginUserId()));
    }

    @PutMapping("/update")
    @Operation(summary = "更新 AI 工作流", description = "只能更新自己的；图保存为草稿，发布后才影响正式运行")
    @PreAuthorize("@ss.hasPermission('ai:workflow:update')")
    public CommonResult<Boolean> updateWorkflow(@Valid @RequestBody AiWorkflowSaveReqVO updateReqVO) {
        workflowService.updateWorkflow(updateReqVO, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除 AI 工作流", description = "只能删除自己的")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai:workflow:delete')")
    public CommonResult<Boolean> deleteWorkflow(@RequestParam("id") Long id) {
        workflowService.deleteWorkflow(id, getLoginUserId());
        return success(true);
    }

    @PostMapping("/publish")
    @Operation(summary = "发布 AI 工作流", description = "完整校验草稿，通过后保存为新版本并成为线上版本；返回新的版本号")
    @PreAuthorize("@ss.hasPermission('ai:workflow:update')")
    public CommonResult<Integer> publishWorkflow(@Valid @RequestBody AiWorkflowPublishReqVO publishReqVO) {
        return success(workflowService.publishWorkflow(publishReqVO, getLoginUserId()));
    }

    @PostMapping("/validate")
    @Operation(summary = "校验 AI 工作流图", description = "完整校验 Vue Flow 图（可未保存），不保存；不是 Vue Flow 图时返回校验错误")
    @PreAuthorize("@ss.hasAnyPermissions('ai:workflow:create', 'ai:workflow:update')")
    public CommonResult<AiWorkflowValidateRespVO> validateWorkflow(@Valid @RequestBody AiWorkflowValidateReqVO reqVO) {
        List<AiWorkflowGraphError> errors = workflowService.validateWorkflowGraph(reqVO.getGraph());
        return success(new AiWorkflowValidateRespVO().setValid(CollUtil.isEmpty(errors))
                .setErrors(BeanUtils.toBean(errors, AiWorkflowValidateRespVO.GraphError.class)));
    }

    // ========== 工作流广场 ==========

    @GetMapping("/market-page")
    @Operation(summary = "获得 AI 工作流广场分页", description = "只包含本租户已公开、启用并且已发布的工作流；不返回图")
    @PreAuthorize("@ss.hasPermission('ai:workflow:query')")
    public CommonResult<PageResult<AiWorkflowRespVO>> getWorkflowMarketPage(@Validated AiWorkflowPageReqVO pageReqVO) {
        pageReqVO.setUserId(null);
        pageReqVO.setPublicStatus(true).setPublished(true).setStatus(CommonStatusEnum.ENABLE.getStatus());
        // 广场展示线上版本：节点与连线数量按线上版本的图计算，不暴露未发布的草稿
        return success(buildWorkflowPage(workflowService.getWorkflowPage(pageReqVO), true));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得可用 AI 工作流精简列表", description = "当前用户可以正式运行的工作流：启用、已发布，且已公开或属于自己；不返回图")
    public CommonResult<List<AiWorkflowRespVO>> getSimpleWorkflowList() {
        List<AiWorkflowDO> list = workflowService.getUsableWorkflowList(getLoginUserId());
        return success(convertList(list, workflow -> new AiWorkflowRespVO().setId(workflow.getId())
                .setName(workflow.getName()).setCode(workflow.getCode()).setRemark(workflow.getRemark())
                .setVersion(workflow.getVersion()).setUserId(workflow.getUserId())
                .setPublicStatus(workflow.getPublicStatus())));
    }

    @GetMapping("/get")
    @Operation(summary = "获得 AI 工作流", description = "自己的工作流返回草稿；他人已公开的工作流返回线上版本的图；"
            + "拥有 ai:workflow:manage 权限时可读全部；复制时读取来源，需要 ai:workflow:create 权限，不按管理权限放宽")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @Parameter(name = "copy", description = "是否复制", example = "false")
    @PreAuthorize("#copy ? @ss.hasPermission('ai:workflow:create') : @ss.hasAnyPermissions('ai:workflow:query', 'ai:workflow:manage')")
    public CommonResult<AiWorkflowRespVO> getWorkflow(@RequestParam("id") Long id,
                                                      @RequestParam(value = "copy", defaultValue = "false") boolean copy) {
        Long userId = getLoginUserId();
        boolean manage = !copy && securityFrameworkService.hasPermission(AiPermissionConstants.WORKFLOW_MANAGE);
        AiWorkflowDO workflow = workflowService.validateWorkflowReadable(id, userId, manage);
        AiWorkflowRespVO respVO = buildWorkflowList(Collections.singletonList(workflow), false).get(0);
        if (manage || ObjUtil.equal(workflow.getUserId(), userId)) {
            // 所有者、管理员：返回草稿，并标出是否有未发布的修改
            respVO.setGraph(workflow.getGraph()).setDraftChanged(workflowService.isWorkflowDraftChanged(workflow));
        } else {
            // 其他用户：只能看到线上版本
            AiWorkflowVersionDO version = workflowService.getWorkflowVersion(workflow.getId(), workflow.getVersion());
            if (copy && version == null) {
                throw exception(WORKFLOW_VERSION_NOT_EXISTS);
            }
            respVO.setGraph(version != null ? version.getGraph() : null);
            fillGraphCount(respVO, respVO.getGraph());
        }
        // 节点引用的资源名称：按最终返回的图填充，只用于显示
        workflowService.fillWorkflowResourceNames(respVO);
        return success(respVO);
    }

    @GetMapping("/get-version-graph")
    @Operation(summary = "获得 AI 工作流线上版本的图", description = "正式运行前读取开始节点的参数；还没有发布时返回空")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('ai:workflow:query', 'ai:workflow:manage')")
    public CommonResult<String> getWorkflowVersionGraph(@RequestParam("id") Long id) {
        AiWorkflowDO workflow = workflowService.validateWorkflowReadable(id, getLoginUserId(),
                securityFrameworkService.hasPermission(AiPermissionConstants.WORKFLOW_MANAGE));
        AiWorkflowVersionDO version = workflowService.getWorkflowVersion(workflow.getId(), workflow.getVersion());
        return success(version != null ? version.getGraph() : null);
    }

    @PutMapping("/update-public-status")
    @Operation(summary = "公开、取消公开 AI 工作流", description = "所有者可以把已发布的工作流公开到广场（需要 ai:workflow:update 权限）、取消公开；"
            + "拥有 ai:workflow:manage 权限的管理员可以强制下架")
    @Parameter(name = "id", description = "编号", required = true)
    @Parameter(name = "publicStatus", description = "是否公开", required = true)
    @PreAuthorize("T(Boolean).TRUE.equals(#publicStatus) ? @ss.hasPermission('ai:workflow:update')"
            + " : @ss.hasAnyPermissions('ai:workflow:update', 'ai:workflow:manage')")
    public CommonResult<Boolean> updateWorkflowPublicStatus(@RequestParam("id") Long id,
                                                            @RequestParam("publicStatus") Boolean publicStatus) {
        workflowService.updateWorkflowPublicStatus(id, publicStatus, getLoginUserId(),
                securityFrameworkService.hasPermission(AiPermissionConstants.WORKFLOW_MANAGE));
        return success(true);
    }

    // ========== 控制台：只保留查询与下架 ==========

    @GetMapping("/page")
    @Operation(summary = "获得 AI 工作流分页（控制台）", description = "同租户全部工作流；不返回图")
    @PreAuthorize("@ss.hasPermission('ai:workflow:manage')")
    public CommonResult<PageResult<AiWorkflowRespVO>> getWorkflowPage(@Validated AiWorkflowPageReqVO pageReqVO) {
        pageReqVO.setUserId(null);
        return success(buildWorkflowPage(workflowService.getWorkflowPage(pageReqVO), false));
    }

    // ========== VO 拼装 ==========

    private PageResult<AiWorkflowRespVO> buildWorkflowPage(PageResult<AiWorkflowDO> pageResult, boolean online) {
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }
        return new PageResult<>(buildWorkflowList(pageResult.getList(), online), pageResult.getTotal());
    }

    /**
     * 拼接关联数据：所属用户昵称、节点与连线数量；不返回图
     *
     * @param list   工作流列表
     * @param online 是否按线上版本的图计数（批量查询版本，没有发布的为 0）；否则按草稿的图计数
     */
    private List<AiWorkflowRespVO> buildWorkflowList(List<AiWorkflowDO> list, boolean online) {
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, AiWorkflowDO::getUserId));
        Map<Long, AiWorkflowVersionDO> versionMap = online
                ? convertMap(workflowService.getWorkflowOnlineVersionList(list), AiWorkflowVersionDO::getWorkflowId)
                : Collections.emptyMap();
        return convertList(list, workflow -> {
            AiWorkflowRespVO respVO = BeanUtils.toBean(workflow, AiWorkflowRespVO.class).setGraph(null);
            MapUtils.findAndThen(userMap, workflow.getUserId(), user -> respVO.setUserNickname(user.getNickname()));
            AiWorkflowVersionDO version = versionMap.get(workflow.getId());
            fillGraphCount(respVO, online ? (version != null ? version.getGraph() : null) : workflow.getGraph());
            return respVO;
        });
    }

    /**
     * 填充图的节点、连线数量；图为空或不是 JSON 对象时为 0
     */
    private static void fillGraphCount(AiWorkflowRespVO respVO, String graph) {
        int nodeCount = 0;
        int edgeCount = 0;
        if (StrUtil.isNotBlank(graph)) {
            try {
                JsonNode root = JsonUtils.parseTree(graph);
                nodeCount = root.path(GRAPH_NODES).size();
                edgeCount = root.path(GRAPH_EDGES).size();
            } catch (Exception ex) {
                log.warn("[fillGraphCount][工作流({}) 的图无法解析]", respVO.getId(), ex);
            }
        }
        respVO.setNodeCount(nodeCount).setEdgeCount(edgeCount);
    }

}
