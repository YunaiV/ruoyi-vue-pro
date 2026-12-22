package cn.iocoder.yudao.module.ai.controller.admin.agent;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.ai.controller.admin.agent.vo.AiAgentDraftGenerateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.vo.AiAgentDraftRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.vo.AiAgentPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.vo.AiAgentRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.vo.AiAgentSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.vo.AiAgentUpdateStatusReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelProviderDO;
import cn.iocoder.yudao.module.ai.enums.AiPermissionConstants;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.model.AiModelProviderService;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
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

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI Agent")
@RestController
@RequestMapping("/ai/agent")
@Validated
public class AiAgentController {

    @Resource
    private AiAgentService agentService;
    @Resource
    private AiModelProviderService modelProviderService;
    @Resource
    private AiModelService modelService;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    // ========== 我的 Agent ==========

    @GetMapping("/my-page")
    @Operation(summary = "查询【我的】Agent 分页")
    public CommonResult<PageResult<AiAgentRespVO>> getAgentMyPage(@Validated AiAgentPageReqVO pageReqVO) {
        pageReqVO.setUserId(getLoginUserId());
        return success(buildAgentPage(agentService.getAgentPage(pageReqVO)));
    }

    @GetMapping("/get-my")
    @Operation(summary = "查询【我的】Agent", description = "自己创建的 Agent、市场中已公开的 Agent；拥有 ai:agent:update 权限时可见租户内全部 Agent。"
            + "他人的 Agent 不返回系统指令，拥有 ai:agent:update 权限时除外；他人的 Agent 一律不返回 A2A 配置")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    public CommonResult<AiAgentRespVO> getAgentMy(@RequestParam("id") Long id) {
        Long userId = getLoginUserId();
        AiAgentDO agent = agentService.getAgent(id);
        if (!agentService.isAgentVisible(agent, userId)) {
            return success(null);
        }
        AiAgentRespVO respVO = buildAgentRespVO(agent);
        if (ObjUtil.notEqual(agent.getUserId(), userId)) {
            // A2A 配置含令牌、密码，只返回给所有者
            respVO.setA2aConfig(null);
            if (!securityFrameworkService.hasPermission(AiPermissionConstants.AGENT_UPDATE)) {
                respVO.setSystemPrompt(null);
            }
        }
        return success(respVO);
    }

    @PostMapping("/create-my")
    @Operation(summary = "新增【我的】Agent")
    public CommonResult<Long> createAgentMy(@Valid @RequestBody AiAgentSaveReqVO createReqVO) {
        return success(agentService.createAgentMy(createReqVO, getLoginUserId()));
    }

