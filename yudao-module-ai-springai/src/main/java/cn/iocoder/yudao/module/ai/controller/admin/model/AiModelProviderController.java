package cn.iocoder.yudao.module.ai.controller.admin.model;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderConnectRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderImportModelsReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderRemoteModelRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderSaveReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelProviderDO;
import cn.iocoder.yudao.module.ai.enums.AiPermissionConstants;
import cn.iocoder.yudao.module.ai.service.model.AiModelProviderService;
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

@Tag(name = "管理后台 - AI 模型供应商")
@RestController
@RequestMapping("/ai/model-provider")
@Validated
public class AiModelProviderController {

    @Resource
    private AiModelProviderService modelProviderService;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @PostMapping("/create")
    @Operation(summary = "新增模型供应商")
    @PreAuthorize("@ss.hasPermission('ai:model-provider:create')")
    public CommonResult<Long> createModelProvider(@Valid @RequestBody AiModelProviderSaveReqVO createReqVO) {
        return success(modelProviderService.createModelProvider(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新模型供应商")
    @PreAuthorize("@ss.hasPermission('ai:model-provider:update')")
    public CommonResult<Boolean> updateModelProvider(@Valid @RequestBody AiModelProviderSaveReqVO updateReqVO) {
        modelProviderService.updateModelProvider(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除模型供应商")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai:model-provider:delete')")
    public CommonResult<Boolean> deleteModelProvider(@RequestParam("id") Long id) {
        modelProviderService.deleteModelProvider(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询模型供应商", description = "有更新权限时返回完整的密钥、请求头，用于编辑回填")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:model-provider:query')")
    public CommonResult<AiModelProviderRespVO> getModelProvider(@RequestParam("id") Long id) {
        AiModelProviderDO provider = modelProviderService.getModelProvider(id);
        // 密钥、请求头只返回给有更新权限的用户
        boolean updatePermission = securityFrameworkService.hasPermission(AiPermissionConstants.MODEL_PROVIDER_UPDATE);
        return success(BeanUtils.toBean(provider, AiModelProviderRespVO.class, respVO -> {
            if (!updatePermission) {
                respVO.setApiKey(null).setHeaders(null);
            }
        }));
    }

    @GetMapping("/page")
    @Operation(summary = "查询模型供应商分页", description = "不返回密钥、请求头")
    @PreAuthorize("@ss.hasPermission('ai:model-provider:query')")
    public CommonResult<PageResult<AiModelProviderRespVO>> getModelProviderPage(@Validated AiModelProviderPageReqVO pageReqVO) {
        PageResult<AiModelProviderDO> pageResult = modelProviderService.getModelProviderPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, AiModelProviderRespVO.class,
                respVO -> respVO.setApiKey(null).setHeaders(null)));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询模型供应商精简列表", description = "包含禁用的供应商；只返回展示字段，不返回密钥、地址、请求头")
    public CommonResult<List<AiModelProviderRespVO>> getModelProviderSimpleList() {
        List<AiModelProviderDO> list = modelProviderService.getModelProviderList();
        return success(convertList(list, provider -> new AiModelProviderRespVO().setId(provider.getId())
                .setName(provider.getName()).setPlatform(provider.getPlatform())
                .setStatus(provider.getStatus()).setAvatar(provider.getAvatar())));
    }

    @PostMapping("/test")
    @Operation(summary = "测试模型供应商连通性")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:model-provider:update')")
    public CommonResult<AiModelProviderConnectRespVO> testModelProvider(@RequestParam("id") Long id) {
        return success(modelProviderService.testModelProvider(id));
    }

    @GetMapping("/remote-model-list")
    @Operation(summary = "查询模型供应商的远程模型列表", description = "含按供应商元数据解析的上下文窗口、输出 Token 上限，用于导入时预填")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:model-provider:update')")
    public CommonResult<List<AiModelProviderRemoteModelRespVO>> getRemoteModelList(@RequestParam("id") Long id) {
        return success(modelProviderService.getRemoteModelList(id));
    }

    @GetMapping("/imported-model-list")
    @Operation(summary = "查询模型供应商已导入的模型标识列表", description = "含已停用的模型，用于导入弹窗标记已导入")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:model-provider:update')")
    public CommonResult<List<String>> getImportedModelList(@RequestParam("id") Long id) {
        return success(modelProviderService.getImportedModelList(id));
    }

    @PostMapping("/import-model-list")
    @Operation(summary = "导入远程模型", description = "按对话模型导入，已存在的模型标识跳过；每个模型必须带上下文窗口、输出 Token 上限")
    @PreAuthorize("@ss.hasPermission('ai:model:create')")
    public CommonResult<Integer> importRemoteModelList(@Valid @RequestBody AiModelProviderImportModelsReqVO reqVO) {
        return success(modelProviderService.importRemoteModelList(reqVO));
    }

}
