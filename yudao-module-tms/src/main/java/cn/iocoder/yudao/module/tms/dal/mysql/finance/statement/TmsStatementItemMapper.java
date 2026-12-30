package cn.iocoder.yudao.module.tms.dal.mysql.finance.statement;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * TMS 对账单明细 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsStatementItemMapper extends BaseMapperX<TmsStatementItemDO> {

    default List<TmsStatementItemDO> selectListByStatementIds(Collection<Long> statementIds) {
        return selectList(new LambdaQueryWrapperX<TmsStatementItemDO>()
                .in(TmsStatementItemDO::getStatementId, statementIds)
                .orderByAsc(TmsStatementItemDO::getId));
    }

    default PageResult<TmsStatementItemDO> selectPageByStatementId(PageParam pageParam, Long statementId) {
        return selectPage(pageParam, new LambdaQueryWrapperX<TmsStatementItemDO>()
                .eq(TmsStatementItemDO::getStatementId, statementId)
                .orderByAsc(TmsStatementItemDO::getId));
    }

    default int deleteListByStatementId(Long statementId) {
        return delete(TmsStatementItemDO::getStatementId, statementId);
    }

}
