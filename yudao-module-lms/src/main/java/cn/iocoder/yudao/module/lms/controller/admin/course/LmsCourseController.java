package cn.iocoder.yudao.module.lms.controller.admin.course;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseOutlineSortReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseUpdateStatusReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseChapterService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.course.bo.LmsCoursePackageExportRespBO;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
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
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSetByFlatMap;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 课程")
@RestController
@RequestMapping("/lms/course")
@Validated
public class LmsCourseController {

    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsCourseChapterService courseChapterService;
    @Resource
    private LmsCategoryService categoryService;
    @Resource
    private LmsLecturerService lecturerService;
    @Resource
    private LmsEnrollmentService enrollmentService;

    @Resource
    private DeptApi deptApi;

    @GetMapping("/page")
    @Operation(summary = "查询课程分页")
    @PreAuthorize("@ss.hasPermission('lms:course:query')")
    public CommonResult<PageResult<LmsCourseRespVO>> getCoursePage(@Valid LmsCoursePageReqVO pageReqVO) {
        PageResult<LmsCourseDO> pageResult = courseService.getCoursePage(pageReqVO);
        return success(new PageResult<>(buildCourseList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询课程")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:course:query')")
    public CommonResult<LmsCourseRespVO> getCourse(@RequestParam("id") Long id) {
        LmsCourseDO course = courseService.getCourse(id);
        return success(buildCourse(course));
    }

    @PostMapping("/create")
    @Operation(summary = "新增课程")
    @PreAuthorize("@ss.hasPermission('lms:course:create')")
    public CommonResult<Long> createCourse(@Valid @RequestBody LmsCourseSaveReqVO createReqVO) {
        return success(courseService.createCourse(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新课程")
    @PreAuthorize("@ss.hasPermission('lms:course:update')")
    public CommonResult<Boolean> updateCourse(@Valid @RequestBody LmsCourseSaveReqVO updateReqVO) {
        courseService.updateCourse(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "发布或下架课程")
    @PreAuthorize("@ss.hasPermission('lms:course:publish')")
    public CommonResult<Boolean> updateCourseStatus(@Valid @RequestBody LmsCourseUpdateStatusReqVO updateReqVO) {
        courseService.updateCourseStatus(updateReqVO.getId(), updateReqVO.getStatus());
        return success(true);
    }

    @PostMapping("/copy")
    @Operation(summary = "复制课程")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:course:create')")
    public CommonResult<Long> copyCourse(@RequestParam("id") Long id) {
        return success(courseService.copyCourse(id));
    }

    @GetMapping("/export-package")
    @Operation(summary = "导出课程包", description = "ZIP 内仅包含 course.json：课程、附件与章节课时")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:course:query')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportCoursePackage(@RequestParam("id") Long id, HttpServletResponse response) throws IOException {
        LmsCoursePackageExportRespBO respBO = courseService.exportCoursePackage(id);
        ServletUtils.writeAttachment(response, respBO.getFileName(), respBO.getContent());
    }

    @PostMapping("/import-package")
    @Operation(summary = "导入课程包", description = "导入为新草稿；跨环境不存在或已停用的分类、讲师、可见部门会被忽略")
    @Parameter(name = "file", description = "课程包 ZIP 文件", required = true)
    @PreAuthorize("@ss.hasPermission('lms:course:create')")
    public CommonResult<Long> importCoursePackage(@RequestParam("file") MultipartFile file) throws IOException {
        return success(courseService.importCoursePackage(file.getInputStream()));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除课程")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:course:delete')")
    public CommonResult<Boolean> deleteCourse(@RequestParam("id") Long id) {
        courseService.deleteCourse(id);
        return success(true);
    }

    @PostMapping("/preview-enroll")
    @Operation(summary = "以学员视角试学课程", description = "已有试学选课时直接复用；草稿、已下架的课程也允许试学")
    @Parameter(name = "id", description = "课程编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:course:query')")
    public CommonResult<Long> previewEnrollCourse(@RequestParam("id") Long id) {
        return success(enrollmentService.joinCoursePreview(id, getLoginUserId()));
    }

    @PostMapping("/preview-reset")
    @Operation(summary = "重置学员视角试学进度")
    @Parameter(name = "id", description = "课程编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:course:query')")
    public CommonResult<Boolean> resetCoursePreview(@RequestParam("id") Long id) {
        enrollmentService.resetCoursePreview(id, getLoginUserId());
        return success(true);
    }

    @PutMapping("/update-outline-sort")
    @Operation(summary = "更新课程大纲排序")
    @PreAuthorize("@ss.hasPermission('lms:course:update')")
    public CommonResult<Boolean> updateOutlineSort(@Valid @RequestBody LmsCourseOutlineSortReqVO sortReqVO) {
        courseChapterService.updateOutlineSort(sortReqVO);
        return success(true);
    }

    // ========== VO 拼装 ==========

    private LmsCourseRespVO buildCourse(LmsCourseDO course) {
        if (course == null) {
            return null;
        }
        return buildCourseList(Collections.singletonList(course)).get(0);
    }

    private List<LmsCourseRespVO> buildCourseList(List<LmsCourseDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询分类、讲师与可见部门
        Map<Long, LmsCategoryDO> categoryMap = categoryService.getCategoryMap(
                convertSetByFlatMap(list, course -> CollUtil.emptyIfNull(course.getCategoryIds()).stream()));
        Map<Long, LmsLecturerDO> lecturerMap = lecturerService.getLecturerMap(
                convertSetByFlatMap(list, course -> CollUtil.emptyIfNull(course.getLecturerIds()).stream()));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(
                convertSetByFlatMap(list, course -> CollUtil.emptyIfNull(course.getDeptIds()).stream()));
        // 2. 拼接数据
        return BeanUtils.toBean(list, LmsCourseRespVO.class, respVO -> {
            List<LmsCategoryDO> categories = convertList(respVO.getCategoryIds(), categoryMap::get);
            respVO.setCategoryNames(convertList(categories, LmsCategoryDO::getName));
            List<LmsLecturerDO> lecturers = convertList(respVO.getLecturerIds(), lecturerMap::get);
            respVO.setLecturerIds(convertList(lecturers, LmsLecturerDO::getId))
                    .setLecturerNames(convertList(lecturers, LmsLecturerDO::getName));
            List<DeptRespDTO> depts = convertList(respVO.getDeptIds(), deptMap::get);
            respVO.setDeptNames(convertList(depts, DeptRespDTO::getName));
        });
    }

}
