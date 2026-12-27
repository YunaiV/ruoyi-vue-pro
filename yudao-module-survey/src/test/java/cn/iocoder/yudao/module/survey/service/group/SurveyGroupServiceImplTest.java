package cn.iocoder.yudao.module.survey.service.group;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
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

    private static final Long USER_ID = 100L;
    private static final Long OTHER_USER_ID = 200L;

    @Resource
    private SurveyGroupServiceImpl groupService;
    @Resource
    private SurveyGroupMapper groupMapper;

    @MockitoBean
    private SurveyService surveyService;

    @Test
    public void testCreateGroup_multiLevel() {
        // mock 数据
        Long firstId = createGroup(USER_ID, SurveyGroupDO.PARENT_ID_ROOT, "一级");
        Long secondId = createGroup(USER_ID, firstId, "二级");
        Long otherSecondId = createGroup(USER_ID, firstId, "另一个二级");

        // 调用：不限制层级
        Long thirdId = createGroup(USER_ID, secondId, "三级");
        Long fourthId = createGroup(USER_ID, thirdId, "四级");
        // 断言：包含全部下级
        assertEquals(Arrays.asList(firstId, secondId, otherSecondId, thirdId, fourthId),
                groupService.getGroupIdListWithChildren(USER_ID, firstId));
        assertEquals(Arrays.asList(thirdId, fourthId), groupService.getGroupIdListWithChildren(USER_ID, thirdId));
        assertEquals(Collections.singletonList(fourthId), groupService.getGroupIdListWithChildren(USER_ID, fourthId));
    }

    @Test
    public void testCreateGroup_nameDuplicate() {
        // mock 数据
        Long parentId = createGroup(USER_ID, SurveyGroupDO.PARENT_ID_ROOT, "同名");

        // 调用，并断言异常：同级重名
        assertServiceException(() -> createGroup(USER_ID, SurveyGroupDO.PARENT_ID_ROOT, "同名"), GROUP_NAME_DUPLICATE);

        // 调用，并断言：不同级、不同用户允许
        assertNotNull(createGroup(USER_ID, parentId, "同名"));
        assertNotNull(createGroup(OTHER_USER_ID, SurveyGroupDO.PARENT_ID_ROOT, "同名"));
    }

    @Test
    public void testUpdateGroup_parent() {
        // mock 数据
        Long firstId = createGroup(USER_ID, SurveyGroupDO.PARENT_ID_ROOT, "分组一");
        Long secondId = createGroup(USER_ID, SurveyGroupDO.PARENT_ID_ROOT, "分组二");
        Long childId = createGroup(USER_ID, firstId, "下级");
        Long grandchildId = createGroup(USER_ID, childId, "下级的下级");

        // 调用，并断言异常：上级不能为自己，也不能为自己的任意下级
        assertServiceException(() -> updateGroup(USER_ID, firstId, firstId, "分组一"), GROUP_PARENT_ERROR);
        assertServiceException(() -> updateGroup(USER_ID, firstId, childId, "分组一"), GROUP_PARENT_IS_CHILD);
        assertServiceException(() -> updateGroup(USER_ID, firstId, grandchildId, "分组一"), GROUP_PARENT_IS_CHILD);

        // 调用：带有下级的分组可以移动
        updateGroup(USER_ID, firstId, secondId, "分组一");
        // 断言
        assertEquals(secondId, groupMapper.selectById(firstId).getParentId());
        assertEquals(Arrays.asList(secondId, firstId, childId, grandchildId),
                groupService.getGroupIdListWithChildren(USER_ID, secondId));
    }

    @Test
    public void testUpdateGroup_otherUser() {
        // mock 数据
        Long id = createGroup(USER_ID, SurveyGroupDO.PARENT_ID_ROOT, "分组");

        // 调用，并断言异常：他人的分组视为不存在
        assertServiceException(() -> updateGroup(OTHER_USER_ID, id, SurveyGroupDO.PARENT_ID_ROOT, "改名"), GROUP_NOT_EXISTS);
        assertServiceException(() -> groupService.deleteGroup(OTHER_USER_ID, id), GROUP_NOT_EXISTS);
        assertServiceException(() -> createGroup(OTHER_USER_ID, id, "下级"), GROUP_NOT_EXISTS);

        // 调用，并断言：他人看不到该分组
        assertTrue(groupService.getGroupList(OTHER_USER_ID).isEmpty());
    }

    @Test
    public void testDeleteGroup() {
        // mock 数据
        Long parentId = createGroup(USER_ID, SurveyGroupDO.PARENT_ID_ROOT, "一级");
        Long childId = createGroup(USER_ID, parentId, "二级");

        // 调用，并断言异常：有下级时不能删除
        assertServiceException(() -> groupService.deleteGroup(USER_ID, parentId), GROUP_DELETE_FAIL_HAS_CHILDREN);

        // 调用：没有下级时可以删除
        groupService.deleteGroup(USER_ID, childId);
        // 断言：问卷移到未分组
        assertNull(groupMapper.selectById(childId));
        verify(surveyService).updateSurveyListGroupIdNullByGroupId(childId);
    }

    private Long createGroup(Long userId, Long parentId, String name) {
        return groupService.createGroup(userId, new SurveyGroupSaveReqVO().setParentId(parentId).setName(name).setSort(0));
    }

    private void updateGroup(Long userId, Long id, Long parentId, String name) {
        groupService.updateGroup(userId, new SurveyGroupSaveReqVO().setId(id).setParentId(parentId).setName(name).setSort(0));
    }

}
