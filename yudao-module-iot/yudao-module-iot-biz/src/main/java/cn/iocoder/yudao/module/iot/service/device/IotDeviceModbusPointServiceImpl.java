package cn.iocoder.yudao.module.iot.service.device;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.module.iot.controller.admin.device.vo.modbus.IotDeviceModbusPointPageReqVO;
import cn.iocoder.yudao.module.iot.controller.admin.device.vo.modbus.IotDeviceModbusPointSaveReqVO;
import cn.iocoder.yudao.module.iot.core.enums.modbus.IotModbusFunctionCodeEnum;
import cn.iocoder.yudao.module.iot.core.enums.modbus.IotModbusRawDataTypeEnum;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceModbusPointDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.thingmodel.IotThingModelDO;
import cn.iocoder.yudao.module.iot.dal.mysql.device.IotDeviceModbusPointMapper;
import cn.iocoder.yudao.module.iot.service.thingmodel.IotThingModelService;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.*;

/**
 * IoT 设备 Modbus 点位配置 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class IotDeviceModbusPointServiceImpl implements IotDeviceModbusPointService {

    @Resource
    private IotDeviceModbusPointMapper modbusPointMapper;

    @Resource
    private IotDeviceService deviceService;
    @Resource
    private IotThingModelService thingModelService;

    @Override
    public Long createDeviceModbusPoint(IotDeviceModbusPointSaveReqVO createReqVO) {
        // 1.1 校验设备存在
        deviceService.validateDeviceExists(createReqVO.getDeviceId());
        // 1.2 校验物模型属性存在
        IotThingModelDO thingModel = validateThingModelExists(createReqVO.getThingModelId());
        // 1.3 校验同一设备下点位唯一性（基于 identifier）
        validateDeviceModbusPointUnique(createReqVO.getDeviceId(), thingModel.getIdentifier(), null);
        // 1.4 校验位索引配置
        validateBitIndex(createReqVO);

        // 2. 插入
        IotDeviceModbusPointDO modbusPoint = BeanUtils.toBean(createReqVO, IotDeviceModbusPointDO.class,
                o -> o.setIdentifier(thingModel.getIdentifier()).setName(thingModel.getName()));
        modbusPointMapper.insert(modbusPoint);
        return modbusPoint.getId();
    }

    @Override
    public void updateDeviceModbusPoint(IotDeviceModbusPointSaveReqVO updateReqVO) {
        // 1.1 校验存在
        validateDeviceModbusPointExists(updateReqVO.getId());
        // 1.2 校验设备存在
        deviceService.validateDeviceExists(updateReqVO.getDeviceId());
        // 1.3 校验物模型属性存在
        IotThingModelDO thingModel = validateThingModelExists(updateReqVO.getThingModelId());
        // 1.4 校验同一设备下点位唯一性
        validateDeviceModbusPointUnique(updateReqVO.getDeviceId(), thingModel.getIdentifier(), updateReqVO.getId());
        // 1.5 校验位索引配置
        validateBitIndex(updateReqVO);

        // 2. 更新
        IotDeviceModbusPointDO updateObj = BeanUtils.toBean(updateReqVO, IotDeviceModbusPointDO.class,
                o -> o.setIdentifier(thingModel.getIdentifier()).setName(thingModel.getName()));
        modbusPointMapper.updateForSave(updateObj); // bitIndex 为空时也写入，才能清空位索引
    }

    @Override
    public void updateDeviceModbusPointListByThingModelId(Long thingModelId, String identifier, String name) {
        IotDeviceModbusPointDO updateObj = new IotDeviceModbusPointDO()
                .setIdentifier(identifier).setName(name);
        modbusPointMapper.updateListByThingModelId(thingModelId, updateObj);
    }

    /**
     * 校验物模型存在
     *
     * @param id 物模型编号
     * @return 物模型
     */
    @VisibleForTesting
    IotThingModelDO validateThingModelExists(Long id) {
        IotThingModelDO thingModel = thingModelService.getThingModel(id);
        if (thingModel == null) {
            throw exception(THING_MODEL_NOT_EXISTS);
        }
        return thingModel;
    }

    @Override
    public void deleteDeviceModbusPoint(Long id) {
        // 校验存在
        validateDeviceModbusPointExists(id);
        // 删除
        modbusPointMapper.deleteById(id);
    }

    /**
     * 校验点位存在
     *
     * @param id 点位编号
     */
    @VisibleForTesting
    void validateDeviceModbusPointExists(Long id) {
        IotDeviceModbusPointDO point = modbusPointMapper.selectById(id);
        if (point == null) {
            throw exception(DEVICE_MODBUS_POINT_NOT_EXISTS);
        }
    }

    /**
     * 校验同一设备下点位唯一：按物模型的标识符判断，更新时排除自身
     *
     * @param deviceId   设备编号
     * @param identifier 物模型标识符
     * @param excludeId  排除的点位编号，新增时为空
     */
    @VisibleForTesting
    void validateDeviceModbusPointUnique(Long deviceId, String identifier, Long excludeId) {
        IotDeviceModbusPointDO point = modbusPointMapper.selectByDeviceIdAndIdentifier(deviceId, identifier);
        if (point != null && ObjUtil.notEqual(point.getId(), excludeId)) {
            throw exception(DEVICE_MODBUS_POINT_EXISTS);
        }
    }

    /**
     * 校验位索引：只用于从 FC03/FC04 的单个寄存器里取一位，作为 BOOLEAN 点位（与网关、前端的位点位规则一致）
     */
    @VisibleForTesting
    void validateBitIndex(IotDeviceModbusPointSaveReqVO reqVO) {
        if (reqVO.getBitIndex() == null) {
            return;
        }
        if (ObjectUtils.notEqualsAny(reqVO.getFunctionCode(), IotModbusFunctionCodeEnum.READ_HOLDING_REGISTERS.getCode(),
                IotModbusFunctionCodeEnum.READ_INPUT_REGISTERS.getCode())
                || ObjUtil.notEqual(reqVO.getRawDataType(), IotModbusRawDataTypeEnum.BOOLEAN.getType())
                || ObjUtil.notEqual(reqVO.getRegisterCount(), 1)) {
            throw exception(DEVICE_MODBUS_POINT_BIT_INDEX_INVALID);
        }
    }

    @Override
    public IotDeviceModbusPointDO getDeviceModbusPoint(Long id) {
        return modbusPointMapper.selectById(id);
    }

    @Override
    public PageResult<IotDeviceModbusPointDO> getDeviceModbusPointPage(IotDeviceModbusPointPageReqVO pageReqVO) {
        return modbusPointMapper.selectPage(pageReqVO);
    }

    @Override
    public Map<Long, List<IotDeviceModbusPointDO>> getEnabledDeviceModbusPointMapByDeviceIds(Collection<Long> deviceIds) {
        if (CollUtil.isEmpty(deviceIds)) {
            return Collections.emptyMap();
        }
        List<IotDeviceModbusPointDO> pointList = modbusPointMapper.selectListByDeviceIdsAndStatus(
                deviceIds, CommonStatusEnum.ENABLE.getStatus());
        return convertMultiMap(pointList, IotDeviceModbusPointDO::getDeviceId);
    }

}
