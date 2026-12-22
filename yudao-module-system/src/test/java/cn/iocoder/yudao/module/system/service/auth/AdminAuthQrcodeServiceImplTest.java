package cn.iocoder.yudao.module.system.service.auth;

import cn.hutool.core.lang.Pair;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.system.controller.admin.auth.vo.AuthQrcodeCreateRespVO;
import cn.iocoder.yudao.module.system.controller.admin.auth.vo.AuthQrcodePollReqVO;
import cn.iocoder.yudao.module.system.dal.redis.auth.AdminAuthQrcodeRedisDAO;
import cn.iocoder.yudao.module.system.enums.auth.AuthQrcodeStatusEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Map;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomString;
import static cn.iocoder.yudao.module.system.dal.redis.RedisKeyConstants.AUTH_QRCODE;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.AUTH_QRCODE_ALREADY_CONFIRMED;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.AUTH_QRCODE_INVALID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AdminAuthQrcodeServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({AdminAuthQrcodeServiceImpl.class, AdminAuthQrcodeRedisDAO.class})
public class AdminAuthQrcodeServiceImplTest extends BaseDbAndRedisUnitTest {

    @Resource
    private AdminAuthQrcodeServiceImpl authQrcodeService;

    @Resource
    private AdminAuthQrcodeRedisDAO authQrcodeRedisDAO;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Test
    public void testCreateAuthQrcode() {
        // 调用
        AuthQrcodeCreateRespVO result = authQrcodeService.createAuthQrcode();
        // 断言：二维码不包含领取凭证
        assertTrue(result.getQrcodeId().matches("[a-f0-9]{32}"));
        assertTrue(result.getSecret().matches("[a-f0-9]{32}"));
        assertNotEquals(result.getQrcodeId(), result.getSecret());
        assertFalse(result.getQrContent().contains(result.getSecret()));
        assertEquals("YuDaoLogin:" + result.getQrcodeId(), result.getQrContent());
        assertEquals(180, result.getExpiresIn());
        // 断言：Redis 只保存等待状态和凭证摘要，不保存原始凭证，并设置有效期
        String key = String.format(AUTH_QRCODE, result.getQrcodeId());
        Map<Object, Object> qrcode = stringRedisTemplate.opsForHash().entries(key);
        assertEquals(2, qrcode.size());
        assertEquals(String.valueOf(AuthQrcodeStatusEnum.WAITING.getStatus()), qrcode.get("status"));
        assertEquals(DigestUtil.sha256Hex(result.getSecret()), qrcode.get("secretHash"));
        Long expire = stringRedisTemplate.getExpire(key, TimeUnit.SECONDS);
        assertTrue(expire > 0 && expire <= 180);
    }

    @Test
    public void testConfirmAuthQrcode() {
        // 准备参数
        String qrcodeId = randomString();
        Long userId = randomLongId();
        // mock 数据（等待确认的二维码）
        authQrcodeRedisDAO.create(qrcodeId, DigestUtil.sha256Hex(randomString()));

        // 调用
        authQrcodeService.confirmAuthQrcode(qrcodeId, userId);
        // 断言：二维码绑定用户并变为已确认
        String key = String.format(AUTH_QRCODE, qrcodeId);
        assertEquals(String.valueOf(AuthQrcodeStatusEnum.CONFIRMED.getStatus()),
                stringRedisTemplate.opsForHash().get(key, "status"));
        assertEquals(String.valueOf(userId), stringRedisTemplate.opsForHash().get(key, "userId"));
    }

