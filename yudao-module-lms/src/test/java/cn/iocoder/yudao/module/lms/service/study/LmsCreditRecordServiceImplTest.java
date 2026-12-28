package cn.iocoder.yudao.module.lms.service.study;

import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditSummaryPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditSummaryRespVO;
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

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.CREDIT_RECORD_CREDIT_ZERO;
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

    private static final Long STUDENT_ID = 100L;
    private static final Long OTHER_STUDENT_ID = 101L;
    private static final Long COURSE_ID = 1L;

    @Resource
    private LmsCreditRecordService creditRecordService;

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
        AdminUserRespDTO student = new AdminUserRespDTO();
        student.setId(STUDENT_ID);
        student.setDeptId(10L);
        when(adminUserApi.validateUser(eq(STUDENT_ID))).thenReturn(student);
        when(courseService.getCourse(eq(COURSE_ID))).thenReturn(new LmsCourseDO().setId(COURSE_ID)
                .setName("安全生产").setCredit(new BigDecimal("3")));
    }

    @Test
    public void testCreateCourseCreditRecord_oncePerYear() {
        // mock 方法：同一课程，自主选课与计划选课都在今年完成
        mockEnrollment(1L, LmsEnrollmentDO.PLAN_ID_NONE, LmsEnrollmentStatusEnum.FINISHED);
        mockEnrollment(2L, 1024L, LmsEnrollmentStatusEnum.FINISHED);

        // 调用
        creditRecordService.createCourseCreditRecord(1L);
        creditRecordService.createCourseCreditRecord(1L);
        creditRecordService.createCourseCreditRecord(2L);
        // 断言：同一课程每年只入账一次
        assertEquals(1, creditRecordMapper.selectCount());
        assertEquals(LocalDateTime.now().getYear(), creditRecordMapper.selectList().get(0).getCreditYear());
    }

    @Test
    public void testCreateCourseCreditRecord_notFinished() {
        // mock 方法
        mockEnrollment(1L, LmsEnrollmentDO.PLAN_ID_NONE, LmsEnrollmentStatusEnum.LEARNING);

        // 调用，并断言：未完课不入账
        creditRecordService.createCourseCreditRecord(1L);
        assertEquals(0, creditRecordMapper.selectCount());
    }

    @Test
    public void testCreateManualCreditRecord() {
        // 准备参数
        LmsCreditRecordCreateReqVO reqVO = buildCreateReqVO();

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
        LmsCreditRecordCreateReqVO reqVO = buildCreateReqVO();
        reqVO.setCredit(new BigDecimal("-5"));

        // 调用，并断言：允许扣减学分
        Long id = creditRecordService.createManualCreditRecord(reqVO);
        LmsCreditRecordDO record = creditRecordMapper.selectById(id);
        assertEquals(0, new BigDecimal("-5").compareTo(record.getCredit()));
        assertEquals(LmsCreditBizTypeEnum.MANUAL.getType(), record.getBizType());
    }

    @Test
    public void testCreateManualCreditRecord_zero() {
        // 准备参数
        LmsCreditRecordCreateReqVO reqVO = buildCreateReqVO();
        reqVO.setCredit(new BigDecimal("0.00"));

        // 调用，并断言异常
        assertServiceException(() -> creditRecordService.createManualCreditRecord(reqVO), CREDIT_RECORD_CREDIT_ZERO);
        assertEquals(0, creditRecordMapper.selectCount());
    }

    @Test
    public void testGetCreditSummaryPage() {
        // mock 数据：学员有两笔入账与一笔扣减，另一学员有一笔入账
        createCreditRecord(STUDENT_ID, 2025, "30");
        createCreditRecord(STUDENT_ID, 2025, "10");
        createCreditRecord(STUDENT_ID, 2025, "-10");
        createCreditRecord(STUDENT_ID, 2024, "50"); // 年度不匹配
        createCreditRecord(OTHER_STUDENT_ID, 2025, "40");
        // 准备参数
        LmsCreditSummaryPageReqVO reqVO = new LmsCreditSummaryPageReqVO();
        reqVO.setCreditYear(2025);
        reqVO.setPageSize(1);

        // 调用：第一页
        PageResult<LmsCreditSummaryRespVO> pageResult = creditRecordService.getCreditSummaryPage(reqVO);
        // 断言：总数为学员数，学分为当年的净值
        assertEquals(2, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        LmsCreditSummaryRespVO summary = pageResult.getList().get(0);
        assertEquals(STUDENT_ID, summary.getUserId());
        assertEquals(0, new BigDecimal("30").compareTo(summary.getTotalCredit()));

        // 调用：第二页
        reqVO.setPageNo(2);
        summary = creditRecordService.getCreditSummaryPage(reqVO).getList().get(0);
        // 断言
        assertEquals(OTHER_STUDENT_ID, summary.getUserId());
        assertEquals(0, new BigDecimal("40").compareTo(summary.getTotalCredit()));
    }

    private void mockEnrollment(Long id, Long planId, LmsEnrollmentStatusEnum status) {
        when(enrollmentService.getEnrollment(eq(id))).thenReturn(new LmsEnrollmentDO().setId(id).setUserId(STUDENT_ID)
                .setDeptId(10L).setCourseId(COURSE_ID).setPlanId(planId).setStatus(status.getStatus())
                .setFinishTime(LocalDateTime.now()));
    }

    private void createCreditRecord(Long userId, Integer creditYear, String credit) {
        creditRecordMapper.insert(new LmsCreditRecordDO().setUserId(userId).setDeptId(10L)
                .setBizType(LmsCreditBizTypeEnum.MANUAL.getType()).setBizKey("MANUAL:" + IdUtil.fastSimpleUUID())
                .setCredit(new BigDecimal(credit)).setCreditYear(creditYear).setGainTime(LocalDateTime.now()).setRemark("线下讲座"));
    }

    private static LmsCreditRecordCreateReqVO buildCreateReqVO() {
        LmsCreditRecordCreateReqVO reqVO = new LmsCreditRecordCreateReqVO();
        reqVO.setUserId(STUDENT_ID);
        reqVO.setCredit(new BigDecimal("5"));
        reqVO.setCreditYear(2025);
        reqVO.setRemark("线下讲座");
        return reqVO;
    }

}
