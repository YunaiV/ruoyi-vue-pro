package cn.iocoder.yudao.module.exam.controller.admin.category;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.controller.admin.category.vo.ExamCategoryListReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.category.vo.ExamCategoryRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.category.vo.ExamCategorySaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.category.vo.ExamCategoryUpdateStatusReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.enums.category.ExamCategoryTypeEnum;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryService;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

@Tag(name = "管理后台 - EXAM 考试分类")
@RestController
@RequestMapping("/exam/category")
@Validated
public class ExamCategoryController {

    @Resource
    private ExamCategoryService categoryService;

    @PostMapping("/create")
    @Operation(summary = "新增考试分类")
    @PreAuthorize("@ss.hasPermission('exam:category:create')")
    public CommonResult<Long> createCategory(@Valid @RequestBody ExamCategorySaveReqVO createReqVO) {
        return success(categoryService.createCategory(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新考试分类")
    @PreAuthorize("@ss.hasPermission('exam:category:update')")
    public CommonResult<Boolean> updateCategory(@Valid @RequestBody ExamCategorySaveReqVO updateReqVO) {
        categoryService.updateCategory(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "更新考试分类状态")
    @PreAuthorize("@ss.hasPermission('exam:category:update')")
    public CommonResult<Boolean> updateCategoryStatus(@Valid @RequestBody ExamCategoryUpdateStatusReqVO reqVO) {
        categoryService.updateCategoryStatus(reqVO.getId(), reqVO.getStatus());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除考试分类")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:category:delete')")
    public CommonResult<Boolean> deleteCategory(@RequestParam("id") Long id) {
        categoryService.deleteCategory(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询考试分类")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:category:query')")
    public CommonResult<ExamCategoryRespVO> getCategory(@RequestParam("id") Long id) {
        ExamCategoryDO category = categoryService.getCategory(id);
        return success(BeanUtils.toBean(category, ExamCategoryRespVO.class));
    }

    @GetMapping("/list")
    @Operation(summary = "查询考试分类列表")
    @PreAuthorize("@ss.hasPermission('exam:category:query')")
    public CommonResult<List<ExamCategoryRespVO>> getCategoryList(@Valid ExamCategoryListReqVO listReqVO) {
        List<ExamCategoryDO> list = categoryService.getCategoryList(listReqVO);
        Map<Long, Long> usedCountMap = categoryService.getCategoryUsedCountMap(
                listReqVO.getType(), convertList(list, ExamCategoryDO::getId));
        return success(BeanUtils.toBean(list, ExamCategoryRespVO.class,
                category -> category.setUsedCount(usedCountMap.getOrDefault(category.getId(), 0L))));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询考试分类精简列表", description = "默认包含启用与停用的分类，主要用于前端下拉")
    @Parameter(name = "type", description = "类型；不传时，查询全部类型", example = "1")
    @Parameter(name = "status", description = "状态；传启用时，只返回自身与全部上级都启用的分类", example = "0")
    public CommonResult<List<ExamCategoryRespVO>> getSimpleCategoryList(
            @RequestParam(value = "type", required = false) @InEnum(ExamCategoryTypeEnum.class) Integer type,
            @RequestParam(value = "status", required = false) @InEnum(CommonStatusEnum.class) Integer status) {
        List<ExamCategoryDO> list = categoryService.getSimpleCategoryList(type, status);
        return success(convertList(list, category -> new ExamCategoryRespVO().setId(category.getId())
                .setParentId(category.getParentId()).setName(category.getName()).setStatus(category.getStatus())));
    }

}
