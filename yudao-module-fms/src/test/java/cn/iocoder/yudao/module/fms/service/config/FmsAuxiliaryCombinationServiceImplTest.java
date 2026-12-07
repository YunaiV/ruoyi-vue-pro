package cn.iocoder.yudao.module.fms.service.config;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.fms.dal.dataobject.config.FmsAuxiliaryCombinationDO;
import cn.iocoder.yudao.module.fms.dal.mysql.config.FmsAuxiliaryCombinationMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link FmsAuxiliaryCombinationServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(FmsAuxiliaryCombinationServiceImpl.class)
public class FmsAuxiliaryCombinationServiceImplTest extends BaseDbUnitTest {

    @Resource
    private FmsAuxiliaryCombinationServiceImpl auxiliaryCombinationService;
    @Resource
    private FmsAuxiliaryCombinationMapper auxiliaryCombinationMapper;

    @Test
    public void testDeleteAuxiliaryCombinationListByAuxiliaryItemIds() {
        // mock 数据
        FmsAuxiliaryCombinationDO.AuxiliaryItem deletedItem = FmsAuxiliaryCombinationDO.AuxiliaryItem.builder()
                .typeId(31L).itemId(41L).build();
        FmsAuxiliaryCombinationDO deletedCombination = new FmsAuxiliaryCombinationDO().setAccountSetId(1L)
                .setSubjectId(101L).setItems(Collections.singletonList(deletedItem));
        auxiliaryCombinationMapper.insert(deletedCombination);
        FmsAuxiliaryCombinationDO retainedCombination = new FmsAuxiliaryCombinationDO().setAccountSetId(1L)
                .setSubjectId(101L).setItems(Collections.singletonList(
                        FmsAuxiliaryCombinationDO.AuxiliaryItem.builder().typeId(31L).itemId(42L).build()));
        auxiliaryCombinationMapper.insert(retainedCombination);

        // 调用
        auxiliaryCombinationService.deleteAuxiliaryCombinationListByAuxiliaryItemIds(
                1L, Collections.singletonList(41L));
        // 断言
        assertNull(auxiliaryCombinationMapper.selectById(deletedCombination.getId()));
        assertPojoEquals(retainedCombination,
                auxiliaryCombinationMapper.selectById(retainedCombination.getId()), "deleted");
    }

    @Test
    public void testUpdateAuxiliaryCombinationListSubjectBySubjectId() {
        // mock 数据：待迁移科目的两个辅助核算组合
        FmsAuxiliaryCombinationDO combination1 = buildCombination(1L, 101L, 41L);
        auxiliaryCombinationMapper.insert(combination1);
        FmsAuxiliaryCombinationDO combination2 = buildCombination(1L, 101L, 42L);
        auxiliaryCombinationMapper.insert(combination2);
        // mock 数据：同账套其它科目、其它账套同编号科目的组合，不应被波及
        FmsAuxiliaryCombinationDO otherSubjectCombination = buildCombination(1L, 102L, 41L);
        auxiliaryCombinationMapper.insert(otherSubjectCombination);
        FmsAuxiliaryCombinationDO otherAccountSetCombination = buildCombination(2L, 101L, 41L);
        auxiliaryCombinationMapper.insert(otherAccountSetCombination);

        // 调用
        auxiliaryCombinationService.updateAuxiliaryCombinationListSubjectBySubjectId(1L, 101L, 111L);
        // 断言：待迁移科目的组合改挂到目标科目，辅助核算项目不变
        FmsAuxiliaryCombinationDO result1 = auxiliaryCombinationMapper.selectById(combination1.getId());
        assertEquals(111L, result1.getSubjectId());
        assertEquals(41L, result1.getItems().get(0).getItemId());
        assertEquals(111L, auxiliaryCombinationMapper.selectById(combination2.getId()).getSubjectId());
        // 断言：其它科目、其它账套的组合不变
        assertEquals(102L, auxiliaryCombinationMapper.selectById(otherSubjectCombination.getId()).getSubjectId());
        assertEquals(101L, auxiliaryCombinationMapper.selectById(otherAccountSetCombination.getId()).getSubjectId());
    }

    private FmsAuxiliaryCombinationDO buildCombination(Long accountSetId, Long subjectId, Long itemId) {
        return new FmsAuxiliaryCombinationDO().setAccountSetId(accountSetId).setSubjectId(subjectId)
                .setItems(Collections.singletonList(
                        FmsAuxiliaryCombinationDO.AuxiliaryItem.builder().typeId(31L).itemId(itemId).build()));
    }

}
