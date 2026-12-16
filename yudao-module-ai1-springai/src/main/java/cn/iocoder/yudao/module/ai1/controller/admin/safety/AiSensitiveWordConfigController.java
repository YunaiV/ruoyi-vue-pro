package cn.iocoder.yudao.module.ai1.controller.admin.safety;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai1.controller.admin.safety.vo.AiSensitiveWordConfigPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.safety.vo.AiSensitiveWordConfigRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.safety.vo.AiSensitiveWordConfigSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.safety.AiSensitiveWordConfigDO;
import cn.iocoder.yudao.module.ai1.service.safety.AiSensitiveWordConfigService;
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

@Tag(name = "管理后台 - AI 敏感词配置")
@RestController
@RequestMapping("/ai1/sensitive-word-config")
@Validated
public class AiSensitiveWordConfigController {

    @Resource
    private AiSensitiveWordConfigService sensitiveWordConfigService;

    @PostMapping("/create")
    @Operation(summary = "创建敏感词配置")
    @PreAuthorize("@ss.hasPermission('ai1:sensitive-word-config:create')")
    public CommonResult<Long> createSensitiveWordConfig(@Valid @RequestBody AiSensitiveWordConfigSaveReqVO createReqVO) {
        return success(sensitiveWordConfigService.createSensitiveWordConfig(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新敏感词配置", description = "修改后对选用它的 Agent 下一次提问生效")
    @PreAuthorize("@ss.hasPermission('ai1:sensitive-word-config:update')")
    public CommonResult<Boolean> updateSensitiveWordConfig(@Valid @RequestBody AiSensitiveWordConfigSaveReqVO updateReqVO) {
        sensitiveWordConfigService.updateSensitiveWordConfig(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "开启、停用敏感词配置", description = "停用后下拉不再显示，已选用的 Agent 不再过滤")
    @Parameter(name = "id", description = "编号", required = true)
    @Parameter(name = "status", description = "状态", required = true)
    @PreAuthorize("@ss.hasPermission('ai1:sensitive-word-config:update')")
    public CommonResult<Boolean> updateSensitiveWordConfigStatus(@RequestParam("id") Long id,
                                                                 @RequestParam("status") @InEnum(value = CommonStatusEnum.class, message = "状态必须是 {value}") Integer status) {
        sensitiveWordConfigService.updateSensitiveWordConfigStatus(id, status);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除敏感词配置", description = "仍被 Agent 选用时禁止删除")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai1:sensitive-word-config:delete')")
    public CommonResult<Boolean> deleteSensitiveWordConfig(@RequestParam("id") Long id) {
        sensitiveWordConfigService.deleteSensitiveWordConfig(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得敏感词配置")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai1:sensitive-word-config:query')")
    public CommonResult<AiSensitiveWordConfigRespVO> getSensitiveWordConfig(@RequestParam("id") Long id) {
        AiSensitiveWordConfigDO config = sensitiveWordConfigService.getSensitiveWordConfig(id);
        return success(BeanUtils.toBean(config, AiSensitiveWordConfigRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得敏感词配置分页")
    @PreAuthorize("@ss.hasPermission('ai1:sensitive-word-config:query')")
    public CommonResult<PageResult<AiSensitiveWordConfigRespVO>> getSensitiveWordConfigPage(@Validated AiSensitiveWordConfigPageReqVO pageReqVO) {
        PageResult<AiSensitiveWordConfigDO> pageResult = sensitiveWordConfigService.getSensitiveWordConfigPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, AiSensitiveWordConfigRespVO.class));
    }

    // TODO @AI：通过字典；
    @GetMapping("/category-list")
    @Operation(summary = "获得敏感词配置的全部分类", description = "表单选择已有分类、列表筛选使用")
    @PreAuthorize("@ss.hasPermission('ai1:sensitive-word-config:query')")
    public CommonResult<List<String>> getSensitiveWordConfigCategoryList() {
        return success(sensitiveWordConfigService.getSensitiveWordConfigCategoryList());
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得已开启的敏感词配置精简列表", description = "Agent 表单选用敏感词配置使用，不返回敏感词")
    public CommonResult<List<AiSensitiveWordConfigRespVO>> getSensitiveWordConfigSimpleList() {
        return success(convertList(sensitiveWordConfigService.getEnabledSensitiveWordConfigList(), config -> new AiSensitiveWordConfigRespVO()
                .setId(config.getId()).setName(config.getName()).setCategory(config.getCategory())
                .setAction(config.getAction()).setStatus(config.getStatus())));
    }

}
