package cn.iocoder.yudao.module.ai1.service.model;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.tool.AiToolPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.tool.AiToolSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiToolDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.model.AiToolMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.resolution.ToolCallbackResolver;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildBetweenTime;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiToolServiceImpl} 的单元测试类
 *
 * 重点：工具名必须能解析到已注册的 ToolCallback，解析不到时不保存；分页与启用列表的筛选
 *
 * @author 芋道源码
 */
@Import(AiToolServiceImpl.class)
public class AiToolServiceImplTest extends BaseDbUnitTest {

    private static final String TOOL_NAME = "weather_query";

    @Resource
    private AiToolServiceImpl toolService;

    @Resource
    private AiToolMapper toolMapper;

    @MockitoBean
    private ToolCallbackResolver toolCallbackResolver;

    @Test
    public void testCreateTool_success() {
        // 准备参数
        AiToolSaveReqVO reqVO = new AiToolSaveReqVO().setName(TOOL_NAME).setDescription("查询天气")
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        // mock 方法（工具名能解析到 ToolCallback）
        when(toolCallbackResolver.resolve(TOOL_NAME)).thenReturn(mock(ToolCallback.class));

        // 调用
        Long id = toolService.createTool(reqVO);
        // 断言
        AiToolDO tool = toolMapper.selectById(id);
        assertNotNull(tool);
        assertEquals(TOOL_NAME, tool.getName());
        assertEquals("查询天气", tool.getDescription());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), tool.getStatus());
    }

    @Test
    public void testCreateTool_nameNotExists() {
        // 准备参数：工具名解析不到 ToolCallback
        AiToolSaveReqVO reqVO = new AiToolSaveReqVO().setName("unknown_tool");

        // 调用，并断言异常
        assertServiceException(() -> toolService.createTool(reqVO), TOOL_NAME_NOT_EXISTS, "unknown_tool");
        // 断言：没有保存
        assertEquals(0, toolMapper.selectCount());
    }

    @Test
    public void testUpdateTool_success() {
        // mock 数据
        AiToolDO dbTool = insertTool("directory_list", "列出目录", CommonStatusEnum.ENABLE.getStatus(), null);
        // 准备参数
        AiToolSaveReqVO reqVO = new AiToolSaveReqVO().setId(dbTool.getId()).setName(TOOL_NAME).setDescription("查询天气");
        // mock 方法（工具名能解析到 ToolCallback）
        when(toolCallbackResolver.resolve(TOOL_NAME)).thenReturn(mock(ToolCallback.class));

        // 调用
        toolService.updateTool(reqVO);
        // 断言
        AiToolDO tool = toolMapper.selectById(dbTool.getId());
        assertEquals(TOOL_NAME, tool.getName());
        assertEquals("查询天气", tool.getDescription());
    }

    @Test
    public void testUpdateTool_notExists() {
        // 准备参数
        AiToolSaveReqVO reqVO = new AiToolSaveReqVO().setId(1024L).setName(TOOL_NAME);

        // 调用，并断言异常
        assertServiceException(() -> toolService.updateTool(reqVO), TOOL_NOT_EXISTS);
        // 断言：没有解析工具名
        verifyNoInteractions(toolCallbackResolver);
    }

    @Test
    public void testUpdateTool_nameNotExists() {
        // mock 数据
        AiToolDO dbTool = insertTool("directory_list", "列出目录", CommonStatusEnum.ENABLE.getStatus(), null);
        // 准备参数：工具名解析不到 ToolCallback
        AiToolSaveReqVO reqVO = new AiToolSaveReqVO().setId(dbTool.getId()).setName("unknown_tool");

        // 调用，并断言异常
        assertServiceException(() -> toolService.updateTool(reqVO), TOOL_NAME_NOT_EXISTS, "unknown_tool");
        // 断言：没有更新
        assertEquals("directory_list", toolMapper.selectById(dbTool.getId()).getName());
    }

    @Test
    public void testDeleteTool_success() {
        // mock 数据
        AiToolDO dbTool = insertTool("directory_list", "列出目录", CommonStatusEnum.ENABLE.getStatus(), null);
        AiToolDO otherTool = insertTool(TOOL_NAME, "查询天气", CommonStatusEnum.ENABLE.getStatus(), null);

        // 调用
        toolService.deleteTool(dbTool.getId());
        // 断言：只删除指定的工具
        assertNull(toolMapper.selectById(dbTool.getId()));
        assertNotNull(toolMapper.selectById(otherTool.getId()));
    }

    @Test
    public void testDeleteTool_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> toolService.deleteTool(1024L), TOOL_NOT_EXISTS);
    }

    @Test
    public void testGetToolPage() {
        // mock 数据
        AiToolDO dbTool = insertTool(TOOL_NAME, "查询天气", CommonStatusEnum.ENABLE.getStatus(), buildTime(2026, 11, 12));
        // 测试 name 不匹配
        insertTool("directory_list", "查询天气", CommonStatusEnum.ENABLE.getStatus(), buildTime(2026, 11, 12));
        // 测试 description 不匹配
        insertTool("weather_query_v2", "查询天气预报", CommonStatusEnum.ENABLE.getStatus(), buildTime(2026, 11, 12));
        // 测试 status 不匹配
        insertTool("weather_query_v3", "查询天气", CommonStatusEnum.DISABLE.getStatus(), buildTime(2026, 11, 12));
        // 测试 createTime 不匹配
        insertTool("weather_query_v4", "查询天气", CommonStatusEnum.ENABLE.getStatus(), buildTime(2026, 10, 12));
        // 准备参数
        AiToolPageReqVO reqVO = new AiToolPageReqVO();
        reqVO.setName("weather");
        reqVO.setDescription("查询天气");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setCreateTime(buildBetweenTime(2026, 11, 1, 2026, 11, 30));

        // 调用
        PageResult<AiToolDO> pageResult = toolService.getToolPage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertEquals(dbTool.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testGetToolListByStatus() {
        // mock 数据
        AiToolDO tool1 = insertTool("directory_list", "列出目录", CommonStatusEnum.ENABLE.getStatus(), null);
        AiToolDO tool2 = insertTool(TOOL_NAME, "查询天气", CommonStatusEnum.ENABLE.getStatus(), null);
        // 测试 status 不匹配
        insertTool("user_profile_query", "查询用户", CommonStatusEnum.DISABLE.getStatus(), null);

        // 调用
        List<AiToolDO> list = toolService.getToolListByStatus(CommonStatusEnum.ENABLE.getStatus());
        // 断言：只返回启用的工具，按编号倒序
        assertEquals(Arrays.asList(tool2.getId(), tool1.getId()), convertList(list, AiToolDO::getId));
    }

    private AiToolDO insertTool(String name, String description, Integer status, LocalDateTime createTime) {
        AiToolDO tool = new AiToolDO().setName(name).setDescription(description).setStatus(status);
        tool.setCreateTime(createTime);
        toolMapper.insert(tool);
        return tool;
    }

}
