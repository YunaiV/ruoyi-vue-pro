package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiAskQuestionUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class AiAskQuestionUtilsTest {

    @Test
    public void testBuildSummaryText_confirmDecision() {
        // 调用，并断言：没有决定、已拒绝、已允许但没有认领、执行被中断
        assertEquals("【工具调用确认】send_notice\n（用户没有确认，工具没有执行）", AiAskQuestionUtils.buildSummaryText(buildConfirm(null)));
        assertEquals("【工具调用确认】send_notice\n（用户已拒绝，工具没有执行）", AiAskQuestionUtils.buildSummaryText(buildConfirm(false)));
        assertEquals("【工具调用确认】send_notice\n（用户已允许，工具没有执行）", AiAskQuestionUtils.buildSummaryText(buildConfirm(true)));
        assertEquals("【工具调用确认】send_notice\n（用户已允许，执行被中断，结果未知）",
                AiAskQuestionUtils.buildSummaryText(buildConfirm(true).setExecuteTime(1L)));
    }

    @Test
    public void testBuildSummaryText_approvedWithResult() {
        // 已允许且有结果：结果可能是正常输出、拒绝执行的说明（入参被改写、目标有变化）或异常信息，一律只写「用户已允许」，不断言已执行、不带结果
        String[] results = {"已发送给法务部", "MCP 工具（github__search）在请求用户确认之后，Agent 的绑定或 MCP 的设置有变化，没有执行",
                "工具（send_notice）的入参在用户允许之后被改写，与用户允许的不一致，没有执行", "工具执行失败：连接超时", ""};
        for (String result : results) {
            String text = AiAskQuestionUtils.buildSummaryText(buildConfirm(true).setExecuteTime(1L).setResult(result));
            assertEquals("【工具调用确认】send_notice\n（用户已允许）", text);
            assertFalse(StrUtil.isNotEmpty(result) && text.contains(result), result);
        }
    }

    private static AiSessionMessageDO.Ask buildConfirm(Boolean approved) {
        return new AiSessionMessageDO.Ask().setConfirm(true).setApproved(approved).setToolCallId("call_confirm")
                .setToolName("send_notice").setArguments("{\"receiver\":\"法务部\"}");
    }

}
