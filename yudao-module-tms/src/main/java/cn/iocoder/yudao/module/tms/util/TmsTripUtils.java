package cn.iocoder.yudao.module.tms.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.ip.core.Area;
import cn.iocoder.yudao.framework.ip.core.enums.AreaTypeEnum;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStopStatusEnum;
import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;

/**
 * TMS 派车单工具类
 *
 * @author 芋道源码
 */
@UtilityClass
public class TmsTripUtils {

    /**
     * 构建路线摘要，按站点顺序拼接城市，相邻城市去重
     *
     * @param stops 经停站列表
     * @return 路线摘要，例如 上海市→苏州市
     */
    public static String buildRouteSummary(List<TmsTripStopDO> stops) {
        List<String> cities = new ArrayList<>();
        for (TmsTripStopDO stop : stops) {
            String city = getCityName(stop.getAreaId());
            if (city != null && ObjUtil.notEqual(CollUtil.getLast(cities), city)) {
                cities.add(city);
            }
        }
        return String.join("→", cities);
    }

    /**
     * 获得地区所在城市的名称
     *
     * @param areaId 地区编号
     * @return 城市名称；没有城市时返回自身名称，地区不存在时返回 null
     */
    public static String getCityName(Integer areaId) {
        Area area = areaId != null ? AreaUtils.getArea(areaId) : null;
        if (area == null) {
            return null;
        }
        Integer cityId = AreaUtils.getParentIdByType(areaId, AreaTypeEnum.CITY);
        Area city = cityId != null ? AreaUtils.getArea(cityId) : null;
        return city != null ? city.getName() : area.getName();
    }

    /**
     * 判断经停站是否已完成
     *
     * @param stop 经停站
     * @return 是否已完成
     */
    public static boolean isStopFinished(TmsTripStopDO stop) {
        return TmsTripStopStatusEnum.FINISHED.getStatus().equals(stop.getStatus());
    }

    /**
     * 获得经停站装卸的配载
     *
     * @param stopId 经停站编号
     * @param tripOrders 派车单的配载列表
     * @return 配载列表
     */
    public static List<TmsTripOrderDO> getStopTripOrders(Long stopId, List<TmsTripOrderDO> tripOrders) {
        return filterList(tripOrders, tripOrder -> stopId.equals(tripOrder.getLoadStopId())
                || stopId.equals(tripOrder.getUnloadStopId()));
    }

}
