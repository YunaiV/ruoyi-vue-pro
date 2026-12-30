package cn.iocoder.yudao.module.system.service.dept;

import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.system.controller.admin.dept.vo.dept.DeptListReqVO;
import cn.iocoder.yudao.module.system.controller.admin.dept.vo.dept.DeptSaveReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.mysql.dept.DeptMapper;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import jakarta.annotation.Resource;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.*;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.*;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link DeptServiceImpl} 的单元测试类
 *
 * @author niudehua
 */
@Import(DeptServiceImpl.class)
public class DeptServiceImplTest extends BaseDbUnitTest {

    @Resource
    private DeptServiceImpl deptService;
    @Resource
    private DeptMapper deptMapper;

    @MockitoBean
    private PermissionService permissionService;
    @MockitoBean
    private AdminUserService adminUserService;

    @Test
    public void testCreateDept() {
        // 准备参数
        DeptSaveReqVO reqVO = randomPojo(DeptSaveReqVO.class, o -> {
            o.setId(null); // 防止 id 被设置
            o.setParentId(DeptDO.PARENT_ID_ROOT);
            o.setStatus(randomCommonStatus());
        });

        // 调用
        Long deptId = deptService.createDept(reqVO);
        // 断言
        assertNotNull(deptId);
        // 校验记录的属性是否正确
        DeptDO deptDO = deptMapper.selectById(deptId);
        assertPojoEquals(reqVO, deptDO, "id");
    }

    @Test
    public void testCreateDept_leaderUserIdNull() {
        // 准备参数
        DeptSaveReqVO reqVO = randomPojo(DeptSaveReqVO.class, o -> {
            o.setId(null); // 防止 id 被设置
            o.setParentId(DeptDO.PARENT_ID_ROOT);
            o.setLeaderUserId(null);
            o.setStatus(randomCommonStatus());
        });

        // 调用
        Long deptId = deptService.createDept(reqVO);
        // 断言：负责人选填，为空时不校验用户
        assertNull(deptMapper.selectById(deptId).getLeaderUserId());
        verifyNoInteractions(adminUserService);
    }

    @Test
    public void testCreateDept_leaderUserDisabled() {
        // 准备参数
        DeptSaveReqVO reqVO = randomPojo(DeptSaveReqVO.class, o -> {
            o.setId(null); // 防止 id 被设置
            o.setParentId(DeptDO.PARENT_ID_ROOT);
            o.setStatus(randomCommonStatus());
        });
        // mock 方法
        when(adminUserService.validateUser(eq(reqVO.getLeaderUserId())))
                .thenThrow(exception(USER_IS_DISABLE, "芋道"));

        // 调用，并断言异常
        assertServiceException(() -> deptService.createDept(reqVO), USER_IS_DISABLE, "芋道");
        // 断言：部门未被新增
        assertNull(deptMapper.selectByParentIdAndName(reqVO.getParentId(), reqVO.getName()));
    }

    @Test
    public void testCreateDept_parentDisabled() {
        // mock 数据
        DeptDO parentDept = randomPojo(DeptDO.class, o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus()));
        deptMapper.insert(parentDept);
        // 准备参数
        DeptSaveReqVO reqVO = randomPojo(DeptSaveReqVO.class, o -> {
            o.setId(null); // 防止 id 被设置
            o.setParentId(parentDept.getId());
            o.setStatus(randomCommonStatus());
        });

