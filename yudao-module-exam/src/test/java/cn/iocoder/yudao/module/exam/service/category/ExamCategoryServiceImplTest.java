package cn.iocoder.yudao.module.exam.service.category;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.exam.controller.admin.category.vo.ExamCategorySaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.enums.category.ExamCategoryTypeEnum;
import cn.iocoder.yudao.module.exam.service.BaseExamServiceTest;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link ExamCategoryServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamCategoryServiceImplTest extends BaseExamServiceTest {

    @Resource
    private ExamCategoryService categoryService;

    @Test
    public void testCreateCategory_level() {
        // 准备参数
        Long parentId = 0L;
        for (int i = 1; i <= 4; i++) {
            parentId = categoryService.createCategory(buildCategory("第" + i + "级", parentId));
        }
        Long lastId = parentId;

        // 调用，并断言异常：超过 4 级
        assertServiceException(() -> categoryService.createCategory(buildCategory("第5级", lastId)),
                CATEGORY_LEVEL_EXCEED, 4);
    }

    @Test
    public void testUpdateCategory_parentError() {
        // 准备参数
        Long parentId = categoryService.createCategory(buildCategory("父级", 0L));
        Long childId = categoryService.createCategory(buildCategory("子级", parentId));

        // 调用，并断言异常：父级不能是自己或自己的下级
        assertServiceException(() -> categoryService.updateCategory(buildCategory("父级", childId).setId(parentId)),
                CATEGORY_PARENT_ERROR);
        assertServiceException(() -> categoryService.updateCategory(buildCategory("父级", parentId).setId(parentId)),
                CATEGORY_PARENT_ERROR);

        // 调用，并断言异常：同级重名
        assertServiceException(() -> categoryService.createCategory(buildCategory("父级", 0L)),
                CATEGORY_NAME_DUPLICATE, "父级");
    }

    @Test
    public void testDeleteCategory() {
        // 准备参数
        Long parentId = categoryService.createCategory(buildCategory("父级", 0L));
        Long childId = categoryService.createCategory(buildCategory("子级", parentId));
        Long bankId = createBank("使用分类的题库", false);
        bankMapper.updateById(new ExamBankDO().setId(bankId).setCategoryId(childId));

        // 调用，并断言异常：有下级、被使用
        assertServiceException(() -> categoryService.deleteCategory(parentId), CATEGORY_HAS_CHILDREN);
        assertServiceException(() -> categoryService.deleteCategory(childId), CATEGORY_USED, 1L);

        // 调用，并断言：成功
        bankMapper.deleteById(bankId);
        categoryService.deleteCategory(childId);
        assertEquals(1, categoryService.getCategoryIdsWithChildren(parentId).size());
    }

    private ExamCategorySaveReqVO buildCategory(String name, Long parentId) {
        return new ExamCategorySaveReqVO().setName(name).setParentId(parentId).setSort(0)
                .setType(ExamCategoryTypeEnum.BANK.getType()).setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

}
