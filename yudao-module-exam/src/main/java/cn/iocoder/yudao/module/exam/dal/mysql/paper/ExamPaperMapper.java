package cn.iocoder.yudao.module.exam.dal.mysql.paper;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperPageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 考试试卷 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamPaperMapper extends BaseMapperX<ExamPaperDO> {

    default PageResult<ExamPaperDO> selectPage(ExamPaperPageReqVO reqVO, Collection<Long> categoryIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ExamPaperDO>()
                .likeIfPresent(ExamPaperDO::getName, reqVO.getName())
                .inIfPresent(ExamPaperDO::getCategoryId, categoryIds)
                .eqIfPresent(ExamPaperDO::getMode, reqVO.getMode())
                .eqIfPresent(ExamPaperDO::getStatus, reqVO.getStatus())
                .orderByDesc(ExamPaperDO::getId));
    }

    default List<ExamPaperDO> selectListByStatuses(Collection<Integer> statuses) {
        return selectList(new LambdaQueryWrapperX<ExamPaperDO>()
                .in(ExamPaperDO::getStatus, statuses)
                .orderByDesc(ExamPaperDO::getId));
    }

    default Map<Long, Long> selectCountMapGroupByCategoryId(Collection<Long> categoryIds) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ExamPaperDO>()
                .select("category_id, COUNT(id) AS total_count")
                .in("category_id", categoryIds)
                .groupBy("category_id"));
        return convertMap(result, row -> MapUtil.getLong(row, "category_id"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

}
