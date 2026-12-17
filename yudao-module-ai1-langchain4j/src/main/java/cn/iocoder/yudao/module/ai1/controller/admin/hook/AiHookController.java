package cn.iocoder.yudao.module.ai1.controller.admin.hook;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai1.controller.admin.hook.vo.AiHookPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.hook.vo.AiHookRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.hook.vo.AiHookSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.hook.AiHookDO;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.hook.AiHookService;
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

@Tag(name = "管理后台 - AI Hook")
@RestController
@RequestMapping("/ai1/hook")
@Validated
public class AiHookController {

    @Resource
    private AiHookService hookService;
    @Resource
    private AiAgentService agentService;

    @PostMapping("/create")
    @Operation(summary = "创建自定义 Hook", description = "Groovy 脚本，需要平台开启 groovy-enabled；保存时预编译")
    @PreAuthorize("@ss.hasPermission('ai1:hook:create')")
    public CommonResult<Long> createHook(@Valid @RequestBody AiHookSaveReqVO createReqVO) {
        return success(hookService.createHook(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新自定义 Hook", description = "内置 Hook 不能修改")
    @PreAuthorize("@ss.hasPermission('ai1:hook:update')")
    public CommonResult<Boolean> updateHook(@Valid @RequestBody AiHookSaveReqVO updateReqVO) {
        hookService.updateHook(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "开启、停用 Hook", description = "停用后下拉不再显示，已选用的 Agent 不再执行")
    @Parameter(name = "id", description = "编号", required = true)
    @Parameter(name = "status", description = "状态", required = true)
    @PreAuthorize("@ss.hasPermission('ai1:hook:update')")
    public CommonResult<Boolean> updateHookStatus(@RequestParam("id") Long id,
                                                  @RequestParam("status") @InEnum(value = CommonStatusEnum.class, message = "状态必须是 {value}") Integer status) {
        hookService.updateHookStatus(id, status);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除自定义 Hook", description = "内置 Hook、仍被 Agent 选用的 Hook 不能删除")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai1:hook:delete')")
    public CommonResult<Boolean> deleteHook(@RequestParam("id") Long id) {
        hookService.deleteHook(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得 Hook")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai1:hook:query')")
    public CommonResult<AiHookRespVO> getHook(@RequestParam("id") Long id) {
        AiHookDO hook = hookService.getHook(id);
        return success(BeanUtils.toBean(hook, AiHookRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得 Hook 分页", description = "附带选用它的 Agent 数量；不返回脚本代码")
    @PreAuthorize("@ss.hasPermission('ai1:hook:query')")
    public CommonResult<PageResult<AiHookRespVO>> getHookPage(@Validated AiHookPageReqVO pageReqVO) {
        PageResult<AiHookDO> pageResult = hookService.getHookPage(pageReqVO);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return success(PageResult.empty(pageResult.getTotal()));
        }
        List<AiAgentDO> agents = agentService.getAgentListByHookIds(convertList(pageResult.getList(), AiHookDO::getId));
        return success(new PageResult<>(BeanUtils.toBean(pageResult.getList(), AiHookRespVO.class, hook -> hook
                .setScriptCode(null)
                .setAgentCount(agents.stream().filter(agent -> CollUtil.contains(agent.getHookIds(), hook.getId())).count())),
                pageResult.getTotal()));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得已开启的 Hook 精简列表", description = "Agent 表单选用 Hook 使用，不返回脚本代码")
    public CommonResult<List<AiHookRespVO>> getHookSimpleList() {
        return success(convertList(hookService.getEnabledHookList(), hook -> new AiHookRespVO()
                .setId(hook.getId()).setName(hook.getName()).setType(hook.getType())
                .setDescription(hook.getDescription()).setStatus(hook.getStatus())));
    }

}
