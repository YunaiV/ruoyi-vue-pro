package cn.iocoder.yudao.module.member.api.config;

import cn.iocoder.yudao.module.member.api.config.dto.MemberConfigRespDTO;

/**
 * 用户配置 API 接口
 *
 * @author owen
 */
public interface MemberConfigApi {

    /**
     * 获得会员配置
     *
     * @return 会员配置；还没有保存过配置时为空
     */
    MemberConfigRespDTO getConfig();
}
