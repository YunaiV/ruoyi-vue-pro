package cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo;

import com.alibaba.fastjson.JSONObject;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "管理后台 - AJ 数据集取数结果 Response VO，对应 AJ-Report 的 OriginalDataDto")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AjDataSetDataRespVO {

    @Schema(description = "总行数；只有带分页参数（pageNumber、pageSize）取数时才有值，否则为 0", example = "100")
    private long total;

    @Schema(description = "数据，已经过数据转换")
    private List<JSONObject> data;

}
