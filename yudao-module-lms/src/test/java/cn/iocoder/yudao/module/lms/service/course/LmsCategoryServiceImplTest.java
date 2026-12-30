package cn.iocoder.yudao.module.lms.service.course;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.category.LmsCategorySaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCategoryMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScopeTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanServiceImpl;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link LmsCategoryServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsCategoryServiceImpl.class, LmsCourseServiceImpl.class, LmsPlanServiceImpl.class})
public class LmsCategoryServiceImplTest extends BaseDbUnitTest {

    @Resource
    private LmsCategoryServiceImpl categoryService;

    @Resource
    private LmsCategoryMapper categoryMapper;
    @Resource
    private LmsCourseMapper courseMapper;
    @Resource
    private LmsPlanMapper planMapper;

    @MockitoBean
    private LmsLecturerService lecturerService;
    @MockitoBean
    private LmsCertificateTemplateService certificateTemplateService;
    @MockitoBean
    private LmsPlanUserService planUserService;
    @MockitoBean
    private LmsPlanScheduleService planScheduleService;
    @MockitoBean
    private LmsEnrollmentService enrollmentService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;

    @Test
    public void testCreateCategory_success() {
        // 准备参数
        LmsCategorySaveReqVO reqVO = buildSaveReqVO(null, LmsCategoryDO.PARENT_ID_ROOT, "分类1");

        // 调用
        Long id = categoryService.createCategory(reqVO);
        // 断言
        assertNotNull(id);
        assertPojoEquals(reqVO, categoryMapper.selectById(id), "id");
    }

    @Test
    public void testCreateCategory_nameDuplicate() {
        // mock 数据
        createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1");
        // 准备参数
        LmsCategorySaveReqVO reqVO = buildSaveReqVO(null, LmsCategoryDO.PARENT_ID_ROOT, "分类1");

        // 调用，并断言异常
        assertServiceException(() -> categoryService.createCategory(reqVO), CATEGORY_NAME_DUPLICATE);
        // 断言：没有新增分类
        assertEquals(1, categoryMapper.selectCount());
    }

    @Test
    public void testCreateCategory_sameNameInDifferentLevel() {
        // mock 数据
        LmsCategoryDO root = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1");
        // 准备参数
        LmsCategorySaveReqVO reqVO = buildSaveReqVO(null, root.getId(), "分类1");

        // 调用
        Long id = categoryService.createCategory(reqVO);
        // 断言
        assertPojoEquals(reqVO, categoryMapper.selectById(id), "id");
    }

    @Test
    public void testUpdateCategory_success() {
        // mock 数据
        LmsCategoryDO category = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1");
        // 准备参数：名称不变，只修改排序与状态
        LmsCategorySaveReqVO reqVO = buildSaveReqVO(category.getId(), LmsCategoryDO.PARENT_ID_ROOT, "分类1")
                .setSort(10).setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用
        categoryService.updateCategory(reqVO);
        // 断言
        assertPojoEquals(reqVO, categoryMapper.selectById(category.getId()));
    }

    @Test
    public void testUpdateCategory_parentNotExists() {
        // mock 数据
        LmsCategoryDO category = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1");
        // 准备参数
        LmsCategorySaveReqVO reqVO = buildSaveReqVO(category.getId(), category.getId() + 1, "分类1");

        // 调用，并断言异常
        assertServiceException(() -> categoryService.updateCategory(reqVO), CATEGORY_PARENT_NOT_EXISTS);
        // 断言：上级分类未变
        assertEquals(LmsCategoryDO.PARENT_ID_ROOT, categoryMapper.selectById(category.getId()).getParentId());
    }

    @Test
    public void testUpdateCategory_parentDisabled() {
        // mock 数据
        LmsCategoryDO parent = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1");
        disableCategory(parent.getId());
        LmsCategoryDO category = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类2");
        // 准备参数
        LmsCategorySaveReqVO reqVO = buildSaveReqVO(category.getId(), parent.getId(), "分类2");

        // 调用，并断言异常
        assertServiceException(() -> categoryService.updateCategory(reqVO), CATEGORY_DISABLED, "分类1");
        // 断言：上级分类未变
        assertEquals(LmsCategoryDO.PARENT_ID_ROOT, categoryMapper.selectById(category.getId()).getParentId());
    }

