package cn.iocoder.yudao.module.survey.service.sensitiveword;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.sensitiveword.vo.SurveySensitiveWordPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.sensitiveword.vo.SurveySensitiveWordSaveReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.sensitiveword.SurveySensitiveWordDO;
import cn.iocoder.yudao.module.survey.dal.mysql.sensitiveword.SurveySensitiveWordMapper;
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
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.SENSITIVE_WORD_DUPLICATED;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.SENSITIVE_WORD_NOT_EXISTS;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/**
 * {@link SurveySensitiveWordServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveySensitiveWordServiceImplTest extends BaseMockitoUnitTest {

    private static final Long TENANT_ID = 1L;
    private static final Long OTHER_TENANT_ID = 2L;

    @InjectMocks
    private SurveySensitiveWordServiceImpl sensitiveWordService;

    @Mock
    private SurveySensitiveWordMapper sensitiveWordMapper;

    @BeforeEach
    public void setUp() {
        // 默认开启多租户
        initSensitiveWordService(true);
        TenantContextHolder.setTenantId(TENANT_ID);
        // mock 方法（启用的敏感词）；部分用例不触发缓存加载
        lenient().when(sensitiveWordMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus()))
                .thenReturn(buildWords("badword", "刷单"));
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    public void testFindSensitiveWords_blank() {
        // 调用，并断言
        assertFound(null);
        assertFound("");
        assertFound(" \n");
        // 断言：不加载词库
        verifyNoInteractions(sensitiveWordMapper);
    }

    @Test
    public void testFindSensitiveWords_distinct() {
        // 调用，并断言：去重，并保持首次出现的顺序
        assertFound("刷单有 badword，刷单再有 badword", "刷单", "badword");

        // 调用，并断言：没有命中
        assertFound("正常的问卷标题");
    }

    @Test
    public void testFindSensitiveWords_emptyWords() {
        // mock 方法（没有启用的敏感词）
        mockWords();

        // 调用，并断言：不抛异常，也不使用依赖库内置的词表
        assertFound("刷单、赌博、色情 badword");
    }

    @Test
    public void testFindSensitiveWords_format() {
        // mock 方法
        mockWords("badword", "发票");

        // 调用，并断言：忽略大小写、全半角与繁简体，返回原文片段
        assertFound("BadWord", "BadWord");
        assertFound("ｂａｄｗｏｒｄ", "ｂａｄｗｏｒｄ");
        assertFound("代開發票", "發票");
    }

    @Test
    public void testFindSensitiveWords_builtInAllowWords() {
        // mock 方法（启用的词也在依赖库内置白名单里）
        mockWords("曹操", "恶搞", "幸运");

        // 调用，并断言：内置白名单不影响后台配置的词
        assertFound("曹操来了，拒绝恶搞，今天很幸运", "曹操", "恶搞", "幸运");
    }

    @Test
    public void testFindSensitiveWords_cache() {
        // 调用
        sensitiveWordService.findSensitiveWords("第一段文本");
        sensitiveWordService.findSensitiveWords("第二段文本");
        // 断言：首次调用时加载，之后复用缓存
        verify(sensitiveWordMapper).selectMaxUpdateTime(TENANT_ID);
        verifyLoadCount(1);
    }

    @Test
    public void testFindSensitiveWords_tenantIsolation() {
        // mock 方法（不同租户的词库）
        when(sensitiveWordMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus())).thenAnswer(invocation ->
                buildWords(TENANT_ID.equals(TenantContextHolder.getRequiredTenantId()) ? "firstbad" : "secondbad"));

        // 调用，并断言
        assertFound("firstbad secondbad", "firstbad");
        TenantContextHolder.setTenantId(OTHER_TENANT_ID);
        assertFound("firstbad secondbad", "secondbad");
        TenantContextHolder.setTenantId(TENANT_ID);
        assertFound("firstbad secondbad", "firstbad");
        // 断言：两个租户各加载一次，切回后复用缓存
        verifyLoadCount(2);
    }

    @Test
    public void testFindSensitiveWords_withoutTenantId() {
        // 准备参数
        TenantContextHolder.clear();

        // 调用，并断言异常
        assertThrows(NullPointerException.class, () -> sensitiveWordService.findSensitiveWords("刷单"));
        // 断言
        verifyNoInteractions(sensitiveWordMapper);
    }

    @Test
    public void testFindSensitiveWords_tenantDisabled() {
        // 准备参数：关闭多租户
        initSensitiveWordService(false);
        TenantContextHolder.clear();

        // 调用，并断言：有无租户编号都共用一份缓存
        assertFound("刷单", "刷单");
        assertNull(TenantContextHolder.getTenantId());
        TenantContextHolder.setTenantId(OTHER_TENANT_ID);
        assertFound("刷单", "刷单");
        verifyLoadCount(1);

        // mock 方法（删除后的词库）
        mockWords();

        // 调用
        sensitiveWordService.deleteSensitiveWordList(Arrays.asList(1L, 2L));
        // 断言：统一缓存已失效，租户上下文不变
        assertFound("刷单");
        assertEquals(OTHER_TENANT_ID, TenantContextHolder.getTenantId());
    }

    @Test
    public void testRefresh_changed() {
        // mock 方法（初始更新时间）
        when(sensitiveWordMapper.selectMaxUpdateTime(TENANT_ID)).thenReturn(LocalDateTime.of(2026, 9, 1, 0, 0));
        // 准备参数：预热缓存
        assertFound("newbad");
        // mock 方法（词库更新，并在刷新线程中断言租户编号）
        when(sensitiveWordMapper.selectMaxUpdateTime(TENANT_ID)).thenAnswer(invocation -> {
            assertEquals(TENANT_ID, TenantContextHolder.getTenantId());
            return LocalDateTime.of(2026, 9, 2, 0, 0);
        });
        mockWords("newbad");
        // 准备参数：切换到其他租户，避免刷新线程继承到相同的租户编号
        TenantContextHolder.setTenantId(OTHER_TENANT_ID);

        // 调用
        getCache().refresh(TENANT_ID);
        // 断言：异步刷新后，按最新的词库检测
        TenantContextHolder.setTenantId(TENANT_ID);
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertFound("newbad", "newbad"));
        assertFound("刷单");
    }

    @Test
    public void testRefresh_unchanged() {
        // mock 方法
        when(sensitiveWordMapper.selectMaxUpdateTime(TENANT_ID)).thenReturn(LocalDateTime.of(2026, 9, 1, 0, 0));
        // 准备参数：预热缓存
        assertFound("刷单", "刷单");

        // 调用
        getCache().refresh(TENANT_ID);
        // 断言：只查询更新时间，不重新读取词库
        verify(sensitiveWordMapper, timeout(5000).times(2)).selectMaxUpdateTime(TENANT_ID);
        assertFound("刷单", "刷单");
        verifyLoadCount(1);
    }

    @Test
    public void testRefresh_tenantDisabled() {
        // 准备参数：关闭多租户
        initSensitiveWordService(false);
        TenantContextHolder.clear();
        // mock 方法（初始更新时间）
        when(sensitiveWordMapper.selectMaxUpdateTime(0L)).thenReturn(LocalDateTime.of(2026, 9, 1, 0, 0));
        // 准备参数：预热缓存
        assertFound("newbad");
        // mock 方法（词库更新，并在刷新线程中断言没有租户编号）
        when(sensitiveWordMapper.selectMaxUpdateTime(0L)).thenAnswer(invocation -> {
            assertNull(TenantContextHolder.getTenantId());
            return LocalDateTime.of(2026, 9, 2, 0, 0);
        });
        mockWords("newbad");

        // 调用
        getCache().refresh(0L);
        // 断言
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertFound("newbad", "newbad"));
    }

    @Test
    public void testCreateSensitiveWord_success() {
        // 准备参数：预热缓存
        assertFound("newbad");
        // mock 方法
        when(sensitiveWordMapper.insert(any(SurveySensitiveWordDO.class))).thenAnswer(invocation -> {
            invocation.<SurveySensitiveWordDO>getArgument(0).setId(3L);
            return 1;
        });
        mockWords("badword", "刷单", "newbad");

        // 调用
        Long id = sensitiveWordService.createSensitiveWord(buildSaveReqVO(null, "newbad"));
        // 断言：缓存立即失效
        assertEquals(3L, id);
        assertFound("newbad 刷单", "newbad", "刷单");
        verifyLoadCount(2);
    }

    @Test
    public void testCreateSensitiveWord_duplicated() {
        // mock 方法
        when(sensitiveWordMapper.selectByWord("刷单")).thenReturn(buildWords("刷单").get(0));

        // 调用，并断言异常
        assertServiceException(() -> sensitiveWordService.createSensitiveWord(buildSaveReqVO(null, "刷单")),
                SENSITIVE_WORD_DUPLICATED, "刷单");
        // 断言
        verify(sensitiveWordMapper, never()).insert(any(SurveySensitiveWordDO.class));
    }

    @Test
    public void testUpdateSensitiveWord_success() {
        // 准备参数：预热缓存
        assertFound("刷单", "刷单");
        // mock 方法：词不变，只停用
        SurveySensitiveWordDO sensitiveWord = buildWords("刷单").get(0);
        when(sensitiveWordMapper.selectById(1L)).thenReturn(sensitiveWord);
        when(sensitiveWordMapper.selectByWord("刷单")).thenReturn(sensitiveWord);
        mockWords("badword");

        // 调用
        sensitiveWordService.updateSensitiveWord(buildSaveReqVO(1L, "刷单")
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));
        // 断言：缓存立即失效
        verify(sensitiveWordMapper).updateById(sensitiveWord.setStatus(CommonStatusEnum.DISABLE.getStatus()));
        assertFound("刷单");
        verifyLoadCount(2);
    }

    @Test
    public void testUpdateSensitiveWord_duplicated() {
        // mock 方法：其他敏感词已使用该词
        when(sensitiveWordMapper.selectById(2L)).thenReturn(buildWords("badword").get(0).setId(2L));
        when(sensitiveWordMapper.selectByWord("刷单")).thenReturn(buildWords("刷单").get(0));

        // 调用，并断言异常
        assertServiceException(() -> sensitiveWordService.updateSensitiveWord(buildSaveReqVO(2L, "刷单")),
                SENSITIVE_WORD_DUPLICATED, "刷单");
        // 断言
        verify(sensitiveWordMapper, never()).updateById(any(SurveySensitiveWordDO.class));
    }

    @Test
    public void testDeleteSensitiveWord_success() {
        // 准备参数：预热缓存
        assertFound("刷单", "刷单");
        // mock 方法
        when(sensitiveWordMapper.selectById(1L)).thenReturn(buildWords("刷单").get(0));
        mockWords("badword");

        // 调用
        sensitiveWordService.deleteSensitiveWord(1L);
        // 断言：缓存立即失效
        verify(sensitiveWordMapper).deleteById(1L);
        assertFound("刷单 badword", "badword");
        verifyLoadCount(2);
    }

    @Test
    public void testDeleteSensitiveWord_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> sensitiveWordService.deleteSensitiveWord(999L), SENSITIVE_WORD_NOT_EXISTS);
        assertServiceException(() -> sensitiveWordService.updateSensitiveWord(buildSaveReqVO(999L, "刷单")),
                SENSITIVE_WORD_NOT_EXISTS);
        // 断言
        verify(sensitiveWordMapper, never()).deleteById(anyLong());
        verify(sensitiveWordMapper, never()).updateById(any(SurveySensitiveWordDO.class));
    }

    @Test
    public void testDeleteSensitiveWordList() {
        // 准备参数：预热缓存
        assertFound("刷单", "刷单");

        // 调用：编号为空时不处理
        sensitiveWordService.deleteSensitiveWordList(Collections.emptyList());
        // 断言
        verify(sensitiveWordMapper, never()).deleteByIds(anyList());

        // mock 方法
        mockWords();

        // 调用
        sensitiveWordService.deleteSensitiveWordList(Arrays.asList(1L, 2L));
        // 断言：缓存立即失效
        verify(sensitiveWordMapper).deleteByIds(Arrays.asList(1L, 2L));
        assertFound("刷单 badword");
        verifyLoadCount(2);
    }

    @Test
    public void testGetSensitiveWord() {
        // 准备参数
        SurveySensitiveWordPageReqVO pageReqVO = new SurveySensitiveWordPageReqVO();
        // mock 方法
        SurveySensitiveWordDO sensitiveWord = buildWords("刷单").get(0);
        PageResult<SurveySensitiveWordDO> pageResult = new PageResult<>(Collections.singletonList(sensitiveWord), 1L);
        when(sensitiveWordMapper.selectById(1L)).thenReturn(sensitiveWord);
        when(sensitiveWordMapper.selectPage(pageReqVO)).thenReturn(pageResult);

        // 调用，并断言
        assertSame(sensitiveWord, sensitiveWordService.getSensitiveWord(1L));
        assertSame(pageResult, sensitiveWordService.getSensitiveWordPage(pageReqVO));
    }

    private void assertFound(String text, String... words) {
        assertEquals(Arrays.asList(words), sensitiveWordService.findSensitiveWords(text));
    }

    private void verifyLoadCount(int count) {
        verify(sensitiveWordMapper, times(count)).selectListByStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    private void mockWords(String... words) {
        when(sensitiveWordMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus())).thenReturn(buildWords(words));
    }

    private static List<SurveySensitiveWordDO> buildWords(String... words) {
        return convertList(Arrays.asList(words), word -> SurveySensitiveWordDO.builder().id(1L).word(word)
                .status(CommonStatusEnum.ENABLE.getStatus()).build());
    }

    private static SurveySensitiveWordSaveReqVO buildSaveReqVO(Long id, String word) {
        return new SurveySensitiveWordSaveReqVO().setId(id).setWord(word).setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    @SuppressWarnings("unchecked")
    private LoadingCache<Long, ?> getCache() {
        return (LoadingCache<Long, ?>) ReflectionTestUtils.getField(sensitiveWordService, "sensitiveWordBsCaches");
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
