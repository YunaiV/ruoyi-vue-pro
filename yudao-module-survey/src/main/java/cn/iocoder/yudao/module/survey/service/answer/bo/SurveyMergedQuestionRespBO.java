package cn.iocoder.yudao.module.survey.service.answer.bo;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import lombok.Data;

import java.util.HashSet;
import java.util.Set;

/**
 * 跨版本合并后的题目
 *
 * @author 芋道源码
 */
@Data
public class SurveyMergedQuestionRespBO {

    /**
     * 题目：文案取最新版本，选项、行、列、填空项、子题取各版本并集
     */
    private SurveyQuestion question;
    /**
     * 是否已从最新版本删除
     */
    private Boolean removed;
    /**
     * 最后一次出现该题目的版本号
     */
    private Integer version;
    /**
     * 已从最新版本删除的选项 Key
     */
    private Set<String> removedOptionKeys = new HashSet<>();
    /**
     * 已从最新版本删除的矩阵行 Key
     */
    private Set<String> removedRowKeys = new HashSet<>();
    /**
     * 已从最新版本删除的矩阵列、填空项、子题 Key
     */
    private Set<String> removedColumnKeys = new HashSet<>();
    /**
     * 历史版本是否有「其他」选项；最新版本取消后，历史答卷的补充文本仍要导出
     */
    private Boolean historyOther = false;
    /**
     * 是否有任一版本的选项来自系统字典或外部接口；这类题目的答案可能包含已无法识别的选项
     */
    private Boolean dynamicOption = false;
    /**
     * 历史版本是否有分值开启追问；最新版本关闭后，历史答卷的补充说明仍要导出
     */
    private Boolean historyScoreInput = false;

}
