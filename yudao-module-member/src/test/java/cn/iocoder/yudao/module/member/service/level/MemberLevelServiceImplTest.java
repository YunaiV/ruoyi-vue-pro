package cn.iocoder.yudao.module.member.service.level;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.collection.ArrayUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.member.controller.admin.level.vo.level.MemberLevelListReqVO;
import cn.iocoder.yudao.module.member.controller.admin.level.vo.level.MemberLevelSaveReqVO;
import cn.iocoder.yudao.module.member.controller.admin.user.vo.MemberUserUpdateLevelReqVO;
import cn.iocoder.yudao.module.member.dal.dataobject.level.MemberLevelDO;
import cn.iocoder.yudao.module.member.dal.dataobject.level.MemberLevelRecordDO;
import cn.iocoder.yudao.module.member.dal.dataobject.user.MemberUserDO;
import cn.iocoder.yudao.module.member.dal.mysql.level.MemberLevelMapper;
import cn.iocoder.yudao.module.member.enums.MemberExperienceBizTypeEnum;
import cn.iocoder.yudao.module.member.service.user.MemberUserService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.function.Consumer;

import static cn.hutool.core.util.RandomUtil.randomInt;
import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.*;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// TODO 芋艿：完全 review 完，在去 review 单测
/**
 * {@link MemberLevelServiceImpl} 的单元测试类
 *
 * @author owen
 */
