package cn.iocoder.yudao.module.survey.service.template;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.template.vo.SurveyTemplateCreateFromSurveyReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.template.vo.SurveyTemplatePageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.template.vo.SurveyTemplateSaveReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.template.SurveyTemplateDO;
import cn.iocoder.yudao.module.survey.dal.mysql.template.SurveyTemplateMapper;
import cn.iocoder.yudao.module.survey.enums.template.SurveyTemplateTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.util.SurveyContentUtils;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link SurveyTemplateServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyTemplateServiceImpl.class, SurveyTestData.TenantConfiguration.class})
public class SurveyTemplateServiceImplTest extends BaseDbUnitTest {

    @Resource
    private SurveyTemplateServiceImpl templateService;
    @Resource
    private SurveyTemplateMapper templateMapper;

    @MockitoBean
    private SurveyPermissionService permissionService;

    private Long firstId;
    private Long ownId;
    private Long otherId;

    @BeforeEach
    public void setUp() {
        initContext();
        firstId = createTemplate("客户调研");
        ownId = createTemplate("本租户");
        otherId = TenantUtils.execute(OTHER_TENANT_ID, () -> createTemplate("其他租户"));
    }

    @AfterEach
    public void tearDown() {
        clearContext();
    }

    @Test
    public void testQuery_tenantIsolation() {
        // 调用，并断言：分页与列表
        HashSet<Long> visibleIds = new HashSet<>(Arrays.asList(firstId, ownId));
        List<SurveyTemplateDO> page = templateService.getTemplatePage(buildPageReqVO()).getList();
        assertEquals(visibleIds, convertSet(page, SurveyTemplateDO::getId));
        List<SurveyTemplateDO> list = templateService.getEnableTemplateList(SurveyTemplateTypeEnum.SURVEY.getType(), 100);
        assertEquals(visibleIds, convertSet(list, SurveyTemplateDO::getId));

        // 调用，并断言：详情
        assertNotNull(templateService.getTemplate(firstId));
        assertNotNull(templateService.getTemplate(ownId));
        assertNull(templateService.getTemplate(otherId));

        // 调用，并断言异常：使用、复制、删除其他租户的模板
        assertServiceException(() -> templateService.getEnableTemplateSchema(otherId), TEMPLATE_NOT_EXISTS);
        assertServiceException(() -> templateService.copyTemplate(otherId), TEMPLATE_NOT_EXISTS);
        assertServiceException(() -> templateService.deleteTemplate(otherId), TEMPLATE_NOT_EXISTS);
        // 断言：其他租户的模板仍然存在
        assertNotNull(TenantUtils.execute(OTHER_TENANT_ID, () -> templateMapper.selectById(otherId)));
    }

    @Test
    public void testGetEnableTemplatePage_moreThanListLimit() {
        // mock 数据：较新的模板占满精简列表，另有一个停用的模板
        for (int i = 0; i < 100; i++) {
            createTemplate("批量模板" + i);
        }
        Long disabledId = createTemplate("停用模板");
        templateService.updateTemplateStatus(disabledId, CommonStatusEnum.DISABLE.getStatus());
        // 准备参数
        SurveyTemplatePageReqVO pageReqVO = buildPageReqVO();
        pageReqVO.setPageNo(2);
        pageReqVO.setPageSize(100);

        // 调用：精简列表
        List<SurveyTemplateDO> list = templateService.getEnableTemplateList(SurveyTemplateTypeEnum.SURVEY.getType(), 100);
        // 断言：仍按数量截断，不包含较早的模板
        assertEquals(100, list.size());
        assertFalse(convertSet(list, SurveyTemplateDO::getId).contains(ownId));

        // 调用：翻页
        PageResult<SurveyTemplateDO> page = templateService.getEnableTemplatePage(pageReqVO);
        // 断言：较早的模板可以访问，其他租户与停用的不计入
        assertEquals(102L, page.getTotal());
        assertEquals(new HashSet<>(Arrays.asList(firstId, ownId)), convertSet(page.getList(), SurveyTemplateDO::getId));

        // 调用：按名称搜索
        PageResult<SurveyTemplateDO> searchPage = templateService.getEnableTemplatePage(buildPageReqVO().setName("本租户"));
        // 断言
        assertEquals(Collections.singleton(ownId), convertSet(searchPage.getList(), SurveyTemplateDO::getId));
    }

