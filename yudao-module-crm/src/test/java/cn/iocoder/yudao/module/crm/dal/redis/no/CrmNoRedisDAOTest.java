package cn.iocoder.yudao.module.crm.dal.redis.no;

import cn.iocoder.yudao.framework.test.core.ut.BaseRedisUnitTest;
import cn.iocoder.yudao.module.crm.dal.redis.RedisKeyConstants;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link CrmNoRedisDAO} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(CrmNoRedisDAO.class)
@TestPropertySource(properties = "spring.main.allow-bean-definition-overriding=true") // 允许 Bean 覆盖，解决 BaseRedisUnitTest 里 redisTemplate 重复定义
public class CrmNoRedisDAOTest extends BaseRedisUnitTest {

    @Resource
    private CrmNoRedisDAO noRedisDAO;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @AfterEach
    public void tearDown() {
        // 清理本用例写入的序号
        String today = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        stringRedisTemplate.delete(RedisKeyConstants.NO + CrmNoRedisDAO.CONTRACT_NO_PREFIX + today);
        stringRedisTemplate.delete(RedisKeyConstants.NO + CrmNoRedisDAO.RECEIVABLE_NO_PREFIX + today);
    }

    @Test
    public void testGenerate() {
        // 准备参数
        String today = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);

        // 调用
        String contractNo1 = noRedisDAO.generate(CrmNoRedisDAO.CONTRACT_NO_PREFIX);
        String contractNo2 = noRedisDAO.generate(CrmNoRedisDAO.CONTRACT_NO_PREFIX);
        String receivableNo = noRedisDAO.generate(CrmNoRedisDAO.RECEIVABLE_NO_PREFIX);
        // 断言：前缀 + 日期 + 6 位自增；不同前缀各自计数
        assertEquals(CrmNoRedisDAO.CONTRACT_NO_PREFIX + today + "000001", contractNo1);
        assertEquals(CrmNoRedisDAO.CONTRACT_NO_PREFIX + today + "000002", contractNo2);
        assertEquals(CrmNoRedisDAO.RECEIVABLE_NO_PREFIX + today + "000001", receivableNo);
        // 断言：Redis 里的序号带过期时间
        String key = RedisKeyConstants.NO + CrmNoRedisDAO.CONTRACT_NO_PREFIX + today;
        assertEquals("2", stringRedisTemplate.opsForValue().get(key));
        Long expire = stringRedisTemplate.getExpire(key);
        assertNotNull(expire);
        assertTrue(expire > 0);
    }

}
