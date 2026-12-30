package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalAttachmentDownloadReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalHeartbeatReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalHeartbeatRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalLearnRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalLessonCompleteReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalLessonRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentIdReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonRecordDO;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.LmsLearnService;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsLearnRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsLessonAccessRespBO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 学习中心课时学习")
@RestController
@RequestMapping("/lms/portal/learn")
@Validated
public class LmsPortalLearnController {

    @Resource
    private LmsLearnService learnService;
    @Resource
    private LmsEnrollmentService enrollmentService;
    @Resource
    private LmsCertificateService certificateService;

    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/get")
    @Operation(summary = "查询选课学习详情")
    @Parameter(name = "id", description = "选课编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query', 'lms:course:query')")
    public CommonResult<LmsPortalLearnRespVO> getLearn(@RequestParam("id") Long id) {
        LmsLearnRespBO learn = learnService.getLearn(id, getLoginUserId());
        return success(buildLearn(learn));
    }

    @GetMapping("/get-lesson")
    @Operation(summary = "查询课时详情")
    @Parameters({
            @Parameter(name = "enrollmentId", description = "选课编号", required = true, example = "1024"),
            @Parameter(name = "lessonId", description = "课时编号", required = true, example = "1024")
    })
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query', 'lms:course:query')")
    public CommonResult<LmsPortalLessonRespVO> getLesson(@RequestParam("enrollmentId") Long enrollmentId,
                                                         @RequestParam("lessonId") Long lessonId) {
        LmsLessonAccessRespBO access = learnService.validateLessonAccess(enrollmentId, lessonId, getLoginUserId());
        return success(buildLesson(access));
    }

    @PostMapping("/heartbeat")
    @Operation(summary = "上报课时学习进度", description = "支持音视频与 PDF、图文、外链课时；PDF 的播放位置为页码")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query', 'lms:course:query')")
    public CommonResult<LmsPortalHeartbeatRespVO> heartbeat(@Valid @RequestBody LmsPortalHeartbeatReqVO heartbeatReqVO) {
        LmsLessonAccessRespBO access = learnService.heartbeat(heartbeatReqVO, getLoginUserId());
        return success(buildHeartbeat(access));
    }

    @PostMapping("/complete")
    @Operation(summary = "申请课时完课", description = "只支持 PDF、图文与外链课时；设置了最低停留时长时，需累计停留达标")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query', 'lms:course:query')")
    public CommonResult<Boolean> completeLesson(@Valid @RequestBody LmsPortalLessonCompleteReqVO reqVO) {
        learnService.completeLesson(reqVO.getEnrollmentId(), reqVO.getLessonId(), getLoginUserId());
        return success(true);
    }

    @PostMapping("/record-attachment-download")
    @Operation(summary = "记录课程附件下载日志")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query', 'lms:course:query')")
    public CommonResult<Boolean> recordAttachmentDownload(@Valid @RequestBody LmsPortalAttachmentDownloadReqVO reqVO) {
        learnService.recordAttachmentDownload(reqVO.getEnrollmentId(), reqVO.getUrl(), getLoginUserId());
        return success(true);
    }

    @PutMapping("/acknowledge")
    @Operation(summary = "确认完课合规承诺", description = "课程开启合规承诺且已完成全部课时后可确认；重复确认直接返回")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query', 'lms:course:query')")
    public CommonResult<Boolean> acknowledgeEnrollment(@Valid @RequestBody LmsEnrollmentIdReqVO reqVO) {
        enrollmentService.acknowledgeEnrollment(reqVO.getId(), getLoginUserId());
        return success(true);
    }

    // ========== VO 拼装 ==========

