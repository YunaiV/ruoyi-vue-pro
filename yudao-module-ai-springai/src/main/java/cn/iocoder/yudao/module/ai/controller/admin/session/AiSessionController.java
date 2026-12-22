package cn.iocoder.yudao.module.ai.controller.admin.session;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.session.AiSessionCreateMyReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.session.AiSessionPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.session.AiSessionRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.session.AiSessionUpdateModelReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.session.AiSessionUpdateMyReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import javax.annotation.Resource;
import javax.validation.Valid;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 会话")
@RestController
@RequestMapping("/ai/session")
@Validated
public class AiSessionController {

    @Resource
    private AiSessionService sessionService;
    @Resource
    private AiSessionMessageService sessionMessageService;
    @Resource
    private AiAgentService agentService;
    @Resource
    private AiModelService modelService;

    @Resource
    private AdminUserApi adminUserApi;

    // ==================== 我的 ====================

    @PostMapping("/create-my")
    @Operation(summary = "新增【我的】会话", description = "可一并保存选择的模型、联网搜索、思考档位")
    public CommonResult<Long> createSessionMy(@Valid @RequestBody AiSessionCreateMyReqVO createReqVO) {
        return success(sessionService.createSessionMy(getLoginUserId(), createReqVO));
    }

    @PutMapping("/update-my")
    @Operation(summary = "更新【我的】会话", description = "更新标题、置顶、联网搜索、思考档位；字段为空时不修改")
    public CommonResult<Boolean> updateSessionMy(@Valid @RequestBody AiSessionUpdateMyReqVO updateReqVO) {
        sessionService.updateSessionMy(getLoginUserId(), updateReqVO);
        return success(true);
    }

    @PutMapping("/update-model-my")
    @Operation(summary = "切换【我的】会话模型", description = "modelId 为空时恢复 Agent 默认模型")
    public CommonResult<Boolean> updateSessionModelMy(@Valid @RequestBody AiSessionUpdateModelReqVO updateReqVO) {
        sessionService.updateSessionModelMy(getLoginUserId(), updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete-my")
    @Operation(summary = "删除【我的】会话", description = "连带删除消息")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    public CommonResult<Boolean> deleteSessionMy(@RequestParam("id") Long id) {
        sessionService.deleteSessionMy(getLoginUserId(), id);
        return success(true);
    }

    @GetMapping("/get-my")
    @Operation(summary = "查询【我的】会话")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    public CommonResult<AiSessionRespVO> getSessionMy(@RequestParam("id") Long id) {
        AiSessionDO session = sessionService.validateSessionMy(getLoginUserId(), id);
        return success(CollectionUtils.findFirst(buildSessionList(Collections.singletonList(session)), item -> true));
    }

    @GetMapping("/my-list")
    @Operation(summary = "查询【我的】会话列表", description = "置顶在前，其余按最近活跃时间倒序；agentId 为空时返回全部")
    @Parameter(name = "agentId", description = "Agent 编号", example = "1")
    public CommonResult<List<AiSessionRespVO>> getSessionMyList(@RequestParam(value = "agentId", required = false) Long agentId) {
        List<AiSessionDO> list = sessionService.getSessionListByUserId(getLoginUserId(), agentId);
        return success(buildSessionList(list));
    }

    // ==================== 管理 ====================

    @GetMapping("/page")
    @Operation(summary = "查询会话分页", description = "管理端查看全部用户的会话")
    @PreAuthorize("@ss.hasPermission('ai:session:query')")
    public CommonResult<PageResult<AiSessionRespVO>> getSessionPage(@Valid AiSessionPageReqVO pageReqVO) {
        PageResult<AiSessionDO> pageResult = sessionService.getSessionPage(pageReqVO);
        List<AiSessionRespVO> list = buildSessionList(pageResult.getList());
        Map<Long, Long> messageCountMap = sessionMessageService.getSessionMessageCountMap(convertSet(list, AiSessionRespVO::getId));
        list.forEach(session -> session.setMessageCount(messageCountMap.get(session.getId())));
        return success(new PageResult<>(list, pageResult.getTotal()));
    }

    private List<AiSessionRespVO> buildSessionList(List<AiSessionDO> list) {
        if (list.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, AiAgentDO> agentMap = CollectionUtils.convertMap(
                agentService.getAgentList(convertSet(list, AiSessionDO::getAgentId)), AiAgentDO::getId);
        Map<Long, AiModelDO> modelMap = modelService.getModelMap(convertSet(list, AiSessionDO::getModelId));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, AiSessionDO::getUserId));
        return BeanUtils.toBean(list, AiSessionRespVO.class, respVO -> {
            MapUtils.findAndThen(agentMap, respVO.getAgentId(), agent ->
                    respVO.setAgentName(agent.getName()).setAgentAvatar(agent.getAvatar()));
            MapUtils.findAndThen(modelMap, respVO.getModelId(), model -> respVO.setModelName(model.getName()));
            MapUtils.findAndThen(userMap, respVO.getUserId(), user -> respVO.setUserNickname(user.getNickname()));
        });
    }

}
