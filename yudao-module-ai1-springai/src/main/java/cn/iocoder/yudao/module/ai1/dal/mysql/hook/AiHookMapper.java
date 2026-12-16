package cn.iocoder.yudao.module.ai1.dal.mysql.hook;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.hook.vo.AiHookPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.hook.AiHookDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AI Hook Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiHookMapper extends BaseMapperX<AiHookDO> {

    default PageResult<AiHookDO> selectPage(AiHookPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiHookDO>()
                .likeIfPresent(AiHookDO::getName, reqVO.getName())
                .eqIfPresent(AiHookDO::getType, reqVO.getType())
                .eqIfPresent(AiHookDO::getStatus, reqVO.getStatus())
                .orderByAsc(AiHookDO::getType)
                .orderByDesc(AiHookDO::getId));
    }

    default AiHookDO selectByName(String name) {
        return selectOne(AiHookDO::getName, name);
    }

    default List<AiHookDO> selectListByType(Integer type) {
        return selectList(AiHookDO::getType, type);
    }

    default List<AiHookDO> selectListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<AiHookDO>()
                .eq(AiHookDO::getStatus, status)
                .orderByAsc(AiHookDO::getType)
                .orderByDesc(AiHookDO::getId));
    }

    /**
     * 保存 Hook：说明显式写入，允许置空
     */
    // TODO @AI：updateForSave 不用写；都知道的；agents md 记录下；
    default void updateForSave(AiHookDO hook) {
        update(hook, new LambdaUpdateWrapper<AiHookDO>().eq(AiHookDO::getId, hook.getId())
                .set(hook.getDescription() == null, AiHookDO::getDescription, null));
    }

}
