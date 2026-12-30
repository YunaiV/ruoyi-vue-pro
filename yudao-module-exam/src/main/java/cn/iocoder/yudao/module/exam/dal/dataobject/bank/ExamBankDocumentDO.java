package cn.iocoder.yudao.module.exam.dal.dataobject.bank;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 题库参考资料 DO
 *
 * @author 芋道源码
 */
@TableName("exam_bank_document")
@KeySequence("exam_bank_document_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamBankDocumentDO extends TenantBaseDO {

    /**
     * 正文的最大长度；手填与自动提取共用
     */
    public static final int CONTENT_MAX_LENGTH = 100000;

    /**
     * 资料编号
     */
    @TableId
    private Long id;
    /**
     * 题库编号
     *
     * 关联 {@link ExamBankDO#getId()}
     */
    private Long bankId;
    /**
     * 资料标题
     */
    private String title;
    /**
     * 附件地址
     */
    private String fileUrl;
    /**
     * 附件原文件名
     */
    private String fileName;
    /**
     * 资料正文；支持手填或自动提取文本，用于关键词检索
     */
    private String content;
    /**
     * 显示顺序
     */
    private Integer sort;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
