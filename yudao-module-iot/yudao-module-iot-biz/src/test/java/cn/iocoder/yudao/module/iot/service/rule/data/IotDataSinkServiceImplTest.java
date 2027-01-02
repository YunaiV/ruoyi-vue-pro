package cn.iocoder.yudao.module.iot.service.rule.data;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.iot.controller.admin.rule.vo.data.sink.IotDataSinkSaveReqVO;
import cn.iocoder.yudao.module.iot.core.enums.IotProtocolTypeEnum;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.product.IotProductDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.IotDataSinkDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotAbstractDataSinkConfig;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotDataSinkDeviceConfig;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotDataSinkHttpConfig;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotDataSinkTopicConfig;
import cn.iocoder.yudao.module.iot.dal.mysql.rule.IotDataSinkMapper;
import cn.iocoder.yudao.module.iot.enums.product.IotProductDeviceTypeEnum;
import cn.iocoder.yudao.module.iot.enums.rule.IotDataSinkTypeEnum;
import cn.iocoder.yudao.module.iot.service.device.IotDeviceService;
import cn.iocoder.yudao.module.iot.service.product.IotProductService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link IotDataSinkServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import(IotDataSinkServiceImpl.class)
public class IotDataSinkServiceImplTest extends BaseDbUnitTest {

    /**
     * 产品编号
     */
    private static final Long PRODUCT_ID = 100L;
    /**
     * 设备编号
     */
    private static final Long DEVICE_ID = 200L;

    @Resource
    private IotDataSinkServiceImpl dataSinkService;

    @Resource
    private IotDataSinkMapper dataSinkMapper;

    @MockitoBean
    private IotDataRuleService dataRuleService;
    @MockitoBean
    private IotProductService productService;
    @MockitoBean
    private IotDeviceService deviceService;

    @Test
    public void testCreateDataSink_device() {
        // 准备参数
        IotDataSinkSaveReqVO reqVO = buildReqVO(IotDataSinkTypeEnum.DEVICE, buildDeviceConfig());
        // mock 方法
        mockProduct("pk", IotProtocolTypeEnum.MQTT.getType(), IotProductDeviceTypeEnum.DIRECT.getType());
        mockDevice(PRODUCT_ID);

        // 调用
        Long id = dataSinkService.createDataSink(reqVO);
        // 断言：配置按类型保存和读取
        IotDataSinkDO dataSink = dataSinkMapper.selectById(id);
        assertEquals(IotDataSinkTypeEnum.DEVICE.getType(), dataSink.getType());
        IotDataSinkDeviceConfig config = assertInstanceOf(IotDataSinkDeviceConfig.class, dataSink.getConfig());
        assertEquals(PRODUCT_ID, config.getProductId());
        assertEquals(DEVICE_ID, config.getDeviceId());
    }

    @Test
    public void testCreateDataSink_topic() {
        // 准备参数
        IotDataSinkSaveReqVO reqVO = buildReqVO(IotDataSinkTypeEnum.TOPIC, buildTopicConfig());
        // mock 方法
        mockProduct("pk", IotProtocolTypeEnum.HTTP.getType(), IotProductDeviceTypeEnum.DIRECT.getType());

        // 调用
        Long id = dataSinkService.createDataSink(reqVO);
        // 断言：配置按类型保存和读取
        IotDataSinkDO dataSink = dataSinkMapper.selectById(id);
        assertEquals(IotDataSinkTypeEnum.TOPIC.getType(), dataSink.getType());
        IotDataSinkTopicConfig config = assertInstanceOf(IotDataSinkTopicConfig.class, dataSink.getConfig());
        assertEquals(PRODUCT_ID, config.getProductId());
        assertEquals("alarm/high", config.getTopicSuffix());
    }

