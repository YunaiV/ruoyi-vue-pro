package cn.iocoder.yudao.module.report.controller.admin.ureport2.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * @author 芋道源码
 */
@Schema(description = "管理后台 - UReport2 报表模板保存 Request VO")
@Data
public class UReport2FileSaveReqVO {

    @Schema(description = "模板名称，不包含存储前缀", requiredMode = Schema.RequiredMode.REQUIRED, example = "demo.ureport.xml")
    @NotBlank(message = "模板名称不能为空")
    @Size(max = 128, message = "模板名称长度不能超过 128 个字符") // 与 report_ureport_file.name 字段长度一致
    private String name;

    @Schema(description = "模板内容，UReport2 的 XML 格式", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "<ureport><cell expand=\"None\" name=\"A1\" col=\"1\" row=\"1\"><simple-value><![CDATA[芋道]]></simple-value>"
                    + "<cell-style font-size=\"10\" align=\"center\" valign=\"middle\"/></cell>"
                    + "<row row-number=\"1\" height=\"18\"/><column col-number=\"1\" width=\"80\"/>"
                    + "<paper type=\"A4\" orientation=\"portrait\" paging-mode=\"fitpage\"/></ureport>")
    @NotNull(message = "模板内容不能为空")
    private String content;

}