    private LmsPortalLearnRespVO buildLearn(LmsLearnRespBO learn) {
        // 1.1 按章节分组课时，并索引学习记录
        LmsCourseDO course = learn.getCourse();
        LmsEnrollmentDO enrollment = learn.getEnrollment();
        Map<Long, List<LmsCourseLessonDO>> lessonMap = convertMultiMap(learn.getLessons(), LmsCourseLessonDO::getChapterId);
        Map<Long, LmsLessonRecordDO> recordMap = convertMap(learn.getRecords(), LmsLessonRecordDO::getLessonId);
        // 1.2 查询课程证书与签字核验人
        LmsCertificateDO certificate = certificateService.getCourseCertificateByEnrollmentId(enrollment.getId());
        AdminUserRespDTO signOffUser = enrollment.getSignOffUserId() == null ? null
                : adminUserApi.getUser(enrollment.getSignOffUserId());

        // 2. 拼接数据
        LmsPortalLearnRespVO respVO = BeanUtils.toBean(course, LmsPortalLearnRespVO.class);
        respVO.setEnrollmentId(enrollment.getId()).setPlanId(enrollment.getPlanId())
                .setCourseId(course.getId()).setCourseName(course.getName())
                .setStatus(enrollment.getStatus()).setProgress(enrollment.getProgress())
                .setLastLessonId(enrollment.getLastLessonId())
                .setEffectiveDuration(enrollment.getEffectiveDuration())
                .setFinishedLessonCount(enrollment.getFinishedLessonCount()).setLessonCount(course.getLessonCount())
                .setHasCertificate(certificate != null && Boolean.FALSE.equals(certificate.getRevoked()))
                .setAcknowledgeTime(enrollment.getAcknowledgeTime())
                .setSignOffUserNickname(signOffUser == null ? null : signOffUser.getNickname())
                .setSignOffTime(enrollment.getSignOffTime())
                .setPreview(LmsEnrollmentDO.PLAN_ID_PREVIEW.equals(enrollment.getPlanId()))
                .setAttachments(BeanUtils.toBean(course.getAttachments(), LmsFileRespVO.class))
                .setChapters(convertList(learn.getChapters(), chapter -> new LmsPortalLearnRespVO.Chapter()
                        .setId(chapter.getId()).setName(chapter.getName())
                        .setLessons(convertList(lessonMap.get(chapter.getId()), lesson -> {
                            LmsPortalLearnRespVO.Lesson lessonVO = BeanUtils.toBean(lesson, LmsPortalLearnRespVO.Lesson.class)
                                    .setProgress(BigDecimal.ZERO).setFinished(false)
                                    .setLocked(learn.getLockedLessonIds().contains(lesson.getId()));
                            MapUtils.findAndThen(recordMap, lesson.getId(), record ->
                                    lessonVO.setProgress(record.getProgress()).setFinished(record.getFinished()));
                            return lessonVO;
                        }))));
        return respVO;
    }

    private static LmsPortalLessonRespVO buildLesson(LmsLessonAccessRespBO access) {
        LmsPortalLessonRespVO respVO = BeanUtils.toBean(access.getLesson(), LmsPortalLessonRespVO.class);
        LmsLessonRecordDO record = access.getRecord();
        if (record == null) {
            respVO.setMaxWatchedPosition(0).setLastPosition(0).setEffectiveDuration(0)
                    .setProgress(BigDecimal.ZERO).setFinished(false);
            return respVO;
        }
        respVO.setMaxWatchedPosition(record.getMaxWatchedPosition()).setLastPosition(record.getLastPosition())
                .setEffectiveDuration(record.getEffectiveDuration())
                .setProgress(record.getProgress()).setFinished(record.getFinished());
        return respVO;
    }

    private static LmsPortalHeartbeatRespVO buildHeartbeat(LmsLessonAccessRespBO access) {
        LmsPortalHeartbeatRespVO respVO = BeanUtils.toBean(access.getRecord(), LmsPortalHeartbeatRespVO.class);
        respVO.setEnrollmentProgress(access.getEnrollment().getProgress())
                .setEnrollmentStatus(access.getEnrollment().getStatus());
        return respVO;
    }

}
