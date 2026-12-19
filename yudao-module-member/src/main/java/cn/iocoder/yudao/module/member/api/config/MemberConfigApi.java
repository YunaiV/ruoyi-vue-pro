package cn.iocoder.yudao.module.member.api.config;

import cn.iocoder.yudao.module.member.api.config.dto.MemberConfigRespDTO;

/**
 * 会员配置 API 接口
 *
 * @author owen
 */
public interface MemberConfigApi {

    /**
     * 查询会员配置
     *
     * @return 会员配置；还没有保存过配置时为空
     */
    MemberConfigRespDTO getConfig();
}
