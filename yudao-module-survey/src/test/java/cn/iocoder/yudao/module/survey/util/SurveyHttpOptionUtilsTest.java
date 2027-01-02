package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyHttpOptionConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.HTTP_OPTION_FETCH_FAIL;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyHttpOptionUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyHttpOptionUtilsTest {

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost/a", "http://api.localhost/a", "http://127.0.0.1:8080/a", "http://127.1/a",
            "http://2130706433/a", "http://[::1]/a", "http://[::ffff:192.168.0.1]/a", "https://100.100.100.200/latest"})
    public void testGetConfigError_intranet(String url) {
        assertEquals("地址不能是内网地址", SurveyHttpOptionUtils.getConfigError(buildConfig().setUrl(url)));
    }

    @Test
    public void testGetConfigError() {
        // 调用，并断言：地址
        assertNull(SurveyHttpOptionUtils.getConfigError(buildConfig()));
        assertEquals("地址不能为空", SurveyHttpOptionUtils.getConfigError(null));
        assertEquals("地址不能为空", SurveyHttpOptionUtils.getConfigError(buildConfig().setUrl(" ")));
        for (String url : Arrays.asList("file:///etc/passwd", "gopher://www.iocoder.cn", "www.iocoder.cn")) {
            assertEquals("地址仅支持 http 或 https", SurveyHttpOptionUtils.getConfigError(buildConfig().setUrl(url)));
        }
        assertEquals("地址不能包含账号密码",
                SurveyHttpOptionUtils.getConfigError(buildConfig().setUrl("https://a:b@www.iocoder.cn")));
        assertEquals("地址长度不能超过 500",
                SurveyHttpOptionUtils.getConfigError(buildConfig().setUrl("https://www.iocoder.cn/" + StrUtil.repeat('a', 500))));

        // 调用，并断言：字段名与请求头
        assertEquals("文案字段与值字段不能为空", SurveyHttpOptionUtils.getConfigError(buildConfig().setValueField("")));
        assertNull(SurveyHttpOptionUtils.getConfigError(buildConfig()
                .setHeaders(Collections.singletonMap("Authorization", "Bearer token"))));
        assertEquals("请求头「Host」不支持自定义", SurveyHttpOptionUtils.getConfigError(buildConfig()
                .setHeaders(Collections.singletonMap("Host", "localhost"))));
        assertEquals("请求头「X-Key」格式不正确", SurveyHttpOptionUtils.getConfigError(buildConfig()
                .setHeaders(Collections.singletonMap("X-Key", "a\r\nHost: localhost"))));
    }

    @Test
    public void testBuildCacheKey() {
        // 调用，并断言：配置相同时一致，任一项不同时不同，且不包含明文
        String cacheKey = SurveyHttpOptionUtils.buildCacheKey(buildConfig());
        assertTrue(cacheKey.matches("[0-9a-f]{64}"), cacheKey);
        assertEquals(cacheKey, SurveyHttpOptionUtils.buildCacheKey(buildConfig()));
        assertNotEquals(cacheKey, SurveyHttpOptionUtils.buildCacheKey(buildConfig().setDataPath("data")));
        assertNotEquals(cacheKey, SurveyHttpOptionUtils.buildCacheKey(buildConfig()
                .setHeaders(Collections.singletonMap("X-Key", "1"))));
    }

    @Test
    public void testParseOptionList_success() {
        // 调用：数字、重复、空值与包含标签的文案
        List<SurveyOption> options = SurveyHttpOptionUtils.parseOptionList("{\"data\":{\"list\":["
                + "{\"label\":\"<b>上海</b>\",\"value\":\"CN-SH\"},{\"label\":\"一\",\"value\":1},{\"label\":\"重复\",\"value\":\"1\"},"
                + "{\"label\":\"空\",\"value\":null},{\"value\":\"无文案\"}]}}", buildConfig().setDataPath("data.list"));
        // 断言
        assertEquals(Arrays.asList("CN-SH", "1", "无文案"), convertList(options, SurveyOption::getKey));
        assertEquals(Arrays.asList("&lt;b&gt;上海&lt;/b&gt;", "一", "无文案"), convertList(options, SurveyOption::getLabel));
    }

    @Test
    public void testParseOptionList_maxCount() {
        // 准备参数
        StringBuilder body = new StringBuilder("[");
        for (int i = 0; i < 600; i++) {
            body.append(i > 0 ? "," : "").append("{\"value\":").append(i).append("}");
        }

        // 调用，并断言：只取前 500 项
        List<SurveyOption> options = SurveyHttpOptionUtils.parseOptionList(body.append("]").toString(), buildConfig());
        assertEquals(500, options.size());
        assertEquals("499", options.get(499).getKey());
    }

    @Test
    public void testParseOptionList_invalid() {
        assertParseFail("<html></html>", null, "接口返回的内容不是合法的 JSON");
        assertParseFail("", null, "接口返回的内容不是合法的 JSON");
        assertParseFail("{}", null, "接口返回的内容不是数组，请填写数据路径");
        assertParseFail("{}", "data.list", "数据路径「data.list」不存在");
        assertParseFail("{\"data\":1}", "data", "数据路径「data」对应的内容不是数组");
        assertParseFail("[{\"id\":1}]", null, "没有读取到选项，请检查值字段「value」是否正确");
    }

    @Test
    public void testParseOptionList_tree() {
        // 准备参数：下级为空数组、没有值的忽略
        String body = "[{\"label\":\"北京\",\"value\":\"bj\",\"sub\":[{\"label\":\"海淀\",\"value\":\"hd\",\"sub\":[]},"
                + "{\"label\":\"空\"}]},{\"label\":\"上海\",\"value\":\"sh\"}]";

        // 调用
        List<SurveyOption> options = SurveyHttpOptionUtils.parseOptionList(body, buildConfig().setChildrenField("sub"));
        // 断言
        assertEquals(Arrays.asList("bj", "sh"), convertList(options, SurveyOption::getKey));
        assertEquals(Collections.singletonList(new SurveyOption().setKey("hd").setLabel("海淀")), options.get(0).getChildren());
        assertNull(options.get(1).getChildren());

        // 调用，并断言：没有设置下级字段时只读取一层
        assertNull(SurveyHttpOptionUtils.parseOptionList(body, buildConfig()).get(0).getChildren());
    }

    @Test
    public void testParseOptionList_treeInvalid() {
        // 调用，并断言：5 级可以，6 级不可以
        assertEquals(1, SurveyHttpOptionUtils.parseOptionList(buildTreeBody(5), buildConfig().setChildrenField("children")).size());
        assertTreeParseFail(buildTreeBody(6), "级联选项最多支持 5 级");

        // 调用，并断言：各级合计超过 500 个
        StringBuilder children = new StringBuilder();
        for (int i = 0; i < 500; i++) {
            children.append(i > 0 ? "," : "").append("{\"value\":").append(i).append("}");
        }
        assertTreeParseFail("[{\"value\":\"root\",\"children\":[" + children + "]}]", "级联选项的总数不能超过 500 个");

        // 调用，并断言：不同上级下的值重复
        assertTreeParseFail("[{\"value\":\"a\",\"children\":[{\"value\":\"x\"}]},{\"value\":\"b\",\"children\":[{\"value\":\"x\"}]}]",
                "级联选项的值「x」重复，各级的值都不能重复");
    }

    @Test
    public void testNormalizeConfig_question() {
        // 调用，并断言：级联题补齐下级字段，其它题型不保留
        SurveyQuestion question = new SurveyQuestion().setType("cascader").setOptionHttp(buildConfig());
        assertEquals("children", SurveyHttpOptionUtils.normalizeConfig(question).getChildrenField());
        question.getOptionHttp().setChildrenField(" sub ");
        assertEquals("sub", SurveyHttpOptionUtils.normalizeConfig(question).getChildrenField());
        assertNull(SurveyHttpOptionUtils.normalizeConfig(question.setType("radio")).getChildrenField());
    }

    private static String buildTreeBody(int depth) {
        String body = "";
        for (int i = depth; i > 0; i--) {
            body = "[{\"value\":\"v" + i + "\"" + (body.isEmpty() ? "" : ",\"children\":" + body) + "}]";
        }
        return body;
    }

    private static void assertTreeParseFail(String body, String reason) {
        assertServiceException(() -> SurveyHttpOptionUtils.parseOptionList(body, buildConfig().setChildrenField("children")),
                HTTP_OPTION_FETCH_FAIL, reason);
    }

    private static void assertParseFail(String body, String dataPath, String reason) {
        assertServiceException(() -> SurveyHttpOptionUtils.parseOptionList(body, buildConfig().setDataPath(dataPath)),
                HTTP_OPTION_FETCH_FAIL, reason);
    }

    private static SurveyHttpOptionConfig buildConfig() {
        return new SurveyHttpOptionConfig().setUrl("https://www.iocoder.cn/options")
                .setLabelField("label").setValueField("value");
    }

}
