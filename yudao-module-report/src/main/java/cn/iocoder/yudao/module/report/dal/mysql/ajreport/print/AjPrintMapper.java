package cn.iocoder.yudao.module.report.dal.mysql.ajreport.print;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintPageReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.print.AjPrintDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * AJ 打印模板 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AjPrintMapper extends BaseMapperX<AjPrintDO> {

    default PageResult<AjPrintDO> selectPage(AjPrintPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AjPrintDO>()
                .likeIfPresent(AjPrintDO::getName, reqVO.getName())
                .likeIfPresent(AjPrintDO::getCode, reqVO.getCode())
                .orderByDesc(AjPrintDO::getId));
    }

    default AjPrintDO selectByCode(String code) {
        return selectOne(AjPrintDO::getCode, code);
    }

    default int updateForSave(AjPrintDO print) {
        return update(print, new LambdaUpdateWrapper<AjPrintDO>().eq(AjPrintDO::getId, print.getId())
                .set(print.getSetCode() == null, AjPrintDO::getSetCode, null));
    }

}
