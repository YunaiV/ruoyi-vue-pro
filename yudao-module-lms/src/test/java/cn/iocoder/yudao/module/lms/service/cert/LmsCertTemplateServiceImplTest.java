package cn.iocoder.yudao.module.lms.service.cert;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.lms.controller.admin.cert.vo.template.LmsCertTemplateListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.cert.vo.template.LmsCertTemplateSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.cert.LmsCertTemplateDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.mysql.cert.LmsCertTemplateMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScopeTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link LmsCertTemplateServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(LmsCertTemplateServiceImpl.class)
public class LmsCertTemplateServiceImplTest extends BaseDbUnitTest {

    @Resource
    private LmsCertTemplateService certTemplateService;

    @Resource
    private LmsCertTemplateMapper certTemplateMapper;
    @Resource
    private LmsCourseMapper courseMapper;
    @Resource
    private LmsPlanMapper planMapper;

    @MockitoBean
    private LmsCertificatePdfRenderer certificatePdfRenderer;
    @MockitoBean
    private FileApi fileApi;

    @Test
    public void testCreateCertTemplate_success() {
        // 准备参数：带上编号，验证新增时忽略
        LmsCertTemplateSaveReqVO reqVO = buildSaveReqVO();
        reqVO.setId(1024L);
        // mock 方法
        when(fileApi.getFileContentByUrl(eq(reqVO.getLogoUrl()), anyLong())).thenReturn(new byte[]{1});

        // 调用
        Long id = certTemplateService.createCertTemplate(reqVO);
        // 断言
        assertNotEquals(1024L, id);
        LmsCertTemplateDO template = certTemplateService.getCertTemplate(id);
        assertEquals("安全培训证书", template.getName());
        assertEquals("结业证书", template.getTitle());
        assertEquals(reqVO.getLogoUrl(), template.getLogoUrl());
        assertNull(template.getSealUrl());
    }

    @Test
    public void testCreateCertTemplate_imageNotExists() {
        // 准备参数
        LmsCertTemplateSaveReqVO reqVO = buildSaveReqVO();

        // 调用，并断言异常
        assertServiceException(() -> certTemplateService.createCertTemplate(reqVO), FILE_NOT_EXISTS);
        // 断言：没有保存模板
        assertEquals(0, certTemplateMapper.selectCount());
    }

    @Test
    public void testUpdateCertTemplate_success() {
        // mock 数据
        LmsCertTemplateDO template = createCertTemplate();
        certTemplateMapper.updateById(new LmsCertTemplateDO().setId(template.getId())
                .setLogoUrl("http://files.test/20261226/old.png").setSignerName("张三"));
        // 准备参数：清空图片与签发人
        LmsCertTemplateSaveReqVO reqVO = buildSaveReqVO();
        reqVO.setId(template.getId());
        reqVO.setLogoUrl("");

        // 调用
        certTemplateService.updateCertTemplate(reqVO);
        // 断言
        LmsCertTemplateDO dbTemplate = certTemplateMapper.selectById(template.getId());
        assertEquals("安全培训证书", dbTemplate.getName());
        assertEquals("芋道科技", dbTemplate.getIssuerName());
        assertNull(dbTemplate.getLogoUrl());
        assertNull(dbTemplate.getSignerName());
    }

    @Test
    public void testUpdateCertTemplate_notExists() {
        // 准备参数
        LmsCertTemplateSaveReqVO reqVO = buildSaveReqVO();
        reqVO.setId(1024L);

        // 调用，并断言异常
        assertServiceException(() -> certTemplateService.updateCertTemplate(reqVO), CERT_TEMPLATE_NOT_EXISTS);
    }

    @Test
    public void testDeleteCertTemplate_success() {
        // mock 数据
        Long id = createCertTemplate().getId();
        Long otherId = createCertTemplate().getId();

        // 调用
        certTemplateService.deleteCertTemplate(id);
        // 断言：只删除指定的模板
        assertNull(certTemplateMapper.selectById(id));
        assertNotNull(certTemplateMapper.selectById(otherId));
        // 断言：不存在时报错
        assertServiceException(() -> certTemplateService.deleteCertTemplate(id), CERT_TEMPLATE_NOT_EXISTS);
    }

