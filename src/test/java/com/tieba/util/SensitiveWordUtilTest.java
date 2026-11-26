package com.tieba.util;

import com.tieba.mapper.SensitiveWordMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link SensitiveWordUtil} 单元测试（技术项 T08 / T15）。
 *
 * <p>用 Mockito 模拟 Mapper，因此不依赖数据库。
 * 重点覆盖：Trie 命中判断、打码、以及 <b>reload 重建后新词立即生效</b>
 * （对应 UC78/UC79/UC80 最容易漏掉的一步）。
 */
class SensitiveWordUtilTest {

    private SensitiveWordUtil newUtil(List<String> words) {
        SensitiveWordMapper mapper = mock(SensitiveWordMapper.class);
        when(mapper.selectAllWords()).thenReturn(words);
        SensitiveWordUtil util = new SensitiveWordUtil(mapper);
        util.init();
        return util;
    }

    @Test
    @DisplayName("能命中词库中的敏感词，且不误伤正常文本")
    void contains() {
        SensitiveWordUtil util = newUtil(List.of("广告", "加微信", "代刷"));

        assertTrue(util.contains("这里有广告内容"));
        assertTrue(util.contains("快来加微信"));
        assertTrue(util.contains("专业代刷"));
        assertFalse(util.contains("这是一段完全正常的文本"));
        assertFalse(util.contains("广"));      // 只是前缀，不构成完整词
        assertFalse(util.contains(null));
        assertFalse(util.contains(""));
    }

    @Test
    @DisplayName("filter 把命中的词替换成等长的 *")
    void filter() {
        SensitiveWordUtil util = newUtil(List.of("广告", "加微信"));

        assertEquals("这里有**内容", util.filter("这里有广告内容"));
        assertEquals("请勿***", util.filter("请勿加微信"));
        assertEquals("正常文本不变", util.filter("正常文本不变"));
        assertNull(util.filter(null));
    }

    @Test
    @DisplayName("★ reload 后新词立即生效、被删的词立即失效（UC78/UC80 的关键）")
    void reloadTakesEffectImmediately() {
        SensitiveWordMapper mapper = mock(SensitiveWordMapper.class);
        when(mapper.selectAllWords()).thenReturn(List.of("广告"));
        SensitiveWordUtil util = new SensitiveWordUtil(mapper);
        util.init();

        assertTrue(util.contains("广告"));
        assertFalse(util.contains("新敏感词"));

        // 模拟管理员新增"新敏感词"、删除"广告"后触发重建
        when(mapper.selectAllWords()).thenReturn(List.of("新敏感词"));
        util.reload();

        assertTrue(util.contains("新敏感词"), "新增的敏感词必须立即生效");
        assertFalse(util.contains("广告"), "已删除的敏感词必须立即失效");
    }

    @Test
    @DisplayName("空词库时不做过滤，且不抛异常")
    void emptyWordList() {
        SensitiveWordUtil util = newUtil(List.of());

        assertEquals(0, util.getWordCount());
        assertFalse(util.contains("广告"));
        assertEquals("广告", util.filter("广告"));
    }

    @Test
    @DisplayName("词库加载失败时降级为不过滤，而不是让应用起不来")
    void loadFailureDegradesGracefully() {
        SensitiveWordMapper mapper = mock(SensitiveWordMapper.class);
        when(mapper.selectAllWords()).thenThrow(new RuntimeException("数据库不可用"));

        SensitiveWordUtil util = new SensitiveWordUtil(mapper);
        assertDoesNotThrow(util::init, "词库加载失败不应中断启动");
        assertEquals(0, util.getWordCount());
        assertFalse(util.contains("广告"));
    }
}
