package cn.iocoder.yudao.module.bpm.dal.redis;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.controller.admin.definition.vo.model.BpmModelMetaInfoVO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link BpmProcessIdRedisDAO} 的单元测试类
 *
 * 只断言编号的拼接格式和序号的 Redis Key，不断言 Key 的过期时间
 *
 * @author 芋道源码
 */
public class BpmProcessIdRedisDAOTest extends BaseMockitoUnitTest {

    @InjectMocks
    private BpmProcessIdRedisDAO processIdRedisDAO;

    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    @Test
    public void testGenerate_noInfix() {
        // 准备参数（没有日期中缀）
        BpmModelMetaInfoVO.ProcessIdRule rule = new BpmModelMetaInfoVO.ProcessIdRule()
                .setPrefix("OA").setInfix("").setPostfix("X").setLength(5);
        // mock 方法
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment("bpm:process_id:OAX")).thenReturn(7L);

        // 调用
        String processId = processIdRedisDAO.generate(rule);
        // 断言：前缀 + 后缀 + 按长度补零的序号
        assertEquals("OAX00007", processId);
    }

    @Test
    public void testGenerate_sequenceLongerThanLength() {
        // 准备参数
        BpmModelMetaInfoVO.ProcessIdRule rule = new BpmModelMetaInfoVO.ProcessIdRule()
                .setPrefix("OA").setInfix("").setPostfix("").setLength(2);
        // mock 方法（序号超过配置的长度）
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment("bpm:process_id:OA")).thenReturn(123L);

        // 调用，并断言：不截断序号
        assertEquals("OA123", processIdRedisDAO.generate(rule));
    }

    @Test
    public void testGenerate_dateInfix() {
        // 准备参数（中缀的精度，对应日期的位数）
        Map<String, Integer> infixLengths = new LinkedHashMap<>();
        infixLengths.put("DAY", 8);
        infixLengths.put("HOUR", 10);
        infixLengths.put("MINUTE", 12);
        infixLengths.put("SECOND", 14);
        // mock 方法
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment(anyString())).thenReturn(1L);

        // 调用
        infixLengths.forEach((infix, length) -> {
            BpmModelMetaInfoVO.ProcessIdRule rule = new BpmModelMetaInfoVO.ProcessIdRule()
                    .setPrefix("OA").setInfix(infix).setPostfix("X").setLength(3);
            // 调用
            String processId = processIdRedisDAO.generate(rule);
            // 断言：前缀 + 日期 + 后缀 + 序号
            assertTrue(processId.matches("OA\\d{" + length + "}X001"), processId);
        });
        // 断言：序号按【前缀 + 日期 + 后缀】分别自增
        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOperations, times(4)).increment(keyCaptor.capture());
        keyCaptor.getAllValues().forEach(key -> assertTrue(key.matches("bpm:process_id:OA\\d{8,14}X"), key));
    }

}
