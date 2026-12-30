package cn.iocoder.yudao.module.crm.dal.mysql.customer;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.customer.vo.customer.CrmCustomerPageReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.customer.CrmCustomerDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.customer.CrmCustomerPoolConfigDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.permission.CrmPermissionDO;
import cn.iocoder.yudao.module.crm.dal.mysql.permission.CrmPermissionMapper;
import cn.iocoder.yudao.module.crm.enums.common.CrmBizTypeEnum;
import cn.iocoder.yudao.module.crm.enums.common.CrmSceneTypeEnum;
import cn.iocoder.yudao.module.crm.enums.permission.CrmPermissionLevelEnum;
import cn.iocoder.yudao.module.crm.service.permission.CrmPermissionServiceImpl;
import cn.iocoder.yudao.module.crm.util.CrmPermissionUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.CRM_PERMISSION_DELETE_SELF_PERMISSION_FAIL_EXIST_OWNER;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.CRM_PERMISSION_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

/**
 * {@link CrmCustomerMapper} 的单元测试类
 *
 * 重点覆盖数据权限和公海查询条件，以及 {@link CrmPermissionServiceImpl} 退出团队时的落库结果
 *
 * @author 芋道源码
 */
@Import(CrmPermissionServiceImpl.class)
public class CrmCustomerMapperTest extends BaseDbUnitTest {

    private static final Long LOGIN_USER_ID = 100L;
    private static final Long OTHER_USER_ID = 200L;

    @Resource
    private CrmCustomerMapper customerMapper;
    @Resource
    private CrmPermissionMapper permissionMapper;
    @Resource
    private CrmPermissionServiceImpl permissionService;

    @MockitoBean
    private PermissionCommonApi permissionCommonApi;
    @MockitoBean
    private AdminUserApi adminUserApi;

