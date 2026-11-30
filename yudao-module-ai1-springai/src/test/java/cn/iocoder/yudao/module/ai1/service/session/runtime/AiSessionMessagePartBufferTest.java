package cn.iocoder.yudao.module.ai1.service.session.runtime;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessagePartTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageToolStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionStreamEventEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchResponse;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import org.junit.jupiter.api.Test;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static java.util.Collections.singletonList;
import static java.util.Collections.singletonMap;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiSessionMessagePartBuffer} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiSessionMessagePartBufferTest {

    private static final String TEXT = AiSessionMessagePartTypeEnum.TEXT.getType();
    private static final String REASONING = AiSessionMessagePartTypeEnum.REASONING.getType();

    @Test
    public void testAppendDelta_mergeAndSplit() {
        // 准备参数
        List<Map.Entry<String, String>> events = new ArrayList<>();
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(
                (event, data) -> events.add(new AbstractMap.SimpleEntry<>(event, JsonUtils.toJsonString(data))));

        // 调用：思考 → 正文 → 正文 → 空增量
        buffer.appendDelta(REASONING, "想一想");
        buffer.appendDelta(TEXT, "你好");
        buffer.appendDelta(TEXT, "，世界");
        buffer.appendDelta(TEXT, "");
        // 断言：同类型连续增量合并，类型变化时新建分块，空增量忽略
        List<AiSessionMessageDO.Part> parts = buffer.getParts();
        assertEquals(2, parts.size());
        assertEquals("p1", parts.get(0).getId());
        assertEquals(REASONING, parts.get(0).getType());
        assertEquals("p2", parts.get(1).getId());
        assertEquals("你好，世界", parts.get(1).getText());
        assertEquals(3, events.size());
        assertTrue(events.stream().allMatch(event -> AiSessionStreamEventEnum.DELTA.getEvent().equals(event.getKey())));
    }

    @Test
    public void testTool_startFinishAndFreeze() {
        // 准备参数
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);

        // 调用：一个成功，一个执行中
        String successId = buffer.startTool("knowledge_search", "检索知识库", singletonMap("query", "退款"));
        buffer.finishTool(successId, true, "结果", null);
        String runningId = buffer.startTool("web_search", "联网搜索", singletonMap("query", "天气"));
        buffer.appendDelta(TEXT, "回答");
        List<AiSessionMessageDO.Part> parts = buffer.freeze();

        // 断言：成功的工具保留结果；冻结时执行中的工具改为结果未知
        assertEquals(3, parts.size());
        AiSessionMessageDO.ToolCall success = parts.get(0).getToolCall();
        assertEquals(AiSessionMessageToolStatusEnum.SUCCESS.getStatus(), success.getStatus());
        assertEquals("结果", success.getOutput());
        assertNotNull(success.getEndTime());
        assertEquals(runningId, parts.get(1).getId());
        assertEquals(AiSessionMessageToolStatusEnum.UNKNOWN.getStatus(), parts.get(1).getToolCall().getStatus());
        // 断言：冻结后不再登记
        assertTrue(buffer.isFrozen());
        assertNull(buffer.startTool("web_search", null, null));
        buffer.appendDelta(TEXT, "迟到的增量");
        assertEquals("回答", buffer.getParts().get(2).getText());
    }

    @Test
    public void testRefs_dedup() {
        // 准备参数
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AiToolContext.ChunkRef chunk = new AiToolContext.ChunkRef(1L, 2L, 3L, "手册", "内容", 0.9);
        AiWebSearchResponse.WebPage page = new AiWebSearchResponse.WebPage().setUrl("https://www.iocoder.cn").setTitle("芋道");

        // 调用：重复登记
        buffer.addChunks(singletonList(chunk));
        buffer.addChunks(singletonList(chunk));
        buffer.addWebPages(singletonList(page));
        buffer.addWebPages(singletonList(page));
        // 断言：按段落编号、网页地址去重
        assertEquals(singletonList(1L), buffer.getChunkIds());
        assertEquals(1, buffer.getWebPages().size());
    }

    @Test
    public void testReplay() {
        // 准备参数：先正常生成，记录结果流事件
        List<Map.Entry<String, String>> events = new ArrayList<>();
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(
                (event, data) -> events.add(new AbstractMap.SimpleEntry<>(event, JsonUtils.toJsonString(data))));
        buffer.appendDelta(REASONING, "思考");
        String toolId = buffer.startTool("read_skill", "读取技能", singletonMap("name", "order"));
        buffer.addChunks(singletonList(new AiToolContext.ChunkRef(7L, 2L, 3L, "手册", "内容", null)));
        buffer.appendDelta(TEXT, "部分");
        // 结果流中混有心跳与损坏条目
        events.add(new AbstractMap.SimpleEntry<>(AiSessionStreamEventEnum.PING.getEvent(), "\"\""));
        events.add(new AbstractMap.SimpleEntry<>(AiSessionStreamEventEnum.DELTA.getEvent(), "{bad json"));

        // 调用
        AiSessionMessagePartBuffer replayed = AiSessionMessagePartBuffer.replay(events);
        // 断言：分块与引用一致；未结束的工具为结果未知，且已冻结
        List<AiSessionMessageDO.Part> parts = replayed.getParts();
        assertEquals(3, parts.size());
        assertEquals("思考", parts.get(0).getText());
        assertEquals(toolId, parts.get(1).getId());
        assertEquals(AiSessionMessageToolStatusEnum.UNKNOWN.getStatus(), parts.get(1).getToolCall().getStatus());
        assertEquals("部分", parts.get(2).getText());
        assertEquals(singletonList(7L), replayed.getChunkIds());
        assertTrue(replayed.isFrozen());
    }

    @Test
    public void testAddNotice_idempotentAndReplay() {
        List<Map.Entry<String, String>> events = new ArrayList<>();
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(
                (event, data) -> events.add(new AbstractMap.SimpleEntry<>(event, JsonUtils.toJsonString(data))));
        AiSessionMessageDO.Notice notice = new AiSessionMessageDO.Notice().setSessionId(20L).setMessageId(2001L).setText("结论");

        // 分块编号按子会话消息固定，与落库的通知一致；同一条通知只登记、下发一次
        assertTrue(buffer.addNotice(notice));
        assertFalse(buffer.addNotice(notice));
        assertEquals(1, buffer.getParts().size());
        assertEquals("notice-2001", buffer.getParts().get(0).getId());
        assertEquals(1, events.size());
        assertEquals(AiSessionStreamEventEnum.PART.getEvent(), events.get(0).getKey());
        // 结果流回放：还原同一编号的通知分块
        AiSessionMessagePartBuffer replayed = AiSessionMessagePartBuffer.replay(events);
        assertEquals("notice-2001", replayed.getParts().get(0).getId());
        assertEquals("结论", replayed.getParts().get(0).getNotice().getText());
        // 已冻结：不再登记
        buffer.freeze();
        assertFalse(buffer.addNotice(new AiSessionMessageDO.Notice().setMessageId(2003L)));
    }

}
