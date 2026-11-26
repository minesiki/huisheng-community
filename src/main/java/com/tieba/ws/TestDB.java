package com.tieba.ws;

public class TestDB {
    public static void main(String[] args) throws Exception {
        String url = "jdbc:mysql://localhost:3306/tieba?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true";
        java.sql.Connection conn = java.sql.DriverManager.getConnection(url, "root", "a1qazA2wsx");
        System.out.println("连接成功！");
        conn.close();
    }
}