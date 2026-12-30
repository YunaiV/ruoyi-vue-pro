package cn.iocoder.yudao.module.bpm.service.definition;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.test.core.util.AssertUtils;
import cn.iocoder.yudao.framework.test.core.util.RandomUtils;
import cn.iocoder.yudao.module.bpm.controller.admin.definition.vo.group.BpmUserGroupSaveReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.definition.vo.group.BpmUserGroupPageReqVO;
import cn.iocoder.yudao.module.bpm.dal.dataobject.definition.BpmUserGroupDO;
import cn.iocoder.yudao.module.bpm.dal.mysql.definition.BpmUserGroupMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import jakarta.annotation.Resource;

import java.time.LocalDateTime;
import java.util.Arrays;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.module.bpm.enums.ErrorCodeConstants.USER_GROUP_IS_DISABLE;
import static cn.iocoder.yudao.module.bpm.enums.ErrorCodeConstants.USER_GROUP_NOT_EXISTS;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.USER_IS_DISABLE;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.USER_NOT_EXISTS;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * {@link BpmUserGroupServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(BpmUserGroupServiceImpl.class)
public class BpmUserGroupServiceTest extends BaseDbUnitTest {

    @Resource
    private BpmUserGroupServiceImpl userGroupService;
    @Resource
    private BpmUserGroupMapper userGroupMapper;

    @MockitoBean
    private AdminUserApi adminUserApi;

    @Test
    public void testCreateUserGroup_success() {
        // 准备参数
        BpmUserGroupSaveReqVO reqVO = RandomUtils.randomPojo(BpmUserGroupSaveReqVO.class,
                o -> o.setStatus(RandomUtils.randomCommonStatus()));

        // 调用
        Long userGroupId = userGroupService.createUserGroup(reqVO);
        // 断言
        Assertions.assertNotNull(userGroupId);
        // 校验记录的属性是否正确
        BpmUserGroupDO userGroup = userGroupMapper.selectById(userGroupId);
        AssertUtils.assertPojoEquals(reqVO, userGroup);
        // 校验成员用户的有效性校验被调用
        verify(adminUserApi).validateUserList(eq(reqVO.getUserIds()));
    }

    @Test
    public void testCreateUserGroup_userNotExists() {
        // 准备参数
        BpmUserGroupSaveReqVO reqVO = RandomUtils.randomPojo(BpmUserGroupSaveReqVO.class,
                o -> o.setStatus(RandomUtils.randomCommonStatus()));
        // mock 方法
        doThrow(exception(USER_NOT_EXISTS)).when(adminUserApi).validateUserList(eq(reqVO.getUserIds()));

        // 调用，并断言异常
        AssertUtils.assertServiceException(() -> userGroupService.createUserGroup(reqVO), USER_NOT_EXISTS);
        // 断言：未新增用户组
        Assertions.assertTrue(userGroupMapper.selectList().isEmpty());
    }

    @Test
    public void testCreateUserGroup_userDisable() {
        // 准备参数
        BpmUserGroupSaveReqVO reqVO = RandomUtils.randomPojo(BpmUserGroupSaveReqVO.class,
                o -> o.setStatus(RandomUtils.randomCommonStatus()));
        // mock 方法
        doThrow(exception(USER_IS_DISABLE, "芋艿")).when(adminUserApi).validateUserList(eq(reqVO.getUserIds()));

        // 调用，并断言异常
        AssertUtils.assertServiceException(() -> userGroupService.createUserGroup(reqVO), USER_IS_DISABLE, "芋艿");
        // 断言：未新增用户组
        Assertions.assertTrue(userGroupMapper.selectList().isEmpty());
    }

    @Test
    public void testUpdateUserGroup_success() {
        // mock 数据
        BpmUserGroupDO dbUserGroup = RandomUtils.randomPojo(BpmUserGroupDO.class);
        userGroupMapper.insert(dbUserGroup);// @Sql: 先插入出一条存在的数据
        // 准备参数
        BpmUserGroupSaveReqVO reqVO = RandomUtils.randomPojo(BpmUserGroupSaveReqVO.class, o -> {
            o.setId(dbUserGroup.getId()); // 设置更新的 ID
            o.setStatus(RandomUtils.randomCommonStatus());
        });

        // 调用
        userGroupService.updateUserGroup(reqVO);
        // 断言
        // 校验是否更新正确
        BpmUserGroupDO userGroup = userGroupMapper.selectById(reqVO.getId()); // 获取最新的
        AssertUtils.assertPojoEquals(reqVO, userGroup);
        // 校验成员用户的有效性校验被调用
        verify(adminUserApi).validateUserList(eq(reqVO.getUserIds()));
    }

    @Test
    public void testUpdateUserGroup_userNotExists() {
        // mock 数据
        BpmUserGroupDO dbUserGroup = RandomUtils.randomPojo(BpmUserGroupDO.class);
        userGroupMapper.insert(dbUserGroup);
        // 准备参数
        BpmUserGroupSaveReqVO reqVO = RandomUtils.randomPojo(BpmUserGroupSaveReqVO.class, o -> {
            o.setId(dbUserGroup.getId());
            o.setStatus(RandomUtils.randomCommonStatus());
        });
        // mock 方法
        doThrow(exception(USER_NOT_EXISTS)).when(adminUserApi).validateUserList(eq(reqVO.getUserIds()));

        // 调用，并断言异常
        AssertUtils.assertServiceException(() -> userGroupService.updateUserGroup(reqVO), USER_NOT_EXISTS);
        // 断言：用户组保持原值
        AssertUtils.assertPojoEquals(dbUserGroup, userGroupMapper.selectById(dbUserGroup.getId()));
    }

    @Test
    public void testUpdateUserGroup_unchangedUserDisable() {
        // mock 数据
        BpmUserGroupDO dbUserGroup = RandomUtils.randomPojo(BpmUserGroupDO.class);
        userGroupMapper.insert(dbUserGroup);
        // 准备参数
        BpmUserGroupSaveReqVO reqVO = RandomUtils.randomPojo(BpmUserGroupSaveReqVO.class, o -> {
            o.setId(dbUserGroup.getId());
            o.setUserIds(dbUserGroup.getUserIds()); // 成员未变更，也需要校验启用
            o.setStatus(RandomUtils.randomCommonStatus());
        });
        // mock 方法
        doThrow(exception(USER_IS_DISABLE, "芋艿")).when(adminUserApi).validateUserList(eq(reqVO.getUserIds()));

        // 调用，并断言异常
        AssertUtils.assertServiceException(() -> userGroupService.updateUserGroup(reqVO), USER_IS_DISABLE, "芋艿");
        // 断言：用户组保持原值
        AssertUtils.assertPojoEquals(dbUserGroup, userGroupMapper.selectById(dbUserGroup.getId()));
    }

    @Test
    public void testUpdateUserGroup_notExists() {
        // 准备参数
        BpmUserGroupSaveReqVO reqVO = RandomUtils.randomPojo(BpmUserGroupSaveReqVO.class);

        // 调用，并断言异常
        AssertUtils.assertServiceException(() -> userGroupService.updateUserGroup(reqVO), USER_GROUP_NOT_EXISTS);
        // 断言：未校验成员用户
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testDeleteUserGroup_success() {
        // mock 数据
        BpmUserGroupDO dbUserGroup = RandomUtils.randomPojo(BpmUserGroupDO.class);
        userGroupMapper.insert(dbUserGroup);// @Sql: 先插入出一条存在的数据
        // 准备参数
        Long id = dbUserGroup.getId();

        // 调用
        userGroupService.deleteUserGroup(id);
       // 断言：校验数据不存在了
       Assertions.assertNull(userGroupMapper.selectById(id));
    }

    @Test
    public void testDeleteUserGroup_notExists() {
        // 准备参数
        Long id = RandomUtils.randomLongId();

        // 调用，并断言异常
        AssertUtils.assertServiceException(() -> userGroupService.deleteUserGroup(id), USER_GROUP_NOT_EXISTS);
    }

    @Test
    public void testGetUserGroupPage() {
       // mock 数据
       BpmUserGroupDO dbUserGroup = RandomUtils.randomPojo(BpmUserGroupDO.class, o -> { // 等会查询到
           o.setName("芋道源码");
           o.setStatus(CommonStatusEnum.ENABLE.getStatus());
           o.setCreateTime(buildTime(2021, 11, 11));
       });
       userGroupMapper.insert(dbUserGroup);
       // 测试 name 不匹配
       userGroupMapper.insert(cloneIgnoreId(dbUserGroup, o -> o.setName("芋道")));
       // 测试 status 不匹配
       userGroupMapper.insert(cloneIgnoreId(dbUserGroup, o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus())));
       // 测试 createTime 不匹配
       userGroupMapper.insert(cloneIgnoreId(dbUserGroup, o -> o.setCreateTime(buildTime(2021, 12, 12))));
       // 准备参数
       BpmUserGroupPageReqVO reqVO = new BpmUserGroupPageReqVO();
       reqVO.setName("源码");
       reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
       reqVO.setCreateTime((new LocalDateTime[]{buildTime(2021, 11, 10),buildTime(2021, 11, 12)}));

       // 调用
       PageResult<BpmUserGroupDO> pageResult = userGroupService.getUserGroupPage(reqVO);
       // 断言
       Assertions.assertEquals(1, pageResult.getTotal());
       Assertions.assertEquals(1, pageResult.getList().size());
       AssertUtils.assertPojoEquals(dbUserGroup, pageResult.getList().get(0));
    }

    @Test
    public void testValidateUserGroupList_success() {
        // mock 数据
        BpmUserGroupDO userGroup1 = RandomUtils.randomPojo(BpmUserGroupDO.class,
                o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus()));
        userGroupMapper.insert(userGroup1);
        BpmUserGroupDO userGroup2 = RandomUtils.randomPojo(BpmUserGroupDO.class,
                o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus()));
        userGroupMapper.insert(userGroup2);

        // 调用，并断言
        Assertions.assertDoesNotThrow(() -> userGroupService.validateUserGroupList(
                Arrays.asList(userGroup1.getId(), userGroup2.getId())));
    }

    @Test
    public void testValidateUserGroupList_notExists() {
        // mock 数据
        BpmUserGroupDO userGroup = RandomUtils.randomPojo(BpmUserGroupDO.class,
                o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus()));
        userGroupMapper.insert(userGroup);

        // 调用，并断言异常
        AssertUtils.assertServiceException(() -> userGroupService.validateUserGroupList(
                Arrays.asList(userGroup.getId(), RandomUtils.randomLongId())), USER_GROUP_NOT_EXISTS);
    }

    @Test
    public void testValidateUserGroupList_disable() {
        // mock 数据
        BpmUserGroupDO userGroup = RandomUtils.randomPojo(BpmUserGroupDO.class,
                o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus()));
        userGroupMapper.insert(userGroup);

        // 调用，并断言异常
        AssertUtils.assertServiceException(() -> userGroupService.validateUserGroupList(
                Arrays.asList(userGroup.getId())), USER_GROUP_IS_DISABLE, userGroup.getName());
    }

}
