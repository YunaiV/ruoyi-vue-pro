package cn.iocoder.yudao.module.lms.enums.course;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * LMS 课时类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsLessonTypeEnum implements ArrayValuable<Integer> {

    VIDEO(1, "视频"),
    AUDIO(2, "音频"),
    PDF(3, "PDF"),
    ARTICLE(4, "图文"),
    LINK(5, "外链"),
    HOMEWORK(6, "作业");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsLessonTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 类型
     */
    private final Integer type;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    /**
     * 是否为音视频课时，按学习进度判定完课
     *
     * @param type 课时类型
     * @return 是否为音视频课时
     */
    public static boolean isMedia(Integer type) {
        return ObjectUtils.equalsAny(type, VIDEO.type, AUDIO.type);
    }

    /**
     * 是否需要上传文件
     *
     * @param type 课时类型
     * @return 是否需要上传文件
     */
    public static boolean isFile(Integer type) {
        return ObjectUtils.equalsAny(type, VIDEO.type, AUDIO.type, PDF.type);
    }

}
