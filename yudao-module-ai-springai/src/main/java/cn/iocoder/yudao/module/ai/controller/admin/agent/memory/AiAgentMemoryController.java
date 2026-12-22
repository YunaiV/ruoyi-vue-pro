package cn.iocoder.yudao.module.ai.controller.admin.agent.memory;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryUpdateMyReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryUpdateReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.memory.AiAgentMemoryDO;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.memory.AiAgentMemoryService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 长期记忆")
@RestController
@RequestMapping("/ai/agent/memory")
@Validated
public class AiAgentMemoryController {

    @Resource
    private AiAgentMemoryService memoryService;
    @Resource
    private AiAgentService agentService;

    @Resource
    private AdminUserApi adminUserApi;

    // ==================== 我的 ====================

    @GetMapping("/get-my")
    @Operation(summary = "查询【我的】长期记忆", description = "不存在时返回空")
    @Parameter(name = "agentId", description = "Agent 编号", required = true, example = "1")
    public CommonResult<AiAgentMemoryRespVO> getMemoryMy(@RequestParam("agentId") Long agentId) {
        AiAgentMemoryDO memory = memoryService.getMemoryMy(getLoginUserId(), agentId);
        return success(BeanUtils.toBean(memory, AiAgentMemoryRespVO.class));
    }

    @PutMapping("/update-my")
    @Operation(summary = "更新【我的】长期记忆")
    public CommonResult<Boolean> updateMemoryMy(@Valid @RequestBody AiAgentMemoryUpdateMyReqVO updateReqVO) {
        memoryService.updateMemoryMy(getLoginUserId(), updateReqVO);
        return success(true);
    }

    @DeleteMapping("/clear-my")
    @Operation(summary = "清空【我的】长期记忆", description = "已有对话不会再被归档")
    @Parameter(name = "agentId", description = "Agent 编号", required = true, example = "1")
    public CommonResult<Boolean> clearMemoryMy(@RequestParam("agentId") Long agentId) {
        memoryService.clearMemoryMy(getLoginUserId(), agentId);
        return success(true);
    }

    // ==================== 管理 ====================

    @PutMapping("/update")
    @Operation(summary = "更新长期记忆")
    @PreAuthorize("@ss.hasPermission('ai:memory:update')")
    public CommonResult<Boolean> updateMemory(@Valid @RequestBody AiAgentMemoryUpdateReqVO updateReqVO) {
        memoryService.updateMemory(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除长期记忆", description = "之后根据历史对话重新生成")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai:memory:delete')")
    public CommonResult<Boolean> deleteMemory(@RequestParam("id") Long id) {
        memoryService.deleteMemory(id);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除长期记忆", description = "之后根据历史对话重新生成")
    @Parameter(name = "ids", description = "编号列表", required = true)
    @PreAuthorize("@ss.hasPermission('ai:memory:delete')")
    public CommonResult<Boolean> deleteMemoryList(@RequestParam("ids") List<Long> ids) {
        memoryService.deleteMemoryListByIds(ids);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询长期记忆")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:memory:query')")
    public CommonResult<AiAgentMemoryRespVO> getMemory(@RequestParam("id") Long id) {
        AiAgentMemoryDO memory = memoryService.getMemory(id);
        return success(buildMemoryRespVO(memory));
    }

    @GetMapping("/page")
    @Operation(summary = "查询长期记忆分页")
    @PreAuthorize("@ss.hasPermission('ai:memory:query')")
    public CommonResult<PageResult<AiAgentMemoryRespVO>> getMemoryPage(@Valid AiAgentMemoryPageReqVO pageReqVO) {
        PageResult<AiAgentMemoryDO> pageResult = memoryService.getMemoryPage(pageReqVO);
        return success(new PageResult<>(buildMemoryRespVOList(pageResult.getList()), pageResult.getTotal()));
    }

    // ========== VO 拼装 ==========

    private AiAgentMemoryRespVO buildMemoryRespVO(AiAgentMemoryDO memory) {
        if (memory == null) {
            return null;
        }
        return CollUtil.getFirst(buildMemoryRespVOList(Collections.singletonList(memory)));
    }

    private List<AiAgentMemoryRespVO> buildMemoryRespVOList(List<AiAgentMemoryDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, AiAgentDO> agentMap = convertMap(agentService.getAgentList(convertSet(list, AiAgentMemoryDO::getAgentId)),
                AiAgentDO::getId);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, AiAgentMemoryDO::getUserId));
        return BeanUtils.toBean(list, AiAgentMemoryRespVO.class, respVO -> {
            MapUtils.findAndThen(agentMap, respVO.getAgentId(), agent -> respVO.setAgentName(agent.getName()));
            MapUtils.findAndThen(userMap, respVO.getUserId(), user -> respVO.setUserNickname(user.getNickname()));
        });
    }

}