    @Test
    public void testUpdateDataSink_configInvalid() {
        // mock 数据
        IotDataSinkDO dataSink = IotDataSinkDO.builder().name("数据目的").status(CommonStatusEnum.ENABLE.getStatus())
                .type(IotDataSinkTypeEnum.HTTP.getType()).build();
        dataSinkMapper.insert(dataSink);
        // 准备参数
        IotDataSinkSaveReqVO reqVO = buildReqVO(IotDataSinkTypeEnum.DEVICE, buildDeviceConfig());
        reqVO.setId(dataSink.getId());
        // mock 方法：接入协议不支持
        mockProduct("pk", IotProtocolTypeEnum.HTTP.getType(), IotProductDeviceTypeEnum.DIRECT.getType());

        // 调用，并断言异常
        assertServiceException(() -> dataSinkService.updateDataSink(reqVO),
                DATA_SINK_DEVICE_PROTOCOL_NOT_SUPPORTED, IotProtocolTypeEnum.HTTP.getType());
        // 断言：不更新
        assertEquals(IotDataSinkTypeEnum.HTTP.getType(), dataSinkMapper.selectById(dataSink.getId()).getType());
    }

    @Test
    public void testValidateDataSinkConfig_otherType() {
        // 调用
        dataSinkService.validateDataSinkConfig(new IotDataSinkHttpConfig());
        // 断言：其它类型不校验产品、设备
        verifyNoInteractions(productService, deviceService);
    }

    @Test
    public void testValidateDataSinkConfig_deviceProtocol() {
        // mock 方法
        mockDevice(PRODUCT_ID);
        for (IotProtocolTypeEnum protocolType : Arrays.asList(IotProtocolTypeEnum.MQTT, IotProtocolTypeEnum.EMQX,
                IotProtocolTypeEnum.TCP, IotProtocolTypeEnum.WEBSOCKET, IotProtocolTypeEnum.UDP, IotProtocolTypeEnum.COAP)) {
            mockProduct("pk", protocolType.getType(), IotProductDeviceTypeEnum.GATEWAY.getType());
            // 调用，并断言：支持主动下发的协议
            assertDoesNotThrow(() -> dataSinkService.validateDataSinkConfig(buildDeviceConfig()), protocolType.getType());
        }
        for (IotProtocolTypeEnum protocolType : Arrays.asList(IotProtocolTypeEnum.HTTP,
                IotProtocolTypeEnum.MODBUS_TCP_CLIENT, IotProtocolTypeEnum.MODBUS_TCP_SERVER, IotProtocolTypeEnum.OPC_UA_CLIENT)) {
            mockProduct("pk", protocolType.getType(), IotProductDeviceTypeEnum.DIRECT.getType());
            // 调用，并断言异常：不支持的协议
            assertServiceException(() -> dataSinkService.validateDataSinkConfig(buildDeviceConfig()),
                    DATA_SINK_DEVICE_PROTOCOL_NOT_SUPPORTED, protocolType.getType());
        }
    }

    @Test
    public void testValidateDataSinkConfig_deviceGatewaySub() {
        // mock 方法
        mockProduct("pk", IotProtocolTypeEnum.MQTT.getType(), IotProductDeviceTypeEnum.GATEWAY_SUB.getType());

        // 调用，并断言异常
        assertServiceException(() -> dataSinkService.validateDataSinkConfig(buildDeviceConfig()),
                DATA_SINK_DEVICE_GATEWAY_SUB_NOT_SUPPORTED);
    }

    @Test
    public void testValidateDataSinkConfig_deviceProductNotMatch() {
        // mock 方法：设备属于其它产品
        mockProduct("pk", IotProtocolTypeEnum.MQTT.getType(), IotProductDeviceTypeEnum.DIRECT.getType());
        mockDevice(PRODUCT_ID + 1);

        // 调用，并断言异常
        assertServiceException(() -> dataSinkService.validateDataSinkConfig(buildDeviceConfig()),
                DATA_SINK_DEVICE_PRODUCT_NOT_MATCH);
    }

    @Test
    public void testValidateDataSinkConfig_productNotExists() {
        // mock 方法：产品不存在，或属于其它租户
        when(productService.validateProductExists(PRODUCT_ID)).thenThrow(exception(PRODUCT_NOT_EXISTS));

        // 调用，并断言异常
        assertServiceException(() -> dataSinkService.validateDataSinkConfig(buildDeviceConfig()), PRODUCT_NOT_EXISTS);
        assertServiceException(() -> dataSinkService.validateDataSinkConfig(buildTopicConfig()), PRODUCT_NOT_EXISTS);
    }