    @BeforeEach
    public void setUp() {
        // mock 登录用户：CrmPermissionUtils#isCrmAdmin() 需要
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(LOGIN_USER_ID), new MockHttpServletRequest());
    }

    @AfterEach
    public void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    public void testSelectPage_owner() {
        // mock 数据：我负责的、别人负责的、公海的客户
        CrmCustomerDO ownCustomer = insertCustomer(LOGIN_USER_ID);
        insertCustomer(OTHER_USER_ID);
        insertCustomer(null);
        // 准备参数
        CrmCustomerPageReqVO reqVO = new CrmCustomerPageReqVO().setSceneType(CrmSceneTypeEnum.OWNER.getType());

        // 调用
        PageResult<CrmCustomerDO> pageResult = customerMapper.selectPage(reqVO, LOGIN_USER_ID);
        // 断言：只返回我负责的
        assertEquals(1, pageResult.getTotal());
        assertEquals(ownCustomer.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testSelectPage_involved() {
        // mock 数据：我负责的客户；别人负责、我是只读成员的客户；别人负责、我不在团队的客户
        CrmCustomerDO ownCustomer = insertCustomer(LOGIN_USER_ID);
        insertPermission(ownCustomer.getId(), LOGIN_USER_ID, CrmPermissionLevelEnum.OWNER);
        CrmCustomerDO involvedCustomer = insertCustomer(OTHER_USER_ID);
        insertPermission(involvedCustomer.getId(), OTHER_USER_ID, CrmPermissionLevelEnum.OWNER);
        insertPermission(involvedCustomer.getId(), LOGIN_USER_ID, CrmPermissionLevelEnum.READ);
        CrmCustomerDO otherCustomer = insertCustomer(OTHER_USER_ID);
        insertPermission(otherCustomer.getId(), OTHER_USER_ID, CrmPermissionLevelEnum.OWNER);
        // 准备参数
        CrmCustomerPageReqVO reqVO = new CrmCustomerPageReqVO().setSceneType(CrmSceneTypeEnum.INVOLVED.getType());

        // 调用
        PageResult<CrmCustomerDO> pageResult = customerMapper.selectPage(reqVO, LOGIN_USER_ID);
        // 断言：只返回我参与（读或写）、但不是我负责的
        assertEquals(1, pageResult.getTotal());
        assertEquals(involvedCustomer.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testSelectPage_involvedCrmAdmin() {
        // mock 数据：都是别人负责的客户，我不在团队
        CrmCustomerDO customer1 = insertCustomer(OTHER_USER_ID);
        CrmCustomerDO customer2 = insertCustomer(OTHER_USER_ID);
        // 准备参数
        CrmCustomerPageReqVO reqVO = new CrmCustomerPageReqVO().setSceneType(CrmSceneTypeEnum.INVOLVED.getType());
        // mock 方法（当前用户是 CRM 管理员）
        when(permissionCommonApi.hasAnyRoles(LOGIN_USER_ID, RoleCodeEnum.CRM_ADMIN.getCode())).thenReturn(true);

        // 调用
        PageResult<CrmCustomerDO> pageResult = customerMapper.selectPage(reqVO, LOGIN_USER_ID);
        // 断言：CRM 管理员不过滤数据权限
        assertEquals(2, pageResult.getTotal());
        assertEquals(2, pageResult.getList().size());
        assertEquals(new HashSet<>(Arrays.asList(customer1.getId(), customer2.getId())),
                convertSet(pageResult.getList(), CrmCustomerDO::getId));
    }

    @Test
    public void testSelectPage_subordinate() {
        // mock 数据：我负责的、下属负责的、其他人负责的客户
        insertCustomer(LOGIN_USER_ID);
        CrmCustomerDO subordinateCustomer = insertCustomer(OTHER_USER_ID);
        insertCustomer(300L);
        // 准备参数
        CrmCustomerPageReqVO reqVO = new CrmCustomerPageReqVO().setSceneType(CrmSceneTypeEnum.SUBORDINATE.getType());
        // mock 方法（下属）
        when(adminUserApi.getUserListBySubordinate(LOGIN_USER_ID))
                .thenReturn(Collections.singletonList(new AdminUserRespDTO().setId(OTHER_USER_ID)));

        // 调用
        PageResult<CrmCustomerDO> pageResult = customerMapper.selectPage(reqVO, LOGIN_USER_ID);
        // 断言：只返回下属负责的
        assertEquals(1, pageResult.getTotal());
        assertEquals(subordinateCustomer.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testSelectPage_subordinateEmpty() {
        // mock 数据：我负责的客户
        insertCustomer(LOGIN_USER_ID);
        // 准备参数
        CrmCustomerPageReqVO reqVO = new CrmCustomerPageReqVO().setSceneType(CrmSceneTypeEnum.SUBORDINATE.getType());
        // mock 方法（没有下属）
        when(adminUserApi.getUserListBySubordinate(LOGIN_USER_ID)).thenReturn(Collections.emptyList());

        // 调用
        PageResult<CrmCustomerDO> pageResult = customerMapper.selectPage(reqVO, LOGIN_USER_ID);
        // 断言：没有下属时，不返回任何结果
        assertEquals(0, pageResult.getTotal());
    }

    /**
     * 现有 Service 查询都使用默认主表别名，无法覆盖自定义别名，所以直接构造连表查询验证
     */
    @Test
    public void testSelectJoinList_customAlias() {
        // mock 数据：我负责的客户（同时有只读权限）；别人负责、我是只读成员的客户；别人负责、我不在团队的客户
        CrmCustomerDO ownCustomer = insertCustomer(LOGIN_USER_ID);
        insertPermission(ownCustomer.getId(), LOGIN_USER_ID, CrmPermissionLevelEnum.READ);
        CrmCustomerDO involvedCustomer = insertCustomer(OTHER_USER_ID);
        insertPermission(involvedCustomer.getId(), LOGIN_USER_ID, CrmPermissionLevelEnum.READ);
        insertCustomer(OTHER_USER_ID);
        // 准备参数
        MPJLambdaWrapper<CrmCustomerDO> query = new MPJLambdaWrapper<>(CrmCustomerDO.class, "customer");
        query.selectAll(CrmCustomerDO.class);
        CrmPermissionUtils.appendPermissionCondition(query, CrmBizTypeEnum.CRM_CUSTOMER.getType(),
                CrmCustomerDO::getId, LOGIN_USER_ID, CrmSceneTypeEnum.INVOLVED.getType());

        // 调用
        List<CrmCustomerDO> list = customerMapper.selectJoinList(CrmCustomerDO.class, query);
        // 断言：负责人条件使用自定义别名，只返回我参与、但不是我负责的
        assertEquals(1, list.size());
        assertEquals(involvedCustomer.getId(), list.get(0).getId());
    }

    @Test
    public void testSelectPage_pool() {
        // mock 数据：有负责人的、公海的客户
        insertCustomer(LOGIN_USER_ID);
        CrmCustomerDO poolCustomer = insertCustomer(null);
        // 准备参数
        CrmCustomerPageReqVO reqVO = new CrmCustomerPageReqVO().setPool(true);

        // 调用
        PageResult<CrmCustomerDO> pageResult = customerMapper.selectPage(reqVO, LOGIN_USER_ID);
        // 断言：只返回公海客户，不受数据权限影响
        assertEquals(1, pageResult.getTotal());
        assertEquals(poolCustomer.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testSelectPage_contactStatusNotPool() {
        // mock 数据：我负责的已逾期、未逾期客户；别人负责的、公海的已逾期客户
        LocalDateTime now = LocalDateTime.now();
        CrmCustomerDO expiredCustomer = insertCustomer(LOGIN_USER_ID, customer -> customer.setContactNextTime(now.minusDays(2)));
        insertCustomer(LOGIN_USER_ID, customer -> customer.setContactNextTime(now.plusDays(2)));
        insertCustomer(OTHER_USER_ID, customer -> customer.setContactNextTime(now.minusDays(2)));
        insertCustomer(null, customer -> customer.setContactNextTime(now.minusDays(2)));

        // pool 未传和 false 的结果一致，都受数据权限限制
        for (Boolean pool : new Boolean[]{null, false}) {
            // 准备参数
            CrmCustomerPageReqVO reqVO = new CrmCustomerPageReqVO().setPool(pool)
                    .setSceneType(CrmSceneTypeEnum.OWNER.getType()).setContactStatus(CrmCustomerPageReqVO.CONTACT_EXPIRED);

            // 调用
            PageResult<CrmCustomerDO> pageResult = customerMapper.selectPage(reqVO, LOGIN_USER_ID);
            // 断言：只返回我负责的已逾期客户
            assertEquals(1, pageResult.getTotal());
            assertEquals(expiredCustomer.getId(), pageResult.getList().get(0).getId());
        }
    }

    @Test
    public void testSelectPage_contactStatusWithPool() {
        // 准备参数
        CrmCustomerPageReqVO reqVO = new CrmCustomerPageReqVO().setPool(true)
                .setContactStatus(CrmCustomerPageReqVO.CONTACT_TODAY);

        // 调用，并断言异常
        assertServiceException(() -> customerMapper.selectPage(reqVO, LOGIN_USER_ID),
                new ErrorCode(BAD_REQUEST.getCode(), "公海客户不支持按联系状态查询"));
    }

    @Test
    public void testSelectPage_contactStatusUnknown() {
        // 准备参数
        CrmCustomerPageReqVO reqVO = new CrmCustomerPageReqVO().setContactStatus(99);

        // 调用，并断言异常
        assertServiceException(() -> customerMapper.selectPage(reqVO, LOGIN_USER_ID),
                new ErrorCode(BAD_REQUEST.getCode(), "未知联系状态：99"));
    }

    @Test
    public void testSelectListByAutoPool() {
        // 准备参数：7 天未跟进、30 天未成交掉入公海
        CrmCustomerPoolConfigDO poolConfig = new CrmCustomerPoolConfigDO().setEnabled(true)
                .setContactExpireDays(7).setDealExpireDays(30);
        LocalDateTime now = LocalDateTime.now();
        // mock 数据：成交超时
        CrmCustomerDO dealExpiredCustomer = insertCustomer(LOGIN_USER_ID, customer -> customer
                .setOwnerTime(now.minusDays(40)).setContactLastTime(now.minusDays(1)));
        // mock 数据：跟进超时（从未跟进）
        CrmCustomerDO contactExpiredCustomer = insertCustomer(LOGIN_USER_ID, customer -> customer
                .setOwnerTime(now.minusDays(10)));
        // mock 数据：未超时（最近跟进过）
        insertCustomer(LOGIN_USER_ID, customer -> customer
                .setOwnerTime(now.minusDays(10)).setContactLastTime(now.minusDays(1)));
        // mock 数据：已超时，但已锁定、已成交、已在公海
        insertCustomer(LOGIN_USER_ID, customer -> customer.setOwnerTime(now.minusDays(40)).setLockStatus(true));
        insertCustomer(LOGIN_USER_ID, customer -> customer.setOwnerTime(now.minusDays(40)).setDealStatus(true));
        insertCustomer(null, customer -> customer.setOwnerTime(now.minusDays(40)));

        // 调用
        List<CrmCustomerDO> list = customerMapper.selectListByAutoPool(poolConfig);
        // 断言
        Set<Long> ids = convertSet(list, CrmCustomerDO::getId);
        assertEquals(new HashSet<>(Arrays.asList(dealExpiredCustomer.getId(), contactExpiredCustomer.getId())), ids);
    }

    @Test
    public void testSelectCountByPutPoolRemind() {
        // 准备参数：30 天未成交掉入公海，提前 2 天提醒
        CrmCustomerPoolConfigDO poolConfig = new CrmCustomerPoolConfigDO().setEnabled(true)
                .setContactExpireDays(7).setDealExpireDays(30).setNotifyEnabled(true).setNotifyDays(2);
        CrmCustomerPageReqVO reqVO = new CrmCustomerPageReqVO().setSceneType(CrmSceneTypeEnum.OWNER.getType());
        LocalDateTime now = LocalDateTime.now();
        // mock 数据：还有 1 天成交超时（在提醒区间内）；刚成为负责人、最近跟进过（不在提醒区间内）
        CrmCustomerDO remindCustomer = insertCustomer(LOGIN_USER_ID, customer -> customer
                .setOwnerTime(now.minusDays(29)).setContactLastTime(now.minusDays(1)));
        insertCustomer(LOGIN_USER_ID, customer -> customer
                .setOwnerTime(now.minusDays(1)).setContactLastTime(now.minusDays(1)));
        // mock 数据：在提醒区间内，但已锁定、是别人负责的
        insertCustomer(LOGIN_USER_ID, customer -> customer
                .setOwnerTime(now.minusDays(29)).setContactLastTime(now.minusDays(1)).setLockStatus(true));
        insertCustomer(OTHER_USER_ID, customer -> customer
                .setOwnerTime(now.minusDays(29)).setContactLastTime(now.minusDays(1)));

        // 调用
        Long count = customerMapper.selectCountByPutPoolRemind(reqVO, poolConfig, LOGIN_USER_ID);
        PageResult<CrmCustomerDO> pageResult = customerMapper.selectPutPoolRemindPage(reqVO, poolConfig, LOGIN_USER_ID);
        // 断言：数量和分页的条件一致
        assertEquals(1L, count);
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertEquals(remindCustomer.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testDeleteSelfPermission_success() {
        // mock 数据：同一客户下，我和别人的读写权限
        CrmPermissionDO selfPermission = insertPermission(1L, LOGIN_USER_ID, CrmPermissionLevelEnum.WRITE);
        CrmPermissionDO otherPermission = insertPermission(1L, OTHER_USER_ID, CrmPermissionLevelEnum.WRITE);

        // 调用
        permissionService.deleteSelfPermission(selfPermission.getId(), LOGIN_USER_ID);
        // 断言：只删除自己的
        assertNull(permissionMapper.selectById(selfPermission.getId()));
        assertNotNull(permissionMapper.selectById(otherPermission.getId()));
    }

    @Test
    public void testDeleteSelfPermission_notSelf() {
        // mock 数据：同一客户下，我和别人的读写权限；别人不是负责人，避免命中负责人不能退出的校验
        CrmPermissionDO selfPermission = insertPermission(1L, LOGIN_USER_ID, CrmPermissionLevelEnum.WRITE);
        CrmPermissionDO otherPermission = insertPermission(1L, OTHER_USER_ID, CrmPermissionLevelEnum.WRITE);

        // 调用，并断言异常
        assertServiceException(() -> permissionService.deleteSelfPermission(otherPermission.getId(), LOGIN_USER_ID),
                CRM_PERMISSION_NOT_EXISTS);
        // 断言：都未删除
        assertNotNull(permissionMapper.selectById(otherPermission.getId()));
        assertNotNull(permissionMapper.selectById(selfPermission.getId()));
    }

    @Test
    public void testDeleteSelfPermission_owner() {
        // mock 数据：我是负责人
        CrmPermissionDO ownerPermission = insertPermission(1L, LOGIN_USER_ID, CrmPermissionLevelEnum.OWNER);

        // 调用，并断言异常
        assertServiceException(() -> permissionService.deleteSelfPermission(ownerPermission.getId(), LOGIN_USER_ID),
                CRM_PERMISSION_DELETE_SELF_PERMISSION_FAIL_EXIST_OWNER);
        // 断言：未删除
        assertNotNull(permissionMapper.selectById(ownerPermission.getId()));
    }

    private CrmCustomerDO insertCustomer(Long ownerUserId) {
        return insertCustomer(ownerUserId, customer -> {});
    }

    private CrmCustomerDO insertCustomer(Long ownerUserId, Consumer<CrmCustomerDO> consumer) {
        CrmCustomerDO customer = new CrmCustomerDO().setName("客户").setOwnerUserId(ownerUserId)
                .setOwnerTime(LocalDateTime.now()).setFollowUpStatus(false).setLockStatus(false).setDealStatus(false);
        consumer.accept(customer);
        customerMapper.insert(customer);
        return customer;
    }

    private CrmPermissionDO insertPermission(Long bizId, Long userId, CrmPermissionLevelEnum level) {
        CrmPermissionDO permission = new CrmPermissionDO().setBizType(CrmBizTypeEnum.CRM_CUSTOMER.getType())
                .setBizId(bizId).setUserId(userId).setLevel(level.getLevel());
        permissionMapper.insert(permission);
        return permission;
    }

}
