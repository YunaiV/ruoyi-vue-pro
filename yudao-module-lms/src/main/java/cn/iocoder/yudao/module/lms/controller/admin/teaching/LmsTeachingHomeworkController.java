package cn.iocoder.yudao.module.lms.controller.admin.teaching;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsHomeworkRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkApproveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkDetailRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkRejectReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsHomeworkRecordDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.teaching.LmsHomeworkService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 作业批改")
@RestController
@RequestMapping("/lms/teaching/homework")
@Validated
public class LmsTeachingHomeworkController {

    @Resource
    private LmsHomeworkService homeworkService;
    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsCourseLessonService courseLessonService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @GetMapping("/page")
    @Operation(summary = "查询作业批改分页", description = "默认只查询本人课程的最新一轮提交")
    @PreAuthorize("@ss.hasPermission('lms:teaching-homework:query')")
    public CommonResult<PageResult<LmsHomeworkRespVO>> getHomeworkPage(@Valid LmsTeachingHomeworkPageReqVO pageReqVO) {
        PageResult<LmsHomeworkRecordDO> pageResult = homeworkService.getHomeworkPage(pageReqVO, getLoginUserId());
        return success(new PageResult<>(buildHomeworkList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询作业详情与历史提交")
    @Parameter(name = "id", description = "作业记录编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:teaching-homework:query')")
    public CommonResult<LmsTeachingHomeworkDetailRespVO> getHomework(@RequestParam("id") Long id) {
        LmsHomeworkRecordDO homework = homeworkService.getHomework(id, getLoginUserId());
        List<LmsHomeworkRecordDO> homeworks = homeworkService.getHomeworkListByLessonRecordId(homework.getLessonRecordId());
        List<LmsHomeworkRespVO> histories = buildHomeworkList(homeworks);
        LmsCourseLessonDO lesson = courseLessonService.getLesson(homework.getLessonId());
        return success(new LmsTeachingHomeworkDetailRespVO()
                .setHomework(findFirst(histories, history -> history.getId().equals(id)))
                .setHistories(histories)
                .setCompleteOnSubmit(lesson != null && Boolean.TRUE.equals(lesson.getCompleteOnSubmit())));
    }

    @PutMapping("/approve")
    @Operation(summary = "批改通过")
    @PreAuthorize("@ss.hasPermission('lms:teaching-homework:grade')")
    public CommonResult<Boolean> approveHomework(@Valid @RequestBody LmsTeachingHomeworkApproveReqVO approveReqVO) {
        homeworkService.approveHomework(approveReqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/reject")
    @Operation(summary = "退回重交")
    @PreAuthorize("@ss.hasPermission('lms:teaching-homework:grade')")
    public CommonResult<Boolean> rejectHomework(@Valid @RequestBody LmsTeachingHomeworkRejectReqVO rejectReqVO) {
        homeworkService.rejectHomework(rejectReqVO, getLoginUserId());
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<LmsHomeworkRespVO> buildHomeworkList(List<LmsHomeworkRecordDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询课程、课时、用户与部门
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(list, LmsHomeworkRecordDO::getCourseId));
        Map<Long, LmsCourseLessonDO> lessonMap = courseLessonService.getLessonMap(convertSet(list, LmsHomeworkRecordDO::getLessonId));
        Set<Long> userIds = convertSet(list, LmsHomeworkRecordDO::getUserId);
        userIds.addAll(convertSet(list, LmsHomeworkRecordDO::getGraderUserId));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(userMap.values(), AdminUserRespDTO::getDeptId));

        // 2. 拼接数据
        return convertList(list, homework -> {
            LmsHomeworkRespVO respVO = BeanUtils.toBean(homework, LmsHomeworkRespVO.class)
                    .setAttachments(BeanUtils.toBean(homework.getAttachments(), LmsFileRespVO.class));
            MapUtils.findAndThen(courseMap, homework.getCourseId(), course -> respVO.setCourseName(course.getName()));
            MapUtils.findAndThen(lessonMap, homework.getLessonId(), lesson -> respVO.setLessonName(lesson.getName()));
            MapUtils.findAndThen(userMap, homework.getGraderUserId(), user -> respVO.setGraderNickname(user.getNickname()));
            MapUtils.findAndThen(userMap, homework.getUserId(), user -> {
                respVO.setNickname(user.getNickname());
                MapUtils.findAndThen(deptMap, user.getDeptId(), dept -> respVO.setDeptName(dept.getName()));
            });
            return respVO;
        });
    }

}