@Import(MemberLevelServiceImpl.class)
public class MemberLevelServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MemberLevelServiceImpl levelService;

    @Resource
    private MemberLevelMapper memberlevelMapper;

    @MockitoBean
    private MemberLevelRecordService memberLevelRecordService;
    @MockitoBean
    private MemberExperienceRecordService memberExperienceRecordService;
    @MockitoBean
    private MemberUserService memberUserService;

    @Test
    public void testCreateLevel_success() {
        // 准备参数（带上编号，创建时不使用）
        MemberLevelSaveReqVO reqVO = randomPojo(MemberLevelSaveReqVO.class, o -> {
            o.setId(Long.MAX_VALUE);
            o.setDiscountPercent(randomInt());
            o.setIcon(randomURL());
            o.setBackgroundUrl(randomURL());
            o.setStatus(randomCommonStatus());
        });

        // 调用
        Long levelId = levelService.createLevel(reqVO);
        // 断言
        assertNotNull(levelId);
        assertNotEquals(reqVO.getId(), levelId);
        MemberLevelDO level = memberlevelMapper.selectById(levelId);
        assertPojoEquals(reqVO, level, "id");
    }

    @Test
    public void testUpdateLevel_success() {
        // mock 数据
        MemberLevelDO dbLevel = randomPojo(MemberLevelDO.class);
        memberlevelMapper.insert(dbLevel);// @Sql: 先插入出一条存在的数据
        // 准备参数
        MemberLevelSaveReqVO reqVO = randomPojo(MemberLevelSaveReqVO.class, o -> {
            o.setId(dbLevel.getId()); // 设置更新的 ID
            // 以下要保持一致
            o.setName(dbLevel.getName());
            o.setLevel(dbLevel.getLevel());
            o.setExperience(dbLevel.getExperience());
            // 以下是要修改的字段
            o.setDiscountPercent(randomInt());
            o.setIcon(randomURL());
            o.setBackgroundUrl(randomURL());
            o.setStatus(randomCommonStatus());
        });

        // 调用
        levelService.updateLevel(reqVO);
        // 断言
        MemberLevelDO level = memberlevelMapper.selectById(reqVO.getId()); // 获取最新的
        assertPojoEquals(reqVO, level);
    }

    @Test
    public void testUpdateLevel_notExists() {
        // 准备参数
        MemberLevelSaveReqVO reqVO = randomPojo(MemberLevelSaveReqVO.class);

        // 调用，并断言异常
        assertServiceException(() -> levelService.updateLevel(reqVO), LEVEL_NOT_EXISTS);
    }

    @Test
    public void testDeleteLevel_success() {
        // mock 数据
        MemberLevelDO dbLevel = randomPojo(MemberLevelDO.class);
        memberlevelMapper.insert(dbLevel);// @Sql: 先插入出一条存在的数据
        // 准备参数
        Long id = dbLevel.getId();

        // 调用
        levelService.deleteLevel(id);
        // 断言：数据已经被删除
        assertNull(memberlevelMapper.selectById(id));
    }

    @Test
    public void testDeleteLevel_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> levelService.deleteLevel(id), LEVEL_NOT_EXISTS);
    }

    @Test
    public void testGetLevelList() {
        // mock 数据
        MemberLevelDO dbLevel = randomPojo(MemberLevelDO.class, o -> { // 等会查询到
            o.setName("黄金会员");
            o.setStatus(1);
        });
        memberlevelMapper.insert(dbLevel);
        // 测试 name 不匹配
        memberlevelMapper.insert(cloneIgnoreId(dbLevel, o -> o.setName("")));
        // 测试 status 不匹配
        memberlevelMapper.insert(cloneIgnoreId(dbLevel, o -> o.setStatus(0)));
        // 准备参数
        MemberLevelListReqVO reqVO = new MemberLevelListReqVO();
        reqVO.setName("黄金会员");
        reqVO.setStatus(1);

        // 调用
        List<MemberLevelDO> list = levelService.getLevelList(reqVO);
        // 断言
        assertEquals(1, list.size());
        assertPojoEquals(dbLevel, list.get(0));
    }

    @Test
    public void testCreateLevel_nameUnique() {
        // 准备参数
        String name = randomString();
        // mock 数据
        memberlevelMapper.insert(randomLevelDO(o -> o.setName(name)));
        List<MemberLevelDO> list = memberlevelMapper.selectList();

        // 调用，并断言异常
        assertServiceException(() -> levelService.validateNameUnique(list, null, name), LEVEL_NAME_EXISTS, name);
    }

    @Test
    public void testUpdateLevel_nameUnique() {
        // 准备参数
        Long id = randomLongId();
        String name = randomString();
        // mock 数据
        memberlevelMapper.insert(randomLevelDO(o -> o.setName(name)));
        List<MemberLevelDO> list = memberlevelMapper.selectList();

        // 调用，并断言异常
        assertServiceException(() -> levelService.validateNameUnique(list, id, name), LEVEL_NAME_EXISTS, name);
    }

    @Test
    public void testCreateLevel_levelUnique() {
        // 准备参数
        Integer level = randomInteger();
        String name = randomString();
        // mock 数据
        memberlevelMapper.insert(randomLevelDO(o -> {
            o.setLevel(level);
            o.setName(name);
        }));
        List<MemberLevelDO> list = memberlevelMapper.selectList();

        // 调用，并断言异常
        assertServiceException(() -> levelService.validateLevelUnique(list, null, level), LEVEL_VALUE_EXISTS, level, name);
    }

    @Test
    public void testUpdateLevel_levelUnique() {
        // 准备参数
        Long id = randomLongId();
        Integer level = randomInteger();
        String name = randomString();
        // mock 数据
        memberlevelMapper.insert(randomLevelDO(o -> {
            o.setLevel(level);
            o.setName(name);
        }));
        List<MemberLevelDO> list = memberlevelMapper.selectList();

        // 调用，并断言异常
        assertServiceException(() -> levelService.validateLevelUnique(list, id, level), LEVEL_VALUE_EXISTS, level, name);
    }

    @Test
    public void testCreateLevel_experienceOutRange() {
        // 准备参数
        int level = 10;
        int experience = 10;
        String name = randomString();
        // mock 数据
        memberlevelMapper.insert(randomLevelDO(o -> {
            o.setLevel(level);
            o.setExperience(experience);
            o.setName(name);
        }));
        List<MemberLevelDO> list = memberlevelMapper.selectList();

        // 调用，并断言异常
        assertServiceException(() -> levelService.validateExperienceOutRange(list, null, level + 1, experience - 1), LEVEL_EXPERIENCE_MIN, name, level);

        // 调用，并断言异常
        assertServiceException(() -> levelService.validateExperienceOutRange(list, null, level - 1, experience + 1), LEVEL_EXPERIENCE_MAX, name, level);
    }

    @Test
    public void testUpdateLevel_experienceOutRange() {
        // 准备参数
        int level = 10;
        int experience = 10;
        Long id = randomLongId();
        String name = randomString();
        // mock 数据
        memberlevelMapper.insert(randomLevelDO(o -> {
            o.setLevel(level);
            o.setExperience(experience);
            o.setName(name);
        }));
        List<MemberLevelDO> list = memberlevelMapper.selectList();

        // 调用，并断言异常
        assertServiceException(() -> levelService.validateExperienceOutRange(list, id, level + 1, experience - 1), LEVEL_EXPERIENCE_MIN, name, level);

        // 调用，并断言异常
        assertServiceException(() -> levelService.validateExperienceOutRange(list, id, level - 1, experience + 1), LEVEL_EXPERIENCE_MAX, name, level);
    }

    @Test
    public void testDeleteLevel_hasUser() {
        // mock 数据
        MemberLevelDO dbLevel = randomLevelDO();
        memberlevelMapper.insert(dbLevel);
        // 准备参数
        Long id = dbLevel.getId();
        // mock 方法（等级下有用户）
        when(memberUserService.getUserCountByLevelId(eq(id))).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> levelService.deleteLevel(id), LEVEL_HAS_USER);
        // 断言：等级没有被删除
        assertNotNull(memberlevelMapper.selectById(id));
    }

    @Test
    public void testAddExperience_levelUp() {
        // mock 数据（等级：1 级 100 经验、2 级 200 经验，3 级 300 经验但已关闭）
        insertLevel(1, 100, CommonStatusEnum.ENABLE.getStatus());
        MemberLevelDO level2 = insertLevel(2, 200, CommonStatusEnum.ENABLE.getStatus());
        insertLevel(3, 300, CommonStatusEnum.DISABLE.getStatus());
        // mock 方法（用户：90 经验，还没有等级）
        MemberUserDO user = new MemberUserDO().setId(randomLongId()).setExperience(90);
        when(memberUserService.getUser(eq(user.getId()))).thenReturn(user);

        // 调用
        levelService.addExperience(user.getId(), 260, MemberExperienceBizTypeEnum.ORDER_GIVE, "1024");
        // 断言：经验记录
        verify(memberExperienceRecordService).createExperienceRecord(eq(user.getId()), eq(260), eq(350),
                eq(MemberExperienceBizTypeEnum.ORDER_GIVE), eq("1024"));
        // 断言：等级记录。350 经验够得上 3 级，但 3 级已关闭，只升到 2 级
        verify(memberLevelRecordService).createLevelRecord(argThat((MemberLevelRecordDO record) ->
                record.getUserId().equals(user.getId()) && record.getLevelId().equals(level2.getId())
                        && record.getLevel().equals(2)
                        && record.getDiscountPercent().equals(level2.getDiscountPercent())
                        && record.getUserExperience().equals(350)));
        // 断言：用户的等级和经验
        verify(memberUserService).updateUserLevel(eq(user.getId()), eq(level2.getId()), eq(350));
    }

    @Test
    public void testAddExperience_levelUnchanged() {
        // mock 数据
        MemberLevelDO level1 = insertLevel(1, 100, CommonStatusEnum.ENABLE.getStatus());
        insertLevel(2, 200, CommonStatusEnum.ENABLE.getStatus());
        // mock 方法（用户：1 级，100 经验）
        MemberUserDO user = new MemberUserDO().setId(randomLongId()).setLevelId(level1.getId()).setExperience(100);
        when(memberUserService.getUser(eq(user.getId()))).thenReturn(user);

        // 调用
        levelService.addExperience(user.getId(), 10, MemberExperienceBizTypeEnum.SIGN_IN, "1024");
        // 断言：经验增加，等级不变，不产生等级记录
        verify(memberExperienceRecordService).createExperienceRecord(eq(user.getId()), eq(10), eq(110),
                eq(MemberExperienceBizTypeEnum.SIGN_IN), eq("1024"));
        verify(memberLevelRecordService, never()).createLevelRecord(any());
        verify(memberUserService).updateUserLevel(eq(user.getId()), eq(level1.getId()), eq(110));
    }

    @Test
    public void testAddExperience_reduce() {
        // mock 数据
        insertLevel(1, 100, CommonStatusEnum.ENABLE.getStatus());
        // mock 方法（用户：30 经验，还没有等级）
        MemberUserDO user = new MemberUserDO().setId(randomLongId()).setExperience(30);
        when(memberUserService.getUser(eq(user.getId()))).thenReturn(user);

        // 调用：扣减类的业务类型，传入的是正数
        levelService.addExperience(user.getId(), 50, MemberExperienceBizTypeEnum.ORDER_GIVE_CANCEL, "1024");
        // 断言：按负数记录；经验不够扣时，最多扣到 0
        verify(memberExperienceRecordService).createExperienceRecord(eq(user.getId()), eq(-50), eq(0),
                eq(MemberExperienceBizTypeEnum.ORDER_GIVE_CANCEL), eq("1024"));
        verify(memberLevelRecordService, never()).createLevelRecord(any());
        verify(memberUserService).updateUserLevel(eq(user.getId()), isNull(), eq(0));
    }

    @Test
    public void testAddExperience_zero() {
        // 调用
        levelService.addExperience(randomLongId(), 0, MemberExperienceBizTypeEnum.SIGN_IN, "1024");
        // 断言：经验为 0 时不做任何处理
        verifyNoInteractions(memberUserService, memberExperienceRecordService, memberLevelRecordService);
    }

    @Test
    public void testUpdateUserLevel_success() {
        // mock 数据
        MemberLevelDO level = insertLevel(2, 200, CommonStatusEnum.ENABLE.getStatus());
        // mock 方法（用户：90 经验，还没有等级）
        MemberUserDO user = new MemberUserDO().setId(randomLongId()).setExperience(90);
        when(memberUserService.getUser(eq(user.getId()))).thenReturn(user);
        // 准备参数
        MemberUserUpdateLevelReqVO reqVO = new MemberUserUpdateLevelReqVO().setId(user.getId())
                .setLevelId(level.getId()).setReason("推广需要");

        // 调用
        levelService.updateUserLevel(reqVO);
        // 断言：等级记录
        verify(memberLevelRecordService).createLevelRecord(argThat((MemberLevelRecordDO record) ->
                record.getUserId().equals(user.getId()) && record.getLevelId().equals(level.getId())
                        && record.getLevel().equals(2) && record.getUserExperience().equals(200)
                        && "推广需要".equals(record.getRemark())));
        // 断言：经验记录。会员的经验直接调整为该等级的升级经验
        verify(memberExperienceRecordService).createExperienceRecord(eq(user.getId()), eq(110), eq(200),
                eq(MemberExperienceBizTypeEnum.ADMIN), anyString());
        // 断言：用户的等级和经验
        verify(memberUserService).updateUserLevel(eq(user.getId()), eq(level.getId()), eq(200));
    }

    @Test
    public void testUpdateUserLevel_cancel() {
        // mock 数据
        MemberLevelDO level = insertLevel(2, 200, CommonStatusEnum.ENABLE.getStatus());
        // mock 方法（用户：2 级，200 经验）
        MemberUserDO user = new MemberUserDO().setId(randomLongId()).setLevelId(level.getId()).setExperience(200);
        when(memberUserService.getUser(eq(user.getId()))).thenReturn(user);
        // 准备参数（等级编号为空，表示取消等级）
        MemberUserUpdateLevelReqVO reqVO = new MemberUserUpdateLevelReqVO().setId(user.getId()).setReason("违规处理");

        // 调用
        levelService.updateUserLevel(reqVO);
        // 断言：等级记录不带等级，会员经验清零
        verify(memberLevelRecordService).createLevelRecord(argThat((MemberLevelRecordDO record) ->
                record.getUserId().equals(user.getId()) && record.getLevelId() == null
                        && record.getUserExperience().equals(0)));
        verify(memberExperienceRecordService).createExperienceRecord(eq(user.getId()), eq(-200), eq(0),
                eq(MemberExperienceBizTypeEnum.ADMIN), anyString());
        verify(memberUserService).updateUserLevel(eq(user.getId()), isNull(), eq(0));
    }

    @Test
    public void testUpdateUserLevel_unchanged() {
        // mock 数据
        MemberLevelDO level = insertLevel(2, 200, CommonStatusEnum.ENABLE.getStatus());
        // mock 方法（用户已经是这个等级）
        MemberUserDO user = new MemberUserDO().setId(randomLongId()).setLevelId(level.getId()).setExperience(260);
        when(memberUserService.getUser(eq(user.getId()))).thenReturn(user);
        // 准备参数
        MemberUserUpdateLevelReqVO reqVO = new MemberUserUpdateLevelReqVO().setId(user.getId())
                .setLevelId(level.getId()).setReason("推广需要");

        // 调用
        levelService.updateUserLevel(reqVO);
        // 断言：等级没有变化时，不产生记录，也不改用户
        verifyNoInteractions(memberLevelRecordService, memberExperienceRecordService);
        verify(memberUserService, never()).updateUserLevel(any(), any(), any());
    }

    @Test
    public void testUpdateUserLevel_unchangedLevelDisabled() {
        // mock 数据（等级已停用）
        MemberLevelDO level = insertLevel(2, 200, CommonStatusEnum.DISABLE.getStatus());
        // mock 方法（用户已经是这个等级）
        MemberUserDO user = new MemberUserDO().setId(randomLongId()).setLevelId(level.getId()).setExperience(260);
        when(memberUserService.getUser(eq(user.getId()))).thenReturn(user);
        // 准备参数（等级没有变化）
        MemberUserUpdateLevelReqVO reqVO = new MemberUserUpdateLevelReqVO().setId(user.getId())
                .setLevelId(level.getId()).setReason("推广需要");

        // 调用，并断言异常
        assertServiceException(() -> levelService.updateUserLevel(reqVO), LEVEL_IS_DISABLE, level.getName());
        // 断言：不产生记录，也不改用户
        verifyNoInteractions(memberLevelRecordService, memberExperienceRecordService);
        verify(memberUserService, never()).updateUserLevel(any(), any(), any());
    }

    @Test
    public void testUpdateUserLevel_unchangedWithoutLevel() {
        // mock 方法（用户的等级编号为 0，代表没有等级）
        MemberUserDO user = new MemberUserDO().setId(randomLongId()).setLevelId(0L).setExperience(0);
        when(memberUserService.getUser(eq(user.getId()))).thenReturn(user);
        // 准备参数
        MemberUserUpdateLevelReqVO reqVO = new MemberUserUpdateLevelReqVO().setId(user.getId())
                .setLevelId(0L).setReason("推广需要");

        // 调用
        levelService.updateUserLevel(reqVO);
        // 断言：没有等级时不校验启用，不产生记录，也不改用户
        verifyNoInteractions(memberLevelRecordService, memberExperienceRecordService);
        verify(memberUserService, never()).updateUserLevel(any(), any(), any());
    }

    @Test
    public void testUpdateUserLevel_userNotExists() {
        // 准备参数
        MemberUserUpdateLevelReqVO reqVO = new MemberUserUpdateLevelReqVO().setId(randomLongId())
                .setLevelId(randomLongId()).setReason("推广需要");

        // 调用，并断言异常
        assertServiceException(() -> levelService.updateUserLevel(reqVO), USER_NOT_EXISTS);
    }

    @Test
    public void testUpdateUserLevel_levelNotExists() {
        // mock 方法（用户：90 经验，还没有等级）
        MemberUserDO user = new MemberUserDO().setId(randomLongId()).setExperience(90);
        when(memberUserService.getUser(eq(user.getId()))).thenReturn(user);
        // 准备参数（等级不存在）
        MemberUserUpdateLevelReqVO reqVO = new MemberUserUpdateLevelReqVO().setId(user.getId())
                .setLevelId(randomLongId()).setReason("推广需要");

        // 调用，并断言异常
        assertServiceException(() -> levelService.updateUserLevel(reqVO), LEVEL_NOT_EXISTS);
        // 断言：不产生记录，也不改用户
        verifyNoInteractions(memberLevelRecordService, memberExperienceRecordService);
        verify(memberUserService, never()).updateUserLevel(any(), any(), any());
    }

    @Test
    public void testUpdateUserLevel_levelDisabled() {
        // mock 数据（等级已停用）
        MemberLevelDO level = insertLevel(2, 200, CommonStatusEnum.DISABLE.getStatus());
        // mock 方法（用户：90 经验，还没有等级）
        MemberUserDO user = new MemberUserDO().setId(randomLongId()).setExperience(90);
        when(memberUserService.getUser(eq(user.getId()))).thenReturn(user);
        // 准备参数
        MemberUserUpdateLevelReqVO reqVO = new MemberUserUpdateLevelReqVO().setId(user.getId())
                .setLevelId(level.getId()).setReason("推广需要");

        // 调用，并断言异常
        assertServiceException(() -> levelService.updateUserLevel(reqVO), LEVEL_IS_DISABLE, level.getName());
        // 断言：不产生记录，也不改用户
        verifyNoInteractions(memberLevelRecordService, memberExperienceRecordService);
        verify(memberUserService, never()).updateUserLevel(any(), any(), any());
    }

    private MemberLevelDO insertLevel(Integer level, Integer experience, Integer status) {
        MemberLevelDO levelDO = randomLevelDO(o -> o.setLevel(level).setExperience(experience).setStatus(status));
        memberlevelMapper.insert(levelDO);
        return levelDO;
    }

    @SafeVarargs
    private static MemberLevelDO randomLevelDO(Consumer<MemberLevelDO>... consumers) {
        Consumer<MemberLevelDO> consumer = (o) -> {
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setDiscountPercent(randomInt(0, 100));
            o.setIcon(randomURL());
            o.setBackgroundUrl(randomURL());
        };
        return randomPojo(MemberLevelDO.class, ArrayUtils.append(consumer, consumers));
    }
}
