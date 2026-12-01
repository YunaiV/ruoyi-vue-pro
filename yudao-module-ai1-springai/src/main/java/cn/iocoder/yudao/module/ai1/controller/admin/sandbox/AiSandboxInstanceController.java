package cn.iocoder.yudao.module.ai1.controller.admin.sandbox;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.instance.AiSandboxInstancePageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.instance.AiSandboxInstanceRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxInstanceDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxInstanceService;
import cn.iocoder.yudao.module.ai1.util.AiSandboxWorkspaceUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;

/**
 * 管理后台 - AI 沙箱实例 Controller
 *
 * @author 芋道源码
 */
@Tag(name = "管理后台 - AI 沙箱实例")
@RestController
@RequestMapping("/ai1/sandbox/instance")
@Validated
public class AiSandboxInstanceController {

    @Resource
    private AiSandboxInstanceService sandboxInstanceService;
    @Resource
    private AiAgentService agentService;

    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/page")
    @Operation(summary = "获得沙箱实例分页", description = "沙箱实例页签使用：可按沙箱配置筛选，已回收的实例仍可查，附带所属的未删除会话")
    @PreAuthorize("@ss.hasPermission('ai1:sandbox:query')")
    public CommonResult<PageResult<AiSandboxInstanceRespVO>> getSandboxInstancePage(@Valid AiSandboxInstancePageReqVO pageReqVO) {
        PageResult<AiSandboxInstanceDO> pageResult = sandboxInstanceService.getSandboxInstancePage(pageReqVO);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return success(PageResult.empty(pageResult.getTotal()));
        }
        // 1. 批量读取实例所属的会话，以及会话的 Agent、用户
        Map<Long, List<AiSessionDO>> sessionMap = sandboxInstanceService.getSessionListMapByInstanceIds(
                convertSet(pageResult.getList(), AiSandboxInstanceDO::getId));
        List<AiSessionDO> sessions = convertListByFlatMap(sessionMap.values(), Collection::stream);
        List<AiAgentDO> agents = agentService.getAgentList(convertSet(sessions, AiSessionDO::getAgentId));
        Map<Long, AiAgentDO> agentMap = convertMap(agents, AiAgentDO::getId);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(sessions, AiSessionDO::getUserId));
        // 2. 转换实例分页，再逐个补充共享形态、会话、所属用户与 Agent
        PageResult<AiSandboxInstanceRespVO> voPageResult = BeanUtils.toBean(pageResult, AiSandboxInstanceRespVO.class);
        voPageResult.getList().forEach(instance -> {
            instance.setShared(AiSandboxWorkspaceUtils.isShared(instance.getWorkspacePath()));
            List<AiSessionDO> instanceSessions = sessionMap.getOrDefault(instance.getId(), List.of());
            instance.setSessions(convertList(instanceSessions, session -> new AiSandboxInstanceRespVO.Session()
                    .setId(session.getId()).setTitle(session.getTitle())));
            // 共享实例的会话都属于同一用户、同一 Agent，取任一会话展示
            AiSessionDO session = CollUtil.getFirst(instanceSessions);
            if (session == null) {
                return;
            }
            instance.setUserId(session.getUserId()).setAgentId(session.getAgentId());
            MapUtils.findAndThen(agentMap, session.getAgentId(), agent -> instance.setAgentName(agent.getName()));
            MapUtils.findAndThen(userMap, session.getUserId(), user -> instance.setUserNickname(user.getNickname()));
        });
        return success(voPageResult);
    }

}
