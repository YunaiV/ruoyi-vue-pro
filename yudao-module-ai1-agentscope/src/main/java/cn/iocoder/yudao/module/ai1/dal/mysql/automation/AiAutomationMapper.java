package cn.iocoder.yudao.module.ai1.dal.mysql.automation;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.automation.vo.AiAutomationPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AI 定时任务 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiAutomationMapper extends BaseMapperX<AiAutomationDO> {

    default PageResult<AiAutomationDO> selectPage(AiAutomationPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiAutomationDO>()
                .eqIfPresent(AiAutomationDO::getUserId, reqVO.getUserId())
                .likeIfPresent(AiAutomationDO::getName, reqVO.getName())
                .eqIfPresent(AiAutomationDO::getTargetType, reqVO.getTargetType())
                .eqIfPresent(AiAutomationDO::getStatus, reqVO.getStatus())
                .orderByDesc(AiAutomationDO::getId));
    }

    default List<AiAutomationDO> selectListByStatus(Integer status) {
        return selectList(AiAutomationDO::getStatus, status);
    }

    default AiAutomationDO selectFirstByTargetTypeAndTargetId(Integer targetType, Long targetId) {
        return selectFirstOne(AiAutomationDO::getTargetType, targetType, AiAutomationDO::getTargetId, targetId);
    }

    /**
     * 保存任务：描述、触发输入、通知渠道显式写入，允许置空
     */
    default void updateForSave(AiAutomationDO automation) {
        update(automation, new LambdaUpdateWrapper<AiAutomationDO>().eq(AiAutomationDO::getId, automation.getId())
                .set(automation.getDescription() == null, AiAutomationDO::getDescription, null)
                .set(automation.getInputPayload() == null, AiAutomationDO::getInputPayload, null)
                .set(automation.getNotifyChannelId() == null, AiAutomationDO::getNotifyChannelId, null));
    }

}
