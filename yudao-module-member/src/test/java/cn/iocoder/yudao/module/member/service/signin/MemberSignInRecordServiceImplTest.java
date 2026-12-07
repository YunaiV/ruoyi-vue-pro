package cn.iocoder.yudao.module.member.service.signin;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.member.controller.admin.signin.vo.record.MemberSignInRecordPageReqVO;
import cn.iocoder.yudao.module.member.controller.app.signin.vo.record.AppMemberSignInRecordSummaryRespVO;
import cn.iocoder.yudao.module.member.dal.dataobject.signin.MemberSignInConfigDO;
import cn.iocoder.yudao.module.member.dal.dataobject.signin.MemberSignInRecordDO;
import cn.iocoder.yudao.module.member.dal.dataobject.user.MemberUserDO;
import cn.iocoder.yudao.module.member.dal.mysql.signin.MemberSignInConfigMapper;
import cn.iocoder.yudao.module.member.dal.mysql.signin.MemberSignInRecordMapper;
import cn.iocoder.yudao.module.member.enums.MemberExperienceBizTypeEnum;
import cn.iocoder.yudao.module.member.enums.point.MemberPointBizTypeEnum;
import cn.iocoder.yudao.module.member.service.level.MemberLevelService;
import cn.iocoder.yudao.module.member.service.point.MemberPointRecordService;
import cn.iocoder.yudao.module.member.service.user.MemberUserService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.SIGN_IN_RECORD_TODAY_EXISTS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link MemberSignInRecordServiceImpl} 的单元测试类
 *
 * 签到记录、签到规则走真实的 Mapper 和 H2；积分、经验、会员三个 Service 是 Mock，只核对交给它们的入参
 *
 * @author 芋道源码
 */
