package cn.iocoder.yudao.module.survey.service.survey.bo;

import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetScopeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 问卷 JSON 备份
 *
 * @author 芋道源码
 */
@Data
public class SurveyBackupBO {

    public static final String FORMAT = "yudao-survey";
    public static final Integer FORMAT_VERSION = 2;

    /**
     * 格式标识，固定为 {@link #FORMAT}
     */
    private String format;
    /**
     * 格式版本，固定为 {@link #FORMAT_VERSION}
     */
    private Integer formatVersion;
    /**
     * 导出时间，格式 yyyy-MM-dd HH:mm:ss
     */
    private String exportedAt;
    /**
     * 基础信息
     */
    private Info survey;
    /**
     * 问卷内容
     */
    private SurveySchema content;
    /**
     * 收集设置，不含访问密码
     */
    private SurveyDO.Collect collect;
    /**
     * 投放渠道
     */
    private List<SurveyDO.Channel> channels;

    /**
     * 问卷的基础信息
     */
    @Data
    public static class Info {

        /**
         * 标题
         */
        private String title;
        /**
         * 简介
         */
        private String description;
        /**
         * 标签
         */
        private List<String> tags;
        /**
         * 是否匿名
         */
        private Boolean anonymous;
        /**
         * 访问模式，枚举 {@link SurveyAccessModeEnum}
         */
        private Integer accessMode;
        /**
         * 内部投放范围，枚举 {@link SurveyTargetScopeEnum}
         */
        private Integer targetScope;
        /**
         * 每人限填次数
         */
        private Integer perTargetLimit;
        /**
         * 开始时间
         */
        private LocalDateTime startTime;
        /**
         * 结束时间
         */
        private LocalDateTime endTime;
        /**
         * 回收上限
         */
        private Integer maxAnswerCount;

    }

}