    @Test
    public void testDeleteCertTemplate_used() {
        // mock 数据：分别被课程、培训计划使用
        Long courseTemplateId = createCertTemplate().getId();
        LmsCourseDO course = createCourse(new LmsCourseDO().setCertificateTemplateId(courseTemplateId));
        Long planTemplateId = createCertTemplate().getId();
        createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.DRAFT.getStatus()).setCertificateTemplateId(planTemplateId));

        // 调用，并断言异常
        assertServiceException(() -> certTemplateService.deleteCertTemplate(courseTemplateId), CERT_TEMPLATE_USED_BY_COURSE);
        assertServiceException(() -> certTemplateService.deleteCertTemplate(planTemplateId), CERT_TEMPLATE_USED_BY_PLAN);

        // 调用，并断言：课程删除后，不再占用模板
        courseMapper.deleteById(course.getId());
        certTemplateService.deleteCertTemplate(courseTemplateId);
        assertNull(certTemplateMapper.selectById(courseTemplateId));
    }

    @Test
    public void testGetCertTemplateList() {
        // 准备参数
        LmsCertTemplateListReqVO reqVO = new LmsCertTemplateListReqVO();

        // 调用，并断言：没有模板时返回空列表，且不写入数据
        assertTrue(certTemplateService.getCertTemplateList(reqVO).isEmpty());
        assertEquals(0, certTemplateMapper.selectCount());

        // mock 数据
        Long firstId = createCertTemplate().getId();
        Long secondId = createCertTemplate().getId();
        certTemplateMapper.updateById(new LmsCertTemplateDO().setId(secondId).setName("消防演练证书"));
        // 调用，并断言：新增的排在前面
        assertEquals(Arrays.asList(secondId, firstId),
                convertList(certTemplateService.getCertTemplateList(reqVO), LmsCertTemplateDO::getId));

        // 调用，并断言：按名称模糊查询
        reqVO.setName("消防");
        assertEquals(Collections.singletonList(secondId),
                convertList(certTemplateService.getCertTemplateList(reqVO), LmsCertTemplateDO::getId));
    }

    @Test
    public void testPreviewCertTemplate() {
        // 准备参数
        LmsCertTemplateSaveReqVO reqVO = buildSaveReqVO();
        reqVO.setLogoUrl(null);
        // mock 方法
        when(certificatePdfRenderer.render(any(), anyString())).thenReturn(new byte[]{1});

        // 调用，并断言：只预览，不写入数据
        assertArrayEquals(new byte[]{1}, certTemplateService.previewCertTemplate(reqVO));
        assertEquals(0, certTemplateMapper.selectCount());
    }

    private LmsCertTemplateDO createCertTemplate() {
        LmsCertTemplateDO template = new LmsCertTemplateDO().setName("通用培训模板")
                .setTitle("培训证书").setContent("{userName} 已完成 {sourceTitle}").setIssuerName("培训中心");
        certTemplateMapper.insert(template);
        return template;
    }

    private LmsCourseDO createCourse(LmsCourseDO course) {
        courseMapper.insert(course.setName("安全生产").setCategoryId(1L)
                .setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus()));
        return course;
    }

    private void createPlan(LmsPlanDO plan) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        planMapper.insert(plan.setName("新员工培训").setOwnerUserId(1L).setDeptId(10L)
                .setStartTime(now.minusDays(1)).setEndTime(now.plusDays(7))
                .setScopeType(LmsPlanScopeTypeEnum.USER.getType()).setJoinMode(LmsPlanJoinModeEnum.ASSIGN.getMode()));
    }

    private static LmsCertTemplateSaveReqVO buildSaveReqVO() {
        LmsCertTemplateSaveReqVO reqVO = new LmsCertTemplateSaveReqVO();
        reqVO.setName("安全培训证书");
        reqVO.setTitle("结业证书");
        reqVO.setContent("{userName} 已完成 {courseName}");
        reqVO.setIssuerName("芋道科技");
        reqVO.setLogoUrl("http://files.test/20261226/logo.png");
        return reqVO;
    }

}
