package cn.iocoder.yudao.module.lms.controller.admin.course;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.category.LmsCategoryListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.category.LmsCategoryRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.category.LmsCategorySaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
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

@Tag(name = "管理后台 - LMS 课程分类")
@RestController
@RequestMapping("/lms/category")
@Validated
public class LmsCategoryController {

    @Resource
    private LmsCategoryService categoryService;

    @GetMapping("/list")
    @Operation(summary = "查询课程分类列表")
    @PreAuthorize("@ss.hasPermission('lms:category:query')")
    public CommonResult<List<LmsCategoryRespVO>> getCategoryList(@Valid LmsCategoryListReqVO listReqVO) {
        List<LmsCategoryDO> list = categoryService.getCategoryList(listReqVO);
        return success(BeanUtils.toBean(list, LmsCategoryRespVO.class));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询课程分类精简列表", description = "默认包含启用和停用的分类，可按状态筛选，主要用于前端的下拉选项")
    @Parameter(name = "status", description = "状态，参见 CommonStatusEnum 枚举，不传时返回全部", example = "0")
    public CommonResult<List<LmsCategoryRespVO>> getSimpleCategoryList(
            @RequestParam(value = "status", required = false) @InEnum(CommonStatusEnum.class) Integer status) {
        List<LmsCategoryDO> list = categoryService.getCategoryList(new LmsCategoryListReqVO().setStatus(status));
        return success(convertList(list, category -> new LmsCategoryRespVO().setId(category.getId())
                .setParentId(category.getParentId()).setName(category.getName())
                .setSort(category.getSort()).setStatus(category.getStatus())));
    }

    @GetMapping("/get")
    @Operation(summary = "查询课程分类")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:category:query')")
    public CommonResult<LmsCategoryRespVO> getCategory(@RequestParam("id") Long id) {
        LmsCategoryDO category = categoryService.getCategory(id);
        return success(BeanUtils.toBean(category, LmsCategoryRespVO.class));
    }

    @PostMapping("/create")
    @Operation(summary = "新增课程分类")
    @PreAuthorize("@ss.hasPermission('lms:category:create')")
    public CommonResult<Long> createCategory(@Valid @RequestBody LmsCategorySaveReqVO createReqVO) {
        return success(categoryService.createCategory(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新课程分类")
    @PreAuthorize("@ss.hasPermission('lms:category:update')")
    public CommonResult<Boolean> updateCategory(@Valid @RequestBody LmsCategorySaveReqVO updateReqVO) {
        categoryService.updateCategory(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除课程分类")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:category:delete')")
    public CommonResult<Boolean> deleteCategory(@RequestParam("id") Long id) {
        categoryService.deleteCategory(id);
        return success(true);
    }

}
