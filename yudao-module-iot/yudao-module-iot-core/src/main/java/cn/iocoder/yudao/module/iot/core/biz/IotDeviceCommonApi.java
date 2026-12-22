package cn.iocoder.yudao.module.iot.core.biz;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotDeviceAuthReqDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotDeviceGetReqDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotDeviceRespDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotGatewayServerAliveReqDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotModbusDeviceConfigListReqDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotModbusDeviceConfigRespDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotOpcUaDeviceConfigListReqDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotOpcUaDeviceConfigRespDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotOpcUaServerConfigRespDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotProductGetReqDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotProductRespDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotSubDeviceRegisterFullReqDTO;
import cn.iocoder.yudao.module.iot.core.topic.auth.IotDeviceRegisterReqDTO;
import cn.iocoder.yudao.module.iot.core.topic.auth.IotDeviceRegisterRespDTO;
import cn.iocoder.yudao.module.iot.core.topic.auth.IotSubDeviceRegisterRespDTO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * IoT 设备通用 API
 *
 * @author haohao
 */
public interface IotDeviceCommonApi {

    /**
     * 设备认证
     *
     * @param authReqDTO 认证请求
     * @return 认证结果
     */
    CommonResult<Boolean> authDevice(IotDeviceAuthReqDTO authReqDTO);

    /**
     * 查询设备信息
     *
     * @param infoReqDTO 设备信息请求
     * @return 设备信息
     */
    CommonResult<IotDeviceRespDTO> getDevice(IotDeviceGetReqDTO infoReqDTO);

    /**
     * 查询产品信息：不区分租户，由调用方校验产品所属的租户
     *
     * @param getReqDTO 产品信息请求
     * @return 产品信息
     */
    CommonResult<IotProductRespDTO> getProduct(IotProductGetReqDTO getReqDTO);

    /**
     * 直连/网关设备动态注册（一型一密）
     *
     * @param reqDTO 动态注册请求
     * @return 注册结果（包含 DeviceSecret）
     */
    CommonResult<IotDeviceRegisterRespDTO> registerDevice(IotDeviceRegisterReqDTO reqDTO);

    /**
     * 网关子设备动态注册（网关代理转发）
     *
     * @param reqDTO 子设备注册请求（包含网关标识和子设备列表）
     * @return 注册结果列表
     */
    CommonResult<List<IotSubDeviceRegisterRespDTO>> registerSubDevices(IotSubDeviceRegisterFullReqDTO reqDTO);

    /**
     * 查询 Modbus 设备配置列表
     *
     * @param listReqDTO 查询参数
     * @return Modbus 设备配置列表
     */
    CommonResult<List<IotModbusDeviceConfigRespDTO>> getModbusDeviceConfigList(IotModbusDeviceConfigListReqDTO listReqDTO);

    /**
     * 查询 OPC UA 设备配置列表（口令不入库，网关按凭据别名读取本地配置）
     *
     * @param listReqDTO 查询参数
     * @return OPC UA 设备配置列表
     */
    CommonResult<List<IotOpcUaDeviceConfigRespDTO>> getOpcUaDeviceConfigList(IotOpcUaDeviceConfigListReqDTO listReqDTO);

    /**
     * 查询 OPC UA Server 配置列表（启用的配置及其启用的节点；口令不入库，网关按凭据别名读取本地配置）
     *
     * @return OPC UA Server 配置列表
     */
    CommonResult<List<IotOpcUaServerConfigRespDTO>> getOpcUaServerConfigList();

    /**
     * 续期网关协议实例的存活标记
     *
     * @param reqDTO 各协议实例的启动时间
     * @return 是否全部续期成功；部分失败时为 false
     */
    CommonResult<Boolean> keepAliveGatewayServers(@Valid IotGatewayServerAliveReqDTO reqDTO);

}
