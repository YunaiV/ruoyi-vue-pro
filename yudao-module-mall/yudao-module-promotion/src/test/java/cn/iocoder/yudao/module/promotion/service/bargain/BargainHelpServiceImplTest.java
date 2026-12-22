package cn.iocoder.yudao.module.promotion.service.bargain;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.promotion.controller.app.bargain.vo.help.AppBargainHelpCreateReqVO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.bargain.BargainActivityDO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.bargain.BargainHelpDO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.bargain.BargainRecordDO;
import cn.iocoder.yudao.module.promotion.dal.mysql.bargain.BargainHelpMapper;
import cn.iocoder.yudao.module.promotion.enums.bargain.BargainRecordStatusEnum;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link BargainHelpServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class BargainHelpServiceImplTest extends BaseMockitoUnitTest {

    /**
     * 助力用户编号
     */
    private static final Long HELP_USER_ID = 2L;
    /**
     * 砍价记录编号
     */
    private static final Long RECORD_ID = 100L;
    /**
     * 砍价活动编号
     */
    private static final Long ACTIVITY_ID = 10L;

    @InjectMocks
    private BargainHelpServiceImpl bargainHelpService;

    @Mock
    private BargainHelpMapper bargainHelpMapper;
    @Mock
    private BargainRecordService bargainRecordService;
    @Mock
    private BargainActivityService bargainActivityService;

    @Test
    public void testCreateBargainHelp_successInProgress() {
        // 准备参数
        AppBargainHelpCreateReqVO reqVO = new AppBargainHelpCreateReqVO().setRecordId(RECORD_ID);
        // mock 方法（当前 1000 分，底价 100 分，随机区间固定为 100 分）
        when(bargainRecordService.getBargainRecord(eq(RECORD_ID))).thenReturn(buildRecord(1000));
        when(bargainActivityService.getBargainActivity(eq(ACTIVITY_ID))).thenReturn(buildActivity());
        when(bargainHelpMapper.selectCountByUserIdAndActivityId(eq(HELP_USER_ID), eq(ACTIVITY_ID))).thenReturn(2L);
        when(bargainHelpMapper.selectByUserIdAndRecordId(eq(HELP_USER_ID), eq(RECORD_ID))).thenReturn(null);
        when(bargainHelpMapper.selectCountByRecordId(eq(RECORD_ID))).thenReturn(4L); // 未达助力人数上限 5
        when(bargainRecordService.updateBargainRecordBargainPrice(eq(RECORD_ID), eq(1000), eq(100), eq(false)))
                .thenReturn(true);

        // 调用
        BargainHelpDO help = bargainHelpService.createBargainHelp(HELP_USER_ID, reqVO);
        // 断言：助力记录
        assertEquals(HELP_USER_ID, help.getUserId());
        assertEquals(ACTIVITY_ID, help.getActivityId());
        assertEquals(RECORD_ID, help.getRecordId());
        assertEquals(100, help.getReducePrice());
        verify(bargainHelpMapper).insert(same(help));
        // 断言：砍价记录仍在进行中
        verify(bargainRecordService).updateBargainRecordBargainPrice(eq(RECORD_ID), eq(1000), eq(100), eq(false));
    }

    @Test
    public void testCreateBargainHelp_successReachHelpMaxCount() {
        // 准备参数
        AppBargainHelpCreateReqVO reqVO = new AppBargainHelpCreateReqVO().setRecordId(RECORD_ID);
        // mock 方法（本次助力后人数达到上限 5）
        when(bargainRecordService.getBargainRecord(eq(RECORD_ID))).thenReturn(buildRecord(1000));
        when(bargainActivityService.getBargainActivity(eq(ACTIVITY_ID))).thenReturn(buildActivity());
        when(bargainHelpMapper.selectCountByUserIdAndActivityId(eq(HELP_USER_ID), eq(ACTIVITY_ID))).thenReturn(0L);
        when(bargainHelpMapper.selectCountByRecordId(eq(RECORD_ID))).thenReturn(5L);
        when(bargainRecordService.updateBargainRecordBargainPrice(eq(RECORD_ID), eq(1000), eq(100), eq(true)))
                .thenReturn(true);

        // 调用
        BargainHelpDO help = bargainHelpService.createBargainHelp(HELP_USER_ID, reqVO);
        // 断言：砍价记录标记为成功
        assertEquals(100, help.getReducePrice());
        verify(bargainRecordService).updateBargainRecordBargainPrice(eq(RECORD_ID), eq(1000), eq(100), eq(true));
    }

    @Test
    public void testCreateBargainHelp_reducePriceTruncatedToMinPrice() {
        // 准备参数
        AppBargainHelpCreateReqVO reqVO = new AppBargainHelpCreateReqVO().setRecordId(RECORD_ID);
        // mock 方法（当前 150 分，底价 100 分，随机金额在 100~120 分之间，都会砍穿底价）
        when(bargainRecordService.getBargainRecord(eq(RECORD_ID))).thenReturn(buildRecord(150));
        when(bargainActivityService.getBargainActivity(eq(ACTIVITY_ID)))
                .thenReturn(buildActivity().setRandomMaxPrice(120));
        when(bargainHelpMapper.selectCountByUserIdAndActivityId(eq(HELP_USER_ID), eq(ACTIVITY_ID))).thenReturn(0L);
        when(bargainRecordService.updateBargainRecordBargainPrice(eq(RECORD_ID), eq(150), eq(50), eq(true)))
                .thenReturn(true);

        // 调用
        BargainHelpDO help = bargainHelpService.createBargainHelp(HELP_USER_ID, reqVO);
        // 断言：只砍到底价，并直接标记为成功
        assertEquals(50, help.getReducePrice());
        ArgumentCaptor<BargainHelpDO> captor = ArgumentCaptor.forClass(BargainHelpDO.class);
        verify(bargainHelpMapper).insert(captor.capture());
        assertEquals(50, captor.getValue().getReducePrice());
        verify(bargainRecordService).updateBargainRecordBargainPrice(eq(RECORD_ID), eq(150), eq(50), eq(true));
        // 断言：已到底价时不再统计助力人数
        verify(bargainHelpMapper, never()).selectCountByRecordId(anyLong());
    }

    @Test
    public void testCreateBargainHelp_recordNotExists() {
        // 准备参数
        AppBargainHelpCreateReqVO reqVO = new AppBargainHelpCreateReqVO().setRecordId(RECORD_ID);
        // mock 方法
        when(bargainRecordService.getBargainRecord(eq(RECORD_ID))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> bargainHelpService.createBargainHelp(HELP_USER_ID, reqVO),
                BARGAIN_RECORD_NOT_EXISTS);
        // 断言：未写入
        assertNoWrite();
    }

    @Test
    public void testCreateBargainHelp_recordNotInProgress() {
        // 准备参数
        AppBargainHelpCreateReqVO reqVO = new AppBargainHelpCreateReqVO().setRecordId(RECORD_ID);
        // mock 方法（砍价已成功）
        when(bargainRecordService.getBargainRecord(eq(RECORD_ID))).thenReturn(buildRecord(100)
                .setStatus(BargainRecordStatusEnum.SUCCESS.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> bargainHelpService.createBargainHelp(HELP_USER_ID, reqVO),
                BARGAIN_HELP_CREATE_FAIL_RECORD_NOT_IN_PROCESS);
        // 断言：未写入
        assertNoWrite();
    }

    @Test
    public void testCreateBargainHelp_self() {
        // 准备参数
        AppBargainHelpCreateReqVO reqVO = new AppBargainHelpCreateReqVO().setRecordId(RECORD_ID);
        // mock 方法（发起人给自己砍价）
        BargainRecordDO record = buildRecord(1000);
        when(bargainRecordService.getBargainRecord(eq(RECORD_ID))).thenReturn(record);

        // 调用，并断言异常
        assertServiceException(() -> bargainHelpService.createBargainHelp(record.getUserId(), reqVO),
                BARGAIN_HELP_CREATE_FAIL_RECORD_SELF);
        // 断言：未写入
        verifyNoInteractions(bargainActivityService);
        assertNoWrite();
    }

    @Test
    public void testCreateBargainHelp_helpLimit() {
        // 准备参数
        AppBargainHelpCreateReqVO reqVO = new AppBargainHelpCreateReqVO().setRecordId(RECORD_ID);
        // mock 方法（该用户在活动内已助力 3 次，达到上限）
        when(bargainRecordService.getBargainRecord(eq(RECORD_ID))).thenReturn(buildRecord(1000));
        when(bargainActivityService.getBargainActivity(eq(ACTIVITY_ID))).thenReturn(buildActivity());
        when(bargainHelpMapper.selectCountByUserIdAndActivityId(eq(HELP_USER_ID), eq(ACTIVITY_ID))).thenReturn(3L);

        // 调用，并断言异常
        assertServiceException(() -> bargainHelpService.createBargainHelp(HELP_USER_ID, reqVO),
                BARGAIN_HELP_CREATE_FAIL_LIMIT);
        // 断言：未写入
        assertNoWrite();
    }

    @Test
    public void testCreateBargainHelp_alreadyMinPrice() {
        // 准备参数
        AppBargainHelpCreateReqVO reqVO = new AppBargainHelpCreateReqVO().setRecordId(RECORD_ID);
        // mock 方法（记录仍在进行中，但金额已等于底价）
        when(bargainRecordService.getBargainRecord(eq(RECORD_ID))).thenReturn(buildRecord(100));
        when(bargainActivityService.getBargainActivity(eq(ACTIVITY_ID))).thenReturn(buildActivity());
        when(bargainHelpMapper.selectCountByUserIdAndActivityId(eq(HELP_USER_ID), eq(ACTIVITY_ID))).thenReturn(0L);

        // 调用，并断言异常
        assertServiceException(() -> bargainHelpService.createBargainHelp(HELP_USER_ID, reqVO),
                BARGAIN_HELP_CREATE_FAIL_RECORD_NOT_IN_PROCESS);
        // 断言：未写入
        assertNoWrite();
    }

    @Test
    public void testCreateBargainHelp_helpExists() {
        // 准备参数
        AppBargainHelpCreateReqVO reqVO = new AppBargainHelpCreateReqVO().setRecordId(RECORD_ID);
        // mock 方法（已助力过该记录）
        when(bargainRecordService.getBargainRecord(eq(RECORD_ID))).thenReturn(buildRecord(1000));
        when(bargainActivityService.getBargainActivity(eq(ACTIVITY_ID))).thenReturn(buildActivity());
        when(bargainHelpMapper.selectCountByUserIdAndActivityId(eq(HELP_USER_ID), eq(ACTIVITY_ID))).thenReturn(1L);
        when(bargainHelpMapper.selectByUserIdAndRecordId(eq(HELP_USER_ID), eq(RECORD_ID)))
                .thenReturn(BargainHelpDO.builder().id(1L).userId(HELP_USER_ID).recordId(RECORD_ID).build());

        // 调用，并断言异常
        assertServiceException(() -> bargainHelpService.createBargainHelp(HELP_USER_ID, reqVO),
                BARGAIN_HELP_CREATE_FAIL_HELP_EXISTS);
        // 断言：未写入
        assertNoWrite();
    }

    @Test
    public void testCreateBargainHelp_updatePriceConflict() {
        // 准备参数
        AppBargainHelpCreateReqVO reqVO = new AppBargainHelpCreateReqVO().setRecordId(RECORD_ID);
        // mock 方法（多人同时助力，按旧金额更新失败）
        when(bargainRecordService.getBargainRecord(eq(RECORD_ID))).thenReturn(buildRecord(1000));
        when(bargainActivityService.getBargainActivity(eq(ACTIVITY_ID))).thenReturn(buildActivity());
        when(bargainHelpMapper.selectCountByUserIdAndActivityId(eq(HELP_USER_ID), eq(ACTIVITY_ID))).thenReturn(0L);
        when(bargainHelpMapper.selectCountByRecordId(eq(RECORD_ID))).thenReturn(1L);
        when(bargainRecordService.updateBargainRecordBargainPrice(eq(RECORD_ID), eq(1000), eq(100), eq(false)))
                .thenReturn(false);

        // 调用，并断言异常
        assertServiceException(() -> bargainHelpService.createBargainHelp(HELP_USER_ID, reqVO),
                BARGAIN_HELP_CREATE_FAIL_CONFLICT);
        // 断言：抛出异常前已写入助力记录，由方法事务回滚
        verify(bargainHelpMapper).insert(any(BargainHelpDO.class));
    }

    /**
     * 断言拒绝时没有写入助力记录，也没有更新砍价金额
     */
    private void assertNoWrite() {
        verify(bargainHelpMapper, never()).insert(any(BargainHelpDO.class));
        verify(bargainRecordService, never()).updateBargainRecordBargainPrice(anyLong(), anyInt(), anyInt(), anyBoolean());
    }

    /**
     * 构建进行中的砍价记录，发起人编号为 1
     *
     * @param bargainPrice 当前砍价金额，单位：分
     * @return 砍价记录
     */
    private static BargainRecordDO buildRecord(Integer bargainPrice) {
        return new BargainRecordDO().setId(RECORD_ID).setUserId(1L).setActivityId(ACTIVITY_ID)
                .setBargainPrice(bargainPrice).setStatus(BargainRecordStatusEnum.IN_PROGRESS.getStatus());
    }

    /**
     * 构建砍价活动：底价 100 分，随机最大值 100 分，每人可助力 3 次，每条记录最多 5 人助力
     *
     * @return 砍价活动
     */
    private static BargainActivityDO buildActivity() {
        return new BargainActivityDO().setId(ACTIVITY_ID).setBargainMinPrice(100).setRandomMaxPrice(100)
                .setBargainCount(3).setHelpMaxCount(5);
    }

}
