package cn.iocoder.yudao.module.promotion.service.bargain;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.promotion.controller.admin.bargain.vo.help.BargainHelpPageReqVO;
import cn.iocoder.yudao.module.promotion.controller.app.bargain.vo.help.AppBargainHelpCreateReqVO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.bargain.BargainHelpDO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 砍价助力 Service 接口
 *
 * @author 芋道源码
 */
public interface BargainHelpService {

    /**
     * 新增砍价助力（帮人砍价）
     *
     * @param userId 用户编号
     * @param reqVO 请求信息
     * @return 砍价助力记录
     */
    BargainHelpDO createBargainHelp(Long userId, AppBargainHelpCreateReqVO reqVO);

    /**
     * 查询指定砍价活动的助力人数 Map
     *
     * @param activityIds 砍价活动编号数组
     * @return 助力人数 Map
     */
    Map<Long, Integer> getBargainHelpUserCountMapByActivityIds(Collection<Long> activityIds);

    /**
     * 查询指定砍价记录的助力人数 Map
     *
     * @param recordIds 砍价记录编号数组
     * @return 助力人数 Map
     */
    Map<Long, Integer> getBargainHelpUserCountMapByRecordIds(Collection<Long> recordIds);

    /**
     * 查询用户在指定砍价活动的助力次数
     *
     * @param activityId 砍价活动编号
     * @param userId 用户编号
     * @return 助力次数
     */
    Long getBargainHelpCountByActivityIdAndUserId(Long activityId, Long userId);

    /**
     * 查询砍价助力分页
     *
     * @param pageReqVO 分页查询
     * @return 砍价助力分页
     */
    PageResult<BargainHelpDO> getBargainHelpPage(BargainHelpPageReqVO pageReqVO);

    /**
     * 查询指定砍价记录的砍价助力列表
     *
     * @param recordId 砍价记录编号
     * @return 砍价助力列表
     */
    List<BargainHelpDO> getBargainHelpListByRecordId(Long recordId);

    /**
     * 查询用户在指定砍价记录的助力记录
     *
     * @param recordId 砍价记录编号
     * @param userId 用户编号
     * @return 助力记录
     */
    BargainHelpDO getBargainHelp(Long recordId, Long userId);

}
