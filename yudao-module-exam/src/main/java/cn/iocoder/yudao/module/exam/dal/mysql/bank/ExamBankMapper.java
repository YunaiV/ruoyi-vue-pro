package cn.iocoder.yudao.module.exam.dal.mysql.bank;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.ExamBankPageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 考试题库 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamBankMapper extends BaseMapperX<ExamBankDO> {

    default PageResult<ExamBankDO> selectPage(ExamBankPageReqVO reqVO, Collection<Long> categoryIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ExamBankDO>()
                .likeIfPresent(ExamBankDO::getName, reqVO.getName())
                .inIfPresent(ExamBankDO::getCategoryId, categoryIds)
                .eqIfPresent(ExamBankDO::getDeptId, reqVO.getDeptId())
                .eqIfPresent(ExamBankDO::getPracticeEnabled, reqVO.getPracticeEnabled())
                .eqIfPresent(ExamBankDO::getStatus, reqVO.getStatus())
                .orderByDesc(ExamBankDO::getId));
    }

    // TODO DONE @AI：非必要不要 selectFirstOne 噢；agents md 记录下；已改为 selectOne，并已记入 AGENTS.md
    default ExamBankDO selectByName(String name) {
        return selectOne(ExamBankDO::getName, name);
    }

    // TODO DONE @AI：非必不要加锁；agents md 记录下；已删除 selectByIdForUpdate，普通题库校验与删除不再加悲观锁，并已记入 AGENTS.md

    default List<ExamBankDO> selectListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<ExamBankDO>()
                .eqIfPresent(ExamBankDO::getStatus, status)
                .orderByDesc(ExamBankDO::getId));
    }

    default List<ExamBankDO> selectListByPracticeEnabledAndStatus(Boolean practiceEnabled, Integer status) {
        return selectList(new LambdaQueryWrapperX<ExamBankDO>()
                .eq(ExamBankDO::getPracticeEnabled, practiceEnabled)
                .eq(ExamBankDO::getStatus, status)
                .orderByDesc(ExamBankDO::getId));
    }

    default int updateForSave(ExamBankDO updateObj) {
        LambdaUpdateWrapper<ExamBankDO> wrapper = new LambdaUpdateWrapper<ExamBankDO>()
                .eq(ExamBankDO::getId, updateObj.getId());
        if (updateObj.getDeptId() == null) {
            // TODO DONE @AI：“"jdbcType=BIGINT"”看看是不是父类枚举下，复用下；agents md 也记录下这些噢；已在 BaseMapperX 补充 JDBC_TYPE_BIGINT 并复用，并已记入 AGENTS.md
            wrapper.set(ExamBankDO::getDeptId, null, JDBC_TYPE_BIGINT);
        }
        return update(updateObj, wrapper);
    }

    default Map<Long, Long> selectCountMapGroupByCategoryId(Collection<Long> categoryIds) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ExamBankDO>()
                .select("category_id, COUNT(id) AS total_count")
                .in("category_id", categoryIds)
                .groupBy("category_id"));
        return convertMap(result, row -> MapUtil.getLong(row, "category_id"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

}
