package cn.iocoder.yudao.module.exam.dal.mysql.practice;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalUserQuestionPageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamUserQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 个人题本 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamUserQuestionMapper extends BaseMapperX<ExamUserQuestionDO> {

    default PageResult<ExamUserQuestionDO> selectPage(ExamPortalUserQuestionPageReqVO reqVO, Long userId) {
        MPJLambdaWrapperX<ExamUserQuestionDO> query = new MPJLambdaWrapperX<>();
        query.selectAll(ExamUserQuestionDO.class).eq(ExamUserQuestionDO::getUserId, userId);
        query.eqIfPresent(ExamUserQuestionDO::getWrong, reqVO.getWrong());
        query.eqIfPresent(ExamUserQuestionDO::getFavorite, reqVO.getFavorite());
        query.eqIfPresent(ExamUserQuestionDO::getBankId, reqVO.getBankId());
        query.eqIfPresent(ExamUserQuestionDO::getQuestionType, reqVO.getQuestionType());
        if (StrUtil.isNotBlank(reqVO.getKeyword())) {
            query.innerJoin(ExamQuestionDO.class, ExamQuestionDO::getId, ExamUserQuestionDO::getQuestionId)
                    .like(ExamQuestionDO::getStem, reqVO.getKeyword());
        }
        // 错题按最近错误时间排序，收藏按收藏时间排序
        if (Boolean.TRUE.equals(reqVO.getWrong())) {
            query.orderByDesc(ExamUserQuestionDO::getLastWrongTime);
        } else if (Boolean.TRUE.equals(reqVO.getFavorite())) {
            query.orderByDesc(ExamUserQuestionDO::getFavoriteTime);
        }
        query.orderByDesc(ExamUserQuestionDO::getId);
        return selectJoinPage(reqVO, ExamUserQuestionDO.class, query);
    }

    default ExamUserQuestionDO selectByUserIdAndQuestionId(Long userId, Long questionId) {
        return selectOne(ExamUserQuestionDO::getUserId, userId, ExamUserQuestionDO::getQuestionId, questionId);
    }

    default List<ExamUserQuestionDO> selectListByUserIdAndQuestionIds(Long userId, Collection<Long> questionIds) {
        return selectList(new LambdaQueryWrapperX<ExamUserQuestionDO>()
                .eq(ExamUserQuestionDO::getUserId, userId)
                .in(ExamUserQuestionDO::getQuestionId, questionIds));
    }

    default List<ExamUserQuestionDO> selectListByWrong(Long userId, Long bankId) {
        return selectList(new LambdaQueryWrapperX<ExamUserQuestionDO>()
                .eq(ExamUserQuestionDO::getUserId, userId)
                .eq(ExamUserQuestionDO::getWrong, true)
                .eqIfPresent(ExamUserQuestionDO::getBankId, bankId)
                .orderByDesc(ExamUserQuestionDO::getLastWrongTime));
    }

    default List<ExamUserQuestionDO> selectListByFavorite(Long userId, Long bankId) {
        return selectList(new LambdaQueryWrapperX<ExamUserQuestionDO>()
                .eq(ExamUserQuestionDO::getUserId, userId)
                .eq(ExamUserQuestionDO::getFavorite, true)
                .eqIfPresent(ExamUserQuestionDO::getBankId, bankId)
                .orderByDesc(ExamUserQuestionDO::getFavoriteTime)
                .orderByDesc(ExamUserQuestionDO::getId));
    }

    default Map<Long, Long> selectWrongCountMapGroupByBankId(Long userId) {
        List<Map<String, Object>> result = selectJoinMaps(new MPJLambdaWrapper<ExamUserQuestionDO>()
                .selectAs(ExamUserQuestionDO::getBankId, "bank_id")
                .selectCount(ExamUserQuestionDO::getId, "total_count")
                .innerJoin(ExamQuestionDO.class, ExamQuestionDO::getId, ExamUserQuestionDO::getQuestionId)
                .eq(ExamUserQuestionDO::getUserId, userId)
                .eq(ExamUserQuestionDO::getWrong, true)
                .groupBy(ExamUserQuestionDO::getBankId));
        return convertMap(result, row -> MapUtil.getLong(row, "bank_id"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

    default Map<Long, Long> selectFavoriteCountMapGroupByBankId(Long userId, Integer questionStatus) {
        List<Map<String, Object>> result = selectJoinMaps(new MPJLambdaWrapper<ExamUserQuestionDO>()
                .selectAs(ExamUserQuestionDO::getBankId, "bank_id")
                .selectCount(ExamUserQuestionDO::getId, "total_count")
                .innerJoin(ExamQuestionDO.class, ExamQuestionDO::getId, ExamUserQuestionDO::getQuestionId)
                .eq(ExamUserQuestionDO::getUserId, userId)
                .eq(ExamUserQuestionDO::getFavorite, true)
                .eq(ExamQuestionDO::getStatus, questionStatus)
                .groupBy(ExamUserQuestionDO::getBankId));
        return convertMap(result, row -> MapUtil.getLong(row, "bank_id"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

    default Long selectCountByQuestionIdAndWrong(Long questionId, Boolean wrong) {
        return selectCount(new LambdaQueryWrapperX<ExamUserQuestionDO>()
                .eq(ExamUserQuestionDO::getQuestionId, questionId)
                .eq(ExamUserQuestionDO::getWrong, wrong));
    }

    default int updateWrongById(Long id, Integer sourceType, Long sourceId, LocalDateTime time) {
        ExamUserQuestionDO updateObj = new ExamUserQuestionDO().setWrong(true).setRightStreak(0)
                .setLastWrongTime(time).setLastWrongSourceType(sourceType).setLastWrongSourceId(sourceId);
        return update(updateObj, new LambdaUpdateWrapper<ExamUserQuestionDO>()
                .eq(ExamUserQuestionDO::getId, id)
                .setIncrBy(ExamUserQuestionDO::getWrongCount, 1));
    }

    default int updateWrongByIds(Collection<Long> ids, Integer sourceType, Long sourceId, LocalDateTime time) {
        ExamUserQuestionDO updateObj = new ExamUserQuestionDO().setWrong(true).setRightStreak(0)
                .setLastWrongTime(time).setLastWrongSourceType(sourceType).setLastWrongSourceId(sourceId);
        return update(updateObj, new LambdaUpdateWrapper<ExamUserQuestionDO>()
                .in(ExamUserQuestionDO::getId, ids)
                .setIncrBy(ExamUserQuestionDO::getWrongCount, 1));
    }

    /**
     * 错题重练答对：增加连对次数
     *
     * 需要与 {@link #updateWrongRemoveByRightStreakGe(Long, Long, Integer)} 在同一事务中依次执行；
     * 不合并为一条 SQL，因为不同数据库对同一语句中的字段新旧值处理不同
     */
    default int updateRightStreakIncr(Long userId, Long questionId) {
        return update(null, new LambdaUpdateWrapper<ExamUserQuestionDO>()
                .eq(ExamUserQuestionDO::getUserId, userId)
                .eq(ExamUserQuestionDO::getQuestionId, questionId)
                .eq(ExamUserQuestionDO::getWrong, true)
                .setIncrBy(ExamUserQuestionDO::getRightStreak, 1));
    }

    /**
     * 连对次数达到要求后，移出错题
     */
    default int updateWrongRemoveByRightStreakGe(Long userId, Long questionId, Integer rightStreak) {
        ExamUserQuestionDO updateObj = new ExamUserQuestionDO().setWrong(false).setRightStreak(0);
        return update(updateObj, new LambdaUpdateWrapper<ExamUserQuestionDO>()
                .eq(ExamUserQuestionDO::getUserId, userId)
                .eq(ExamUserQuestionDO::getQuestionId, questionId)
                .eq(ExamUserQuestionDO::getWrong, true)
                .ge(ExamUserQuestionDO::getRightStreak, rightStreak));
    }

    default int updateWrongRemove(Long userId, Long questionId) {
        ExamUserQuestionDO updateObj = new ExamUserQuestionDO().setWrong(false).setRightStreak(0);
        return update(updateObj, new LambdaUpdateWrapper<ExamUserQuestionDO>()
                .eq(ExamUserQuestionDO::getUserId, userId)
                .eq(ExamUserQuestionDO::getQuestionId, questionId)
                .eq(ExamUserQuestionDO::getWrong, true));
    }

    /**
     * 移出由指定来源产生的错题；之后又在其它地方答错时，不移出
     */
    default int updateWrongRemoveBySource(Long userId, Long questionId, Integer sourceType, Long sourceId) {
        ExamUserQuestionDO updateObj = new ExamUserQuestionDO().setWrong(false).setRightStreak(0);
        return update(updateObj, new LambdaUpdateWrapper<ExamUserQuestionDO>()
                .eq(ExamUserQuestionDO::getUserId, userId)
                .eq(ExamUserQuestionDO::getQuestionId, questionId)
                .eq(ExamUserQuestionDO::getWrong, true)
                .eq(ExamUserQuestionDO::getLastWrongSourceType, sourceType)
                .eq(ExamUserQuestionDO::getLastWrongSourceId, sourceId));
    }

    default int updateFavoriteById(Long id, Boolean favorite, LocalDateTime favoriteTime) {
        ExamUserQuestionDO updateObj = new ExamUserQuestionDO().setFavorite(favorite).setFavoriteTime(favoriteTime);
        return update(updateObj, new LambdaUpdateWrapper<ExamUserQuestionDO>()
                .eq(ExamUserQuestionDO::getId, id));
    }

    default int updateBankIdAndTypeByQuestionId(Long questionId, Long bankId, Integer questionType) {
        ExamUserQuestionDO updateObj = new ExamUserQuestionDO().setBankId(bankId).setQuestionType(questionType);
        return update(updateObj, new LambdaUpdateWrapper<ExamUserQuestionDO>()
                .eq(ExamUserQuestionDO::getQuestionId, questionId));
    }

    default int updateBankIdByQuestionIds(Collection<Long> questionIds, Long bankId) {
        ExamUserQuestionDO updateObj = new ExamUserQuestionDO().setBankId(bankId);
        return update(updateObj, new LambdaUpdateWrapper<ExamUserQuestionDO>()
                .in(ExamUserQuestionDO::getQuestionId, questionIds));
    }

}
