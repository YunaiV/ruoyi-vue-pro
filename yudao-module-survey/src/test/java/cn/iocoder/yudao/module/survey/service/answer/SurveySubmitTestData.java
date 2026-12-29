package cn.iocoder.yudao.module.survey.service.answer;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.RandomUtil;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuotaFullStrategyEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.*;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.IntConsumer;

import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;

/**
 * 投放与提交单测共用的数据构造
 *
 * @author 芋道源码
 */
public class SurveySubmitTestData {

    public static final Integer VERSION = 1;

    /**
     * 构建问卷：q_radio 选「甲」时显示 q_extra，选「丙」时甄别淘汰；选项「甲」10 分、「乙」5 分
     */
    public static SurveySchema buildSchema() {
        List<SurveyQuestion> questions = new ArrayList<>(Arrays.asList(
                question("q_radio", "radio", "选择").setRequired(true)
                        .setOptions(Arrays.asList(option("a", "甲"), option("b", "乙"), option("c", "丙"))),
                question("q_extra", "input_text", "补充说明"),
                question("q_name", "input_text", "姓名"),
                question("q_secret", "input_text", "内部备注"),
                question("q_booking", "booking", "预约"),
                question("q_upload", "upload", "附件")));
        List<SurveyLogicRule> logicRules = new ArrayList<>(Arrays.asList(
                new SurveyLogicRule().setId("l_1").setAction("show").setMatch("all")
                        .setConditions(Collections.singletonList(condition("q_radio", "a")))
                        .setTargets(Collections.singletonList("q_extra")),
                new SurveyLogicRule().setId("l_2").setAction("finish_screen").setMatch("all").setAnchor("q_radio")
                        .setConditions(Collections.singletonList(condition("q_radio", "c")))));
        Map<String, BigDecimal> scores = new LinkedHashMap<>();
        scores.put("a", BigDecimal.TEN);
        scores.put("b", BigDecimal.valueOf(5));
        SurveyEvaluationConfig evaluation = new SurveyEvaluationConfig().setEnabled(true)
                .setItems(Collections.singletonList(new SurveyEvaluationItem().setQuestionKey("q_radio")
                        .setMode(SurveyScoreEngine.MODE_OPTION_SUM).setScores(scores)))
                .setLevels(Collections.singletonList(new SurveyEvaluationLevel().setKey("l_1").setName("一般")
                        .setMin(BigDecimal.ZERO)));
        return new SurveySchema().setQuestions(questions).setLogicRules(logicRules).setEvaluation(evaluation)
                .setStyle(SurveySchemaUtils.createDefaultStyle());
    }

    public static SurveyQuestion question(String key, String type, String title) {
        return new SurveyQuestion().setKey(key).setType(type).setTitle(title).setRequired(false);
    }

    public static SurveyOption option(String key, String label) {
        return new SurveyOption().setKey(key).setLabel(label);
    }

    private static SurveyLogicCondition condition(String questionKey, String optionKey) {
        return new SurveyLogicCondition().setQuestionKey(questionKey).setOp("in")
                .setValue(Collections.singletonList(optionKey));
    }

    /**
     * 构建收集中的公开问卷
     */
    public static SurveyDO buildSurvey(SurveyDO.Collect collect) {
        SurveyDO survey = SurveyTestData.buildSurvey().setStatus(SurveyStatusEnum.COLLECTING.getStatus())
                .setVersion(VERSION).setContent(buildSchema()).setCollect(collect);
        survey.setCreator("");
        return survey;
    }

    /**
     * 构建收集中的内部问卷，每人限填 1 次
     */
    public static SurveyDO buildInternalSurvey(SurveyRespondentScopeEnum respondentScope, LocalDateTime endTime) {
        return buildSurvey(new SurveyDO.Collect()).setRespondentScope(respondentScope.getScope())
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setPerRespondentLimit(1).setEndTime(endTime);
    }

