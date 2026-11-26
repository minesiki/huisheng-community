package com.tieba.util;

import com.tieba.mapper.SensitiveWordMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 敏感词过滤（Trie / DFA 树，技术项 T08）。
 *
 * <p><b>为什么用 Trie 而不是 {@code String.contains} 逐个匹配：</b>
 * 词库 1000 个词、正文 10000 字时，逐词匹配是 1000 万次字符比较；
 * Trie 只需扫描正文一遍，复杂度 O(正文长度)，与词库大小无关。
 *
 * <p>词库来源：启动时从 {@code tb_sensitive_word} 全量加载；
 * 若表为空则读初始化文件 {@code classpath:sensitive-word.txt} 灌入数据库后再加载。
 *
 * <p><b>管理员增删改敏感词后必须调用 {@link #reload()}</b>，否则新词不生效
 * （对应 UC78/UC79/UC80）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SensitiveWordUtil {

    private final SensitiveWordMapper sensitiveWordMapper;

    @Value("${tieba.sensitive-word.init-file:classpath:sensitive-word.txt}")
    private Resource initFile;

    /** 替换字符 */
    private static final char MASK = '*';

    private static final class Node {
        final Map<Character, Node> children = new HashMap<>();
        boolean end;
    }

    /** volatile：重建时整体替换根节点，读线程要么看到旧树要么看到新树，不会看到半成品 */
    private volatile Node root = new Node();

    private volatile int wordCount = 0;

    // ---------------- 初始化与重建 ----------------

    @PostConstruct
    public void init() {
        try {
            List<String> words = sensitiveWordMapper.selectAllWords();
            if (words == null || words.isEmpty()) {
                log.info("敏感词表为空，尝试从 {} 导入初始词库", initFile);
                words = loadFromFile();
                for (String w : words) {
                    try {
                        sensitiveWordMapper.insert(toEntity(w));
                    } catch (Exception ignore) {
                        // 唯一键冲突说明已存在，忽略
                    }
                }
            }
            build(words);
        } catch (Exception e) {
            // 词库加载失败不能让应用起不来：退化为"不过滤"，但要大声记录
            log.error("敏感词库加载失败，敏感词过滤将暂时不生效", e);
            build(List.of());
        }
    }

    /** 重建 Trie；管理员增删改敏感词后调用 */
    public synchronized void reload() {
        build(sensitiveWordMapper.selectAllWords());
    }

    private void build(List<String> words) {
        Node newRoot = new Node();
        int count = 0;
        if (words != null) {
            for (String w : words) {
                if (w == null || w.isBlank()) {
                    continue;
                }
                Node cur = newRoot;
                String word = w.trim();
                for (int i = 0; i < word.length(); i++) {
                    cur = cur.children.computeIfAbsent(word.charAt(i), k -> new Node());
                }
                cur.end = true;
                count++;
            }
        }
        this.root = newRoot;
        this.wordCount = count;
        log.info("敏感词 Trie 构建完成，共 {} 个词", count);
    }

    private List<String> loadFromFile() {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(initFile.getInputStream(), StandardCharsets.UTF_8))) {
            return reader.lines()
                    .map(String::trim)
                    .filter(s -> !s.isEmpty() && !s.startsWith("#"))
                    .distinct()
                    .toList();
        } catch (Exception e) {
            log.warn("初始词库文件读取失败：{}", e.getMessage());
            return List.of();
        }
    }

    private com.tieba.entity.SensitiveWord toEntity(String word) {
        com.tieba.entity.SensitiveWord e = new com.tieba.entity.SensitiveWord();
        e.setWord(word);
        return e;
    }

    // ---------------- 对外能力 ----------------

    /** 是否命中敏感词 */
    public boolean contains(String text) {
        return findFirst(text) != null;
    }

    /** 找出第一个命中的敏感词；无命中返回 null */
    public String findFirst(String text) {
        if (text == null || text.isEmpty() || wordCount == 0) {
            return null;
        }
        Node node = root;
        for (int i = 0; i < text.length(); i++) {
            Node next = node.children.get(text.charAt(i));
            if (next == null) {
                // 失配后从下一个字符重新开始（简单实现，够用；AC 自动机才需要 fail 指针）
                node = root;
                continue;
            }
            if (next.end) {
                return text.substring(i, i + 1);
            }
            node = next;
        }
        return null;
    }

    /**
     * 把命中的敏感词替换为等长的 {@code *}。
     *
     * <p>课程项目里发帖命中敏感词是<b>直接拒绝</b>（返回 10309），
     * 本方法主要用于日志脱敏与后续可能的"自动打码"需求。
     */
    public String filter(String text) {
        if (text == null || text.isEmpty() || wordCount == 0) {
            return text;
        }
        char[] chars = text.toCharArray();
        boolean[] masked = new boolean[chars.length];
        for (int i = 0; i < chars.length; i++) {
            Node node = root;
            for (int j = i; j < chars.length; j++) {
                Node next = node.children.get(chars[j]);
                if (next == null) {
                    break;
                }
                if (next.end) {
                    for (int k = i; k <= j; k++) {
                        masked[k] = true;
                    }
                }
                node = next;
            }
        }
        for (int i = 0; i < chars.length; i++) {
            if (masked[i]) {
                chars[i] = MASK;
            }
        }
        return new String(chars);
    }

    public int getWordCount() {
        return wordCount;
    }

    /** 供初始化文件导入使用（避免在 init 里额外暴露 Mapper） */
    @Transactional
    public void insertWord(String word) {
        sensitiveWordMapper.insert(toEntity(word));
    }
}
