package cn.iocoder.yudao.module.ai.controller.admin.sandbox;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.ai.controller.admin.sandbox.vo.config.AiSandboxConfigPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.sandbox.vo.config.AiSandboxConfigRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.sandbox.vo.config.AiSandboxConfigSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.sandbox.vo.config.AiSandboxConfigTestRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxInstanceDO;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.sandbox.AiSandboxConfigService;
import cn.iocoder.yudao.module.ai.service.sandbox.AiSandboxInstanceService;
import com.google.common.collect.ImmutableList;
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
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 沙箱配置")
@RestController
@RequestMapping("/ai/sandbox")
@Validated
public class AiSandboxController {

    @Resource
    private AiSandboxConfigService sandboxConfigService;
    @Resource
    private AiSandboxInstanceService sandboxInstanceService;
    @Resource
    private AiAgentService agentService;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @PostMapping("/create")
    @Operation(summary = "创建沙箱配置", description = "支持 Docker、本机 Runner、远程 Runner（Runner 需部署开启）；新增默认关闭，开启前需选择可用用户")
    @PreAuthorize("@ss.hasPermission('ai:sandbox:create')")
    public CommonResult<Long> createSandboxConfig(@Valid @RequestBody AiSandboxConfigSaveReqVO createReqVO) {
        return success(sandboxConfigService.createSandboxConfig(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新沙箱配置", description = "镜像、工作目录根的修改只影响之后新建的容器与工作区")
    @PreAuthorize("@ss.hasPermission('ai:sandbox:update')")
    public CommonResult<Boolean> updateSandboxConfig(@Valid @RequestBody AiSandboxConfigSaveReqVO updateReqVO) {
        sandboxConfigService.updateSandboxConfig(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "开启、停用沙箱配置", description = "停用后下拉不再显示，已绑定的 Agent 执行时不挂沙箱工具，执行结束的容器随即回收")
    @Parameter(name = "id", description = "编号", required = true)
    @Parameter(name = "status", description = "状态", required = true)
    @PreAuthorize("@ss.hasPermission('ai:sandbox:update')")
    public CommonResult<Boolean> updateSandboxConfigStatus(@RequestParam("id") Long id,
                                                           @RequestParam("status") @InEnum(value = CommonStatusEnum.class, message = "状态必须是 {value}") Integer status) {
        sandboxConfigService.updateSandboxConfigStatus(id, status);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除沙箱配置", description = "仍被 Agent 绑定，或仍有未回收的容器时禁止删除")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai:sandbox:delete')")
    public CommonResult<Boolean> deleteSandboxConfig(@RequestParam("id") Long id) {
        sandboxConfigService.deleteSandboxConfig(id);
        return success(true);
    }

    @PostMapping("/test")
    @Operation(summary = "按表单测试沙箱配置", description = "校验工作目录根存在且可写；Docker 用临时容器验证镜像与 /workspace 读写，"
            + "远程 Runner 按主机指纹连接远程主机；不保存配置，也不沿用已保存的密码、私钥")
    @PreAuthorize("@ss.hasAnyPermissions('ai:sandbox:create', 'ai:sandbox:update')")
    public CommonResult<AiSandboxConfigTestRespVO> testSandboxConfig(@Valid @RequestBody AiSandboxConfigSaveReqVO reqVO) {
        return success(sandboxConfigService.testSandboxConfig(reqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得沙箱配置", description = "密码、私钥只返回给有修改权限的用户，用于编辑时回显")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:sandbox:query')")
    public CommonResult<AiSandboxConfigRespVO> getSandboxConfig(@RequestParam("id") Long id) {
        AiSandboxConfigDO config = sandboxConfigService.getSandboxConfig(id);
        AiSandboxConfigRespVO respVO = BeanUtils.toBean(config, AiSandboxConfigRespVO.class);
        if (!securityFrameworkService.hasPermission("ai:sandbox:update")) {
            clearCredential(respVO);
        }
        return success(respVO);
    }

    @GetMapping("/page")
    @Operation(summary = "获得沙箱配置分页", description = "附带绑定的 Agent 名称、未回收的容器数量；不返回密码、私钥")
    @PreAuthorize("@ss.hasPermission('ai:sandbox:query')")
    public CommonResult<PageResult<AiSandboxConfigRespVO>> getSandboxConfigPage(@Validated AiSandboxConfigPageReqVO pageReqVO) {
        PageResult<AiSandboxConfigDO> pageResult = sandboxConfigService.getSandboxConfigPage(pageReqVO);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return success(PageResult.empty(pageResult.getTotal()));
        }
        List<Long> ids = convertList(pageResult.getList(), AiSandboxConfigDO::getId);
        List<AiAgentDO> agents = agentService.getAgentListBySandboxConfigIds(ids);
        Map<Long, List<AiSandboxInstanceDO>> activeInstanceMap = convertMultiMap(
                sandboxInstanceService.getUnrecycledSandboxInstanceList(ids), AiSandboxInstanceDO::getSandboxConfigId);
        return success(new PageResult<>(BeanUtils.toBean(pageResult.getList(), AiSandboxConfigRespVO.class, config -> clearCredential(config)
                .setAgentNames(convertList(agents, AiAgentDO::getName, agent -> config.getId().equals(agent.getSandboxConfigId())))
                .setActiveInstanceCount((long) activeInstanceMap.getOrDefault(config.getId(), ImmutableList.of()).size())),
                pageResult.getTotal()));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得沙箱配置精简列表（控制台）", description = "控制台筛选使用：同租户全部配置，含已停用的")
    @PreAuthorize("@ss.hasPermission('ai:sandbox:query')")
    public CommonResult<List<AiSandboxConfigRespVO>> getSimpleSandboxConfigList() {
        return success(convertList(sandboxConfigService.getSandboxConfigList(), config -> new AiSandboxConfigRespVO()
                .setId(config.getId()).setName(config.getName()).setBackendType(config.getBackendType()).setStatus(config.getStatus())));
    }

    @GetMapping("/usable-simple-list")
    @Operation(summary = "获得可绑定的沙箱配置精简列表", description = "只返回已开启、已接入，且当前用户在可用用户内的配置")
    public CommonResult<List<AiSandboxConfigRespVO>> getUsableSandboxConfigSimpleList() {
        return success(convertList(sandboxConfigService.getUsableSandboxConfigList(getLoginUserId()), config -> new AiSandboxConfigRespVO()
                .setId(config.getId()).setName(config.getName()).setBackendType(config.getBackendType()).setStatus(config.getStatus())));
    }

    /**
     * 清除远程 Runner 的密码、私钥：分页列表、无修改权限的详情不返回
     */
    private static AiSandboxConfigRespVO clearCredential(AiSandboxConfigRespVO respVO) {
        if (respVO != null && respVO.getBackendConfig() != null) {
            respVO.getBackendConfig().setPassword(null).setPrivateKey(null);
        }
        return respVO;
    }

}
