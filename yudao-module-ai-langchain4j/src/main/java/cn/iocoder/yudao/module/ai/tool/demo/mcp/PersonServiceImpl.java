package cn.iocoder.yudao.module.ai.tool.demo.mcp;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;

/**
 * MCP 示例：人员查询 Service 实现类
 *
 * 通过 {@link #buildToolSpecifications()} 声明 MCP Java SDK 原生工具，由 {@link PersonMcpServerConfiguration} 注册到 MCP Server；
 * 工具名、参数与 Spring AI 版的 {@code @McpTool} 一致。数据为虚构的内存样本，仅用于演示
 *
 * @author 芋道源码
 */
public class PersonServiceImpl implements PersonService {

    /**
     * 虚构的人员样本，仅用于演示
     */
    private static final List<Person> PERSONS = ImmutableList.of(
            new Person(1, "张三", "zhangsan@example.com", "Java 开发工程师", 28),
            new Person(2, "李四", "lisi@example.com", "产品经理", 32),
            new Person(3, "王五", "wangwu@example.com", "测试工程师", 26));

    @Override
    public Person getPersonById(Integer id) {
        return findFirst(PERSONS, person -> Objects.equals(person.getId(), id));
    }

    @Override
    public List<Person> searchByJobTitle(String jobTitle) {
        if (StrUtil.isBlank(jobTitle)) {
            return Collections.emptyList();
        }
        return filterList(PERSONS, person -> StrUtil.containsIgnoreCase(person.getJobTitle(), jobTitle));
    }

    /**
     * 构建本示例的 MCP 工具
     *
     * @return 工具列表
     */
    public List<SyncToolSpecification> buildToolSpecifications() {
        return ImmutableList.of(
                buildTool("ps_get_person_by_id", "根据编号，查询人员信息",
                        "id", "integer", "人员编号，例如说：1",
                        arguments -> getPersonById(MapUtil.getInt(arguments, "id"))),
                buildTool("ps_search_by_job_title", "根据职位关键字，搜索人员列表（忽略大小写）",
                        "jobTitle", "string", "职位关键字，例如说：工程师",
                        arguments -> searchByJobTitle(MapUtil.getStr(arguments, "jobTitle"))));
    }

    /**
     * 构建只有一个必填参数的工具，调用结果以 JSON 文本返回
     */
    private static SyncToolSpecification buildTool(String name, String description,
                                                   String paramName, String paramType, String paramDescription,
                                                   Function<Map<String, Object>, Object> handler) {
        McpSchema.Tool tool = McpSchema.Tool.builder(name, ImmutableMap.of("type", "object",
                        "properties", ImmutableMap.of(paramName, ImmutableMap.of("type", paramType, "description", paramDescription)),
                        "required", ImmutableList.of(paramName)))
                .description(description).build();
        return SyncToolSpecification.builder().tool(tool)
                .callHandler((exchange, request) -> McpSchema.CallToolResult.builder()
                        .addTextContent(JsonUtils.toJsonString(handler.apply(request.arguments()))).build())
                .build();
    }

}
