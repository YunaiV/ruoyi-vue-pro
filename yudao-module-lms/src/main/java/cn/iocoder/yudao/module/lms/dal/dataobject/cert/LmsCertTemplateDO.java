package cn.iocoder.yudao.module.lms.dal.dataobject.cert;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.enums.cert.LmsCertTemplateTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * LMS 证书模板 DO
 *
 * @author 芋道源码
 */
@TableName("lms_cert_template")
@KeySequence("lms_cert_template_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsCertTemplateDO extends TenantBaseDO {

    /**
     * 模板编号
     */
    @TableId
    private Long id;
    /**
     * 内置固定版式
     *
     * 枚举 {@link LmsCertTemplateTypeEnum}
     */
    private Integer type;
    /**
     * 证书主标题
     */
    private String title;
    /**
     * 正文文案；支持 {userName}、{courseName}、{issueDate} 占位符
     */
    private String content;
    /**
     * 颁发机构名称
     */
    private String issuerName;
    /**
     * 自定义底图地址；为空表示使用内置默认底图
     */
    private String backgroundUrl;
    /**
     * Logo 地址
     */
    private String logoUrl;
    /**
     * 公章地址
     */
    private String sealUrl;
    /**
     * 签名地址
     */
    private String signatureUrl;
    /**
     * 签发人姓名及职务
     */
    private String signerName;

}
