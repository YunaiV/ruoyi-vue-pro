package cn.iocoder.yudao.module.lms.service.study;

import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditSummaryPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsCreditRecordDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsCreditRecordMapper;
import cn.iocoder.yudao.module.lms.enums.study.LmsCreditBizTypeEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link LmsCreditRecordServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(LmsCreditRecordServiceImpl.class)
public class LmsCreditRecordServiceImplTest extends BaseDbUnitTest {

    /**
     * 学员用户编号
     */
    private static final Long STUDENT_ID = 100L;
    /**
     * 另一学员用户编号
     */
    private static final Long OTHER_STUDENT_ID = 101L;
    /**
     * 课程编号
     */
    private static final Long COURSE_ID = 1L;
    /**
     * 完课时间
     */
    private static final LocalDateTime FINISH_TIME = LocalDateTime.of(2025, 12, 20, 10, 0);

    @Resource
    private LmsCreditRecordServiceImpl creditRecordService;

    @Resource
    private LmsCreditRecordMapper creditRecordMapper;

    @MockitoBean
    private LmsEnrollmentService enrollmentService;
    @MockitoBean
    private LmsCourseService courseService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;

    @BeforeEach
    public void setUp() {
        // mock 方法
        AdminUserRespDTO student = new AdminUserRespDTO().setId(STUDENT_ID).setDeptId(10L);
        when(adminUserApi.validateUser(eq(STUDENT_ID))).thenReturn(student);
        when(courseService.getCourse(eq(COURSE_ID))).thenReturn(new LmsCourseDO().setId(COURSE_ID)
                .setName("安全生产").setCredit(new BigDecimal("3")));
    }

    @Test
    public void testCreateCourseCreditRecord_oncePerYear() {
        // mock 方法：同一课程，自主选课与计划选课都在同一年完成
        LmsEnrollmentDO selfEnrollment = buildEnrollment(1L, LmsEnrollmentDO.PLAN_ID_NONE, LmsEnrollmentStatusEnum.FINISHED);
        LmsEnrollmentDO planEnrollment = buildEnrollment(2L, 1024L, LmsEnrollmentStatusEnum.FINISHED);
        when(enrollmentService.getEnrollment(eq(1L))).thenReturn(selfEnrollment);
        when(enrollmentService.getEnrollment(eq(2L))).thenReturn(planEnrollment);

        // 调用
        creditRecordService.createCourseCreditRecord(1L);
        creditRecordService.createCourseCreditRecord(1L);
        creditRecordService.createCourseCreditRecord(2L);
        // 断言：同一课程每年只入账一次
        assertEquals(1, creditRecordMapper.selectCount());
        LmsCreditRecordDO record = creditRecordMapper.selectByUserIdAndBizKey(STUDENT_ID,
                String.format(LmsCreditRecordDO.BIZ_KEY_COURSE_FORMAT, COURSE_ID, FINISH_TIME.getYear()));
        assertEquals(1L, record.getEnrollmentId());
        assertEquals(FINISH_TIME.getYear(), record.getCreditYear());
        assertEquals(0, new BigDecimal("3").compareTo(record.getCredit()));
    }

    @Test
    public void testCreateCourseCreditRecord_notFinished() {
        // mock 方法：未完课的选课
        LmsEnrollmentDO enrollment = buildEnrollment(1L, LmsEnrollmentDO.PLAN_ID_NONE, LmsEnrollmentStatusEnum.LEARNING);
        when(enrollmentService.getEnrollment(eq(1L))).thenReturn(enrollment);

        // 调用
        creditRecordService.createCourseCreditRecord(1L);
        // 断言：不入账
        assertEquals(0, creditRecordMapper.selectCount());
    }

