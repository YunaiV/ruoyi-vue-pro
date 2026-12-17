package cn.iocoder.yudao.module.ai1.tool.demo.mcp;

import cn.hutool.core.util.StrUtil;
import com.google.common.collect.ImmutableList;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;

/**
 * MCP 示例：人员查询 Service 实现类
 *
 * 通过 {@link McpTool} 注解，由 MCP Server 自动扫描并暴露为 MCP 工具。数据为虚构的内存样本，仅用于演示
 *
 * @author 芋道源码
 */
@Component
public class PersonServiceImpl implements PersonService {

    private static final List<Person> PERSONS = ImmutableList.of(
            new Person(1, "张三", "zhangsan@example.com", "Java 开发工程师", 28),
            new Person(2, "李四", "lisi@example.com", "产品经理", 32),
            new Person(3, "王五", "wangwu@example.com", "测试工程师", 26));

    @Override
    @McpTool(name = "ps_get_person_by_id", description = "根据编号，查询人员信息")
    public Person getPersonById(@McpToolParam(description = "人员编号，例如说：1", required = true) Integer id) {
        return findFirst(PERSONS, person -> Objects.equals(person.getId(), id));
    }

    @Override
    @McpTool(name = "ps_search_by_job_title", description = "根据职位关键字，搜索人员列表（忽略大小写）")
    public List<Person> searchByJobTitle(@McpToolParam(description = "职位关键字，例如说：工程师", required = true) String jobTitle) {
        if (StrUtil.isBlank(jobTitle)) {
            return Collections.emptyList();
        }
        return filterList(PERSONS, person -> StrUtil.containsIgnoreCase(person.getJobTitle(), jobTitle));
    }

}