        // 调用，并断言异常
        assertServiceException(() -> deptService.createDept(reqVO), DEPT_NOT_ENABLE, parentDept.getName());
        // 断言：部门未被新增
        assertNull(deptMapper.selectByParentIdAndName(reqVO.getParentId(), reqVO.getName()));
    }

    @Test
    public void testUpdateDept() {
        // mock 数据
        DeptDO dbDeptDO = randomPojo(DeptDO.class, o -> o.setStatus(randomCommonStatus()));
        deptMapper.insert(dbDeptDO);// @Sql: 先插入出一条存在的数据
        // 准备参数
        DeptSaveReqVO reqVO = randomPojo(DeptSaveReqVO.class, o -> {
            // 设置更新的 ID
            o.setParentId(DeptDO.PARENT_ID_ROOT);
            o.setId(dbDeptDO.getId());
            o.setStatus(randomCommonStatus());
        });

        // 调用
        deptService.updateDept(reqVO);
        // 断言
        DeptDO deptDO = deptMapper.selectById(reqVO.getId()); // 获取最新的
        assertPojoEquals(reqVO, deptDO);
    }

    @Test
    public void testUpdateDept_leaderUserDisabled() {
        // mock 数据
        DeptDO dbDeptDO = randomPojo(DeptDO.class, o -> o.setStatus(randomCommonStatus()));
        deptMapper.insert(dbDeptDO);
        // 准备参数（负责人未改动）
        DeptSaveReqVO reqVO = randomPojo(DeptSaveReqVO.class, o -> {
            o.setId(dbDeptDO.getId());
            o.setParentId(DeptDO.PARENT_ID_ROOT);
            o.setLeaderUserId(dbDeptDO.getLeaderUserId());
            o.setStatus(randomCommonStatus());
        });
        // mock 方法
        when(adminUserService.validateUser(eq(dbDeptDO.getLeaderUserId())))
                .thenThrow(exception(USER_IS_DISABLE, "芋道"));

        // 调用，并断言异常
        assertServiceException(() -> deptService.updateDept(reqVO), USER_IS_DISABLE, "芋道");
        // 断言：部门未被更新
        assertEquals(dbDeptDO.getName(), deptMapper.selectById(dbDeptDO.getId()).getName());
    }

    @Test
    public void testUpdateDept_parentDisabled() {
        // mock 数据
        DeptDO parentDept = randomPojo(DeptDO.class, o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus()));
        deptMapper.insert(parentDept);
        DeptDO dbDeptDO = randomPojo(DeptDO.class, o -> {
            o.setParentId(parentDept.getId());
            o.setStatus(randomCommonStatus());
        });
        deptMapper.insert(dbDeptDO);
        // 准备参数（父部门未改动）
        DeptSaveReqVO reqVO = randomPojo(DeptSaveReqVO.class, o -> {
            o.setId(dbDeptDO.getId());
            o.setParentId(dbDeptDO.getParentId());
            o.setStatus(randomCommonStatus());
        });

        // 调用，并断言异常
        assertServiceException(() -> deptService.updateDept(reqVO), DEPT_NOT_ENABLE, parentDept.getName());
        // 断言：部门未被更新
        assertEquals(dbDeptDO.getName(), deptMapper.selectById(dbDeptDO.getId()).getName());
    }

    @Test
    public void testDeleteDept_success() {
        // mock 数据
        DeptDO dbDeptDO = randomPojo(DeptDO.class);
        deptMapper.insert(dbDeptDO);// @Sql: 先插入出一条存在的数据
        // 准备参数
        Long id = dbDeptDO.getId();

        // 调用
        deptService.deleteDept(id);
        // 断言：数据不存在了
        assertNull(deptMapper.selectById(id));
    }

    @Test
    public void testDeleteDept_exitsChildren() {
        // mock 数据
        DeptDO parentDept = randomPojo(DeptDO.class);
        deptMapper.insert(parentDept);// @Sql: 先插入出一条存在的数据
        // 准备参数
        DeptDO childrenDeptDO = randomPojo(DeptDO.class, o -> {
            o.setParentId(parentDept.getId());
            o.setStatus(randomCommonStatus());
        });
        // 插入子部门
        deptMapper.insert(childrenDeptDO);

        // 调用，并断言异常
        assertServiceException(() -> deptService.deleteDept(parentDept.getId()), DEPT_EXITS_CHILDREN);
    }

    @Test
    public void testDeleteDeptList_success() {
        // mock 数据
        DeptDO deptDO1 = randomPojo(DeptDO.class);
        deptMapper.insert(deptDO1);
        DeptDO deptDO2 = randomPojo(DeptDO.class);
        deptMapper.insert(deptDO2);
        // 准备参数
        List<Long> ids = Arrays.asList(deptDO1.getId(), deptDO2.getId());
        Long userId = randomLongId();
        // mock 方法（数据权限包含全部部门）
        DeptDataPermissionRespDTO deptDataPermission = new DeptDataPermissionRespDTO();
        deptDataPermission.setDeptIds(asSet(deptDO1.getId(), deptDO2.getId()));
        when(permissionService.getDeptDataPermission(eq(userId))).thenReturn(deptDataPermission);

        // 调用
        deptService.deleteDeptList(ids, userId);
        // 断言：数据不存在了
        assertNull(deptMapper.selectById(deptDO1.getId()));
        assertNull(deptMapper.selectById(deptDO2.getId()));
        // 断言：使用传入的用户编号，获取数据权限
        verify(permissionService).getDeptDataPermission(eq(userId));
    }

    @Test
    public void testDeleteDeptList_exitsChildren() {
        // mock 数据
        DeptDO parentDept = randomPojo(DeptDO.class);
        deptMapper.insert(parentDept);
        DeptDO childrenDeptDO = randomPojo(DeptDO.class, o -> {
            o.setParentId(parentDept.getId());
            o.setStatus(randomCommonStatus());
        });
        deptMapper.insert(childrenDeptDO);
        DeptDO anotherDept = randomPojo(DeptDO.class);
        deptMapper.insert(anotherDept);
        // 准备参数（包含有子部门的 parentDept，放在没有子部门的 anotherDept 之后）
        List<Long> ids = Arrays.asList(anotherDept.getId(), parentDept.getId());
        Long userId = randomLongId();
        // mock 方法（数据权限为全部）
        DeptDataPermissionRespDTO deptDataPermission = new DeptDataPermissionRespDTO();
        deptDataPermission.setAll(true);
        when(permissionService.getDeptDataPermission(eq(userId))).thenReturn(deptDataPermission);

        // 调用，并断言异常
        assertServiceException(() -> deptService.deleteDeptList(ids, userId), DEPT_EXITS_CHILDREN);
        // 断言：整体拒绝，排在前面、没有子部门的 anotherDept 也未被删除
        assertNotNull(deptMapper.selectById(parentDept.getId()));
        assertNotNull(deptMapper.selectById(anotherDept.getId()));
    }

    @Test
    public void testDeleteDeptList_notInScope() {
        // mock 数据
        DeptDO deptDO1 = randomPojo(DeptDO.class);
        deptMapper.insert(deptDO1);
        DeptDO deptDO2 = randomPojo(DeptDO.class);
        deptMapper.insert(deptDO2);
        // 准备参数
        List<Long> ids = Arrays.asList(deptDO1.getId(), deptDO2.getId());
        Long userId = randomLongId();
        // mock 方法（数据权限只包含 deptDO1）
        DeptDataPermissionRespDTO deptDataPermission = new DeptDataPermissionRespDTO();
        deptDataPermission.setDeptIds(asSet(deptDO1.getId()));
        when(permissionService.getDeptDataPermission(eq(userId))).thenReturn(deptDataPermission);

        // 调用，并断言异常
        assertServiceException(() -> deptService.deleteDeptList(ids, userId), DEPT_NOT_IN_SCOPE, deptDO2.getId());
        // 断言：整体拒绝，范围内的部门也未被删除
        assertNotNull(deptMapper.selectById(deptDO1.getId()));
        assertNotNull(deptMapper.selectById(deptDO2.getId()));
    }

    @Test
    public void testDeleteDeptList_selfScope() {
        // mock 数据
        DeptDO deptDO = randomPojo(DeptDO.class);
        deptMapper.insert(deptDO);
        // 准备参数
        List<Long> ids = singletonList(deptDO.getId());
        Long userId = randomLongId();
        // mock 方法（数据权限为仅本人，部门表无对应的用户字段，无法操作任何部门）
        DeptDataPermissionRespDTO deptDataPermission = new DeptDataPermissionRespDTO();
        deptDataPermission.setSelf(true);
        when(permissionService.getDeptDataPermission(eq(userId))).thenReturn(deptDataPermission);

        // 调用，并断言异常
        assertServiceException(() -> deptService.deleteDeptList(ids, userId), DEPT_NOT_IN_SCOPE, deptDO.getId());
        // 断言：部门未被删除
        assertNotNull(deptMapper.selectById(deptDO.getId()));
    }

    @Test
    public void testDeleteDeptList_allScope() {
        // mock 数据
        DeptDO deptDO1 = randomPojo(DeptDO.class);
        deptMapper.insert(deptDO1);
        DeptDO deptDO2 = randomPojo(DeptDO.class);
        deptMapper.insert(deptDO2);
        // 准备参数
        List<Long> ids = Arrays.asList(deptDO1.getId(), deptDO2.getId());
        Long userId = randomLongId();
        // mock 方法（数据权限为全部，deptIds 为空）
        DeptDataPermissionRespDTO deptDataPermission = new DeptDataPermissionRespDTO();
        deptDataPermission.setAll(true);
        when(permissionService.getDeptDataPermission(eq(userId))).thenReturn(deptDataPermission);

        // 调用
        deptService.deleteDeptList(ids, userId);
        // 断言：数据不存在了
        assertNull(deptMapper.selectById(deptDO1.getId()));
        assertNull(deptMapper.selectById(deptDO2.getId()));
    }

    @Test
    public void testDeleteDeptList_duplicateIds() {
        // mock 数据
        DeptDO deptDO1 = randomPojo(DeptDO.class);
        deptMapper.insert(deptDO1);
        DeptDO deptDO2 = randomPojo(DeptDO.class);
        deptMapper.insert(deptDO2);
        // 准备参数（deptDO1 重复）
        List<Long> ids = Arrays.asList(deptDO1.getId(), deptDO1.getId(), deptDO2.getId());
        Long userId = randomLongId();
        // mock 方法
        DeptDataPermissionRespDTO deptDataPermission = new DeptDataPermissionRespDTO();
        deptDataPermission.setDeptIds(asSet(deptDO1.getId(), deptDO2.getId()));
        when(permissionService.getDeptDataPermission(eq(userId))).thenReturn(deptDataPermission);

        // 调用
        deptService.deleteDeptList(ids, userId);
        // 断言：数据不存在了
        assertNull(deptMapper.selectById(deptDO1.getId()));
        assertNull(deptMapper.selectById(deptDO2.getId()));
    }

    @Test
    public void testDeleteDeptList_visitTenant() {
        // mock 数据
        DeptDO deptDO = randomPojo(DeptDO.class);
        deptMapper.insert(deptDO);
        // 准备参数
        List<Long> ids = singletonList(deptDO.getId());
        Long userId = randomLongId();
        // mock 登录用户（跨租户访问）
        LoginUser loginUser = new LoginUser().setId(userId).setUserType(UserTypeEnum.ADMIN.getValue())
                .setTenantId(1L).setVisitTenantId(2L);
        SecurityFrameworkUtils.setLoginUser(loginUser, new MockHttpServletRequest());

        try {
            // 调用
            deptService.deleteDeptList(ids, userId);
        } finally {
            SecurityContextHolder.clearContext();
        }
        // 断言：数据不存在了，且未获取目标租户的数据权限
        assertNull(deptMapper.selectById(deptDO.getId()));
        verify(permissionService, never()).getDeptDataPermission(anyLong());
    }

    @Test
    public void testDeleteDeptList_ignoreDataPermission() {
        // mock 数据
        DeptDO deptDO = randomPojo(DeptDO.class);
        deptMapper.insert(deptDO);
        // 准备参数
        List<Long> ids = singletonList(deptDO.getId());
        Long userId = randomLongId();

        // 调用（忽略数据权限）
        DataPermissionUtils.executeIgnore(() -> deptService.deleteDeptList(ids, userId));
        // 断言：数据不存在了
        assertNull(deptMapper.selectById(deptDO.getId()));
        verify(permissionService, never()).getDeptDataPermission(anyLong());
    }

    @Test
    public void testValidateParentDept_success() {
        // mock 数据
        DeptDO parentDept = randomPojo(DeptDO.class, o -> {
            o.setParentId(DeptDO.PARENT_ID_ROOT);
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        deptMapper.insert(parentDept);
        // 准备参数
        Long id = randomLongId();
        Long parentId = parentDept.getId();

        // 调用，并断言
        assertDoesNotThrow(() -> deptService.validateParentDept(id, parentId));
    }

    @Test
    public void testValidateParentDept_parentError() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> deptService.validateParentDept(id, id),
                DEPT_PARENT_ERROR);
    }

    @Test
    public void testValidateParentDept_parentIsChild() {
        // mock 数据（父节点）
        DeptDO parentDept = randomPojo(DeptDO.class);
        deptMapper.insert(parentDept);
        // mock 数据（子节点）
        DeptDO childDept = randomPojo(DeptDO.class, o -> {
            o.setParentId(parentDept.getId());
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        deptMapper.insert(childDept);
        // 准备参数
        Long id = parentDept.getId();
        Long parentId = childDept.getId();

        // 调用，并断言异常
        assertServiceException(() -> deptService.validateParentDept(id, parentId), DEPT_PARENT_IS_CHILD);
    }

    @Test
    public void testValidateNameUnique_duplicate() {
        // mock 数据
        DeptDO deptDO = randomPojo(DeptDO.class);
        deptMapper.insert(deptDO);
        // 准备参数
        Long id = randomLongId();
        Long parentId = deptDO.getParentId();
        String name = deptDO.getName();

        // 调用，并断言异常
        assertServiceException(() -> deptService.validateDeptNameUnique(id, parentId, name),
                DEPT_NAME_DUPLICATE);
    }

    @Test
    public void testGetDept() {
        // mock 数据
        DeptDO deptDO = randomPojo(DeptDO.class);
        deptMapper.insert(deptDO);
        // 准备参数
        Long id = deptDO.getId();

        // 调用
        DeptDO dbDept = deptService.getDept(id);
        // 断言
        assertEquals(deptDO, dbDept);
    }

    @Test
    public void testGetDeptList_ids() {
        // mock 数据
        DeptDO deptDO01 = randomPojo(DeptDO.class);
        deptMapper.insert(deptDO01);
        DeptDO deptDO02 = randomPojo(DeptDO.class);
        deptMapper.insert(deptDO02);
        // 准备参数
        List<Long> ids = Arrays.asList(deptDO01.getId(), deptDO02.getId());

        // 调用
        List<DeptDO> deptDOList = deptService.getDeptList(ids);
        // 断言：按编号查询不保证顺序，按编号匹配后比较
        assertEquals(2, deptDOList.size());
        Map<Long, DeptDO> deptMap = convertMap(deptDOList, DeptDO::getId);
        assertEquals(deptDO01, deptMap.get(deptDO01.getId()));
        assertEquals(deptDO02, deptMap.get(deptDO02.getId()));
    }

    @Test
    public void testGetDeptList_reqVO() {
        // 准备参数
        DeptListReqVO reqVO = new DeptListReqVO();
        reqVO.setName("开");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        // mock 数据
        DeptDO dept = randomPojo(DeptDO.class, o -> { // 等会查询到
            o.setName("开发部");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        deptMapper.insert(dept);
        // 测试 name 不匹配
        deptMapper.insert(ObjectUtils.cloneIgnoreId(dept, o -> o.setName("发")));
        // 测试 status 不匹配
        deptMapper.insert(ObjectUtils.cloneIgnoreId(dept, o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus())));

        // 调用
        List<DeptDO> sysDeptDOS = deptService.getDeptList(reqVO);
        // 断言
        assertEquals(1, sysDeptDOS.size());
        assertPojoEquals(dept, sysDeptDOS.get(0));
    }

    @Test
    public void testGetChildDeptList() {
        // mock 数据（1 级别子节点）
        DeptDO dept1 = randomPojo(DeptDO.class, o -> o.setName("1"));
        deptMapper.insert(dept1);
        DeptDO dept2 = randomPojo(DeptDO.class, o -> o.setName("2"));
        deptMapper.insert(dept2);
        // mock 数据（2 级子节点）
        DeptDO dept1a = randomPojo(DeptDO.class, o -> o.setName("1-a").setParentId(dept1.getId()));
        deptMapper.insert(dept1a);
        DeptDO dept2a = randomPojo(DeptDO.class, o -> o.setName("2-a").setParentId(dept2.getId()));
        deptMapper.insert(dept2a);
        // 准备参数
        Long id = dept1.getParentId();

        // 调用
        List<DeptDO> result = deptService.getChildDeptList(id);
        // 断言
        assertEquals(result.size(), 2);
        assertPojoEquals(dept1, result.get(0));
        assertPojoEquals(dept1a, result.get(1));
    }

    @Test
    public void testGetChildDeptListFromCache() {
        // mock 数据（1 级别子节点）
        DeptDO dept1 = randomPojo(DeptDO.class, o -> o.setName("1"));
        deptMapper.insert(dept1);
        DeptDO dept2 = randomPojo(DeptDO.class, o -> o.setName("2"));
        deptMapper.insert(dept2);
        // mock 数据（2 级子节点）
        DeptDO dept1a = randomPojo(DeptDO.class, o -> o.setName("1-a").setParentId(dept1.getId()));
        deptMapper.insert(dept1a);
        DeptDO dept2a = randomPojo(DeptDO.class, o -> o.setName("2-a").setParentId(dept2.getId()));
        deptMapper.insert(dept2a);
        // 准备参数
        Long id = dept1.getParentId();

        // 调用
        Set<Long> result = deptService.getChildDeptIdListFromCache(id);
        // 断言
        assertEquals(result.size(), 2);
        assertTrue(result.contains(dept1.getId()));
        assertTrue(result.contains(dept1a.getId()));
    }

    @Test
    public void testValidateDeptList_success() {
        // mock 数据
        DeptDO deptDO = randomPojo(DeptDO.class).setStatus(CommonStatusEnum.ENABLE.getStatus());
        deptMapper.insert(deptDO);
        // 准备参数
        List<Long> ids = singletonList(deptDO.getId());

        // 调用，并断言
        assertDoesNotThrow(() -> deptService.validateDeptList(ids));
    }

    @Test
    public void testValidateDeptList_notFound() {
        // 准备参数
        List<Long> ids = singletonList(randomLongId());

        // 调用，并断言异常
        assertServiceException(() -> deptService.validateDeptList(ids), DEPT_NOT_FOUND);
    }

    @Test
    public void testValidateDeptList_notEnable() {
        // mock 数据
        DeptDO deptDO = randomPojo(DeptDO.class).setStatus(CommonStatusEnum.DISABLE.getStatus());
        deptMapper.insert(deptDO);
        // 准备参数
        List<Long> ids = singletonList(deptDO.getId());

        // 调用，并断言异常
        assertServiceException(() -> deptService.validateDeptList(ids), DEPT_NOT_ENABLE, deptDO.getName());
    }

}