    public static SurveyRespondentDO buildUserRespondent(Long surveyId, Long userId, SurveyRespondentSourceEnum source, int submitCount) {
        SurveyRespondentDO respondent = new SurveyRespondentDO().setSurveyId(surveyId).setUserId(userId)
                .setType(SurveyRespondentTypeEnum.INTERNAL.getType()).setSource(source.getSource())
                .setSubmitCount(submitCount).setLastSubmitTime(submitCount > 0 ? LocalDateTime.now() : null);
        respondent.setCreator("");
        return respondent;
    }

    public static SurveyVersionDO buildVersion(SurveyDO survey) {
        SurveyVersionDO version = new SurveyVersionDO().setId(2048L).setSurveyId(survey.getId()).setVersion(VERSION)
                .setTitle(survey.getTitle()).setDescription("").setAnonymous(survey.getAnonymous())
                .setContent(buildSchema());
        version.setCreateTime(LocalDateTime.now().minusDays(1));
        return version;
    }

    public static SurveyOptionQuotaDO buildQuota(Long surveyId, SurveySlot slot, int limitCount, int usedCount) {
        SurveyOptionQuotaDO quota = new SurveyOptionQuotaDO().setSurveyId(surveyId)
                .setQuestionKey(slot.getQuestionKey()).setType(slot.getType()).setItemKey(slot.getItemKey())
                .setLimitCount(limitCount).setUsedCount(usedCount)
                .setFullStrategy(SurveyQuotaFullStrategyEnum.DISABLE_OPTION.getStrategy());
        quota.setCreator("");
        return quota;
    }

    /**
     * 构建提交请求
     *
     * @param answers 键值交替的答案
     */
    public static SurveySubmitReqBO buildSubmitBO(SurveyDO survey, Object... answers) {
        return new SurveySubmitReqBO().setSurvey(survey).setClientAnswerId(IdUtil.fastUUID()).setVersion(VERSION)
                .setAnswers(map(answers)).setDuration(60).setUserIp(randomIp()).setUserAgent("Mozilla/5.0");
    }

    /**
     * 单测共用一个内存 Redis，用随机 IP 避免互相影响
     */
    public static String randomIp() {
        return "10." + RandomUtil.randomInt(256) + "." + RandomUtil.randomInt(256) + "." + RandomUtil.randomInt(256);
    }

    /**
     * 构建已落库前的有效答卷
     */
    public static SurveyAnswerDO buildAnswer(Long surveyId, Object... answers) {
        SurveyAnswerDO answer = new SurveyAnswerDO().setClientAnswerId(IdUtil.fastUUID()).setSurveyId(surveyId)
                .setVersion(VERSION).setChannelCode("default").setStatus(SurveyAnswerStatusEnum.VALID.getStatus())
                .setAnswers(map(answers))
                .setEndTime(LocalDateTime.now()).setDuration(60).setAnonymous(false);
        answer.setCreator("");
        return answer;
    }

    /**
     * 设置登录用户，用于写入时填充创建人
     */
    public static void setLoginUser(Long userId) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new LoginUser().setId(userId), null, Collections.emptyList()));
    }

    public static Map<String, Object> choice(String... keys) {
        return map("keys", Arrays.asList(keys));
    }

    public static Map<String, Object> map(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            result.put((String) values[i], values[i + 1]);
        }
        return result;
    }

    /**
     * 并发执行，等待全部线程就绪后同时开始
     *
     * @return 各线程抛出的异常，成功的不在其中
     */
    public static List<Throwable> runConcurrently(int count, IntConsumer task) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(count);
        try {
            CyclicBarrier barrier = new CyclicBarrier(count);
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int index = i;
                futures.add(executor.submit(() -> {
                    barrier.await(60, TimeUnit.SECONDS);
                    TenantUtils.execute(TENANT_ID, () -> task.accept(index));
                    return null;
                }));
            }
            List<Throwable> errors = new ArrayList<>();
            for (Future<?> future : futures) {
                try {
                    future.get(120, TimeUnit.SECONDS);
                } catch (ExecutionException e) {
                    errors.add(e.getCause());
                }
            }
            return errors;
        } finally {
            executor.shutdownNow();
        }
    }

}
