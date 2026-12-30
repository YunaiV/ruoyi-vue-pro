package cn.iocoder.yudao.module.survey.framework.engine.core;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItemProjector;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveySystemItemContext;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyEvaluateResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyPipingEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.survey.framework.engine.core.SurveyEngineTestUtils.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 黄金向量测试；同一份 JSON 由前端 golden-vectors.test.mjs 运行，两端结果必须全等
 *
 * @author 芋道源码
 */
class SurveyGoldenVectorsTest {

    private static final JsonNode GROUPS = readJson(GOLDEN_VECTORS).get("groups");

    @Test
    void testGroups_count() {
        // 准备参数
        List<Integer> counts = new ArrayList<>();

        // 调用
        GROUPS.forEach(cases -> counts.add(cases.size()));
        // 断言
        assertEquals("[24, 14, 18, 20, 1, 32]", counts.toString());
    }

    @TestFactory
    List<DynamicTest> testEvaluate_logic() {
        return buildTests(GROUPS.get("logic"), node -> {
            SurveyEvaluateResult result = SurveyLogicEngine.evaluate(getSchema(node), getAnswers(node));
            return newMap("visibleKeys", result.getVisibleKeys(), "finish", result.getFinish(), "finishKey", result.getFinishKey());
        });
    }

    @TestFactory
    List<DynamicTest> testRender_piping() {
        return buildTests(GROUPS.get("piping"), node -> SurveyPipingEngine.render(node.get("text").asText(),
                getSchema(node), getAnswers(node), null, node.get("escape").asBoolean()));
    }

    @TestFactory
    List<DynamicTest> testEvaluate_showOptions() {
        return buildTests(GROUPS.get("showOptions"), node -> {
            SurveySchema schema = getSchema(node);
            Map<String, Object> answers = getAnswers(node);
            SurveyEvaluateResult result = SurveyLogicEngine.evaluate(schema, answers);
            return newMap("visibleKeys", result.getVisibleKeys(), "options", result.getOptions(), "rows", result.getRows(),
                    "answers", SurveyAnswerEngine.clean(schema, result, answers));
        });
    }

    @TestFactory
    List<DynamicTest> testEvaluate_formula() {
        return buildTests(GROUPS.get("formula"), node -> {
            SurveyEvaluateResult result = SurveyLogicEngine.evaluate(getSchema(node), getAnswers(node));
            Map<String, Object> formulas = newMap();
            result.getFormulas().forEach((key, value) -> formulas.put(key, format(value)));
            return newMap("formulas", formulas);
        });
    }

    @TestFactory
    List<DynamicTest> testScore_evaluation() {
        return buildTests(GROUPS.get("score"), node -> {
            SurveySchema schema = getSchema(node);
            Map<String, Object> answers = getAnswers(node);
            SurveyEvaluateResult result = SurveyLogicEngine.evaluate(schema, answers);
            return newMap("score", buildScore(SurveyScoreEngine.score(schema, result, answers)));
        });
    }

    @TestFactory
    List<DynamicTest> testProject_projection() {
        return buildTests(GROUPS.get("projection"), node -> {
            SurveySchema schema = getSchema(node);
            Map<String, Object> answers = getAnswers(node);
            Map<String, Object> cleaned = SurveyAnswerEngine.clean(schema, SurveyLogicEngine.evaluate(schema, answers), answers);
            List<SurveyItem> items = new ArrayList<>(SurveyItemProjector.project(schema, cleaned));
            if (node.has("context")) {
                items.addAll(SurveyItemProjector.projectSystem(
                        JsonUtils.parseObject(node.get("context").toString(), SurveySystemItemContext.class)));
            }
            return newMap("items", convertList(items, SurveyGoldenVectorsTest::buildItem),
                    "slotKeys", SurveySlotKeyUtils.build(schema, cleaned));
        });
    }

    static Map<String, Object> buildItem(SurveyItem item) {
        return newMap("questionKey", item.getQuestionKey(), "rowKey", item.getRowKey(), "colKey", item.getColumnKey(),
                "value", item.getValue(), "numValue", format(item.getNumberValue()));
    }

    static Map<String, Object> buildScore(SurveyScoreResult score) {
        if (score == null) {
            return null;
        }
        return newMap("total", format(score.getTotal()), "min", format(score.getMin()), "max", format(score.getMax()),
                "levelKey", score.getLevelKey(), "levelName", score.getLevelName(),
                "levelDescription", score.getLevelDescription(),
                "dimensions", convertList(score.getDimensions(), dimension -> newMap("key", dimension.getKey(),
                        "name", dimension.getName(), "score", format(dimension.getScore()),
                        "min", format(dimension.getMin()), "max", format(dimension.getMax()),
                        "rate", format(dimension.getRate()), "levelKey", dimension.getLevelKey(),
                        "levelName", dimension.getLevelName(), "levelDescription", dimension.getLevelDescription())));
    }

}
