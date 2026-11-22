package cn.iocoder.yudao.module.report.dal.mysql.ajreport.dataset;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetParamDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AJ 数据集查询参数 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AjDataSetParamMapper extends BaseMapperX<AjDataSetParamDO> {

    /**
     * 按数据集编码查询，按 sort、id 升序
     */
    default List<AjDataSetParamDO> selectListBySetCode(String setCode) {
        return selectList(new LambdaQueryWrapperX<AjDataSetParamDO>()
                .eq(AjDataSetParamDO::getSetCode, setCode)
                .orderByAsc(AjDataSetParamDO::getSort)
                .orderByAsc(AjDataSetParamDO::getId));
    }

    /**
     * 逻辑删除数据集的全部参数
     */
    default int deleteBySetCode(String setCode) {
        return delete(AjDataSetParamDO::getSetCode, setCode);
    }

}
