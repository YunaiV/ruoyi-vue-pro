package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.test.core.ut.BaseRedisUnitTest;
import cn.iocoder.yudao.module.survey.dal.redis.survey.SurveyHttpOptionRedisDAO;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyHttpOptionConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.util.SurveyHttpOptionUtils;
import cn.iocoder.yudao.module.survey.util.SurveyNetworkUtils;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import com.sun.net.httpserver.HttpServer;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.HTTP_OPTIONS;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.HTTP_OPTION_FETCH_FAIL;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.OPTION_SEARCH_QUESTION_INVALID;
import static cn.iocoder.yudao.module.survey.framework.engine.core.SurveyEngineTestUtils.newMap;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.buildDictData;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link SurveyOptionSourceServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyOptionSourceServiceImpl.class, SurveyHttpOptionRedisDAO.class})
public class SurveyOptionSourceServiceImplTest extends BaseRedisUnitTest {

    private static final String DICT_TYPE = "survey_level";

    @Resource
    private SurveyOptionSourceServiceImpl optionSourceService;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @MockitoBean
    private DictDataApi dictDataApi;

    /**
     * 模拟外部接口的本地服务
     */
    private HttpServer server;
    private final AtomicInteger requestCount = new AtomicInteger();
    private volatile int responseStatus = 200;
    private volatile String responseBody = "[]";
    private volatile String requestToken;
    /**
     * 放行本地服务的地址；只对当前线程生效
     */
    private MockedStatic<SurveyNetworkUtils> networkUtilsMock;

