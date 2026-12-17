package cn.iocoder.yudao.module.ai1.framework.ai.core.image;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 绘图结果：图片地址、Base64 内容二选一
 *
 * @author 芋道源码
 */
@Data
@AllArgsConstructor
public class AiImageResponse {

    /**
     * 图片地址
     */
    private String url;
    /**
     * 图片的 Base64 内容
     */
    private String b64Json;

}
