package cn.iocoder.yudao.module.exam.dal.mysql.mark;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.exam.dal.dataobject.mark.ExamMarkRecordDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 阅卷流水 Mapper；只新增与查询，不能更新、删除
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamMarkRecordMapper extends BaseMapperX<ExamMarkRecordDO> {

    default List<ExamMarkRecordDO> selectListByAnswerId(Long answerId) {
        return selectList(new LambdaQueryWrapperX<ExamMarkRecordDO>()
                .eq(ExamMarkRecordDO::getAnswerId, answerId)
                .orderByDesc(ExamMarkRecordDO::getId));
    }

}
