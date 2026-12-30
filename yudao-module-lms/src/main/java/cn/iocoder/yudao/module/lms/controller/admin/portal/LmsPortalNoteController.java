package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.note.LmsPortalNoteCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.note.LmsPortalNoteListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.note.LmsPortalNoteRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.note.LmsPortalNoteUpdateReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonNoteDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.study.LmsLessonNoteService;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 学习中心个人笔记")
@RestController
@RequestMapping("/lms/portal/note")
@Validated
public class LmsPortalNoteController {

    @Resource
    private LmsLessonNoteService lessonNoteService;
    @Resource
    private LmsCourseLessonService courseLessonService;

    @GetMapping("/list")
    @Operation(summary = "查询我的课程笔记列表")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-home:query', 'lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<List<LmsPortalNoteRespVO>> getLessonNoteList(@Valid LmsPortalNoteListReqVO listReqVO) {
        List<LmsLessonNoteDO> list = lessonNoteService.getLessonNoteList(getLoginUserId(),
                listReqVO.getCourseId(), listReqVO.getLessonId());
        return success(buildLessonNoteList(list));
    }

    @PostMapping("/create")
    @Operation(summary = "新增学习笔记", description = "支持普通笔记、音视频时间点笔记与图文划词高亮批注")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-home:query', 'lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<Long> createLessonNote(@Valid @RequestBody LmsPortalNoteCreateReqVO createReqVO) {
        return success(lessonNoteService.createLessonNote(createReqVO, getLoginUserId()));
    }

    @PutMapping("/update")
    @Operation(summary = "修改学习笔记")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-home:query', 'lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<Boolean> updateLessonNote(@Valid @RequestBody LmsPortalNoteUpdateReqVO updateReqVO) {
        lessonNoteService.updateLessonNote(updateReqVO, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除学习笔记")
    @Parameter(name = "id", description = "笔记编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-home:query', 'lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<Boolean> deleteLessonNote(@RequestParam("id") Long id) {
        lessonNoteService.deleteLessonNote(id, getLoginUserId());
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<LmsPortalNoteRespVO> buildLessonNoteList(List<LmsLessonNoteDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询课时
        Map<Long, LmsCourseLessonDO> lessonMap = courseLessonService.getLessonMap(convertSet(list, LmsLessonNoteDO::getLessonId));
        // 2. 拼接课时名称
        return BeanUtils.toBean(list, LmsPortalNoteRespVO.class, note ->
                MapUtils.findAndThen(lessonMap, note.getLessonId(), lesson -> note.setLessonName(lesson.getName())));
    }

}
