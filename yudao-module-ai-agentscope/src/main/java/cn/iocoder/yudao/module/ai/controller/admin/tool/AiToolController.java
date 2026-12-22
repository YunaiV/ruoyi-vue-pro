package cn.iocoder.yudao.module.ai.controller.admin.tool;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.tool.vo.AiToolPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.tool.vo.AiToolRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.tool.vo.AiToolSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.tool.vo.AiToolTestReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.tool.vo.AiToolTestRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.tool.AiToolDO;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.tool.AiToolService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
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
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 工具")
@RestController
@RequestMapping("/ai/tool")
@Validated
public class AiToolController {

    @Resource
    private AiToolService toolService;
    @Resource
    private AiAgentService agentService;

    // ========== 我的工具 ==========

    @GetMapping("/my-page")
    @Operation(summary = "获得【我的】工具分页", description = "不返回脚本代码；需要时通过 get-my 回显")
    public CommonResult<PageResult<AiToolRespVO>> getToolMyPage(@Validated AiToolPageReqVO pageReqVO) {
        return success(buildToolPage(toolService.getToolPage(pageReqVO.setUserId(getLoginUserId()))));
    }

    @PostMapping("/create-my")
    @Operation(summary = "创建【我的】工具", description = "Groovy 脚本需要平台开启 groovy-enabled，服务端校验")
    @PreAuthorize("@ss.hasPermission('ai:tool:create')")
    public CommonResult<Long> createToolMy(@Valid @RequestBody AiToolSaveReqVO createReqVO) {
        return success(toolService.createToolMy(createReqVO, getLoginUserId()));
    }

    @PutMapping("/update-my")
    @Operation(summary = "更新【我的】工具")
    @PreAuthorize("@ss.hasPermission('ai:tool:update')")
    public CommonResult<Boolean> updateToolMy(@Valid @RequestBody AiToolSaveReqVO updateReqVO) {
        toolService.updateToolMy(updateReqVO, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete-my")
    @Operation(summary = "删除【我的】工具", description = "被 Agent 使用时不能删除")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai:tool:delete')")
    public CommonResult<Boolean> deleteToolMy(@RequestParam("id") Long id) {
        toolService.deleteToolMy(id, getLoginUserId());
        return success(true);
    }

    @GetMapping("/get-my")
    @Operation(summary = "获得【我的】工具", description = "只有所有者能回显脚本代码")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    public CommonResult<AiToolRespVO> getToolMy(@RequestParam("id") Long id) {
        AiToolDO tool = toolService.getTool(id);
        if (tool == null || !getLoginUserId().equals(tool.getUserId())) {
            return success(null);
        }
        return success(BeanUtils.toBean(tool, AiToolRespVO.class));
    }

    @PostMapping("/test-my")
    @Operation(summary = "试运行【我的】工具", description = "按已保存的配置执行一次；执行失败时 success 为 false，result 为错误信息")
    @PreAuthorize("@ss.hasPermission('ai:tool:update')")
    public CommonResult<AiToolTestRespVO> testToolMy(@Valid @RequestBody AiToolTestReqVO reqVO) {
        return success(toolService.testToolMy(reqVO, getLoginUserId()));
    }

    @GetMapping("/bean-name-list")
    @Operation(summary = "获得内置工具可绑定的 Bean 名称列表")
    @PreAuthorize("@ss.hasAnyPermissions('ai:tool:create', 'ai:tool:update')")
    public CommonResult<List<String>> getToolBeanNameList() {
        return success(toolService.getToolBeanNameList());
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得可用工具精简列表", description = "当前用户可绑定的工具：启用，且已公开或属于自己")
    public CommonResult<List<AiToolRespVO>> getSimpleToolList() {
        List<AiToolDO> list = toolService.getUsableToolList(getLoginUserId());
        return success(convertList(list, tool -> new AiToolRespVO().setId(tool.getId()).setCode(tool.getCode())
                .setName(tool.getName()).setDescription(tool.getDescription()).setCategory(tool.getCategory())
                .setType(tool.getType()).setNeedConfirm(tool.getNeedConfirm())
                .setInputSchema(tool.getInputSchema())
                .setPublicStatus(tool.getPublicStatus()).setUserId(tool.getUserId())));
    }

    // ========== 工具市场 ==========

    @GetMapping("/market-page")
    @Operation(summary = "获得工具市场分页", description = "只包含已公开且启用的工具；只返回摘要，不返回脚本代码、Bean 名称")
    public CommonResult<PageResult<AiToolRespVO>> getToolMarketPage(@Validated AiToolPageReqVO pageReqVO) {
        PageResult<AiToolDO> pageResult = toolService.getToolPage(pageReqVO.setUserId(null).setPublicStatus(true)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));
        // 白名单字段
        return success(new PageResult<>(convertList(pageResult.getList(), tool -> new AiToolRespVO()
                .setId(tool.getId()).setCode(tool.getCode()).setName(tool.getName()).setDescription(tool.getDescription())
                .setCategory(tool.getCategory()).setType(tool.getType())
                .setInputSchema(tool.getInputSchema()).setOutputSchema(tool.getOutputSchema())
                .setNeedConfirm(tool.getNeedConfirm()).setVersion(tool.getVersion())
                .setCreateTime(tool.getCreateTime())), pageResult.getTotal()));
    }

    // ========== 工具管理（控制台）：只保留查询与公开、不公开 ==========

    @PutMapping("/update-public-status")
    @Operation(summary = "公开、不公开工具到市场", description = "公开条件：启用")
    @Parameter(name = "id", description = "编号", required = true)
    @Parameter(name = "publicStatus", description = "是否公开", required = true)
    @PreAuthorize("@ss.hasPermission('ai:tool:public')")
    public CommonResult<Boolean> updateToolPublicStatus(@RequestParam("id") Long id,
                                                        @RequestParam("publicStatus") Boolean publicStatus) {
        toolService.updateToolPublicStatus(id, publicStatus);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得工具", description = "控制台查询：返回脚本代码，便于公开前审核")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:tool:query')")
    public CommonResult<AiToolRespVO> getTool(@RequestParam("id") Long id) {
        AiToolDO tool = toolService.getTool(id);
        return success(BeanUtils.toBean(tool, AiToolRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得工具分页", description = "控制台查询：不返回脚本代码")
    @PreAuthorize("@ss.hasPermission('ai:tool:query')")
    public CommonResult<PageResult<AiToolRespVO>> getToolPage(@Validated AiToolPageReqVO pageReqVO) {
        return success(buildToolPage(toolService.getToolPage(pageReqVO)));
    }

    // ========== 拼接 VO ==========

    /**
     * 拼接分页：引用的 Agent；列表一律不返回脚本代码
     */
    private PageResult<AiToolRespVO> buildToolPage(PageResult<AiToolDO> pageResult) {
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }
        List<Long> ids = convertList(pageResult.getList(), AiToolDO::getId);
        List<AiAgentDO> agents = agentService.getAgentListByToolIds(ids);
        return new PageResult<>(BeanUtils.toBean(pageResult.getList(), AiToolRespVO.class, tool ->
                tool.setScriptCode(null)
                        .setAgentNames(convertList(agents, AiAgentDO::getName, agent -> CollUtil.contains(agent.getToolIds(), tool.getId())))),
                pageResult.getTotal());
    }

}
