package cn.iocoder.yudao.module.ai.controller.admin.model;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderConnectRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderImportModelsReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderSimpleRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelProviderDO;
import cn.iocoder.yudao.module.ai.service.model.AiModelProviderService;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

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

    @PostMapping("/create")
    @Operation(summary = "创建模型供应商")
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
    @Operation(summary = "获得模型供应商")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:model-provider:query')")
    public CommonResult<AiModelProviderRespVO> getModelProvider(@RequestParam("id") Long id) {
        AiModelProviderDO provider = modelProviderService.getModelProvider(id);
        return success(BeanUtils.toBean(provider, AiModelProviderRespVO.class,
                respVO -> respVO.setApiKey(AiCommonUtils.maskApiKey(respVO.getApiKey()))));
    }

    @GetMapping("/page")
    @Operation(summary = "获得模型供应商分页")
    @PreAuthorize("@ss.hasPermission('ai:model-provider:query')")
    public CommonResult<PageResult<AiModelProviderRespVO>> getModelProviderPage(@Valid AiModelProviderPageReqVO pageReqVO) {
        PageResult<AiModelProviderDO> pageResult = modelProviderService.getModelProviderPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, AiModelProviderRespVO.class,
                respVO -> respVO.setApiKey(AiCommonUtils.maskApiKey(respVO.getApiKey()))));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得模型供应商精简列表", description = "包含禁用的供应商；只返回展示字段，不返回密钥、地址、请求头")
    public CommonResult<List<AiModelProviderSimpleRespVO>> getModelProviderSimpleList() {
        List<AiModelProviderDO> list = modelProviderService.getModelProviderList();
        return success(convertList(list, provider -> new AiModelProviderSimpleRespVO().setId(provider.getId())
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
    @Operation(summary = "获得模型供应商的远程模型列表")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:model-provider:update')")
    public CommonResult<List<String>> getRemoteModelList(@RequestParam("id") Long id) {
        return success(modelProviderService.getRemoteModelList(id));
    }

    // TODO @AI：不用两个连接，直接用新的；
    @PostMapping({"/import-model-list", "/import-models"}) // /import-models 为旧地址，兼容未升级的前端
    @Operation(summary = "导入远程模型", description = "按对话模型导入，已存在的模型标识跳过")
    @PreAuthorize("@ss.hasPermission('ai:model:create')")
    public CommonResult<Integer> importRemoteModelList(@Valid @RequestBody AiModelProviderImportModelsReqVO reqVO) {
        return success(modelProviderService.importRemoteModelList(reqVO));
    }

}
