package com.tieba.mapper;

import com.tieba.entity.SensitiveWord;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 敏感词表 Mapper（docs/01 第 4.13 节）。
 *
 * <p><b>物理删除</b>：本表有 uk_word 唯一键，逻辑删除会导致"删掉再加回来"报唯一键冲突
 * （见 docs/00 第 8 节）。
 *
 * <p>增删改之后必须调用 {@code SensitiveWordUtil.reload()} 重建 Trie，否则新词不生效。
 */
@Mapper
public interface SensitiveWordMapper {

    /** 全量词库：启动时加载进 Trie */
    @Select("SELECT word FROM tb_sensitive_word ORDER BY id ASC")
    List<String> selectAllWords();

    @Select("SELECT * FROM tb_sensitive_word ORDER BY id DESC LIMIT #{offset}, #{size}")
    List<SensitiveWord> selectPage(@Param("offset") int offset, @Param("size") int size);

    @Select("SELECT COUNT(*) FROM tb_sensitive_word")
    long countPage();

    @Select("SELECT * FROM tb_sensitive_word WHERE id = #{id}")
    SensitiveWord selectById(@Param("id") Long id);

    @Insert("INSERT INTO tb_sensitive_word (word) VALUES (#{word})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(SensitiveWord word);

    @Update("UPDATE tb_sensitive_word SET word = #{word} WHERE id = #{id}")
    int update(@Param("id") Long id, @Param("word") String word);

    @Delete("DELETE FROM tb_sensitive_word WHERE id = #{id}")
    int delete(@Param("id") Long id);

    @Select("SELECT COUNT(*) FROM tb_sensitive_word WHERE word = #{word}")
    int countByWord(@Param("word") String word);

    @Select("SELECT COUNT(*) FROM tb_sensitive_word WHERE word = #{word} AND id != #{id}")
    int countByWordExclude(@Param("word") String word, @Param("id") Long id);
}
