package cn.iocoder.yudao.module.tms.service.order.agreement;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.framework.common.util.number.MoneyUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.framework.ip.core.Area;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceAgreementPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceAgreementSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.agreement.TmsPriceAgreementDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.agreement.TmsPriceAgreementItemDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.dal.mysql.order.agreement.TmsPriceAgreementItemMapper;
import cn.iocoder.yudao.module.tms.dal.mysql.order.agreement.TmsPriceAgreementMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStopTypeEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsPriceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerService;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.sumBigDecimal;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;

/**
 * TMS 价格协议 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsPriceAgreementServiceImpl implements TmsPriceAgreementService {

    @Resource
    private TmsPriceAgreementMapper priceAgreementMapper;
    @Resource
    private TmsPriceAgreementItemMapper priceAgreementItemMapper;

    @Resource
    private TmsNoRedisDAO noRedisDAO;

    @Resource
    private TmsCustomerService customerService;
    @Resource
    private TmsCarrierService carrierService;
    @Resource
    private TmsVehicleService vehicleService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsOrderService orderService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsTripService tripService;
    @Resource
    @Lazy // 回单核收时需要校准协议运费
    private TmsReceiptService receiptService;

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long createPriceAgreement(TmsPriceAgreementSaveReqVO createReqVO) {
        // 1.1 校验往来对象
        validatePartner(createReqVO.getDirection(), createReqVO.getPartnerId());
        // 1.2 校验协议明细
        List<TmsPriceAgreementItemDO> items = validatePriceAgreementItems(createReqVO.getItems());
        // 1.3 生成协议编号，并校验唯一
        String no = noRedisDAO.generate(TmsNoRedisDAO.PRICE_AGREEMENT_NO_PREFIX);
        validatePriceAgreementNoUnique(null, no);

        // 2.1 插入协议
        TmsPriceAgreementDO agreement = BeanUtils.toBean(createReqVO, TmsPriceAgreementDO.class)
                .setNo(no).setStatus(CommonStatusEnum.DISABLE.getStatus());
        priceAgreementMapper.insert(agreement);
        // 2.2 插入协议明细
        items.forEach(item -> item.setAgreementId(agreement.getId()));
        priceAgreementItemMapper.insertBatch(items);

        // 3. 按需启用
        if (Boolean.TRUE.equals(createReqVO.getEnable())) {
            enablePriceAgreement(agreement.getId());
        }
        return agreement.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void updatePriceAgreement(TmsPriceAgreementSaveReqVO updateReqVO) {
        // 1.1 校验已停用、未被使用
        TmsPriceAgreementDO agreement = validatePriceAgreementEditable(updateReqVO.getId());
        // 1.2 校验往来对象
        validatePartner(updateReqVO.getDirection(), updateReqVO.getPartnerId());
        // 1.3 校验协议明细
        List<TmsPriceAgreementItemDO> items = validatePriceAgreementItems(updateReqVO.getItems());

        // 2.1 更新协议；按停用状态更新，防止并发启用
        TmsPriceAgreementDO updateObj = BeanUtils.toBean(updateReqVO, TmsPriceAgreementDO.class);
        int updateCount = priceAgreementMapper.updateForSaveByIdAndStatus(updateObj,
                CommonStatusEnum.DISABLE.getStatus());
        if (updateCount == 0) {
            throw exception(PRICE_AGREEMENT_ENABLED_FORBIDDEN);
        }
        // 2.2 更新协议明细
        priceAgreementItemMapper.deleteListByAgreementId(agreement.getId());
        items.forEach(item -> item.setAgreementId(agreement.getId()));
        priceAgreementItemMapper.insertBatch(items);

        // 3. 按需启用
        if (Boolean.TRUE.equals(updateReqVO.getEnable())) {
            enablePriceAgreement(agreement.getId());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void updatePriceAgreementStatus(Long id, Integer status) {
        // 情况一：启用
        if (CommonStatusEnum.isEnable(status)) {
            enablePriceAgreement(id);
            return;
        }
        // 情况二：停用
        validatePriceAgreementExists(id);
        TmsPriceAgreementDO updateObj = new TmsPriceAgreementDO().setId(id).setStatus(status);
        priceAgreementMapper.updateById(updateObj);
    }

    /**
     * 启用价格协议，保证同一往来对象、同一天最多一份启用的协议
     *
     * @param id 编号
     */
    private void enablePriceAgreement(Long id) {
        // 1.1 校验存在，已启用时不重复处理
        TmsPriceAgreementDO agreement = validatePriceAgreementExists(id);
        if (CommonStatusEnum.isEnable(agreement.getStatus())) {
            return;
        }
        // 1.2 校验往来对象
        validatePartner(agreement.getDirection(), agreement.getPartnerId());
        // 1.3 校验与已启用协议的生效日期不重叠；调价时，需要先停用旧协议
        List<TmsPriceAgreementDO> enabledAgreements = priceAgreementMapper.selectListByPartnerAndStatus(
                agreement.getDirection(), agreement.getPartnerId(), CommonStatusEnum.ENABLE.getStatus());
        TmsPriceAgreementDO overlapAgreement = findFirst(enabledAgreements, item ->
                LocalDateTimeUtils.isBeforeOrEqual(item.getEffectiveStartDate(), agreement.getEffectiveEndDate())
                        && LocalDateTimeUtils.isAfterOrEqual(item.getEffectiveEndDate(),
                        agreement.getEffectiveStartDate()));
        if (overlapAgreement != null) {
            throw exception(PRICE_AGREEMENT_OVERLAP, overlapAgreement.getNo());
        }

        // 2. 启用协议
        TmsPriceAgreementDO updateObj = new TmsPriceAgreementDO().setId(id)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        priceAgreementMapper.updateById(updateObj);
    }

    @VisibleForTesting
    void validatePartner(Integer direction, Long partnerId) {
        if (TmsFeeDirectionEnum.RECEIVABLE.getDirection().equals(direction)) {
            customerService.validateCustomerEnabled(partnerId);
        } else {
            carrierService.validateCarrierEnabled(partnerId);
        }
    }

    /**
     * 校验协议编号唯一
     *
     * @param id 编号，新增时为空
     * @param no 协议编号
     */
    @VisibleForTesting
    void validatePriceAgreementNoUnique(Long id, String no) {
        TmsPriceAgreementDO agreement = priceAgreementMapper.selectByNo(no);
        if (agreement != null && ObjUtil.notEqual(agreement.getId(), id)) {
            throw exception(PRICE_AGREEMENT_NO_DUPLICATE, no);
        }
    }

    /**
     * 校验协议明细，并按“始发、目的、货类、车型”分组排序
     *
     * @param items 明细
     * @return 明细列表
     */
    @VisibleForTesting
    List<TmsPriceAgreementItemDO> validatePriceAgreementItems(List<TmsPriceAgreementSaveReqVO.Item> items) {
        // 1. 归一化明细
        List<TmsPriceAgreementItemDO> list = convertList(items, item ->
                BeanUtils.toBean(item, TmsPriceAgreementItemDO.class).setId(null)
                        .setMeasureMin(ObjUtil.defaultIfNull(item.getMeasureMin(), BigDecimal.ZERO)));
        // 2. 逐组校验计价方式、阶梯
        Map<String, List<TmsPriceAgreementItemDO>> groupMap = new LinkedHashMap<>();
        list.forEach(item -> groupMap.computeIfAbsent(buildGroupKey(item), key -> new ArrayList<>()).add(item));
        List<TmsPriceAgreementItemDO> result = new ArrayList<>();
        int groupIndex = 0;
        for (List<TmsPriceAgreementItemDO> groupItems : groupMap.values()) {
            groupItems.sort(Comparator.comparing(TmsPriceAgreementItemDO::getMeasureMin));
            validateItemGroup(++groupIndex, groupItems);
            result.addAll(groupItems);
        }
        // 3. 重新排序
        for (int i = 0; i < result.size(); i++) {
            result.get(i).setSort(i + 1);
        }
        return result;
    }

    private String buildGroupKey(TmsPriceAgreementItemDO item) {
        return StrUtil.format("{}_{}_{}_{}", item.getStartAreaId(), item.getEndAreaId(), item.getGoodsType(),
                item.getVehicleType());
    }

    @VisibleForTesting
    void validateItemGroup(int groupIndex, List<TmsPriceAgreementItemDO> items) {
        // 1. 同一组只能使用一种计价方式
        Integer priceType = items.get(0).getPriceType();
        if (anyMatch(items, item -> ObjUtil.notEqual(item.getPriceType(), priceType))) {
            throw exception(PRICE_AGREEMENT_PRICE_TYPE_MIXED, groupIndex);
        }
        // 2. 一口价没有阶梯
        if (TmsPriceTypeEnum.FIXED.getType().equals(priceType)) {
            if (items.size() > 1 || items.get(0).getMeasureMin().signum() != 0
                    || items.get(0).getMeasureMax() != null) {
                throw exception(PRICE_AGREEMENT_FIXED_TIER_FORBIDDEN);
            }
            return;
        }
        // 3. 阶梯已按下限升序：上限大于下限，且不与下一档重叠；只有最后一档可以不封顶
        for (int i = 0; i < items.size(); i++) {
            TmsPriceAgreementItemDO item = items.get(i);
            TmsPriceAgreementItemDO nextItem = i < items.size() - 1 ? items.get(i + 1) : null;
            boolean invalid = item.getMeasureMax() == null ? nextItem != null
                    : item.getMeasureMax().compareTo(item.getMeasureMin()) <= 0
                    || (nextItem != null && item.getMeasureMax().compareTo(nextItem.getMeasureMin()) > 0);
            if (invalid) {
                throw exception(PRICE_AGREEMENT_TIER_INVALID, groupIndex);
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void deletePriceAgreement(Long id) {
        // 1. 校验已停用、未被使用
        validatePriceAgreementEditable(id);

        // 2.1 删除协议；按停用状态删除，防止并发启用
        int deleteCount = priceAgreementMapper.deleteByIdAndStatus(id, CommonStatusEnum.DISABLE.getStatus());
        if (deleteCount == 0) {
            throw exception(PRICE_AGREEMENT_ENABLED_FORBIDDEN);
        }
        // 2.2 删除明细
        priceAgreementItemMapper.deleteListByAgreementId(id);
    }

    /**
     * 校验价格协议可以修改、删除：已停用，并且没有被订单、派车单使用，避免改变历史计价依据
     *
     * @param id 编号
     * @return 价格协议
     */
    @VisibleForTesting
    TmsPriceAgreementDO validatePriceAgreementEditable(Long id) {
        TmsPriceAgreementDO agreement = validatePriceAgreementExists(id);
        if (CommonStatusEnum.isEnable(agreement.getStatus())
                || orderService.getOrderCountByPriceAgreementId(id) > 0
                || tripService.getTripCountByPriceAgreementId(id) > 0) {
            throw exception(PRICE_AGREEMENT_ENABLED_FORBIDDEN);
        }
        return agreement;
    }

    @VisibleForTesting
    TmsPriceAgreementDO validatePriceAgreementExists(Long id) {
        TmsPriceAgreementDO agreement = priceAgreementMapper.selectById(id);
        if (agreement == null) {
            throw exception(PRICE_AGREEMENT_NOT_EXISTS);
        }
        return agreement;
    }

    @Override
    public TmsPriceAgreementDO getPriceAgreement(Long id) {
        return priceAgreementMapper.selectById(id);
    }

    @Override
    public PageResult<TmsPriceAgreementDO> getPriceAgreementPage(TmsPriceAgreementPageReqVO pageReqVO) {
        return priceAgreementMapper.selectPage(pageReqVO);
    }

    @Override
    public List<TmsPriceAgreementItemDO> getPriceAgreementItemList(Long agreementId) {
        return priceAgreementItemMapper.selectListByAgreementId(agreementId);
    }

    @Override
    public Long getPriceAgreementCount(Integer direction, Long partnerId) {
        return priceAgreementMapper.selectCountByPartner(direction, partnerId);
    }

    @Override
    public TmsPriceCalculateRespVO calculatePrice(TmsPriceCalculateReqVO reqVO) {
        // 1. 查询业务日期有效的协议；启用时已保证同一天最多一份
        List<TmsPriceAgreementDO> enabledAgreements = priceAgreementMapper.selectListByPartnerAndStatus(
                reqVO.getDirection(), reqVO.getPartnerId(), CommonStatusEnum.ENABLE.getStatus());
        TmsPriceAgreementDO agreement = findFirst(enabledAgreements, item ->
                LocalDateTimeUtils.isBeforeOrEqual(item.getEffectiveStartDate(), reqVO.getBizDate())
                        && LocalDateTimeUtils.isAfterOrEqual(item.getEffectiveEndDate(), reqVO.getBizDate()));
        if (agreement == null) {
            throw exception(PRICE_AGREEMENT_NOT_MATCH);
        }
        // 2. 按协议明细计价
        return calculatePrice(agreement, reqVO);
    }

    @Override
    public TmsPriceCalculateRespVO calculatePriceByAgreementId(Long agreementId, TmsPriceCalculateReqVO reqVO) {
        TmsPriceAgreementDO agreement = agreementId != null ? priceAgreementMapper.selectById(agreementId) : null;
        if (agreement == null) {
            return null;
        }
        try {
            return calculatePrice(agreement, reqVO);
        } catch (ServiceException ex) {
            return null; // 线路、阶梯未匹配时，由调用方沿用原价
        }
    }

    private TmsPriceCalculateRespVO calculatePrice(TmsPriceAgreementDO agreement, TmsPriceCalculateReqVO reqVO) {
        // 1.1 查询条件匹配的明细
        List<TmsPriceAgreementItemDO> allItems = priceAgreementItemMapper.selectListByAgreementId(agreement.getId());
        List<TmsPriceAgreementItemDO> items = filterList(allItems, item -> isItemMatch(item, reqVO));
        if (CollUtil.isEmpty(items)) {
            throw exception(PRICE_AGREEMENT_ITEM_NOT_MATCH, agreement.getNo());
        }
        // 1.2 选择最具体的一组：始发精度 > 目的精度 > 货类 > 车型
        TmsPriceAgreementItemDO firstItem = Collections.max(items, Comparator
                .comparing((TmsPriceAgreementItemDO item) -> getAreaLevel(item.getStartAreaId()))
                .thenComparing(item -> getAreaLevel(item.getEndAreaId()))
                .thenComparing(item -> item.getGoodsType() != null)
                .thenComparing(item -> item.getVehicleType() != null));
        List<TmsPriceAgreementItemDO> groupItems = filterList(items,
                item -> buildGroupKey(item).equals(buildGroupKey(firstItem)));

        // 2. 匹配阶梯 [min, max)；组内没有匹配时直接报错，不回退到更宽泛的组
        BigDecimal measure = getPriceMeasure(firstItem.getPriceType(), reqVO);
        TmsPriceAgreementItemDO item = findFirst(groupItems, groupItem -> measure == null
                || (measure.compareTo(groupItem.getMeasureMin()) >= 0
                && (groupItem.getMeasureMax() == null || measure.compareTo(groupItem.getMeasureMax()) < 0)));
        if (item == null) {
            throw exception(PRICE_AGREEMENT_ITEM_NOT_MATCH, agreement.getNo());
        }

        // 3. 计算金额，四舍五入到分
        long price = measure == null ? item.getUnitPrice()
                : MoneyUtils.calculatePriceFen(measure, item.getUnitPrice());
        return new TmsPriceCalculateRespVO().setPrice(price)
                .setAgreementId(agreement.getId()).setAgreementNo(agreement.getNo())
                .setItemId(item.getId()).setPriceType(item.getPriceType())
                .setUnitPrice(item.getUnitPrice()).setFormula(buildFormula(item, measure, price));
    }

    private boolean isItemMatch(TmsPriceAgreementItemDO item, TmsPriceCalculateReqVO reqVO) {
        return isAreaMatch(item.getStartAreaId(), reqVO.getStartAreaId())
                && isAreaMatch(item.getEndAreaId(), reqVO.getEndAreaId())
                && ObjectUtils.equalsAny(item.getGoodsType(), null, reqVO.getGoodsType())
                && ObjectUtils.equalsAny(item.getVehicleType(), null, reqVO.getVehicleType());
    }

    /**
     * 判断业务地区是否在协议地区内
     *
     * @param agreementAreaId 协议地区编号，空表示不限
     * @param areaId 业务地区编号
     * @return 是否匹配
     */
    private boolean isAreaMatch(Integer agreementAreaId, Integer areaId) {
        if (agreementAreaId == null) {
            return true;
        }
        Area area = areaId != null ? AreaUtils.getArea(areaId) : null;
        while (area != null) {
            if (agreementAreaId.equals(area.getId())) {
                return true;
            }
            area = area.getParent();
        }
        return false;
    }

    private Integer getAreaLevel(Integer areaId) {
        Area area = areaId != null ? AreaUtils.getArea(areaId) : null;
        return area != null ? area.getType() : 0;
    }

    /**
     * 获得计价计量
     *
     * @param priceType 计价方式
     * @param reqVO 试算信息
     * @return 计价计量，一口价时返回 null
     */
    private BigDecimal getPriceMeasure(Integer priceType, TmsPriceCalculateReqVO reqVO) {
        if (TmsPriceTypeEnum.FIXED.getType().equals(priceType)) {
            return null;
        }
        BigDecimal measure;
        String name;
        if (TmsPriceTypeEnum.WEIGHT.getType().equals(priceType)) {
            measure = reqVO.getWeight();
            name = "重量";
        } else if (TmsPriceTypeEnum.VOLUME.getType().equals(priceType)) {
            measure = reqVO.getVolume();
            name = "体积";
        } else {
            measure = reqVO.getCount() != null ? BigDecimal.valueOf(reqVO.getCount()) : null;
            name = "件数";
        }
        if (measure == null || measure.signum() <= 0) {
            throw exception(PRICE_AGREEMENT_MEASURE_REQUIRED, name);
        }
        return measure;
    }

    private String buildFormula(TmsPriceAgreementItemDO item, BigDecimal measure, long price) {
        if (measure == null) {
            return StrUtil.format("一口价 {} 元", MoneyUtils.fenToYuanStr(price));
        }
        String unit = TmsPriceTypeEnum.WEIGHT.getType().equals(item.getPriceType()) ? "吨"
                : TmsPriceTypeEnum.VOLUME.getType().equals(item.getPriceType()) ? "方" : "件";
        return StrUtil.format("{} 元/{} × {} {} = {} 元", MoneyUtils.fenToYuanStr(item.getUnitPrice()), unit,
                measure.toPlainString(), unit, MoneyUtils.fenToYuanStr(price));
    }

    @Override
    public TmsPriceCalculateRespVO calculatePriceByTripId(Long tripId) {
        // 1. 校验派车单，自营车次没有应付协议
        TmsTripDO trip = tripService.validateTripExists(tripId);
        if (trip.getCarrierId() == null) {
            throw exception(PRICE_AGREEMENT_SELF_OPERATED);
        }
        // 2. 试算
        TmsPriceCalculateReqVO reqVO = buildTripCalculateReqVO(trip);
        return calculatePrice(reqVO);
    }

    @Override
    public TmsPriceCalculateReqVO buildTripCalculateReqVO(TmsTripDO trip) {
        List<TmsTripStopDO> stops = tripService.getTripStopListByTripIds(Collections.singleton(trip.getId()));
        List<TmsTripOrderDO> tripOrders = tripService.getTripOrderListByTripIds(Collections.singleton(trip.getId()));
        return buildTripCalculateReqVO(trip, stops, tripOrders);
    }

    @Override
    public TmsPriceCalculateReqVO buildTripCalculateReqVO(TmsTripDO trip, List<TmsTripStopDO> stops,
                                                          List<TmsTripOrderDO> tripOrders) {
        // 1. 起止地区：首个装货站、最后一个卸货站
        TmsTripStopDO loadStop = findFirst(stops,
                stop -> TmsTripStopTypeEnum.LOAD.getType().equals(stop.getType()));
        TmsTripStopDO unloadStop = CollUtil.getLast(filterList(stops,
                stop -> TmsTripStopTypeEnum.UNLOAD.getType().equals(stop.getType())));
        if (loadStop == null || unloadStop == null) {
            throw exception(PRICE_AGREEMENT_PAYABLE_AREA_REQUIRED);
        }
        // 2. 车型：有挂车时取挂车，否则取主车
        TmsVehicleDO vehicle = vehicleService.getVehicle(ObjUtil.defaultIfNull(trip.getTrailerId(),
                trip.getVehicleId()));
        // 3. 货类：全部订单一致时才带入
        List<TmsOrderDO> orders = orderService.getOrderList(convertSet(tripOrders, TmsTripOrderDO::getOrderId));
        Set<Integer> goodsTypes = new HashSet<>(CollUtil.map(orders, TmsOrderDO::getGoodsType, false));
        // 4. 计量：汇总本车实装
        return new TmsPriceCalculateReqVO().setDirection(TmsFeeDirectionEnum.PAYABLE.getDirection())
                .setPartnerId(trip.getCarrierId()).setBizDate(trip.getPlanDepartTime().toLocalDate())
                .setStartAreaId(loadStop.getAreaId()).setEndAreaId(unloadStop.getAreaId())
                .setGoodsType(goodsTypes.size() == 1 ? CollUtil.getFirst(goodsTypes) : null)
                .setVehicleType(vehicle != null ? vehicle.getVehicleType() : null)
                .setWeight(getTripPriceWeight(trip.getId(), orders, tripOrders))
                .setVolume(sumBigDecimal(tripOrders, TmsTripOrderDO::getLoadedVolume))
                .setCount(tripOrders.stream().map(TmsTripOrderDO::getLoadedCount).filter(Objects::nonNull)
                        .mapToInt(Integer::intValue).sum());
    }

    /**
     * 获得派车单的计价重量：大宗按已核收或已豁免的实收净重计费，其余按配载实装量计费
     *
     * @param tripId 派车单编号，未创建时为空
     * @param orders 订单列表
     * @param tripOrders 配载列表
     * @return 计价重量，单位：吨
     */
    private BigDecimal getTripPriceWeight(Long tripId, List<TmsOrderDO> orders, List<TmsTripOrderDO> tripOrders) {
        Set<Long> bulkIds = convertSet(orders, TmsOrderDO::getId,
                order -> TmsTransportModeEnum.BULK.getMode().equals(order.getTransportMode()));
        if (tripId == null || bulkIds.isEmpty()) {
            return sumBigDecimal(tripOrders, TmsTripOrderDO::getLoadedWeight);
        }
        List<TmsReceiptDO> receipts = receiptService.getReceiptListByTripId(tripId);
        Map<Long, TmsReceiptDO> receiptMap = convertMap(receipts, TmsReceiptDO::getOrderId);
        return sumBigDecimal(tripOrders, item -> {
            TmsReceiptDO receipt = receiptMap.get(item.getOrderId());
            if (bulkIds.contains(item.getOrderId()) && TmsReceiptService.isPassed(receipt)
                    && receipt.getReceiveWeight() != null) {
                return receipt.getReceiveWeight();
            }
            return item.getLoadedWeight();
        });
    }

    @Override
    public void validateTripAgreement(Long agreementId, Long carrierId, LocalDate date) {
        TmsPriceAgreementDO agreement = getPriceAgreement(agreementId);
        if (agreement == null || !CommonStatusEnum.isEnable(agreement.getStatus())
                || !TmsFeeDirectionEnum.PAYABLE.getDirection().equals(agreement.getDirection())
                || !agreement.getPartnerId().equals(carrierId)
                || date.isBefore(agreement.getEffectiveStartDate()) || date.isAfter(agreement.getEffectiveEndDate())) {
            throw exception(TRIP_CHECK_FAIL, "应付价格协议无效或不属于该承运商");
        }
    }

}