    @BeforeEach
    public void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            requestCount.incrementAndGet();
            requestToken = exchange.getRequestHeaders().getFirst("X-Token");
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Location", "/redirected");
            exchange.sendResponseHeaders(responseStatus, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    public void tearDown() {
        server.stop(0);
        if (networkUtilsMock != null) {
            networkUtilsMock.close();
        }
    }

    @Test
    public void testGetDictOptionList() {
        // mock 方法
        mockDict(buildDictData("1", "是", true), buildDictData("0", "否", true), buildDictData("9", "未知", false), buildDictData("1", "重复", true));

        // 调用，并断言：只返回启用的，去重并保持顺序
        List<SurveyOption> options = optionSourceService.getDictOptionList(DICT_TYPE);
        assertEquals(Arrays.asList("1", "0"), convertList(options, SurveyOption::getKey));
        assertEquals(Arrays.asList("是", "否"), convertList(options, SurveyOption::getLabel));

        // 调用，并断言：字典没有数据，或没有指定类型
        assertTrue(optionSourceService.getDictOptionList("notExists").isEmpty());
        assertTrue(optionSourceService.getDictOptionList(null).isEmpty());
    }

    @Test
    public void testResolveSchemaOptions_dict() {
        // 准备参数：两道题与一个子题使用同一字典
        SurveySchema schema = buildSchema(buildDictQuestion("q_1"), buildDictQuestion("q_2"),
                new SurveyQuestion().setKey("q_3").setType("subform")
                        .setChildren(Collections.singletonList(buildDictQuestion("q_child"))));
        String content = SurveySchemaUtils.toJson(schema);
        // mock 方法
        mockDict(buildDictData("0", "否", true), buildDictData("1", "是", true));

        // 调用
        SurveySchema result = optionSourceService.resolveSchemaOptions(schema);
        // 断言：同一字典只读取一次，且不修改传入的内容
        assertEquals(Arrays.asList("0", "1"), getOptionKeys(result.getQuestions().get(0)));
        assertEquals(Arrays.asList("0", "1"), getOptionKeys(result.getQuestions().get(1)));
        assertEquals(Arrays.asList("0", "1"), getOptionKeys(result.getQuestions().get(2).getChildren().get(0)));
        verify(dictDataApi, times(1)).getDictDataList(eq(DICT_TYPE));
        assertEquals(content, SurveySchemaUtils.toJson(schema));

        // mock 方法：停用一项，并新增一项
        mockDict(buildDictData("0", "否", true), buildDictData("1", "是", false), buildDictData("2", "待定", true));

        // 调用，并断言：立即生效
        result = optionSourceService.resolveSchemaOptions(schema);
        assertEquals(Arrays.asList("0", "2"), getOptionKeys(result.getQuestions().get(0)));
    }

    @Test
    public void testResolveSchemaOptions_static() {
        // 准备参数
        SurveySchema schema = buildSchema(new SurveyQuestion().setKey("q_1").setType("radio")
                .setOptions(Collections.singletonList(new SurveyOption().setKey("o_1").setLabel("甲"))));

        // 调用，并断言：没有动态选项时原样返回
        assertSame(schema, optionSourceService.resolveSchemaOptions(schema));
    }

    @Test
    public void testResolveSchemaOptions_answers() {
        // mock 方法：8 已停用，9 已删除
        mockDict(buildDictData("0", "否", true), buildDictData("7", "停用未选", false), buildDictData("8", "停用已选", false));
        // 准备参数
        SurveySchema schema = buildSchema(buildDictQuestion("q_1").setType("checkbox"),
                new SurveyQuestion().setKey("q_2").setType("subform")
                        .setChildren(Collections.singletonList(buildDictQuestion("q_child"))));
        Map<String, Object> answers = newMap("q_1", newMap("keys", Arrays.asList("8", "9")),
                "q_2", Arrays.asList(newMap("q_child", newMap("keys", Collections.singletonList("0"))),
                        newMap("q_child", newMap("keys", Collections.singletonList("8")))));

        // 调用
        SurveySchema result = optionSourceService.resolveSchemaOptions(schema, answers);
        // 断言：保留已选的历史选项，找不到文案时为原始值
        List<SurveyOption> options = result.getQuestions().get(0).getOptions();
        assertEquals(Arrays.asList("0", "8", "9"), convertList(options, SurveyOption::getKey));
        assertEquals(Arrays.asList("否", "停用已选", "9"), convertList(options, SurveyOption::getLabel));
        assertNull(options.get(0).getRemoved());
        assertTrue(options.get(1).getRemoved());
        assertTrue(options.get(2).getRemoved());
        assertEquals(Arrays.asList("0", "8"), getOptionKeys(result.getQuestions().get(1).getChildren().get(0)));
    }

    @Test
    public void testFillHistoryOptions() {
        // mock 方法
        mockDict(buildDictData("8", "停用", false), buildDictData("0", "否", true));
        SurveySchema schema = buildSchema(buildDictQuestion("q_1"));

        // 调用
        optionSourceService.fillHistoryOptions(Collections.singletonList(schema));
        // 断言：启用的在前，已停用的带有标记
        List<SurveyOption> options = schema.getQuestions().get(0).getOptions();
        assertEquals(Arrays.asList("0", "8"), convertList(options, SurveyOption::getKey));
        assertTrue(options.get(1).getRemoved());
    }

    @Test
    public void testFetchHttpOptionList_success() {
        allowLocalServer();
        // 准备参数：根数组
        responseBody = "[{\"label\":\"上海\",\"value\":\"CN-SH\"},{\"label\":\"北京\",\"value\":101}]";
        SurveyHttpOptionConfig config = buildConfig().setHeaders(Collections.singletonMap("X-Token", "abc"));

        // 调用，并断言
        List<SurveyOption> options = optionSourceService.fetchHttpOptionList(config);
        assertEquals(Arrays.asList("CN-SH", "101"), convertList(options, SurveyOption::getKey));
        assertEquals("abc", requestToken);

        // 准备参数：嵌套路径与自定义字段
        responseBody = "{\"data\":{\"list\":[{\"name\":\"技术部\",\"id\":\"dept-a\"}]}}";
        config.setDataPath("data.list").setLabelField("name").setValueField("id");

        // 调用，并断言：不读取缓存
        options = optionSourceService.fetchHttpOptionList(config);
        assertEquals(Collections.singletonList(new SurveyOption().setKey("dept-a").setLabel("技术部")), options);
        assertEquals(2, requestCount.get());
    }

    @Test
    public void testFetchHttpOptionList_intranet() {
        // 调用，并断言异常：没有放行时，拒绝本地服务、内网与元数据地址
        for (String url : Arrays.asList(buildConfig().getUrl(), "http://localhost:" + server.getAddress().getPort(),
                "http://192.168.1.1/options", "http://169.254.169.254/latest/meta-data", "http://[::1]/options")) {
            assertServiceException(() -> optionSourceService.fetchHttpOptionList(buildConfig().setUrl(url)),
                    HTTP_OPTION_FETCH_FAIL, "地址不能是内网地址");
        }
        // 断言：没有发出请求
        assertEquals(0, requestCount.get());
    }

    @Test
    public void testFetchHttpOptionList_fail() {
        allowLocalServer();

        // 调用，并断言异常：不跟随重定向
        responseStatus = 302;
        assertFetchFail("接口返回了重定向，请填写最终地址");
        // 断言：只请求一次
        assertEquals(1, requestCount.get());

        // 调用，并断言异常：状态码错误
        responseStatus = 500;
        assertFetchFail("接口返回状态码 500");

        // 调用，并断言异常：内容过大
        responseStatus = 200;
        responseBody = "[\"" + StrUtil.repeat('a', 1024 * 1024) + "\"]";
        assertFetchFail("接口返回的内容不能超过 1 MB");

        // 调用，并断言异常：不是 JSON
        responseBody = "<html></html>";
        assertFetchFail("接口返回的内容不是合法的 JSON");

        // 调用，并断言异常：服务不可用
        server.stop(0);
        assertFetchFail("无法连接到接口");
    }

    @Test
    public void testFetchHttpOptionList_timeout() {
        allowLocalServer();
        // mock 数据：接口一直不返回
        server.createContext("/slow", exchange -> {
            try {
                Thread.sleep(7000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });

        // 调用，并断言异常：总时长不超过 5 秒
        assertTimeout(Duration.ofMillis(6500), () -> assertServiceException(() -> optionSourceService.fetchHttpOptionList(
                buildConfig().setUrl(buildConfig().getUrl() + "slow")), HTTP_OPTION_FETCH_FAIL, "请求超时"));
    }

    @Test
    public void testResolveSchemaOptions_httpCache() {
        allowLocalServer();
        // 准备参数
        responseBody = "[{\"label\":\"新\",\"value\":\"new\"}]";
        SurveyQuestion question = buildHttpQuestion();

        // 调用，并断言：使用实时选项，不返回快照
        SurveySchema schema = buildSchema(question);
        assertEquals(Collections.singletonList("new"), getOptionKeys(
                optionSourceService.resolveSchemaOptions(schema).getQuestions().get(0)));
        // 断言：写入 60 秒的缓存
        String key = String.format(HTTP_OPTIONS, SurveyHttpOptionUtils.buildCacheKey(
                SurveyHttpOptionUtils.normalizeConfig(question.getOptionHttp())));
        Long expire = stringRedisTemplate.getExpire(key);
        assertTrue(expire > 0 && expire <= 60, String.valueOf(expire));

        // 调用，并断言：命中缓存，不再请求
        responseBody = "[]";
        assertEquals(Collections.singletonList("new"), getOptionKeys(
                optionSourceService.resolveSchemaOptions(schema).getQuestions().get(0)));
        assertEquals(1, requestCount.get());

        // 调用，并断言：查看已有答卷时，快照中的历史选项仍有文案
        SurveyQuestion answered = optionSourceService.resolveSchemaOptions(schema,
                newMap("q_http", newMap("keys", Collections.singletonList("old")))).getQuestions().get(0);
        assertEquals(Arrays.asList("new", "old"), getOptionKeys(answered));
        assertEquals("快照", answered.getOptions().get(1).getLabel());
    }

    @Test
    public void testResolveSchemaOptions_httpFallback() {
        allowLocalServer();
        // mock 数据：接口故障
        responseStatus = 500;
        SurveySchema schema = buildSchema(buildHttpQuestion());

        // 调用，并断言：使用兜底快照，且短时间内不重复请求
        for (int i = 0; i < 2; i++) {
            assertEquals(Collections.singletonList("old"), getOptionKeys(
                    optionSourceService.resolveSchemaOptions(schema).getQuestions().get(0)));
        }
        assertEquals(1, requestCount.get());

        // 调用，并断言：没有快照时返回空列表
        schema.getQuestions().get(0).setOptions(null);
        assertTrue(optionSourceService.resolveSchemaOptions(schema).getQuestions().get(0).getOptions().isEmpty());
    }

    @Test
    public void testGetOptionSourceError() {
        // 调用，并断言：系统字典
        assertNull(optionSourceService.getOptionSourceError(new SurveyQuestion().setType("radio")));
        assertEquals("绑定的系统字典不存在或无可用项", optionSourceService.getOptionSourceError(buildDictQuestion("q_1")));
        assertNull(optionSourceService.getOptionSourceError(buildDictQuestion("q_1").setOptions(
                Collections.singletonList(new SurveyOption().setKey("0").setLabel("否")))));

        // 调用，并断言：外部接口没有任何可用选项；有快照时可以发布
        allowLocalServer();
        SurveyQuestion question = buildHttpQuestion();
        question.setOptionHttp(SurveyHttpOptionUtils.normalizeConfig(question.getOptionHttp()));
        assertNull(optionSourceService.getOptionSourceError(question));
        assertEquals("的外部接口没有可用选项，请检查接口，或先拉取一次作为兜底快照",
                optionSourceService.getOptionSourceError(question.setOptions(new ArrayList<>())));
    }

    @Test
    public void testResolveSchemaOptions_httpCascader() {
        allowLocalServer();
        // mock 数据：外部只剩北京 / 海淀；快照中还有北京 / 朝阳与上海
        responseBody = "[{\"label\":\"北京\",\"value\":\"bj\",\"children\":[{\"label\":\"海淀\",\"value\":\"hd\"}]}]";
        SurveyQuestion question = buildHttpQuestion().setType("cascader").setOptions(Arrays.asList(
                new SurveyOption().setKey("bj").setLabel("北京").setChildren(Collections.singletonList(
                        new SurveyOption().setKey("cy").setLabel("朝阳"))),
                new SurveyOption().setKey("sh").setLabel("上海")));
        SurveySchema schema = buildSchema(question);

        // 调用，并断言：填写时使用实时的树形选项
        List<SurveyOption> options = optionSourceService.resolveSchemaOptions(schema).getQuestions().get(0).getOptions();
        assertEquals(Collections.singletonList("bj"), convertList(options, SurveyOption::getKey));
        assertEquals(Collections.singletonList("hd"), convertList(options.get(0).getChildren(), SurveyOption::getKey));

        // 调用，并断言：查看答卷时，只补齐已选路径中下线的选项，快照也没有的使用答案中的文案
        options = resolveCascader(schema, Arrays.asList("bj", "cy"), newMap());
        assertEquals(Collections.singletonList("bj"), convertList(options, SurveyOption::getKey));
        assertEquals(Arrays.asList("海淀", "朝阳"), convertList(options.get(0).getChildren(), SurveyOption::getLabel));
        assertTrue(options.get(0).getChildren().get(1).getRemoved());
        assertNull(options.get(0).getChildren().get(1).getChildren());
        options = resolveCascader(schema, Arrays.asList("gz", "th"), newMap("gz", "广州", "th", "天河"));
        assertEquals(Arrays.asList("北京", "广州"), convertList(options, SurveyOption::getLabel));
        assertEquals("天河", options.get(1).getChildren().get(0).getLabel());

        // 调用，并断言：缓存没有被历史选项污染
        options = optionSourceService.resolveSchemaOptions(schema).getQuestions().get(0).getOptions();
        assertEquals(1, options.size());
        assertEquals(1, options.get(0).getChildren().size());
        assertEquals(1, requestCount.get());
    }

    @Test
    public void testSearchOptionList() {
        // mock 方法
        mockDict(buildDictData("1", "Beijing 北京", true), buildDictData("2", "BEIHAI 北海", true), buildDictData("3", "上海", true),
                buildDictData("4", "北京（停用）", false));
        // 准备参数
        SurveySchema schema = buildSchema(buildDictQuestion("q_1"), new SurveyQuestion().setKey("q_2").setType("input_text"));

        // 调用，并断言：不区分大小写，不返回已停用的；关键词为空时不过滤
        assertEquals(Arrays.asList("1", "2"), convertList(
                optionSourceService.searchOptionList(schema, "q_1", " bei ", 50), SurveyOption::getKey));
        assertEquals(Collections.singletonList("1"), convertList(
                optionSourceService.searchOptionList(schema, "q_1", "北", 1), SurveyOption::getKey));
        assertEquals(3, optionSourceService.searchOptionList(schema, "q_1", null, 50).size());
        assertTrue(optionSourceService.searchOptionList(schema, "q_1", "广州", 50).isEmpty());

        // 调用，并断言异常：题目不存在，或不是选择题
        assertServiceException(() -> optionSourceService.searchOptionList(schema, "q_none", "", 50), OPTION_SEARCH_QUESTION_INVALID);
        assertServiceException(() -> optionSourceService.searchOptionList(schema, "q_2", "", 50), OPTION_SEARCH_QUESTION_INVALID);
    }

    @Test
    public void testSearchOptionList_http() {
        allowLocalServer();
        // mock 数据
        responseBody = "[{\"label\":\"张三\",\"value\":\"1\"},{\"label\":\"李四\",\"value\":\"2\"}]";
        SurveySchema schema = buildSchema(buildHttpQuestion());

        // 调用，并断言：只请求一次，之后读取缓存
        assertEquals(Collections.singletonList("2"), convertList(
                optionSourceService.searchOptionList(schema, "q_http", "李", 50), SurveyOption::getKey));
        assertEquals(Collections.singletonList("1"), convertList(
                optionSourceService.searchOptionList(schema, "q_http", "张", 50), SurveyOption::getKey));
        assertEquals(1, requestCount.get());
    }

    private List<SurveyOption> resolveCascader(SurveySchema schema, List<String> paths, Map<String, Object> labels) {
        return optionSourceService.resolveSchemaOptions(schema,
                newMap("q_http", newMap("paths", paths, "labels", labels))).getQuestions().get(0).getOptions();
    }

    /**
     * 单测没有公网服务，将本地服务视为公网地址
     */
    private void allowLocalServer() {
        networkUtilsMock = mockStatic(SurveyNetworkUtils.class, CALLS_REAL_METHODS);
        networkUtilsMock.when(() -> SurveyNetworkUtils.isPublicAddress(any())).thenReturn(true);
    }

    private void assertFetchFail(String reason) {
        assertServiceException(() -> optionSourceService.fetchHttpOptionList(buildConfig()),
                HTTP_OPTION_FETCH_FAIL, reason);
    }

    private SurveyHttpOptionConfig buildConfig() {
        return new SurveyHttpOptionConfig().setUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/");
    }

    /**
     * 构建外部接口题目；地址带随机参数，避免各用例共用缓存
     */
    private SurveyQuestion buildHttpQuestion() {
        SurveyHttpOptionConfig config = buildConfig();
        config.setUrl(config.getUrl() + "?id=" + IdUtil.fastSimpleUUID());
        return new SurveyQuestion().setKey("q_http").setType("select_radio").setOptionSource("http").setOptionHttp(config)
                .setOptions(Collections.singletonList(new SurveyOption().setKey("old").setLabel("快照")));
    }

    private static SurveyQuestion buildDictQuestion(String key) {
        return new SurveyQuestion().setKey(key).setType("radio").setOptionSource("dict").setOptionDictType(DICT_TYPE);
    }

    private static SurveySchema buildSchema(SurveyQuestion... questions) {
        return new SurveySchema().setQuestions(Arrays.asList(questions));
    }

    private static List<String> getOptionKeys(SurveyQuestion question) {
        return convertList(question.getOptions(), SurveyOption::getKey);
    }

    private void mockDict(DictDataRespDTO... dictDataList) {
        when(dictDataApi.getDictDataList(eq(DICT_TYPE))).thenReturn(Arrays.asList(dictDataList));
    }

}