    @PutMapping("/update-my")
    @Operation(summary = "更新【我的】Agent")
    public CommonResult<Boolean> updateAgentMy(@Valid @RequestBody AiAgentSaveReqVO updateReqVO) {
        agentService.updateAgentMy(updateReqVO, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete-my")
    @Operation(summary = "删除【我的】Agent", description = "只删除 Agent，保留已有会话、消息与长期记忆")
    @Parameter(name = "id", description = "编号", required = true)
    public CommonResult<Boolean> deleteAgentMy(@RequestParam("id") Long id) {
        agentService.deleteAgentMy(id, getLoginUserId());
        return success(true);
    }

    @PostMapping("/generate-draft")
    @Operation(summary = "根据描述生成 Agent 草稿", description = "整份草稿一次返回；只用于填充未保存的表单，不会保存")
    public CommonResult<AiAgentDraftRespVO> generateAgentDraft(@Valid @RequestBody AiAgentDraftGenerateReqVO reqVO) {
        return success(agentService.generateAgentDraft(reqVO, getLoginUserId()));
    }

    @GetMapping("/market-page")
    @Operation(summary = "查询 Agent 市场分页", description = "只包含已公开且启用的 Agent；不返回系统指令")
    public CommonResult<PageResult<AiAgentRespVO>> getAgentMarketPage(@Validated AiAgentPageReqVO pageReqVO) {
        PageResult<AiAgentRespVO> pageResult = buildAgentPage(agentService.getAgentPage(pageReqVO.setUserId(null)
                .setPublicStatus(true).setStatus(CommonStatusEnum.ENABLE.getStatus())));
        pageResult.getList().forEach(agent -> agent.setSystemPrompt(null));
        return success(pageResult);
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询可用 Agent 精简列表", description = "会话工作台使用：启用，且已公开或属于自己；不因控制台权限返回他人的私有 Agent")
    public CommonResult<List<AiAgentRespVO>> getAgentSimpleList() {
        List<AiAgentDO> list = agentService.getUsableAgentList(getLoginUserId());
        return success(convertList(list, agent -> new AiAgentRespVO().setId(agent.getId()).setCode(agent.getCode())
                .setName(agent.getName())
                .setDescription(agent.getDescription()).setAvatar(agent.getAvatar()).setCategory(agent.getCategory())
                .setUserId(agent.getUserId()).setPublicStatus(agent.getPublicStatus())
                .setModelId(agent.getModelId()).setWelcomeMessage(agent.getWelcomeMessage())
                .setPresetQuestions(agent.getPresetQuestions()).setWebSearchEnabled(agent.getWebSearchEnabled())
                .setMemoryEnabled(agent.getMemoryEnabled()).setShowToolProcess(agent.getShowToolProcess())
                .setAgentMode(agent.getAgentMode())));
    }

    // ========== Agent 管理 ==========

    @PutMapping("/update-status")
    @Operation(summary = "更新 Agent 状态")
    @PreAuthorize("@ss.hasPermission('ai:agent:update')")
    public CommonResult<Boolean> updateAgentStatus(@Valid @RequestBody AiAgentUpdateStatusReqVO reqVO) {
        agentService.updateAgentStatus(reqVO.getId(), reqVO.getStatus());
        return success(true);
    }

    @PutMapping("/update-public-status")
    @Operation(summary = "上架、下架 Agent 市场")
    @Parameter(name = "id", description = "编号", required = true)
    @Parameter(name = "publicStatus", description = "是否公开", required = true)
    @PreAuthorize("@ss.hasPermission('ai:agent:update')")
    public CommonResult<Boolean> updateAgentPublicStatus(@RequestParam("id") Long id,
                                                         @RequestParam("publicStatus") Boolean publicStatus) {
        agentService.updateAgentPublicStatus(id, publicStatus);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "查询 Agent 分页")
    @PreAuthorize("@ss.hasPermission('ai:agent:query')")
    public CommonResult<PageResult<AiAgentRespVO>> getAgentPage(@Validated AiAgentPageReqVO pageReqVO) {
        return success(buildAgentPage(agentService.getAgentPage(pageReqVO)));
    }

    @GetMapping("/admin-simple-list")
    @Operation(summary = "查询 Agent 精简列表（控制台）", description = "控制台筛选使用：同租户全部 Agent，含私有、关闭的；只返回编号、名称、头像")
    @Parameter(name = "status", description = "状态，为空时不过滤", example = "0")
    @PreAuthorize("@ss.hasPermission('ai:agent:query')")
    public CommonResult<List<AiAgentRespVO>> getAgentAdminSimpleList(@RequestParam(value = "status", required = false) Integer status) {
        List<AiAgentDO> list = agentService.getAgentSimpleList(status);
        return success(convertList(list, agent -> new AiAgentRespVO().setId(agent.getId())
                .setName(agent.getName()).setAvatar(agent.getAvatar())));
    }

    // ==================== 拼接 VO ====================

    private AiAgentRespVO buildAgentRespVO(AiAgentDO agent) {
        if (agent == null) {
            return null;
        }
        return CollUtil.getFirst(buildAgentRespVOList(Collections.singletonList(agent)));
    }

    private PageResult<AiAgentRespVO> buildAgentPage(PageResult<AiAgentDO> pageResult) {
        // 列表不返回远端 A2A 的连接配置：其中有鉴权请求头
        List<AiAgentRespVO> list = buildAgentRespVOList(pageResult.getList());
        list.forEach(agent -> agent.setA2aConfig(null));
        return new PageResult<>(list, pageResult.getTotal());
    }

    private List<AiAgentRespVO> buildAgentRespVOList(List<AiAgentDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, AiModelProviderDO> providerMap = convertMap(modelProviderService.getModelProviderList(), AiModelProviderDO::getId);
        Map<Long, AiModelDO> modelMap = modelService.getModelMap(convertSet(list, AiAgentDO::getModelId));
        return BeanUtils.toBean(list, AiAgentRespVO.class, respVO -> {
            MapUtils.findAndThen(providerMap, respVO.getProviderId(), provider -> respVO.setProviderName(provider.getName()));
            MapUtils.findAndThen(modelMap, respVO.getModelId(), model -> respVO.setModelName(model.getName()));
        });
    }

}
