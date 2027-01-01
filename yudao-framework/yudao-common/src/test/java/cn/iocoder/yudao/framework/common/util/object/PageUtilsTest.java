package cn.iocoder.yudao.framework.common.util.object;

import cn.hutool.core.collection.ListUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link PageUtils} 的单元测试
 */
public class PageUtilsTest {

    @Test
    public void testBuildPageResult() {
        // 准备参数
        PageParam pageParam = new PageParam();
        pageParam.setPageSize(2);
        List<Integer> list = ListUtil.of(1, 2, 3);

        // 调用，并断言：首页和末页
        PageResult<Integer> result = PageUtils.buildPageResult(pageParam, list);
        assertEquals(3L, result.getTotal());
        assertEquals(ListUtil.of(1, 2), result.getList());
        pageParam.setPageNo(2);
        result = PageUtils.buildPageResult(pageParam, list);
        assertEquals(3L, result.getTotal());
        assertEquals(ListUtil.of(3), result.getList());
        assertEquals(ListUtil.of(1, 2, 3), list);
    }

    @Test
    public void testBuildPageResult_empty() {
        PageParam pageParam = new PageParam();
        assertEquals(0L, PageUtils.buildPageResult(pageParam, ListUtil.of()).getTotal());
        assertTrue(PageUtils.buildPageResult(pageParam, null).getList().isEmpty());
    }

    @Test
    public void testBuildPageResult_pastLastPage() {
        PageParam pageParam = new PageParam();
        pageParam.setPageNo(Integer.MAX_VALUE);
        pageParam.setPageSize(200);

        PageResult<Integer> result = PageUtils.buildPageResult(pageParam, ListUtil.of(1, 2, 3));

        assertEquals(3L, result.getTotal());
        assertTrue(result.getList().isEmpty());
    }

    @Test
    public void testBuildPageResult_noPagination() {
        PageParam pageParam = new PageParam();
        pageParam.setPageNo(2);
        pageParam.setPageSize(PageParam.PAGE_SIZE_NONE);

        PageResult<Integer> result = PageUtils.buildPageResult(pageParam, ListUtil.of(1, 2, 3));

        assertEquals(3L, result.getTotal());
        assertEquals(ListUtil.of(1, 2, 3), result.getList());
    }

}
