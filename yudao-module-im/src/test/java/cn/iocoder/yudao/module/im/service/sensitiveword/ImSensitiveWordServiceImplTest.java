package cn.iocoder.yudao.module.im.service.sensitiveword;

import cn.hutool.core.collection.ListUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.im.controller.admin.manager.sensitiveword.vo.ImSensitiveWordSaveReqVO;
import cn.iocoder.yudao.module.im.dal.dataobject.sensitiveword.ImSensitiveWordDO;
import cn.iocoder.yudao.module.im.dal.mysql.sensitiveword.ImSensitiveWordMapper;
import com.google.common.cache.LoadingCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.im.enums.ErrorCodeConstants.MESSAGE_SENSITIVE_WORD_BLOCKED;
import static cn.iocoder.yudao.module.im.enums.ErrorCodeConstants.SENSITIVE_WORD_DUPLICATED;
import static cn.iocoder.yudao.module.im.enums.ErrorCodeConstants.SENSITIVE_WORD_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * {@link ImSensitiveWordServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class ImSensitiveWordServiceImplTest extends BaseMockitoUnitTest {

    private static final Long TENANT_ID = 1L;

    @InjectMocks
    private ImSensitiveWordServiceImpl sensitiveWordService;

    @Mock
    private ImSensitiveWordMapper imSensitiveWordMapper;

    @BeforeEach
    public void setUp() {
        // 默认开启多租户
        initSensitiveWordService(true);
        // 设置租户上下文
        TenantContextHolder.setTenantId(TENANT_ID);
        // mock 启用的敏感词，部分用例不触发缓存加载
        lenient().when(imSensitiveWordMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus()))
                .thenReturn(ListUtil.of(
                        ImSensitiveWordDO.builder().id(1L).word("badword")
                                .status(CommonStatusEnum.ENABLE.getStatus()).build(),
                        ImSensitiveWordDO.builder().id(2L).word("违禁词")
                                .status(CommonStatusEnum.ENABLE.getStatus()).build()
                ));
    }

    @AfterEach
    public void tearDown() {
        // 清理租户上下文
        TenantContextHolder.clear();
    }

    @Test
    public void testValidateText_null() {
        // 调用，并断言
        assertDoesNotThrow(() -> sensitiveWordService.validateText(null));
    }

    @Test
    public void testValidateText_empty() {
        // 调用，并断言
        assertDoesNotThrow(() -> sensitiveWordService.validateText(""));
    }

    @Test
    public void testValidateText_clean() {
        // 调用，并断言
        assertDoesNotThrow(() -> sensitiveWordService.validateText("hello world"));
    }

    @Test
    public void testValidateText_tenantDisabled() {
        // 准备上下文
        initSensitiveWordService(false);
        TenantContextHolder.clear();

        // 调用，并断言
        assertDoesNotThrow(() -> sensitiveWordService.validateText("hello world"));

        // 调用，并断言异常
        assertServiceException(() -> sensitiveWordService.validateText("this contains badword here"), MESSAGE_SENSITIVE_WORD_BLOCKED);
        // 断言
        assertNull(TenantContextHolder.getTenantId());
    }

    @Test
    public void testValidateText_tenantEnabledWithoutTenantId() {
        // 准备上下文
        TenantContextHolder.clear();

        // 调用，并断言异常
        assertThrows(NullPointerException.class, () -> sensitiveWordService.validateText("hello world"));
        // 断言
        verifyNoInteractions(imSensitiveWordMapper);
    }

    @Test
    public void testValidateText_tenantIsolation() {
        // mock 方法（不同租户的词库）
        when(imSensitiveWordMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus()))
                .thenAnswer(invocation -> Arrays.asList(ImSensitiveWordDO.builder()
                        .word(TenantContextHolder.getRequiredTenantId().equals(TENANT_ID) ? "firstbad" : "secondbad")
                        .build()));

        // 调用，并断言异常：当前租户的词库拦截 firstbad
        assertServiceException(() -> sensitiveWordService.validateText("firstbad"), MESSAGE_SENSITIVE_WORD_BLOCKED);
        // 断言
        // 当前租户的词库没有 secondbad，校验通过
        assertDoesNotThrow(() -> sensitiveWordService.validateText("secondbad"));

        // 准备参数：切换到租户 2
        TenantContextHolder.setTenantId(2L);
        // 租户 2 的词库没有 firstbad，校验通过
        assertDoesNotThrow(() -> sensitiveWordService.validateText("firstbad"));

        // 调用，并断言异常：租户 2 的词库拦截 secondbad
        assertServiceException(() -> sensitiveWordService.validateText("secondbad"), MESSAGE_SENSITIVE_WORD_BLOCKED);

        // 准备参数：切回原租户
        TenantContextHolder.setTenantId(TENANT_ID);

        // 调用，并断言异常：切回后仍拦截 firstbad
        assertServiceException(() -> sensitiveWordService.validateText("firstbad"), MESSAGE_SENSITIVE_WORD_BLOCKED);
        // 断言：两个租户各加载一次词库，切回后复用缓存
        verify(imSensitiveWordMapper, times(2)).selectListByStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    @Test
    public void testDeleteSensitiveWordList_tenantDisabled() {
        // 准备参数（上下文）：关闭租户，清空租户编号
        initSensitiveWordService(false);
        TenantContextHolder.clear();
        // 准备参数（缓存）：先校验一次，预热词库缓存
        sensitiveWordService.validateText("hello world");

        // 调用：携带租户编号时仍复用缓存
        TenantContextHolder.setTenantId(2L);
        sensitiveWordService.validateText("hello world");
        // 断言：只加载过一次词库
        verify(imSensitiveWordMapper).selectListByStatus(CommonStatusEnum.ENABLE.getStatus());

        // mock 方法（删除后的词库）
        when(imSensitiveWordMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus())).thenReturn(Collections.emptyList());

        // 调用：删除敏感词
        sensitiveWordService.deleteSensitiveWordList(ListUtil.of(1L, 2L));
        // 断言：缓存已刷新，上下文不变
        assertDoesNotThrow(() -> sensitiveWordService.validateText("badword"));
        verify(imSensitiveWordMapper, times(2)).selectListByStatus(CommonStatusEnum.ENABLE.getStatus());
        assertEquals(2L, TenantContextHolder.getTenantId());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testValidateText_tenantDisabledRefresh() {
        // 准备参数（上下文）：关闭租户，清空租户编号
        initSensitiveWordService(false);
        TenantContextHolder.clear();
        // mock 方法（初始更新时间）
        when(imSensitiveWordMapper.selectMaxUpdateTime(0L)).thenReturn(LocalDateTime.of(2026, 9, 1, 0, 0));
        // 准备参数（缓存）：先校验一次，预热词库缓存
        sensitiveWordService.validateText("hello world");
        // mock 方法（词库更新，并在刷新线程里断言没有租户编号）
        when(imSensitiveWordMapper.selectMaxUpdateTime(0L)).thenAnswer(invocation -> {
            assertNull(TenantContextHolder.getTenantId());
            return LocalDateTime.of(2026, 9, 2, 0, 0);
        });
        when(imSensitiveWordMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus()))
                .thenReturn(Arrays.asList(ImSensitiveWordDO.builder().word("newbad").build()));

        // 调用
        LoadingCache<Long, ?> cache = (LoadingCache<Long, ?>) ReflectionTestUtils.getField(
                sensitiveWordService, "sensitiveWordBsCaches");
        Object oldCache = cache.getUnchecked(0L);
        cache.refresh(0L);
        // 断言：缓存异步刷新
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            while (cache.getUnchecked(0L) == oldCache) {
                Thread.sleep(10);
            }
        });
        assertServiceException(() -> sensitiveWordService.validateText("newbad"), MESSAGE_SENSITIVE_WORD_BLOCKED);
        assertDoesNotThrow(() -> sensitiveWordService.validateText("badword"));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testValidateText_tenantEnabledRefresh() {
        // mock 方法（初始更新时间）
        when(imSensitiveWordMapper.selectMaxUpdateTime(TENANT_ID)).thenReturn(LocalDateTime.of(2026, 9, 1, 0, 0));
        // 准备参数（缓存）：先校验一次，预热词库缓存
        sensitiveWordService.validateText("hello world");
        // mock 方法（词库更新，并在刷新线程里断言是缓存键对应的租户编号）
        when(imSensitiveWordMapper.selectMaxUpdateTime(TENANT_ID)).thenAnswer(invocation -> {
            assertEquals(TENANT_ID, TenantContextHolder.getTenantId());
            return LocalDateTime.of(2026, 9, 2, 0, 0);
        });
        when(imSensitiveWordMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus()))
                .thenReturn(Arrays.asList(ImSensitiveWordDO.builder().word("newbad").build()));
        // 准备参数（上下文）：切换到租户 2，避免刷新线程继承到相同的租户编号
        TenantContextHolder.setTenantId(2L);

        // 调用
        LoadingCache<Long, ?> cache = (LoadingCache<Long, ?>) ReflectionTestUtils.getField(
                sensitiveWordService, "sensitiveWordBsCaches");
        Object oldCache = cache.getUnchecked(TENANT_ID);
        cache.refresh(TENANT_ID);
        // 断言：切回原租户，缓存异步刷新
        TenantContextHolder.setTenantId(TENANT_ID);
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            while (cache.getUnchecked(TENANT_ID) == oldCache) {
                Thread.sleep(10);
            }
        });
        assertServiceException(() -> sensitiveWordService.validateText("newbad"), MESSAGE_SENSITIVE_WORD_BLOCKED);
        assertDoesNotThrow(() -> sensitiveWordService.validateText("badword"));
    }

    @Test
    public void testValidateText_hitEnglish() {
        // 调用，并断言异常
        assertServiceException(() -> sensitiveWordService.validateText("this contains badword here"), MESSAGE_SENSITIVE_WORD_BLOCKED);
    }

    @Test
    public void testValidateText_hitChinese() {
        // 调用，并断言异常
        assertServiceException(() -> sensitiveWordService.validateText("这条消息里有违禁词哦"), MESSAGE_SENSITIVE_WORD_BLOCKED);
    }

    @Test
    public void testValidateText_builtInAllowWordsEnabled() {
        // mock 后台显式启用的词恰好也在依赖库内置白名单里
        when(imSensitiveWordMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus()))
                .thenReturn(ListUtil.of(
                        ImSensitiveWordDO.builder().id(1L).word("曹操")
                                .status(CommonStatusEnum.ENABLE.getStatus()).build(),
                        ImSensitiveWordDO.builder().id(2L).word("恶搞")
                                .status(CommonStatusEnum.ENABLE.getStatus()).build(),
                        ImSensitiveWordDO.builder().id(3L).word("幸运")
                                .status(CommonStatusEnum.ENABLE.getStatus()).build()
                ));

        // 调用，并断言内置白名单不屏蔽后台配置
        assertServiceException(() -> sensitiveWordService.validateText("曹操来了"), MESSAGE_SENSITIVE_WORD_BLOCKED);
        assertServiceException(() -> sensitiveWordService.validateText("拒绝恶搞"), MESSAGE_SENSITIVE_WORD_BLOCKED);
        assertServiceException(() -> sensitiveWordService.validateText("今天很幸运"), MESSAGE_SENSITIVE_WORD_BLOCKED);
        // 调用，并断言正常文本仍放行
        assertDoesNotThrow(() -> sensitiveWordService.validateText("hello world"));
    }

    @Test
    public void testValidateText_lazyLoadsCacheOnFirstCall() {
        // 调用
        sensitiveWordService.validateText("hello world");
        // 断言
        verify(imSensitiveWordMapper, times(1)).selectMaxUpdateTime(TENANT_ID);
        verify(imSensitiveWordMapper, times(1)).selectListByStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    @Test
    public void testValidateText_reusesCachedBsAcrossCalls() {
        // 调用
        sensitiveWordService.validateText("hello world");
        sensitiveWordService.validateText("another text");
        // 断言：复用缓存
        verify(imSensitiveWordMapper, times(1)).selectMaxUpdateTime(TENANT_ID);
        verify(imSensitiveWordMapper, times(1)).selectListByStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    @Test
    public void testCreateSensitiveWord_invalidatesCacheAndReloadsOnNextValidate() {
        // 准备缓存
        sensitiveWordService.validateText("hello world");
        verify(imSensitiveWordMapper, times(1)).selectListByStatus(CommonStatusEnum.ENABLE.getStatus());

        // mock 新增后的词库
        when(imSensitiveWordMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus()))
                .thenReturn(ListUtil.of(
                        ImSensitiveWordDO.builder().id(1L).word("badword")
                                .status(CommonStatusEnum.ENABLE.getStatus()).build(),
                        ImSensitiveWordDO.builder().id(2L).word("违禁词")
                                .status(CommonStatusEnum.ENABLE.getStatus()).build(),
                        ImSensitiveWordDO.builder().id(3L).word("newbad")
                                .status(CommonStatusEnum.ENABLE.getStatus()).build()
                ));
        when(imSensitiveWordMapper.selectByWord("newbad")).thenReturn(null);

        // 准备参数
        ImSensitiveWordSaveReqVO reqVO = new ImSensitiveWordSaveReqVO();
        reqVO.setWord("newbad");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());

        // 调用
        sensitiveWordService.createSensitiveWord(reqVO);
        // 断言：缓存已刷新
        assertServiceException(() -> sensitiveWordService.validateText("contains newbad here"), MESSAGE_SENSITIVE_WORD_BLOCKED);
        // 断言原有敏感词仍然生效
        assertServiceException(() -> sensitiveWordService.validateText("contains badword here"), MESSAGE_SENSITIVE_WORD_BLOCKED);

        // 断言词库重新加载
        verify(imSensitiveWordMapper, times(2)).selectListByStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    @Test
    public void testCreateSensitiveWord_duplicateWord_throws() {
        // mock 同名敏感词
        when(imSensitiveWordMapper.selectByWord("dup")).thenReturn(
                ImSensitiveWordDO.builder().id(99L).word("dup")
                        .status(CommonStatusEnum.ENABLE.getStatus()).build());

        // 准备参数
        ImSensitiveWordSaveReqVO reqVO = new ImSensitiveWordSaveReqVO();
        reqVO.setWord("dup");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());

        // 调用，并断言异常
        assertServiceException(() -> sensitiveWordService.createSensitiveWord(reqVO), SENSITIVE_WORD_DUPLICATED, reqVO.getWord());
        // 断言
        verify(imSensitiveWordMapper, never()).insert(any(ImSensitiveWordDO.class));
    }

    @Test
    public void testUpdateSensitiveWord_invalidatesCache() {
        // 准备缓存
        sensitiveWordService.validateText("hello world");
        verify(imSensitiveWordMapper, times(1)).selectListByStatus(CommonStatusEnum.ENABLE.getStatus());

        // mock 原敏感词
        when(imSensitiveWordMapper.selectById(1L)).thenReturn(
                ImSensitiveWordDO.builder().id(1L).word("badword")
                        .status(CommonStatusEnum.ENABLE.getStatus()).build());
        when(imSensitiveWordMapper.selectByWord("updatedbad")).thenReturn(null);
        // mock 修改后的词库
        when(imSensitiveWordMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus()))
                .thenReturn(ListUtil.of(
                        ImSensitiveWordDO.builder().id(1L).word("updatedbad")
                                .status(CommonStatusEnum.ENABLE.getStatus()).build()
                ));

        // 准备参数
        ImSensitiveWordSaveReqVO reqVO = new ImSensitiveWordSaveReqVO();
        reqVO.setId(1L);
        reqVO.setWord("updatedbad");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());

        // 调用
        sensitiveWordService.updateSensitiveWord(reqVO);
        // 断言：缓存已刷新
        assertServiceException(() -> sensitiveWordService.validateText("contains updatedbad here"), MESSAGE_SENSITIVE_WORD_BLOCKED);

        // 断言词库重新加载
        verify(imSensitiveWordMapper, times(2)).selectListByStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    @Test
    public void testDeleteSensitiveWord_invalidatesCache() {
        // 准备缓存
        sensitiveWordService.validateText("hello world");
        verify(imSensitiveWordMapper, times(1)).selectListByStatus(CommonStatusEnum.ENABLE.getStatus());

        // mock 原敏感词
        when(imSensitiveWordMapper.selectById(1L)).thenReturn(
                ImSensitiveWordDO.builder().id(1L).word("badword")
                        .status(CommonStatusEnum.ENABLE.getStatus()).build());
        // mock 删除后的词库
        when(imSensitiveWordMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus()))
                .thenReturn(ListUtil.of(
                        ImSensitiveWordDO.builder().id(2L).word("违禁词")
                                .status(CommonStatusEnum.ENABLE.getStatus()).build()
                ));

        // 调用
        sensitiveWordService.deleteSensitiveWord(1L);
        // 断言：缓存已刷新
        assertDoesNotThrow(() -> sensitiveWordService.validateText("contains badword here"));
        // 断言未删除的敏感词仍然生效
        assertServiceException(() -> sensitiveWordService.validateText("这条消息里有违禁词哦"), MESSAGE_SENSITIVE_WORD_BLOCKED);

        // 断言词库重新加载
        verify(imSensitiveWordMapper, times(2)).selectListByStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    @Test
    public void testDeleteSensitiveWord_notExists_throws() {
        // mock 敏感词不存在
        when(imSensitiveWordMapper.selectById(999L)).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> sensitiveWordService.deleteSensitiveWord(999L), SENSITIVE_WORD_NOT_EXISTS);
        // 断言
        verify(imSensitiveWordMapper, never()).deleteById(anyLong());
    }

    @Test
    public void testDeleteSensitiveWordList_invalidatesCache() {
        // 准备缓存
        sensitiveWordService.validateText("hello world");
        verify(imSensitiveWordMapper, times(1)).selectListByStatus(CommonStatusEnum.ENABLE.getStatus());

        // mock 删除后的词库
        when(imSensitiveWordMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus()))
                .thenReturn(ListUtil.of());

        // 调用
        sensitiveWordService.deleteSensitiveWordList(ListUtil.of(1L, 2L));

        // 断言缓存已刷新
        assertDoesNotThrow(() -> sensitiveWordService.validateText("contains badword here"));
        assertDoesNotThrow(() -> sensitiveWordService.validateText("这条消息里有违禁词哦"));
        // 断言
        verify(imSensitiveWordMapper, times(1)).deleteByIds(ListUtil.of(1L, 2L));
        verify(imSensitiveWordMapper, times(2)).selectListByStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    @Test
    public void testDeleteSensitiveWordList_emptyIds_skip() {
        // 调用
        sensitiveWordService.deleteSensitiveWordList(ListUtil.of());
        // 断言
        verify(imSensitiveWordMapper, never()).deleteByIds(anyList());
    }

    /**
     * 按指定的多租户开关初始化 Service；静态 mock 只在当前线程、初始化期间生效
     */
    private void initSensitiveWordService(boolean tenantEnable) {
        try (MockedStatic<TenantUtils> tenantUtils = mockStatic(TenantUtils.class)) {
            tenantUtils.when(TenantUtils::isTenantEnable).thenReturn(tenantEnable);
            sensitiveWordService.init();
        }
    }

}
