package cn.iocoder.yudao.module.lms.service.certificate;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.template.LmsCertificateTemplateListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.template.LmsCertificateTemplateSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateTemplateDO;
import cn.iocoder.yudao.module.lms.dal.mysql.certificate.LmsCertificateTemplateMapper;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link LmsCertificateTemplateServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(LmsCertificateTemplateServiceImpl.class)
public class LmsCertificateTemplateServiceImplTest extends BaseDbUnitTest {

    @Resource
    private LmsCertificateTemplateService certificateTemplateService;

    @Resource
    private LmsCertificateTemplateMapper certificateTemplateMapper;

    @MockitoBean
    private LmsCourseService courseService;
    @MockitoBean
    private LmsPlanService planService;

    @Test
    public void testCreateCertificateTemplate_success() {
        // 准备参数：带上编号，验证新增时忽略
        LmsCertificateTemplateSaveReqVO reqVO = buildSaveReqVO();
        reqVO.setId(1024L);

        // 调用
        Long id = certificateTemplateService.createCertificateTemplate(reqVO);
        // 断言
        assertNotEquals(1024L, id);
        LmsCertificateTemplateDO template = certificateTemplateService.getCertificateTemplate(id);
        assertEquals("安全培训证书", template.getName());
        assertEquals("结业证书", template.getTitle());
        assertEquals(reqVO.getLogoUrl(), template.getLogoUrl());
        assertNull(template.getSealUrl());
    }

    @Test
    public void testUpdateCertificateTemplate_success() {
        // mock 数据
        LmsCertificateTemplateDO template = createCertificateTemplate();
        certificateTemplateMapper.updateById(new LmsCertificateTemplateDO().setId(template.getId())
                .setLogoUrl("http://files.test/20261226/old.png").setSignerName("张三"));
        // 准备参数：清空图片与签发人
        LmsCertificateTemplateSaveReqVO reqVO = buildSaveReqVO();
        reqVO.setId(template.getId());
        reqVO.setLogoUrl("");

        // 调用
        certificateTemplateService.updateCertificateTemplate(reqVO);
        // 断言
        LmsCertificateTemplateDO dbTemplate = certificateTemplateMapper.selectById(template.getId());
        assertEquals("安全培训证书", dbTemplate.getName());
        assertEquals("芋道科技", dbTemplate.getIssuerName());
        assertEquals("", dbTemplate.getLogoUrl());
        assertNull(dbTemplate.getSignerName());
    }

    @Test
    public void testUpdateCertificateTemplate_notExists() {
        // 准备参数
        LmsCertificateTemplateSaveReqVO reqVO = buildSaveReqVO();
        reqVO.setId(1024L);

        // 调用，并断言异常
        assertServiceException(() -> certificateTemplateService.updateCertificateTemplate(reqVO), CERTIFICATE_TEMPLATE_NOT_EXISTS);
    }

    @Test
    public void testDeleteCertificateTemplate_success() {
        // mock 数据
        Long id = createCertificateTemplate().getId();
        Long otherId = createCertificateTemplate().getId();

        // 调用
        certificateTemplateService.deleteCertificateTemplate(id);
        // 断言：只删除指定的模板
        assertNull(certificateTemplateMapper.selectById(id));
        assertNotNull(certificateTemplateMapper.selectById(otherId));
        // 断言：不存在时报错
        assertServiceException(() -> certificateTemplateService.deleteCertificateTemplate(id), CERTIFICATE_TEMPLATE_NOT_EXISTS);
    }

    @Test
    public void testDeleteCertificateTemplate_used() {
        // mock 数据
        Long courseTemplateId = createCertificateTemplate().getId();
        Long planTemplateId = createCertificateTemplate().getId();
        // mock 方法：分别被课程、培训计划使用
        when(courseService.getCourseCountByCertificateTemplateId(eq(courseTemplateId))).thenReturn(1L);
        when(planService.getPlanCountByCertificateTemplateId(eq(planTemplateId))).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> certificateTemplateService.deleteCertificateTemplate(courseTemplateId), CERTIFICATE_TEMPLATE_USED_BY_COURSE);
        assertServiceException(() -> certificateTemplateService.deleteCertificateTemplate(planTemplateId), CERTIFICATE_TEMPLATE_USED_BY_PLAN);
        // 断言：没有删除模板
        assertEquals(2, certificateTemplateMapper.selectCount());
    }

    @Test
    public void testGetCertificateTemplateList() {
        // 准备参数
        LmsCertificateTemplateListReqVO reqVO = new LmsCertificateTemplateListReqVO();

        // 调用，并断言：没有模板时返回空列表，且不写入数据
        assertTrue(certificateTemplateService.getCertificateTemplateList(reqVO).isEmpty());
        assertEquals(0, certificateTemplateMapper.selectCount());

        // mock 数据
        Long firstId = createCertificateTemplate().getId();
        Long secondId = createCertificateTemplate().getId();
        certificateTemplateMapper.updateById(new LmsCertificateTemplateDO().setId(secondId).setName("消防演练证书"));
        // 调用，并断言：新增的排在前面
        assertEquals(Arrays.asList(secondId, firstId),
                convertList(certificateTemplateService.getCertificateTemplateList(reqVO), LmsCertificateTemplateDO::getId));

        // 调用，并断言：按名称模糊查询
        reqVO.setName("消防");
        assertEquals(Collections.singletonList(secondId),
                convertList(certificateTemplateService.getCertificateTemplateList(reqVO), LmsCertificateTemplateDO::getId));
    }

    private LmsCertificateTemplateDO createCertificateTemplate() {
        LmsCertificateTemplateDO template = new LmsCertificateTemplateDO().setName("通用培训模板")
                .setTitle("培训证书").setContent("{userName} 已完成 {sourceTitle}").setIssuerName("培训中心");
        certificateTemplateMapper.insert(template);
        return template;
    }

    private static LmsCertificateTemplateSaveReqVO buildSaveReqVO() {
        LmsCertificateTemplateSaveReqVO reqVO = new LmsCertificateTemplateSaveReqVO();
        reqVO.setName("安全培训证书");
        reqVO.setTitle("结业证书");
        reqVO.setContent("{userName} 已完成 {courseName}");
        reqVO.setIssuerName("芋道科技");
        reqVO.setLogoUrl("http://files.test/20261226/logo.png");
        return reqVO;
    }

}
