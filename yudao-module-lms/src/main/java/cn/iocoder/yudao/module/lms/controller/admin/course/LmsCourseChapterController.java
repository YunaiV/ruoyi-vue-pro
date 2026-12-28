package cn.iocoder.yudao.module.lms.controller.admin.course;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.chapter.LmsCourseChapterListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.chapter.LmsCourseChapterRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.chapter.LmsCourseChapterSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.lesson.LmsCourseLessonSimpleRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseOutlineService;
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

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;

@Tag(name = "管理后台 - LMS 课程章节")
@RestController
@RequestMapping("/lms/course-chapter")
@Validated
public class LmsCourseChapterController {

    @Resource
    private LmsCourseOutlineService courseOutlineService;

    @GetMapping("/list")
    @Operation(summary = "获得课程大纲", description = "包含章节与课时摘要，不包含讲师备注")
    @PreAuthorize("@ss.hasPermission('lms:course:query')")
    public CommonResult<List<LmsCourseChapterRespVO>> getChapterList(@Valid LmsCourseChapterListReqVO listReqVO) {
        Long courseId = listReqVO.getCourseId();
        // TODO @AI：convertMultiMap(
        //                courseOutlineService.getLessonList(courseId), LmsCourseLessonDO::getChapterId) 是不是有个 default 的；这个方便点；
        Map<Long, List<LmsCourseLessonDO>> lessonMap = convertMultiMap(
                courseOutlineService.getLessonList(courseId), LmsCourseLessonDO::getChapterId);
        return success(BeanUtils.toBean(courseOutlineService.getChapterList(courseId), LmsCourseChapterRespVO.class, chapter ->
                chapter.setLessons(BeanUtils.toBean(lessonMap.getOrDefault(chapter.getId(), Collections.emptyList()), LmsCourseLessonSimpleRespVO.class))));
    }

    @PostMapping("/create")
    @Operation(summary = "创建课程章节")
    @PreAuthorize("@ss.hasPermission('lms:course:update')")
    public CommonResult<Long> createChapter(@Valid @RequestBody LmsCourseChapterSaveReqVO createReqVO) {
        return success(courseOutlineService.createChapter(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新课程章节")
    @PreAuthorize("@ss.hasPermission('lms:course:update')")
    public CommonResult<Boolean> updateChapter(@Valid @RequestBody LmsCourseChapterSaveReqVO updateReqVO) {
        courseOutlineService.updateChapter(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除课程章节")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:course:update')")
    public CommonResult<Boolean> deleteChapter(@RequestParam("id") Long id) {
        courseOutlineService.deleteChapter(id);
        return success(true);
    }

}
