package cn.iocoder.yudao.module.lms.controller.admin.course;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.chapter.LmsCourseChapterListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.chapter.LmsCourseChapterRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.chapter.LmsCourseChapterSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.lesson.LmsCourseLessonRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseChapterService;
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

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

@Tag(name = "管理后台 - LMS 课程章节")
@RestController
@RequestMapping("/lms/course-chapter")
@Validated
public class LmsCourseChapterController {

    @Resource
    private LmsCourseChapterService courseChapterService;
    @Resource
    private LmsCourseLessonService courseLessonService;

    @GetMapping("/list")
    @Operation(summary = "查询课程大纲", description = "包含章节与课时摘要，不包含讲师备注")
    @PreAuthorize("@ss.hasPermission('lms:course:query')")
    public CommonResult<List<LmsCourseChapterRespVO>> getChapterList(@Valid LmsCourseChapterListReqVO listReqVO) {
        List<LmsCourseChapterDO> chapters = courseChapterService.getChapterListByCourseId(listReqVO.getCourseId());
        return success(buildChapterList(listReqVO.getCourseId(), chapters));
    }

    @GetMapping("/get")
    @Operation(summary = "查询课程章节")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:course:query')")
    public CommonResult<LmsCourseChapterRespVO> getChapter(@RequestParam("id") Long id) {
        LmsCourseChapterDO chapter = courseChapterService.getChapter(id);
        return success(BeanUtils.toBean(chapter, LmsCourseChapterRespVO.class));
    }

    @PostMapping("/create")
    @Operation(summary = "新增课程章节")
    @PreAuthorize("@ss.hasPermission('lms:course:update')")
    public CommonResult<Long> createChapter(@Valid @RequestBody LmsCourseChapterSaveReqVO createReqVO) {
        return success(courseChapterService.createChapter(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新课程章节")
    @PreAuthorize("@ss.hasPermission('lms:course:update')")
    public CommonResult<Boolean> updateChapter(@Valid @RequestBody LmsCourseChapterSaveReqVO updateReqVO) {
        courseChapterService.updateChapter(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除课程章节")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:course:update')")
    public CommonResult<Boolean> deleteChapter(@RequestParam("id") Long id) {
        courseChapterService.deleteChapter(id);
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<LmsCourseChapterRespVO> buildChapterList(Long courseId, List<LmsCourseChapterDO> chapters) {
        if (CollUtil.isEmpty(chapters)) {
            return Collections.emptyList();
        }
        // 1. 查询课时
        Map<Long, List<LmsCourseLessonDO>> lessonMap = courseLessonService.getLessonListMapByCourseId(courseId);
        // 2. 拼接数据；课时只返回摘要，不返回讲师备注与课时内容
        return BeanUtils.toBean(chapters, LmsCourseChapterRespVO.class, chapter ->
                chapter.setLessons(convertList(lessonMap.get(chapter.getId()), lesson -> new LmsCourseLessonRespVO()
                        .setId(lesson.getId()).setChapterId(lesson.getChapterId()).setName(lesson.getName())
                        .setType(lesson.getType()).setDuration(lesson.getDuration()).setSort(lesson.getSort())
                        .setPublished(lesson.getPublished()).setPreview(lesson.getPreview())
                        .setCompleteOnSubmit(lesson.getCompleteOnSubmit()))));
    }

}
