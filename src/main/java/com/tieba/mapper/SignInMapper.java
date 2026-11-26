package com.tieba.mapper;

import com.tieba.entity.SignIn;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;

/**
 * 签到记录表 Mapper（docs/01 第 4.15 / 6.5.2 节）。
 *
 * <p><b>并发签到处理方式：不预查、直接 INSERT、捕获唯一键冲突。</b>
 * 唯一键 uk_user_date(user_id, sign_date) 天然保证一天只能签一次。
 *
 * <p>为什么不"先 SELECT 再 INSERT"？高并发下两个请求可能同时通过检查再双双 INSERT，
 * 异常照样会抛，只是代码更长、多一次无用查询（见 01 第 6.5.2 节）。
 */
@Mapper
public interface SignInMapper {

    @Insert("INSERT INTO tb_sign_in (user_id, sign_date, experience) "
            + "VALUES (#{userId}, #{signDate}, #{experience})")
    int insert(SignIn signIn);

    /** 仅用于查询展示与幂等提示，<b>不要</b>用它来防重复 */
    @Select("SELECT COUNT(*) FROM tb_sign_in WHERE user_id = #{userId} AND sign_date = #{signDate}")
    int countByUserAndDate(@Param("userId") Long userId, @Param("signDate") LocalDate signDate);
}
