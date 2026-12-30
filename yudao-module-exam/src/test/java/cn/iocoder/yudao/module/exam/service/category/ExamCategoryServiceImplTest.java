package cn.iocoder.yudao.module.exam.service.category;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.category.vo.ExamCategoryListReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.category.vo.ExamCategorySaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.enums.category.ExamCategoryTypeEnum;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankDocumentService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * {@link ExamCategoryServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import({ExamCategoryServiceImpl.class, ExamBankServiceImpl.class}) // 题库 Service 用于真实统计分类的使用数量
public class ExamCategoryServiceImplTest extends BaseDbUnitTest {

    @Resource
    private ExamCategoryServiceImpl categoryService;

    @Resource
    private ExamBankMapper bankMapper;

    @MockitoBean
    private ExamBankDocumentService bankDocumentService;
    @MockitoBean
    private ExamQuestionService questionService;
    @MockitoBean
    private ExamPaperService paperService;
    @MockitoBean
    private ExamExaminationService examService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;

    @Test
    public void testCreateCategory_noLevelLimit() {
        // 准备参数
        Long parentId = 0L;
        for (int i = 1; i <= 5; i++) {
            parentId = categoryService.createCategory(buildCategory("第" + i + "级", parentId));
        }
        Long lastId = parentId;

        // 调用：不限制层级，第 6 级也能创建
        Long id = categoryService.createCategory(buildCategory("第6级", lastId));
        // 断言
        assertEquals(lastId, categoryService.getCategory(id).getParentId());
    }

    @Test
    public void testCreateCategory_parentNotExists() {
        // 准备参数：其它类型的分类
        Long paperCategoryId = categoryService.createCategory(buildCategory("试卷分类", 0L)
                .setType(ExamCategoryTypeEnum.PAPER.getType()));

        // 调用，并断言异常：父级不存在
        assertServiceException(() -> categoryService.createCategory(buildCategory("子级", -1L)),
                CATEGORY_PARENT_NOT_EXISTS);

        // 调用，并断言异常：父级的类型不同
        assertServiceException(() -> categoryService.createCategory(buildCategory("子级", paperCategoryId)),
                CATEGORY_PARENT_NOT_EXISTS);
    }

    @Test
    public void testUpdateCategory_parentError() {
        // 准备参数：A > B > C 三级
        Long aId = categoryService.createCategory(buildCategory("A", 0L));
        Long bId = categoryService.createCategory(buildCategory("B", aId));
        Long cId = categoryService.createCategory(buildCategory("C", bId));

        // 调用，并断言异常：父级不能是自己
        assertServiceException(() -> categoryService.updateCategory(buildCategory("A", aId).setId(aId)),
                CATEGORY_PARENT_ERROR);

        // 调用，并断言异常：父级不能是自己的直接下级、间接下级，避免成环
        assertServiceException(() -> categoryService.updateCategory(buildCategory("A", bId).setId(aId)),
                CATEGORY_PARENT_ERROR);
        assertServiceException(() -> categoryService.updateCategory(buildCategory("A", cId).setId(aId)),
                CATEGORY_PARENT_ERROR);

        // 调用，并断言：C 移到顶级成功
        categoryService.updateCategory(buildCategory("C", 0L).setId(cId));
        assertEquals(0L, categoryService.getCategory(cId).getParentId());
    }

    @Test
    public void testSaveCategory_nameDuplicate() {
        // 准备参数
        Long parentId = categoryService.createCategory(buildCategory("父级", 0L));
        Long childId = categoryService.createCategory(buildCategory("子级", parentId));
        Long siblingId = categoryService.createCategory(buildCategory("兄弟", parentId));

        // 调用，并断言异常：新增时同级重名
        assertServiceException(() -> categoryService.createCategory(buildCategory("父级", 0L)),
                CATEGORY_NAME_DUPLICATE, "父级");

        // 调用，并断言异常：修改时同级重名
        assertServiceException(() -> categoryService.updateCategory(buildCategory("子级", parentId).setId(siblingId)),
                CATEGORY_NAME_DUPLICATE, "子级");

        // 调用，并断言：保持自身名称、不同级同名、不同类型同名，都成功
        categoryService.updateCategory(buildCategory("子级", parentId).setId(childId).setSort(1));
        categoryService.createCategory(buildCategory("子级", 0L));
        categoryService.createCategory(buildCategory("父级", 0L).setType(ExamCategoryTypeEnum.PAPER.getType()));
        assertEquals(1, categoryService.getCategory(childId).getSort());
    }

    @Test
    public void testDeleteCategory() {
        // 准备参数
        Long parentId = categoryService.createCategory(buildCategory("父级", 0L));
        Long childId = categoryService.createCategory(buildCategory("子级", parentId));
        Long bankId = createBank("使用分类的题库", false);
        ExamBankDO updateObj = new ExamBankDO().setId(bankId).setCategoryId(childId);
        bankMapper.updateById(updateObj);

        // 调用，并断言异常：有下级、被使用
        assertServiceException(() -> categoryService.deleteCategory(parentId), CATEGORY_HAS_CHILDREN);
        assertServiceException(() -> categoryService.deleteCategory(childId), CATEGORY_USED, 1L);

        // 调用，并断言：成功
        bankMapper.deleteById(bankId);
        categoryService.deleteCategory(childId);
        assertEquals(1, categoryService.getCategoryIdsWithChildren(parentId).size());
    }

    @Test
    public void testGetCategoryList_keepParents() {
        // 准备参数
        Long rootId = categoryService.createCategory(buildCategory("根", 0L));
        Long parentId = categoryService.createCategory(buildCategory("父级", rootId));
        Long childId = categoryService.createCategory(buildCategory("命中子级", parentId));
        Long siblingId = categoryService.createCategory(buildCategory("兄弟", parentId));
        ExamCategoryListReqVO reqVO = new ExamCategoryListReqVO();
        reqVO.setType(ExamCategoryTypeEnum.BANK.getType());
        reqVO.setName("命中");

        // 调用
        List<ExamCategoryDO> list = categoryService.getCategoryList(reqVO);
        // 断言：命中的子级连同全部上级返回，未命中的兄弟不返回
        assertEquals(Set.of(rootId, parentId, childId), convertSet(list, ExamCategoryDO::getId));
        assertFalse(convertSet(list, ExamCategoryDO::getId).contains(siblingId));
    }

    @Test
    public void testValidateCategory_parentDisabled() {
        // 准备参数
        Long parentId = categoryService.createCategory(buildCategory("父级", 0L));
        Long childId = categoryService.createCategory(buildCategory("子级", parentId));
        categoryService.updateCategoryStatus(parentId, CommonStatusEnum.DISABLE.getStatus());

        // 调用，并断言异常：子级自身启用，但父级停用
        assertServiceException(() -> categoryService.validateCategory(childId, ExamCategoryTypeEnum.BANK.getType()),
                CATEGORY_DISABLED, "子级");
    }

    @Test
    public void testGetSimpleCategoryList() {
        // 准备参数：停用父级与它的子级；另一个启用的分类
        Long parentId = categoryService.createCategory(buildCategory("停用父级", 0L));
        Long childId = categoryService.createCategory(buildCategory("子级", parentId));
        Long enableId = categoryService.createCategory(buildCategory("启用", 0L));
        categoryService.updateCategoryStatus(parentId, CommonStatusEnum.DISABLE.getStatus());
        Integer type = ExamCategoryTypeEnum.BANK.getType();

        // 调用，并断言：不传状态时，包含停用分类
        assertEquals(Set.of(parentId, childId, enableId),
                convertSet(categoryService.getSimpleCategoryList(type, null), ExamCategoryDO::getId));

        // 调用，并断言：传启用时，过滤停用分类及它的下级
        assertEquals(Set.of(enableId), convertSet(categoryService.getSimpleCategoryList(
                type, CommonStatusEnum.ENABLE.getStatus()), ExamCategoryDO::getId));
    }

    /**
     * 构建题库分类的保存参数；默认启用
     *
     * @param name 分类名称
     * @param parentId 父级分类编号
     * @return 保存参数
     */
    private ExamCategorySaveReqVO buildCategory(String name, Long parentId) {
        return new ExamCategorySaveReqVO().setName(name).setParentId(parentId).setSort(0)
                .setType(ExamCategoryTypeEnum.BANK.getType()).setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    private Long createBank(String name, boolean practiceEnabled) {
        ExamBankDO bank = new ExamBankDO().setCategoryId(0L).setName(name).setPracticeEnabled(practiceEnabled)
                .setPracticeDeptIds(new ArrayList<>()).setStatus(CommonStatusEnum.ENABLE.getStatus());
        bankMapper.insert(bank);
        return bank.getId();
    }

}