    @Test
    public void testCreateManualCreditRecord_success() {
        // 准备参数
        LmsCreditRecordCreateReqVO reqVO = buildCreateReqVO("5");

        // 调用：多次调整相同的学分
        Long firstId = creditRecordService.createManualCreditRecord(reqVO);
        Long secondId = creditRecordService.createManualCreditRecord(reqVO);
        // 断言：分别入账，业务编号不同
        LmsCreditRecordDO first = creditRecordMapper.selectById(firstId);
        assertEquals(10L, first.getDeptId());
        assertEquals(0, new BigDecimal("5").compareTo(first.getCredit()));
        assertNotEquals(first.getBizKey(), creditRecordMapper.selectById(secondId).getBizKey());
    }

    @Test
    public void testCreateManualCreditRecord_negative() {
        // 准备参数
        LmsCreditRecordCreateReqVO reqVO = buildCreateReqVO("-5");

        // 调用
        Long id = creditRecordService.createManualCreditRecord(reqVO);
        // 断言：允许扣减学分
        LmsCreditRecordDO record = creditRecordMapper.selectById(id);
        assertEquals(0, new BigDecimal("-5").compareTo(record.getCredit()));
        assertEquals(LmsCreditBizTypeEnum.MANUAL.getType(), record.getBizType());
    }

    @Test
    public void testGetCreditSummaryPage() {
        // mock 数据：学员有两笔入账与一笔扣减，另一学员有一笔入账
        createCreditRecord(STUDENT_ID, 2025, "30");
        createCreditRecord(STUDENT_ID, 2025, "10");
        createCreditRecord(STUDENT_ID, 2025, "-10");
        createCreditRecord(OTHER_STUDENT_ID, 2025, "40");
        // mock 数据：年度不匹配
        createCreditRecord(STUDENT_ID, 2024, "50");
        // 准备参数
        LmsCreditSummaryPageReqVO reqVO = new LmsCreditSummaryPageReqVO().setCreditYear(2025);
        reqVO.setPageSize(1);

        // 调用：第一页
        PageResult<LmsCreditRecordDO> pageResult = creditRecordService.getCreditSummaryPage(reqVO);
        // 断言：总数为学员数，学分为当年的净值
        assertEquals(2, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertEquals(STUDENT_ID, pageResult.getList().get(0).getUserId());
        assertEquals(0, new BigDecimal("30").compareTo(pageResult.getList().get(0).getCredit()));

        // 准备参数：第二页
        reqVO.setPageNo(2);

        // 调用：第二页
        pageResult = creditRecordService.getCreditSummaryPage(reqVO);
        // 断言：另一学员的净值
        assertEquals(1, pageResult.getList().size());
        assertEquals(OTHER_STUDENT_ID, pageResult.getList().get(0).getUserId());
        assertEquals(0, new BigDecimal("40").compareTo(pageResult.getList().get(0).getCredit()));
    }

    private static LmsEnrollmentDO buildEnrollment(Long id, Long planId, LmsEnrollmentStatusEnum status) {
        return new LmsEnrollmentDO().setId(id).setUserId(STUDENT_ID).setDeptId(10L).setCourseId(COURSE_ID)
                .setPlanId(planId).setStatus(status.getStatus()).setFinishTime(FINISH_TIME);
    }

    private void createCreditRecord(Long userId, Integer creditYear, String credit) {
        creditRecordMapper.insert(new LmsCreditRecordDO().setUserId(userId).setDeptId(10L)
                .setBizType(LmsCreditBizTypeEnum.MANUAL.getType()).setBizKey("MANUAL:" + IdUtil.fastSimpleUUID())
                .setCredit(new BigDecimal(credit)).setCreditYear(creditYear).setGainTime(FINISH_TIME).setRemark("线下讲座"));
    }

    private static LmsCreditRecordCreateReqVO buildCreateReqVO(String credit) {
        return new LmsCreditRecordCreateReqVO().setUserId(STUDENT_ID).setCredit(new BigDecimal(credit))
                .setCreditYear(2025).setRemark("线下讲座");
    }

}
