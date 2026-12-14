package com.xingchen.coffeeshop.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
//存 sha256("coffee:" + 明文) 的十六进制字符串
public class PasswordUtil {

        private static final String SALT = "coffee:";


        public static String encode(String rawPassword) {
            try {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                byte[] bytes = md.digest((SALT + rawPassword).getBytes(StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                for (byte b : bytes) {
                    String hex = Integer.toHexString(b & 0xff);
                    if (hex.length() == 1) {
                        sb.append('0');
                    }
                    sb.append(hex);
                }
                return sb.toString();
            } catch (Exception e) {
                throw new RuntimeException("密码加密失败", e);
            }
        }

        public static boolean matches(String rawPassword, String encoded) {
            return encode(rawPassword).equals(encoded);
        }



}