    @Test
    public void testUpdateCategory_parentIsSelfOrChild() {
        // mock 数据
        LmsCategoryDO root = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1");
        LmsCategoryDO child = createCategory(root.getId(), "分类2");
        // 准备参数
        LmsCategorySaveReqVO selfReqVO = buildSaveReqVO(root.getId(), root.getId(), "分类1");
        LmsCategorySaveReqVO childReqVO = buildSaveReqVO(root.getId(), child.getId(), "分类1");

        // 调用，并断言异常
        assertServiceException(() -> categoryService.updateCategory(selfReqVO), CATEGORY_PARENT_IS_SELF_OR_CHILD);
        assertServiceException(() -> categoryService.updateCategory(childReqVO), CATEGORY_PARENT_IS_SELF_OR_CHILD);
        // 断言：上级分类未变
        assertEquals(LmsCategoryDO.PARENT_ID_ROOT, categoryMapper.selectById(root.getId()).getParentId());
    }

    @Test
    public void testValidateParentCategory_levelUnlimited() {
        // mock 数据：已有 4 级分类
        Long parentId = LmsCategoryDO.PARENT_ID_ROOT;
        for (int level = 1; level <= 4; level++) {
            parentId = createCategory(parentId, "分类" + level).getId();
        }
        // 准备参数
        Long leafId = parentId;

        // 调用，并断言：第 5 级分类可以保存
        assertDoesNotThrow(() -> categoryService.validateParentCategory(null, leafId));
    }

    @Test
    public void testValidateParentCategory_parentIsChild() {
        // mock 数据
        LmsCategoryDO root = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1");
        LmsCategoryDO child = createCategory(root.getId(), "分类2");
        LmsCategoryDO grandchild = createCategory(child.getId(), "分类3");

        // 调用，并断言异常
        assertServiceException(() -> categoryService.validateParentCategory(root.getId(), grandchild.getId()),
                CATEGORY_PARENT_IS_SELF_OR_CHILD);
    }

    @Test
    public void testDeleteCategory_success() {
        // mock 数据
        Long id = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1").getId();
        Long otherId = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类2").getId();

        // 调用
        categoryService.deleteCategory(id);
        // 断言：只删除指定的分类
        assertNull(categoryMapper.selectById(id));
        assertNotNull(categoryMapper.selectById(otherId));
    }

    @Test
    public void testDeleteCategory_hasChildren() {
        // mock 数据
        Long id = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1").getId();
        createCategory(id, "分类2");

        // 调用，并断言异常
        assertServiceException(() -> categoryService.deleteCategory(id), CATEGORY_HAS_CHILDREN);
        // 断言：分类未被删除
        assertNotNull(categoryMapper.selectById(id));
    }

    @Test
    public void testDeleteCategory_usedByCourse() {
        // mock 数据：课程有多个分类，其中之一为待删除分类
        Long id = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1").getId();
        LmsCourseDO course = createCourse();
        courseMapper.updateById(new LmsCourseDO().setId(course.getId()).setCategoryIds(Arrays.asList(1L, id)));

        // 调用，并断言异常
        assertServiceException(() -> categoryService.deleteCategory(id), CATEGORY_USED_BY_COURSE);
        // 断言：分类未被删除
        assertNotNull(categoryMapper.selectById(id));
    }

