package cn.iocoder.yudao.module.mes.service.md.item;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemTypeDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemTypeMapper;
import cn.iocoder.yudao.module.mes.enums.md.MesMdItemTypeEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_ITEM_TYPE_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * {@link MesMdItemTypeServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import(MesMdItemTypeServiceImpl.class)
public class MesMdItemTypeServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MesMdItemTypeServiceImpl itemTypeService;

    @Resource
    private MesMdItemTypeMapper itemTypeMapper;

    @MockitoBean
    private MesMdItemService itemService;

    @Test
    public void testValidateItemTypeExists_disable() {
        // mock 数据（已停用的分类）
        MesMdItemTypeDO itemType = new MesMdItemTypeDO().setCode("TYPE001").setName("原材料")
                .setParentId(MesMdItemTypeDO.PARENT_ID_ROOT).setItemOrProduct(MesMdItemTypeEnum.ITEM.getValue())
                .setSort(1).setStatus(CommonStatusEnum.DISABLE.getStatus());
        itemTypeMapper.insert(itemType);

        // 调用，并断言：只校验存在，不限制状态
        assertDoesNotThrow(() -> itemTypeService.validateItemTypeExists(itemType.getId()));
    }

    @Test
    public void testValidateItemTypeExists_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> itemTypeService.validateItemTypeExists(id), MD_ITEM_TYPE_NOT_EXISTS);
    }

}
