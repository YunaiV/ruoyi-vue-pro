package cn.iocoder.yudao.module.lms.controller.admin.course;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.lesson.LmsCourseLessonPreviewRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.lesson.LmsCourseLessonRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.lesson.LmsCourseLessonSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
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

@Tag(name = "管理后台 - LMS 课时")
@RestController
@RequestMapping("/lms/course-lesson")
@Validated
public class LmsCourseLessonController {

    @Resource
    private LmsCourseLessonService courseLessonService;

    @GetMapping("/get")
    @Operation(summary = "获得课时", description = "用于编辑回显，包含讲师备注")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:course:update')")
    public CommonResult<LmsCourseLessonRespVO> getLesson(@RequestParam("id") Long id) {
        LmsCourseLessonDO lesson = courseLessonService.getLesson(id);
        return success(BeanUtils.toBean(lesson, LmsCourseLessonRespVO.class));
    }

    @PostMapping("/create")
    @Operation(summary = "创建课时")
    @PreAuthorize("@ss.hasPermission('lms:course:update')")
    public CommonResult<Long> createLesson(@Valid @RequestBody LmsCourseLessonSaveReqVO createReqVO) {
        return success(courseLessonService.createLesson(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新课时")
    @PreAuthorize("@ss.hasPermission('lms:course:update')")
    public CommonResult<Boolean> updateLesson(@Valid @RequestBody LmsCourseLessonSaveReqVO updateReqVO) {
        courseLessonService.updateLesson(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除课时")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:course:update')")
    public CommonResult<Boolean> deleteLesson(@RequestParam("id") Long id) {
        courseLessonService.deleteLesson(id);
        return success(true);
    }

    @GetMapping("/preview")
    @Operation(summary = "预览课时", description = "不产生学习记录，不包含讲师备注")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:course:query')")
    public CommonResult<LmsCourseLessonPreviewRespVO> previewLesson(@RequestParam("id") Long id) {
        LmsCourseLessonDO lesson = courseLessonService.getLesson(id);
        return success(BeanUtils.toBean(lesson, LmsCourseLessonPreviewRespVO.class));
    }

}
