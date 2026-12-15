package cn.iocoder.yudao.module.ai1.dal.mysql.channel;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.channel.vo.AiChannelPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.AiChannelDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AI 消息渠道 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiChannelMapper extends BaseMapperX<AiChannelDO> {

    default PageResult<AiChannelDO> selectPage(AiChannelPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiChannelDO>()
                .eqIfPresent(AiChannelDO::getUserId, reqVO.getUserId())
                .likeIfPresent(AiChannelDO::getName, reqVO.getName())
                .eqIfPresent(AiChannelDO::getType, reqVO.getType())
                .eqIfPresent(AiChannelDO::getStatus, reqVO.getStatus())
                .orderByDesc(AiChannelDO::getId));
    }

    default AiChannelDO selectByUserIdAndName(Long userId, String name) {
        return selectOne(AiChannelDO::getUserId, userId, AiChannelDO::getName, name);
    }

    default List<AiChannelDO> selectListByUserIdAndStatus(Long userId, Integer status) {
        return selectList(new LambdaQueryWrapperX<AiChannelDO>()
                .eq(AiChannelDO::getUserId, userId)
                .eq(AiChannelDO::getStatus, status)
                .orderByDesc(AiChannelDO::getId));
    }

    /**
     * 保存渠道：备注显式写入，允许置空
     */
    default void updateForSave(AiChannelDO channel) {
        update(channel, new LambdaUpdateWrapper<AiChannelDO>().eq(AiChannelDO::getId, channel.getId())
                .set(channel.getRemark() == null, AiChannelDO::getRemark, null));
    }

}