    @Test
    public void testDeleteCategory_usedByPlan() {
        // mock 数据
        Long id = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1").getId();
        createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.DRAFT.getStatus()).setCategoryId(id));

        // 调用，并断言异常
        assertServiceException(() -> categoryService.deleteCategory(id), CATEGORY_USED_BY_PLAN);
        // 断言：分类未被删除
        assertNotNull(categoryMapper.selectById(id));
    }

    @Test
    public void testValidateCategoryEnabled() {
        // mock 数据
        LmsCategoryDO enabled = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1");
        LmsCategoryDO disabled = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类2");
        disableCategory(disabled.getId());

        // 调用，并断言：启用的分类校验通过
        assertEquals(enabled.getId(), categoryService.validateCategoryEnabled(enabled.getId()).getId());

        // 调用，并断言异常：停用的分类
        assertServiceException(() -> categoryService.validateCategoryEnabled(disabled.getId()),
                CATEGORY_DISABLED, "分类2");
    }

    @Test
    public void testValidateCategoryList() {
        // mock 数据
        LmsCategoryDO enabled = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1");
        LmsCategoryDO disabled = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类2");
        disableCategory(disabled.getId());

        // 调用，并断言：启用的分类、空列表校验通过
        assertDoesNotThrow(() -> categoryService.validateCategoryList(Collections.singletonList(enabled.getId())));
        assertDoesNotThrow(() -> categoryService.validateCategoryList(Collections.emptyList()));

        // 调用，并断言异常：分类不存在
        assertServiceException(() -> categoryService.validateCategoryList(Arrays.asList(enabled.getId(), 1024L)),
                CATEGORY_NOT_EXISTS);

        // 调用，并断言异常：分类停用
        assertServiceException(() -> categoryService.validateCategoryList(Arrays.asList(enabled.getId(), disabled.getId())),
                CATEGORY_DISABLED, "分类2");
    }

    @Test
    public void testGetCategory() {
        // mock 数据
        LmsCategoryDO category = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1");

        // 调用，并断言：存在时返回分类
        assertEquals("分类1", categoryService.getCategory(category.getId()).getName());

        // 调用，并断言：不存在时返回 null
        assertNull(categoryService.getCategory(category.getId() + 1));
    }

    @Test
    public void testGetCategoryMap() {
        // mock 数据
        LmsCategoryDO category = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1");
        LmsCategoryDO otherCategory = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类2");

        // 调用
        Map<Long, LmsCategoryDO> categoryMap = categoryService.getCategoryMap(Collections.singleton(category.getId()));
        // 断言：只返回指定的分类
        assertEquals(1, categoryMap.size());
        assertEquals("分类1", categoryMap.get(category.getId()).getName());
        assertNull(categoryMap.get(otherCategory.getId()));

        // 调用，并断言：编号为空时返回空 Map
        assertTrue(categoryService.getCategoryMap(Collections.<Long>emptySet()).isEmpty());
    }

    @Test
    public void testGetCategoryIdsWithChildren() {
        // mock 数据：other 不是 root 的下级
        LmsCategoryDO root = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1");
        LmsCategoryDO child = createCategory(root.getId(), "分类2");
        LmsCategoryDO grandchild = createCategory(child.getId(), "分类3");
        LmsCategoryDO other = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类4");
        createCategory(other.getId(), "分类5");

        // 调用
        Set<Long> ids = categoryService.getCategoryIdsWithChildren(root.getId());
        // 断言：包含自身与全部下级
        assertEquals(new HashSet<>(Arrays.asList(root.getId(), child.getId(), grandchild.getId())), ids);

        // 调用，并断言：编号为空时返回 null
        assertNull(categoryService.getCategoryIdsWithChildren(null));
    }

    private static LmsCategorySaveReqVO buildSaveReqVO(Long id, Long parentId, String name) {
        return new LmsCategorySaveReqVO().setId(id).setParentId(parentId).setName(name)
                .setSort(1).setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    private LmsCategoryDO createCategory(Long parentId, String name) {
        LmsCategoryDO category = new LmsCategoryDO().setParentId(parentId).setName(name)
                .setSort(0).setStatus(CommonStatusEnum.ENABLE.getStatus());
        categoryMapper.insert(category);
        return category;
    }

    private LmsCourseDO createCourse() {
        LmsCourseDO course = new LmsCourseDO().setName("安全生产").setCategoryIds(Collections.singletonList(1L))
                .setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus());
        courseMapper.insert(course);
        return course;
    }

    private void createPlan(LmsPlanDO plan) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        plan.setName("新员工培训").setOwnerUserId(1L).setDeptId(10L)
                .setStartTime(now.minusDays(1)).setEndTime(now.plusDays(7))
                .setScopeType(LmsPlanScopeTypeEnum.USER.getType()).setJoinMode(LmsPlanJoinModeEnum.ASSIGN.getMode());
        planMapper.insert(plan);
    }

    private void disableCategory(Long id) {
        categoryMapper.updateById(new LmsCategoryDO().setId(id).setStatus(CommonStatusEnum.DISABLE.getStatus()));
    }

}
