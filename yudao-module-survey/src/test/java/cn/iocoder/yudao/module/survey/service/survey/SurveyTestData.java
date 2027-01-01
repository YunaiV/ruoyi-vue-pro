package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyLogicCondition;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyLogicRule;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.SURVEY_NOT_EXISTS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 问卷管理单测共用的数据构造
 *
 * @author 芋道源码
 */
public class SurveyTestData {

    public static final Long TENANT_ID = 1L;
    public static final Long OTHER_TENANT_ID = 2L;

    public static final Long OWNER_ID = 100L;
    public static final Long OTHER_USER_ID = 200L;

    /**
     * 单测默认没有租户拦截器，补上后与线上行为一致
     *
     * @author 芋道源码
     */
    @TestConfiguration(proxyBeanMethods = false)
    public static class TenantConfiguration {

        @Bean
        static BeanPostProcessor tenantMybatisPlusInterceptorPostProcessor() {
            return new BeanPostProcessor() {

                @Override
                public Object postProcessBeforeInitialization(Object bean, String beanName) {
                    if (bean instanceof MybatisPlusInterceptor) {
                        MyBatisUtils.addInterceptor((MybatisPlusInterceptor) bean, new TenantLineInnerInterceptor(
                                new TenantDatabaseInterceptor(new TenantProperties())), 0);
                    }
                    return bean;
                }

            };
        }

    }

    /**
     * 设置租户与登录用户；creator、updater 列不允许为空，由登录用户自动填充
     */
    public static void initContext() {
        TenantContextHolder.setTenantId(TENANT_ID);
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(OWNER_ID)
                .setUserType(UserTypeEnum.ADMIN.getValue()).setTenantId(TENANT_ID), new MockHttpServletRequest());
    }

    public static void clearContext() {
        SecurityContextHolder.clearContext();
        TenantContextHolder.clear();
    }

    /**
     * 构建内容：q_1 单选（是、否），选中「是」时显示 q_2 文本，q_2 的标题引用 q_1
     */
    public static SurveySchema buildSchema() {
        SurveyQuestion radio = new SurveyQuestion().setKey("q_1").setType("radio").setTitle("是否参加").setRequired(true)
                .setOptions(new ArrayList<>(Arrays.asList(new SurveyOption().setKey("o_yes").setLabel("是"),
                        new SurveyOption().setKey("o_no").setLabel("否"))));
        SurveyQuestion text = new SurveyQuestion().setKey("q_2").setType("input_text").setTitle("选择 {{q_1}} 的原因")
                .setRequired(false);
        SurveyLogicRule rule = new SurveyLogicRule().setId("l_1").setAction("show")
                .setConditions(new ArrayList<>(Collections.singletonList(new SurveyLogicCondition()
                        .setQuestionKey("q_1").setOp("in").setValue(Collections.singletonList("o_yes")))))
                .setTargets(new ArrayList<>(Collections.singletonList("q_2")));
        return new SurveySchema().setQuestions(new ArrayList<>(Arrays.asList(radio, text)))
                .setLogicRules(new ArrayList<>(Collections.singletonList(rule)))
                .setStyle(SurveySchemaUtils.createDefaultStyle());
    }

    public static SurveyDO buildSurvey() {
        return new SurveyDO().setCode(IdUtil.fastSimpleUUID().substring(0, 10)).setTitle("满意度调查")
                .setDescription("").setOwnerId(OWNER_ID).setStatus(SurveyStatusEnum.DRAFT.getStatus())
                .setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode()).setAnonymous(false).setContent(buildSchema())
                .setCollect(new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.THANKS.getType()))
                .setChannels(Collections.emptyList()).setWebhooks(Collections.emptyList())
                .setShareQueries(Collections.emptyList()).setTags(Collections.emptyList())
                .setMaxAnswerCount(0).setAnswerCount(0).setViewCount(0);
    }

    public static SurveyAnswerDO buildAnswer(Long surveyId, SurveyAnswerStatusEnum status) {
        return SurveyAnswerDO.builder().clientAnswerId(IdUtil.fastUUID()).surveyId(surveyId).version(1)
                .channelCode("default").status(status.getStatus()).answers(new HashMap<>()).endTime(LocalDateTime.now()).anonymous(false).build();
    }

    /**
     * mock 问卷存在的校验，按数据库中的问卷返回；用于没有引入 SurveyServiceImpl 的单测
     */
    public static void mockValidateSurveyExists(SurveyService surveyService, SurveyMapper surveyMapper) {
        when(surveyService.validateSurveyExists(any())).thenAnswer(invocation -> {
            SurveyDO survey = getActiveSurvey(surveyMapper, invocation.getArgument(0));
            if (survey == null) {
                throw exception(SURVEY_NOT_EXISTS);
            }
            return survey;
        });
    }

    /**
     * mock 查询未在回收站的问卷，按数据库中的问卷返回；用于没有引入 SurveyServiceImpl 的单测
     */
    public static void mockActiveSurvey(SurveyService surveyService, SurveyMapper surveyMapper) {
        when(surveyService.getActiveSurvey(any())).thenAnswer(invocation ->
                getActiveSurvey(surveyMapper, invocation.getArgument(0)));
    }

    private static SurveyDO getActiveSurvey(SurveyMapper surveyMapper, Long id) {
        SurveyDO survey = surveyMapper.selectById(id);
        return survey != null && SurveyStatusEnum.ACTIVE_STATUSES.contains(survey.getStatus()) ? survey : null;
    }

    /**
     * 构建字典数据
     */
    public static DictDataRespDTO buildDictData(String value, String label, boolean enabled) {
        DictDataRespDTO dictData = new DictDataRespDTO();
        dictData.setValue(value);
        dictData.setLabel(label);
        dictData.setStatus((enabled ? CommonStatusEnum.ENABLE : CommonStatusEnum.DISABLE).getStatus());
        return dictData;
    }

}
