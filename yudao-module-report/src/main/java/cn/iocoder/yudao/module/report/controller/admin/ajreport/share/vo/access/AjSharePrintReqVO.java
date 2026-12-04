package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "匿名访问 - AJ 打印模板取数 Request VO：只接受查询参数，数据集以库里保存的关联为准")
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AjSharePrintReqVO {

    @Schema(description = "数据集查询参数 JSON，形如 {\"数据集编码\":{\"参数名\":\"值\"}}；只取模板关联的数据集声明过的参数",
            example = "{\"order_list\":{\"orderNo\":\"SO001\"}}")
    @Size(max = 8192, message = "查询参数长度不能超过 8192")
    private String setParam;

}
