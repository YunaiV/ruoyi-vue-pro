package cn.iocoder.yudao.module.survey.controller.admin.sensitiveword;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.number.NumberUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.survey.controller.admin.sensitiveword.vo.SurveySensitiveWordPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.sensitiveword.vo.SurveySensitiveWordRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.sensitiveword.vo.SurveySensitiveWordSaveReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.sensitiveword.SurveySensitiveWordDO;
import cn.iocoder.yudao.module.survey.service.sensitiveword.SurveySensitiveWordService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - SURVEY 敏感词")
@RestController
@RequestMapping("/survey/sensitive-word")
@Validated
public class SurveySensitiveWordController {

    @Resource
    private SurveySensitiveWordService sensitiveWordService;
    @Resource
    private AdminUserApi adminUserApi;

    @PostMapping("/create")
    @Operation(summary = "新增敏感词")
    @PreAuthorize("@ss.hasPermission('survey:sensitive-word:create')")
    public CommonResult<Long> createSensitiveWord(@Valid @RequestBody SurveySensitiveWordSaveReqVO createReqVO) {
        return success(sensitiveWordService.createSensitiveWord(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新敏感词")
    @PreAuthorize("@ss.hasPermission('survey:sensitive-word:update')")
    public CommonResult<Boolean> updateSensitiveWord(@Valid @RequestBody SurveySensitiveWordSaveReqVO updateReqVO) {
        sensitiveWordService.updateSensitiveWord(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除敏感词")
    @Parameter(name = "id", description = "敏感词编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:sensitive-word:delete')")
    public CommonResult<Boolean> deleteSensitiveWord(@RequestParam("id") Long id) {
        sensitiveWordService.deleteSensitiveWord(id);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除敏感词")
    @Parameter(name = "ids", description = "敏感词编号列表", required = true)
    @PreAuthorize("@ss.hasPermission('survey:sensitive-word:delete')")
    public CommonResult<Boolean> deleteSensitiveWordList(
            @RequestParam("ids")
            @Size(max = 100, message = "批量删除最多 100 条") List<Long> ids) {
        sensitiveWordService.deleteSensitiveWordList(ids);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询敏感词")
    @Parameter(name = "id", description = "敏感词编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:sensitive-word:query')")
    public CommonResult<SurveySensitiveWordRespVO> getSensitiveWord(@RequestParam("id") Long id) {
        SurveySensitiveWordDO sensitiveWord = sensitiveWordService.getSensitiveWord(id);
        return success(BeanUtils.toBean(sensitiveWord, SurveySensitiveWordRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "查询敏感词分页")
    @PreAuthorize("@ss.hasPermission('survey:sensitive-word:query')")
    public CommonResult<PageResult<SurveySensitiveWordRespVO>> getSensitiveWordPage(
            @Valid SurveySensitiveWordPageReqVO pageReqVO) {
        // 1. 分页查询
        PageResult<SurveySensitiveWordDO> pageResult = sensitiveWordService.getSensitiveWordPage(pageReqVO);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return success(PageResult.empty(pageResult.getTotal()));
        }
        // 2.1 批量查询创建人昵称
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(pageResult.getList(),
                word -> NumberUtils.parseLong(word.getCreator())));
        // 2.2 转换为 VO，填充创建人昵称
        return success(BeanUtils.toBean(pageResult, SurveySensitiveWordRespVO.class, vo ->
                MapUtils.findAndThen(userMap, NumberUtils.parseLong(vo.getCreator()),
                        user -> vo.setCreatorName(user.getNickname()))));
    }

}
