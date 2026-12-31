package cn.iocoder.yudao.module.iot.service.device;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.iot.controller.admin.device.vo.modbus.IotDeviceModbusConfigSaveReqVO;
import cn.iocoder.yudao.module.iot.core.enums.IotProtocolTypeEnum;
import cn.iocoder.yudao.module.iot.core.enums.modbus.IotModbusFrameFormatEnum;
import cn.iocoder.yudao.module.iot.core.enums.modbus.IotModbusModeEnum;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceModbusConfigDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.product.IotProductDO;
import cn.iocoder.yudao.module.iot.dal.mysql.device.IotDeviceModbusConfigMapper;
import cn.iocoder.yudao.module.iot.service.product.IotProductService;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.mock.mockito.MockBean;

import javax.annotation.Resource;

import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link IotDeviceModbusConfigServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import(IotDeviceModbusConfigServiceImpl.class)
public class IotDeviceModbusConfigServiceImplTest extends BaseDbUnitTest {

    @Resource
    private IotDeviceModbusConfigServiceImpl modbusConfigService;

    @Resource
    private IotDeviceModbusConfigMapper modbusConfigMapper;

    @MockBean
    private IotDeviceService deviceService;
    @MockBean
    private IotProductService productService;

    @Test
    public void testSaveDeviceModbusConfig_client() {
        // 准备参数：Client 模式不要求工作模式、数据帧格式
        IotDeviceModbusConfigSaveReqVO reqVO = newClientSaveReqVO();
        // mock 方法
        mockDevice(reqVO.getDeviceId(), IotProtocolTypeEnum.MODBUS_TCP_CLIENT);

        // 调用
        modbusConfigService.saveDeviceModbusConfig(reqVO);
        // 断言
        IotDeviceModbusConfigDO config = modbusConfigMapper.selectByDeviceId(reqVO.getDeviceId());
        assertPojoEquals(reqVO, config, "mode", "frameFormat");
    }

    @Test
    public void testSaveDeviceModbusConfig_server() {
        // 准备参数：Server 模式不要求 IP、端口、连接超时和重试间隔
        IotDeviceModbusConfigSaveReqVO reqVO = newServerSaveReqVO();
        // mock 方法
        mockDevice(reqVO.getDeviceId(), IotProtocolTypeEnum.MODBUS_TCP_SERVER);

        // 调用
        modbusConfigService.saveDeviceModbusConfig(reqVO);
        // 断言
        IotDeviceModbusConfigDO config = modbusConfigMapper.selectByDeviceId(reqVO.getDeviceId());
        assertPojoEquals(reqVO, config, "ip", "port", "timeout", "retryInterval");
    }

    @Test
    public void testSaveDeviceModbusConfig_update() {
        // mock 数据：设备已有配置
        IotDeviceModbusConfigSaveReqVO reqVO = newServerSaveReqVO();
        mockDevice(reqVO.getDeviceId(), IotProtocolTypeEnum.MODBUS_TCP_SERVER);
        modbusConfigService.saveDeviceModbusConfig(reqVO);

        // 调用
        reqVO.setSlaveId(2);
        modbusConfigService.saveDeviceModbusConfig(reqVO);
        // 断言：更新原有配置，不重复插入
        assertEquals(1, modbusConfigMapper.selectCount());
        assertEquals(2, modbusConfigMapper.selectByDeviceId(reqVO.getDeviceId()).getSlaveId());
    }

    @Test
    public void testSaveDeviceModbusConfig_notModbus() {
        // 准备参数：非 Modbus 协议，不要求两种模式的必填参数
        IotDeviceModbusConfigSaveReqVO reqVO = new IotDeviceModbusConfigSaveReqVO().setDeviceId(randomLongId())
                .setSlaveId(1).setStatus(CommonStatusEnum.ENABLE.getStatus());
        // mock 方法
        mockDevice(reqVO.getDeviceId(), IotProtocolTypeEnum.MQTT);

        // 调用
        modbusConfigService.saveDeviceModbusConfig(reqVO);
        // 断言
        assertEquals(1, modbusConfigMapper.selectCount());
    }

