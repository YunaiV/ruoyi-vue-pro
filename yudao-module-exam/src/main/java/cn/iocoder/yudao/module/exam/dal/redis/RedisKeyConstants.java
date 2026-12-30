package cn.iocoder.yudao.module.exam.dal.redis;

/**
 * 在线考试 Redis Key 枚举类
 *
 * @author 芋道源码
 */
public interface RedisKeyConstants {

    /**
     * 证书编号的序号
     *
     * KEY 格式：exam:certificate_no:{tenantId}:{前缀 + 日期}
     * VALUE 数据格式：String，自增序号
     * 过期时间：2 天
     */
    String CERTIFICATE_NO = "exam:certificate_no:%d:%s";

    /**
     * 考场听力音频的已播放次数
     *
     * KEY 格式：exam:answer_audio_play:{answerId}
     * VALUE 数据格式：Hash，field 为答卷试题编号，value 为已播放次数
     * 过期时间：7 天
     */
    String ANSWER_AUDIO_PLAY = "exam:answer_audio_play:%d";

}
