package cn.iocoder.yudao.module.ai1.dal.mysql.sandbox;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.config.AiSandboxConfigPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxConfigDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AI 沙箱配置 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiSandboxConfigMapper extends BaseMapperX<AiSandboxConfigDO> {

    default PageResult<AiSandboxConfigDO> selectPage(AiSandboxConfigPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiSandboxConfigDO>()
                .likeIfPresent(AiSandboxConfigDO::getName, reqVO.getName())
                .eqIfPresent(AiSandboxConfigDO::getBackendType, reqVO.getBackendType())
                .eqIfPresent(AiSandboxConfigDO::getStatus, reqVO.getStatus())
                .orderByDesc(AiSandboxConfigDO::getId));
    }

    default AiSandboxConfigDO selectByName(String name) {
        return selectOne(AiSandboxConfigDO::getName, name);
    }

    default List<AiSandboxConfigDO> selectListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<AiSandboxConfigDO>()
                .eqIfPresent(AiSandboxConfigDO::getStatus, status)
                .orderByDesc(AiSandboxConfigDO::getId));
    }

    /**
     * 保存配置：可选字段（镜像、后端参数、工作目录根、闲置回收时间、可用用户）显式写入，允许置空
     */
    default void updateForSave(AiSandboxConfigDO config) {
        update(config, new LambdaUpdateWrapper<AiSandboxConfigDO>().eq(AiSandboxConfigDO::getId, config.getId())
                .set(config.getImage() == null, AiSandboxConfigDO::getImage, null)
                .set(config.getBackendConfig() == null, AiSandboxConfigDO::getBackendConfig, null)
                .set(config.getWorkspaceRoot() == null, AiSandboxConfigDO::getWorkspaceRoot, null)
                .set(config.getIdleTimeoutSeconds() == null, AiSandboxConfigDO::getIdleTimeoutSeconds, null)
                .set(config.getUserIds() == null, AiSandboxConfigDO::getUserIds, null));
    }

}