    @Test
    public void testConfirmAuthQrcode_notExists() {
        // 准备参数（二维码已过期或不存在）
        String qrcodeId = randomString();
        Long userId = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> authQrcodeService.confirmAuthQrcode(qrcodeId, userId), AUTH_QRCODE_INVALID);
        // 断言：不会创建二维码
        assertFalse(stringRedisTemplate.hasKey(String.format(AUTH_QRCODE, qrcodeId)));
    }

    @Test
    public void testConfirmAuthQrcode_confirmedByOther() {
        // 准备参数
        String qrcodeId = randomString();
        Long userId = randomLongId();
        // mock 数据（已被其他用户确认的二维码）
        Long otherUserId = userId + 1;
        authQrcodeRedisDAO.create(qrcodeId, DigestUtil.sha256Hex(randomString()));
        authQrcodeRedisDAO.confirm(qrcodeId, otherUserId);

        // 调用，并断言异常
        assertServiceException(() -> authQrcodeService.confirmAuthQrcode(qrcodeId, userId),
                AUTH_QRCODE_ALREADY_CONFIRMED);
        // 断言：已绑定的用户未被覆盖
        assertEquals(String.valueOf(otherUserId),
                stringRedisTemplate.opsForHash().get(String.format(AUTH_QRCODE, qrcodeId), "userId"));
    }

    @Test
    public void testPollAuthQrcode() {
        // 准备参数
        AuthQrcodePollReqVO reqVO = new AuthQrcodePollReqVO().setSecret(randomString());
        reqVO.setQrcodeId(randomString());
        Long userId = randomLongId();
        // mock 数据（已确认的二维码，Redis 保存凭证摘要）
        authQrcodeRedisDAO.create(reqVO.getQrcodeId(), DigestUtil.sha256Hex(reqVO.getSecret()));
        authQrcodeRedisDAO.confirm(reqVO.getQrcodeId(), userId);

        // 调用
        Pair<AuthQrcodeStatusEnum, Long> result = authQrcodeService.pollAuthQrcode(reqVO);
        // 断言：领取时同样使用摘要比对，原始凭证可以领取到确认的用户
        assertEquals(AuthQrcodeStatusEnum.CONFIRMED, result.getKey());
        assertEquals(userId, result.getValue());
        // 断言：领取后删除二维码，只能领取一次
        assertFalse(stringRedisTemplate.hasKey(String.format(AUTH_QRCODE, reqVO.getQrcodeId())));
    }

    @Test
    public void testPollAuthQrcode_waiting() {
        // 准备参数
        AuthQrcodePollReqVO reqVO = new AuthQrcodePollReqVO().setSecret(randomString());
        reqVO.setQrcodeId(randomString());
        // mock 数据（等待确认的二维码）
        authQrcodeRedisDAO.create(reqVO.getQrcodeId(), DigestUtil.sha256Hex(reqVO.getSecret()));

        // 调用
        Pair<AuthQrcodeStatusEnum, Long> result = authQrcodeService.pollAuthQrcode(reqVO);
        // 断言
        assertEquals(AuthQrcodeStatusEnum.WAITING, result.getKey());
        assertNull(result.getValue());
        // 断言：未确认时不删除二维码
        assertTrue(stringRedisTemplate.hasKey(String.format(AUTH_QRCODE, reqVO.getQrcodeId())));
    }

    @Test
    public void testPollAuthQrcode_secretInvalid() {
        // 准备参数
        AuthQrcodePollReqVO reqVO = new AuthQrcodePollReqVO().setSecret(randomString());
        reqVO.setQrcodeId(randomString());
        // mock 数据（已确认的二维码，凭证摘要与入参不一致）
        authQrcodeRedisDAO.create(reqVO.getQrcodeId(), DigestUtil.sha256Hex(randomString()));
        authQrcodeRedisDAO.confirm(reqVO.getQrcodeId(), randomLongId());

        // 调用，并断言异常
        assertServiceException(() -> authQrcodeService.pollAuthQrcode(reqVO), AUTH_QRCODE_INVALID);
        // 断言：凭证不正确时不删除二维码
        assertTrue(stringRedisTemplate.hasKey(String.format(AUTH_QRCODE, reqVO.getQrcodeId())));
    }

}
