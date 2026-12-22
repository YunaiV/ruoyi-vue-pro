package cn.iocoder.yudao.module.trade.service.delivery;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.trade.controller.admin.delivery.vo.express.DeliveryExpressSaveReqVO;
import cn.iocoder.yudao.module.trade.dal.dataobject.delivery.DeliveryExpressDO;
import cn.iocoder.yudao.module.trade.dal.mysql.delivery.DeliveryExpressMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomCommonStatus;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.trade.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link DeliveryExpressServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(DeliveryExpressServiceImpl.class)
public class DeliveryExpressServiceImplTest extends BaseDbUnitTest {

    @Resource
    private DeliveryExpressServiceImpl deliveryExpressService;

    @Resource
    private DeliveryExpressMapper deliveryExpressMapper;

    @Test
    public void testCreateDeliveryExpress_success() {
        // mock 数据
        DeliveryExpressDO dbExpress = insertExpress();
        // 准备参数：传入已有记录的编号，新增时应被忽略
        DeliveryExpressSaveReqVO reqVO = randomPojo(DeliveryExpressSaveReqVO.class, o -> o.setId(dbExpress.getId()));
        reqVO.setStatus(randomCommonStatus());

        // 调用
        Long id = deliveryExpressService.createDeliveryExpress(reqVO);
        // 断言：新增一条记录
        assertNotNull(id);
        assertNotEquals(dbExpress.getId(), id);
        assertPojoEquals(reqVO, deliveryExpressMapper.selectById(id), "id");
        // 断言：已有记录未被覆盖
        assertPojoEquals(dbExpress, deliveryExpressMapper.selectById(dbExpress.getId()));
    }

    @Test
    public void testCreateDeliveryExpress_codeDuplicate() {
        // mock 数据
        DeliveryExpressDO dbExpress = insertExpress();
        // 准备参数：编码已被使用
        DeliveryExpressSaveReqVO reqVO = randomPojo(DeliveryExpressSaveReqVO.class, o -> o.setId(null)
                .setCode(dbExpress.getCode()));
        reqVO.setStatus(randomCommonStatus());

        // 调用，并断言异常
        assertServiceException(() -> deliveryExpressService.createDeliveryExpress(reqVO), EXPRESS_CODE_DUPLICATE);
        // 断言：未新增记录
        assertEquals(1L, deliveryExpressMapper.selectCount());
    }

    @Test
    public void testUpdateDeliveryExpress_success() {
        // mock 数据
        DeliveryExpressDO dbExpress = insertExpress();
        // 准备参数
        DeliveryExpressSaveReqVO reqVO = randomPojo(DeliveryExpressSaveReqVO.class, o -> o.setId(dbExpress.getId()));
        reqVO.setStatus(randomCommonStatus());

        // 调用
        deliveryExpressService.updateDeliveryExpress(reqVO);
        // 断言
        assertPojoEquals(reqVO, deliveryExpressMapper.selectById(reqVO.getId()));
    }

    @Test
    public void testUpdateDeliveryExpress_sameCode() {
        // mock 数据
        DeliveryExpressDO dbExpress = insertExpress();
        // 准备参数：保持自身编码，修改其它字段
        DeliveryExpressSaveReqVO reqVO = randomPojo(DeliveryExpressSaveReqVO.class, o -> o.setId(dbExpress.getId())
                .setCode(dbExpress.getCode()));
        reqVO.setStatus(randomCommonStatus());

        // 调用
        deliveryExpressService.updateDeliveryExpress(reqVO);
        // 断言
        assertPojoEquals(reqVO, deliveryExpressMapper.selectById(reqVO.getId()));
    }

    @Test
    public void testUpdateDeliveryExpress_codeDuplicate() {
        // mock 数据
        DeliveryExpressDO dbExpress = insertExpress();
        DeliveryExpressDO otherExpress = insertExpress();
        // 准备参数：改成其它快递公司的编码
        DeliveryExpressSaveReqVO reqVO = randomPojo(DeliveryExpressSaveReqVO.class, o -> o.setId(dbExpress.getId())
                .setCode(otherExpress.getCode()));
        reqVO.setStatus(randomCommonStatus());

        // 调用，并断言异常
        assertServiceException(() -> deliveryExpressService.updateDeliveryExpress(reqVO), EXPRESS_CODE_DUPLICATE);
        // 断言：记录未被修改
        assertPojoEquals(dbExpress, deliveryExpressMapper.selectById(dbExpress.getId()));
    }

    @Test
    public void testUpdateDeliveryExpress_idNull() {
        // mock 数据
        DeliveryExpressDO dbExpress = insertExpress();
        // 准备参数
        DeliveryExpressSaveReqVO reqVO = randomPojo(DeliveryExpressSaveReqVO.class, o -> o.setId(null));
        reqVO.setStatus(randomCommonStatus());

        // 调用，并断言异常
        assertServiceException(() -> deliveryExpressService.updateDeliveryExpress(reqVO),
                new ErrorCode(BAD_REQUEST.getCode(), "编号不能为空"));
        // 断言：记录未被修改
        assertPojoEquals(dbExpress, deliveryExpressMapper.selectById(dbExpress.getId()));
    }

    @Test
    public void testUpdateDeliveryExpress_notExists() {
        // 准备参数
        DeliveryExpressSaveReqVO reqVO = randomPojo(DeliveryExpressSaveReqVO.class,
                o -> o.setId(randomLongId()));
        reqVO.setStatus(randomCommonStatus());

        // 调用，并断言异常
        assertServiceException(() -> deliveryExpressService.updateDeliveryExpress(reqVO), EXPRESS_NOT_EXISTS);
    }

    @Test
    public void testDeleteDeliveryExpress_success() {
        // mock 数据
        DeliveryExpressDO dbExpress = insertExpress();
        DeliveryExpressDO otherExpress = insertExpress();
        // 准备参数
        Long id = dbExpress.getId();

        // 调用
        deliveryExpressService.deleteDeliveryExpress(id);
        // 断言
        assertNull(deliveryExpressMapper.selectById(id));
        assertNotNull(deliveryExpressMapper.selectById(otherExpress.getId()));
    }

    @Test
    public void testDeleteDeliveryExpress_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> deliveryExpressService.deleteDeliveryExpress(id), EXPRESS_NOT_EXISTS);
    }

    @Test
    public void testValidateDeliveryExpress_success() {
        // mock 数据
        DeliveryExpressDO dbExpress = insertExpress(o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus()));

        // 调用
        DeliveryExpressDO express = deliveryExpressService.validateDeliveryExpress(dbExpress.getId());
        // 断言
        assertPojoEquals(dbExpress, express);
    }

    @Test
    public void testValidateDeliveryExpress_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> deliveryExpressService.validateDeliveryExpress(id), EXPRESS_NOT_EXISTS);
    }

    @Test
    public void testValidateDeliveryExpress_disabled() {
        // mock 数据
        DeliveryExpressDO dbExpress = insertExpress(o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> deliveryExpressService.validateDeliveryExpress(dbExpress.getId()),
                EXPRESS_STATUS_NOT_ENABLE);
    }

    private DeliveryExpressDO insertExpress() {
        return insertExpress(o -> {});
    }

    private DeliveryExpressDO insertExpress(Consumer<DeliveryExpressDO> consumer) {
        DeliveryExpressDO express = randomPojo(DeliveryExpressDO.class, o -> o.setId(null), consumer);
        deliveryExpressMapper.insert(express);
        return express;
    }

}
