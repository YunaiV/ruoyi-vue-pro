package cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo;

import com.alibaba.fastjson2.JSONObject;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AJ 数据集测试预览 Response VO")
@Data
public class AjDataSetTestRespVO {

    @Schema(description = "数据行，已经过数据转换")
    private List<JSONObject> list;

    @Schema(description = "总数；只有带分页参数取数时才有值", example = "0")
    private Long total;

    @Schema(description = "SQL 结果集的列名，按列的顺序；只有关系型数据源有。查询 0 行时也有，保存时据此生成只含字段名的结果样例",
            example = "[\"id\", \"name\"]")
    private List<String> columns;

}