@Import({MemberSignInRecordServiceImpl.class, MemberSignInConfigServiceImpl.class})
public class MemberSignInRecordServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;

    @Resource
    private MemberSignInRecordServiceImpl signInRecordService;

    @Resource
    private MemberSignInRecordMapper signInRecordMapper;
    @Resource
    private MemberSignInConfigMapper signInConfigMapper;

    @MockitoBean
    private MemberPointRecordService pointRecordService;
    @MockitoBean
    private MemberLevelService memberLevelService;
    @MockitoBean
    private MemberUserService memberUserService;

    // ========== createSignInRecord ==========

    @Test
    public void testCreateSignInRecord_firstDay() {
        // mock 数据（签到规则：故意乱序插入，奖励按天数匹配）
        insertConfig(2, 20, 2, CommonStatusEnum.ENABLE.getStatus());
        insertConfig(1, 10, 1, CommonStatusEnum.ENABLE.getStatus());
        insertConfig(3, 30, 3, CommonStatusEnum.ENABLE.getStatus());
        // mock 数据（另一个用户今天已经签到，不影响当前用户）
        insertRecord(OTHER_USER_ID, 2, LocalDateTime.now());

        // 调用
        MemberSignInRecordDO record = signInRecordService.createSignInRecord(USER_ID);
        // 断言：第 1 天，按第 1 天的规则奖励，并且已经落库
        assertSignInRecord(record, 1, 10, 1);
        assertSignInRecord(signInRecordMapper.selectById(record.getId()), 1, 10, 1);
        // 断言：发放积分和经验，业务编号是签到记录的编号
        verify(pointRecordService).createPointRecord(eq(USER_ID), eq(10),
                eq(MemberPointBizTypeEnum.SIGN), eq(String.valueOf(record.getId())));
        verify(memberLevelService).addExperience(eq(USER_ID), eq(1),
                eq(MemberExperienceBizTypeEnum.SIGN_IN), eq(String.valueOf(record.getId())));
    }

    @Test
    public void testCreateSignInRecord_continuous() {
        // mock 数据（签到规则）
        insertEnableConfigs();
        // mock 数据（昨天签到是第 1 天；更早的一条后插入、编号更大，用来区分「按时间取最近一条」）
        insertRecord(USER_ID, 1, LocalDateTime.now().minusDays(1));
        insertRecord(USER_ID, 3, LocalDateTime.now().minusDays(5));

        // 调用
        MemberSignInRecordDO record = signInRecordService.createSignInRecord(USER_ID);
        // 断言：接着昨天，第 2 天
        assertSignInRecord(signInRecordMapper.selectById(record.getId()), 2, 20, 2);
        verify(pointRecordService).createPointRecord(eq(USER_ID), eq(20),
                eq(MemberPointBizTypeEnum.SIGN), eq(String.valueOf(record.getId())));
        verify(memberLevelService).addExperience(eq(USER_ID), eq(2),
                eq(MemberExperienceBizTypeEnum.SIGN_IN), eq(String.valueOf(record.getId())));
    }

    @Test
    public void testCreateSignInRecord_notContinuous() {
        // mock 数据（签到规则）
        insertEnableConfigs();
        // mock 数据（前天签到是第 2 天，昨天没有签到）
        insertRecord(USER_ID, 2, LocalDateTime.now().minusDays(2));

        // 调用
        MemberSignInRecordDO record = signInRecordService.createSignInRecord(USER_ID);
        // 断言：断签后，重新从第 1 天开始
        assertSignInRecord(signInRecordMapper.selectById(record.getId()), 1, 10, 1);
    }

    @Test
    public void testCreateSignInRecord_exceedMaxDay() {
        // mock 数据（开启的规则最大到第 3 天；第 4 天的规则已关闭，不参与计算）
        insertEnableConfigs();
        insertConfig(4, 40, 4, CommonStatusEnum.DISABLE.getStatus());
        // mock 数据（昨天签到，已经是第 3 天）
        insertRecord(USER_ID, 3, LocalDateTime.now().minusDays(1));

        // 调用
        MemberSignInRecordDO record = signInRecordService.createSignInRecord(USER_ID);
        // 断言：超过开启规则的最大天数，开启下一轮，回到第 1 天
        assertSignInRecord(signInRecordMapper.selectById(record.getId()), 1, 10, 1);
    }

    @Test
    public void testCreateSignInRecord_dayWithoutConfig() {
        // mock 数据（签到规则：没有第 2 天）
        insertConfig(1, 10, 1, CommonStatusEnum.ENABLE.getStatus());
        insertConfig(3, 30, 3, CommonStatusEnum.ENABLE.getStatus());
        // mock 数据（昨天签到是第 1 天）
        insertRecord(USER_ID, 1, LocalDateTime.now().minusDays(1));

        // 调用
        MemberSignInRecordDO record = signInRecordService.createSignInRecord(USER_ID);
        // 断言：第 2 天没有规则，照常签到，但不奖励积分和经验
        assertSignInRecord(signInRecordMapper.selectById(record.getId()), 2, 0, 0);
        verifyNoInteractions(pointRecordService, memberLevelService);
    }

    @Test
    public void testCreateSignInRecord_onlyPoint() {
        // mock 数据（签到规则：只奖励积分）
        insertConfig(1, 10, 0, CommonStatusEnum.ENABLE.getStatus());

        // 调用
        MemberSignInRecordDO record = signInRecordService.createSignInRecord(USER_ID);
        // 断言：只增加积分，不增加经验
        assertSignInRecord(signInRecordMapper.selectById(record.getId()), 1, 10, 0);
        verify(pointRecordService).createPointRecord(eq(USER_ID), eq(10),
                eq(MemberPointBizTypeEnum.SIGN), eq(String.valueOf(record.getId())));
        verifyNoInteractions(memberLevelService);
    }

    @Test
    public void testCreateSignInRecord_todayExists() {
        // mock 数据（签到规则）
        insertEnableConfigs();
        // mock 数据（今天已经签到）
        insertRecord(USER_ID, 1, LocalDateTime.now());

        // 调用，并断言异常
        assertServiceException(() -> signInRecordService.createSignInRecord(USER_ID), SIGN_IN_RECORD_TODAY_EXISTS);
        // 断言：没有新增签到记录，也没有发放奖励
        assertEquals(1, signInRecordMapper.selectCount());
        verifyNoInteractions(pointRecordService, memberLevelService);
    }

    // ========== getSignInRecordSummary ==========

    @Test
    public void testGetSignInRecordSummary_neverSignIn() {
        // mock 数据（只有另一个用户签到过）
        insertRecord(OTHER_USER_ID, 3, LocalDateTime.now());

        // 调用
        AppMemberSignInRecordSummaryRespVO summary = signInRecordService.getSignInRecordSummary(USER_ID);
        // 断言
        assertSummary(summary, 0, 0, false);
    }

    @Test
    public void testGetSignInRecordSummary_todaySignIn() {
        // mock 数据（当前用户累计 3 天，今天签到是第 2 天）
        insertRecord(USER_ID, 4, LocalDateTime.now().minusDays(5));
        insertRecord(USER_ID, 1, LocalDateTime.now().minusDays(1));
        insertRecord(USER_ID, 2, LocalDateTime.now());
        // mock 数据（另一个用户的记录不计入）
        insertRecord(OTHER_USER_ID, 7, LocalDateTime.now());

        // 调用
        AppMemberSignInRecordSummaryRespVO summary = signInRecordService.getSignInRecordSummary(USER_ID);
        // 断言
        assertSummary(summary, 3, 2, true);
    }

    @Test
    public void testGetSignInRecordSummary_yesterdaySignIn() {
        // mock 数据（当前用户累计 2 天，昨天签到是第 2 天，今天还没有签到）
        insertRecord(USER_ID, 1, LocalDateTime.now().minusDays(2));
        insertRecord(USER_ID, 2, LocalDateTime.now().minusDays(1));

        // 调用
        AppMemberSignInRecordSummaryRespVO summary = signInRecordService.getSignInRecordSummary(USER_ID);
        // 断言：连续签到还没有中断
        assertSummary(summary, 2, 2, false);
    }

    @Test
    public void testGetSignInRecordSummary_notContinuous() {
        // mock 数据（当前用户累计 1 天，最近一次是前天）
        insertRecord(USER_ID, 4, LocalDateTime.now().minusDays(2));

        // 调用
        AppMemberSignInRecordSummaryRespVO summary = signInRecordService.getSignInRecordSummary(USER_ID);
        // 断言：已经断签，连续天数归零
        assertSummary(summary, 1, 0, false);
    }

    // ========== getSignInRecordPage ==========

    @Test
    public void testGetSignInRecordPage_app() {
        // mock 数据（当前用户两条，另一个用户一条）
        MemberSignInRecordDO record1 = insertRecord(USER_ID, 1, LocalDateTime.now().minusDays(1));
        MemberSignInRecordDO record2 = insertRecord(USER_ID, 2, LocalDateTime.now());
        insertRecord(OTHER_USER_ID, 1, LocalDateTime.now());

        // 调用
        PageResult<MemberSignInRecordDO> pageResult = signInRecordService.getSignInRecordPage(USER_ID, new PageParam());
        // 断言：只有当前用户的记录，按编号倒序
        assertEquals(2, pageResult.getTotal());
        assertEquals(Arrays.asList(record2.getId(), record1.getId()),
                convertList(pageResult.getList(), MemberSignInRecordDO::getId));
    }

    @Test
    public void testGetSignInRecordPage_admin_nickname() {
        // mock 数据（三个用户各一条）
        MemberSignInRecordDO record1 = insertRecord(USER_ID, 1, LocalDateTime.now());
        MemberSignInRecordDO record2 = insertRecord(OTHER_USER_ID, 2, LocalDateTime.now());
        insertRecord(3L, 3, LocalDateTime.now());
        // 准备参数
        MemberSignInRecordPageReqVO reqVO = new MemberSignInRecordPageReqVO().setNickname("芋道");
        // mock 方法（昵称匹配到前两个用户）
        when(memberUserService.getUserListByNickname(eq("芋道"))).thenReturn(Arrays.asList(
                new MemberUserDO().setId(USER_ID), new MemberUserDO().setId(OTHER_USER_ID)));

        // 调用
        PageResult<MemberSignInRecordDO> pageResult = signInRecordService.getSignInRecordPage(reqVO);
        // 断言：只有这两个用户的记录，按编号倒序
        assertEquals(2, pageResult.getTotal());
        assertEquals(Arrays.asList(record2.getId(), record1.getId()),
                convertList(pageResult.getList(), MemberSignInRecordDO::getId));
    }

    @Test
    public void testGetSignInRecordPage_admin_nicknameNotFound() {
        // mock 数据
        insertRecord(USER_ID, 1, LocalDateTime.now());
        // 准备参数
        MemberSignInRecordPageReqVO reqVO = new MemberSignInRecordPageReqVO().setNickname("芋道");
        // mock 方法（昵称没有匹配的用户）
        when(memberUserService.getUserListByNickname(eq("芋道"))).thenReturn(Collections.<MemberUserDO>emptyList());

        // 调用
        PageResult<MemberSignInRecordDO> pageResult = signInRecordService.getSignInRecordPage(reqVO);
        // 断言：返回空分页，而不是不带用户条件的全部记录
        assertEquals(0, pageResult.getTotal());
        assertTrue(pageResult.getList().isEmpty());
    }

    // ========== 私有方法 ==========

    /**
     * 插入开启的第 1、2、3 天的签到规则，奖励依次是 10 / 20 / 30 积分、1 / 2 / 3 经验
     */
    private void insertEnableConfigs() {
        insertConfig(1, 10, 1, CommonStatusEnum.ENABLE.getStatus());
        insertConfig(2, 20, 2, CommonStatusEnum.ENABLE.getStatus());
        insertConfig(3, 30, 3, CommonStatusEnum.ENABLE.getStatus());
    }

    private void insertConfig(Integer day, Integer point, Integer experience, Integer status) {
        signInConfigMapper.insert(new MemberSignInConfigDO().setDay(day).setPoint(point).setExperience(experience)
                .setStatus(status));
    }

    private MemberSignInRecordDO insertRecord(Long userId, Integer day, LocalDateTime createTime) {
        MemberSignInRecordDO record = new MemberSignInRecordDO().setUserId(userId).setDay(day)
                .setPoint(0).setExperience(0);
        record.setCreateTime(createTime);
        signInRecordMapper.insert(record);
        return record;
    }

    private static void assertSignInRecord(MemberSignInRecordDO record, Integer day, Integer point, Integer experience) {
        assertEquals(USER_ID, record.getUserId());
        assertEquals(day, record.getDay());
        assertEquals(point, record.getPoint());
        assertEquals(experience, record.getExperience());
    }

    private static void assertSummary(AppMemberSignInRecordSummaryRespVO summary,
                                      Integer totalDay, Integer continuousDay, Boolean todaySignIn) {
        assertEquals(totalDay, summary.getTotalDay());
        assertEquals(continuousDay, summary.getContinuousDay());
        assertEquals(todaySignIn, summary.getTodaySignIn());
    }

}
