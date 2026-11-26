package com.tieba.service;

import com.tieba.common.ErrorCode;
import com.tieba.common.PageResult;
import com.tieba.entity.SensitiveWord;
import com.tieba.mapper.SensitiveWordMapper;
import com.tieba.util.SensitiveWordUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 敏感词管理（UC77–UC80）。
 *
 * <p><b>本表用物理删除</b>：有 uk_word 唯一键，逻辑删除会导致"删掉再加回来"报唯一键冲突
 * （见 docs/00 第 8 节）。
 *
 * <p><b>增删改之后必须重建 Trie</b>，否则新词不生效——这是最容易漏的一步。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SensitiveWordService {

    private final SensitiveWordMapper sensitiveWordMapper;
    private final SensitiveWordUtil sensitiveWordUtil;

    // ---------------- UC77 查看敏感词 ----------------

    public PageResult<SensitiveWord> page(Integer page, Integer size) {
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        long total = sensitiveWordMapper.countPage();
        List<SensitiveWord> records = total == 0
                ? List.of() : sensitiveWordMapper.selectPage(PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }

    // ---------------- UC78 新增 ----------------

    @Transactional(rollbackFor = Exception.class)
    public String create(String word) {
        String normalized = normalize(word);
        if (sensitiveWordMapper.countByWord(normalized) > 0) {
            throw ErrorCode.PARAM_INVALID.toException("该敏感词已存在");
        }
        SensitiveWord entity = new SensitiveWord();
        entity.setWord(normalized);
        sensitiveWordMapper.insert(entity);

        sensitiveWordUtil.reload();   // ★ 重建 Trie
        log.info("新增敏感词「{}」，当前词库 {} 个", normalized, sensitiveWordUtil.getWordCount());
        return String.valueOf(entity.getId());
    }

    // ---------------- UC79 编辑 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, String word) {
        if (sensitiveWordMapper.selectById(id) == null) {
            throw ErrorCode.NOT_FOUND.toException("敏感词不存在");
        }
        String normalized = normalize(word);
        if (sensitiveWordMapper.countByWordExclude(normalized, id) > 0) {
            throw ErrorCode.PARAM_INVALID.toException("该敏感词已存在");
        }
        sensitiveWordMapper.update(id, normalized);
        sensitiveWordUtil.reload();
        log.info("编辑敏感词 id={} -> 「{}」", id, normalized);
    }

    // ---------------- UC80 删除 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        if (sensitiveWordMapper.selectById(id) == null) {
            throw ErrorCode.NOT_FOUND.toException("敏感词不存在");
        }
        sensitiveWordMapper.delete(id);   // 物理删除
        sensitiveWordUtil.reload();
        log.info("删除敏感词 id={}，当前词库 {} 个", id, sensitiveWordUtil.getWordCount());
    }

    private String normalize(String word) {
        if (word == null || word.isBlank()) {
            throw ErrorCode.PARAM_INVALID.toException("请输入敏感词");
        }
        String trimmed = word.trim();
        if (trimmed.length() > 50) {
            throw ErrorCode.PARAM_INVALID.toException("敏感词最多 50 字");
        }
        return trimmed;
    }
}