    @Test
    public void testSaveDeviceModbusConfig_clientParamMissing() {
        // 逐个缺少 Client 模式的必填参数
        assertSaveParamInvalid(newClientSaveReqVO().setIp(null),
                IotProtocolTypeEnum.MODBUS_TCP_CLIENT, DEVICE_MODBUS_CONFIG_IP_REQUIRED);
        assertSaveParamInvalid(newClientSaveReqVO().setIp(""),
                IotProtocolTypeEnum.MODBUS_TCP_CLIENT, DEVICE_MODBUS_CONFIG_IP_REQUIRED);
        assertSaveParamInvalid(newClientSaveReqVO().setPort(null),
                IotProtocolTypeEnum.MODBUS_TCP_CLIENT, DEVICE_MODBUS_CONFIG_PORT_REQUIRED);
        assertSaveParamInvalid(newClientSaveReqVO().setTimeout(null),
                IotProtocolTypeEnum.MODBUS_TCP_CLIENT, DEVICE_MODBUS_CONFIG_TIMEOUT_REQUIRED);
        assertSaveParamInvalid(newClientSaveReqVO().setRetryInterval(null),
                IotProtocolTypeEnum.MODBUS_TCP_CLIENT, DEVICE_MODBUS_CONFIG_RETRY_INTERVAL_REQUIRED);
    }

    @Test
    public void testSaveDeviceModbusConfig_serverParamMissing() {
        // 逐个缺少 Server 模式的必填参数
        assertSaveParamInvalid(newServerSaveReqVO().setMode(null),
                IotProtocolTypeEnum.MODBUS_TCP_SERVER, DEVICE_MODBUS_CONFIG_MODE_REQUIRED);
        assertSaveParamInvalid(newServerSaveReqVO().setFrameFormat(null),
                IotProtocolTypeEnum.MODBUS_TCP_SERVER, DEVICE_MODBUS_CONFIG_FRAME_FORMAT_REQUIRED);
    }

    /**
     * 断言保存时返回统一的参数错误，并且没有写库
     */
    private void assertSaveParamInvalid(IotDeviceModbusConfigSaveReqVO reqVO, IotProtocolTypeEnum protocolType,
                                        ErrorCode errorCode) {
        // mock 方法
        mockDevice(reqVO.getDeviceId(), protocolType);

        // 调用，并断言异常
        assertServiceException(() -> modbusConfigService.saveDeviceModbusConfig(reqVO),
                errorCode);
        // 断言：没有插入
        assertEquals(0, modbusConfigMapper.selectCount());
    }

    private void mockDevice(Long deviceId, IotProtocolTypeEnum protocolType) {
        Long productId = randomLongId();
        when(deviceService.validateDeviceExists(eq(deviceId)))
                .thenReturn(IotDeviceDO.builder().id(deviceId).productId(productId).build());
        when(productService.getProduct(eq(productId)))
                .thenReturn(IotProductDO.builder().id(productId).protocolType(protocolType.getType()).build());
    }

    private static IotDeviceModbusConfigSaveReqVO newClientSaveReqVO() {
        return new IotDeviceModbusConfigSaveReqVO().setDeviceId(randomLongId()).setSlaveId(1)
                .setIp("192.168.1.100").setPort(1502).setTimeout(5000).setRetryInterval(2000)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    private static IotDeviceModbusConfigSaveReqVO newServerSaveReqVO() {
        return new IotDeviceModbusConfigSaveReqVO().setDeviceId(randomLongId()).setSlaveId(1)
                .setMode(IotModbusModeEnum.ACTIVE_REPORT.getMode())
                .setFrameFormat(IotModbusFrameFormatEnum.MODBUS_RTU.getFormat())
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

}
