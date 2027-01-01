package cn.iocoder.yudao.module.survey.dal.redis.share;

import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import jakarta.annotation.Resource;
import lombok.Data;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;

import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.SHARE_TOKEN;

/**
 * 免登分享访问凭证的 Redis DAO
 *
 * @author 芋道源码
 */
@Repository
public class SurveyShareTokenRedisDAO {

    /**
     * 场景：公开填报
     */
    public static final String SCENE_FILL = "FILL";
    /**
     * 场景：微信授权；只证明微信身份，不能直接填报，需要通过门禁后换取公开填报的凭证
     */
    public static final String SCENE_WECHAT = "WECHAT";
    /**
     * 场景：公开查询
     */
    public static final String SCENE_QUERY = "QUERY";
    /**
     * 场景：公开统计报表
     */
    public static final String SCENE_REPORT = "REPORT";

    /**
     * 凭证的有效时长；每次使用后重新计算，避免长问卷填写中途过期
     */
    public static final Duration TIMEOUT = Duration.ofHours(24);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 创建访问凭证
     *
     * @param shareToken 会话信息，凭证由本方法生成并回填
     * @return 凭证
     */
    public String create(SurveyShareToken shareToken) {
        shareToken.setToken(IdUtil.fastSimpleUUID());
        stringRedisTemplate.opsForValue().set(formatKey(shareToken.getToken()), JsonUtils.toJsonString(shareToken), TIMEOUT);
        return shareToken.getToken();
    }

    /**
     * 获得访问凭证对应的会话
     *
     * @param token 凭证
     * @return 会话信息，不存在或已过期时返回空
     */
    public SurveyShareToken get(String token) {
        return JsonUtils.parseObject(stringRedisTemplate.opsForValue().get(formatKey(token)), SurveyShareToken.class);
    }

    /**
     * 续期访问凭证，重新计算过期时间；已过期时不处理
     *
     * @param token 凭证
     */
    public void renew(String token) {
        stringRedisTemplate.expire(formatKey(token), TIMEOUT);
    }

    private static String formatKey(String token) {
        return String.format(SHARE_TOKEN, token);
    }

    /**
     * 免登分享的会话信息
     *
     * @author 芋道源码
     */
    @Data
    public static class SurveyShareToken {

        /**
         * 凭证
         */
        private String token;
        /**
         * 场景，只能用于签发时的场景
         */
        private String scene;
        /**
         * 租户编号
         */
        private Long tenantId;
        /**
         * 问卷编号
         *
         * 关联 {@link SurveyDO#getId()}
         */
        private Long surveyId;
        /**
         * 问卷短码；公开查询时为空
         *
         * 冗余 {@link SurveyDO#getCode()}
         */
        private String code;
        /**
         * 查询码；仅公开查询时有值
         *
         * 冗余 {@link SurveyDO.ShareQuery#getQueryCode()}
         */
        private String queryCode;
        /**
         * 打开填报链接时的渠道码；没有携带时为空
         */
        private String channelCode;
        /**
         * 填报对象编号；仅外部白名单填报时有值
         *
         * 关联 {@link SurveyRespondentDO#getId()}
         */
        private Long respondentId;
        /**
         * 外部凭证；仅外部白名单填报时有值
         *
         * 冗余 {@link SurveyRespondentDO#getExtKey()}
         */
        private String extKey;
        /**
         * 微信 openid；仅微信授权，以及开启微信授权的公开填报有值
         */
        private String wechatOpenid;
        /**
         * 微信昵称；匿名问卷不保存
         */
        private String wechatNickname;
        /**
         * 查询密码是否正确；仅公开查询时有值，不正确时与没有匹配的答卷返回相同
         */
        private Boolean passwordMatched;
        /**
         * 签发时的访问设置指纹；访问模式、密码变更后与最新设置不一致，凭证失效
         */
        private String accessFingerprint;

    }

}
