package cn.iocoder.yudao.module.exam.service.favorite;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 用户收藏 Service 接口
 *
 * @author 芋道源码
 */
public interface ExamUserFavoriteService {

    /**
     * 更新收藏；重复收藏、重复取消时直接返回
     *
     * @param userId 用户编号
     * @param bizType 业务类型
     * @param bizId 业务编号
     * @param favorite 是否收藏
     */
    void updateFavorite(Long userId, Integer bizType, Long bizId, Boolean favorite);

    /**
     * 查询用户收藏的业务编号列表，按收藏时间倒序
     *
     * @param userId 用户编号
     * @param bizType 业务类型
     * @return 业务编号列表
     */
    List<Long> getFavoriteBizIds(Long userId, Integer bizType);

    /**
     * 查询指定业务的收藏人数
     *
     * @param bizType 业务类型
     * @param bizIds 业务编号数组
     * @return 业务编号与收藏人数的映射；没有人收藏的不返回
     */
    Map<Long, Long> getFavoriteCountMap(Integer bizType, Collection<Long> bizIds);

    /**
     * 查询业务类型下，全部业务的收藏人数
     *
     * @param bizType 业务类型
     * @return 业务编号与收藏人数的映射；没有人收藏的不返回
     */
    Map<Long, Long> getFavoriteCountMapByBizType(Integer bizType);

}