    @Test
    public void testGetEnableTemplatePage_ignoreStatus() {
        // mock 数据
        templateService.updateTemplateStatus(ownId, CommonStatusEnum.DISABLE.getStatus());
        // 准备参数：指定查询停用的模板
        SurveyTemplatePageReqVO pageReqVO = buildPageReqVO().setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用
        PageResult<SurveyTemplateDO> page = templateService.getEnableTemplatePage(pageReqVO);
        // 断言：只返回开启的模板
        assertEquals(Collections.singleton(firstId), convertSet(page.getList(), SurveyTemplateDO::getId));
    }

    @Test
    public void testCopyTemplate() {
        // 调用
        Long id = templateService.copyTemplate(ownId);
        // 断言
        SurveyTemplateDO template = templateMapper.selectById(id);
        assertEquals("本租户 - 副本", template.getName());
        assertEquals(templateMapper.selectById(ownId).getContent(), template.getContent());

        // 调用：修改副本
        templateService.updateTemplate(buildSaveReqVO().setId(id));
        // 断言：不影响原模板
        assertEquals("模板", templateMapper.selectById(id).getName());
        assertEquals("本租户", templateMapper.selectById(ownId).getName());
    }

    @Test
    public void testUpdateTemplate_typeChanged() {
        // 准备参数
        SurveyTemplateSaveReqVO reqVO = buildSaveReqVO().setId(ownId).setType(SurveyTemplateTypeEnum.THEME.getType());

        // 调用，并断言异常
        assertServiceException(() -> templateService.updateTemplate(reqVO), TEMPLATE_CONTENT_INVALID, "类型不能修改");
    }

    @Test
    public void testCreateTemplateFromSurvey() {
        // 准备参数
        SurveyTemplateCreateFromSurveyReqVO reqVO = new SurveyTemplateCreateFromSurveyReqVO().setSurveyId(1024L)
                .setType(SurveyTemplateTypeEnum.SURVEY.getType()).setName("存为模板");
        // mock 方法
        when(permissionService.validateSurveyWritable(eq(1024L), eq(OWNER_ID)))
                .thenReturn(buildSurvey());

        // 调用
        Long id = templateService.createTemplateFromSurvey(reqVO, OWNER_ID);
        // 断言：可以直接用来创建问卷
        assertEquals(buildSchema().getQuestions(), templateService.getEnableTemplateSchema(id).getQuestions());
    }

    @Test
    public void testGetEnableTemplateSchema() {
        assertEquals(2, templateService.getEnableTemplateSchema(ownId).getQuestions().size());
    }

    @Test
    public void testGetEnableTemplateSchema_disabled() {
        templateService.updateTemplateStatus(ownId, CommonStatusEnum.DISABLE.getStatus());
        assertServiceException(() -> templateService.getEnableTemplateSchema(ownId), TEMPLATE_DISABLED);
    }

