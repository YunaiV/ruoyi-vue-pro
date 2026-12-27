package cn.iocoder.yudao.module.survey.framework.engine.core;

import cn.hutool.core.io.resource.ResourceUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.SneakyThrows;
import org.junit.jupiter.api.DynamicTest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 规则引擎测试工具类，读取前后端共用的 JSON 用例
 *
 * @author 芋道源码
 */
public class SurveyEngineTestUtils {

    static final String GOLDEN_VECTORS = "survey-golden-vectors.json";
    static final String ENGINE_CASES = "survey-engine-cases.json";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    static JsonNode readJson(String name) {
        return JsonUtils.parseTree(ResourceUtil.readUtf8Str(name));
    }

    /**
     * 逐条运行用例，把引擎输出转为 JSON 后与 expected 全等比较
     */
    static List<DynamicTest> buildTests(JsonNode cases, Function<JsonNode, Object> runner) {
        List<DynamicTest> tests = new ArrayList<>();
        for (JsonNode node : cases) {
            String name = (node.path("id").asText() + " " + node.path("desc").asText()).trim();
            tests.add(DynamicTest.dynamicTest(name, () -> assertEquals(node.get("expected"), toTree(runner.apply(node)))));
        }
        return tests;
    }

    /**
     * 引擎输出转 JSON 树；JsonUtils 会省略 null 字段，这里保留，避免漏比
     */
    @SneakyThrows
    static JsonNode toTree(Object value) {
        return JsonUtils.parseTree(OBJECT_MAPPER.writeValueAsString(value));
    }

    static SurveySchema getSchema(JsonNode node) {
        return SurveySchemaUtils.parse(node.get("schema").toString());
    }

    static Map<String, Object> getAnswers(JsonNode node) {
        return JsonUtils.parseMap(node.get("answers").toString());
    }

    static String format(BigDecimal value) {
        return value != null ? SurveyValueUtils.formatNumber(value) : null;
    }

    /**
     * 构建可包含 null 的有序 Map，入参为交替的键与值
     */
    public static Map<String, Object> newMap(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

}
