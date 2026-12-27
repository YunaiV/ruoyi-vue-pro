package cn.iocoder.yudao.module.lms.service.course;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCategoryMapper;
import cn.iocoder.yudao.module.lms.service.BaseLmsServiceTest;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.CATEGORY_PARENT_IS_SELF_OR_CHILD;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * {@link LmsCategoryServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class LmsCategoryServiceImplTest extends BaseLmsServiceTest {

    @Resource
    private LmsCategoryServiceImpl categoryService;

    @Resource
    private LmsCategoryMapper categoryMapper;

    @Test
    public void testValidateCategoryForSave_levelUnlimited() {
        // mock 数据：已有 4 级分类
        Long parentId = LmsCategoryDO.PARENT_ID_ROOT;
        for (int level = 1; level <= 4; level++) {
            parentId = createCategory(parentId, "分类" + level).getId();
        }
        // 准备参数
        Long leafId = parentId;

        // 调用，并断言：第 5 级分类可以保存
        assertDoesNotThrow(() -> categoryService.validateCategoryForSave(null, leafId, "分类5"));
    }

    @Test
    public void testValidateCategoryForSave_parentIsChild() {
        // mock 数据
        LmsCategoryDO root = createCategory(LmsCategoryDO.PARENT_ID_ROOT, "分类1");
        LmsCategoryDO child = createCategory(root.getId(), "分类2");
        LmsCategoryDO grandchild = createCategory(child.getId(), "分类3");

        // 调用，并断言异常
        assertServiceException(() -> categoryService.validateCategoryForSave(root.getId(), grandchild.getId(), root.getName()),
                CATEGORY_PARENT_IS_SELF_OR_CHILD);
    }

    private LmsCategoryDO createCategory(Long parentId, String name) {
        LmsCategoryDO category = new LmsCategoryDO().setParentId(parentId).setName(name)
                .setSort(0).setStatus(CommonStatusEnum.ENABLE.getStatus());
        categoryMapper.insert(category);
        return category;
    }

}
