package cn.iocoder.yudao.module.exam.dal.mysql.practice;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamUserQuestionPageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamUserQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 个人题本 Mapper；错题、收藏各自只更新自己的字段，避免互相覆盖
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamUserQuestionMapper extends BaseMapperX<ExamUserQuestionDO> {

    default PageResult<ExamUserQuestionDO> selectPage(ExamUserQuestionPageReqVO reqVO, Long userId) {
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

    default ExamUserQuestionDO selectByUserIdAndQuestionIdForUpdate(Long userId, Long questionId) {
        return selectOneForUpdate(ExamUserQuestionDO::getUserId, userId, ExamUserQuestionDO::getQuestionId, questionId);
    }

    /**
     * 按用户和试题编号集合查询已存在的个人题本记录（仅返回主键与试题编号）
     */
    default List<ExamUserQuestionDO> selectListByUserIdAndQuestionIds(Long userId, Collection<Long> questionIds) {
        if (questionIds == null || questionIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ExamUserQuestionDO>()
                .select(ExamUserQuestionDO::getId, ExamUserQuestionDO::getQuestionId)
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

    default Long selectCountByQuestionIdAndWrong(Long questionId, Boolean wrong) {
        return selectCount(new LambdaQueryWrapperX<ExamUserQuestionDO>()
                .eq(ExamUserQuestionDO::getQuestionId, questionId)
                .eq(ExamUserQuestionDO::getWrong, wrong));
    }

    default int updateWrongById(Long id, Integer sourceType, Long sourceId, LocalDateTime time) {
        return update(null, new LambdaUpdateWrapper<ExamUserQuestionDO>()
                .eq(ExamUserQuestionDO::getId, id)
                .set(ExamUserQuestionDO::getWrong, true)
                .setIncrBy(ExamUserQuestionDO::getWrongCount, 1)
                .set(ExamUserQuestionDO::getRightStreak, 0)
                .set(ExamUserQuestionDO::getLastWrongTime, time)
                .set(ExamUserQuestionDO::getLastWrongSourceType, sourceType)
                .set(ExamUserQuestionDO::getLastWrongSourceId, sourceId));
    }

    default int updateWrongByIds(Collection<Long> ids, Integer sourceType, Long sourceId, LocalDateTime time) {
        // TODO @AI：mapper 里不能判空；检查下；agents md 应该有的吧；其它地方都检查下；
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        return update(null, new LambdaUpdateWrapper<ExamUserQuestionDO>()
                .in(ExamUserQuestionDO::getId, ids)
                .set(ExamUserQuestionDO::getWrong, true)
                .setIncrBy(ExamUserQuestionDO::getWrongCount, 1)
                .set(ExamUserQuestionDO::getRightStreak, 0)
                .set(ExamUserQuestionDO::getLastWrongTime, time)
                .set(ExamUserQuestionDO::getLastWrongSourceType, sourceType)
                .set(ExamUserQuestionDO::getLastWrongSourceId, sourceId));
    }

    /**
     * 错题重练答对：增加连对次数
     *
     * 需要与 {@link #updateWrongRemoveByRightStreak(Long, Long, Integer)} 在同一事务中依次执行；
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
    default int updateWrongRemoveByRightStreak(Long userId, Long questionId, Integer rightStreak) {
        return update(new ExamUserQuestionDO().setWrong(false).setRightStreak(0),
                new LambdaUpdateWrapper<ExamUserQuestionDO>()
                        .eq(ExamUserQuestionDO::getUserId, userId)
                        .eq(ExamUserQuestionDO::getQuestionId, questionId)
                        .eq(ExamUserQuestionDO::getWrong, true)
                        .ge(ExamUserQuestionDO::getRightStreak, rightStreak));
    }

    default int updateWrongRemove(Long userId, Long questionId) {
        return update(new ExamUserQuestionDO().setWrong(false).setRightStreak(0),
                new LambdaUpdateWrapper<ExamUserQuestionDO>()
                        .eq(ExamUserQuestionDO::getUserId, userId)
                        .eq(ExamUserQuestionDO::getQuestionId, questionId)
                        .eq(ExamUserQuestionDO::getWrong, true));
    }

    /**
     * 移出由指定来源产生的错题；之后又在其它地方答错时，不移出
     */
    default int updateWrongRemoveBySource(Long userId, Long questionId, Integer sourceType, Long sourceId) {
        return update(new ExamUserQuestionDO().setWrong(false).setRightStreak(0),
                new LambdaUpdateWrapper<ExamUserQuestionDO>()
                        .eq(ExamUserQuestionDO::getUserId, userId)
                        .eq(ExamUserQuestionDO::getQuestionId, questionId)
                        .eq(ExamUserQuestionDO::getWrong, true)
                        .eq(ExamUserQuestionDO::getLastWrongSourceType, sourceType)
                        .eq(ExamUserQuestionDO::getLastWrongSourceId, sourceId));
    }

    default int updateFavoriteById(Long id, Boolean favorite, LocalDateTime favoriteTime) {
        return update(new ExamUserQuestionDO().setFavorite(favorite).setFavoriteTime(favoriteTime),
                new LambdaUpdateWrapper<ExamUserQuestionDO>()
                        .eq(ExamUserQuestionDO::getId, id));
    }

    // TODO @AI：mapper 里，不要做这种 batch 操作吧。按道理说，应该是 service 来搞把。或者走默认？！agents md 里加下规则；
    default int updateBankIdAndTypeByQuestionId(Long questionId, Long bankId, Integer questionType) {
        // 先按快照查出主键并升序分批更新，避免缺 (tenant_id, question_id) 索引时触发全租户临键写锁
        List<Long> ids = convertList(selectList(new LambdaQueryWrapperX<ExamUserQuestionDO>()
                .select(ExamUserQuestionDO::getId)
                .eq(ExamUserQuestionDO::getQuestionId, questionId)
                .orderByAsc(ExamUserQuestionDO::getId)), ExamUserQuestionDO::getId);
        int updated = 0;
        for (int i = 0; i < ids.size(); i += 500) {
            List<Long> batch = ids.subList(i, Math.min(i + 500, ids.size()));
            updated += update(new ExamUserQuestionDO().setBankId(bankId).setQuestionType(questionType),
                    new LambdaUpdateWrapper<ExamUserQuestionDO>().in(ExamUserQuestionDO::getId, batch));
        }
        return updated;
    }

    // TODO @AI：mapper 里，不要做这种 batch 操作吧。按道理说，应该是 service 来搞把。或者走默认？！agents md 里加下规则；
    default int updateBankIdByQuestionIds(Collection<Long> questionIds, Long bankId) {
        if (questionIds == null || questionIds.isEmpty()) {
            return 0;
        }
        List<Long> ids = convertList(selectList(new LambdaQueryWrapperX<ExamUserQuestionDO>()
                .select(ExamUserQuestionDO::getId)
                .in(ExamUserQuestionDO::getQuestionId, questionIds)
                .orderByAsc(ExamUserQuestionDO::getId)), ExamUserQuestionDO::getId);
        int updated = 0;
        for (int i = 0; i < ids.size(); i += 500) {
            List<Long> batch = ids.subList(i, Math.min(i + 500, ids.size()));
            updated += update(new ExamUserQuestionDO().setBankId(bankId),
                    new LambdaUpdateWrapper<ExamUserQuestionDO>().in(ExamUserQuestionDO::getId, batch));
        }
        return updated;
    }

}
