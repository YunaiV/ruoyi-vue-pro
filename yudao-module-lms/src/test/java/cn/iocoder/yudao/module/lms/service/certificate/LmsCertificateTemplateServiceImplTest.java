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
import java.util.List;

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
    private LmsCertificateTemplateServiceImpl certificateTemplateService;

    @Resource
    private LmsCertificateTemplateMapper certificateTemplateMapper;

    @MockitoBean
    private LmsCourseService courseService;
    @MockitoBean
    private LmsPlanService planService;

    @Test
    public void testCreateCertificateTemplate_success() {
        // 准备参数
        LmsCertificateTemplateSaveReqVO reqVO = buildSaveReqVO();

        // 调用
        Long id = certificateTemplateService.createCertificateTemplate(reqVO);
        // 断言
        LmsCertificateTemplateDO template = certificateTemplateMapper.selectById(id);
        assertEquals("安全培训证书", template.getName());
        assertEquals("结业证书", template.getTitle());
        assertEquals(reqVO.getLogoUrl(), template.getLogoUrl());
        assertNull(template.getSealUrl());
    }

    @Test
    public void testUpdateCertificateTemplate_success() {
        // mock 数据
        LmsCertificateTemplateDO template = createCertificateTemplate("通用培训模板");
        certificateTemplateMapper.updateById(new LmsCertificateTemplateDO().setId(template.getId())
                .setLogoUrl("http://files.test/20261226/old.png").setSignerName("张三"));
        // 准备参数：清空图片与签发人
        LmsCertificateTemplateSaveReqVO reqVO = buildSaveReqVO().setId(template.getId()).setLogoUrl("");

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
        LmsCertificateTemplateSaveReqVO reqVO = buildSaveReqVO().setId(1024L);

        // 调用，并断言异常
        assertServiceException(() -> certificateTemplateService.updateCertificateTemplate(reqVO), CERTIFICATE_TEMPLATE_NOT_EXISTS);
        // 断言：没有写入数据
        assertEquals(0, certificateTemplateMapper.selectCount());
    }

    @Test
    public void testDeleteCertificateTemplate_success() {
        // mock 数据
        Long id = createCertificateTemplate("通用培训模板").getId();
        Long otherId = createCertificateTemplate("消防演练证书").getId();

        // 调用
        certificateTemplateService.deleteCertificateTemplate(id);
        // 断言：只删除指定的模板
        assertNull(certificateTemplateMapper.selectById(id));
        assertNotNull(certificateTemplateMapper.selectById(otherId));
    }

    @Test
    public void testDeleteCertificateTemplate_notExists() {
        // mock 数据
        Long id = createCertificateTemplate("通用培训模板").getId();

        // 调用，并断言异常
        assertServiceException(() -> certificateTemplateService.deleteCertificateTemplate(id + 1), CERTIFICATE_TEMPLATE_NOT_EXISTS);
        // 断言：已有模板未删除
        assertNotNull(certificateTemplateMapper.selectById(id));
    }

    @Test
    public void testDeleteCertificateTemplate_usedByCourse() {
        // mock 数据
        Long id = createCertificateTemplate("通用培训模板").getId();
        // mock 方法
        when(courseService.getCourseCountByCertificateTemplateId(eq(id))).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> certificateTemplateService.deleteCertificateTemplate(id), CERTIFICATE_TEMPLATE_USED_BY_COURSE);
        // 断言：模板未删除
        assertNotNull(certificateTemplateMapper.selectById(id));
    }

    @Test
    public void testDeleteCertificateTemplate_usedByPlan() {
        // mock 数据
        Long id = createCertificateTemplate("通用培训模板").getId();
        // mock 方法
        when(planService.getPlanCountByCertificateTemplateId(eq(id))).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> certificateTemplateService.deleteCertificateTemplate(id), CERTIFICATE_TEMPLATE_USED_BY_PLAN);
        // 断言：模板未删除
        assertNotNull(certificateTemplateMapper.selectById(id));
    }

    @Test
    public void testGetCertificateTemplateList() {
        // mock 数据
        Long firstId = createCertificateTemplate("通用培训模板").getId();
        Long secondId = createCertificateTemplate("消防演练证书").getId();

        // 调用：没有查询条件
        List<LmsCertificateTemplateDO> list = certificateTemplateService.getCertificateTemplateList(
                new LmsCertificateTemplateListReqVO());
        // 断言：新增的排在前面
        assertEquals(Arrays.asList(secondId, firstId), convertList(list, LmsCertificateTemplateDO::getId));

        // 调用：按名称模糊查询
        list = certificateTemplateService.getCertificateTemplateList(new LmsCertificateTemplateListReqVO().setName("消防"));
        // 断言：只返回名称匹配的模板
        assertEquals(Collections.singletonList(secondId), convertList(list, LmsCertificateTemplateDO::getId));
    }

    @Test
    public void testGetCertificateTemplateList_empty() {
        // 调用
        List<LmsCertificateTemplateDO> list = certificateTemplateService.getCertificateTemplateList(
                new LmsCertificateTemplateListReqVO());
        // 断言：返回空列表，且不写入数据
        assertTrue(list.isEmpty());
        assertEquals(0, certificateTemplateMapper.selectCount());
    }

    private LmsCertificateTemplateDO createCertificateTemplate(String name) {
        LmsCertificateTemplateDO template = new LmsCertificateTemplateDO().setName(name)
                .setTitle("培训证书").setContent("{userName} 已完成 {sourceTitle}").setIssuerName("培训中心");
        certificateTemplateMapper.insert(template);
        return template;
    }

    private static LmsCertificateTemplateSaveReqVO buildSaveReqVO() {
        return new LmsCertificateTemplateSaveReqVO().setName("安全培训证书").setTitle("结业证书")
                .setContent("{userName} 已完成 {courseName}").setIssuerName("芋道科技")
                .setLogoUrl("http://files.test/20261226/logo.png");
    }

}
