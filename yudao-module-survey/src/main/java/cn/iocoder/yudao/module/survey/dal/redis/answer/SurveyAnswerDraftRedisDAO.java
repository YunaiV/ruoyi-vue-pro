package cn.iocoder.yudao.module.survey.dal.redis.answer;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import jakarta.annotation.Resource;
import lombok.Data;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.ANSWER_DRAFT;

/**
 * 云端暂存答卷草稿的 Redis DAO
 *
 * @author 芋道源码
 */
@Repository
public class SurveyAnswerDraftRedisDAO {

    /**
     * 草稿的保留时长
     */
    private static final Duration TIMEOUT = Duration.ofDays(7);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 保存草稿，覆盖原草稿并重新计算过期时间
     *
     * @param surveyId 问卷编号
     * @param identity 填写人标识，参见 {@link #buildIdentity(Long, SurveyRespondentDO, String)}
     * @param data 草稿
     */
    public void save(Long surveyId, String identity, DraftData data) {
        stringRedisTemplate.opsForValue().set(formatKey(surveyId, identity), JsonUtils.toJsonString(data), TIMEOUT);
    }

    /**
     * 获得草稿
     *
     * @param surveyId 问卷编号
     * @param identity 填写人标识
     * @return 草稿，不存在或已过期时返回空
     */
    public DraftData get(Long surveyId, String identity) {
        return JsonUtils.parseObject(stringRedisTemplate.opsForValue().get(formatKey(surveyId, identity)), DraftData.class);
    }

    /**
     * 获得存在草稿的填写人标识；通过管道批量判断，不读取草稿内容
     *
     * @param surveyId 问卷编号
     * @param identities 填写人标识列表
     * @return 存在未过期草稿的填写人标识
     */
    public Set<String> getExistsIdentities(Long surveyId, Collection<String> identities) {
        List<String> identityList = new ArrayList<>(identities);
        List<Object> results = stringRedisTemplate.executePipelined((RedisCallback<Object>) connection -> {
            identityList.forEach(identity -> connection.keyCommands().exists(
                    formatKey(surveyId, identity).getBytes(StandardCharsets.UTF_8)));
            return null; // 管道的结果由 executePipelined 统一返回
        });
        Set<String> existsIdentities = new HashSet<>();
        for (int i = 0; i < identityList.size(); i++) {
            if (Boolean.TRUE.equals(results.get(i))) {
                existsIdentities.add(identityList.get(i));
            }
        }
        return existsIdentities;
    }

    /**
     * 删除草稿
     *
     * @param surveyId 问卷编号
     * @param identity 填写人标识
     */
    public void delete(Long surveyId, String identity) {
        stringRedisTemplate.delete(formatKey(surveyId, identity));
    }

    /**
     * 构建填写人标识：内部员工按用户编号，外部白名单按填报对象编号
     *
     * @param userId 内部员工编号，可为空
     * @param respondent 填报对象，可为空
     * @return 填写人标识；公开、密码访问没有稳定身份，返回空
     */
    public static String buildIdentity(Long userId, SurveyRespondentDO respondent) {
        if (userId != null) {
            return buildUserIdentity(userId);
        }
        return respondent != null ? buildRespondentIdentity(respondent.getId()) : null;
    }

    /**
     * 构建填写人标识：没有员工、填报对象身份时，按微信授权的 openid 识别
     *
     * @param userId 内部员工编号，可为空
     * @param respondent 填报对象，可为空
     * @param wechatOpenid 微信 openid，可为空
     * @return 填写人标识；没有稳定身份时返回空
     */
    public static String buildIdentity(Long userId, SurveyRespondentDO respondent, String wechatOpenid) {
        String identity = buildIdentity(userId, respondent);
        return identity == null && StrUtil.isNotEmpty(wechatOpenid) ? buildWechatIdentity(wechatOpenid) : identity;
    }

    public static String buildUserIdentity(Long userId) {
        return "u:" + userId;
    }

    public static String buildRespondentIdentity(Long respondentId) {
        return "r:" + respondentId;
    }

    /**
     * 构建微信填写人标识，只保存 openid 的摘要，避免 Redis Key 暴露身份
     */
    public static String buildWechatIdentity(String openid) {
        return "wx:" + DigestUtil.sha256Hex(openid);
    }

    private static String formatKey(Long surveyId, String identity) {
        return String.format(ANSWER_DRAFT, surveyId, identity);
    }

    /**
     * 答卷草稿
     *
     * @author 芋道源码
     */
    @Data
    public static class DraftData {

        /**
         * 暂存时的版本号
         */
        private Integer version;
        /**
         * 答案
         */
        private Map<String, Object> answers;
        /**
         * 抽中的题目 Key；没有开启卷内随机抽题时为空
         */
        private List<String> drawnQuestionKeys;
        /**
         * 已累计的作答用时，单位：秒
         */
        private Integer duration;
        /**
         * 已累计的切屏次数
         */
        private Integer switchScreenCount;
        /**
         * 保存时间
         */
        private LocalDateTime savedAt;

    }

}