    @Test
    public void testCreateTemplate_success() {
        // 准备参数：分类、简介、封面、标签均为空
        SurveyTemplateSaveReqVO reqVO = buildSaveReqVO().setId(ownId).setCategory(null).setSort(3)
                .setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用
        Long id = templateService.createTemplate(reqVO);
        // 断言：不使用传入的编号，空值取默认
        assertNotEquals(ownId, id);
        SurveyTemplateDO template = templateMapper.selectById(id);
        assertEquals(SurveyTemplateDO.CATEGORY_DEFAULT, template.getCategory());
        assertEquals("", template.getDescription());
        assertEquals("", template.getCoverUrl());
        assertTrue(template.getTags().isEmpty());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), template.getStatus());
        assertEquals(3, template.getSort());
        assertEquals(2, SurveyContentUtils.parseTemplateSchema(template.getType(), template.getContent())
                .getQuestions().size());

        // 调用，并断言异常：封面地址不正确
        assertServiceException(() -> templateService.createTemplate(reqVO.setCoverUrl("javascript:alert(1)")),
                TEMPLATE_CONTENT_INVALID, "封面地址不正确");
    }

    @Test
    public void testCreateTemplate_questionGroup() {
        // 准备参数：只选 q_2，其标题引用了组外的 q_1
        SurveySchema schema = buildSchema();
        SurveyTemplateSaveReqVO reqVO = buildSaveReqVO().setType(SurveyTemplateTypeEnum.QUESTION.getType())
                .setContent(toMap(new SurveySchema()
                        .setQuestions(schema.getQuestions().subList(1, 2)).setLogicRules(schema.getLogicRules())));

        // 调用，并断言异常：标题引用了组外的题目
        assertThrows(ServiceException.class, () -> templateService.createTemplate(reqVO));

        // 准备参数：去掉引用
        schema.getQuestions().get(1).setTitle("原因");
        reqVO.setContent(toMap(new SurveySchema()
                .setQuestions(schema.getQuestions().subList(1, 2)).setLogicRules(schema.getLogicRules())));

        // 调用
        Long id = templateService.createTemplate(reqVO);
        // 断言：引用组外题目的逻辑被移除
        SurveySchema content = JsonUtils.parseObject(templateMapper.selectById(id).getContent(), SurveySchema.class);
        assertEquals(1, content.getQuestions().size());
        assertTrue(content.getLogicRules().isEmpty());
    }

    @Test
    public void testGetEnableTemplatePage_tag() {
        // mock 数据
        updateTags(firstId, "客户", "满意度");
        updateTags(ownId, "客户满意度");

        // 调用，并断言：精确匹配标签，不匹配包含该文字的其它标签
        assertEquals(Collections.singleton(firstId), getTemplateIds(" 满意度 "));
        assertEquals(Collections.singleton(firstId), getTemplateIds("客户"));
        assertEquals(Collections.singleton(ownId), getTemplateIds("客户满意度"));
        assertTrue(getTemplateIds("不存在").isEmpty());

        // 调用，并断言：没有指定标签时不筛选
        assertEquals(new HashSet<>(Arrays.asList(firstId, ownId)), getTemplateIds(" "));
    }

    @Test
    public void testGetEnableTemplateTagList() {
        // mock 数据：另有停用的模板、其它类型的模板与其它租户的模板
        updateTags(firstId, "员工", "客户");
        updateTags(ownId, "客户", "");
        Long disabledId = createTemplate("停用模板");
        updateTags(disabledId, "停用");
        templateService.updateTemplateStatus(disabledId, CommonStatusEnum.DISABLE.getStatus());
        Long questionId = createTemplate("题目模板");
        updateTags(questionId, "题目", "客户");
        templateMapper.updateById(new SurveyTemplateDO().setId(questionId).setType(SurveyTemplateTypeEnum.QUESTION.getType()));
        TenantUtils.execute(OTHER_TENANT_ID, () -> updateTags(otherId, "其它租户"));

        // 调用，并断言：去重后按出现次数倒序
        assertEquals(Arrays.asList("客户", "员工"),
                templateService.getEnableTemplateTagList(SurveyTemplateTypeEnum.SURVEY.getType()));

        // 调用，并断言：没有指定类型时统计全部类型
        List<String> tags = templateService.getEnableTemplateTagList(null);
        assertEquals("客户", tags.get(0));
        assertEquals(new HashSet<>(Arrays.asList("客户", "员工", "题目")), new HashSet<>(tags));
    }

    private void updateTags(Long id, String... tags) {
        templateMapper.updateById(new SurveyTemplateDO().setId(id).setTags(Arrays.asList(tags)));
    }

    private Set<Long> getTemplateIds(String tag) {
        return convertSet(templateService.getEnableTemplatePage(buildPageReqVO().setTag(tag)).getList(), SurveyTemplateDO::getId);
    }

    private Long createTemplate(String name) {
        SurveyTemplateDO template = new SurveyTemplateDO().setType(SurveyTemplateTypeEnum.SURVEY.getType())
                .setCategory("general").setName(name).setDescription("").setCoverUrl("").setTags(Collections.emptyList())
                .setContent(JsonUtils.toJsonString(MapUtil.of("schema", buildSchema())))
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setSort(0);
        templateMapper.insert(template);
        return template.getId();
    }

    private static SurveyTemplatePageReqVO buildPageReqVO() {
        return new SurveyTemplatePageReqVO().setType(SurveyTemplateTypeEnum.SURVEY.getType());
    }

    private static SurveyTemplateSaveReqVO buildSaveReqVO() {
        return new SurveyTemplateSaveReqVO().setType(SurveyTemplateTypeEnum.SURVEY.getType()).setName("模板")
                .setCategory("general").setContent(toMap(MapUtil.of("schema", buildSchema())))
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setSort(0);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> toMap(Object content) {
        return JsonUtils.parseObject(JsonUtils.toJsonString(content), Map.class);
    }

}
