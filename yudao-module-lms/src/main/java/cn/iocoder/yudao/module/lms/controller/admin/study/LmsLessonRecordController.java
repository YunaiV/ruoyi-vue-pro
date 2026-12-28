package cn.iocoder.yudao.module.lms.controller.admin.study;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordVerifyReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonRecordDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.LmsLearnService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 课时学习记录")
@RestController
@RequestMapping("/lms/lesson-record")
@Validated
public class LmsLessonRecordController {

    @Resource
    private LmsLearnService learnService;
    @Resource
    private LmsEnrollmentService enrollmentService;
    @Resource
    private LmsCourseLessonService courseLessonService;

    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/list")
    @Operation(summary = "获得选课的课时学习明细", description = "包含还没有学习的课时")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:query')")
    public CommonResult<List<LmsLessonRecordRespVO>> getLessonRecordList(@Valid LmsLessonRecordListReqVO listReqVO) {
        // 1. 校验选课存在，查询学习记录与课时
        LmsEnrollmentDO enrollment = enrollmentService.validateEnrollmentExists(listReqVO.getEnrollmentId());
        List<LmsLessonRecordDO> records = learnService.getLessonRecordList(enrollment.getId());
        Map<Long, LmsLessonRecordDO> recordMap = convertMap(records, LmsLessonRecordDO::getLessonId);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(records, LmsLessonRecordDO::getVerifyUserId));
        List<LmsCourseLessonDO> lessons = courseLessonService.getLessonList(enrollment.getCourseId());

        // 2. 按大纲顺序拼接数据
        return success(convertList(lessons, lesson -> {
            LmsLessonRecordDO record = recordMap.get(lesson.getId());
            LmsLessonRecordRespVO respVO = new LmsLessonRecordRespVO();
            if (record != null) {
                BeanUtils.copyProperties(record, respVO);
                MapUtils.findAndThen(userMap, record.getVerifyUserId(), user -> respVO.setVerifyUserNickname(user.getNickname()));
            } else {
                respVO.setDuration(lesson.getDuration());
                respVO.setEffectiveDuration(0);
                respVO.setMaxWatchedPosition(0);
                respVO.setLastPosition(0);
                respVO.setProgress(BigDecimal.ZERO);
                respVO.setFinished(false);
            }
            respVO.setLessonId(lesson.getId());
            respVO.setLessonName(lesson.getName());
            respVO.setType(lesson.getType());
            return respVO;
        }));
    }

    @PutMapping("/verify")
    @Operation(summary = "人工核销课时")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:verify')")
    public CommonResult<Boolean> verifyLessonRecord(@Valid @RequestBody LmsLessonRecordVerifyReqVO verifyReqVO) {
        learnService.verifyLessonRecord(getLoginUserId(), verifyReqVO);
        return success(true);
    }

}
