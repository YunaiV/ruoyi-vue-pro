package cn.iocoder.yudao.module.promotion.service.combination;

import cn.iocoder.yudao.framework.common.core.KeyValue;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.promotion.api.combination.dto.CombinationRecordCreateReqDTO;
import cn.iocoder.yudao.module.promotion.api.combination.dto.CombinationValidateJoinRespDTO;
import cn.iocoder.yudao.module.promotion.controller.admin.combination.vo.recrod.CombinationRecordReqPageVO;
import cn.iocoder.yudao.module.promotion.controller.app.combination.vo.record.AppCombinationRecordPageReqVO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.combination.CombinationActivityDO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.combination.CombinationProductDO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.combination.CombinationRecordDO;

import jakarta.annotation.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 拼团记录 Service 接口
 *
 * @author HUIHUI
 */
public interface CombinationRecordService {

    /**
     * 【下单前】校验是否满足拼团活动条件
     *
     * 如果校验失败，则抛出业务异常
     *
     * @param userId     用户编号
     * @param activityId 拼团活动编号
     * @param headId     团长编号
     * @param skuId      SKU 编号
     * @param count      数量
     * @return 拼团信息
     */
    KeyValue<CombinationActivityDO, CombinationProductDO> validateCombinationRecord(Long userId, Long activityId, Long headId,
                                                                                    Long skuId, Integer count);

    /**
     * 新增拼团记录
     *
     * @param reqDTO 创建信息
     * @return 拼团记录
     */
    CombinationRecordDO createCombinationRecord(CombinationRecordCreateReqDTO reqDTO);

    /**
     * 查询指定用户、指定订单的拼团记录
     *
     * @param userId  用户编号
     * @param orderId 订单编号
     * @return 拼团记录
     */
    CombinationRecordDO getCombinationRecordByUserIdAndOrderId(Long userId, Long orderId);

    /**
     * 【下单前】校验是否满足拼团活动条件
     *
     * 如果校验失败，则抛出业务异常
     *
     * @param userId     用户编号
     * @param activityId 拼团活动编号
     * @param headId     团长编号
     * @param skuId      SKU 编号
     * @param count      数量
     * @return 拼团信息
     */
    CombinationValidateJoinRespDTO validateJoinCombination(Long userId, Long activityId, Long headId, Long skuId, Integer count);

    /**
     * 查询拼团记录数量
     *
     * @param status       拼团状态，允许为空
     * @param virtualGroup 是否虚拟成团，允许为空
     * @param headId       团长编号，允许空。目的 headId 设置为 {@link CombinationRecordDO#HEAD_ID_GROUP} 时，可以设置
     * @return 记录数
     */
    Long getCombinationRecordCount(@Nullable Integer status, @Nullable Boolean virtualGroup, Long headId);

    /**
     * 查询参与过拼团的用户数量（按用户去重，每个用户只统计一次）
     *
     * @return 参加过拼团的用户数
     */
    Long getCombinationUserCount();

    /**
     * 查询最近的 count 条拼团记录
     *
     * @param count 限制数量
     * @return 拼团记录列表
     */
    List<CombinationRecordDO> getLatestCombinationRecordList(int count);

    /**
     * 查询最近 n 条拼团记录（团长发起的）
     *
     * @param activityId 拼团活动编号
     * @param status     拼团状态
     * @param count      数量
     * @return 拼团记录列表
     */
    List<CombinationRecordDO> getHeadCombinationRecordList(Long activityId, Integer status, Integer count);

    /**
     * 查询拼团记录
     *
     * @param id 拼团记录编号
     * @return 拼团记录
     */
    CombinationRecordDO getCombinationRecord(Long id);

    /**
     * 查询指定团长的团员拼团记录列表（不包含团长）
     *
     * @param headId 团长编号
     * @return 拼团记录列表
     */
    List<CombinationRecordDO> getCombinationRecordListByHeadId(Long headId);

    /**
     * 按编号查询拼团记录列表
     *
     * @param ids 编号数组
     * @return 拼团记录列表
     */
    List<CombinationRecordDO> getCombinationRecordList(Collection<Long> ids);

    /**
     * 查询指定编号的拼团记录 Map
     *
     * @param ids 编号数组
     * @return 拼团记录 Map
     */
    default Map<Long, CombinationRecordDO> getCombinationRecordMap(Collection<Long> ids) {
        return convertMap(getCombinationRecordList(ids), CombinationRecordDO::getId);
    }

    /**
     * 【管理员】查询拼团记录分页
     *
     * @param pageReqVO 分页查询
     * @return 拼团记录分页
     */
    PageResult<CombinationRecordDO> getCombinationRecordPage(CombinationRecordReqPageVO pageReqVO);

    /**
     * 查询指定拼团活动的参与用户数量 Map（按用户去重）
     *
     * @param activityIds 拼团活动编号数组
     * @param status      拼团状态，允许空
     * @param headId      团长编号，允许空。目的 headId 设置为 {@link CombinationRecordDO#HEAD_ID_GROUP} 时，可以设置
     * @return 参与用户数量 Map
     */
    Map<Long, Integer> getCombinationRecordCountMapByActivityIds(Collection<Long> activityIds,
                                                              @Nullable Integer status,
                                                              @Nullable Long headId);

    /**
     * 处理过期拼团
     *
     * @return key 过期拼团数量, value 虚拟成团数量
     */
    KeyValue<Integer, Integer> expireCombinationRecord();

    /**
     * 【会员】查询拼团记录分页
     *
     * @param userId 用户编号
     * @param pageReqVO 分页查询
     * @return 拼团记录分页
     */
    PageResult<CombinationRecordDO> getCombinationRecordPage(Long userId, AppCombinationRecordPageReqVO pageReqVO);

}