    @Test
    public void testValidateDataSinkList_duplicateIds() {
        // mock 数据
        IotDataSinkDO dataSink = IotDataSinkDO.builder().name("数据目的").status(CommonStatusEnum.ENABLE.getStatus())
                .type(IotDataSinkTypeEnum.HTTP.getType()).build();
        dataSinkMapper.insert(dataSink);
        // 准备参数
        List<Long> ids = Arrays.asList(dataSink.getId(), dataSink.getId());

        // 调用，并断言
        assertDoesNotThrow(() -> dataSinkService.validateDataSinkList(ids));
    }

    @Test
    public void testValidateDataSinkList_notExists() {
        // mock 数据
        IotDataSinkDO dataSink = IotDataSinkDO.builder().name("数据目的").status(CommonStatusEnum.ENABLE.getStatus())
                .type(IotDataSinkTypeEnum.HTTP.getType()).build();
        dataSinkMapper.insert(dataSink);
        // 准备参数
        List<Long> ids = Arrays.asList(dataSink.getId(), dataSink.getId() + 1);

        // 调用，并断言异常
        assertServiceException(() -> dataSinkService.validateDataSinkList(ids), DATA_SINK_NOT_EXISTS);
    }

    @Test
    public void testValidateDataSinkList_disabled() {
        // mock 数据：一个启用，一个停用
        IotDataSinkDO enableSink = IotDataSinkDO.builder().name("启用目的").status(CommonStatusEnum.ENABLE.getStatus())
                .type(IotDataSinkTypeEnum.HTTP.getType()).build();
        dataSinkMapper.insert(enableSink);
        IotDataSinkDO disableSink = IotDataSinkDO.builder().name("停用目的").status(CommonStatusEnum.DISABLE.getStatus())
                .type(IotDataSinkTypeEnum.HTTP.getType()).build();
        dataSinkMapper.insert(disableSink);
        // 准备参数
        List<Long> ids = Arrays.asList(enableSink.getId(), disableSink.getId());

        // 调用，并断言异常
        assertServiceException(() -> dataSinkService.validateDataSinkList(ids), DATA_SINK_IS_DISABLE, "停用目的");
    }

    private void mockProduct(String productKey, String protocolType, Integer deviceType) {
        IotProductDO product = IotProductDO.builder().id(PRODUCT_ID).productKey(productKey)
                .protocolType(protocolType).deviceType(deviceType).build();
        when(productService.validateProductExists(PRODUCT_ID)).thenReturn(product);
    }

    private void mockDevice(Long productId) {
        when(deviceService.validateDeviceExists(DEVICE_ID))
                .thenReturn(IotDeviceDO.builder().id(DEVICE_ID).productId(productId).build());
    }

    private static IotDataSinkSaveReqVO buildReqVO(IotDataSinkTypeEnum type, IotAbstractDataSinkConfig config) {
        IotDataSinkSaveReqVO reqVO = new IotDataSinkSaveReqVO();
        reqVO.setName("数据目的");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setType(type.getType());
        reqVO.setConfig(config);
        return reqVO;
    }

    private static IotDataSinkDeviceConfig buildDeviceConfig() {
        IotDataSinkDeviceConfig config = new IotDataSinkDeviceConfig();
        config.setType(String.valueOf(IotDataSinkTypeEnum.DEVICE.getType()));
        config.setProductId(PRODUCT_ID);
        config.setDeviceId(DEVICE_ID);
        return config;
    }

    private static IotDataSinkTopicConfig buildTopicConfig() {
        IotDataSinkTopicConfig config = new IotDataSinkTopicConfig();
        config.setType(String.valueOf(IotDataSinkTypeEnum.TOPIC.getType()));
        config.setProductId(PRODUCT_ID);
        config.setTopicSuffix("alarm/high");
        return config;
    }

}
