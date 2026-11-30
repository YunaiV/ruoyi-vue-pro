package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "匿名访问 - AJ Word 报表预览、导出 Request VO：只接受查询参数，数据范围以库里保存的为准")
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AjShareWordReqVO {

    @Schema(description = "查询参数 JSON 字符串，可为空；按参数覆盖库里保存的", example = "{\"sales\":{\"region\":\"华东\"}}")
    @Size(max = 8192, message = "查询参数长度不能超过 8192")
    private String setParam;

}
