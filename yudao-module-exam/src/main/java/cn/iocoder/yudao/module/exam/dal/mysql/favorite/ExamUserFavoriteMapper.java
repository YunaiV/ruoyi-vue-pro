package cn.iocoder.yudao.module.exam.dal.mysql.favorite;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX;
import cn.iocoder.yudao.module.exam.dal.dataobject.favorite.ExamUserFavoriteDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 用户收藏 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamUserFavoriteMapper extends BaseMapperX<ExamUserFavoriteDO> {

    default ExamUserFavoriteDO selectByUserIdAndBizTypeAndBizId(Long userId, Integer bizType, Long bizId) {
        return selectOne(ExamUserFavoriteDO::getUserId, userId, ExamUserFavoriteDO::getBizType, bizType,
                ExamUserFavoriteDO::getBizId, bizId);
    }

    default List<ExamUserFavoriteDO> selectListByUserIdAndBizType(Long userId, Integer bizType) {
        return selectList(new LambdaQueryWrapperX<ExamUserFavoriteDO>()
                .eq(ExamUserFavoriteDO::getUserId, userId)
                .eq(ExamUserFavoriteDO::getBizType, bizType)
                .orderByDesc(ExamUserFavoriteDO::getId));
    }

    /**
     * 按业务编号，统计收藏人数
     *
     * @param bizType 业务类型
     * @param bizIds 业务编号数组；为空时统计该类型的全部业务
     * @return 业务编号与收藏人数的映射；没有人收藏的不返回
     */
    default Map<Long, Long> selectUserCountMapGroupByBizId(Integer bizType, Collection<Long> bizIds) {
        QueryWrapperX<ExamUserFavoriteDO> query = new QueryWrapperX<>();
        query.select("biz_id, COUNT(DISTINCT user_id) AS total_count");
        query.eq("biz_type", bizType);
        query.inIfPresent("biz_id", bizIds);
        query.groupBy("biz_id");
        List<Map<String, Object>> result = selectMaps(query);
        return convertMap(result, row -> MapUtil.getLong(row, "biz_id"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

    default int deleteByUserIdAndBizTypeAndBizId(Long userId, Integer bizType, Long bizId) {
        return delete(new LambdaQueryWrapperX<ExamUserFavoriteDO>()
                .eq(ExamUserFavoriteDO::getUserId, userId)
                .eq(ExamUserFavoriteDO::getBizType, bizType)
                .eq(ExamUserFavoriteDO::getBizId, bizId));
    }

}
