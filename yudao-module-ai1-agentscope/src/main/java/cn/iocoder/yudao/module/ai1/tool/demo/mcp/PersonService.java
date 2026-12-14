package cn.iocoder.yudao.module.ai1.tool.demo.mcp;

import java.util.List;

/**
 * MCP 示例：人员查询 Service 接口
 *
 * @author 芋道源码
 */
public interface PersonService {

    /**
     * 根据编号，获得人员
     *
     * @param id 编号
     * @return 人员；不存在时返回 null
     */
    Person getPersonById(Integer id);

    /**
     * 根据职位关键字，搜索人员（忽略大小写）
     *
     * @param jobTitle 职位关键字
     * @return 人员列表
     */
    List<Person> searchByJobTitle(String jobTitle);

}
