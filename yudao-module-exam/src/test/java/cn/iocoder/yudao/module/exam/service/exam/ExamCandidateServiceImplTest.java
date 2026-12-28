package cn.iocoder.yudao.module.exam.service.exam;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificatePendingUserPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidatePageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.service.BaseExamServiceTest;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

/**
 * {@link ExamCandidateServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamCandidateServiceImplTest extends BaseExamServiceTest {

    @Resource
    private ExamCandidateService candidateService;

    @Test
    public void testCreateCandidateListByScope_dept() {
        // 准备参数：指定部门；默认参数中的用户编号，不会保留
        Long examinationId = createExam(false, exam -> exam.setScopeType(ExamScopeTypeEnum.DEPT.getType())
                .setScopeDeptIds(Collections.singletonList(10L)));

        // 调用
        ExamExaminationDO exam = examService.getExam(examinationId);
        // 断言
        assertEquals(Collections.singletonList(10L), exam.getScopeDeptIds());
        assertEquals(Collections.emptyList(), exam.getScopeUserIds());
        assertEquals(4, candidateService.getCandidateListByExaminationId(examinationId).size());
    }

    @Test
    public void testGetCandidatePage_nicknameAndDept() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        // mock 方法：B 调到部门 20
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(USER_ID_B);
        when(adminUserApi.getUserListByDeptIds(Collections.singleton(20L))).thenReturn(Collections.singletonList(user));

        // 调用，并断言：没有筛选条件；空白昵称等同于没有筛选条件
        assertEquals(2L, candidateService.getCandidatePage(buildPageReqVO(examinationId, null, null)).getTotal());
        assertEquals(2L, candidateService.getCandidatePage(buildPageReqVO(examinationId, " ", null)).getTotal());

        // 调用，并断言：按昵称
        PageResult<ExamCandidateDO> pageResult = candidateService.getCandidatePage(
                buildPageReqVO(examinationId, "用户101", null));
        assertEquals(1L, pageResult.getTotal());
        assertEquals(USER_ID_A, pageResult.getList().get(0).getUserId());

        // 调用，并断言：按部门，以用户当前的部门为准
        pageResult = candidateService.getCandidatePage(buildPageReqVO(examinationId, null, 20L));
        assertEquals(1L, pageResult.getTotal());
        assertEquals(USER_ID_B, pageResult.getList().get(0).getUserId());

        // 调用，并断言：昵称、部门同时满足
        assertEquals(1L, candidateService.getCandidatePage(buildPageReqVO(examinationId, "用户102", 20L)).getTotal());
        assertEquals(0L, candidateService.getCandidatePage(buildPageReqVO(examinationId, "用户101", 20L)).getTotal());
    }

    @Test
    public void testGetCandidatePage_noUser() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        // mock 方法：部门下没有用户
        when(adminUserApi.getUserListByDeptIds(anyCollection())).thenReturn(Collections.emptyList());

        // 调用，并断言：没有匹配的用户时返回空，不会忽略筛选条件
        assertEquals(0L, candidateService.getCandidatePage(buildPageReqVO(examinationId, "不存在", null)).getTotal());
        assertEquals(0L, candidateService.getCandidatePage(buildPageReqVO(examinationId, null, 30L)).getTotal());
    }

    private static ExamCandidatePageReqVO buildPageReqVO(Long examinationId, String nickname, Long deptId) {
        return new ExamCandidatePageReqVO().setExaminationId(examinationId).setNickname(nickname).setDeptId(deptId);
    }

    @Test
    public void testGetCandidatePageByNoCertificate_nickname() {
        // 准备参数：A、B 都及格，且没有证书
        Long examinationId = createExam(false, exam -> {});
        submitAnswer(examinationId, USER_ID_A, false);
        submitAnswer(examinationId, USER_ID_B, false);
        ExamCertificatePendingUserPageReqVO reqVO = new ExamCertificatePendingUserPageReqVO()
                .setExaminationId(examinationId);

        // 调用，并断言
        assertEquals(2L, candidateService.getCandidatePageByNoCertificate(reqVO).getTotal());
        PageResult<ExamCandidateDO> pageResult = candidateService.getCandidatePageByNoCertificate(
                reqVO.setNickname("用户102"));
        assertEquals(1L, pageResult.getTotal());
        assertEquals(USER_ID_B, pageResult.getList().get(0).getUserId());
        assertEquals(0L, candidateService.getCandidatePageByNoCertificate(reqVO.setNickname("不存在")).getTotal());
    }

}
