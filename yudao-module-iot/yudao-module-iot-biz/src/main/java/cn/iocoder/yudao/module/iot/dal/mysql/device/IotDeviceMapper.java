package cn.iocoder.yudao.module.iot.dal.mysql.device;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.string.StrUtils;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.module.iot.controller.admin.device.vo.device.IotDevicePageReqVO;
import cn.iocoder.yudao.module.iot.core.enums.device.IotDeviceStateEnum;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceDO;
import cn.iocoder.yudao.module.iot.enums.product.IotProductDeviceTypeEnum;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Nullable;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * IoT 设备 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface IotDeviceMapper extends BaseMapperX<IotDeviceDO> {

    default PageResult<IotDeviceDO> selectPage(IotDevicePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<IotDeviceDO>()
                .likeIfPresent(IotDeviceDO::getDeviceName, reqVO.getDeviceName())
                .eqIfPresent(IotDeviceDO::getProductId, reqVO.getProductId())
                .eqIfPresent(IotDeviceDO::getDeviceType, reqVO.getDeviceType())
                .likeIfPresent(IotDeviceDO::getNickname, reqVO.getNickname())
                .eqIfPresent(IotDeviceDO::getState, reqVO.getStatus())
                .eqIfPresent(IotDeviceDO::getGatewayId, reqVO.getGatewayId())
                .apply(ObjectUtil.isNotNull(reqVO.getGroupId()), MyBatisUtils.findInSet("group_ids"), reqVO.getGroupId())
                .orderByDesc(IotDeviceDO::getId));
    }

    default IotDeviceDO selectByDeviceName(String deviceName) {
        return selectOne(IotDeviceDO::getDeviceName, deviceName);
    }

    default IotDeviceDO selectByProductKeyAndDeviceName(String productKey, String deviceName) {
        return selectOne(IotDeviceDO::getProductKey, productKey,
                IotDeviceDO::getDeviceName, deviceName);
    }

    default long selectCountByGatewayId(Long gatewayId) {
        return selectCount(IotDeviceDO::getGatewayId, gatewayId);
    }

    default Long selectCountByProductId(Long productId) {
        return selectCount(IotDeviceDO::getProductId, productId);
    }

    default List<IotDeviceDO> selectListByCondition(@Nullable Integer deviceType,
                                                    @Nullable Long productId) {
        return selectList(new LambdaQueryWrapperX<IotDeviceDO>()
                .eqIfPresent(IotDeviceDO::getDeviceType, deviceType)
                .eqIfPresent(IotDeviceDO::getProductId, productId));
    }

    default List<IotDeviceDO> selectListByState(Integer state) {
        return selectList(IotDeviceDO::getState, state);
    }

    default List<IotDeviceDO> selectListByProductId(Long productId) {
        return selectList(IotDeviceDO::getProductId, productId);
    }

    default Long selectCountByGroupId(Long groupId) {
        return selectCount(new LambdaQueryWrapperX<IotDeviceDO>()
                .apply(MyBatisUtils.findInSet("group_ids"), groupId));
    }

    default Long selectCountByCreateTime(@Nullable LocalDateTime createTime) {
        return selectCount(new LambdaQueryWrapperX<IotDeviceDO>()
                .geIfPresent(IotDeviceDO::getCreateTime, createTime));
    }

    default List<IotDeviceDO> selectListByProductKeyAndDeviceNames(String productKey, Collection<String> deviceNames) {
        return selectList(new LambdaQueryWrapperX<IotDeviceDO>()
                .eq(IotDeviceDO::getProductKey, productKey)
                .in(IotDeviceDO::getDeviceName, deviceNames));
    }

    default IotDeviceDO selectBySerialNumber(String serialNumber) {
        return selectOne(IotDeviceDO::getSerialNumber, serialNumber);
    }

    /**
     * 查询各个产品下的设备数量
     *
     * @return 产品编号 -> 设备数量的映射
     */
    default Map<Long, Integer> selectDeviceCountMapByProductId() {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<IotDeviceDO>()
                .select("product_id AS productId", "COUNT(1) AS deviceCount")
                .groupBy("product_id"));
        return convertMap(result,
                map -> Long.valueOf(map.get("productId").toString()),
                map -> Integer.valueOf(map.get("deviceCount").toString()));
    }

    /**
     * 查询指定分组下的设备数量
     *
     * group_ids 以逗号拼接存储，先按它聚合，再拆分累加到各分组；设备属于多个分组时，每个分组各计一次
     *
     * @param groupIds 分组编号集合，不能为空
     * @return 分组编号 -> 设备数量的映射，不包含没有设备的分组
     */
    default Map<Long, Long> selectDeviceCountMapByGroupIds(Collection<Long> groupIds) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<IotDeviceDO>()
                .select("group_ids AS groupIds", "COUNT(1) AS deviceCount")
                .apply("(" + MyBatisUtils.findInSet("group_ids", groupIds) + ")", groupIds.toArray())
                .groupBy("group_ids"));
        Map<Long, Long> deviceCountMap = new HashMap<>();
        for (Map<String, Object> map : result) {
            Long deviceCount = Long.valueOf(map.get("deviceCount").toString());
            for (Long groupId : StrUtils.splitToLongSet(map.get("groupIds").toString())) {
                // 设备所属的其它分组不在查询范围内，数量不完整，需要排除
                if (groupIds.contains(groupId)) {
                    deviceCountMap.merge(groupId, deviceCount, Long::sum);
                }
            }
        }
        return deviceCountMap;
    }

    /**
     * 查询各个状态下的设备数量
     *
     * @return 设备状态 -> 设备数量的映射
     */
    default Map<Integer, Long> selectDeviceCountGroupByState() {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<IotDeviceDO>()
                .select("state", "COUNT(1) AS deviceCount")
                .groupBy("state"));
        return convertMap(result,
                map -> Integer.valueOf(map.get("state").toString()),
                map -> Long.valueOf(map.get("deviceCount").toString()));
    }

    /**
     * 查询有位置信息的设备列表
     *
     * @return 设备列表
     */
    default List<IotDeviceDO> selectListByHasLocation() {
        return selectList(new LambdaQueryWrapperX<IotDeviceDO>()
                .isNotNull(IotDeviceDO::getLatitude)
                .isNotNull(IotDeviceDO::getLongitude));
    }

    // ========== 设备状态相关 ==========
    // 说明：都是单条条件 UPDATE，依靠语句的原子性判断“是否生效”，不加锁；传入空实体，是为了让 update_time 自动填充

    /**
     * 更新设备为在线：设备不在线，且事件时间不早于最后离线时间时生效。首次上线时，同一条语句写入激活时间
     *
     * @param id   设备编号
     * @param time 事件时间
     * @return 是否生效（1 生效，0 未生效）
     */
    default int updateStateOnline(Long id, LocalDateTime time) {
        return update(new IotDeviceDO(), new LambdaUpdateWrapper<IotDeviceDO>()
                .set(IotDeviceDO::getState, IotDeviceStateEnum.ONLINE.getState())
                .set(IotDeviceDO::getOnlineTime, time)
                .setSql("active_time = COALESCE(active_time, {0})", time)
                .eq(IotDeviceDO::getId, id)
                .and(w -> w.isNull(IotDeviceDO::getState).or().ne(IotDeviceDO::getState, IotDeviceStateEnum.ONLINE.getState()))
                .and(w -> w.isNull(IotDeviceDO::getOfflineTime).or().le(IotDeviceDO::getOfflineTime, time)));
    }

    /**
     * 刷新在线设备的最后上线时间：只推进到更晚的事件时间，不改变状态
     *
     * @param id   设备编号
     * @param time 事件时间
     * @return 是否生效（1 生效，0 未生效）
     */
    default int updateOnlineTime(Long id, LocalDateTime time) {
        return update(new IotDeviceDO(), new LambdaUpdateWrapper<IotDeviceDO>()
                .set(IotDeviceDO::getOnlineTime, time)
                .eq(IotDeviceDO::getId, id)
                .eq(IotDeviceDO::getState, IotDeviceStateEnum.ONLINE.getState())
                .and(w -> w.isNull(IotDeviceDO::getOnlineTime).or().lt(IotDeviceDO::getOnlineTime, time)));
    }

    /**
     * 更新设备为离线：设备在线，且事件时间不早于最后上线时间时生效
     *
     * @param id   设备编号
     * @param time 事件时间
     * @return 是否生效（1 生效，0 未生效）
     */
    default int updateStateOffline(Long id, LocalDateTime time) {
        return update(new IotDeviceDO(), new LambdaUpdateWrapper<IotDeviceDO>()
                .set(IotDeviceDO::getState, IotDeviceStateEnum.OFFLINE.getState())
                .set(IotDeviceDO::getOfflineTime, time)
                .eq(IotDeviceDO::getId, id)
                .eq(IotDeviceDO::getState, IotDeviceStateEnum.ONLINE.getState())
                .and(w -> w.isNull(IotDeviceDO::getOnlineTime).or().le(IotDeviceDO::getOnlineTime, time)));
    }

    /**
     * 推进不在线设备的最后离线时间（离线水位）：只推进到更晚的事件时间，不改变状态
     *
     * 作用：挡住回滚重投造成的误判在线。例如：上线 t1 回滚 → 离线 t2 → 上线 t1 重投，因 t1 早于 t2 被拒绝
     *
     * @param id   设备编号
     * @param time 事件时间
     * @return 是否生效（1 生效，0 未生效）
     */
    default int updateOfflineTime(Long id, LocalDateTime time) {
        return update(new IotDeviceDO(), new LambdaUpdateWrapper<IotDeviceDO>()
                .set(IotDeviceDO::getOfflineTime, time)
                .eq(IotDeviceDO::getId, id)
                .and(w -> w.isNull(IotDeviceDO::getState).or().ne(IotDeviceDO::getState, IotDeviceStateEnum.ONLINE.getState()))
                .and(w -> w.isNull(IotDeviceDO::getOfflineTime).or().lt(IotDeviceDO::getOfflineTime, time)));
    }

    // ========== 网关-子设备绑定相关 ==========

    /**
     * 根据网关编号查询子设备列表
     *
     * @param gatewayId 网关设备编号
     * @return 子设备列表
     */
    default List<IotDeviceDO> selectListByGatewayId(Long gatewayId) {
        return selectList(IotDeviceDO::getGatewayId, gatewayId);
    }

    /**
     * 分页查询未绑定网关的子设备
     *
     * @param reqVO 分页查询参数
     * @return 子设备分页
     */
    default PageResult<IotDeviceDO> selectUnboundSubDevicePage(IotDevicePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<IotDeviceDO>()
                .likeIfPresent(IotDeviceDO::getDeviceName, reqVO.getDeviceName())
                .likeIfPresent(IotDeviceDO::getNickname, reqVO.getNickname())
                .eqIfPresent(IotDeviceDO::getProductId, reqVO.getProductId())
                // 仅查询子设备 + 未绑定网关
                .eq(IotDeviceDO::getDeviceType, IotProductDeviceTypeEnum.GATEWAY_SUB.getType())
                .isNull(IotDeviceDO::getGatewayId)
                .orderByDesc(IotDeviceDO::getId));
    }

    /**
     * 批量更新设备的网关编号
     *
     * @param ids       设备编号列表
     * @param gatewayId 网关设备编号（可以为 null，表示解绑）
     */
    default void updateGatewayIdByIds(Collection<Long> ids, Long gatewayId) {
        update(null, new LambdaUpdateWrapper<IotDeviceDO>()
                .set(IotDeviceDO::getGatewayId, gatewayId)
                .in(IotDeviceDO::getId, ids));
    }

}
