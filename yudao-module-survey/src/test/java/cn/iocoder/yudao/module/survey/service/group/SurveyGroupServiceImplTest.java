package cn.iocoder.yudao.module.survey.service.group;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.group.vo.SurveyGroupListReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.group.vo.SurveyGroupSaveReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.group.SurveyGroupDO;
import cn.iocoder.yudao.module.survey.dal.mysql.group.SurveyGroupMapper;
import cn.iocoder.yudao.module.survey.service.survey.SurveyService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;

/**
 * {@link SurveyGroupServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(SurveyGroupServiceImpl.class)
public class SurveyGroupServiceImplTest extends BaseDbUnitTest {

    @Resource
    private SurveyGroupServiceImpl groupService;
    @Resource
    private SurveyGroupMapper groupMapper;

    @MockitoBean
    private SurveyService surveyService;

    @Test
    public void testCreateGroup_multiLevel() {
        // mock 数据
        Long firstId = createGroup(SurveyGroupDO.PARENT_ID_ROOT, "一级");
        Long secondId = createGroup(firstId, "二级");
        Long otherSecondId = createGroup(firstId, "另一个二级");

        // 调用：不限制层级
        Long thirdId = createGroup(secondId, "三级");
        Long fourthId = createGroup(thirdId, "四级");
        // 断言：包含全部下级
        assertEquals(Arrays.asList(firstId, secondId, otherSecondId, thirdId, fourthId),
                groupService.getGroupIdListWithChildren(firstId));
        assertEquals(Arrays.asList(thirdId, fourthId), groupService.getGroupIdListWithChildren(thirdId));
        assertEquals(Collections.singletonList(fourthId), groupService.getGroupIdListWithChildren(fourthId));
    }

    @Test
    public void testCreateGroup_nameDuplicate() {
        // mock 数据
        Long parentId = createGroup(SurveyGroupDO.PARENT_ID_ROOT, "同名");

        // 调用，并断言异常：同级重名
        assertServiceException(() -> createGroup(SurveyGroupDO.PARENT_ID_ROOT, "同名"), GROUP_NAME_DUPLICATE);

        // 调用，并断言：不同级允许
        assertNotNull(createGroup(parentId, "同名"));
    }

    @Test
    public void testUpdateGroup_parent() {
        // mock 数据
        Long firstId = createGroup(SurveyGroupDO.PARENT_ID_ROOT, "分组一");
        Long secondId = createGroup(SurveyGroupDO.PARENT_ID_ROOT, "分组二");
        Long childId = createGroup(firstId, "下级");
        Long grandchildId = createGroup(childId, "下级的下级");

        // 调用，并断言异常：上级不能为自己，也不能为自己的任意下级
        assertServiceException(() -> updateGroup(firstId, firstId, "分组一"), GROUP_PARENT_ERROR);
        assertServiceException(() -> updateGroup(firstId, childId, "分组一"), GROUP_PARENT_IS_CHILD);
        assertServiceException(() -> updateGroup(firstId, grandchildId, "分组一"), GROUP_PARENT_IS_CHILD);

        // 调用：带有下级的分组可以移动
        updateGroup(firstId, secondId, "分组一");
        // 断言
        assertEquals(secondId, groupMapper.selectById(firstId).getParentId());
        assertEquals(Arrays.asList(secondId, firstId, childId, grandchildId),
                groupService.getGroupIdListWithChildren(secondId));
    }

    @Test
    public void testUpdateGroup_notExists() {
        // mock 数据
        Long id = createGroup(SurveyGroupDO.PARENT_ID_ROOT, "分组") + 1;

        // 调用，并断言异常
        assertServiceException(() -> updateGroup(id, SurveyGroupDO.PARENT_ID_ROOT, "改名"), GROUP_NOT_EXISTS);
        assertServiceException(() -> groupService.deleteGroup(id), GROUP_NOT_EXISTS);
        assertServiceException(() -> createGroup(id, "下级"), GROUP_NOT_EXISTS);
        assertServiceException(() -> groupService.validateGroup(id), GROUP_NOT_EXISTS);
    }

    @Test
    public void testDeleteGroup() {
        // mock 数据
        Long parentId = createGroup(SurveyGroupDO.PARENT_ID_ROOT, "一级");
        Long childId = createGroup(parentId, "二级");

        // 调用，并断言异常：有下级时不能删除
        assertServiceException(() -> groupService.deleteGroup(parentId), GROUP_DELETE_FAIL_HAS_CHILDREN);

        // 调用：没有下级时可以删除
        groupService.deleteGroup(childId);
        // 断言：问卷移到未分组
        assertNull(groupMapper.selectById(childId));
        verify(surveyService).updateSurveyListGroupIdNullByGroupId(childId);
    }

    @Test
    public void testGetGroup() {
        // mock 数据
        Long id = createGroup(SurveyGroupDO.PARENT_ID_ROOT, "客户调研");

        // 调用
        SurveyGroupDO group = groupService.getGroup(id);
        // 断言
        assertEquals(id, group.getId());
        assertEquals("客户调研", group.getName());

        // 调用，并断言：分组不存在，或者编号为空
        assertNull(groupService.getGroup(id + 1));
        assertNull(groupService.getGroup(null));
    }

    @Test
    public void testGetGroupList_name() {
        // mock 数据
        Long firstId = createGroup(SurveyGroupDO.PARENT_ID_ROOT, "客户调研");
        Long secondId = createGroup(firstId, "重点客户");
        Long thirdId = createGroup(SurveyGroupDO.PARENT_ID_ROOT, "员工调研");

        // 调用，并断言：按名称模糊匹配
        assertEquals(Arrays.asList(firstId, secondId), convertList(
                groupService.getGroupList(new SurveyGroupListReqVO().setName("客户")), SurveyGroupDO::getId));
        assertEquals(Arrays.asList(firstId, secondId, thirdId), convertList(
                groupService.getGroupList(new SurveyGroupListReqVO()), SurveyGroupDO::getId));
    }

    @Test
    public void testGetGroupIdListWithChildren_notExists() {
        // mock 数据
        Long id = createGroup(SurveyGroupDO.PARENT_ID_ROOT, "一级");

        // 调用，并断言：分组不存在，或者编号为空，都返回空列表
        assertTrue(groupService.getGroupIdListWithChildren(id + 1).isEmpty());
        assertTrue(groupService.getGroupIdListWithChildren(null).isEmpty());
    }

    private Long createGroup(Long parentId, String name) {
        return groupService.createGroup(new SurveyGroupSaveReqVO().setParentId(parentId).setName(name).setSort(0));
    }

    private void updateGroup(Long id, Long parentId, String name) {
        groupService.updateGroup(new SurveyGroupSaveReqVO().setId(id).setParentId(parentId).setName(name).setSort(0));
    }

}
