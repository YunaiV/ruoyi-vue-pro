package cn.iocoder.yudao.module.ai1.dal.mysql.workflow;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AI 工作流 Mapper
 *
 * @author lesan
 */
@Mapper
public interface AiWorkflowMapper extends BaseMapperX<AiWorkflowDO> {

    default AiWorkflowDO selectByCode(String code) {
        return selectOne(AiWorkflowDO::getCode, code);
    }

    default PageResult<AiWorkflowDO> selectPage(AiWorkflowPageReqVO pageReqVO) {
        return selectPage(pageReqVO, new LambdaQueryWrapperX<AiWorkflowDO>()
                .eqIfPresent(AiWorkflowDO::getUserId, pageReqVO.getUserId())
                .eqIfPresent(AiWorkflowDO::getStatus, pageReqVO.getStatus())
                .eqIfPresent(AiWorkflowDO::getPublicStatus, pageReqVO.getPublicStatus())
                .likeIfPresent(AiWorkflowDO::getName, pageReqVO.getName())
                .likeIfPresent(AiWorkflowDO::getCode, pageReqVO.getCode())
                .betweenIfPresent(AiWorkflowDO::getCreateTime, pageReqVO.getCreateTime())
                .isNotNull(Boolean.TRUE.equals(pageReqVO.getPublished()), AiWorkflowDO::getVersion)
                .isNull(Boolean.FALSE.equals(pageReqVO.getPublished()), AiWorkflowDO::getVersion)
                .orderByDesc(AiWorkflowDO::getId));
    }

    /**
     * 获得用户可以正式运行的工作流列表：启用、已发布，且属于该用户或已公开
     *
     * 只查询编号、名称、标识、备注、状态、线上版本号、所有者、公开状态，不查询图；调用方只能依赖这些字段
     */
    default List<AiWorkflowDO> selectListByUsable(Long userId) {
        return selectList(new LambdaQueryWrapperX<AiWorkflowDO>()
                .eq(AiWorkflowDO::getStatus, CommonStatusEnum.ENABLE.getStatus())
                .isNotNull(AiWorkflowDO::getVersion)
                .eq(userId == null, AiWorkflowDO::getPublicStatus, true)
                .and(userId != null, w -> w.eq(AiWorkflowDO::getPublicStatus, true).or()
                        .eq(AiWorkflowDO::getUserId, userId))
                .orderByDesc(AiWorkflowDO::getId)
                .select(AiWorkflowDO::getId, AiWorkflowDO::getName, AiWorkflowDO::getCode, AiWorkflowDO::getRemark,
                        AiWorkflowDO::getStatus, AiWorkflowDO::getVersion, AiWorkflowDO::getUserId,
                        AiWorkflowDO::getPublicStatus));
    }

    /**
     * 发布时更新线上版本号：只在线上版本号仍为 whereVersion 时更新，避免并发发布出现重复的版本号
     *
     * 不用 MyBatis-Plus 的 @Version：version 是线上版本号，为空表示未发布，乐观锁插件遇到空值不加条件，首次发布没有并发保护；
     * 插件还会把实体上的值当作条件、写入加 1 后的值，和这里按发布前版本号写入新版本号的用法不同
     *
     * @param id           工作流编号
     * @param whereVersion 发布前的线上版本号，为空表示还没有发布
     * @param version      新的线上版本号
     * @return 更新条数：0 表示已被其它发布抢先
     */
    default int updateVersionByIdAndVersion(Long id, Integer whereVersion, Integer version) {
        return update(new AiWorkflowDO().setVersion(version), new LambdaUpdateWrapper<AiWorkflowDO>()
                .eq(AiWorkflowDO::getId, id)
                .eq(whereVersion != null, AiWorkflowDO::getVersion, whereVersion)
                .isNull(whereVersion == null, AiWorkflowDO::getVersion));
    }

}
