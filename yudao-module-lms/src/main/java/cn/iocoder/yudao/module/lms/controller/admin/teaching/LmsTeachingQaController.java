package cn.iocoder.yudao.module.lms.controller.admin.teaching;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsCourseQaRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaHideReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaReplyReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaTopReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsCourseQaDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.teaching.LmsCourseQaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 学员答疑")
@RestController
@RequestMapping("/lms/teaching/qa")
@Validated
public class LmsTeachingQaController {

    @Resource
    private LmsCourseQaService courseQaService;
    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsCourseLessonService courseLessonService;

    @GetMapping("/page")
    @Operation(summary = "获得学员答疑分页", description = "默认只查询本人课程")
    @PreAuthorize("@ss.hasPermission('lms:teaching-qa:query')")
    public CommonResult<PageResult<LmsCourseQaRespVO>> getQaPage(@Valid LmsTeachingQaPageReqVO pageReqVO) {
        // 1. 查询提问、课程与课时
        PageResult<LmsCourseQaDO> pageResult = courseQaService.getTeachingQaPage(getLoginUserId(), pageReqVO);
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(pageResult.getList(), LmsCourseQaDO::getCourseId));
        Map<Long, LmsCourseLessonDO> lessonMap = courseLessonService.getLessonMap(convertSet(pageResult.getList(), LmsCourseQaDO::getLessonId));

        // 2. 拼接数据
        List<LmsCourseQaRespVO> list = courseQaService.buildQaList(pageResult.getList());
        list.forEach(question -> {
            MapUtils.findAndThen(courseMap, question.getCourseId(), course -> question.setCourseName(course.getName()));
            MapUtils.findAndThen(lessonMap, question.getLessonId(), lesson -> question.setLessonName(lesson.getName()));
        });
        return success(new PageResult<>(list, pageResult.getTotal()));
    }

    @PostMapping("/reply")
    @Operation(summary = "回复提问")
    @PreAuthorize("@ss.hasPermission('lms:teaching-qa:reply')")
    public CommonResult<Long> replyQuestion(@Valid @RequestBody LmsTeachingQaReplyReqVO replyReqVO) {
        return success(courseQaService.replyQuestion(getLoginUserId(), replyReqVO));
    }

    @PutMapping("/update-top")
    @Operation(summary = "置顶或取消置顶提问")
    @PreAuthorize("@ss.hasPermission('lms:teaching-qa:manage')")
    public CommonResult<Boolean> updateQuestionTop(@Valid @RequestBody LmsTeachingQaTopReqVO topReqVO) {
        courseQaService.updateQuestionTop(getLoginUserId(), topReqVO);
        return success(true);
    }

    @PutMapping("/hide")
    @Operation(summary = "隐藏或恢复提问")
    @PreAuthorize("@ss.hasPermission('lms:teaching-qa:hide')")
    public CommonResult<Boolean> hideQuestion(@Valid @RequestBody LmsTeachingQaHideReqVO hideReqVO) {
        courseQaService.hideQuestion(getLoginUserId(), hideReqVO);
        return success(true);
    }

}
