package cn.iocoder.yudao.module.lms.service.study;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordRevokeReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsCreditRecordDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsCreditRecordMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsEnrollmentMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.framework.lms.config.LmsConfiguration;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link LmsCreditRecordServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsCreditRecordServiceImpl.class, LmsConfiguration.class})
public class LmsCreditRecordServiceImplTest extends BaseDbUnitTest {

    private static final Long STUDENT_ID = 100L;

    @Resource
    private LmsCreditRecordService creditRecordService;

    @Resource
    private LmsCreditRecordMapper creditRecordMapper;
    @Resource
    private LmsCourseMapper courseMapper;
    @Resource
    private LmsEnrollmentMapper enrollmentMapper;

    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;

    @BeforeEach
    public void setUp() {
        // mock 方法
        AdminUserRespDTO student = new AdminUserRespDTO();
        student.setId(STUDENT_ID);
        student.setDeptId(10L);
        when(adminUserApi.validateUser(eq(STUDENT_ID))).thenReturn(student);
    }

    @Test
    public void testCreateCourseCreditRecord_oncePerYear() {
        // 准备：同一课程，自主选课与计划选课都在今年完成
        LmsCourseDO course = createCourse(new LmsCourseDO().setCredit(new BigDecimal("3")));
        LmsEnrollmentDO first = createFinishedEnrollment(course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        LmsEnrollmentDO second = createFinishedEnrollment(course.getId(), 1024L);

        // 调用
        creditRecordService.createCourseCreditRecord(first.getId());
        creditRecordService.createCourseCreditRecord(first.getId());
        creditRecordService.createCourseCreditRecord(second.getId());
        // 断言：同一课程每年只入账一次
        assertEquals(1, creditRecordMapper.selectCount());
        assertEquals(LocalDateTime.now().getYear(), creditRecordMapper.selectList().get(0).getCreditYear());
    }

    @Test
    public void testCreateCourseCreditRecord_notFinished() {
        LmsCourseDO course = createCourse(new LmsCourseDO().setCredit(new BigDecimal("3")));
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), 0L);

        creditRecordService.createCourseCreditRecord(enrollment.getId());
        assertEquals(0, creditRecordMapper.selectCount());
    }

    @Test
    public void testCreateManualCreditRecord() {
        LmsCreditRecordCreateReqVO reqVO = buildCreateReqVO();

        // 同一请求编号只入账一次
        creditRecordService.createManualCreditRecord(reqVO);
        assertServiceException(() -> creditRecordService.createManualCreditRecord(reqVO), CREDIT_RECORD_DUPLICATE);
        assertEquals(1, creditRecordMapper.selectCount());
    }

    @Test
    public void testRevokeCreditRecord() {
        Long id = creditRecordService.createManualCreditRecord(buildCreateReqVO());

        // 冲正：写入负流水，保留原流水
        Long reverseId = creditRecordService.revokeCreditRecord(buildRevokeReqVO(id));
        LmsCreditRecordDO reverse = creditRecordMapper.selectById(reverseId);
        assertEquals(0, new BigDecimal("-5").compareTo(reverse.getCredit()));
        assertEquals(2025, reverse.getCreditYear());
        assertEquals(Collections.singleton(id), creditRecordService.getRevokedCreditRecordIds(Arrays.asList(id, reverseId)));
        // 不允许重复冲正，也不允许冲正负流水
        assertServiceException(() -> creditRecordService.revokeCreditRecord(buildRevokeReqVO(id)), CREDIT_RECORD_REVOKED);
        assertServiceException(() -> creditRecordService.revokeCreditRecord(buildRevokeReqVO(reverseId)),
                CREDIT_RECORD_CANNOT_REVOKE);
    }

    @Test
    public void testGetAnnualCreditTarget() {
        // 调用，并断言：没有配置时，使用默认的年度目标学分
        assertEquals(0, new BigDecimal("40").compareTo(creditRecordService.getAnnualCreditTarget()));
    }

    private LmsCourseDO createCourse(LmsCourseDO course) {
        courseMapper.insert(course.setName("安全生产").setCategoryId(1L)
                .setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus()));
        return course;
    }

    private LmsEnrollmentDO createEnrollment(Long userId, Long courseId, Long planId) {
        LmsEnrollmentDO enrollment = new LmsEnrollmentDO().setUserId(userId).setDeptId(10L).setCourseId(courseId)
                .setPlanId(planId).setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus()).setProgress(BigDecimal.ZERO);
        enrollmentMapper.insert(enrollment);
        return enrollment;
    }

    private LmsEnrollmentDO createFinishedEnrollment(Long courseId, Long planId) {
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, courseId, planId);
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(enrollment.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()).setFinishTime(LocalDateTime.now()));
        return enrollment;
    }

    private static LmsCreditRecordCreateReqVO buildCreateReqVO() {
        LmsCreditRecordCreateReqVO reqVO = new LmsCreditRecordCreateReqVO();
        reqVO.setRequestId("3f0c8a3e-0001");
        reqVO.setUserId(STUDENT_ID);
        reqVO.setCredit(new BigDecimal("5"));
        reqVO.setCreditYear(2025);
        reqVO.setRemark("线下讲座");
        return reqVO;
    }

    private static LmsCreditRecordRevokeReqVO buildRevokeReqVO(Long id) {
        LmsCreditRecordRevokeReqVO reqVO = new LmsCreditRecordRevokeReqVO();
        reqVO.setId(id);
        reqVO.setReason("录入错误");
        return reqVO;
    }

}
